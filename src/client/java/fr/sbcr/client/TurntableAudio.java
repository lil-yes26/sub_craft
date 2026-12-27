package fr.sbcr.client;

import java.util.Collection;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.Map;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientBlockEntityEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.ChannelAccess;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

import com.mojang.blaze3d.audio.Channel;
import com.mojang.blaze3d.audio.SoundBuffer;

import fr.sbcr.client.mixin.SoundBufferLibraryAccessor;
import fr.sbcr.client.mixin.SoundEngineAccessor;
import fr.sbcr.client.mixin.SoundManagerAccessor;
import fr.sbcr.music.MusicClock;
import fr.sbcr.music.SyncPayload;
import fr.sbcr.music.TurntableBlockEntity;

/** Fait jouer les platines chargées autour du joueur et libère la mémoire des morceaux qui ne servent plus. */
public final class TurntableAudio {
	/** Un morceau reste en mémoire ce temps après son dernier usage, en ticks. */
	private static final int KEEP_TICKS = 400;
	private static final Map<TurntableBlockEntity, TurntableDeck> DECKS = new IdentityHashMap<>();
	private static final Map<ResourceLocation, Integer> LAST_USE = new HashMap<>();
	private static int ticks;
	private static boolean musicPaused;

	private TurntableAudio() {
	}

	public static void init() {
		ClientBlockEntityEvents.BLOCK_ENTITY_LOAD.register((entity, level) -> {
			if (entity instanceof TurntableBlockEntity turntable) {
				DECKS.put(turntable, new TurntableDeck(turntable));
			}
		});
		ClientBlockEntityEvents.BLOCK_ENTITY_UNLOAD.register((entity, level) -> {
			TurntableDeck deck = entity instanceof TurntableBlockEntity ? DECKS.remove(entity) : null;

			if (deck != null) {
				deck.stop();
			}
		});
		ClientPlayNetworking.registerGlobalReceiver(SyncPayload.TYPE, (payload, context) -> {
			if (context.player().level().getBlockEntity(payload.pos()) instanceof TurntableBlockEntity turntable
					&& turntable.getSession() == payload.session()) {
				turntable.sync(payload.session(), payload.elapsed());
			}
		});
		ClientTickEvents.END_CLIENT_TICK.register(TurntableAudio::tick);
	}

	private static void tick(Minecraft client) {
		MusicClock.setPaused(client.isPaused());

		if (client.isPaused()) {
			return;
		}

		ticks++;

		for (Iterator<TurntableDeck> decks = DECKS.values().iterator(); decks.hasNext();) {
			TurntableDeck deck = decks.next();

			// Changement de dimension ou déconnexion : rien ne doit survivre à l'ancien monde.
			if (deck.turntable.isRemoved() || deck.turntable.getLevel() != client.level || client.level == null) {
				deck.stop();
				decks.remove();
			} else {
				deck.tick(client);
				deck.files().forEach(file -> LAST_USE.put(file, ticks));
			}
		}

		WallEffects.tick(client);

		if (ticks % 20 == 0) {
			forgetUnused();
		}

		pauseGameMusic(client);
	}

	static Collection<TurntableDeck> decks() {
		return DECKS.values();
	}

	static boolean canPlay(Minecraft client) {
		return client.options.getSoundSourceVolume(SoundSource.MASTER) > 0 && client.options.getSoundSourceVolume(SoundSource.RECORDS) > 0;
	}

	static SoundEngineAccessor engine() {
		SoundManager manager = Minecraft.getInstance().getSoundManager();
		return (SoundEngineAccessor) ((SoundManagerAccessor) manager).getSoundEngine();
	}

	/** Voie de sortie d'un son en cours, ou null. */
	static ChannelAccess.ChannelHandle handle(SoundInstance sound) {
		return engine().getInstanceToChannel().get(sound);
	}

	/** Le jeu garde pour toujours les sons chargés en mémoire ; pour des morceaux de plusieurs minutes, c'est trop. */
	private static void forgetUnused() {
		SoundEngineAccessor engine = engine();
		LAST_USE.entrySet().removeIf(entry -> {
			if (ticks - entry.getValue() < KEEP_TICKS) {
				return false;
			}

			var buffer = ((SoundBufferLibraryAccessor) engine.getSoundBuffers()).getCache().remove(entry.getKey());

			if (buffer != null) {
				buffer.thenAcceptAsync(SoundBuffer::discardAlBuffer, engine.getExecutor());
			}

			return true;
		});
	}

	/** Vrai si une platine s'entend : la musique d'ambiance attend. */
	public static boolean isHeard() {
		return DECKS.values().stream().anyMatch(TurntableDeck::isHeard);
	}

	private static void pauseGameMusic(Minecraft client) {
		boolean pause = isHeard();

		if (pause || musicPaused) {
			engine().getInstanceToChannel().forEach((sound, handle) -> {
				if (sound.getSource() == SoundSource.MUSIC) {
					handle.execute(pause ? Channel::pause : Channel::unpause);
				}
			});
		}

		musicPaused = pause;
	}

	/** Pour les essais : écart entre les voies et avec l'horloge, en millisecondes. */
	static String describe() {
		StringBuilder text = new StringBuilder();
		DECKS.values().forEach(deck -> text.append(deck.describe()).append(' '));
		return text + "fichiers=" + LAST_USE.size();
	}

	static Vec3 ear(Minecraft client) {
		return client.gameRenderer.getMainCamera().getPosition();
	}
}
