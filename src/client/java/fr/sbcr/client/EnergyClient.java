package fr.sbcr.client;

import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;

import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;

import fr.sbcr.energy.ModEnergy;
import fr.sbcr.machine.ModMachines;

/** Tout ce que les machines demandent au client. */
public final class EnergyClient {
	private EnergyClient() {
	}

	public static void init() {
		CableModel.init();
		MachineSounds.init();
		BlockRenderLayerMap.INSTANCE.putBlocks(RenderType.cutout(), ModEnergy.GENERATOR, ModEnergy.CREATIVE_GENERATOR, ModEnergy.TRUCK_BATTERY,
				ModEnergy.AMP_RACK, ModMachines.COIL_WINDER, ModMachines.VINYL_PRESS, ModMachines.ASSEMBLER);
		ProcessorRenderer.loadModels();
		BlockEntityRenderers.register(ModMachines.PROCESSOR_ENTITY, ProcessorRenderer::new);
		MenuScreens.register(ModMachines.PROCESSOR_MENU, ProcessorScreen::new);
		BlockEntityRenderers.register(ModEnergy.GENERATOR_ENTITY, GeneratorRenderer::new);
		BlockEntityRenderers.register(ModEnergy.AMP_ENTITY, AmpRenderer::new);
		MenuScreens.register(ModEnergy.GENERATOR_MENU, GeneratorScreen::new);
		MenuScreens.register(ModEnergy.AMP_MENU, AmpScreen::new);
	}
}
