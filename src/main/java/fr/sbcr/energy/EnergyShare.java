package fr.sbcr.energy;

/** Partage équitable d'une quantité entre des demandes. */
public final class EnergyShare {
	private EnergyShare() {
	}

	/**
	 * Chacun reçoit la même part, sans dépasser sa demande ; ce qui reste va aux autres.
	 *
	 * @param turn décide qui reçoit l'unité en trop ; le faire avancer à chaque tick pour que ce ne soit pas toujours le même
	 */
	public static long[] split(long total, long[] wants, long turn) {
		long[] parts = new long[wants.length];
		long left = total;

		while (left > 0) {
			int hungry = 0;

			for (int i = 0; i < wants.length; i++) {
				hungry += parts[i] < wants[i] ? 1 : 0;
			}

			if (hungry == 0) {
				break;
			}

			long share = left / hungry;

			for (int k = 0; k < wants.length && left > 0; k++) {
				int i = share > 0 ? k : (int) Math.floorMod(turn + k, (long) wants.length);
				long given = Math.min(Math.max(share, 1), wants[i] - parts[i]);

				if (given > 0) {
					parts[i] += given;
					left -= given;
				}
			}
		}

		return parts;
	}

	public static long sum(long[] values) {
		long sum = 0;

		for (long value : values) {
			sum += value;
		}

		return sum;
	}
}
