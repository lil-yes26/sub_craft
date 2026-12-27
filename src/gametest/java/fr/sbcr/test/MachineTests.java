package fr.sbcr.test;

import java.util.List;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import team.reborn.energy.api.EnergyStorage;

import fr.sbcr.Subcraft;
import fr.sbcr.energy.GeneratorBlockEntity;
import fr.sbcr.energy.ModEnergy;
import fr.sbcr.item.ModItems;
import fr.sbcr.machine.FaceMode;
import fr.sbcr.machine.MachineRecipe;
import fr.sbcr.machine.ModMachines;
import fr.sbcr.machine.ProcessorBlock;
import fr.sbcr.machine.ProcessorBlockEntity;
import fr.sbcr.machine.ProcessorStatus;
import fr.sbcr.machine.StamperItem;
import fr.sbcr.music.VinylItem;
import fr.sbcr.wall.SoundSystem;

/** Machines dans un vrai monde, sans joueur. Façade au nord. */
public class MachineTests implements FabricGameTest {
	private static final BlockPos POS = new BlockPos(3, 3, 3);
	private static final ResourceLocation TRIBE = Subcraft.id("tribe");
	private static final ResourceLocation DUB = Subcraft.id("dub");
	private static final ResourceLocation ACID = Subcraft.id("acid");

	private static ProcessorBlockEntity place(GameTestHelper test, Block block) {
		return place(test, block, POS);
	}

	private static ProcessorBlockEntity place(GameTestHelper test, Block block, BlockPos pos) {
		test.setBlock(pos, block.defaultBlockState().setValue(ProcessorBlock.FACING, Direction.NORTH));
		return test.getBlockEntity(pos);
	}

	/** Le courant arrive par l'arrière, au sud, par un câble. */
	private static void power(GameTestHelper test, BlockPos pos) {
		test.setBlock(pos.south(2), ModEnergy.CREATIVE_GENERATOR);
		BlockPos cable = test.absolutePos(pos.south());
		// Comme une pose par un joueur : le câble regarde ses voisins.
		test.getLevel().setBlockAndUpdate(cable, Block.updateFromNeighbourShapes(ModEnergy.POWER_CABLE.defaultBlockState(), test.getLevel(), cable));
	}

	private static ItemStack stack(String item, int count) {
		return new ItemStack(BuiltInRegistries.ITEM.get(Subcraft.id(item)), count);
	}

	private static int count(Container container, Item item) {
		int count = 0;

		for (int i = 0; i < container.getContainerSize(); i++) {
			count += container.getItem(i).is(item) ? container.getItem(i).getCount() : 0;
		}

		return count;
	}

	/** Comme un entonnoir : rend ce qui a été accepté. */
	private static long insert(GameTestHelper test, BlockPos pos, Direction side, ItemStack stack) {
		Storage<ItemVariant> storage = ItemStorage.SIDED.find(test.getLevel(), test.absolutePos(pos), side);

		try (Transaction transaction = Transaction.openOuter()) {
			long moved = storage == null ? 0 : storage.insert(ItemVariant.of(stack), stack.getCount(), transaction);
			transaction.commit();
			return moved;
		}
	}

	private static long extract(GameTestHelper test, BlockPos pos, Direction side, ItemStack stack) {
		Storage<ItemVariant> storage = ItemStorage.SIDED.find(test.getLevel(), test.absolutePos(pos), side);

		try (Transaction transaction = Transaction.openOuter()) {
			long moved = storage == null ? 0 : storage.extract(ItemVariant.of(stack), stack.getCount(), transaction);
			transaction.commit();
			return moved;
		}
	}

	private static void status(GameTestHelper test, ProcessorBlockEntity machine, ProcessorStatus status) {
		test.assertTrue(machine.getStatus() == status, "état " + machine.getStatus() + " au lieu de " + status);
	}

	@GameTest(template = EMPTY_STRUCTURE, timeoutTicks = 260)
	public void winding(GameTestHelper test) {
		ProcessorBlockEntity machine = place(test, ModMachines.COIL_WINDER);
		power(test, POS);
		machine.setItem(0, new ItemStack(Items.COPPER_INGOT, 8));
		machine.setItem(1, new ItemStack(Items.STICK, 2));
		test.runAfterDelay(50, () -> {
			status(test, machine, ProcessorStatus.RUNNING);
			test.assertBlockProperty(POS, ProcessorBlock.WORKING, true);
			double level = SoundSystem.levelAt(test.getLevel(), test.absolutePos(POS).above().getCenter());
			test.assertTrue(level > 55 && level < 66, "bruit de " + level + " dB");
			test.assertValueEqual(count(machine, Items.COPPER_INGOT), 8, "cuivre pris avant la fin");
		});
		test.runAfterDelay(95, () -> test.assertTrue(machine.getItem(2).isEmpty(), "trop rapide"));
		test.runAfterDelay(110, () -> test.assertValueEqual(machine.getItem(2).getCount(), 4, "bobines"));
		test.runAfterDelay(230, () -> {
			test.assertValueEqual(machine.getItem(2).getCount(), 8, "bobines");
			test.assertTrue(machine.getItem(0).isEmpty() && machine.getItem(1).isEmpty(), "reste des ingrédients");
			test.assertBlockProperty(POS, ProcessorBlock.WORKING, false);
			double level = SoundSystem.levelAt(test.getLevel(), test.absolutePos(POS).above().getCenter());
			test.assertTrue(level < 50, "bruit resté à " + level);
			test.succeed();
		});
	}

	/** Coupure au milieu du travail : l'avancement attend, rien n'est perdu, l'énergie dépensée est exactement celle de la recette. */
	@GameTest(template = EMPTY_STRUCTURE, timeoutTicks = 200)
	public void powerCut(GameTestHelper test) {
		ProcessorBlockEntity machine = place(test, ModMachines.COIL_WINDER);
		machine.storage().setAmount(400);
		machine.setItem(0, new ItemStack(Items.LEATHER, 2));
		machine.setItem(1, new ItemStack(Items.PAPER, 4));
		test.runAfterDelay(70, () -> {
			status(test, machine, ProcessorStatus.NO_POWER);
			test.assertValueEqual(machine.getProgress(), 40, "avancement");
			test.assertValueEqual(count(machine, Items.LEATHER) + count(machine, Items.PAPER), 6, "ingrédients");
			test.assertBlockProperty(POS, ProcessorBlock.WORKING, false);
			machine.storage().setAmount(600);
		});
		test.runAfterDelay(150, () -> {
			test.assertValueEqual(count(machine, ModItems.SPEAKER_MEMBRANE), 4, "membranes");
			test.assertValueEqual(machine.storage().getAmount(), 0L, "énergie restante");
			test.succeed();
		});
	}

	@GameTest(template = EMPTY_STRUCTURE, timeoutTicks = 200)
	public void outputFull(GameTestHelper test) {
		ProcessorBlockEntity machine = place(test, ModMachines.COIL_WINDER);
		machine.storage().setAmount(1200);
		machine.setItem(0, new ItemStack(Items.COPPER_INGOT, 4));
		machine.setItem(1, new ItemStack(Items.STICK));
		machine.setItem(2, stack("copper_coil", 61));
		test.runAfterDelay(30, () -> {
			status(test, machine, ProcessorStatus.OUTPUT_FULL);
			test.assertValueEqual(machine.storage().getAmount(), 1200L, "énergie");
			test.assertValueEqual(count(machine, Items.COPPER_INGOT), 4, "cuivre");
			machine.removeItem(2, 1);
		});
		test.runAfterDelay(150, () -> {
			test.assertValueEqual(machine.getItem(2).getCount(), 64, "bobines");
			test.succeed();
		});
	}

	@GameTest(template = EMPTY_STRUCTURE)
	public void redstoneAndComparator(GameTestHelper test) {
		ProcessorBlockEntity machine = place(test, ModMachines.COIL_WINDER);
		machine.storage().setAmount(1200);
		BlockState state = test.getBlockState(POS);
		test.assertValueEqual(state.getAnalogOutputSignal(test.getLevel(), test.absolutePos(POS)), 0, "comparateur vide");
		machine.setItem(0, new ItemStack(Items.COPPER_INGOT, 64));
		machine.setItem(1, new ItemStack(Items.STICK, 64));
		int signal = state.getAnalogOutputSignal(test.getLevel(), test.absolutePos(POS));
		test.assertTrue(signal > 5 && signal < 15, "comparateur " + signal);
		test.setBlock(POS.above(), Blocks.REDSTONE_BLOCK);
		test.runAfterDelay(20, () -> {
			status(test, machine, ProcessorStatus.REDSTONE);
			test.assertValueEqual(machine.storage().getAmount(), 1200L, "énergie");
			test.setBlock(POS.above(), Blocks.AIR);
		});
		test.runAfterDelay(30, () -> {
			status(test, machine, ProcessorStatus.RUNNING);
			test.succeed();
		});
	}

	/** Casse en plein travail : tout le contenu tombe, une seule fois. */
	@GameTest(template = EMPTY_STRUCTURE)
	public void breaking(GameTestHelper test) {
		ProcessorBlockEntity machine = place(test, ModMachines.COIL_WINDER);
		machine.storage().setAmount(1200);
		machine.setItem(0, new ItemStack(Items.COPPER_INGOT, 20));
		machine.setItem(1, new ItemStack(Items.STICK, 5));
		machine.setItem(2, stack("copper_coil", 7));
		test.runAfterDelay(20, () -> {
			status(test, machine, ProcessorStatus.RUNNING);
			test.getLevel().destroyBlock(test.absolutePos(POS), true);
		});
		test.runAfterDelay(22, () -> {
			test.assertItemEntityCountIs(Items.COPPER_INGOT, POS, 3, 20);
			test.assertItemEntityCountIs(Items.STICK, POS, 3, 5);
			test.assertItemEntityCountIs(ModItems.COPPER_COIL, POS, 3, 7);
			test.assertItemEntityCountIs(ModMachines.COIL_WINDER.asItem(), POS, 3, 1);
			test.succeed();
		});
	}

	@GameTest(template = EMPTY_STRUCTURE)
	public void saving(GameTestHelper test) {
		ProcessorBlockEntity machine = place(test, ModMachines.ASSEMBLER);
		machine.select(Subcraft.id("assembling/hd15"), null);
		machine.storage().setAmount(1200);
		machine.setItem(0, stack("plywood_panel", 3));
		machine.setItem(1, stack("kick_driver", 1));
		machine.setItem(2, stack("copper_coil", 1));
		machine.setMode(FaceMode.Side.LEFT, FaceMode.CLOSED);
		machine.setAutoOutput(true);
		test.runAfterDelay(25, () -> {
			var registries = test.getLevel().registryAccess();
			CompoundTag tag = machine.saveWithFullMetadata(registries);
			BlockEntity loaded = BlockEntity.loadStatic(test.absolutePos(POS), test.getBlockState(POS), tag, registries);
			ProcessorBlockEntity copy = (ProcessorBlockEntity) loaded;
			test.assertTrue(copy.getProgress() > 10 && copy.getProgress() == machine.getProgress(), "avancement " + copy.getProgress());
			test.assertValueEqual(copy.storage().getAmount(), machine.storage().getAmount(), "énergie");
			test.assertValueEqual(copy.getSelected(), Subcraft.id("assembling/hd15"), "recette");
			test.assertTrue(copy.mode(FaceMode.Side.LEFT) == FaceMode.CLOSED && copy.mode(FaceMode.Side.BACK) == FaceMode.ENERGY && copy.isAutoOutput(), "réglages");
			test.assertValueEqual(count(copy, ModItems.PLYWOOD_PANEL), 3, "contreplaqué");
			// L'avancement continue après le chargement au lieu de repartir de zéro.
			int before = copy.getProgress();
			test.getLevel().setBlockEntity(loaded);
			test.runAfterDelay(5, () -> {
				ProcessorBlockEntity now = test.getBlockEntity(POS);
				test.assertTrue(now == copy && now.getProgress() > before, "reprise à " + now.getProgress());
				test.succeed();
			});
		});
	}

	@GameTest(template = EMPTY_STRUCTURE)
	public void faces(GameTestHelper test) {
		ProcessorBlockEntity machine = place(test, ModMachines.COIL_WINDER);
		ItemStack copper = new ItemStack(Items.COPPER_INGOT, 4);
		test.assertValueEqual(insert(test, POS, Direction.UP, copper), 4L, "dessus");
		test.assertValueEqual(insert(test, POS, Direction.EAST, copper), 4L, "côté");
		test.assertValueEqual(insert(test, POS, Direction.DOWN, copper), 0L, "dessous");
		test.assertValueEqual(insert(test, POS, Direction.SOUTH, copper), 0L, "arrière");
		test.assertValueEqual(insert(test, POS, Direction.UP, new ItemStack(Items.DIRT)), 0L, "terre");
		test.assertValueEqual(insert(test, POS, Direction.UP, new ItemStack(Items.LEATHER)), 0L, "ingrédient d'une autre recette");
		machine.setItem(2, stack("copper_coil", 10));
		test.assertValueEqual(extract(test, POS, Direction.UP, stack("copper_coil", 3)), 0L, "sortie par le dessus");
		test.assertValueEqual(extract(test, POS, Direction.DOWN, copper), 0L, "ingrédient par le dessous");
		test.assertValueEqual(extract(test, POS, Direction.DOWN, stack("copper_coil", 3)), 3L, "sortie par le dessous");
		// La façade est au nord : la gauche d'un joueur qui la regarde est à l'est.
		machine.setMode(FaceMode.Side.LEFT, FaceMode.CLOSED);
		test.assertValueEqual(insert(test, POS, Direction.EAST, copper), 0L, "face fermée");
		test.assertValueEqual(insert(test, POS, Direction.WEST, copper), 4L, "face opposée");
		machine.setMode(FaceMode.Side.TOP, FaceMode.OUTPUT);
		test.assertValueEqual(extract(test, POS, Direction.UP, stack("copper_coil", 3)), 3L, "dessus en sortie");
		BlockPos pos = test.absolutePos(POS);
		test.assertTrue(EnergyStorage.SIDED.find(test.getLevel(), pos, Direction.SOUTH) != null, "énergie à l'arrière");
		test.assertTrue(EnergyStorage.SIDED.find(test.getLevel(), pos, Direction.NORTH) == null, "énergie en façade");
		power(test, POS);
		test.runAfterDelay(10, () -> {
			long stored = machine.storage().getAmount();
			test.assertTrue(stored > 0, "pas de courant par le câble");
			machine.setMode(FaceMode.Side.BACK, FaceMode.CLOSED);
			machine.storage().setAmount(0);
		});
		test.runAfterDelay(20, () -> {
			test.assertValueEqual(machine.storage().getAmount(), 0L, "courant par une face fermée");
			test.succeed();
		});
	}

	/** Matrice, 16 copies, puis plus rien ; l'original ressort. */
	@GameTest(template = EMPTY_STRUCTURE, timeoutTicks = 3800)
	public void stamperLife(GameTestHelper test) {
		ProcessorBlockEntity press = place(test, ModMachines.VINYL_PRESS);
		power(test, POS);
		press.setItem(0, VinylItem.of(TRIBE));
		press.setItem(1, new ItemStack(Items.COPPER_INGOT, 2));
		test.runAfterDelay(215, () -> {
			test.assertTrue(press.getItem(3).is(ModItems.VINYL_STAMPER) && StamperItem.uses(press.getItem(3)) == 16, "matrice " + press.getItem(3));
			test.assertTrue(ItemStack.matches(press.getItem(4), VinylItem.of(TRIBE)), "original perdu");
			test.assertValueEqual(count(press, Items.COPPER_INGOT), 1, "cuivre");
			ItemStack stamper = press.removeItemNoUpdate(3);
			press.clearContent();
			press.setItem(0, stamper);
			press.setItem(1, new ItemStack(ModItems.BLANK_VINYL, 20));
		});

		// Les vinyles ne s'empilent pas : une copie à la fois dans la sortie.
		int[] copies = {0};
		test.onEachTick(() -> {
			ItemStack made = press.getItem(3);

			if (made.is(ModItems.VINYL)) {
				test.assertTrue(made.has(ModItems.PIRATE) && TRIBE.equals(made.get(ModItems.TRACK)) && !made.hasFoil(), "copie " + made);
				press.setItem(3, ItemStack.EMPTY);
				copies[0]++;
				test.assertValueEqual(StamperItem.uses(press.getItem(0)), 16 - copies[0], "usages");
			}
		});
		test.runAfterDelay(3700, () -> {
			test.assertValueEqual(copies[0], 16, "copies");
			test.assertTrue(press.getItem(0).isEmpty(), "matrice usée encore là");
			test.assertValueEqual(press.getItem(1).getCount(), 4, "vinyles vierges");
			test.succeed();
		});
	}

	@GameTest(template = EMPTY_STRUCTURE)
	public void pirateRules(GameTestHelper test) {
		MachineRecipe stamper = recipe(test, "pressing/stamper");
		MachineRecipe copy = recipe(test, "pressing/pirate_copy");
		ItemStack copper = new ItemStack(Items.COPPER_INGOT);
		ItemStack blank = new ItemStack(ModItems.BLANK_VINYL);
		test.assertTrue(stamper.craft(List.of(VinylItem.of(TRIBE), copper)).isPresent(), "original commun");
		test.assertFalse(stamper.craft(List.of(VinylItem.copyOf(TRIBE), copper)).isPresent(), "copie comme original");
		test.assertFalse(stamper.fits(List.of(VinylItem.copyOf(TRIBE))), "copie acceptée par la machine");
		// Rareté.
		ItemStack crystal = new ItemStack(ModItems.RESONANCE_CRYSTAL);
		test.assertFalse(stamper.craft(List.of(VinylItem.of(DUB), copper)).isPresent(), "rare sans cristal");
		test.assertTrue(stamper.craft(List.of(VinylItem.of(DUB), copper, crystal)).isPresent(), "rare avec 1 cristal");
		test.assertFalse(stamper.craft(List.of(VinylItem.of(ACID), copper, crystal.copyWithCount(3))).isPresent(), "légendaire avec 3 cristaux");
		var legend = stamper.craft(List.of(VinylItem.of(ACID), copper, crystal.copyWithCount(5))).orElseThrow();
		test.assertValueEqual(legend.inputs().get(2).getCount(), 1, "cristaux restants");
		test.assertFalse(VinylItem.copyOf(ACID).hasFoil(), "copie brillante");
		test.assertTrue(VinylItem.of(ACID).hasFoil(), "légendaire terne");
		// Morceau retiré de la banque.
		ResourceLocation gone = Subcraft.id("n_existe_plus");
		test.assertFalse(stamper.craft(List.of(VinylItem.of(gone), copper)).isPresent(), "vinyle inconnu");
		test.assertFalse(copy.craft(List.of(StamperItem.of(gone), blank)).isPresent(), "matrice inconnue");
		StamperItem.of(gone).getHoverName().getString();
		VinylItem.copyOf(gone).getHoverName().getString();
		test.assertFalse(copy.craft(List.of(new ItemStack(ModItems.VINYL_STAMPER), blank)).isPresent(), "matrice nue");
		ProcessorBlockEntity press = place(test, ModMachines.VINYL_PRESS);
		press.storage().setAmount(1200);
		press.setItem(0, StamperItem.of(gone));
		press.setItem(1, blank.copy());
		test.runAfterDelay(5, () -> {
			status(test, press, ProcessorStatus.MISSING);
			test.succeed();
		});
	}

	private static MachineRecipe recipe(GameTestHelper test, String name) {
		return (MachineRecipe) test.getLevel().getRecipeManager().byKey(Subcraft.id(name)).orElseThrow().value();
	}

	/** L'assembleuse refuse ce qui ne sert pas, et changer de recette ne détruit rien. */
	@GameTest(template = EMPTY_STRUCTURE)
	public void assemblerChoice(GameTestHelper test) {
		ProcessorBlockEntity machine = place(test, ModMachines.ASSEMBLER);
		ItemStack plywood = stack("plywood_panel", 64);
		test.assertValueEqual(insert(test, POS, Direction.UP, plywood), 0L, "sans recette");
		machine.select(Subcraft.id("assembling/hd15"), null);
		test.assertValueEqual(insert(test, POS, Direction.UP, plywood), 64L, "première pile");
		test.assertValueEqual(insert(test, POS, Direction.UP, plywood), 0L, "seconde pile du même ingrédient");
		test.assertValueEqual(insert(test, POS, Direction.UP, stack("bass_driver", 1)), 0L, "mauvais haut-parleur");
		test.assertValueEqual(insert(test, POS, Direction.UP, stack("kick_driver", 1)), 1L, "bon haut-parleur");
		test.assertValueEqual(insert(test, POS, Direction.UP, stack("copper_coil", 1)), 1L, "bobine");
		machine.select(Subcraft.id("assembling/mhb_4818"), null);
		test.assertTrue(count(machine, ModItems.PLYWOOD_PANEL) == 64 && count(machine, ModItems.KICK_DRIVER) == 1, "contenu détruit");
		var player = test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
		machine.select(Subcraft.id("assembling/hd15"), player);
		machine.select(Subcraft.id("assembling/mhb_4818"), player);
		test.assertTrue(count(machine, ModItems.KICK_DRIVER) == 0 && player.getInventory().countItem(ModItems.KICK_DRIVER) == 1
				&& count(machine, ModItems.PLYWOOD_PANEL) == 64, "le haut-parleur inutile doit revenir au joueur");
		test.succeed();
	}

	/** Entonnoir vanilla au-dessus et au-dessous, puis sortie automatique. */
	@GameTest(template = EMPTY_STRUCTURE, timeoutTicks = 400)
	public void hoppers(GameTestHelper test) {
		ProcessorBlockEntity machine = place(test, ModMachines.COIL_WINDER);
		power(test, POS);
		test.setBlock(POS.above(), Blocks.HOPPER);
		test.setBlock(POS.below(), Blocks.HOPPER);
		Container top = test.getBlockEntity(POS.above());
		Container bottom = test.getBlockEntity(POS.below());
		top.setItem(0, new ItemStack(Items.DIRT));
		top.setItem(1, new ItemStack(Items.COPPER_INGOT, 4));
		top.setItem(2, new ItemStack(Items.STICK));
		test.runAfterDelay(220, () -> {
			test.assertValueEqual(count(bottom, ModItems.COPPER_COIL), 4, "bobines dans l'entonnoir");
			test.assertValueEqual(count(top, Items.DIRT), 1, "terre");
			test.setBlock(POS.below(), Blocks.CHEST);
			machine.setItem(2, stack("copper_coil", 5));
		});
		test.runAfterDelay(240, () -> {
			test.assertValueEqual(machine.getItem(2).getCount(), 5, "sortie automatique éteinte");
			machine.setAutoOutput(true);
		});
		test.runAfterDelay(260, () -> {
			test.assertTrue(machine.getItem(2).isEmpty(), "sortie automatique");
			Container chest = test.getBlockEntity(POS.below());
			test.assertValueEqual(count(chest, ModItems.COPPER_COIL), 5, "bobines dans le coffre");
			test.succeed();
		});
	}

	@GameTest(template = EMPTY_STRUCTURE)
	public void generatorFuel(GameTestHelper test) {
		test.setBlock(POS, ModEnergy.GENERATOR);
		GeneratorBlockEntity generator = test.getBlockEntity(POS);
		test.assertValueEqual(insert(test, POS, Direction.UP, new ItemStack(Items.COAL, 5)), 5L, "charbon");
		test.assertValueEqual(insert(test, POS, Direction.NORTH, new ItemStack(Items.DIRT)), 0L, "terre");
		test.assertValueEqual(extract(test, POS, Direction.DOWN, new ItemStack(Items.COAL)), 0L, "charbon repris");
		generator.setItem(0, new ItemStack(Items.BUCKET));
		test.assertValueEqual(extract(test, POS, Direction.DOWN, new ItemStack(Items.BUCKET)), 1L, "seau vide");
		test.setBlock(POS.above(), Blocks.HOPPER);
		Container hopper = test.getBlockEntity(POS.above());
		hopper.setItem(0, new ItemStack(Items.COAL, 3));
		test.runAfterDelay(40, () -> {
			test.assertTrue(count(generator, Items.COAL) >= 2, "entonnoir vers le groupe");
			test.succeed();
		});
	}

	/** Coffre de matières premières -> bobineuse -> assembleuse -> caisson dans un coffre, sans intervention. */
	@GameTest(template = EMPTY_STRUCTURE, timeoutTicks = 700)
	public void fullChain(GameTestHelper test) {
		BlockPos winder = new BlockPos(2, 5, 3);
		BlockPos assembler = new BlockPos(2, 3, 3);
		test.setBlock(winder.above(2), Blocks.CHEST);
		test.setBlock(winder.above(), Blocks.HOPPER);
		ProcessorBlockEntity first = place(test, ModMachines.COIL_WINDER, winder);
		test.setBlock(winder.below(), Blocks.HOPPER);
		ProcessorBlockEntity second = place(test, ModMachines.ASSEMBLER, assembler);
		second.select(Subcraft.id("assembling/hd15"), null);
		second.setAutoOutput(true);
		// Second coffre, sur le côté : contreplaqué et haut-parleur.
		test.setBlock(assembler.east(), Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.WEST));
		test.setBlock(assembler.east().above(), Blocks.CHEST);
		test.setBlock(assembler.below(), Blocks.CHEST);
		power(test, winder);
		power(test, assembler);
		Container raw = test.getBlockEntity(winder.above(2));
		raw.setItem(0, new ItemStack(Items.COPPER_INGOT, 4));
		raw.setItem(1, new ItemStack(Items.STICK));
		Container parts = test.getBlockEntity(assembler.east().above());
		parts.setItem(0, stack("plywood_panel", 3));
		parts.setItem(1, stack("kick_driver", 1));
		test.succeedWhen(() -> {
			Container out = test.getBlockEntity(assembler.below());
			Item speaker = BuiltInRegistries.ITEM.get(Subcraft.id("hd15"));
			test.assertValueEqual(count(out, speaker), 1, "caisson dans le coffre");
			test.assertTrue(raw.isEmpty() && parts.isEmpty() && first.isEmpty(), "reste en route");
			test.assertValueEqual(count(second, ModItems.COPPER_COIL), 3, "bobines en trop dans l'assembleuse");
			test.assertEntityNotPresent(EntityType.ITEM);
		});
	}
}
