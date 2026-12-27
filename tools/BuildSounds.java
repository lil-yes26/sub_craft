import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Random;

/** Fabrique les bruits des machines, sans aucun enregistrement : ./gradlew buildSounds. Les OGG vont avec les sources du mod. */
public final class BuildSounds {
	private static final int RATE = 44100;

	private BuildSounds() {
	}

	public static void main(String[] args) throws Exception {
		Path folder = Path.of(args[0], "src/main/resources/assets/subcraft/sounds/machine");
		Files.createDirectories(folder);
		write(folder.resolve("engine.ogg"), engine(), 0.5);
		write(folder.resolve("trip.ogg"), trip(), 0.7);
		write(folder.resolve("overload.ogg"), overload(), 0.4);
	}

	/** Petit moteur : 25 explosions par seconde. Tout a une période entière en 2 secondes, la boucle est donc invisible. */
	private static double[] engine() {
		int length = RATE * 2;
		double[] out = new double[length];
		Random random = new Random(4);
		int strokes = 50;

		for (int s = 0; s < strokes; s++) {
			int start = s * length / strokes;
			double force = (s % 2 == 0 ? 1 : 0.75) * (0.88 + 0.12 * random.nextDouble());
			double low = 0;

			for (int i = 0; i < length / strokes * 3; i++) {
				double t = i / (double) RATE;
				low += (random.nextGaussian() - low) * 0.09;
				out[(start + i) % length] += force * (Math.sin(2 * Math.PI * 82 * t) * Math.exp(-t * 42) + low * 1.4 * Math.exp(-t * 60));
			}
		}

		for (int i = 0; i < length; i++) {
			double t = i / (double) RATE;
			out[i] += 0.10 * Math.sin(2 * Math.PI * 50 * t) + 0.05 * Math.sin(2 * Math.PI * 300 * t) * (1 + 0.4 * Math.sin(2 * Math.PI * 12.5 * t));
		}

		return out;
	}

	/** Claquement de disjoncteur : ressort, choc sourd et grésillement qui meurt. */
	private static double[] trip() {
		double[] out = new double[(int) (RATE * 0.7)];
		Random random = new Random(8);

		for (int i = 0; i < out.length; i++) {
			double t = i / (double) RATE;
			double spark = random.nextDouble() < 0.02 * Math.exp(-t * 6) ? random.nextGaussian() : 0;
			out[i] = random.nextGaussian() * Math.exp(-t * 220) + 0.9 * Math.sin(2 * Math.PI * (110 - 60 * t) * t) * Math.exp(-t * 20)
					+ 0.35 * Math.sin(2 * Math.PI * 1900 * t) * Math.exp(-t * 60) + 0.5 * spark;
		}

		return fade(out);
	}

	/** Grésillement d'ampli poussé trop loin, en boucle d'une seconde. */
	private static double[] overload() {
		double[] out = new double[RATE];
		Random random = new Random(15);

		for (int i = 0; i < out.length; i++) {
			double t = i / (double) RATE;
			double hum = Math.tanh(4 * Math.sin(2 * Math.PI * 100 * t)) * 0.35 + Math.tanh(3 * Math.sin(2 * Math.PI * 300 * t)) * 0.12;
			out[i] += hum;

			if (random.nextDouble() < 0.0022) {
				double force = 0.4 + 0.6 * random.nextDouble();

				for (int k = 0; k < 90; k++) {
					out[(i + k) % out.length] += force * random.nextGaussian() * Math.exp(-k / 18.0);
				}
			}
		}

		return out;
	}

	private static double[] fade(double[] out) {
		for (int i = 0; i < 2000; i++) {
			out[out.length - 1 - i] *= i / 2000.0;
		}

		return out;
	}

	private static void write(Path file, double[] signal, double level) throws Exception {
		double peak = 1.0E-9;

		for (double value : signal) {
			peak = Math.max(peak, Math.abs(value));
		}

		ByteBuffer bytes = ByteBuffer.allocate(signal.length * 2).order(ByteOrder.LITTLE_ENDIAN);

		for (double value : signal) {
			bytes.putShort((short) Math.round(32767 * level * value / peak));
		}

		String custom = System.getenv("FFMPEG");
		Process process = new ProcessBuilder(List.of(custom == null || custom.isBlank() ? "ffmpeg" : custom, "-v", "error", "-y", "-f", "s16le", "-ar",
				Integer.toString(RATE), "-ac", "1", "-i", "-", "-c:a", "libvorbis", "-q:a", "3", "-map_metadata", "-1", "-fflags", "+bitexact", "-flags:a",
				"+bitexact", file.toString())).redirectError(ProcessBuilder.Redirect.INHERIT).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();

		try (OutputStream stream = process.getOutputStream()) {
			stream.write(bytes.array());
		}

		if (process.waitFor() != 0) {
			throw new IllegalStateException("ffmpeg a échoué pour " + file);
		}

		System.out.println(file.getFileName() + " " + Files.size(file) / 1024 + " Ko");
	}
}
