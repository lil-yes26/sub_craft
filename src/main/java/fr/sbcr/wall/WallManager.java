package fr.sbcr.wall;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Stream;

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
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.Vec3;

import fr.sbcr.block.SpeakerBlock;
import fr.sbcr.block.SpeakerBlockEntity;
import fr.sbcr.energy.WallSupply;
import fr.sbcr.music.SoundConfig;
import fr.sbcr.music.SyncPayload;
import fr.sbcr.music.TurntableBlockEntity;
import fr.sbcr.music.Voice;

/**
 * Murs et platines d'un monde. Les poses, casses, déplacements et chargements sont notés au passage, puis traités une seule fois
 * à la fin du tick. Un caisson dont le chunk se décharge reste compté tant qu'une partie de son mur est chargée.
 */
public final class WallManager {
	private static final int SYNC_TICKS = 100;
	private static final Map<ServerLevel, WallManager> LEVELS = new HashMap<>();

	private final ServerLevel level;
	private final SpeakerGraph graph = new SpeakerGraph(config().tolerance_contact_pixels / 16, config().caissons_max_par_mur);
	private final Map<Integer, Wall> walls = new TreeMap<>();
	private final Map<BlockPos, SpeakerBlockEntity> loaded = new HashMap<>();
	private final Set<BlockPos> gone = new HashSet<>();
	/** Triées par position, pour que le choix soit stable en cas d'égalité. */
	private final Map<BlockPos, TurntableBlockEntity> turntables = new TreeMap<>();
	private final Set<BlockPos> playing = new HashSet<>();
	/** Machines bruyantes, hors des murs. */
	private final Map<BlockPos, Double> noises = new HashMap<>();
	private boolean relink;

	private WallManager(ServerLevel level) {
		this.level = level;
	}

	public static void init() {
		ServerBlockEntityEvents.BLOCK_ENTITY_LOAD.register((entity, level) -> of(level).load(entity));
		ServerBlockEntityEvents.BLOCK_ENTITY_UNLOAD.register((entity, level) -> of(level).unload(entity));
		ServerChunkEvents.CHUNK_LOAD.register((level, chunk) -> wakeOldSpeakers(chunk));
		ServerTickEvents.END_WORLD_TICK.register(level -> of(level).tick());
		ServerWorldEvents.UNLOAD.register((server, level) -> LEVELS.remove(level));
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> LEVELS.clear());
		WallMilestones.init();
	}

	private static WallConfig config() {
		return SoundConfig.get().mur;
	}

	static WallManager of(ServerLevel level) {
		return LEVELS.computeIfAbsent(level, WallManager::new);
	}

	/** Un caisson a changé de décalage ou d'angle. */
	public static void moved(Level level, SpeakerBlockEntity speaker) {
		if (level instanceof ServerLevel server) {
			of(server).load(speaker);
		}
	}

	// ---- ce qui a changé ----

	private void load(BlockEntity entity) {
		if (entity instanceof TurntableBlockEntity turntable) {
			turntables.put(entity.getBlockPos(), turntable);
			relink = true;
		} else if (entity instanceof SpeakerBlockEntity speaker) {
			loaded.put(entity.getBlockPos(), speaker);
		}
	}

	private void unload(BlockEntity entity) {
		if (entity instanceof TurntableBlockEntity) {
			relink |= turntables.remove(entity.getBlockPos(), entity);
		} else if (entity instanceof SpeakerBlockEntity) {
			loaded.remove(entity.getBlockPos(), entity);
			gone.add(entity.getBlockPos());
		}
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

	private boolean isLoaded(BlockPos pos) {
		return level.getChunkSource().getChunkNow(SectionPos.blockToSectionCoord(pos.getX()), SectionPos.blockToSectionCoord(pos.getZ())) != null;
	}

	private void tick() {
		if (!loaded.isEmpty() || !gone.isEmpty()) {
			readSpeakers();
			regroup();
		}

		if (relink) {
			relink = false;
			List.copyOf(walls.values()).forEach(this::link);
			turntables.values().forEach(TurntableBlockEntity::sendUpdate);
		}

		watchMusic();

		if (level.getServer().getTickCount() % SYNC_TICKS == 0) {
			sendClocks();
		}
	}

	private void readSpeakers() {
		Set<SpeakerGraph.Group> asleep = new HashSet<>();

		for (BlockPos pos : gone) {
			if (loaded.containsKey(pos)) {
				continue; // Remplacé dans le même tick.
			}

			if (isLoaded(pos)) {
				graph.remove(pos);
			} else if (graph.group(pos) != null) {
				asleep.add(graph.group(pos));
			}
		}

		loaded.forEach((pos, speaker) -> {
			BlockState state = speaker.getBlockState();

			if (!speaker.isRemoved() && state.getBlock() instanceof SpeakerBlock block && block.isMain(state)) {
				graph.put(pos, SpeakerSpecs.of(block), block.volume(state, speaker.getOffset(), pos), speaker.getReached());
			} else {
				graph.remove(pos);
			}
		});
		gone.clear();
		loaded.clear();

		for (SpeakerGraph.Group group : asleep) {
			if (group.nodes().stream().noneMatch(node -> isLoaded(node.pos))) {
				group.nodes().forEach(node -> graph.remove(node.pos));
			}
		}
	}

	private void regroup() {
		SpeakerGraph.Changes changes = graph.update();

		for (int id : changes.removed()) {
			Wall wall = walls.remove(id);

			if (wall != null) {
				refresh(wall);
				SoundSystem.WALL_REMOVED.invoker().onWallRemoved(level, id);
			}
		}

		for (SpeakerGraph.Group group : changes.changed()) {
			List<Wall.Speaker> speakers = group.nodes().stream().map(node -> new Wall.Speaker(node.pos, node.spec, node.volume)).toList();
			WallPower power = WallPower.of(speakers.stream().map(Wall.Speaker::spec).toList(), config());
			Wall wall = new Wall(group.id(), speakers, power, Tier.of(power.total(), config()), Optional.empty(), group.full());
			Wall before = walls.get(wall.id());
			wall = wall.linkedTo(nearestTurntable(wall));
			walls.put(wall.id(), wall);

			if (before != null) {
				refresh(before);
			}

			refresh(wall);
			SoundSystem.WALL_CHANGED.invoker().onWallChanged(level, wall);
		}
	}

	// ---- platines ----

	private void link(Wall wall) {
		BlockPos turntable = nearestTurntable(wall);

		if (!Optional.ofNullable(turntable).equals(wall.turntable())) {
			Wall linked = wall.linkedTo(turntable);
			walls.put(wall.id(), linked);
			SoundSystem.WALL_CHANGED.invoker().onWallChanged(level, linked);
		}
	}

	/** Platine la plus proche d'un caisson du mur, dans le rayon ; à égalité, la première par position. */
	private BlockPos nearestTurntable(Wall wall) {
		BlockPos nearest = null;
		double best = SoundConfig.get().rayon_liaison + 1.0E-6;

		for (BlockPos pos : turntables.keySet()) {
			Vec3 center = Vec3.atCenterOf(pos);
			double distance = Double.POSITIVE_INFINITY;

			for (Wall.Speaker speaker : wall.speakers()) {
				distance = Math.min(distance, speaker.volume().center().distanceTo(center));
			}

			if (nearest == null ? distance <= best : distance < best - 1.0E-6) {
				nearest = pos;
				best = distance;
			}
		}

		return nearest;
	}

	private void refresh(Wall wall) {
		wall.turntable().map(turntables::get).ifPresent(TurntableBlockEntity::sendUpdate);
	}

	private void watchMusic() {
		if (turntables.isEmpty() && playing.isEmpty()) {
			return;
		}

		for (BlockPos pos : List.copyOf(playing)) {
			TurntableBlockEntity turntable = turntables.get(pos);

			if (turntable == null || !turntable.isPlaying()) {
				playing.remove(pos);
				SoundSystem.MUSIC_STOPPED.invoker().onMusicStopped(level, pos);
			}
		}

		for (TurntableBlockEntity turntable : List.copyOf(turntables.values())) {
			if (turntable.isPlaying() && playing.add(turntable.getBlockPos())) {
				SoundSystem.MUSIC_STARTED.invoker().onMusicStarted(level, turntable);
			}
		}
	}

	private void sendClocks() {
		for (TurntableBlockEntity turntable : turntables.values()) {
			if (turntable.isPlaying()) {
				turntable.setChanged(); // Le temps écoulé sera à jour dans la sauvegarde.

				for (ServerPlayer player : PlayerLookup.tracking(turntable)) {
					ServerPlayNetworking.send(player, new SyncPayload(turntable.getBlockPos(), turntable.getSession(), turntable.elapsed()));
				}
			}
		}
	}

	// ---- lecture ----

	List<Wall> walls() {
		return List.copyOf(walls.values());
	}

	List<Wall> walls(BlockPos turntable) {
		return walls.values().stream().filter(wall -> wall.turntable().filter(turntable::equals).isPresent()).toList();
	}

	Optional<Wall> wall(BlockPos mainPos) {
		SpeakerGraph.Group group = graph.group(mainPos);
		return group == null ? Optional.empty() : Optional.ofNullable(walls.get(group.id()));
	}

	/** Palier déjà fêté par ce mur, lu sur ses caissons. */
	Tier reached(Wall wall) {
		return Tier.byOrdinal(wall.speakers().stream().map(speaker -> graph.get(speaker.pos())).mapToInt(node -> node == null ? 0 : node.reached).max().orElse(0));
	}

	/** Note le palier sur chaque caisson : il survit ainsi aux coupures, aux fusions et au redémarrage. */
	void setReached(Wall wall, Tier tier) {
		for (Wall.Speaker speaker : wall.speakers()) {
			SpeakerGraph.Node node = graph.get(speaker.pos());

			if (node != null) {
				node.reached = tier.ordinal();
			}

			if (isLoaded(speaker.pos()) && level.getBlockEntity(speaker.pos()) instanceof SpeakerBlockEntity entity) {
				entity.setReached(tier.ordinal());
			}
		}
	}

	/** Puissance émise en ce moment ; tout est à SILENCE si la platine est arrêtée. */
	WallPower current(Wall wall) {
		TurntableBlockEntity turntable = wall.turntable().map(turntables::get).orElse(null);
		double volume = turntable == null || !turntable.isPlaying() ? Decibels.SILENCE : Decibels.volume(turntable.getVolume());
		WallPower power = volume == Decibels.SILENCE ? WallPower.of(List.of(), config()) : audible(wall, turntable);
		return new WallPower(power.bass() + volume, power.kick() + volume, power.head() + volume, power.counts(), power.sizes(), power.balance(),
				power.total() + volume);
	}

	/** Voies coupées sur la platine ou privées de courant, et gains des amplis. */
	private WallPower audible(Wall wall, TurntableBlockEntity turntable) {
		WallSupply supply = SoundSystem.supply(level, wall);
		return WallPower.of(wall.specs(), turntable.getMuted() | ~supply.active() & 7, supply.gains(), config());
	}

	Optional<TurntableBlockEntity> turntable(Wall wall) {
		return wall.turntable().map(turntables::get);
	}

	/** @param level niveau à un bloc, en dB ; 0 pour l'enlever */
	void setNoise(BlockPos pos, double level) {
		if (level > 0) {
			noises.put(pos.immutable(), level);
		} else {
			noises.remove(pos);
		}
	}

	double levelAt(Vec3 position) {
		double energy = 0;

		for (Map.Entry<BlockPos, Double> noise : noises.entrySet()) {
			energy += Math.pow(10, Decibels.atDistance(noise.getValue(), Math.sqrt(noise.getKey().distToCenterSqr(position))) / 10);
		}

		for (Wall wall : walls.values()) {
			if (wall.turntable().isEmpty() || !playing(wall)) {
				continue;
			}

			WallPower power = current(wall);
			double bonus = power.bonus(config());

			for (Voice voice : Voice.ALL) {
				if (power.level(voice) != Decibels.SILENCE) {
					energy += Math.pow(10, Decibels.atDistance(power.level(voice) + bonus, wall.distanceTo(position, voice)) / 10);
				}
			}
		}

		return energy > 0 ? 10 * Math.log10(energy) : Decibels.SILENCE;
	}

	private boolean playing(Wall wall) {
		return wall.turntable().map(turntables::get).filter(TurntableBlockEntity::isPlaying).isPresent();
	}

	/** Murs d'une platine, prêts à être envoyés aux joueurs. */
	public static Stream<WallSound> sounds(TurntableBlockEntity turntable) {
		if (!(turntable.getLevel() instanceof ServerLevel server)) {
			return Stream.empty();
		}

		WallManager manager = of(server);
		SoundConfig sound = SoundConfig.get();
		double volume = Decibels.volume(turntable.getVolume());
		return manager.walls(turntable.getBlockPos()).stream().map(wall -> {
			WallSupply supply = SoundSystem.supply(server, wall);
			WallPower audible = manager.audible(wall, turntable);
			float[] gains = new float[3];
			float[] ranges = new float[3];
			Set<BlockPos>[] speakers = new Set[] {new LinkedHashSet<>(), new LinkedHashSet<>(), new LinkedHashSet<>()};
			wall.speakers().forEach(speaker -> speakers[speaker.spec().voice().ordinal()].add(speaker.pos()));

			for (Voice voice : Voice.ALL) {
				double level = wall.power().level(voice) + audible.bonus(config()) + volume + Decibels.volume(supply.gain(voice));
				// Sans courant, la portée reste : la voie se tait mais reste calée.
				gains[voice.ordinal()] = supply.isActive(voice) ? Decibels.gain(level, config()) * sound.volume(voice) : 0;
				ranges[voice.ordinal()] = Decibels.range(level, sound.range(voice), config());
			}

			List<List<BlockPos>> positions = new ArrayList<>();

			for (Set<BlockPos> set : speakers) {
				positions.add(List.copyOf(set));
			}

			return new WallSound(wall.id(), (float) (audible.total() + volume), (float) (audible.bass() + audible.bonus(config()) + volume),
					Tier.of(audible.total() + volume, config()), supply.status(), gains, ranges, positions);
		});
	}

	/** Puissance de tous les murs d'une platine ensemble : murs séparés, donc addition en énergie. */
	public static double maximum(TurntableBlockEntity turntable) {
		return !(turntable.getLevel() instanceof ServerLevel server) ? Decibels.SILENCE
				: Decibels.add(of(server).walls(turntable.getBlockPos()).stream().mapToDouble(wall -> wall.power().total()).toArray());
	}

	/** Équilibre de tous les caissons d'une platine. */
	public static double balance(TurntableBlockEntity turntable) {
		return !(turntable.getLevel() instanceof ServerLevel server) ? 0
				: WallPower.of(of(server).walls(turntable.getBlockPos()).stream().flatMap(wall -> wall.specs().stream()).toList(), config()).balance();
	}
}
