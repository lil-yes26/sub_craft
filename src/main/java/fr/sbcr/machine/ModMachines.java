package fr.sbcr.machine;

import net.fabricmc.fabric.api.screenhandler.v1.ExtendedScreenHandlerType;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;

import team.reborn.energy.api.EnergyStorage;

import fr.sbcr.Subcraft;
import fr.sbcr.energy.ModEnergy;

/** Bobineuse, presse à vinyle et assembleuse. */
public final class ModMachines {
	public static final Block COIL_WINDER = block(MachineType.COIL_WINDER, new double[] {0, 0, 1, 16, 16, 15});
	public static final Block VINYL_PRESS = block(MachineType.VINYL_PRESS, new double[] {1, 0, 1, 15, 16, 15});
	public static final Block ASSEMBLER = block(MachineType.ASSEMBLER, new double[] {0, 0, 0, 16, 16, 16});

	public static final BlockEntityType<ProcessorBlockEntity> PROCESSOR_ENTITY = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE,
			Subcraft.id("machine"), BlockEntityType.Builder.of(ProcessorBlockEntity::new, COIL_WINDER, VINYL_PRESS, ASSEMBLER).build(null));
	public static final MenuType<ProcessorMenu> PROCESSOR_MENU = Registry.register(BuiltInRegistries.MENU, Subcraft.id("machine"),
			new ExtendedScreenHandlerType<>(ProcessorMenu::new, ProcessorMenu.Opening.CODEC));

	private ModMachines() {
	}

	private static Block block(MachineType machine, double[] box) {
		return Registry.register(BuiltInRegistries.BLOCK, Subcraft.id(machine.block()), new ProcessorBlock(ModEnergy.metal(), machine, box));
	}

	/** Bruit d'une machine qui travaille. */
	public static SoundEvent sound(MachineType machine) {
		return BuiltInRegistries.SOUND_EVENT.get(Subcraft.id("machine." + machine.block()));
	}

	/** Après SoundConfig.init, dont dépendent les réserves. */
	public static void init() {
		MachineType.register();

		for (Block block : new Block[] {COIL_WINDER, VINYL_PRESS, ASSEMBLER}) {
			String name = ((ProcessorBlock) block).machine().block();
			Registry.register(BuiltInRegistries.ITEM, Subcraft.id(name), new BlockItem(block, new Item.Properties()));
			Registry.register(BuiltInRegistries.SOUND_EVENT, Subcraft.id("machine." + name), SoundEvent.createVariableRangeEvent(Subcraft.id("machine." + name)));
		}

		EnergyStorage.SIDED.registerForBlockEntity((processor, side) -> side == null || processor.mode(side) == FaceMode.ENERGY ? processor.storage() : null,
				PROCESSOR_ENTITY);
	}
}
