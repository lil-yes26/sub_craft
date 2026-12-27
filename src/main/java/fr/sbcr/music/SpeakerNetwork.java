package fr.sbcr.music;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerBlockEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerWorldEvents;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.Vec3;

import fr.sbcr.block.ModBlocks;
import fr.sbcr.block.SpeakerBlock;
import fr.sbcr.block.SpeakerBlockEntity;

/**
 * Caissons et platines chargés d'un monde. La liste suit les chargements, poses et casses : les liaisons ne sont recalculées que
 * quand quelque chose a changé.
 */
public final class SpeakerNetwork {
	private static final Map<Block, Voice> VOICES = Map.of(
			ModBlocks.MHB_4818, Voice.BASS, ModBlocks.MTH_46, Voice.BASS,
			ModBlocks.HD15, Voice.KICK, ModBlocks.HD215, Voice.KICK,
			ModBlocks.MT_130, Voice.HEAD, ModBlocks.T3V, Voice.HEAD);
	private static final int SYNC_TICKS = 100;
	private static final Map<ServerLevel, SpeakerNetwork> LEVELS = new HashMap<>();

	private final Map<BlockPos, SpeakerBlockEntity> speakers = new HashMap<>();
	/** Triées par position, pour que le choix soit stable en cas d'égalité. */
	private final Map<BlockPos, TurntableBlockEntity> turntables = new TreeMap<>();
	private boolean dirty;

	private SpeakerNetwork() {
	}

	public static void init() {
		ServerBlockEntityEvents.BLOCK_ENTITY_LOAD.register((entity, level) -> of(level).load(entity));
		ServerBlockEntityEvents.BLOCK_ENTITY_UNLOAD.register((entity, level) -> of(level).unload(entity));
		ServerChunkEvents.CHUNK_LOAD.register((level, chunk) -> wakeOldSpeakers(chunk));
		ServerTickEvents.END_WORLD_TICK.register(level -> of(level).tick(level));
		ServerWorldEvents.UNLOAD.register((server, level) -> LEVELS.remove(level));
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> LEVELS.clear());
	}

	private static SpeakerNetwork of(ServerLevel level) {
		return LEVELS.computeIfAbsent(level, key -> new SpeakerNetwork());
	}

	/** Un caisson a bougé sans changer de case. */
	public static void moved(Level level) {
		if (level instanceof ServerLevel server) {
			of(server).dirty = true;
		}
	}

	private void load(BlockEntity entity) {
		if (entity instanceof TurntableBlockEntity turntable) {
			turntables.put(entity.getBlockPos(), turntable);
			dirty = true;
		} else if (entity instanceof SpeakerBlockEntity speaker && entity.getBlockState().getBlock() instanceof SpeakerBlock block
				&& block.isMain(entity.getBlockState())) {
			speakers.put(entity.getBlockPos(), speaker);
			dirty = true;
		}
	}

	private void unload(BlockEntity entity) {
		dirty |= turntables.remove(entity.getBlockPos(), entity) | speakers.remove(entity.getBlockPos(), entity);
	}

	/** Les caissons posés avant l'arrivée de leur block entity n'en ont pas dans la sauvegarde : on la crée au chargement. */
	private static void wakeOldSpeakers(LevelChunk chunk) {
		LevelChunkSection[] sections = chunk.getSections();

		for (int i = 0; i < sections.length; i++) {
			if (sections[i].hasOnlyAir() || !sections[i].maybeHas(state -> state.getBlock() instanceof SpeakerBlock)) {
				continue;
			}

			int bottom = SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(i));

			for (int cell = 0; cell < 4096; cell++) {
				if (sections[i].getBlockState(cell & 15, cell >> 8, cell >> 4 & 15).getBlock() instanceof SpeakerBlock) {
					chunk.getBlockEntity(new BlockPos(chunk.getPos().getMinBlockX() + (cell & 15), bottom + (cell >> 8),
							chunk.getPos().getMinBlockZ() + (cell >> 4 & 15)));
				}
			}
		}
	}

	private void tick(ServerLevel level) {
		if (dirty) {
			dirty = false;
			link();
		}

		if (level.getServer().getTickCount() % SYNC_TICKS != 0) {
			return;
		}

		for (TurntableBlockEntity turntable : turntables.values()) {
			if (turntable.isPlaying()) {
				turntable.setChanged(); // Le temps écoulé sera à jour dans la sauvegarde.

				for (ServerPlayer player : PlayerLookup.tracking(turntable)) {
					ServerPlayNetworking.send(player, new SyncPayload(turntable.getBlockPos(), turntable.getSession(), turntable.elapsed()));
				}
			}
		}
	}

	/** Relie chaque caisson à la platine la plus proche. */
	private void link() {
		Map<TurntableBlockEntity, List<TurntableBlockEntity.Speaker>> links = new HashMap<>();
		turntables.values().forEach(turntable -> links.put(turntable, new ArrayList<>()));
		double radius = SoundConfig.get().rayon_liaison;

		for (SpeakerBlockEntity speaker : new TreeMap<>(speakers).values()) {
			BlockState state = speaker.getBlockState();
			Vec3 center = ((SpeakerBlock) state.getBlock()).center(state, speaker.getOffset(), speaker.getBlockPos());
			TurntableBlockEntity nearest = null;
			double best = radius * radius + 1.0E-6;

			for (TurntableBlockEntity turntable : turntables.values()) {
				double distance = center.distanceToSqr(Vec3.atCenterOf(turntable.getBlockPos()));

				if (nearest == null ? distance <= best : distance < best - 1.0E-6) {
					nearest = turntable;
					best = distance;
				}
			}

			if (nearest != null) {
				links.get(nearest).add(new TurntableBlockEntity.Speaker(VOICES.get(state.getBlock()), center));
			}
		}

		links.forEach(TurntableBlockEntity::setSpeakers);
	}
}
