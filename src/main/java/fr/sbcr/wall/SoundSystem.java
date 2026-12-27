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

	/** Niveau de toute la musique jouée, en dB, à cette position ; {@link Decibels#SILENCE} s'il n'y en a pas. */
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

	/** Niveau d'un mur à un bloc en ce moment, volume et voies coupées compris. */
	public static double currentLevel(ServerLevel level, Wall wall) {
		return WallManager.of(level).current(wall).total();
	}
}
