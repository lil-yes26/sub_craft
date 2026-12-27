package fr.sbcr.wall;

import java.util.List;
import java.util.Optional;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

import fr.sbcr.music.Voice;

/**
 * Mur de son : caissons reliés par contact. Image figée, remplacée par une nouvelle à chaque changement.
 *
 * @param id numéro du mur ; il change après un redémarrage
 * @param power puissance maximale, musique en marche ou non
 * @param turntable platine qui l'alimente
 * @param full vrai si la limite de caissons est atteinte et que d'autres touchent le mur
 */
public record Wall(int id, List<Speaker> speakers, WallPower power, Tier tier, Optional<BlockPos> turntable, boolean full) {
	/** Caisson du mur ; pos est sa case principale. */
	public record Speaker(BlockPos pos, SpeakerSpec spec, SpeakerVolume volume) {
	}

	Wall linkedTo(BlockPos turntable) {
		return new Wall(id, speakers, power, tier, Optional.ofNullable(turntable), full);
	}

	/** Distance au caisson le plus proche, ou l'infini si voice n'est pas dans ce mur ; voice null pour tous. */
	public double distanceTo(Vec3 point, Voice voice) {
		double best = Double.POSITIVE_INFINITY;

		for (Speaker speaker : speakers) {
			if (voice == null || speaker.spec().voice() == voice) {
				best = Math.min(best, speaker.volume().distanceTo(point));
			}
		}

		return best;
	}

	public List<SpeakerSpec> specs() {
		return speakers.stream().map(Speaker::spec).toList();
	}
}
