package fr.sbcr;

import net.fabricmc.api.ModInitializer;

import net.minecraft.resources.ResourceLocation;

import fr.sbcr.block.ModBlocks;
import fr.sbcr.block.SpeakerPayload;
import fr.sbcr.item.ModItems;
import fr.sbcr.music.ModMusic;
import fr.sbcr.world.ModLoot;
import fr.sbcr.world.ModWorldGen;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class Subcraft implements ModInitializer {
	public static final String MOD_ID = "subcraft";

	// This logger is used to write text to the console and the log file.
	// It is considered best practice to use your mod id as the logger's name.
	// That way, it's clear which mod wrote info, warnings, and errors.
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		// This code runs as soon as Minecraft is in a mod-load-ready state.
		// However, some things (like resources) may still be uninitialized.
		// Proceed with mild caution.

		ModBlocks.init();
		ModItems.init();
		ModMusic.init();
		ModWorldGen.init();
		ModLoot.init();
		SpeakerPayload.init();
	}

	public static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
	}
}
