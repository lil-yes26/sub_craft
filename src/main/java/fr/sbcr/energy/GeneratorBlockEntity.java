package fr.sbcr.energy;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.Containers;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import fr.sbcr.music.SoundConfig;
import fr.sbcr.wall.SoundSystem;
import fr.sbcr.wall.WallMilestones;

/** Moteur du groupe : ne brûle que si sa réserve a la place de recevoir le courant. */
public class GeneratorBlockEntity extends BlockEntity implements MenuProvider, WorldlyContainer {
	private static final int[] FUEL_SLOT = {0};
	/** Le moteur ne s'arrête pas entre deux petites demandes. */
	private static final int IDLE_TICKS = 40;

	private final SimpleContainer fuel = new SimpleContainer(1);
	private final MachineStorage storage;
	private final ContainerData data = new ContainerData() {
		@Override
		public int get(int index) {
			return switch (index) {
				// Le jeu envoie ces nombres sur 16 bits : le temps passe en secondes.
				case GeneratorMenu.BURN_SECONDS -> (burn + 19) / 20;
				case GeneratorMenu.BURN_SHARE -> burnTotal == 0 ? 0 : 1000 * burn / burnTotal;
				case GeneratorMenu.ENERGY_SHARE -> (int) (1000 * storage.getAmount() / storage.getCapacity());
				case GeneratorMenu.PRODUCTION -> produced ? (int) config().production_groupe : 0;
				case GeneratorMenu.RUNNING -> running ? 1 : 0;
				default -> 0;
			};
		}

		@Override
		public void set(int index, int value) {
		}

		@Override
		public int getCount() {
			return GeneratorMenu.DATA;
		}
	};
	private boolean running;
	private boolean produced;
	private int burn;
	private int burnTotal;
	private int idle = IDLE_TICKS;
	private boolean noisy;

	public GeneratorBlockEntity(BlockPos pos, BlockState state) {
		super(ModEnergy.GENERATOR_ENTITY, pos, state);
		storage = new MachineStorage(config().reserve_groupe, 0, config().production_groupe, this::time, this::changed);
		fuel.addListener(container -> changed());
	}

	private static EnergyConfig config() {
		return SoundConfig.get().energie;
	}

	private long time() {
		return level == null ? 0 : level.getGameTime();
	}

	private void changed() {
		if (level != null) {
			level.blockEntityChanged(worldPosition);
		}
	}

	public MachineStorage storage() {
		return storage;
	}

	SimpleContainer fuel() {
		return fuel;
	}

	/** Durée d'un combustible en ticks, 0 s'il est refusé. */
	public static int burnTime(ItemStack stack) {
		return stack.isEmpty() || config().combustibles_refuses.contains(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString()) ? 0
				: AbstractFurnaceBlockEntity.getFuel().getOrDefault(stack.getItem(), 0);
	}

	public void toggle() {
		running = !running;
		changed();

		if (level != null) {
			level.playSound(null, worldPosition, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.5F, running ? 0.7F : 0.5F);
		}
	}

	void serverTick() {
		long production = config().production_groupe;
		produced = false;

		if (running && storage.getAmount() + production <= storage.getCapacity()) {
			if (burn <= 0) {
				refuel();
			}

			if (burn > 0) {
				burn--;
				storage.setAmount(storage.getAmount() + production);
				produced = true;
				changed();
			}
		}

		idle = produced ? 0 : Math.min(IDLE_TICKS, idle + 1);
		boolean lit = running && idle < IDLE_TICKS;

		if (lit != getBlockState().getValue(GeneratorBlock.LIT)) {
			level.setBlock(worldPosition, getBlockState().setValue(GeneratorBlock.LIT, lit), Block.UPDATE_CLIENTS);

			if (lit) {
				WallMilestones.award((ServerLevel) level, getBlockPos(), "energy/first_generator");
			}
		}

		if (lit != noisy) {
			noisy = lit;
			SoundSystem.setNoise((ServerLevel) level, worldPosition, lit ? config().bruit_groupe_db : 0);
		}
	}

	private void refuel() {
		ItemStack stack = fuel.getItem(0);
		int time = burnTime(stack);

		if (time <= 0) {
			return;
		}

		ItemStack empty = stack.getRecipeRemainder();
		burn = burnTotal = time;
		stack.shrink(1);

		if (!empty.isEmpty()) {
			if (stack.isEmpty()) {
				fuel.setItem(0, empty);
			} else {
				Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY() + 1, worldPosition.getZ(), empty);
			}
		}

		fuel.setChanged();
	}

	// ---- entonnoirs : combustible par toutes les faces, récipients vides par le dessous ----

	@Override
	public int[] getSlotsForFace(Direction side) {
		return FUEL_SLOT;
	}

	@Override
	public boolean canPlaceItem(int slot, ItemStack stack) {
		return burnTime(stack) > 0;
	}

	@Override
	public boolean canPlaceItemThroughFace(int slot, ItemStack stack, Direction side) {
		return side != Direction.DOWN && canPlaceItem(slot, stack);
	}

	@Override
	public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction side) {
		return side == Direction.DOWN && burnTime(stack) <= 0;
	}

	@Override
	public int getContainerSize() {
		return 1;
	}

	@Override
	public boolean isEmpty() {
		return fuel.isEmpty();
	}

	@Override
	public ItemStack getItem(int slot) {
		return fuel.getItem(slot);
	}

	@Override
	public ItemStack removeItem(int slot, int count) {
		return fuel.removeItem(slot, count);
	}

	@Override
	public ItemStack removeItemNoUpdate(int slot) {
		return fuel.removeItemNoUpdate(slot);
	}

	@Override
	public void setItem(int slot, ItemStack stack) {
		fuel.setItem(slot, stack);
	}

	@Override
	public void clearContent() {
		fuel.clearContent();
	}

	@Override
	public boolean stillValid(Player player) {
		return Container.stillValidBlockEntity(this, player);
	}

	@Override
	public void setRemoved() {
		if (noisy && level instanceof ServerLevel server) {
			noisy = false;
			SoundSystem.setNoise(server, worldPosition, 0);
		}

		super.setRemoved();
	}

	@Override
	protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
		super.saveAdditional(tag, registries);

		if (!fuel.getItem(0).isEmpty()) {
			tag.put("fuel", fuel.getItem(0).save(registries));
		}

		tag.putBoolean("running", running);
		tag.putInt("burn", burn);
		tag.putInt("burn_total", burnTotal);
		tag.putLong("energy", storage.getAmount());
	}

	@Override
	protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
		super.loadAdditional(tag, registries);
		fuel.setItem(0, ItemStack.parseOptional(registries, tag.getCompound("fuel")));
		running = tag.getBoolean("running");
		burn = Math.max(0, tag.getInt("burn"));
		burnTotal = Math.max(burn, tag.getInt("burn_total"));
		storage.setAmount(tag.getLong("energy"));
	}

	@Override
	public Component getDisplayName() {
		return getBlockState().getBlock().getName();
	}

	@Override
	public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
		return new GeneratorMenu(id, inventory, fuel, data, this);
	}
}
