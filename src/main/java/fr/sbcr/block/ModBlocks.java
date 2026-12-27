package fr.sbcr.block;

import java.util.Comparator;

import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

import fr.sbcr.Subcraft;
import fr.sbcr.block.SpeakerGeometry.Box;
import fr.sbcr.energy.ModEnergy;
import fr.sbcr.item.ModItems;
import fr.sbcr.machine.ModMachines;
import fr.sbcr.music.ModMusic;
import fr.sbcr.music.Track;
import fr.sbcr.music.VinylItem;

public final class ModBlocks {
	/** Caisson MHB-4818 (plan Marc.O Hornplans), 18 pouces, 122 x 61 x 76,2 cm en vrai. */
	public static final Block MHB_4818 = register("mhb_4818", new TallSpeakerBlock(speaker(), new Box(0, 0, -4, 16, 32, 16)));

	/** Caisson MTH-46LC (Marc.O Hornplans), 18 pouces, 92,3 x 56 x 80,6 cm en vrai, posé couché. */
	public static final Block MTH_46 = register("mth46", new WideSpeakerBlock(speaker(), new Box(2.8, 0, -7, 29.2, 16, 16)));

	/** Kick HD15 (Rog Mogale), 15 pouces, 47,2 x 57,8 x 57,8 cm en vrai. */
	public static final Block HD15 = register("hd15", new SpeakerBlock(speaker(), new Box(1.5, 0, 0, 14.5, 16, 16)));

	/** Kick HD215 (double HD15), 2 x 15 pouces, 47,2 x 116 x 59 cm en vrai. */
	public static final Block HD215 = register("hd215", new TallSpeakerBlock(speaker(), new Box(1.5, 0, -0.25, 14.5, 32, 16)));

	/** Tête MT-130 (Marc.O Hornplans), 12 pouces + moteur, 58,1 x 68,3 x 71,7 cm en vrai. */
	public static final Block MT_130 = register("mt130", new SpeakerBlock(speaker(), new Box(1.2, 0, -0.8, 14.8, 16, 16)));

	/** Tête trois voies T3V, 12 + 8 pouces + moteur, 43,9 x 85,7 x 46 cm en vrai. */
	public static final Block T3V = register("t3v", new TallSpeakerBlock(speaker(), new Box(2.25, 0, 4, 13.75, 22.5, 16)));

	public static final Block NEODYMIUM_ORE = registerOre("neodymium_ore", BlockBehaviour.Properties.ofFullCopy(Blocks.GOLD_ORE));
	public static final Block DEEPSLATE_NEODYMIUM_ORE = registerOre("deepslate_neodymium_ore",
			BlockBehaviour.Properties.ofFullCopy(Blocks.DEEPSLATE_GOLD_ORE));

	public static final BlockEntityType<SpeakerBlockEntity> SPEAKER_ENTITY = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE,
			Subcraft.id("speaker"), BlockEntityType.Builder.of(SpeakerBlockEntity::new, MHB_4818, MTH_46, HD15, HD215, MT_130, T3V).build(null));

	public static final CreativeModeTab TAB = Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, Subcraft.id("subcraft"),
			FabricItemGroup.builder()
					.title(Component.translatable("itemGroup.subcraft"))
					.icon(() -> new ItemStack(MHB_4818))
					.displayItems((parameters, output) -> {
						output.accept(MHB_4818);
						output.accept(MTH_46);
						output.accept(HD15);
						output.accept(HD215);
						output.accept(MT_130);
						output.accept(T3V);
						output.accept(ModMusic.TURNTABLE);
						output.accept(ModMachines.COIL_WINDER);
						output.accept(ModMachines.VINYL_PRESS);
						output.accept(ModMachines.ASSEMBLER);
						output.accept(ModEnergy.AMP_RACK);
						output.accept(ModEnergy.GENERATOR);
						output.accept(ModItems.FUEL_CAN);
						output.accept(ModEnergy.TRUCK_BATTERY);
						output.accept(ModEnergy.POWER_CABLE);
						output.accept(ModEnergy.CREATIVE_GENERATOR);
						output.accept(ModItems.SOUND_METER);
						output.accept(NEODYMIUM_ORE);
						output.accept(DEEPSLATE_NEODYMIUM_ORE);
						output.accept(ModItems.RAW_NEODYMIUM);
						output.accept(ModItems.NEODYMIUM_MAGNET);
						output.accept(ModItems.COPPER_COIL);
						output.accept(ModItems.SPEAKER_MEMBRANE);
						output.accept(ModItems.PLYWOOD_PANEL);
						output.accept(ModItems.BASS_DRIVER);
						output.accept(ModItems.KICK_DRIVER);
						output.accept(ModItems.COMPRESSION_DRIVER);
						output.accept(ModItems.RESONANCE_CRYSTAL);
						output.accept(ModItems.VINYL_PELLETS);
						output.accept(ModItems.BLANK_VINYL);
						parameters.holders().lookup(Track.REGISTRY).ifPresent(tracks -> tracks.listElementIds()
								.sorted(Comparator.comparing(ResourceKey::location)).forEach(track -> output.accept(VinylItem.of(track.location()))));
					})
					.build());

	private ModBlocks() {
	}

	private static BlockBehaviour.Properties speaker() {
		return BlockBehaviour.Properties.of()
				.mapColor(MapColor.COLOR_BLACK)
				.strength(2.5F, 3.0F)
				.sound(SoundType.WOOD)
				.noOcclusion()
				.dynamicShape()
				.isSuffocating((state, level, pos) -> false)
				.isViewBlocking((state, level, pos) -> false)
				.pushReaction(PushReaction.BLOCK);
	}

	private static Block register(String name, SpeakerBlock block) {
		Registry.register(BuiltInRegistries.BLOCK, Subcraft.id(name), block);
		Registry.register(BuiltInRegistries.ITEM, Subcraft.id(name), new SpeakerItem(block, new Item.Properties()));
		return block;
	}

	private static Block registerOre(String name, BlockBehaviour.Properties properties) {
		Block block = Registry.register(BuiltInRegistries.BLOCK, Subcraft.id(name), new Block(properties));
		Registry.register(BuiltInRegistries.ITEM, Subcraft.id(name), new BlockItem(block, new Item.Properties()));
		return block;
	}

	/** Charge la classe, ce qui enregistre les blocs. */
	public static void init() {
	}
}
