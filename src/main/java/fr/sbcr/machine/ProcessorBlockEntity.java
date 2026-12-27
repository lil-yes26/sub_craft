package fr.sbcr.machine;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;

import net.fabricmc.fabric.api.screenhandler.v1.ExtendedScreenHandlerFactory;
import net.fabricmc.fabric.api.transfer.v1.item.InventoryStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageUtil;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.SectionPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Container;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import fr.sbcr.block.SpeakerBlock;
import fr.sbcr.energy.MachineStorage;
import fr.sbcr.item.ModItems;
import fr.sbcr.music.SoundConfig;
import fr.sbcr.wall.SoundSystem;
import fr.sbcr.wall.WallMilestones;

/**
 * Travail commun aux trois machines. Les ingrédients ne sont pris qu'à la fin, en même temps que le résultat est posé : une panne,
 * une casse ou un arrêt du serveur ne peut donc rien perdre ni dupliquer. La recette n'est cherchée que quand le contenu change.
 */
public class ProcessorBlockEntity extends BlockEntity implements WorldlyContainer, ExtendedScreenHandlerFactory<ProcessorMenu.Opening> {
	/** La machine ne s'éteint pas entre deux petites livraisons de courant. */
	private static final int IDLE_TICKS = 20;
	private static final int[] NONE = {};
	/** Part du cycle pendant laquelle la presse s'ouvre et lâche sa vapeur. */
	private static final float PRESS_OPENING = 0.12F;

	private final MachineType machine;
	private final NonNullList<ItemStack> items;
	private final int[] inputSlots;
	private final int[] outputSlots;
	private final MachineStorage storage;
	private final FaceMode[] faces = Arrays.stream(FaceMode.Side.ALL).map(side -> side.base).toArray(FaceMode[]::new);
	private boolean autoOutput;
	/** Recette choisie, pour l'assembleuse. */
	private ResourceLocation selected;

	/** Recette en cours et ticks déjà faits. */
	private ResourceLocation current;
	private int progress;
	private int duration = 1;
	private long energy;
	private MachineRecipe.Craft craft;
	private boolean full;
	private boolean stale = true;
	private RecipeManager recipes;
	/** Recettes possibles pour cette machine, gardées jusqu'au prochain /reload ou choix du joueur. */
	private List<RecipeHolder<MachineRecipe>> known;

	private ProcessorStatus status = ProcessorStatus.IDLE;
	private boolean powered;
	private boolean redstoneKnown;
	private int idle = IDLE_TICKS;
	private boolean noisy;
	/** Un joueur a rempli les entrées à la main depuis qu'elles ont été vides. */
	private boolean handFed;
	/** Côté client : instant où l'avancement a été reçu, -1 s'il vient d'arriver. */
	private long received = -1;

	private final ContainerData data = new ContainerData() {
		@Override
		public int get(int index) {
			return switch (index) {
				case ProcessorMenu.PROGRESS -> (int) (1000L * progress / duration);
				case ProcessorMenu.ENERGY -> (int) (1000 * storage.getAmount() / storage.getCapacity());
				case ProcessorMenu.STATUS -> status.ordinal();
				case ProcessorMenu.CONSUMPTION -> (int) Math.min(32_000, energy);
				default -> 0;
			};
		}

		@Override
		public void set(int index, int value) {
		}

		@Override
		public int getCount() {
			return ProcessorMenu.DATA;
		}
	};

	public ProcessorBlockEntity(BlockPos pos, BlockState state) {
		super(ModMachines.PROCESSOR_ENTITY, pos, state);
		machine = ((ProcessorBlock) state.getBlock()).machine();
		items = NonNullList.withSize(machine.slots(), ItemStack.EMPTY);
		inputSlots = IntStream.range(0, machine.inputs()).toArray();
		outputSlots = IntStream.range(machine.inputs(), machine.slots()).toArray();
		storage = new MachineStorage(config().reserve, config().debit, 0, () -> level == null ? 0 : level.getGameTime(), this::saveSoon);
	}

	private static MachineConfig config() {
		return SoundConfig.get().machines;
	}

	public MachineType machine() {
		return machine;
	}

	public MachineStorage storage() {
		return storage;
	}

	/** Contenu changé sans toucher aux objets : pas besoin de prévenir les comparateurs. */
	private void saveSoon() {
		if (level != null) {
			level.blockEntityChanged(worldPosition);
		}
	}

	private void send() {
		if (level != null && !level.isClientSide) {
			level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
		}
	}

	// ---- travail ----

	void checkRedstone() {
		powered = level.hasNeighborSignal(worldPosition);
		redstoneKnown = true;
	}

	void serverTick() {
		if (!redstoneKnown) {
			checkRedstone();
		}

		if (stale || recipes != level.getRecipeManager()) {
			refresh();
		}

		status = work();
		showWork(status == ProcessorStatus.RUNNING);

		if (autoOutput && level.getGameTime() % config().ticks_sortie_auto == 0) {
			pushOutputs();
		}
	}

	/** Cherche ce qui peut être fabriqué. L'avancement est gardé tant que la recette reste la même. */
	private void refresh() {
		stale = false;
		craft = null;
		RecipeHolder<MachineRecipe> found = null;
		List<ItemStack> inputs = inputs();

		for (RecipeHolder<MachineRecipe> recipe : known()) {
			var possible = recipe.value().craft(inputs);

			if (possible.isPresent()) {
				craft = possible.get();
				found = recipe;
				break;
			}
		}

		ResourceLocation id = found == null ? null : found.id();

		if (id == null || !id.equals(current)) {
			progress = 0;
			current = id;
		}

		if (found != null) {
			duration = Math.max(1, (int) Math.round(found.value().duration() / config().vitesse));
			energy = Math.round(found.value().energy() * config().consommation);
			full = !fitsOutputs(craft.outputs());
		}
	}

	private ProcessorStatus work() {
		if (powered) {
			return ProcessorStatus.REDSTONE;
		}

		if (craft == null) {
			boolean empty = inputs().stream().allMatch(ItemStack::isEmpty);
			return machine.isChosen() && selected == null ? ProcessorStatus.NO_RECIPE : empty && !machine.isChosen() ? ProcessorStatus.IDLE
					: ProcessorStatus.MISSING;
		}

		if (full) {
			return ProcessorStatus.OUTPUT_FULL;
		}

		if (storage.getAmount() < energy) {
			return ProcessorStatus.NO_POWER;
		}

		storage.use(energy);
		saveSoon();

		if (++progress >= duration) {
			finish();
		}

		return ProcessorStatus.RUNNING;
	}

	private boolean fitsOutputs(List<ItemStack> outputs) {
		if (outputs.size() > machine.outputs()) {
			return false;
		}

		for (int i = 0; i < outputs.size(); i++) {
			ItemStack made = outputs.get(i);
			ItemStack slot = items.get(outputSlots[i]);

			if (made.getCount() > made.getMaxStackSize()
					|| !slot.isEmpty() && (!ItemStack.isSameItemSameComponents(slot, made) || slot.getCount() + made.getCount() > slot.getMaxStackSize())) {
				return false;
			}
		}

		return true;
	}

	/** Échange les ingrédients contre le résultat, d'un seul coup. */
	private void finish() {
		MachineRecipe.Craft done = craft;

		for (int i = 0; i < done.inputs().size(); i++) {
			items.set(i, done.inputs().get(i));
		}

		for (int i = 0; i < done.outputs().size(); i++) {
			ItemStack slot = items.get(outputSlots[i]);

			if (slot.isEmpty()) {
				items.set(outputSlots[i], done.outputs().get(i).copy());
			} else {
				slot.grow(done.outputs().get(i).getCount());
			}
		}

		progress = 0;
		setChanged();
		send();
		ItemStack made = done.outputs().get(0);
		ServerLevel server = (ServerLevel) level;

		if (made.has(ModItems.PIRATE)) {
			WallMilestones.award(server, worldPosition, "machine/first_copy");
		}

		if (!handFed && made.getItem() instanceof BlockItem item && item.getBlock() instanceof SpeakerBlock && hasOutlet()) {
			WallMilestones.award(server, worldPosition, "machine/full_auto");
		}
	}

	private void showWork(boolean running) {
		idle = running ? 0 : Math.min(IDLE_TICKS, idle + 1);
		boolean working = idle < IDLE_TICKS && status != ProcessorStatus.REDSTONE;

		if (working != getBlockState().getValue(ProcessorBlock.WORKING)) {
			level.setBlock(worldPosition, getBlockState().setValue(ProcessorBlock.WORKING, working), Block.UPDATE_CLIENTS);

			send();

			if (working) {
				WallMilestones.award((ServerLevel) level, worldPosition, "machine/first_machine");
			}
		}

		if (working != noisy) {
			noisy = working;
			SoundSystem.setNoise((ServerLevel) level, worldPosition, working ? config().bruit_db : 0);
		}
	}

	@Override
	public void setRemoved() {
		if (noisy && level instanceof ServerLevel server) {
			noisy = false;
			SoundSystem.setNoise(server, worldPosition, 0);
		}

		super.setRemoved();
	}

	// ---- sortie automatique ----

	private Storage<ItemVariant> neighbor(Direction side) {
		BlockPos next = worldPosition.relative(side);
		return ((ServerLevel) level).getChunkSource().getChunkNow(SectionPos.blockToSectionCoord(next.getX()), SectionPos.blockToSectionCoord(next.getZ())) == null
				? null : ItemStorage.SIDED.find(level, next, side.getOpposite());
	}

	private boolean hasOutlet() {
		return Arrays.stream(Direction.values()).anyMatch(side -> mode(side) == FaceMode.OUTPUT && neighbor(side) != null);
	}

	private void pushOutputs() {
		if (Arrays.stream(outputSlots).allMatch(slot -> items.get(slot).isEmpty())) {
			return;
		}

		for (Direction side : Direction.values()) {
			if (mode(side) == FaceMode.OUTPUT) {
				Storage<ItemVariant> target = neighbor(side);

				if (target != null) {
					// Une transaction par objet déplacé : rien ne peut se perdre en route.
					StorageUtil.move(InventoryStorage.of(this, side), target, item -> true, 64, null);
				}
			}
		}
	}

	// ---- réglages du joueur ----

	public FaceMode mode(Direction side) {
		return mode(FaceMode.Side.of(getBlockState().getValue(ProcessorBlock.FACING), side));
	}

	public FaceMode mode(FaceMode.Side side) {
		return faces[side.ordinal()];
	}

	public void setMode(FaceMode.Side side, FaceMode mode) {
		faces[side.ordinal()] = mode;
		saveSoon();
		send();
		// Les câbles voisins se branchent ou se débranchent.
		getBlockState().updateNeighbourShapes(level, worldPosition, Block.UPDATE_CLIENTS);
	}

	public boolean isAutoOutput() {
		return autoOutput;
	}

	public void setAutoOutput(boolean autoOutput) {
		this.autoOutput = autoOutput;
		saveSoon();
		send();
	}

	public ResourceLocation getSelected() {
		return selected;
	}

	/** Change de recette. Ce qui ne sert plus est rendu au joueur, ou reste en place s'il n'y en a pas. */
	public void select(ResourceLocation recipe, Player player) {
		if (recipe.equals(selected)) {
			return;
		}

		selected = recipe;
		known = null;
		progress = 0;
		current = null;
		List<ItemStack> kept = new ArrayList<>();

		for (int slot : inputSlots) {
			ItemStack stack = items.get(slot);
			kept.add(stack);

			if (player != null && !stack.isEmpty() && known().stream().noneMatch(holder -> holder.value().fits(kept))) {
				kept.remove(kept.size() - 1);
				items.set(slot, ItemStack.EMPTY);
				player.getInventory().placeItemBackInInventory(stack);
			}
		}

		setChanged();
		send();
	}

	void markHandFed() {
		handFed = inputs().stream().anyMatch(stack -> !stack.isEmpty());
	}

	// ---- inventaire ----

	private List<ItemStack> inputs() {
		return items.subList(0, machine.inputs());
	}

	private List<RecipeHolder<MachineRecipe>> known() {
		if (known == null || recipes != level.getRecipeManager()) {
			recipes = level.getRecipeManager();
			known = candidates(level, machine, selected);
		}

		return known;
	}

	static List<RecipeHolder<MachineRecipe>> candidates(Level level, MachineType machine, ResourceLocation selected) {
		return machine.isChosen() ? machine.list(level).stream().filter(recipe -> recipe.id().equals(selected)).toList() : machine.list(level);
	}

	/** Règle d'entrée : avec ce qui est déjà là, l'objet doit pouvoir servir à une même recette. Aussi utilisée par l'interface du client. */
	static boolean accepts(List<RecipeHolder<MachineRecipe>> recipes, int inputs, Container container, int slot, ItemStack stack) {
		if (slot < 0 || slot >= inputs || stack.isEmpty()) {
			return false;
		}

		List<ItemStack> after = new ArrayList<>();

		for (int i = 0; i < inputs; i++) {
			after.add(i == slot ? stack : container.getItem(i));
		}

		return recipes.stream().anyMatch(recipe -> recipe.value().fits(after));
	}

	@Override
	public int getContainerSize() {
		return items.size();
	}

	@Override
	public boolean isEmpty() {
		return items.stream().allMatch(ItemStack::isEmpty);
	}

	@Override
	public ItemStack getItem(int slot) {
		return items.get(slot);
	}

	@Override
	public ItemStack removeItem(int slot, int count) {
		ItemStack taken = ContainerHelper.removeItem(items, slot, count);

		if (!taken.isEmpty()) {
			setChanged();
		}

		return taken;
	}

	@Override
	public ItemStack removeItemNoUpdate(int slot) {
		stale = true;
		return ContainerHelper.takeItem(items, slot);
	}

	@Override
	public void setItem(int slot, ItemStack stack) {
		items.set(slot, stack);
		stack.limitSize(getMaxStackSize(stack));
		setChanged();
	}

	@Override
	public void clearContent() {
		items.clear();
		setChanged();
	}

	@Override
	public void setChanged() {
		stale = true;

		if (handFed && inputs().stream().allMatch(ItemStack::isEmpty)) {
			handFed = false;
		}

		super.setChanged();
	}

	@Override
	public boolean stillValid(Player player) {
		return Container.stillValidBlockEntity(this, player);
	}

	@Override
	public boolean canPlaceItem(int slot, ItemStack stack) {
		return level != null && accepts(known(), machine.inputs(), this, slot, stack);
	}

	@Override
	public int[] getSlotsForFace(Direction side) {
		return switch (mode(side)) {
			case INPUT -> inputSlots;
			case OUTPUT -> outputSlots;
			default -> NONE;
		};
	}

	@Override
	public boolean canPlaceItemThroughFace(int slot, ItemStack stack, Direction side) {
		return side != null && mode(side) == FaceMode.INPUT && canPlaceItem(slot, stack);
	}

	@Override
	public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction side) {
		return mode(side) == FaceMode.OUTPUT && slot >= machine.inputs();
	}

	// ---- affichage ----

	/** Recette choisie telle que le client la connaît, ou null. */
	public RecipeHolder<MachineRecipe> selectedRecipe() {
		return selected == null || level == null ? null : machine.list(level).stream().filter(recipe -> recipe.id().equals(selected)).findFirst().orElse(null);
	}

	/** Avancement de 0 à 1 pour les animations, côté client. */
	public float animation(float partialTick) {
		if (received < 0 && level != null) {
			received = level.getGameTime();
		}

		float ticks = getBlockState().getValue(ProcessorBlock.WORKING) && level != null ? progress + level.getGameTime() - received + partialTick : progress;
		return Mth.clamp(ticks / duration, 0, 1);
	}

	/** Plateau de la presse : 0 ouvert, 1 fermé. */
	public static float pressClosed(float done) {
		float share = Mth.clamp(done < 0.5F ? done / 0.12F : (1 - done) / PRESS_OPENING, 0, 1);
		return share * share * (3 - 2 * share);
	}

	/** Vapeur et étincelles. Ne sert que d'affichage, aucune classe du client ici. */
	void clientTick() {
		if (!getBlockState().getValue(ProcessorBlock.WORKING)) {
			return;
		}

		float done = animation(0);
		RandomSource random = level.random;

		if (machine == MachineType.VINYL_PRESS && done > 1 - PRESS_OPENING && done < 1 - PRESS_OPENING / 2) {
			for (int i = 0; i < 2; i++) {
				double angle = random.nextDouble() * Math.PI * 2;
				level.addParticle(ParticleTypes.CLOUD, worldPosition.getX() + 0.5 + Math.cos(angle) * 0.35, worldPosition.getY() + 0.45,
						worldPosition.getZ() + 0.5 + Math.sin(angle) * 0.35, Math.cos(angle) * 0.05, 0.03, Math.sin(angle) * 0.05);
			}
		} else if (machine == MachineType.ASSEMBLER && level.getGameTime() % 24 < 9) {
			// Point de soudure, au bout du bras : (9, 11, 6) façade au nord.
			Vec3 spot = new Vec3(1 / 16.0, 0, -2 / 16.0).yRot((float) Math.toRadians(180 - getBlockState().getValue(ProcessorBlock.FACING).toYRot()));
			level.addParticle(ParticleTypes.ELECTRIC_SPARK, worldPosition.getX() + 0.5 + spot.x, worldPosition.getY() + 0.68, worldPosition.getZ() + 0.5 + spot.z,
					random.nextGaussian() * 0.6, 0.3 + random.nextDouble() * 0.5, random.nextGaussian() * 0.6);
		}
	}

	public ProcessorStatus getStatus() {
		return status;
	}

	public int getProgress() {
		return progress;
	}

	// ---- sauvegarde ----

	private void saveSettings(CompoundTag tag) {
		tag.putIntArray("faces", Arrays.stream(faces).mapToInt(FaceMode::ordinal).toArray());
		tag.putBoolean("auto_output", autoOutput);
		tag.putInt("progress", progress);
		tag.putInt("duration", duration);

		if (selected != null) {
			tag.putString("selected", selected.toString());
		}
	}

	@Override
	protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
		super.saveAdditional(tag, registries);
		saveSettings(tag);
		ContainerHelper.saveAllItems(tag, items, registries);
		tag.putLong("energy", storage.getAmount());
		tag.putBoolean("hand_fed", handFed);

		if (current != null) {
			tag.putString("current", current.toString());
		}
	}

	@Override
	protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
		super.loadAdditional(tag, registries);
		int[] saved = tag.getIntArray("faces");

		for (int i = 0; i < faces.length && saved.length == faces.length; i++) {
			faces[i] = FaceMode.byOrdinal(saved[i]);
		}

		autoOutput = tag.getBoolean("auto_output");
		progress = Math.max(0, tag.getInt("progress"));
		selected = tag.contains("selected") ? ResourceLocation.tryParse(tag.getString("selected")) : null;
		known = null;

		duration = Math.max(1, tag.getInt("duration"));

		if (tag.getBoolean("client")) {
			received = -1;
			return;
		}

		items.clear();
		ContainerHelper.loadAllItems(tag, items, registries);
		storage.setAmount(tag.getLong("energy"));
		handFed = tag.getBoolean("hand_fed");
		current = tag.contains("current") ? ResourceLocation.tryParse(tag.getString("current")) : null;
		stale = true;
	}

	/** Les joueurs n'ont pas besoin du contenu : l'interface le reçoit à part. */
	@Override
	public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
		CompoundTag tag = new CompoundTag();
		saveSettings(tag);
		tag.putBoolean("client", true);
		return tag;
	}

	@Override
	public Packet<ClientGamePacketListener> getUpdatePacket() {
		return ClientboundBlockEntityDataPacket.create(this);
	}

	// ---- interface ----

	@Override
	public Component getDisplayName() {
		return getBlockState().getBlock().getName();
	}

	@Override
	public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
		return new ProcessorMenu(id, inventory, new ProcessorMenu.Opening(worldPosition, machine), this, data);
	}

	@Override
	public ProcessorMenu.Opening getScreenOpeningData(ServerPlayer player) {
		return new ProcessorMenu.Opening(worldPosition, machine);
	}
}
