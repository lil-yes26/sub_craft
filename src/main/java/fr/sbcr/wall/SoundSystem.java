package fr.sbcr.wall;

import java.util.List;
import java.util.Optional;

import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import fr.sbcr.block.SpeakerBlock;
import fr.sbcr.energy.AmpBlockEntity;
import fr.sbcr.energy.PowerManager;
import fr.sbcr.energy.PowerStatus;
import fr.sbcr.energy.WallSupply;
import fr.sbcr.music.TurntableBlockEntity;

/**
 * API interne du son, pour les autres parties du mod (énergie, milice, foule...). Côté serveur seulement, sur son fil.
 * Les murs sont à jour à la fin du tick où un caisson a changé.
 */
public final class SoundSystem {
	/** Mur créé, agrandi, réduit, déplacé ou relié à une autre platine. */
	public static final Event<WallChanged> WALL_CHANGED = EventFactory.createArrayBacked(WallChanged.class, listeners -> (level, wall) -> {
		for (WallChanged listener : listeners) {
			listener.onWallChanged(level, wall);
		}
	});

	/** Mur disparu : cassé ou absorbé par un autre. */
	public static final Event<WallRemoved> WALL_REMOVED = EventFactory.createArrayBacked(WallRemoved.class, listeners -> (level, id) -> {
		for (WallRemoved listener : listeners) {
			listener.onWallRemoved(level, id);
		}
	});

	/** Platine lancée, ou chargée alors qu'elle jouait. */
	public static final Event<MusicStarted> MUSIC_STARTED = EventFactory.createArrayBacked(MusicStarted.class, listeners -> (level, turntable) -> {
		for (MusicStarted listener : listeners) {
			listener.onMusicStarted(level, turntable);
		}
	});

	/** Platine arrêtée, vidée, cassée ou déchargée ; il peut ne plus rien y avoir à cette position. */
	public static final Event<MusicStopped> MUSIC_STOPPED = EventFactory.createArrayBacked(MusicStopped.class, listeners -> (level, pos) -> {
		for (MusicStopped listener : listeners) {
			listener.onMusicStopped(level, pos);
		}
	});

/** Les amplis d'un mur ont disjoncté. */
public static final Event<BreakerTripped> BREAKER_TRIPPED = EventFactory.createArrayBacked(BreakerTripped.class, listeners -> (level, wall) -> {
	for (BreakerTripped listener : listeners) {
		listener.onBreakerTripped(level, wall);
	}
});

/** Un mur alimenté ne l'est plus, pour n'importe quelle cause, disjonction comprise. */
public static final Event<PowerLost> POWER_LOST = EventFactory.createArrayBacked(PowerLost.class, listeners -> (level, wall, status) -> {
	for (PowerLost listener : listeners) {
		listener.onPowerLost(level, wall, status);
	}
});

/** Le courant est revenu dans un mur. */
public static final Event<PowerRestored> POWER_RESTORED = EventFactory.createArrayBacked(PowerRestored.class, listeners -> (level, wall) -> {
	for (PowerRestored listener : listeners) {
		listener.onPowerRestored(level, wall);
	}
});

@FunctionalInterface
public interface BreakerTripped {
	void onBreakerTripped(ServerLevel level, Wall wall);
}

@FunctionalInterface
public interface PowerLost {
	void onPowerLost(ServerLevel level, Wall wall, PowerStatus status);
}

@FunctionalInterface
public interface PowerRestored {
	void onPowerRestored(ServerLevel level, Wall wall);
}

@FunctionalInterface
public interface WallChanged {
		void onWallChanged(ServerLevel level, Wall wall);
	}

	@FunctionalInterface
	public interface WallRemoved {
		void onWallRemoved(ServerLevel level, int id);
	}

	@FunctionalInterface
	public interface MusicStarted {
		void onMusicStarted(ServerLevel level, TurntableBlockEntity turntable);
	}

	@FunctionalInterface
	public interface MusicStopped {
		void onMusicStopped(ServerLevel level, BlockPos turntable);
	}

	private SoundSystem() {
	}

	/** Niveau de toute la musique jouée et des machines bruyantes, en dB, à cette position ; {@link Decibels#SILENCE} s'il n'y a rien. */
	public static double levelAt(ServerLevel level, Vec3 position) {
		return WallManager.of(level).levelAt(position);
	}

	/** Mur du caisson dont une partie est en pos. */
	public static Optional<Wall> wallAt(ServerLevel level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		return state.getBlock() instanceof SpeakerBlock block ? WallManager.of(level).wall(block.mainPos(state, pos)) : Optional.empty();
	}

	/** Tous les murs chargés. */
	public static List<Wall> walls(ServerLevel level) {
		return WallManager.of(level).walls();
	}

	/** Murs alimentés par une platine. */
	public static List<Wall> walls(ServerLevel level, BlockPos turntable) {
		return WallManager.of(level).walls(turntable);
	}

/** Platine qui alimente un mur, si elle est chargée. */
public static Optional<TurntableBlockEntity> turntable(ServerLevel level, Wall wall) {
	return WallManager.of(level).turntable(wall);
}

/** Bruit d'une machine, hors de tout mur : niveau à un bloc en dB, 0 pour l'enlever. À refaire au chargement de la machine. */
public static void setNoise(ServerLevel level, BlockPos pos, double decibels) {
	WallManager.of(level).setNoise(pos, decibels);
}

// ---- énergie ----

/** Alimentation d'un mur : powered() dit s'il a du courant, status() pourquoi il joue ou non. */
public static WallSupply supply(ServerLevel level, Wall wall) {
	return PowerManager.of(level).supply(wall);
}

/** Coupe un mur pendant ce nombre de ticks, même sans ampli. Une seconde coupure prolonge la première. Oublié au redémarrage. */
public static void cutWall(ServerLevel level, Wall wall, int ticks) {
	PowerManager.of(level).cut(wall, ticks);
}

/** Met un ampli hors service pendant ce nombre de ticks, gardé au redémarrage. Faux s'il n'y a pas d'ampli ici. */
public static boolean cutAmp(ServerLevel level, BlockPos pos, int ticks) {
	if (level.getBlockEntity(pos) instanceof AmpBlockEntity amp) {
		amp.cut(ticks);
		return true;
	}

	return false;
}

/** Niveau d'un mur à un bloc en ce moment : volume, voies coupées, gains et courant compris. */
	public static double currentLevel(ServerLevel level, Wall wall) {
		return WallManager.of(level).current(wall).total();
	}
}
