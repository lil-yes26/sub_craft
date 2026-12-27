package fr.sbcr.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientBlockEntityEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

import fr.sbcr.energy.GeneratorBlock;
import fr.sbcr.energy.GeneratorBlockEntity;
import fr.sbcr.energy.ModEnergy;
import fr.sbcr.energy.PowerStatus;
import fr.sbcr.music.Voice;
import fr.sbcr.wall.WallSound;

/** Moteurs des groupes et grésillement des murs en surcharge. */
public final class MachineSounds {
	private static final double ENGINE_RANGE = 20;
	private static final int MAX_ENGINES = 6;
	private static final float ENGINE_VOLUME = 0.55F;
	/** Volume du grésillement ; la musique baisse au même moment, le total ne monte donc jamais. */
	private static final float GRIT_VOLUME = 0.22F;
	static final float OVERLOAD_MUSIC = 0.8F;

	private static final Set<GeneratorBlockEntity> GENERATORS = new HashSet<>();
	private static final Map<BlockPos, Loop> ENGINES = new HashMap<>();
	private static Loop grit;

	private MachineSounds() {
	}

	/** Boucle dont le volume glisse vers sa cible, et qui s'arrête une fois muette. */
	private static final class Loop extends AbstractTickableSoundInstance {
		private float target;

		private Loop(SoundEvent sound, Vec3 position) {
			super(sound, SoundSource.BLOCKS, SoundInstance.createUnseededRandom());
			looping = true;
			delay = 0;
			volume = 0.01F;
			place(position);
		}

		private void place(Vec3 position) {
			x = position.x;
			y = position.y;
			z = position.z;
		}

		@Override
		public boolean canStartSilent() {
			return true;
		}

		@Override
		public void tick() {
			volume += (target - volume) * 0.25F;

			if (target == 0 && volume < 0.01F) {
				stop();
			}
		}
	}

	static void init() {
		ClientBlockEntityEvents.BLOCK_ENTITY_LOAD.register((entity, level) -> {
			if (entity instanceof GeneratorBlockEntity generator) {
				GENERATORS.add(generator);
			}
		});
		ClientBlockEntityEvents.BLOCK_ENTITY_UNLOAD.register((entity, level) -> GENERATORS.remove(entity));
		ClientTickEvents.END_CLIENT_TICK.register(MachineSounds::tick);
	}

	private static void tick(Minecraft client) {
		if (client.level == null || client.player == null) {
			GENERATORS.clear();
			ENGINES.clear();
			grit = null;
			return;
		}

		if (client.isPaused()) {
			return;
		}

		engines(client);
		overload(client);
	}

	private static void engines(Minecraft client) {
		Vec3 ear = TurntableAudio.ear(client);
		List<BlockPos> near = new ArrayList<>();

		for (GeneratorBlockEntity generator : GENERATORS) {
			if (generator.getLevel() == client.level && generator.getBlockState().getValue(GeneratorBlock.LIT)
					&& generator.getBlockPos().distToCenterSqr(ear) < ENGINE_RANGE * ENGINE_RANGE) {
				near.add(generator.getBlockPos());
			}
		}

		near.sort(Comparator.comparingDouble(pos -> pos.distToCenterSqr(ear)));
		Set<BlockPos> wanted = new HashSet<>(near.subList(0, Math.min(MAX_ENGINES, near.size())));
		ENGINES.values().removeIf(loop -> loop.isStopped() || !client.getSoundManager().isActive(loop));
		ENGINES.forEach((pos, loop) -> loop.target = wanted.contains(pos) ? volume(wanted.size()) : 0);

		for (BlockPos pos : wanted) {
			if (!ENGINES.containsKey(pos)) {
				Loop loop = new Loop(ModEnergy.ENGINE_SOUND, Vec3.atCenterOf(pos));
				loop.target = volume(wanted.size());
				ENGINES.put(pos, loop);
				client.getSoundManager().play(loop);
			}
		}
	}

	/** Plusieurs groupes ensemble ne deviennent pas assourdissants. */
	private static float volume(int engines) {
		return ENGINE_VOLUME / (float) Math.sqrt(engines);
	}

	private static void overload(Minecraft client) {
		Vec3 ear = TurntableAudio.ear(client);
		Vec3 nearest = null;
		float level = 0;

		for (TurntableDeck deck : TurntableAudio.decks()) {
			for (WallSound wall : deck.turntable.getWalls()) {
				if (wall.status() != PowerStatus.OVERLOAD || !deck.isHeard()) {
					continue;
				}

				for (Voice voice : Voice.ALL) {
					for (BlockPos pos : wall.speakers(voice)) {
						if (nearest == null || pos.distToCenterSqr(ear) < nearest.distanceToSqr(ear)) {
							nearest = Vec3.atCenterOf(pos);
							level = GRIT_VOLUME * (0.35F + 0.65F * Math.max(deck.punch(Voice.BASS), deck.punch(Voice.KICK)));
						}
					}
				}
			}
		}

		if (grit != null && (grit.isStopped() || !client.getSoundManager().isActive(grit))) {
			grit = null;
		}

		if (nearest != null && grit == null) {
			grit = new Loop(ModEnergy.OVERLOAD_SOUND, nearest);
			client.getSoundManager().play(grit);
		}

		if (grit != null) {
			grit.target = level;

			if (nearest != null) {
				grit.place(nearest);
			}
		}
	}

	/** Pour les essais. */
	static String describe() {
		return "moteurs=" + ENGINES.size() + " gresillement=" + (grit != null);
	}
}
