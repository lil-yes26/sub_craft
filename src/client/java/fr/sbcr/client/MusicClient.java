package fr.sbcr.client;

import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;

import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;

import fr.sbcr.block.ModBlocks;
import fr.sbcr.music.ModMusic;

/** Tout ce que la platine demande au client. */
public final class MusicClient {
	private MusicClient() {
	}

	public static void init() {
		ClientConfig.init();
		VinylClient.init();
		SoundMeterClient.init();
		Envelope.init();
		TurntableRenderer.loadModel();
		TurntableAudio.init();
		BlockRenderLayerMap.INSTANCE.putBlock(ModMusic.TURNTABLE, RenderType.cutout());
		BlockEntityRenderers.register(ModMusic.TURNTABLE_ENTITY, TurntableRenderer::new);
		BlockEntityRenderers.register(ModBlocks.SPEAKER_ENTITY, SpeakerRenderer::new);
		MenuScreens.register(ModMusic.TURNTABLE_MENU, TurntableScreen::new);
	}
}
