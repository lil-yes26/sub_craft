package fr.sbcr.world;

import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;

import fr.sbcr.Subcraft;

/** Ajoute les minerais aux biomes ; leur taille et leur hauteur sont dans data/subcraft/worldgen. */
public final class ModWorldGen {
	public static final ResourceKey<PlacedFeature> ORE_NEODYMIUM = ResourceKey.create(Registries.PLACED_FEATURE, Subcraft.id("ore_neodymium"));

	private ModWorldGen() {
	}

	public static void init() {
		BiomeModifications.addFeature(BiomeSelectors.foundInOverworld(), GenerationStep.Decoration.UNDERGROUND_ORES, ORE_NEODYMIUM);
	}
}
