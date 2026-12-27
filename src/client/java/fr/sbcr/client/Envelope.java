package fr.sbcr.client;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;

import fr.sbcr.Subcraft;
import fr.sbcr.music.Voice;

/** Force des coups de basse et de kick au fil d'un morceau, préparée par buildMusic. */
final class Envelope {
	private static final Map<ResourceLocation, Envelope> CACHE = new HashMap<>();
	private static final Envelope NONE = new Envelope(new byte[0]);

	/** Les coups de basse, puis autant de valeurs pour le kick. */
	private final byte[] values;

	private Envelope(byte[] values) {
		this.values = values;
	}

	static void init() {
		ResourceManagerHelper.get(PackType.CLIENT_RESOURCES).registerReloadListener(new SimpleSynchronousResourceReloadListener() {
			@Override
			public ResourceLocation getFabricId() {
				return Subcraft.id("envelopes");
			}

			@Override
			public void onResourceManagerReload(ResourceManager manager) {
				CACHE.clear();
			}
		});
	}

	static Envelope of(ResourceLocation track) {
		return CACHE.computeIfAbsent(track, id -> Minecraft.getInstance().getResourceManager()
				.getResource(id.withPath(path -> "envelopes/" + path + ".bin")).map(resource -> {
					try (InputStream stream = resource.open()) {
						return new Envelope(stream.readAllBytes());
					} catch (IOException exception) {
						Subcraft.LOGGER.warn("Enveloppe illisible pour {} : {}", id, exception.getMessage());
						return NONE;
					}
				}).orElse(NONE));
	}

	/** Force d'un coup, de 0 à 1 ; position dans la boucle, de 0 à 1. */
	float at(double position, Voice voice) {
		int count = values.length / 2;

		if (count == 0 || voice == Voice.HEAD) {
			return 0;
		}

		double index = position * count;
		int first = (int) index;
		float fraction = (float) (index - first);
		int start = voice == Voice.BASS ? 0 : count;
		return ((values[start + first % count] & 255) * (1 - fraction) + (values[start + (first + 1) % count] & 255) * fraction) / 255;
	}
}
