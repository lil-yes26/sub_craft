package fr.sbcr.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import fr.sbcr.block.SpeakerBlock;
import fr.sbcr.music.Voice;
import fr.sbcr.wall.Decibels;
import fr.sbcr.wall.SpeakerVolume;
import fr.sbcr.wall.Tier;
import fr.sbcr.wall.WallSound;

/**
 * Effets visuels d'un mur qui joue : vibrations, poussière et caméra. Rien ne bouge dans le monde. Un caisson qui vibre est
 * retiré du maillage du chunk et dessiné à chaque image par {@link SpeakerRenderer}, d'où la limite de nombre et de distance.
 */
public final class WallEffects {
	private static final int CHOOSE_TICKS = 10;
	/** Un caisson qui ne vibre plus reste dessiné le temps que le chunk soit refait. */
	private static final int LINGER_TICKS = 20;
	private static final int MAX_DUSTY = 12;
	private static final float MAX_PIXELS = 0.4F;
	private static final float MAX_DEGREES = 0.35F;

	/** Caisson dessiné à part ; deck null quand il est en train de rejoindre le chunk. */
	private record Shaken(TurntableDeck deck, Voice voice, float strength, int since) {
	}

	private static final Map<BlockPos, Shaken> SHAKEN = new HashMap<>();
	/** Lu par les fils qui construisent les chunks. */
	private static final Set<BlockPos> HIDDEN = ConcurrentHashMap.newKeySet();
	private static final Map<TurntableDeck, Boolean> ON_BEAT = new HashMap<>();
	private static int ticks;

	private WallEffects() {
	}

	/** Vrai si le chunk ne doit pas contenir ce caisson. */
	static boolean isHidden(BlockPos pos) {
		return !HIDDEN.isEmpty() && HIDDEN.contains(pos);
	}

	static int shakenCount() {
		return HIDDEN.size();
	}

	static void clear() {
		SHAKEN.clear();
		HIDDEN.clear();
		ON_BEAT.clear();
	}

	static void tick(Minecraft client) {
		if (client.level == null) {
			clear();
			return;
		}

		if (++ticks % CHOOSE_TICKS == 0) {
			choose(client);
		}

		SHAKEN.entrySet().removeIf(entry -> entry.getValue().deck == null && ticks - entry.getValue().since > LINGER_TICKS);
		ON_BEAT.keySet().removeIf(deck -> !deck.isHeard());

		for (TurntableDeck deck : TurntableAudio.decks()) {
			if (deck.isHeard()) {
				float punch = deck.punch(Voice.BASS);
				boolean beat = punch > 0.4F;

				if (beat && !ON_BEAT.getOrDefault(deck, false) && ClientConfig.get().poussiere) {
					dust(client, deck);
				}

				ON_BEAT.put(deck, beat);
			}
		}
	}

	// ---- vibrations ----

	private static void choose(Minecraft client) {
		record Candidate(BlockPos pos, Shaken shaken, double distance) {
		}

		ClientConfig config = ClientConfig.get();
		Vec3 camera = TurntableAudio.ear(client);
		List<Candidate> candidates = new ArrayList<>();

		if (config.vibration_caissons) {
			for (TurntableDeck deck : TurntableAudio.decks()) {
				if (!deck.isHeard()) {
					continue;
				}

				for (WallSound wall : deck.turntable.getWalls()) {
					for (Voice voice : Voice.ALL) {
						for (BlockPos pos : wall.speakers(voice)) {
							double distance = Math.sqrt(pos.distToCenterSqr(camera));
							// Un caisson déjà animé est gardé un peu plus loin : moins de chunks à refaire quand on marche.
							double favored = HIDDEN.contains(pos) ? distance - 4 : distance;

							if (favored <= config.distance_effets && client.level.getBlockState(pos).getBlock() instanceof SpeakerBlock) {
								float strength = wall.gains()[voice.ordinal()] * (voice == Voice.HEAD ? 0.4F : 1);
								candidates.add(new Candidate(pos, new Shaken(deck, voice, strength, ticks), favored));
							}
						}
					}
				}
			}
		}

		candidates.sort(Comparator.comparingDouble(Candidate::distance));
		Set<BlockPos> wanted = new HashSet<>();
		candidates.stream().limit(config.caissons_animes_max).forEach(candidate -> {
			wanted.add(candidate.pos);
			SHAKEN.put(candidate.pos, candidate.shaken);

			if (HIDDEN.add(candidate.pos)) {
				rebuild(client, candidate.pos);
			}
		});
		HIDDEN.removeIf(pos -> {
			if (wanted.contains(pos)) {
				return false;
			}

			SHAKEN.put(pos, new Shaken(null, Voice.HEAD, 0, ticks));
			return true;
		});
		SHAKEN.forEach((pos, shaken) -> {
			if (shaken.deck == null && shaken.since == ticks) {
				rebuild(client, pos);
			}
		});
	}

	private static void rebuild(Minecraft client, BlockPos pos) {
		client.levelRenderer.setSectionDirty(SectionPos.blockToSectionCoord(pos.getX()), SectionPos.blockToSectionCoord(pos.getY()),
				SectionPos.blockToSectionCoord(pos.getZ()));
	}

	/** Décalage à dessiner, en blocs, ou null si ce caisson est dans le chunk. */
	static Vec3 shake(BlockPos pos, BlockState state) {
		Shaken shaken = SHAKEN.get(pos);

		if (shaken == null) {
			return null;
		}

		if (shaken.deck == null) {
			return Vec3.ZERO;
		}

		float punch = shaken.deck.punch(shaken.voice == Voice.HEAD ? Voice.KICK : shaken.voice) * shaken.strength;
		double time = System.nanoTime() / 1.0E9 + (pos.hashCode() & 63);
		Direction front = state.getValue(HorizontalDirectionalBlock.FACING);
		double push = MAX_PIXELS / 16 * punch * Math.sin(time * 95);
		double side = MAX_PIXELS / 48 * punch * Math.sin(time * 71);
		return new Vec3(front.getStepX() * push + front.getStepZ() * side, 0, front.getStepZ() * push + front.getStepX() * side);
	}

	// ---- poussière ----

	private static void dust(Minecraft client, TurntableDeck deck) {
		Vec3 camera = TurntableAudio.ear(client);
		double reach = ClientConfig.get().distance_effets;

		for (WallSound wall : deck.turntable.getWalls()) {
			if (wall.tier().compareTo(Tier.FREE_PARTY) < 0 || wall.gains()[Voice.BASS.ordinal()] <= 0 || deck.turntable.isMuted(Voice.BASS)) {
				continue;
			}

			wall.speakers(Voice.BASS).stream().filter(pos -> pos.distToCenterSqr(camera) < reach * reach)
					.sorted(Comparator.comparingDouble(pos -> pos.distToCenterSqr(camera))).limit(MAX_DUSTY).forEach(pos -> dust(client.level, pos));
		}
	}

	private static void dust(Level level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);

		if (!(state.getBlock() instanceof SpeakerBlock block)) {
			return;
		}

		SpeakerVolume volume = block.volume(state, SpeakerBlock.offset(level, pos), pos);
		Direction front = state.getValue(HorizontalDirectionalBlock.FACING);
		double depth = front.getAxis() == Direction.Axis.X ? volume.halfX() : volume.halfZ();
		double x = volume.x() + front.getStepX() * (depth + 0.4);
		double z = volume.z() + front.getStepZ() * (depth + 0.4);
		double bottom = volume.y() - volume.halfY();
		BlockPos ground = BlockPos.containing(x, bottom - 0.05, z);
		BlockState floor = level.getBlockState(ground);

		// Seulement les subs posés au sol, avec de la place devant eux.
		if (!floor.isFaceSturdy(level, ground, Direction.UP) || floor.getBlock() instanceof SpeakerBlock || !level.getBlockState(ground.above()).canBeReplaced()) {
			return;
		}

		RandomSource random = level.random;

		for (int i = 0; i < 4; i++) {
			double spread = (random.nextDouble() - 0.5) * 1.2;
			level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, floor), x + front.getStepZ() * spread, ground.getY() + 1.05, z + front.getStepX() * spread,
					front.getStepX() * 0.15, 0.08, front.getStepZ() * 0.15);
		}
	}

	// ---- caméra ----

	/** Appelé à chaque image, avant le mouvement de marche du jeu. */
	public static void shakeCamera(PoseStack poses) {
		Minecraft client = Minecraft.getInstance();
		double setting = ClientConfig.get().tremblement_camera * client.options.screenEffectScale().get();

		if (setting <= 0 || client.level == null || client.isPaused()) {
			return;
		}

		Vec3 ear = TurntableAudio.ear(client);
		double strongest = 0;

		for (TurntableDeck deck : TurntableAudio.decks()) {
			if (!deck.isHeard() || deck.turntable.isMuted(Voice.BASS)) {
				continue;
			}

			for (WallSound wall : deck.turntable.getWalls()) {
				if (wall.tier().compareTo(Tier.BIG_SOUND) < 0) {
					continue;
				}

				double distance = wall.speakers(Voice.BASS).stream().mapToDouble(pos -> pos.distToCenterSqr(ear)).min().orElse(Double.MAX_VALUE);
				double level = Decibels.atDistance(wall.bassLevel(), Math.sqrt(distance));
				strongest = Math.max(strongest, Mth.clamp((level - 100) / 20, 0, 1) * deck.punch(Voice.BASS));
			}
		}

		if (strongest > 0.02) {
			double time = System.nanoTime() / 1.0E9;
			float angle = (float) (MAX_DEGREES * strongest * setting);
			poses.mulPose(Axis.XP.rotationDegrees(angle * (float) Math.sin(time * 63)));
			poses.mulPose(Axis.ZP.rotationDegrees(angle * 0.7F * (float) Math.sin(time * 49)));
		}
	}
}
