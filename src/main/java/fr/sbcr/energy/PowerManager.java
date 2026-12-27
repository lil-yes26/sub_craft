package fr.sbcr.energy;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerBlockEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerWorldEvents;
import net.fabricmc.fabric.api.lookup.v1.block.BlockApiCache;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;

import team.reborn.energy.api.EnergyStorage;

import fr.sbcr.music.SoundConfig;
import fr.sbcr.music.TurntableBlockEntity;
import fr.sbcr.music.Voice;
import fr.sbcr.wall.SoundSystem;
import fr.sbcr.wall.SpeakerSpec;
import fr.sbcr.wall.Tier;
import fr.sbcr.wall.Wall;
import fr.sbcr.wall.WallMilestones;

/**
 * Réseaux de câbles et alimentation des murs d'un monde. Le travail de chaque tick ne dépend que du nombre de machines et de murs :
 * les réseaux et les liaisons ne sont refaits qu'après un changement.
 */
public final class PowerManager {
	/** Les joueurs à cette distance d'un mur sont prévenus, en blocs. */
	private static final double NEAR = 24;
	private static final int MESSAGE_TICKS = 60;
	private static final Map<ServerLevel, PowerManager> LEVELS = new HashMap<>();

	/** Machine au bout d'un câble. */
	record Endpoint(BlockApiCache<EnergyStorage, Direction> cache, Direction side) {
	}

	/** Mur et tout ce qui le concerne. */
	private static final class Feed {
		private Wall wall;
		private final WallFeed logic = new WallFeed(config());
		private List<AmpBlockEntity> amps = List.of();
		/** Consommation de chaque voie à fond. */
		private final double[] full = new double[3];
		private double[] demand = new double[3];
		private WallSupply supply;
		private long lastMessage = -MESSAGE_TICKS;
	}

	private final ServerLevel level;
	private final CableGraph cables = new CableGraph();
	/** Triés par position, pour que l'ordre soit stable. */
	private final Map<BlockPos, AmpBlockEntity> amps = new TreeMap<>();
	private final Map<Integer, Feed> feeds = new TreeMap<>();
	/** Caissons coupés de l'extérieur, et jusqu'à quand. Suivre les caissons plutôt que le mur résiste aux fusions et aux coupures. */
	private final Map<BlockPos, Long> cuts = new HashMap<>();
	private boolean relink;

	private PowerManager(ServerLevel level) {
		this.level = level;
	}

	/** À appeler après WallManager.init : les murs sont alors à jour quand on les alimente. */
	public static void init() {
		ServerBlockEntityEvents.BLOCK_ENTITY_LOAD.register((entity, level) -> of(level).load(entity));
		ServerBlockEntityEvents.BLOCK_ENTITY_UNLOAD.register((entity, level) -> of(level).unload(entity));
		ServerTickEvents.END_WORLD_TICK.register(level -> of(level).tick());
		ServerWorldEvents.UNLOAD.register((server, level) -> LEVELS.remove(level));
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> LEVELS.clear());
		SoundSystem.WALL_CHANGED.register((level, wall) -> of(level).setWall(wall));
		SoundSystem.WALL_REMOVED.register((level, id) -> of(level).removeWall(id));
	}

	private static EnergyConfig config() {
		return SoundConfig.get().energie;
	}

	public static PowerManager of(ServerLevel level) {
		return LEVELS.computeIfAbsent(level, PowerManager::new);
	}

	// ---- ce qui a changé ----

	private void load(BlockEntity entity) {
		if (entity instanceof CableBlockEntity) {
			cables.add(entity.getBlockPos());
		} else if (entity instanceof AmpBlockEntity amp) {
			amps.put(entity.getBlockPos(), amp);
			relink = true;
		}
	}

	private void unload(BlockEntity entity) {
		if (entity instanceof CableBlockEntity) {
			cables.remove(entity.getBlockPos());
		} else if (entity instanceof AmpBlockEntity) {
			relink |= amps.remove(entity.getBlockPos(), entity);
		}
	}

	/** Une machine est apparue ou a disparu à côté de ce câble. */
	void touch(BlockPos cable) {
		PowerNetwork network = cables.at(cable);

		if (network != null) {
			network.rescan = true;
		}
	}

	private void setWall(Wall wall) {
		Feed feed = feeds.computeIfAbsent(wall.id(), id -> new Feed());

		if (feed.wall == null || feed.wall.speakers() != wall.speakers()) {
			Arrays.fill(feed.full, 0);

			for (SpeakerSpec speaker : wall.specs()) {
				feed.full[speaker.voice().ordinal()] += config().consumption(speaker.model());
			}

			relink |= !amps.isEmpty();
		}

		feed.wall = wall;
	}

	private void removeWall(int id) {
		feeds.remove(id);
		relink |= !amps.isEmpty();
	}

	// ---- chaque tick ----

	private void tick() {
		if (!level.tickRateManager().runsNormally()) {
			return;
		}

		cables.update();

		if (relink) {
			relink = false;
			linkAmps();
		}

		long time = level.getGameTime();
		cuts.values().removeIf(until -> until <= time);

		for (Feed feed : feeds.values()) {
			ask(feed, time);
		}

		for (AmpBlockEntity amp : amps.values()) {
			amp.storage().sustained = 0;
		}

		for (PowerNetwork network : cables.networks()) {
			network.tick(machines(network), config().debit_reseau, time);
		}

		for (Feed feed : List.copyOf(feeds.values())) {
			feed(feed, time);
		}
	}

	private boolean isLoaded(BlockPos pos) {
		return level.getChunkSource().getChunkNow(SectionPos.blockToSectionCoord(pos.getX()), SectionPos.blockToSectionCoord(pos.getZ())) != null;
	}

	private List<EnergyStorage> machines(PowerNetwork network) {
		if (network.rescan) {
			network.rescan = false;
			List<Endpoint> found = new ArrayList<>();

			for (BlockPos pos : network.cables()) {
				for (Direction direction : Direction.values()) {
					BlockPos next = pos.relative(direction);

					if (cables.at(next) == null && isLoaded(pos) && level.getBlockState(pos).getBlock() instanceof CableBlock
							&& level.getBlockState(pos).getValue(CableBlock.SIDES.get(direction))) {
						found.add(new Endpoint(BlockApiCache.create(EnergyStorage.SIDED, level, next), direction.getOpposite()));
					}
				}
			}

			// Ordre stable : l'unité en trop tourne entre les machines.
			found.sort(Comparator.comparing(endpoint -> endpoint.cache.getPos()));
			network.endpoints = found;
		}

		if (network.endpoints.isEmpty()) {
			return List.of();
		}

		// Une machine touchée par plusieurs câbles ne compte qu'une fois.
		Set<EnergyStorage> once = Collections.newSetFromMap(new IdentityHashMap<>());
		List<EnergyStorage> machines = new ArrayList<>();

		for (Endpoint endpoint : network.endpoints) {
			EnergyStorage storage = isLoaded(endpoint.cache.getPos()) ? endpoint.cache.find(endpoint.side) : null;

			if (storage != null && once.add(storage)) {
				machines.add(storage);
			}
		}

		return machines;
	}

	// ---- amplis ----

	private void linkAmps() {
		Map<Feed, List<AmpBlockEntity>> links = new IdentityHashMap<>();

		for (AmpBlockEntity amp : amps.values()) {
			Feed nearest = nearestWall(amp.getBlockPos());

			if (nearest != null) {
				links.computeIfAbsent(nearest, feed -> new ArrayList<>()).add(amp);
			} else {
				amp.show(null, null, 0, 0);
			}
		}

		for (Feed feed : feeds.values()) {
			// Le plus ancien donne ses gains aux autres.
			List<AmpBlockEntity> linked = links.getOrDefault(feed, List.of()).stream()
					.sorted(Comparator.comparingLong(AmpBlockEntity::getPlaced).thenComparing(AmpBlockEntity::getBlockPos)).toList();

			if (!linked.equals(feed.amps)) {
				boolean first = feed.amps.isEmpty();
				feed.amps = linked;
				int heat = linked.stream().mapToInt(AmpBlockEntity::getHeat).max().orElse(0);
				feed.logic.restore(first ? heat : Math.max(heat, feed.logic.heat()), linked.stream().anyMatch(AmpBlockEntity::isTripped));
				linked.forEach(amp -> amp.copyGains(linked.get(0)));
				// N'importe quel ampli du mur doit pouvoir le réarmer.
				linked.forEach(amp -> amp.setTripped(feed.logic.isTripped()));
			}
		}
	}

	/** Mur le plus proche, à portée ; à égalité, celui qui a le premier caisson par position : le même après un redémarrage. */
	private Feed nearestWall(BlockPos amp) {
		Vec3 center = Vec3.atCenterOf(amp);
		double reach = config().distance_ampli + 1.0E-6;
		Feed nearest = null;
		double best = reach;
		BlockPos bestPos = null;

		for (Feed feed : feeds.values()) {
			double distance = Double.POSITIVE_INFINITY;
			BlockPos first = null;

			for (Wall.Speaker speaker : feed.wall.speakers()) {
				if (Math.abs(speaker.volume().x() - center.x) < reach + 3 && Math.abs(speaker.volume().z() - center.z) < reach + 3) {
					distance = Math.min(distance, speaker.volume().distanceTo(center));
				}

				if (first == null || speaker.pos().compareTo(first) < 0) {
					first = speaker.pos();
				}
			}

			if (distance < best - 1.0E-6 || distance <= best && (nearest == null || Math.abs(distance - best) <= 1.0E-6 && first.compareTo(bestPos) < 0)) {
				nearest = feed;
				best = distance;
				bestPos = first;
			}
		}

		return nearest;
	}

	private static List<AmpBlockEntity> working(Feed feed, long time) {
		return feed.amps.stream().filter(amp -> !amp.isCut(time)).toList();
	}

	/** Dit au réseau ce que le mur voudrait. */
	private void ask(Feed feed, long time) {
		feed.demand = new double[3];
		TurntableBlockEntity turntable = SoundSystem.turntable(level, feed.wall).orElse(null);

		if (turntable != null && turntable.isPlaying() && !feed.amps.isEmpty()) {
			AmpBlockEntity leader = feed.amps.get(0);

			for (Voice voice : Voice.ALL) {
				double volume = turntable.isMuted(voice) ? 0 : turntable.getVolume() * leader.getGain(voice);
				feed.demand[voice.ordinal()] = feed.full[voice.ordinal()] * volume * volume;
			}
		}

		List<AmpBlockEntity> working = working(feed, time);
		feed.amps.forEach(amp -> amp.storage().desired = 0);
		double all = feed.logic.isTripped() ? 0 : WallFeed.sum(feed.demand, 7);
		// Les amplis qui reçoivent du courant portent la part de ceux qui n'en ont pas ; sustained date encore du tick précédent.
		long fed = working.stream().filter(PowerManager::isFed).count();
		working.forEach(amp -> amp.storage().desired = (long) Math.min(config().capacite_ampli,
				Math.ceil(all / (isFed(amp) ? fed : working.size()) - 1.0E-6)));
	}

	private static boolean isFed(AmpBlockEntity amp) {
		return amp.storage().getAmount() > 0 || amp.storage().sustained > 0;
	}

	private void feed(Feed feed, long time) {
		WallSupply before = feed.supply;
		boolean cut = feed.wall.speakers().stream().anyMatch(speaker -> !cuts.isEmpty() && cuts.containsKey(speaker.pos()));
		boolean playing = false;

		if (!config().requireEnergy) {
			feed.supply = feed.wall.turntable().isEmpty() ? new WallSupply(PowerStatus.NO_TURNTABLE, !cut, cut ? 0 : 7, WallSupply.FREE.gains(), 0, 0)
					: WallSupply.FREE;

			if (cut) {
				feed.supply = new WallSupply(PowerStatus.CUT, false, 0, WallSupply.FREE.gains(), 0, 0);
			}

			feed.amps.forEach(amp -> amp.show(feed.wall, feed.supply, 0, feed.amps.size()));
		} else if (feed.amps.isEmpty()) {
			feed.supply = cut ? new WallSupply(PowerStatus.CUT, false, 0, WallSupply.NOTHING.gains(), 0, 0) : WallSupply.NOTHING;
		} else {
			playing = WallFeed.sum(feed.demand, 7) > 0;
			supply(feed, cut, time);
		}

		if (before == null) {
			// Première fois : rien à fêter ni à regretter, mais les joueurs doivent recevoir l'état.
			SoundSystem.turntable(level, feed.wall).ifPresent(TurntableBlockEntity::sendUpdate);
			return;
		}

		WallSupply now = feed.supply;

		if (before.status() != now.status() || before.active() != now.active() || !Arrays.equals(before.gains(), now.gains())) {
			SoundSystem.turntable(level, feed.wall).ifPresent(TurntableBlockEntity::sendUpdate);
		}

		if (before.status() != now.status() && playing) {
			tell(feed, now.status(), before.status(), time);
		}

		if (before.powered() && !now.powered()) {
			SoundSystem.POWER_LOST.invoker().onPowerLost(level, feed.wall, now.status());
		} else if (!before.powered() && now.powered()) {
			SoundSystem.POWER_RESTORED.invoker().onPowerRestored(level, feed.wall);
		}
	}

	private void supply(Feed feed, boolean cut, long time) {
		List<AmpBlockEntity> working = cut ? List.of() : working(feed, time);
		double capacity = working.size() * config().capacite_ampli;
		long stored = 0;
		double sustained = 0;

		for (AmpBlockEntity amp : working) {
			stored += amp.storage().getAmount();
			sustained += amp.storage().sustained;

			// Alimenté sans nos câbles, par un autre mod : une réserve pleine montre que le courant suit.
			if (amp.storage().sustained == 0 && amp.storage().getAmount() == amp.storage().getCapacity()) {
				sustained += config().capacite_ampli;
			}
		}

		double wanted = WallFeed.sum(feed.demand, 7);
		boolean wasTripped = feed.logic.isTripped();

		if (!working.isEmpty()) {
			take(working, feed.logic.tick(feed.demand, capacity, stored, sustained));
		}

		boolean trippedNow = !wasTripped && feed.logic.isTripped();

		if (trippedNow) {
			feed.amps.forEach(amp -> amp.setTripped(true));
		}

		feed.amps.forEach(amp -> amp.setHeat(feed.logic.heat()));
		PowerStatus status;

		if (working.isEmpty()) {
			status = PowerStatus.CUT;
		} else if (feed.logic.isTripped()) {
			status = PowerStatus.TRIPPED;
		} else if (feed.wall.turntable().isEmpty()) {
			status = PowerStatus.NO_TURNTABLE;
		} else if (wanted <= 0) {
			status = stored > 0 ? PowerStatus.READY : PowerStatus.NO_POWER;
		} else {
			double playing = WallFeed.sum(feed.demand, feed.logic.active());
			status = playing <= 0 ? PowerStatus.NO_POWER : playing > capacity + 1.0E-6 ? PowerStatus.OVERLOAD
					: playing < wanted - 1.0E-6 ? PowerStatus.LOW_POWER : PowerStatus.READY;
		}

		boolean powered = status.canPlay() || status == PowerStatus.NO_TURNTABLE && stored > 0;
		int active = status.canPlay() ? feed.logic.active() : 0;
		AmpBlockEntity leader = feed.amps.get(0);
		float[] gains = {leader.getGain(Voice.BASS), leader.getGain(Voice.KICK), leader.getGain(Voice.HEAD)};
		feed.supply = new WallSupply(status, powered, active, gains, wanted, capacity);
		feed.amps.forEach(amp -> amp.show(feed.wall, feed.supply, feed.logic.heatShare(), feed.amps.size()));

		if (trippedNow) {
			trip(feed);
		} else if (status == PowerStatus.READY && wanted > 0 && time % 20 == 0 && feed.wall.tier() == Tier.TEKNIVAL
				&& Tier.of(SoundSystem.currentLevel(level, feed.wall), SoundConfig.get().mur) == Tier.TEKNIVAL) {
			WallMilestones.award(level, feed.wall, "energy/powered_teknival");
		}
	}

	/** Prend l'énergie à parts égales dans les amplis. */
	private static void take(List<AmpBlockEntity> amps, long amount) {
		long[] parts = EnergyShare.split(amount, amps.stream().mapToLong(amp -> amp.storage().getAmount()).toArray(), 0);

		for (int i = 0; i < parts.length; i++) {
			amps.get(i).storage().use(parts[i]);
		}
	}

	private void trip(Feed feed) {
		for (AmpBlockEntity amp : feed.amps) {
			Vec3 center = Vec3.atCenterOf(amp.getBlockPos());
			level.playSound(null, amp.getBlockPos(), ModEnergy.TRIP_SOUND, SoundSource.BLOCKS, 0.8F, 1);
			level.sendParticles(ParticleTypes.ELECTRIC_SPARK, center.x, center.y, center.z, 24, 0.45, 0.45, 0.45, 0.3);
			level.sendParticles(ParticleTypes.SMOKE, center.x, center.y + 0.5, center.z, 10, 0.25, 0.1, 0.25, 0.02);
		}

		int step = Math.max(1, feed.wall.speakers().size() / 16);

		for (int i = 0; i < feed.wall.speakers().size(); i += step) {
			Vec3 center = feed.wall.speakers().get(i).volume().center();
			level.sendParticles(ParticleTypes.ELECTRIC_SPARK, center.x, center.y, center.z, 6, 0.6, 0.6, 0.6, 0.2);
		}

		WallMilestones.award(level, feed.wall, "energy/first_trip");
		SoundSystem.BREAKER_TRIPPED.invoker().onBreakerTripped(level, feed.wall);
	}

	private void tell(Feed feed, PowerStatus status, PowerStatus before, long time) {
		// Une panne passe toujours ; les petits changements ne remplissent pas l'écran.
		if (status.canPlay() && time - feed.lastMessage < MESSAGE_TICKS || status == PowerStatus.READY && before.canPlay()) {
			return;
		}

		feed.lastMessage = time;
		Component message = status == PowerStatus.READY ? Component.translatable("message.subcraft.power_back") : status.title();

		for (ServerPlayer player : level.players()) {
			if (feed.wall.distanceTo(player.position(), null) <= NEAR) {
				player.displayClientMessage(message, true);
			}
		}
	}

	// ---- actions et lecture ----

	void rearm(AmpBlockEntity amp) {
		for (Feed feed : feeds.values()) {
			if (feed.amps.contains(amp)) {
				feed.logic.rearm();
				feed.amps.forEach(each -> each.setTripped(false));
				return;
			}
		}

		amp.setTripped(false);
	}

	void setGain(AmpBlockEntity amp, Voice voice, int percent) {
		List<AmpBlockEntity> linked = feeds.values().stream().map(feed -> feed.amps).filter(list -> list.contains(amp)).findFirst().orElse(List.of(amp));
		linked.forEach(each -> each.setGain(voice, percent));
	}

	public void cut(Wall wall, int ticks) {
		long until = level.getGameTime() + ticks;
		wall.speakers().forEach(speaker -> cuts.merge(speaker.pos(), until, Math::max));
	}

	public WallSupply supply(Wall wall) {
		Feed feed = feeds.get(wall.id());

		if (feed != null && feed.supply != null) {
			return feed.supply;
		}

		return config().requireEnergy ? WallSupply.NOTHING : WallSupply.FREE;
	}

	/** Réseau d'un câble, ou celui qui touche cette machine ; null s'il n'y en a pas. */
	public PowerNetwork network(BlockPos pos) {
		PowerNetwork network = cables.at(pos);

		for (Direction direction : Direction.values()) {
			network = network == null ? cables.at(pos.relative(direction)) : network;
		}

		return network;
	}
}
