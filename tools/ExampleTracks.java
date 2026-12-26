import java.util.Random;

/** Compose les quatre morceaux d'exemple : 16 mesures en 4/4, sans sample, tout est synthétisé ici. */
final class ExampleTracks {
	private static final double TAU = 2 * Math.PI;

	private final double bpm;
	private final int length;
	private final Random random;
	/** Batterie, basses (écrasées par le kick), et le reste (écrasé plus légèrement). */
	private final double[] drums;
	private final double[] bass;
	private final double[] music;
	private final double[] duck;

	private ExampleTracks(double bpm, long seed) {
		this.bpm = bpm;
		this.length = (int) Math.round(64 * 60 / bpm * Dsp.RATE / Dsp.LOW_RATIO) * Dsp.LOW_RATIO;
		this.random = new Random(seed);
		this.drums = new double[length];
		this.bass = new double[length];
		this.music = new double[length];
		this.duck = new double[length];
	}

	static double bpm(String name) {
		return switch (name) {
			case "tribe" -> 170;
			case "hardtek" -> 175;
			case "acid" -> 145;
			case "dub" -> 140;
			default -> throw new IllegalArgumentException("exemple inconnu : " + name + " (tribe, hardtek, acid ou dub)");
		};
	}

	static float[] compose(String name) {
		ExampleTracks track = new ExampleTracks(bpm(name), name.hashCode());

		switch (name) {
			case "tribe" -> track.tribe();
			case "hardtek" -> track.hardtek();
			case "acid" -> track.acid();
			default -> track.dub();
		}

		return track.master();
	}

	// ---- morceaux ; un pas = une double croche, 16 pas par mesure ----

	private void tribe() {
		int[] line = {0, 0, 0, 3, 0, 0, -2, 0, 0, 5, 0, 3, 0, 0, -2, -4};
		int[] call = {12, -99, 15, 12, -99, 10, -99, 12, -99, -99, 19, -99, 17, 15, -99, 10};

		for (int bar = 0; bar < 16; bar++) {
			boolean pause = bar == 7 || bar == 15;

			for (int step = 0; step < 16; step++) {
				double at = bar * 16 + step;

				if (step % 4 == 0 && !(pause && step >= 12)) {
					kick(at, 210, 47, 0.24, 2.6, 0.95);
				} else if (step % 4 != 0 && !(pause && step >= 12)) {
					note(bass, at, 0.8, hz(29 + line[(bar % 4 * 4 + step / 4) % 16] + (step % 4 == 3 && bar % 2 == 1 ? 12 : 0)), 0.5, 260, 900, 0.05, 2.2);
				}

				if (hit(step + bar % 4, 5, 16)) {
					tom(at, 150 + 40 * (bar / 4 % 2), 0.34);
				}

				if (bar >= 4 && hit(step + 3, 7, 16)) {
					tom(at, 245 + 30 * (step % 3), 0.22);
				}

				noise(at, 0.022, 0.10 + 0.05 * (step % 4 == 2 ? 1 : 0) + 0.03 * random.nextDouble(), 7500);

				if (step % 4 == 2) {
					noise(at, 0.075, 0.24, 6500);
				}

				if (bar >= 2 && (step == 4 || step == 12)) {
					clap(at, 0.36);
				}

				int answer = call[(step + bar / 2 % 2 * 5) % 16];

				if (bar >= 8 && bar != 15 && answer > -99) {
					fm(at, 1.3, hz(53 + answer), 1.5 + bar % 4, 0.17);
				} else if (bar >= 4 && bar < 8 && step % 6 == 0) {
					fm(at, 0.8, hz(65 + (bar % 2) * 3), 3.5, 0.12);
				}

				if (pause && step >= 8) {
					snare(at, 0.16 + 0.04 * (step - 8), 0.07);
				}
			}
		}

		echo(music, 3, 0.45, 2600);
		riser(6, 8, 0.10);
		riser(14, 16, 0.14);
	}

	private void hardtek() {
		int[] roots = {0, 0, 3, -2};
		int[] riff = {0, -99, 0, 3, -99, 0, -99, 7, -99, 5, 3, -99, 0, -99, -2, -99};

		for (int bar = 0; bar < 16; bar++) {
			int root = roots[bar / 2 % 4];
			boolean fill = bar % 4 == 3;

			for (int step = 0; step < 16; step++) {
				double at = bar * 16 + step;

				if (step % 4 == 0 && !(bar == 8 && step < 16 && step > 4) || fill && (step == 11 || step == 14)) {
					kick(at, 330, 50, 0.21, 7, 0.92);
				}

				if (step % 4 == 2) {
					note(bass, at, 1.7, hz(31 + root), 0.55, 420, 1400, 0.09, 4);
					noise(at, 0.09, 0.27, 7000);
				} else if (step % 4 == 3 && bar >= 4) {
					note(bass, at, 0.8, hz(43 + root), 0.34, 500, 1500, 0.05, 4);
				}

				if (bar >= 2 && step % 8 == 4) {
					snare(at, 0.42, 0.13);
				}

				if (bar >= 4 && step % 2 == 1) {
					noise(at, 0.02, 0.12, 9000);
				}

				if (bar >= 12 && step % 4 == 0) {
					noise(at, 0.28, 0.13, 8500);
				}

				if ((bar / 4 == 1 || bar / 4 == 3) && riff[step] > -99) {
					hoover(at, 1.6, hz(55 + root + riff[step]), 0.17);
				} else if (bar / 4 == 2 && (step == 0 || step == 6 || step == 12)) {
					hoover(at, 2.4, hz(43 + root + (step == 12 ? 7 : 0)), 0.17);
				}

				if (fill && step >= 8 && bar > 4) {
					snare(at, 0.10 + 0.04 * (step - 8), 0.05);
				}
			}
		}

		echo(music, 3, 0.3, 3500);
		riser(7, 8, 0.12);
		riser(14, 16, 0.12);
	}

	private void acid() {
		int[][] notes = {{0, 0, 12, 0, 3, 0, 0, 10, 0, 12, 0, 0, 7, 0, 3, 5}, {0, 12, 0, 15, 0, 0, 7, 0, 10, 0, 12, 0, 0, 3, 0, -2}};
		String[] gates = {"x.xxs.xxsx.xxsx.", "xxs.xsx.xxsx.xxs"};
		String[] accents = {"x..x..x...x..x..", "..x...x.x....x.."};
		double phase = 0;
		double frequency = hz(33);
		double envelope = 0;
		double level = 0;
		Svf filter = new Svf();
		double step = Dsp.RATE * 60 / bpm / 4;

		// Deux tours : le premier ne sert qu'à mettre le filtre dans l'état où la boucle recommence.
		for (int i = 0; i < 2 * length; i++) {
			double at = (i % length) / step;
			int index = (int) at % 16;
			int bar = (int) at / 16;
			int pattern = bar / 4 % 2;
			double inside = at - Math.floor(at);
			char gate = gates[pattern].charAt(index);
			boolean accent = accents[pattern].charAt(index) == 'x';
			double target = hz(33 + notes[pattern][index] + (bar % 4 == 3 && index >= 12 ? 12 : 0));
			frequency += (target - frequency) * (gate == 's' ? 0.0006 : 0.05);

			if (inside < 1 / step && gate == 'x') {
				envelope = accent ? 1.35 : 1;
			}

			envelope *= Math.exp(-1 / (Dsp.RATE * (accent ? 0.09 : 0.16)));
			double open = gate == '.' ? 0 : gate == 's' || inside < 0.62 ? 1 : 0;
			level += (open - level) * 0.004;
			phase = (phase + frequency / Dsp.RATE) % 1;
			double sweep = 0.5 - 0.5 * Math.cos(TAU * at / 256 * 2 - 0.6);
			double cutoff = 260 + 1500 * sweep + envelope * (700 + 2200 * sweep);
			double saw = 2 * phase - 1 - blep(phase, frequency / Dsp.RATE);
			double out = Math.tanh(filter.low(Math.tanh(saw * 1.4), cutoff, 7.5) * 1.6) * level;

			if (i >= length) {
				music[i - length] += out * (bar == 0 && index < 8 ? 0.24 : 0.36);
			}
		}

		for (int bar = 0; bar < 16; bar++) {
			boolean calm = bar == 8 || bar == 9;

			for (int s = 0; s < 16; s++) {
				double at = bar * 16 + s;

				if (s % 4 == 0 && !(calm && bar == 9 && s >= 8)) {
					kick(at, 190, 49, 0.27, 2, calm ? 0.6 : 0.92);
				}

				if (s % 4 == 2) {
					note(bass, at, 1.3, hz(33), 0.42, 180, 400, 0.08, 1.5);

					if (!calm) {
						noise(at, 0.11, 0.25, 7000);
					}
				}

				if (bar >= 4 && (s == 4 || s == 12) && !calm) {
					clap(at, 0.38);
				}

				if (bar >= 2) {
					noise(at, 0.018, s % 2 == 0 ? 0.08 : 0.13, 9000);
				}

				if (bar % 4 == 3 && s >= 12) {
					snare(at, 0.2 + 0.04 * (s - 12), 0.08);
				}
			}

			if (bar >= 8 && bar % 2 == 0) {
				chord(bar * 16, 30, hz(45), new int[] {0, 7, 10, 15}, 0.045);
			}
		}

		echo(music, 3, 0.25, 3000);
		riser(8, 10, 0.12);
	}

	private void dub() {
		int[] roots = {0, 0, -4, -2};
		int[] melody = {12, -99, -99, 15, -99, -99, 14, -99, 12, -99, 10, -99, 7, -99, -99, -99};

		for (int bar = 0; bar < 16; bar++) {
			int root = roots[bar / 2 % 4];
			boolean rest = bar == 11;

			if (!rest) {
				kick(bar * 16, 150, 45, 0.3, 1.8, 0.95);
				kick(bar * 16 + (bar % 2 == 0 ? 10 : 11), 150, 45, 0.26, 1.8, 0.75);

				if (bar % 4 == 3) {
					kick(bar * 16 + 14, 150, 45, 0.2, 1.8, 0.6);
				}
			}

			snare(bar * 16 + 8, 0.5, 0.16);

			if (bar % 4 == 3) {
				snare(bar * 16 + 15, 0.22, 0.08);
			}

			sub(bar * 16 + 2, 3.6, hz(31 + root), 0.55);
			sub(bar * 16 + 6, 1.8, hz(31 + root + (bar % 2 == 0 ? 0 : 7)), 0.5);
			sub(bar * 16 + 12, 3.4, hz(31 + root + (bar % 4 == 3 ? 3 : 0)), 0.55);

			for (int step = 0; step < 16; step++) {
				double at = bar * 16 + step;

				if (step % 4 == 2 && (bar < 4 || bar % 4 != 0 || step < 8)) {
					chord(at, 0.9, hz(55 + root), new int[] {0, 3, 7, 10}, 0.11);
				}

				if (bar >= 2 && (step % 2 == 0 || random.nextInt(4) == 0)) {
					noise(at + (step % 2 == 1 ? 0.15 : 0), 0.03, 0.10 + 0.05 * random.nextDouble(), 8000);
				}

				if (step == 14 && bar % 2 == 1) {
					noise(at, 0.2, 0.18, 6000);
				}

				if (bar >= 8 && bar < 14 && melody[(step + (bar % 2) * 3) % 16] > -99) {
					fm(at, 2.6, hz(55 + melody[(step + (bar % 2) * 3) % 16]), 0.7, 0.13);
				}
			}
		}

		echo(music, 3, 0.58, 1900);
		riser(10, 12, 0.08);
	}

	// ---- instruments ----

	private static double hz(double midi) {
		return 440 * Math.pow(2, (midi - 69) / 12);
	}

	/** Répartit count coups sur steps pas, le plus régulièrement possible (rythme euclidien). */
	private static boolean hit(int step, int count, int steps) {
		return Math.floorMod(step * count, steps) < count;
	}

	private int at(double step) {
		return (int) Math.round(step * Dsp.RATE * 60 / bpm / 4);
	}

	private void add(double[] target, int index, double value) {
		target[Math.floorMod(index, length)] += value;
	}

	private void kick(double step, double high, double low, double decay, double drive, double gain) {
		int start = at(step);
		int count = (int) (Dsp.RATE * decay * 2.2);
		double phase = 0;

		for (int i = 0; i < count; i++) {
			double t = i / (double) Dsp.RATE;
			phase += (low + (high - low) * Math.exp(-t / 0.022) + 700 * Math.exp(-t / 0.0025)) / Dsp.RATE;
			double envelope = Math.min(1, t / 0.0006) * Math.exp(-Math.pow(t / decay, 2.2)) * fadeOut(i, count);
			add(drums, start + i, Math.tanh(Math.sin(TAU * phase) * envelope * drive) / Math.tanh(drive) * gain);
		}

		int hold = (int) (Dsp.RATE * 60 / bpm * 0.9);

		for (int i = 0; i < hold; i++) {
			int index = Math.floorMod(start + i, length);
			duck[index] = Math.max(duck[index], Math.min(1, i / 60.0) * Math.exp(-Math.pow(i / (hold * 0.42), 2)));
		}
	}

	private static double fadeOut(int i, int count) {
		return Math.min(1, (count - i) / 300.0);
	}

	private void note(double[] target, double step, double steps, double frequency, double gain, double cutoff, double open, double decay, double drive) {
		int start = at(step);
		int count = at(steps);
		double phase = 0;
		Svf filter = new Svf();

		for (int i = 0; i < count; i++) {
			double t = i / (double) Dsp.RATE;
			phase = (phase + frequency / Dsp.RATE) % 1;
			double saw = 2 * phase - 1 - blep(phase, frequency / Dsp.RATE);
			double out = filter.low(saw + 0.5 * Math.sin(TAU * phase), cutoff + open * Math.exp(-t / decay), 1.4);
			add(target, start + i, Math.tanh(out * drive) / Math.tanh(drive) * gain * Math.min(1, i / 80.0) * fadeOut(i, count));
		}
	}

	private void sub(double step, double steps, double frequency, double gain) {
		int start = at(step);
		int count = at(steps);

		for (int i = 0; i < count; i++) {
			double p = TAU * frequency * i / Dsp.RATE;
			double tone = Math.sin(p) + 0.28 * Math.sin(2 * p) + 0.10 * Math.sin(3 * p);
			add(bass, start + i, Math.tanh(tone * 1.2) * gain * Math.min(1, i / 400.0) * Math.min(1, (count - i) / 1500.0));
		}
	}

	private void tom(double step, double frequency, double gain) {
		int start = at(step);
		int count = Dsp.RATE / 4;
		double phase = 0;

		for (int i = 0; i < count; i++) {
			double t = i / (double) Dsp.RATE;
			phase += frequency * (1 + 0.6 * Math.exp(-t / 0.02)) / Dsp.RATE;
			add(drums, start + i, (Math.sin(TAU * phase) + 0.25 * Math.sin(TAU * phase * 1.59)) * Math.exp(-t / 0.06) * gain * fadeOut(i, count)
					* Math.min(1, i / 30.0));
		}
	}

	private void noise(double step, double decay, double gain, double cutoff) {
		int start = at(step);
		int count = (int) (Dsp.RATE * decay * 5);
		Svf filter = new Svf();

		for (int i = 0; i < count; i++) {
			double metal = Math.signum(Math.sin(TAU * 5231.0 * i / Dsp.RATE)) * Math.signum(Math.sin(TAU * 7919.0 * i / Dsp.RATE));
			double out = filter.high((random.nextDouble() * 2 - 1) * 0.8 + metal * 0.3, cutoff, 0.9);
			add(drums, start + i, out * gain * Math.exp(-i / (Dsp.RATE * decay)) * fadeOut(i, count) * Math.min(1, i / 20.0));
		}
	}

	private void clap(double step, double gain) {
		int start = at(step);
		int count = Dsp.RATE / 4;
		Svf filter = new Svf();

		for (int i = 0; i < count; i++) {
			double t = i / (double) Dsp.RATE;
			double envelope = t < 0.03 ? Math.exp(-(t % 0.010) / 0.004) : Math.exp(-(t - 0.03) / 0.055);
			add(drums, start + i, filter.band(random.nextDouble() * 2 - 1, 1500, 1.4) * envelope * gain * 1.6 * fadeOut(i, count));
		}
	}

	private void snare(double step, double gain, double decay) {
		int start = at(step);
		int count = (int) (Dsp.RATE * decay * 5);
		Svf filter = new Svf();

		for (int i = 0; i < count; i++) {
			double t = i / (double) Dsp.RATE;
			double body = Math.sin(TAU * (190 * t + 1.6 * (1 - Math.exp(-t / 0.012)))) * Math.exp(-t / 0.05);
			double rattle = filter.high(random.nextDouble() * 2 - 1, 1800, 0.8) * Math.exp(-t / decay);
			add(drums, start + i, (0.7 * body + 0.6 * rattle) * gain * fadeOut(i, count) * Math.min(1, i / 20.0));
		}
	}

	private void fm(double step, double steps, double frequency, double index, double gain) {
		int start = at(step);
		int count = at(steps);

		for (int i = 0; i < count; i++) {
			double t = i / (double) Dsp.RATE;
			double envelope = Math.exp(-t / 0.13);
			double modulation = Math.sin(TAU * frequency * 1.41 * t) * index * envelope;
			add(music, start + i, Math.sin(TAU * frequency * t + modulation) * envelope * gain * Math.min(1, i / 100.0) * fadeOut(i, count));
		}
	}

	private void hoover(double step, double steps, double frequency, double gain) {
		int start = at(step);
		int count = at(steps);
		double[] detune = {-0.13, -0.05, 0.04, 0.12, -12.03};
		double[] phases = new double[detune.length];
		Svf filter = new Svf();

		for (int i = 0; i < count; i++) {
			double t = i / (double) Dsp.RATE;
			double bend = -5 * Math.exp(-t / 0.035);
			double sum = 0;

			for (int k = 0; k < detune.length; k++) {
				double delta = frequency * Math.pow(2, (detune[k] + bend) / 12) / Dsp.RATE;
				phases[k] = (phases[k] + delta) % 1;
				sum += 2 * phases[k] - 1 - blep(phases[k], delta);
			}

			add(music, start + i, Math.tanh(filter.low(sum * 0.5, 900 + 3800 * Math.exp(-t / 0.12), 1.2)) * gain * Math.min(1, i / 120.0)
					* Math.min(1, (count - i) / 600.0));
		}
	}

	private void chord(double step, double steps, double frequency, int[] notes, double gain) {
		int start = at(step);
		int count = at(steps);
		boolean pad = steps > 8;

		for (int note : notes) {
			double pitch = frequency * Math.pow(2, note / 12.0);
			double phase = random.nextDouble();
			double other = random.nextDouble();
			Svf filter = new Svf();

			for (int i = 0; i < count; i++) {
				phase = (phase + pitch / Dsp.RATE) % 1;
				other = (other + pitch * 1.006 / Dsp.RATE) % 1;
				double saw = 2 * phase - 1 - blep(phase, pitch / Dsp.RATE) + 2 * other - 1 - blep(other, pitch * 1.006 / Dsp.RATE);
				double shape = pad ? Math.sin(Math.PI * i / count) : Math.min(1, i / 60.0) * Math.exp(-i / (Dsp.RATE * 0.09)) * fadeOut(i, count);
				add(music, start + i, filter.low(saw, pad ? 700 + 900 * (double) i / count : 1500, 1) * shape * gain);
			}
		}
	}

	private void riser(int fromBar, int toBar, double gain) {
		int start = at(fromBar * 16);
		int count = at((toBar - fromBar) * 16);
		Svf filter = new Svf();

		for (int i = 0; i < count; i++) {
			double t = i / (double) count;
			add(music, start + i, filter.band(random.nextDouble() * 2 - 1, 500 + 6500 * t * t, 3) * t * t * gain * Math.min(1, (count - i) / 400.0));
		}
	}

	/** Écho filtré ; trois tours de boucle pour que les répétitions de la fin arrivent au début. */
	private void echo(double[] target, double steps, double feedback, double cutoff) {
		int delay = at(steps);
		double[] line = new double[length];
		Svf filter = new Svf();

		for (int i = 0; i < 3 * length; i++) {
			int index = i % length;
			line[index] = filter.low(target[index] + line[Math.floorMod(index - delay, length)] * feedback, cutoff, 0.7);
		}

		double[] dry = target.clone();

		for (int i = 0; i < length; i++) {
			target[i] = dry[i] + line[Math.floorMod(i - delay, length)] * feedback;
		}
	}

	private float[] master() {
		float[] out = new float[length];

		for (int i = 0; i < length; i++) {
			double sum = drums[i] + bass[i] * (1 - 0.85 * duck[i]) + music[i] * (1 - 0.35 * duck[i]);
			out[i] = (float) (Math.tanh(sum * 0.95) * 0.95);
		}

		return out;
	}

	/** Adoucit le saut d'une dent de scie pour limiter le repliement. */
	private static double blep(double phase, double delta) {
		if (phase < delta) {
			double t = phase / delta;
			return t + t - t * t - 1;
		}

		if (phase > 1 - delta) {
			double t = (phase - 1) / delta;
			return t * t + t + t + 1;
		}

		return 0;
	}

	/** Filtre résonant dont la fréquence peut bouger à chaque échantillon. */
	private static final class Svf {
		private double s1;
		private double s2;
		private double high;
		private double band;
		private double low;

		private void run(double x, double cutoff, double q) {
			double g = Math.tan(Math.PI * Math.min(cutoff, 18000) / Dsp.RATE);
			double k = 1 / q;
			high = (x - (k + g) * s1 - s2) / (1 + k * g + g * g);
			band = g * high + s1;
			low = g * band + s2;
			s1 = g * high + band;
			s2 = g * band + low;
		}

		double low(double x, double cutoff, double q) {
			run(x, cutoff, q);
			return low;
		}

		double band(double x, double cutoff, double q) {
			run(x, cutoff, q);
			return band / q;
		}

		double high(double x, double cutoff, double q) {
			run(x, cutoff, q);
			return high;
		}
	}
}
