package fr.sbcr.energy;

import java.util.function.BiFunction;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.registry.FuelRegistry;
import net.fabricmc.fabric.api.screenhandler.v1.ExtendedScreenHandlerType;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

import team.reborn.energy.api.EnergyStorage;
import team.reborn.energy.api.base.InfiniteEnergyStorage;

import fr.sbcr.Subcraft;
import fr.sbcr.item.ModItems;
import fr.sbcr.music.SoundConfig;

/** Groupe, batterie, câbles et amplis. */
public final class ModEnergy {
	public static final Block GENERATOR = block("generator", new GeneratorBlock(metal()));
	public static final Block CREATIVE_GENERATOR = block("creative_generator",
			machine(metal(), new double[] {0, 0, 2, 16, 14, 14}, CreativeGeneratorBlockEntity::new));
	public static final Block TRUCK_BATTERY = block("truck_battery", new BatteryBlock(metal()));
	public static final Block POWER_CABLE = block("power_cable", new CableBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).strength(0.3F)
			.sound(SoundType.WOOL).noCollission().noOcclusion().dynamicShape().pushReaction(PushReaction.DESTROY)));
	public static final Block AMP_RACK = block("amp_rack", machine(metal(), new double[] {0, 0, 1, 16, 16, 15}, AmpBlockEntity::new));

	public static final BlockEntityType<GeneratorBlockEntity> GENERATOR_ENTITY = entity("generator", GeneratorBlockEntity::new, GENERATOR);
	public static final BlockEntityType<CreativeGeneratorBlockEntity> CREATIVE_GENERATOR_ENTITY = entity("creative_generator",
			CreativeGeneratorBlockEntity::new, CREATIVE_GENERATOR);
	public static final BlockEntityType<BatteryBlockEntity> BATTERY_ENTITY = entity("truck_battery", BatteryBlockEntity::new, TRUCK_BATTERY);
	public static final BlockEntityType<CableBlockEntity> CABLE_ENTITY = entity("power_cable", CableBlockEntity::new, POWER_CABLE);
	public static final BlockEntityType<AmpBlockEntity> AMP_ENTITY = entity("amp_rack", AmpBlockEntity::new, AMP_RACK);

	public static final MenuType<GeneratorMenu> GENERATOR_MENU = Registry.register(BuiltInRegistries.MENU, Subcraft.id("generator"),
			new MenuType<>(GeneratorMenu::new, FeatureFlags.VANILLA_SET));
	public static final MenuType<AmpMenu> AMP_MENU = Registry.register(BuiltInRegistries.MENU, Subcraft.id("amp_rack"),
			new ExtendedScreenHandlerType<>(AmpMenu::new, BlockPos.STREAM_CODEC));

	public static final SoundEvent ENGINE_SOUND = sound("machine.engine");
	public static final SoundEvent TRIP_SOUND = sound("machine.trip");
	public static final SoundEvent OVERLOAD_SOUND = sound("machine.overload");

	private ModEnergy() {
	}

	private static BlockBehaviour.Properties metal() {
		return BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3, 4).sound(SoundType.METAL).requiresCorrectToolForDrops().noOcclusion()
				.isSuffocating((state, level, pos) -> false).isViewBlocking((state, level, pos) -> false).pushReaction(PushReaction.BLOCK);
	}

	private static MachineBlock machine(BlockBehaviour.Properties properties, double[] box, BiFunction<BlockPos, BlockState, BlockEntity> entity) {
		return new MachineBlock(properties, box, copy -> machine(copy, box, entity), entity);
	}

	private static Block block(String name, Block block) {
		return Registry.register(BuiltInRegistries.BLOCK, Subcraft.id(name), block);
	}

	private static <T extends BlockEntity> BlockEntityType<T> entity(String name, BlockEntityType.BlockEntitySupplier<T> supplier, Block block) {
		return Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, Subcraft.id(name), BlockEntityType.Builder.of(supplier, block).build(null));
	}

	private static SoundEvent sound(String name) {
		return Registry.register(BuiltInRegistries.SOUND_EVENT, Subcraft.id(name), SoundEvent.createVariableRangeEvent(Subcraft.id(name)));
	}

	private static void item(String name, BlockItem item) {
		Registry.register(BuiltInRegistries.ITEM, Subcraft.id(name), item);
	}

	/** Après SoundConfig.init, dont dépendent les durées et les réserves, et après WallManager.init. */
	public static void init() {
		item("generator", new BlockItem(GENERATOR, new Item.Properties()));
		item("creative_generator", new BlockItem(CREATIVE_GENERATOR, new Item.Properties().rarity(Rarity.EPIC)));
		item("truck_battery", new BatteryItem(TRUCK_BATTERY, new Item.Properties().stacksTo(1)));
		item("power_cable", new BlockItem(POWER_CABLE, new Item.Properties()));
		item("amp_rack", new BlockItem(AMP_RACK, new Item.Properties()));
		FuelRegistry.INSTANCE.add(ModItems.FUEL_CAN, SoundConfig.get().energie.duree_bidon);

		EnergyStorage.SIDED.registerForBlockEntity((generator, side) -> generator.storage(), GENERATOR_ENTITY);
		EnergyStorage.SIDED.registerForBlockEntity((generator, side) -> InfiniteEnergyStorage.INSTANCE, CREATIVE_GENERATOR_ENTITY);
		EnergyStorage.SIDED.registerForBlockEntity((battery, side) -> battery.storage(), BATTERY_ENTITY);
		EnergyStorage.SIDED.registerForBlockEntity((amp, side) -> amp.storage(), AMP_ENTITY);

		PayloadTypeRegistry.playS2C().register(NetworkSheetPayload.TYPE, NetworkSheetPayload.CODEC);
		PowerManager.init();
	}
}
