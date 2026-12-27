/** Traitements audio de la banque de son. Tous les signaux sont mono, à 44100 Hz, et traités en boucle. */
final class Dsp {
	static final int RATE = 44100;
	/** Rapport entre la fréquence de la tête (44100 Hz) et celle des voies graves (11025 Hz). */
	static final int LOW_RATIO = 4;

	private Dsp() {
	}

	/** Les trois voies ; leur somme redonne exactement le signal de départ. */
	record Voices(float[] bass, float[] kick, float[] head) {
	}

	/**
	 * Crossover Linkwitz-Riley 24 dB/octave sans déphasage : un Butterworth du 2e ordre passé dans les deux sens a la pente
	 * d'un Linkwitz-Riley du 4e ordre, et ses deux moitiés s'additionnent exactement à 1.
	 */
	static Voices split(float[] mix, double lowCut, double highCut) {
		double[] full = new double[mix.length];

		for (int i = 0; i < mix.length; i++) {
			full[i] = mix[i];
		}

		double[] low = zeroPhase(full, Biquad.lowPass(highCut, Math.sqrt(0.5)));
		double[] sub = zeroPhase(low, Biquad.lowPass(lowCut, Math.sqrt(0.5)));
		Voices voices = new Voices(new float[mix.length], new float[mix.length], new float[mix.length]);

		for (int i = 0; i < mix.length; i++) {
			voices.bass[i] = (float) sub[i];
			voices.kick[i] = (float) (low[i] - sub[i]);
			voices.head[i] = (float) (full[i] - low[i]);
		}

		return voices;
	}

	private static double[] zeroPhase(double[] signal, Biquad filter) {
		double[] out = filter.loop(signal);
		reverse(out);
		out = filter.loop(out);
		reverse(out);
		return out;
	}

	private static void reverse(double[] signal) {
		for (int i = 0, j = signal.length - 1; i < j; i++, j--) {
			double value = signal[i];
			signal[i] = signal[j];
			signal[j] = value;
		}
	}

	/** Passe de 44100 à 11025 Hz. Les voies graves n'ont plus rien au-dessus de 5 kHz : un échantillon sur quatre suffit. */
	static float[] decimate(float[] signal) {
		float[] out = new float[signal.length / LOW_RATIO];

		for (int i = 0; i < out.length; i++) {
			out[i] = signal[i * LOW_RATIO];
		}

		return out;
	}

	/** Revient à 44100 Hz (sinus cardinal fenêtré), pour les contrôles. */
	static float[] interpolate(float[] signal) {
		int half = 16;
		float[] out = new float[signal.length * LOW_RATIO];

		for (int i = 0; i < out.length; i++) {
			int base = i / LOW_RATIO;
			double fraction = (i % LOW_RATIO) / (double) LOW_RATIO;
			double sum = 0;

			for (int k = -half + 1; k <= half; k++) {
				double x = k - fraction;
				double window = 0.5 + 0.5 * Math.cos(Math.PI * x / (half + 1));
				double sinc = Math.abs(x) < 1e-9 ? 1 : Math.sin(Math.PI * x) / (Math.PI * x);
				sum += signal[Math.floorMod(base + k, signal.length)] * sinc * window;
			}

			out[i] = (float) sum;
		}

		return out;
	}

	/** Force des coups de chaque voie, 40 fois par seconde, un octet par valeur : d'abord toute la première voie, puis la seconde. */
	static byte[] punches(float[]... voices) {
		int count = Math.max(1, Math.round(voices[0].length * 40F / RATE));
		byte[] out = new byte[count * voices.length];

		for (int v = 0; v < voices.length; v++) {
			double[] power = new double[count];
			double[] punch = new double[count];
			double most = 1e-9;

			for (int i = 0; i < count; i++) {
				int from = (int) ((long) i * voices[v].length / count);
				int to = (int) ((long) (i + 1) * voices[v].length / count);

				for (int k = from; k < to; k++) {
					power[i] += voices[v][k] * voices[v][k] / (to - from);
				}

				power[i] = Math.sqrt(power[i]);
			}

			// Un coup dépasse ce qu'on entendait juste avant ; une basse tenue ne fait donc pas trembler en continu.
			for (int i = 0; i < count; i++) {
				double before = 0;

				for (int k = 1; k <= 16; k++) {
					before += power[Math.floorMod(i - k, count)] / 16;
				}

				punch[i] = Math.max(0, power[i] - 0.7 * before);
				most = Math.max(most, punch[i]);
			}

			for (int i = 0; i < count; i++) {
				out[v * count + i] = (byte) Math.round(255 * punch[i] / most);
			}
		}

		return out;
	}

	static double peak(float[] signal) {

		double peak = 0;

		for (float value : signal) {
			peak = Math.max(peak, Math.abs(value));
		}

		return peak;
	}

	static double decibels(double value) {
		return 20 * Math.log10(Math.max(value, 1e-9));
	}

	/** Volume perçu en LUFS (ITU-R BS.1770, avec ses deux seuils). */
	static double loudness(float[] signal) {
		double[] weighted = new double[signal.length];

		for (int i = 0; i < signal.length; i++) {
			weighted[i] = signal[i];
		}

		weighted = Biquad.highPass(38.135, 0.5003).loop(Biquad.highShelf(1681.97, 0.7072, 3.9998).loop(weighted));
		int block = Math.min(signal.length, RATE * 2 / 5);
		int step = Math.max(1, block / 4);
		int count = (signal.length - block) / step + 1;
		double[] powers = new double[count];

		for (int b = 0; b < count; b++) {
			double sum = 0;

			for (int i = b * step; i < b * step + block; i++) {
				sum += weighted[i] * weighted[i];
			}

			powers[b] = sum / block;
		}

		double absolute = Math.pow(10, (-70 + 0.691) / 10);
		double relative = mean(powers, absolute) * 0.1;
		return -0.691 + 10 * Math.log10(Math.max(mean(powers, Math.max(absolute, relative)), 1e-12));
	}

	private static double mean(double[] powers, double threshold) {
		double sum = 0;
		int count = 0;

		for (double power : powers) {
			if (power > threshold) {
				sum += power;
				count++;
			}
		}

		return count == 0 ? 0 : sum / count;
	}

	/** Énergie sous low, entre low et high, et au-dessus de high (Hz), en fractions du total. */
	static double[] bands(float[] signal, double low, double high) {
		int size = 1 << 15;
		double[] energy = new double[3];

		for (int start = 0; start + size <= signal.length; start += size / 2) {
			double[] re = new double[size];
			double[] im = new double[size];

			for (int i = 0; i < size; i++) {
				re[i] = signal[start + i] * (0.5 - 0.5 * Math.cos(2 * Math.PI * i / size));
			}

			fft(re, im);

			for (int k = 1; k < size / 2; k++) {
				double frequency = k * (double) RATE / size;
				energy[frequency < low ? 0 : frequency < high ? 1 : 2] += re[k] * re[k] + im[k] * im[k];
			}
		}

		double total = Math.max(energy[0] + energy[1] + energy[2], 1e-20);
		return new double[] {energy[0] / total, energy[1] / total, energy[2] / total};
	}

	private static void fft(double[] re, double[] im) {
		int n = re.length;

		for (int i = 1, j = 0; i < n; i++) {
			int bit = n >> 1;

			for (; (j & bit) != 0; bit >>= 1) {
				j ^= bit;
			}

			j ^= bit;

			if (i < j) {
				double value = re[i];
				re[i] = re[j];
				re[j] = value;
			}
		}

		for (int length = 2; length <= n; length <<= 1) {
			double angle = -2 * Math.PI / length;

			for (int k = 0; k < length / 2; k++) {
				double wr = Math.cos(angle * k);
				double wi = Math.sin(angle * k);

				for (int i = k; i < n; i += length) {
					int j = i + length / 2;
					double xr = re[j] * wr - im[j] * wi;
					double xi = re[j] * wi + im[j] * wr;
					re[j] = re[i] - xr;
					im[j] = im[i] - xi;
					re[i] += xr;
					im[i] += xi;
				}
			}
		}
	}

	/** Filtre du 2e ordre (formules de Robert Bristow-Johnson). */
	record Biquad(double b0, double b1, double b2, double a1, double a2) {
		static Biquad lowPass(double frequency, double q) {
			double w = 2 * Math.PI * frequency / RATE;
			double alpha = Math.sin(w) / (2 * q);
			double c = Math.cos(w);
			double a0 = 1 + alpha;
			return new Biquad((1 - c) / 2 / a0, (1 - c) / a0, (1 - c) / 2 / a0, -2 * c / a0, (1 - alpha) / a0);
		}

		static Biquad highPass(double frequency, double q) {
			double w = 2 * Math.PI * frequency / RATE;
			double alpha = Math.sin(w) / (2 * q);
			double c = Math.cos(w);
			double a0 = 1 + alpha;
			return new Biquad((1 + c) / 2 / a0, -(1 + c) / a0, (1 + c) / 2 / a0, -2 * c / a0, (1 - alpha) / a0);
		}

		static Biquad highShelf(double frequency, double q, double gain) {
			double a = Math.pow(10, gain / 40);
			double w = 2 * Math.PI * frequency / RATE;
			double alpha = Math.sin(w) / (2 * q);
			double c = Math.cos(w);
			double r = 2 * Math.sqrt(a) * alpha;
			double a0 = a + 1 - (a - 1) * c + r;
			return new Biquad(a * (a + 1 + (a - 1) * c + r) / a0, -2 * a * (a - 1 + (a + 1) * c) / a0, a * (a + 1 + (a - 1) * c - r) / a0,
					2 * (a - 1 - (a + 1) * c) / a0, (a + 1 - (a - 1) * c - r) / a0);
		}

		/** Filtre une boucle : la fin sert à préparer le début, donc rien ne claque au raccord. */
		double[] loop(double[] signal) {
			double[] out = new double[signal.length];
			double z1 = 0;
			double z2 = 0;

			for (int i = -Math.min(signal.length, RATE); i < signal.length; i++) {
				double x = signal[i < 0 ? i + signal.length : i];
				double y = b0 * x + z1;
				z1 = b1 * x - a1 * y + z2;
				z2 = b2 * x - a2 * y;

				if (i >= 0) {
					out[i] = y;
				}
			}

			return out;
		}
	}
}
