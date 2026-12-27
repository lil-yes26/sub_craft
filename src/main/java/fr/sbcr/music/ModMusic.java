package fr.sbcr.music;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.screenhandler.v1.ExtendedScreenHandlerType;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

import fr.sbcr.Subcraft;
import fr.sbcr.energy.ModEnergy;
import fr.sbcr.machine.ModMachines;
import fr.sbcr.wall.SoundMeterItem;
import fr.sbcr.wall.WallManager;

/** Platine et tout ce qui fait sonner les caissons. */
public final class ModMusic {
	public static final Block TURNTABLE = Registry.register(BuiltInRegistries.BLOCK, Subcraft.id("turntable"),
			new TurntableBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).strength(2, 3).sound(SoundType.WOOD).noOcclusion()
					.pushReaction(PushReaction.BLOCK)));

	public static final BlockEntityType<TurntableBlockEntity> TURNTABLE_ENTITY = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE,
			Subcraft.id("turntable"), BlockEntityType.Builder.of(TurntableBlockEntity::new, TURNTABLE).build(null));

	public static final MenuType<TurntableMenu> TURNTABLE_MENU = Registry.register(BuiltInRegistries.MENU, Subcraft.id("turntable"),
			new ExtendedScreenHandlerType<>(TurntableMenu::new, BlockPos.STREAM_CODEC));

	private ModMusic() {
	}

	public static void init() {
		Registry.register(BuiltInRegistries.ITEM, Subcraft.id("turntable"), new BlockItem(TURNTABLE, new Item.Properties()));
		PayloadTypeRegistry.playS2C().register(SyncPayload.TYPE, SyncPayload.CODEC);
		SoundConfig.init();
		Tracks.init();
		RandomVinylFunction.init();
		SubcraftCommand.init();
		WallManager.init();
		SoundMeterItem.init();
		ModEnergy.init();
		ModMachines.init();
	}
}
