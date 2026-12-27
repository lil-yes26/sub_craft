package fr.sbcr.client;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;

import net.fabricmc.loader.api.FabricLoader;

import net.minecraft.util.Mth;

import fr.sbcr.Subcraft;

/** Effets visuels, propres à chaque joueur, dans config/subcraft-client.json. */
public final class ClientConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static ClientConfig instance = new ClientConfig();

	/** De 0 (désactivé) à 1. L'option « Effets de distorsion » du jeu l'atténue aussi. */
	public double tremblement_camera = 1;
	public boolean vibration_caissons = true;
	public boolean poussiere = true;
	/** Distance des vibrations et de la poussière, en blocs. */
	public double distance_effets = 24;
	/** Nombre de caissons qui vibrent en même temps, les plus proches d'abord. */
	public int caissons_animes_max = 48;

	public static ClientConfig get() {
		return instance;
	}

	static void init() {
		Path path = FabricLoader.getInstance().getConfigDir().resolve("subcraft-client.json");

		try {
			if (Files.exists(path)) {
				ClientConfig read = GSON.fromJson(Files.readString(path), ClientConfig.class);
				instance = read == null ? instance : read;
			}

			instance.tremblement_camera = Mth.clamp(instance.tremblement_camera, 0, 1);
			instance.distance_effets = Mth.clamp(instance.distance_effets, 0, 64);
			instance.caissons_animes_max = Mth.clamp(instance.caissons_animes_max, 0, 256);
			Files.writeString(path, GSON.toJson(instance) + "\n");
		} catch (IOException | JsonParseException exception) {
			Subcraft.LOGGER.warn("config/subcraft-client.json est illisible, réglages par défaut utilisés : {}", exception.getMessage());
		}
	}
}
