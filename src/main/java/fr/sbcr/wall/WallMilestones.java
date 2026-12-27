package fr.sbcr.wall;

import java.util.List;

import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

import fr.sbcr.Subcraft;
import fr.sbcr.music.SoundConfig;

/** Paliers fêtés une seule fois par mur, succès, et avertissement quand un mur est complet. */
public final class WallMilestones {
	/** Les joueurs à cette distance du mur sont concernés, en blocs. */
	private static final double NEAR = 32;

	private WallMilestones() {
	}

	static void init() {
		SoundSystem.WALL_CHANGED.register(WallMilestones::check);
	}

	private static void check(ServerLevel level, Wall wall) {
		List<ServerPlayer> players = level.players().stream().filter(player -> !player.isSpectator() && wall.distanceTo(player.position(), null) <= NEAR).toList();

		// Sans témoin, on attend : le palier sera fêté au prochain changement du mur.
		if (players.isEmpty()) {
			return;
		}

		if (wall.full()) {
			Component message = Component.translatable("message.subcraft.wall_full", SoundConfig.get().mur.caissons_max_par_mur);
			players.forEach(player -> player.displayClientMessage(message, true));
		}

		if (wall.speakers().size() >= 2) {
			players.forEach(player -> award(player, "wall/first_wall"));
		}

		if (wall.power().balance() >= 90) {
			players.forEach(player -> award(player, "wall/balanced_wall"));
		}

		Tier before = WallManager.of(level).reached(wall);

		if (wall.tier().compareTo(before) > 0) {
			WallManager.of(level).setReached(wall, wall.tier());
			celebrate(level, wall, players);
		}

		if (wall.tier() == Tier.TEKNIVAL) {
			players.forEach(player -> award(player, "wall/teknival"));
		}
	}

	private static void celebrate(ServerLevel level, Wall wall, List<ServerPlayer> players) {
		Component message = Component.translatable("message.subcraft.tier", wall.tier().title(), Decibels.shown(wall.power().total()));
		players.forEach(player -> player.sendSystemMessage(message));
		boolean top = wall.tier() == Tier.TEKNIVAL;
		Vec3 center = Vec3.ZERO;
		int step = Math.max(1, wall.speakers().size() / 24);

		for (int i = 0; i < wall.speakers().size(); i++) {
			SpeakerVolume volume = wall.speakers().get(i).volume();
			center = center.add(volume.center().scale(1.0 / wall.speakers().size()));

			if (i % step == 0) {
				level.sendParticles(top ? ParticleTypes.FIREWORK : ParticleTypes.NOTE, volume.x(), volume.y() + volume.halfY(), volume.z(), top ? 6 : 2,
						0.4, 0.3, 0.4, top ? 0.12 : 1);
			}
		}

		level.playSound(null, center.x, center.y, center.z, top ? SoundEvents.UI_TOAST_CHALLENGE_COMPLETE : SoundEvents.PLAYER_LEVELUP, SoundSource.BLOCKS,
				0.6F, 0.8F + 0.1F * wall.tier().ordinal());
	}

	/** Donne un succès aux joueurs près d'un mur. */
	public static void award(ServerLevel level, Wall wall, String name) {
		level.players().stream().filter(player -> !player.isSpectator() && wall.distanceTo(player.position(), null) <= NEAR).forEach(player -> award(player, name));
	}

	/** Donne un succès aux joueurs près d'une machine. */
	public static void award(ServerLevel level, BlockPos pos, String name) {
		level.players().stream().filter(player -> !player.isSpectator() && pos.distToCenterSqr(player.position()) <= NEAR * NEAR)
				.forEach(player -> award(player, name));
	}

	private static void award(ServerPlayer player, String name) {
		AdvancementHolder advancement = player.server.getAdvancements().get(Subcraft.id(name));

		if (advancement != null) {
			player.getAdvancements().award(advancement, "wall");
		}
	}
}
