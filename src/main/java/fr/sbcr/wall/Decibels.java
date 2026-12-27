package fr.sbcr.wall;

import java.util.Collection;

import fr.sbcr.music.Voice;

/** Formules de niveau sonore. Valeurs de jeu, pas une simulation. {@link #SILENCE} veut dire « aucun son ». */
public final class Decibels {
	public static final double SILENCE = Double.NEGATIVE_INFINITY;

	private Decibels() {
	}

	/** Addition en énergie de sons séparés. */
	public static double add(double... levels) {
		double energy = 0;

		for (double level : levels) {
			energy += Math.pow(10, level / 10);
		}

		return energy > 0 ? 10 * Math.log10(energy) : SILENCE;
	}

	/**
	 * Niveau d'une voie dans un mur : référence + 15 log10(nombre). Des modèles différents s'additionnent avec le même exposant,
	 * 15 log10(somme des 10^(référence / 15)), ce qui redonne la première formule quand ils sont identiques.
	 */
	public static double voice(Collection<SpeakerSpec> speakers, Voice voice, WallConfig config) {
		double sum = 0;

		for (SpeakerSpec speaker : speakers) {
			if (speaker.voice() == voice) {
				sum += Math.pow(10, config.level(speaker.model()) / 15);
			}
		}

		return sum > 0 ? 15 * Math.log10(sum) : SILENCE;
	}

	/** Équilibre de 0 à 100 ; 0 dès que la moitié du mur est dans la mauvaise voie. */
	public static double balance(double bass, double kick, double head, WallConfig config) {
		double total = bass + kick + head;

		if (total <= 0) {
			return 0;
		}

		double misplaced = (Math.abs(bass / total - config.target(Voice.BASS)) + Math.abs(kick / total - config.target(Voice.KICK))
				+ Math.abs(head / total - config.target(Voice.HEAD))) / 2;
		return 100 * Math.max(0, 1 - misplaced / 0.5);
	}

	/** Effet du volume de la platine, de 0 à 1. */
	public static double volume(double volume) {
		return volume > 0 ? 20 * Math.log10(volume) : SILENCE;
	}

	/** Niveau à une distance : -6 dB à chaque doublement, sans changement à moins d'un bloc. */
	public static double atDistance(double level, double blocks) {
		return level - 20 * Math.log10(Math.max(1, blocks));
	}

	/** Nombre à afficher : arrondi vers le bas, pour ne jamais annoncer un palier avant de l'atteindre. */
	public static int shown(double level) {
		return (int) Math.floor(level + 1.0E-4);
	}

	/** Volume de la source audio, de 0 au plafond. */
	public static float gain(double level, WallConfig config) {
		if (level == SILENCE) {
			return 0;
		}

		double above = level - config.reference_db;
		// Au-dessus de la référence, on monte doucement ; en dessous, on suit la vraie courbe du volume.
		double gain = above >= 0 ? config.volume_de_base + (1 - config.volume_de_base) * above / config.db_pour_volume_max
				: config.volume_de_base * Math.pow(10, above / 20);
		return (float) Math.min(gain, config.volume_max);
	}

	/** Portée audible en blocs, à partir de la portée de base de la voie. */
	public static float range(double level, double base, WallConfig config) {
		return level == SILENCE ? 0 : (float) Math.min(base * Math.pow(2, (level - config.reference_db) / config.db_pour_doubler_portee), config.portee_max);
	}
}
