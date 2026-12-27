package fr.sbcr.wall;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;

import fr.sbcr.block.ModBlocks;
import fr.sbcr.block.SpeakerBlock;
import fr.sbcr.music.Voice;

/** Voie de chaque caisson du mod. */
public final class SpeakerSpecs {
	private static final Map<Block, SpeakerSpec> SPECS = new HashMap<>();

	static {
		register(ModBlocks.MHB_4818, Voice.BASS);
		register(ModBlocks.MTH_46, Voice.BASS);
		register(ModBlocks.HD15, Voice.KICK);
		register(ModBlocks.HD215, Voice.KICK);
		register(ModBlocks.MT_130, Voice.HEAD);
		register(ModBlocks.T3V, Voice.HEAD);
	}

	private SpeakerSpecs() {
	}

	private static void register(Block block, Voice voice) {
		SPECS.put(block, new SpeakerSpec(BuiltInRegistries.BLOCK.getKey(block).getPath(), voice, ((SpeakerBlock) block).size()));
	}

	public static SpeakerSpec of(Block block) {
		return SPECS.get(block);
	}
}
