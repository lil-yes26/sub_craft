package fr.sbcr.wall;

import java.util.Collection;

import fr.sbcr.music.Voice;

/**
 * Puissance d'un ensemble de caissons, à un bloc et à plein volume.
 *
 * @param bass niveau de chaque voie en dB, ou {@link Decibels#SILENCE}
 * @param counts nombre de caissons par voie, dans l'ordre de Voice
 * @param sizes volume des caissons par voie, en blocs
 * @param balance équilibre de 0 à 100
 * @param total niveau total, bonus d'équilibre compris
 */
public record WallPower(double bass, double kick, double head, int[] counts, double[] sizes, double balance, double total) {
	public static WallPower of(Collection<SpeakerSpec> speakers, WallConfig config) {
		return of(speakers, 0, config);
	}

	/** @param muted voies coupées, un bit par voie : elles ne comptent ni dans le niveau, ni dans l'équilibre */
	public static WallPower of(Collection<SpeakerSpec> speakers, int muted, WallConfig config) {
		return of(speakers, muted, new float[] {1, 1, 1}, config);
	}

	/** @param gains gains des amplis, de 0 à 1 : ils changent le niveau de chaque voie et sa place dans l'équilibre */
	public static WallPower of(Collection<SpeakerSpec> speakers, int muted, float[] gains, WallConfig config) {
		double[] levels = new double[3];
		int[] counts = new int[3];
		double[] sizes = new double[3];

		for (SpeakerSpec speaker : speakers) {
			if ((muted & speaker.voice().bit()) == 0 && gains[speaker.voice().ordinal()] > 0) {
				counts[speaker.voice().ordinal()]++;
				sizes[speaker.voice().ordinal()] += speaker.size() * gains[speaker.voice().ordinal()];
			}
		}

		for (Voice voice : Voice.ALL) {
			levels[voice.ordinal()] = counts[voice.ordinal()] == 0 ? Decibels.SILENCE : Decibels.voice(speakers, voice, config) + Decibels.volume(gains[voice.ordinal()]);
		}

		double balance = Decibels.balance(sizes[0], sizes[1], sizes[2], config);
		double total = Decibels.add(levels) + config.bonus_equilibre_db * balance / 100;
		return new WallPower(levels[0], levels[1], levels[2], counts, sizes, balance, total);
	}

	public double level(Voice voice) {
		return switch (voice) {
			case BASS -> bass;
			case KICK -> kick;
			case HEAD -> head;
		};
	}

	/** Bonus d'équilibre, en dB ; il profite à toutes les voies. */
	public double bonus(WallConfig config) {
		return config.bonus_equilibre_db * balance / 100;
	}

	public int count(Voice voice) {
		return counts[voice.ordinal()];
	}

	/** Voie qui manque le plus par rapport à la cible, ou null si le mur est vide. */
	public Voice lacking(WallConfig config) {
		double all = sizes[0] + sizes[1] + sizes[2];
		Voice worst = null;
		double most = 0;

		for (Voice voice : Voice.ALL) {
			double missing = all <= 0 ? 0 : config.target(voice) - sizes[voice.ordinal()] / all;

			if (missing > most) {
				most = missing;
				worst = voice;
			}
		}

		return worst;
	}
}
