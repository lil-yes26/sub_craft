package fr.sbcr.music;

import java.util.Optional;
import java.util.function.Supplier;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.registry.DynamicRegistries;

import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;

/**
 * Retrouve un morceau par son identifiant. Un vinyle ne garde que cet identifiant : si le morceau est retiré de la banque, le
 * vinyle reste dans le monde et devient un « Vinyle rayé ».
 */
public final class Tracks {
	private static volatile RegistryAccess server;
	private static volatile Supplier<RegistryAccess> client = () -> null;

	private Tracks() {
	}

	public static void init() {
		DynamicRegistries.registerSynced(Track.REGISTRY, Track.CODEC);
		ServerLifecycleEvents.SERVER_STARTING.register(starting -> server = starting.registryAccess());
		ServerLifecycleEvents.SERVER_STOPPED.register(stopped -> server = null);
	}

	/** Registres reçus du serveur, donnés par le client. */
	public static void setClient(Supplier<RegistryAccess> registries) {
		client = registries;
	}

	public static Optional<Track> get(ResourceLocation id) {
		RegistryAccess registries = server != null ? server : client.get();
		return id == null || registries == null ? Optional.empty()
				: registries.registry(Track.REGISTRY).flatMap(tracks -> tracks.getOptional(id));
	}
}
