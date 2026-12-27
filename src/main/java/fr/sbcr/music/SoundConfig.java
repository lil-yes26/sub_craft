package fr.sbcr.music;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;

import net.fabricmc.loader.api.FabricLoader;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;

import fr.sbcr.Subcraft;

/** Réglages du son, dans config/subcraft.json. Ceux du serveur sont envoyés aux joueurs avec chaque platine. */
public final class SoundConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static SoundConfig instance = new SoundConfig();

	/** Distance maximale entre un caisson et sa platine, en blocs. */
	public double rayon_liaison = 16;
	/** Distances d'écoute, en blocs. */
	public float portee_basse = 64;
	public float portee_kick = 48;
	public float portee_tete = 32;
	public float portee_casque = 4;
	/** Volumes, de 0 à 1. */
	public float volume_basse = 1;
	public float volume_kick = 1;
	public float volume_tete = 1;
	public float volume_casque = 0.25F;

	public static SoundConfig get() {
		return instance;
	}

	public static void init() {
		Path path = FabricLoader.getInstance().getConfigDir().resolve("subcraft.json");

		try {
			if (Files.exists(path)) {
				SoundConfig read = GSON.fromJson(Files.readString(path), SoundConfig.class);
				instance = read == null ? instance : read;
				instance.clamp();
			}

			Files.writeString(path, GSON.toJson(instance) + "\n");
		} catch (IOException | JsonParseException exception) {
			Subcraft.LOGGER.warn("config/subcraft.json est illisible, réglages par défaut utilisés : {}", exception.getMessage());
		}
	}

	private void clamp() {
		rayon_liaison = Mth.clamp(rayon_liaison, 1, 64);
		portee_basse = Mth.clamp(portee_basse, 1, 256);
		portee_kick = Mth.clamp(portee_kick, 1, 256);
		portee_tete = Mth.clamp(portee_tete, 1, 256);
		portee_casque = Mth.clamp(portee_casque, 1, 64);
		volume_basse = Mth.clamp(volume_basse, 0, 1);
		volume_kick = Mth.clamp(volume_kick, 0, 1);
		volume_tete = Mth.clamp(volume_tete, 0, 1);
		volume_casque = Mth.clamp(volume_casque, 0, 1);
	}

	public float range(Voice voice) {
		return switch (voice) {
			case BASS -> portee_basse;
			case KICK -> portee_kick;
			case HEAD -> portee_tete;
		};
	}

	public float volume(Voice voice) {
		return switch (voice) {
			case BASS -> volume_basse;
			case KICK -> volume_kick;
			case HEAD -> volume_tete;
		};
	}

	CompoundTag save() {
		CompoundTag tag = new CompoundTag();
		tag.putFloat("bass_range", portee_basse);
		tag.putFloat("kick_range", portee_kick);
		tag.putFloat("head_range", portee_tete);
		tag.putFloat("headphone_range", portee_casque);
		tag.putFloat("bass_volume", volume_basse);
		tag.putFloat("kick_volume", volume_kick);
		tag.putFloat("head_volume", volume_tete);
		tag.putFloat("headphone_volume", volume_casque);
		return tag;
	}

	static SoundConfig load(CompoundTag tag) {
		SoundConfig config = new SoundConfig();
		config.portee_basse = tag.getFloat("bass_range");
		config.portee_kick = tag.getFloat("kick_range");
		config.portee_tete = tag.getFloat("head_range");
		config.portee_casque = tag.getFloat("headphone_range");
		config.volume_basse = tag.getFloat("bass_volume");
		config.volume_kick = tag.getFloat("kick_volume");
		config.volume_tete = tag.getFloat("head_volume");
		config.volume_casque = tag.getFloat("headphone_volume");
		config.clamp();
		return config;
	}
}
