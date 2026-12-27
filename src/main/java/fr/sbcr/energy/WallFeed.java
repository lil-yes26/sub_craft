package fr.sbcr.energy;

import fr.sbcr.music.Voice;

/**
 * Décisions d'un mur alimenté, un appel par tick : voies à couper, retour progressif, surcharge et disjonction.
 * Ne dépend pas du monde.
 */
public final class WallFeed {
	/** Avec toutes les voies pendant ce temps, l'attente avant un retour redevient courte, en ticks. */
	private static final int CALM_TICKS = 1200;
	private static final double EPSILON = 1.0E-6;

	private final int tripTicks;
	private final int baseDelay;
	private final int maxDelay;
	private int active = 7;
	private int heat;
	private boolean tripped;
	private int delay;
	private int waiting;
	/** Une voie est revenue depuis la dernière coupure : si ça recoupe, on attendra plus longtemps. */
	private boolean failedReturn;
	private int calm = CALM_TICKS;
	private double carry;

	public WallFeed(EnergyConfig config) {
		tripTicks = Math.max(1, (int) Math.round(config.secondes_avant_disjonction * 20));
		baseDelay = Math.max(1, (int) Math.round(config.secondes_retour * 20));
		maxDelay = Math.max(baseDelay, (int) Math.round(config.secondes_retour_max * 20));
		delay = baseDelay;
	}

	public int active() {
		return active;
	}

	public boolean isTripped() {
		return tripped;
	}

	/** Ticks passés en surcharge. */
	public int heat() {
		return heat;
	}

	public double heatShare() {
		return Math.min(1, heat / (double) tripTicks);
	}

	/** Reprend l'état sauvegardé par les amplis. */
	public void restore(int heat, boolean tripped) {
		this.heat = Math.max(0, heat);
		this.tripped = tripped;
	}

	public void rearm() {
		tripped = false;
		heat = 0;
		active = 7;
	}

	/** Demande des voies choisies. */
	public static double sum(double[] demand, int voices) {
		double sum = 0;

		for (Voice voice : Voice.ALL) {
			sum += (voices & voice.bit()) != 0 ? demand[voice.ordinal()] : 0;
		}

		return sum;
	}

	/**
	 * @param demand consommation de chaque voie, 0 si elle est coupée
	 * @param capacity puissance des amplis
	 * @param stored énergie présente dans les amplis
	 * @param sustained énergie que le réseau peut fournir longtemps, par tick
	 * @return énergie à retirer des amplis, entière ; le reste des fractions est gardé pour le tick suivant
	 */
	public long tick(double[] demand, double capacity, long stored, double sustained) {
		if (active == 7) {
			calm = Math.min(CALM_TICKS, calm + 1);
		}

		if (tripped || sum(demand, 7) <= 0) {
			heat = Math.max(0, heat - 1);
			active = 7;
			waiting = 0;
			return 0;
		}

		boolean cut = false;

		// Voice.ALL va de la basse à la tête : c'est l'ordre des coupures.
		for (Voice voice : Voice.ALL) {
			// Quand le réseau ne suit pas, la basse lâche à la moitié de la réserve et le kick au quart : les autres durent plus longtemps.
			boolean weak = sustained + EPSILON < Math.min(sum(demand, active), capacity)
					&& stored < (voice == Voice.BASS ? capacity : voice == Voice.KICK ? capacity / 2 : 0);

			if (!weak && need(demand, active, capacity) <= stored + EPSILON) {
				break;
			}

			if ((active & voice.bit()) != 0 && demand[voice.ordinal()] > 0) {
				active &= ~voice.bit();
				cut = true;
			}
		}

		if (cut) {
			// Une seule panne ne compte qu'une fois, même si les trois voies tombent l'une après l'autre.
			delay = calm >= CALM_TICKS ? baseDelay : failedReturn ? Math.min(maxDelay, delay * 2) : delay;
			failedReturn = false;
			calm = 0;
			waiting = 0;
		} else {
			bringBack(demand, capacity, sustained);
		}

		double playing = sum(demand, active);

		if (playing > capacity + EPSILON) {
			if (++heat >= tripTicks) {
				tripped = true;
				heat = 0;
			}
		} else {
			heat = Math.max(0, heat - 1);
		}

		carry += Math.min(playing, capacity);
		long whole = (long) Math.floor(carry + EPSILON);
		carry = Math.max(0, carry - whole);
		return whole;
	}

	/** Énergie à avoir en réserve pour ce tick, fraction en attente comprise. */
	private double need(double[] demand, int voices, double capacity) {
		double sum = Math.min(sum(demand, voices), capacity);
		return sum <= 0 ? 0 : Math.floor(carry + sum + EPSILON);
	}

	/** Une voie à la fois, la tête d'abord, et seulement si le courant est là depuis un moment. */
	private void bringBack(double[] demand, double capacity, double sustained) {
		for (int i = Voice.ALL.length - 1; i >= 0; i--) {
			Voice voice = Voice.ALL[i];

			if ((active & voice.bit()) != 0) {
				continue;
			}

			if (demand[i] <= 0) {
				active |= voice.bit();
				continue;
			}

			if (Math.min(sum(demand, active | voice.bit()), capacity) > sustained + EPSILON) {
				waiting = 0;
			} else if (++waiting >= delay) {
				active |= voice.bit();
				failedReturn = true;
				waiting = 0;
			}

			return;
		}
	}
}
