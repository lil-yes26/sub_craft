package fr.sbcr.client;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

import org.lwjgl.openal.AL10;
import org.lwjgl.openal.AL11;

import com.mojang.blaze3d.audio.Channel;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.sounds.ChannelAccess;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import fr.sbcr.block.SpeakerBlock;
import fr.sbcr.client.mixin.ChannelAccessor;
import fr.sbcr.client.mixin.ChannelHandleAccessor;
import fr.sbcr.energy.PowerStatus;
import fr.sbcr.item.ModItems;
import fr.sbcr.music.MusicClock;
import fr.sbcr.music.Track;
import fr.sbcr.music.TurntableBlockEntity;
import fr.sbcr.music.Voice;
import fr.sbcr.wall.WallSound;

/**
 * Son d'une platine : trois sources, une par voie, qui jouent la même boucle au même endroit. Une voie coupée ou sans caisson
 * continue en silence, elle reste donc calée.
 */
final class TurntableDeck {
	/** Décalage avec l'horloge du serveur à partir duquel on saute au bon endroit, en secondes. */
	private static final double MAX_CLOCK_ERROR = 0.08;
	/** Décalage entre deux voies à partir duquel on les relance ensemble. */
	private static final double MAX_VOICE_ERROR = 0.005;
	private static final int RETRY_TICKS = 20;

	final TurntableBlockEntity turntable;
	private final TurntableSound[] sounds = new TurntableSound[3];
	private final Vec3[] positions = new Vec3[3];
	private final float[] volumes = new float[3];
	private ResourceLocation track;
	private int session;
	private int retry;
	private boolean started;
	private int age;
	private int centersAge;
	private List<WallSound> centersOf;
	private final Map<WallSound, List<List<Vec3>>> centers = new IdentityHashMap<>();

	/** Écrits par le fil du son. Un nouvel objet à chaque lancement : un message en retard ne touche pas la lecture suivante. */
	private static final class Sync {
		private volatile boolean aligned;
		private volatile double clockError;
		private volatile double bassError;
		private volatile double kickError;
	}

	private Sync sync = new Sync();

	TurntableDeck(TurntableBlockEntity turntable) {
		this.turntable = turntable;
	}

	/** Fichiers utilisés en ce moment. */
	List<ResourceLocation> files() {
		return started ? Stream.of(sounds).map(TurntableSound::getSound).filter(sound -> sound != null).map(Sound::getPath).toList() : List.of();
	}

	boolean isHeard() {
		return started && sync.aligned && Math.max(volumes[0], Math.max(volumes[1], volumes[2])) > 0.01F;
	}

	/** Force du coup en cours, de 0 à 1, d'après le vrai morceau ; 0 si la voie est coupée ou ne s'entend pas. */
	float punch(Voice voice) {
		Track data = turntable.track().orElse(null);
		return data == null || track == null || !isHeard() || turntable.isMuted(voice) ? 0
				: Envelope.of(track).at(turntable.elapsed() % data.length() / data.length(), voice);
	}

	void stop() {
		if (started) {
			for (TurntableSound sound : sounds) {
				Minecraft.getInstance().getSoundManager().stop(sound);
			}

			started = false;
		}
	}

	void tick(Minecraft client) {
		age++;
		Track data = turntable.track().orElse(null);
		ResourceLocation id = turntable.getVinyl().get(ModItems.TRACK);

		if (!turntable.isPlaying() || data == null || !TurntableAudio.canPlay(client) || !isNear(client)) {
			stop();
			retry = 0;
			return;
		}

		if (started && (session != turntable.getSession() || !id.equals(track))) {
			stop();
		}

		// Rechargement des ressources, carte son changée, volume remis : le jeu a retiré nos sources.
		if (started && !Stream.of(sounds).allMatch(client.getSoundManager()::isActive)) {
			stop();
			retry = RETRY_TICKS;
		}

		if (!started) {
			if (retry-- > 0) {
				return;
			}

			start(client, id);
			return;
		}

		mix(client);
		keepInTime(data.length());
	}

	private boolean isNear(Minecraft client) {
		Vec3 ear = TurntableAudio.ear(client);

		for (Voice voice : Voice.ALL) {
			Source source = loudest(voice, ear);

			if (source != null && source.position.distanceTo(ear) < source.range + (started ? 6 : 3)) {
				return true;
			}
		}

		return false;
	}

	private boolean isHeadphone() {
		// Un mur sans courant ne compte pas : la platine joue au casque et reste calée.
		return turntable.getWalls().stream().noneMatch(wall -> wall.status().canPlay());
	}

	/** Endroit d'où une voie s'entend le mieux. */
	private record Source(Vec3 position, float gain, float range) {
		float heard(Vec3 ear) {
			return gain * falloff(position.distanceTo(ear), range);
		}
	}

	/** Caisson le plus proche du mur qui s'entend le mieux ; la platine elle-même au casque ; null si la voie est absente. */
	private Source loudest(Voice voice, Vec3 ear) {
		if (isHeadphone()) {
			return new Source(Vec3.atCenterOf(turntable.getBlockPos()), turntable.getHeadphoneGain(), turntable.getHeadphoneRange());
		}

		Source best = null;

		for (WallSound wall : turntable.getWalls()) {
			Vec3 nearest = null;

			for (Vec3 center : centers(wall, voice)) {
				if (nearest == null || center.distanceToSqr(ear) < nearest.distanceToSqr(ear)) {
					nearest = center;
				}
			}

			if (nearest == null) {
				continue;
			}

			Source source = new Source(nearest, wall.gains()[voice.ordinal()] * (wall.status() == PowerStatus.OVERLOAD ? MachineSounds.OVERLOAD_MUSIC : 1),
					wall.ranges()[voice.ordinal()]);

			if (best == null || source.heard(ear) > best.heard(ear)
					|| source.heard(ear) == best.heard(ear) && nearest.distanceToSqr(ear) < best.position.distanceToSqr(ear)) {
				best = source;
			}
		}

		return best;
	}

	/** Centres des caissons d'une voie, relus chaque seconde : leur chunk peut arriver après la platine. */
	private List<Vec3> centers(WallSound wall, Voice voice) {
		if (centersOf != turntable.getWalls() || age - centersAge > 20) {
			centersOf = turntable.getWalls();
			centersAge = age;
			centers.clear();

			for (WallSound each : centersOf) {
				centers.put(each, each.speakers().stream().map(list -> list.stream().map(this::center).toList()).toList());
			}
		}

		return centers.get(wall).get(voice.ordinal());
	}

	private Vec3 center(BlockPos pos) {
		BlockState state = turntable.getLevel().getBlockState(pos);
		return state.getBlock() instanceof SpeakerBlock block ? block.volume(state, SpeakerBlock.offset(turntable.getLevel(), pos), pos).center()
				: Vec3.atCenterOf(pos);
	}

	private void start(Minecraft client, ResourceLocation id) {
		track = id;
		session = turntable.getSession();
		sync = new Sync();
		Vec3 ear = TurntableAudio.ear(client);

		for (Voice voice : Voice.ALL) {
			int i = voice.ordinal();
			Source source = loudest(voice, ear);
			positions[i] = source == null ? Vec3.atCenterOf(turntable.getBlockPos()) : source.position;
			volumes[i] = 0;
			sounds[i] = new TurntableSound(id, voice, positions[i]);
			client.getSoundManager().play(sounds[i]);
		}

		started = true;
	}

	private void mix(Minecraft client) {
		Vec3 ear = TurntableAudio.ear(client);
		Sync sync = this.sync;
		double common = 1 - Mth.clamp(Math.abs(sync.clockError) < 0.015 ? 0 : sync.clockError * 0.1, -0.0005, 0.0005);

		for (Voice voice : Voice.ALL) {
			int i = voice.ordinal();
			Source source = loudest(voice, ear);
			float wanted = 0;

			if (source != null) {
				positions[i] = positions[i].lerp(source.position, 0.15);

				if (sync.aligned && !turntable.isMuted(voice)) {
					double distance = positions[i].distanceTo(ear);
					wanted = source.gain * (isHeadphone() ? whisper(distance, source.range) : falloff(distance, source.range));
				}
			}

			volumes[i] += (wanted - volumes[i]) * 0.3F;

			if (Math.abs(volumes[i] - wanted) < 0.001F) {
				volumes[i] = wanted;
			}

			// Les trois fréquences d'échantillonnage ne tournent pas exactement pareil sur la carte son : une correction de
			// vitesse inaudible garde les graves en phase avec la tête.
			double error = voice == Voice.BASS ? sync.bassError : voice == Voice.KICK ? sync.kickError : 0;
			sounds[i].place(positions[i]);
			sounds[i].set(volumes[i], (float) (common * (1 - Mth.clamp(error * 0.5, -0.0003, 0.0003))));
		}
	}

	private static float falloff(double distance, float range) {
		double near = Mth.clamp(1 - (distance - 2) / Math.max(1, range - 2), 0, 1);
		return (float) Math.pow(near, 1.5);
	}

	/** Casque : encore audible à la portée, muet un bloc plus loin. */
	private static float whisper(double distance, float range) {
		return (float) Mth.clamp(Math.min(1.25 - distance / range, range + 1 - distance), 0, 1);
	}

	/** Lance les voies ensemble au bon endroit, puis surveille leur calage, sur le fil du son. */
	private void keepInTime(double length) {
		ChannelAccess.ChannelHandle[] handles = new ChannelAccess.ChannelHandle[3];

		for (int i = 0; i < 3; i++) {
			handles[i] = TurntableAudio.handle(sounds[i]);

			if (handles[i] == null) {
				return;
			}
		}

		Sync sync = this.sync;
		double start = turntable.getStart();
		handles[0].execute(first -> {
			int[] sources = new int[3];

			for (int i = 0; i < 3; i++) {
				Channel channel = ((ChannelHandleAccessor) handles[i]).getChannel();

				// Tant qu'un des trois fichiers n'est pas chargé, tout le monde attend en silence.
				if (channel == null || AL10.alGetSourcei(((ChannelAccessor) channel).getSource(), AL10.AL_BUFFER) == 0) {
					return;
				}

				sources[i] = ((ChannelAccessor) channel).getSource();
			}

			if (sync.aligned && !measure(sync, sources, start, length)) {
				return;
			}

			double position = Math.max(0, MusicClock.now() - start) % length;
			AL10.alSourcePausev(sources);

			for (int source : sources) {
				AL10.alSourcef(source, AL11.AL_SEC_OFFSET, (float) position);
			}

			AL10.alSourcePlayv(sources);
			AL10.alGetError(); // Ne pas laisser une erreur d'ici à la charge du jeu.
			sync.clockError = sync.bassError = sync.kickError = 0;
			sync.aligned = true;
		});
	}

	/** Vrai s'il faut relancer les voies. */
	private static boolean measure(Sync sync, int[] sources, double start, double length) {
		float before = AL10.alGetSourcef(sources[2], AL11.AL_SEC_OFFSET);
		float bass = AL10.alGetSourcef(sources[0], AL11.AL_SEC_OFFSET);
		float kick = AL10.alGetSourcef(sources[1], AL11.AL_SEC_OFFSET);
		float head = AL10.alGetSourcef(sources[2], AL11.AL_SEC_OFFSET);

		if (before != head) {
			return false; // La carte son a avancé pendant la mesure.
		}

		double clock = around(head - Math.max(0, MusicClock.now() - start) % length, length);
		sync.clockError += (clock - sync.clockError) * 0.1;
		sync.bassError = around(bass - head, length);
		sync.kickError = around(kick - head, length);
		return Math.abs(sync.clockError) > MAX_CLOCK_ERROR || Math.abs(sync.bassError) > MAX_VOICE_ERROR
				|| Math.abs(sync.kickError) > MAX_VOICE_ERROR;
	}

	/** Écart le plus court sur une boucle. */
	private static double around(double difference, double length) {
		return difference - length * Math.round(difference / length);
	}

	String describe() {
		return String.format(Locale.ROOT, "[%s lance=%b cale=%b vol=%.2f/%.2f/%.2f horloge=%.1fms basse=%.3fms kick=%.3fms murs=%d]", track, started, sync.aligned,
				volumes[0], volumes[1], volumes[2], sync.clockError * 1000, sync.bassError * 1000, sync.kickError * 1000, turntable.getWalls().size());
	}
}
