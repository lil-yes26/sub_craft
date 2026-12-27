package fr.sbcr.energy;

import fr.sbcr.music.Voice;

/**
 * Alimentation d'un mur à un instant donné.
 *
 * @param powered vrai si du courant arrive au mur, même sans platine
 * @param active voies alimentées, un bit par voie
 * @param gains gains réglés sur l'ampli, de 0 à 1, par voie
 * @param demand consommation voulue, en E par tick
 * @param capacity puissance des amplis, en E par tick
 */
public record WallSupply(PowerStatus status, boolean powered, int active, float[] gains, double demand, double capacity) {
	public static final WallSupply NOTHING = new WallSupply(PowerStatus.NO_AMP, false, 0, new float[] {1, 1, 1}, 0, 0);
	/** Étape 3 : le courant n'est pas demandé. */
	public static final WallSupply FREE = new WallSupply(PowerStatus.READY, true, 7, new float[] {1, 1, 1}, 0, 0);

	public boolean isActive(Voice voice) {
		return (active & voice.bit()) != 0;
	}

	public float gain(Voice voice) {
		return gains[voice.ordinal()];
	}
}
