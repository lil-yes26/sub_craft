package fr.sbcr.client;

import net.fabricmc.api.ClientModInitializer;

public class SubcraftClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		SpeakerModel.init();
		SpeakerControls.init();
		SpeakerPreview.init();
		MusicClient.init();
		EnergyClient.init();
	}
}