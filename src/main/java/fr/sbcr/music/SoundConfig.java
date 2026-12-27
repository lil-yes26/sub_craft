package fr.sbcr.music;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;

import net.fabricmc.loader.api.FabricLoader;

import net.minecraft.util.Mth;

import fr.sbcr.Subcraft;
import fr.sbcr.energy.EnergyConfig;
import fr.sbcr.machine.MachineConfig;
import fr.sbcr.wall.WallConfig;

/** Réglages du son, dans config/subcraft.json. Ce sont ceux du serveur qui comptent. */
public final class SoundConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static SoundConfig instance = new SoundConfig();

	/** Distance maximale entre un caisson et sa platine, en blocs. */
	public double rayon_liaison = 16;
	/** Distances d'écoute d'une voie à 105 dB, en blocs ; elles suivent ensuite la puissance du mur. */
	public float portee_basse = 64;
	public float portee_kick = 48;
	public float portee_tete = 32;
	public float portee_casque = 4;
	/** Volumes, de 0 à 1. */
	public float volume_basse = 1;
	public float volume_kick = 1;
	public float volume_tete = 1;
	public float volume_casque = 0.25F;

	/** Détection et puissance des murs. */
	public WallConfig mur = new WallConfig();

	/** Groupes, câbles, amplis. */
	public EnergyConfig energie = new EnergyConfig();

	/** Bobineuse, presse, assembleuse. */
	public MachineConfig machines = new MachineConfig();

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
		mur = mur == null ? new WallConfig() : mur;
		mur.clamp();
		energie = energie == null ? new EnergyConfig() : energie;
		energie.clamp();
		machines = machines == null ? new MachineConfig() : machines;
		machines.clamp();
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
}
