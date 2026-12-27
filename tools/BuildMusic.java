import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.Channels;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;

/**
 * ./gradlew buildMusic : transforme music/bank.json et les fichiers de music/ en vinyles du mod.
 * ./gradlew checkMusic : mesure le résultat (mono, durées, saturation, filtrage).
 * Mode d'emploi dans docs/musique.md.
 */
public final class BuildMusic {
	/** À augmenter quand le traitement change : les vinyles sont alors tous refaits. */
	private static final String VERSION = "2";
	private static final Set<String> AUDIO = Set.of("mp3", "wav", "flac", "ogg");
	private static final List<String> PATTERNS = List.of("uni", "spirale", "eclair", "smiley");
	private static final Map<String, List<String>> PLACES = Map.of(
			"commun", List.of("village", "mine"),
			"rare", List.of("donjon", "epave", "temple"),
			"legendaire", List.of("cite_antique", "cite_end"));
	private static final Set<String> KNOWN_PLACES = Set.of("village", "mine", "donjon", "epave", "temple", "cite_antique", "cite_end",
			"hangar", "avant_poste", "prison_dj", "temple_frequences");
	private static final List<String> COLORS = List.of("#e8433a", "#f28c28", "#f5d033", "#58c04a", "#35b6d6", "#4a63e0", "#a04be0", "#e85bb0");
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
	private static final String[] VOICES = {"bass", "kick", "head"};

	private final Path music;
	private final Path output;
	private final Path cache;
	private final Path machineSounds;
	private final String ffmpeg;
	private final List<String> errors = new ArrayList<>();
	private final List<String> warnings = new ArrayList<>();

	private BuildMusic(Path root) {
		this.music = root.resolve("music");
		this.output = root.resolve("src/generated/resources");
		this.cache = root.resolve("build/music");
		this.machineSounds = root.resolve("tools/machine_sounds.json");
		String custom = System.getenv("FFMPEG");
		this.ffmpeg = custom == null || custom.isBlank() ? "ffmpeg" : custom;
	}

	/** Un vinyle, une fois ses réglages vérifiés ; end vaut -1 pour aller jusqu'à la fin. */
	private record Entry(JsonObject json, String id, String example, Path file, double start, double end, double fade) {
		String text(String key) {
			return json.get(key).getAsString();
		}
	}

	private record Settings(double lowCut, double highCut, double loudness, double fade) {
	}

	private record Result(int samples, double loudness, double peak, boolean reused, long bytes) {
		double seconds() {
			return samples / (double) Dsp.RATE;
		}
	}

	private static final class Problem extends Exception {
		private Problem(String message) {
			super(message);
		}
	}

	public static void main(String[] args) throws Exception {
		BuildMusic tool = new BuildMusic(Path.of(args[0]));
		boolean ok;

		try {
			ok = args.length > 1 && args[1].equals("check") ? tool.check() : tool.build();
		} catch (Problem problem) {
			System.err.println("ERREUR : " + problem.getMessage());
			ok = false;
		}

		if (!ok) {
			System.exit(1);
		}
	}

	// ---- buildMusic ----

	private boolean build() throws Exception {
		requireFfmpeg();
		Files.createDirectories(music);
		JsonObject bank = readBank();
		String before = GSON.toJson(bank);
		complete(bank);
		String after = GSON.toJson(bank);

		if (!Files.exists(bankFile()) || !before.equals(after)) {
			Files.writeString(bankFile(), after + "\n");
			System.out.println("music/bank.json complété.");
		}

		Settings settings = settings(bank);
		List<Entry> entries = entries(bank, settings);

		if (!errors.isEmpty()) {
			errors.forEach(error -> System.err.println("ERREUR : " + error));
			System.err.println(errors.size() + " erreur(s). Rien n'a été généré, les vinyles existants sont intacts.");
			return false;
		}

		Map<String, Result> results = new TreeMap<>();

		try (ExecutorService workers = Executors.newFixedThreadPool(3)) {
			Map<String, Future<Result>> jobs = new TreeMap<>();
			entries.forEach(entry -> jobs.put(entry.id, workers.submit(() -> process(entry, settings))));

			for (Map.Entry<String, Future<Result>> job : jobs.entrySet()) {
				results.put(job.getKey(), job.getValue().get());
			}
		} catch (ExecutionException exception) {
			throw exception.getCause() instanceof Problem problem ? problem : exception;
		}

		write(entries, results);
		report(entries, results);
		return true;
	}

	private Path bankFile() {
		return music.resolve("bank.json");
	}

	private JsonObject readBank() throws IOException, Problem {
		if (!Files.exists(bankFile())) {
			return new JsonObject();
		}

		try {
			return JsonParser.parseString(Files.readString(bankFile())).getAsJsonObject();
		} catch (JsonParseException | IllegalStateException exception) {
			throw new Problem("music/bank.json n'est pas un JSON valide (virgule ou guillemet oublié ?) : " + exception.getMessage());
		}
	}

	/** Ajoute ce qui manque, sans jamais toucher à une valeur déjà écrite. */
	private void complete(JsonObject bank) throws IOException, Problem {
		if (!bank.has("reglages")) {
			bank.add("reglages", new JsonObject());
		}

		JsonObject settings = bank.getAsJsonObject("reglages");
		fill(settings, "coupure_basse_kick", new JsonPrimitive(90));
		fill(settings, "coupure_kick_tete", new JsonPrimitive(300));
		fill(settings, "volume_lufs", new JsonPrimitive(-14));
		fill(settings, "fondu", new JsonPrimitive(0.25));

		if (!bank.has("vinyles")) {
			JsonArray list = new JsonArray();
			list.add(example("tribe", "Tribu de la carrière", "Tribe", "#f28c28", "spirale", "commun", "c:dyes/orange", null));
			list.add(example("hardtek", "Hangar 175", "Hardtek", "#e8433a", "eclair", "commun", "c:dyes/red", null));
			list.add(example("dub", "Brouillard de basse", "Dub", "#58c04a", "uni", "rare", "c:dyes/green", null));
			list.add(example("acid", "Cristal acide", "Acid", "#f5d033", "smiley", "legendaire", "c:dyes/yellow", "subcraft:resonance_crystal"));
			bank.add("vinyles", list);
		}

		JsonArray list = bank.getAsJsonArray("vinyles");
		Set<String> ids = new HashSet<>();
		Set<String> files = new HashSet<>();

		for (JsonElement element : list) {
			JsonObject vinyl = element.getAsJsonObject();

			if (vinyl.has("id")) {
				ids.add(vinyl.get("id").getAsString());
			}

			if (vinyl.has("fichier")) {
				files.add(vinyl.get("fichier").getAsString().replace('\\', '/').toLowerCase(Locale.ROOT));
			}
		}

		try (Stream<Path> found = Files.walk(music)) {
			for (Path path : found.filter(Files::isRegularFile).sorted().toList()) {
				String name = music.relativize(path).toString().replace('\\', '/');

				if (AUDIO.contains(extension(name)) && !files.contains(name.toLowerCase(Locale.ROOT))) {
					JsonObject vinyl = new JsonObject();
					vinyl.addProperty("fichier", name);
					list.add(vinyl);
					System.out.println("Nouveau morceau : " + name);
				}
			}
		}

		for (JsonElement element : list) {
			JsonObject vinyl = element.getAsJsonObject();
			String file = vinyl.has("fichier") ? vinyl.get("fichier").getAsString() : vinyl.has("exemple") ? vinyl.get("exemple").getAsString() : "vinyle";
			String name = file.replaceAll("^.*/", "").replaceAll("\\.[^.]*$", "");
			String[] parts = name.split(" - ", 2);

			if (!vinyl.has("id")) {
				String base = slug(vinyl.has("titre") ? vinyl.get("titre").getAsString() : name);
				String id = base;

				for (int i = 2; ids.contains(id); i++) {
					id = base + "_" + i;
				}

				vinyl.addProperty("id", id);
			}

			String id = vinyl.get("id").getAsString();
			ids.add(id);
			fill(vinyl, "titre", new JsonPrimitive(parts[parts.length - 1].strip()));
			fill(vinyl, "artiste", new JsonPrimitive(parts.length > 1 ? parts[0].strip() : "Inconnu"));
			fill(vinyl, "style", new JsonPrimitive("Free party"));

			if (!vinyl.has("exemple")) {
				fill(vinyl, "debut", new JsonPrimitive("0:00"));
				fill(vinyl, "fin", new JsonPrimitive("fin"));
			}

			fill(vinyl, "couleur", new JsonPrimitive(COLORS.get(Math.floorMod(id.hashCode(), COLORS.size()))));
			fill(vinyl, "motif", new JsonPrimitive(PATTERNS.get(Math.floorMod(id.hashCode() / 8, PATTERNS.size()))));
			fill(vinyl, "rarete", new JsonPrimitive("commun"));

			if (!vinyl.has("lieux")) {
				JsonArray places = new JsonArray();
				PLACES.getOrDefault(plain(vinyl.get("rarete").getAsString()), List.of()).forEach(places::add);
				vinyl.add("lieux", places);
			}

			fill(vinyl, "actif", new JsonPrimitive(true));
		}
	}

	private static JsonObject example(String id, String title, String style, String color, String pattern, String rarity, String dye, String extra) {
		JsonObject vinyl = new JsonObject();
		vinyl.addProperty("id", id);
		vinyl.addProperty("exemple", id);
		vinyl.addProperty("titre", title);
		vinyl.addProperty("artiste", "Subcraft");
		vinyl.addProperty("style", style);
		vinyl.addProperty("bpm", (int) ExampleTracks.bpm(id));
		vinyl.addProperty("couleur", color);
		vinyl.addProperty("motif", pattern);
		vinyl.addProperty("rarete", rarity);
		JsonArray recipe = new JsonArray();
		recipe.add("#" + dye);

		if (extra != null) {
			recipe.add(extra);
		}

		vinyl.add("recette", recipe);
		return vinyl;
	}

	private static void fill(JsonObject object, String key, JsonElement value) {
		if (!object.has(key)) {
			object.add(key, value);
		}
	}

	private Settings settings(JsonObject bank) throws Problem {
		JsonObject json = bank.getAsJsonObject("reglages");

		try {
			Settings settings = new Settings(json.get("coupure_basse_kick").getAsDouble(), json.get("coupure_kick_tete").getAsDouble(),
					json.get("volume_lufs").getAsDouble(), json.get("fondu").getAsDouble());

			if (settings.lowCut < 30 || settings.highCut <= settings.lowCut || settings.highCut > 1000) {
				throw new Problem("reglages : il faut 30 <= coupure_basse_kick < coupure_kick_tete <= 1000 Hz.");
			}

			if (settings.loudness > -8 || settings.loudness < -40 || settings.fade < 0 || settings.fade > 10) {
				throw new Problem("reglages : volume_lufs doit être entre -40 et -8, et fondu entre 0 et 10 secondes.");
			}

			return settings;
		} catch (NumberFormatException | IllegalStateException | UnsupportedOperationException exception) {
			throw new Problem("reglages : chaque valeur doit être un nombre.");
		}
	}

	private List<Entry> entries(JsonObject bank, Settings settings) throws IOException, InterruptedException {
		List<Entry> entries = new ArrayList<>();
		Set<String> ids = new HashSet<>();
		Map<Path, Double> durations = new TreeMap<>();

		for (JsonElement element : bank.getAsJsonArray("vinyles")) {
			JsonObject json = element.getAsJsonObject();
			String id = json.get("id").getAsString();

			try {
				if (!id.matches("[a-z0-9_]+")) {
					throw new Problem("l'id ne peut contenir que des minuscules, des chiffres et _");
				}

				if (!ids.add(id)) {
					throw new Problem("cet id est utilisé deux fois");
				}

				if (!json.get("actif").getAsBoolean()) {
					continue;
				}

				entries.add(entry(json, id, settings, durations));
			} catch (Problem problem) {
				errors.add("vinyle « " + id + " » : " + problem.getMessage() + ".");
			} catch (NumberFormatException | IllegalStateException | UnsupportedOperationException exception) {
				errors.add("vinyle « " + id + " » : une valeur n'a pas le bon type (" + exception.getMessage() + ").");
			}
		}

		return entries;
	}

	private Entry entry(JsonObject json, String id, Settings settings, Map<Path, Double> durations) throws Problem, IOException, InterruptedException {
		if (!json.get("couleur").getAsString().matches("#[0-9a-fA-F]{6}")) {
			throw new Problem("couleur invalide, il faut par exemple \"#ff8800\"");
		}

		if (!PATTERNS.contains(plain(json.get("motif").getAsString()))) {
			throw new Problem("motif inconnu, choisir uni, spirale, eclair ou smiley");
		}

		if (!PLACES.containsKey(plain(json.get("rarete").getAsString()))) {
			throw new Problem("rareté inconnue, choisir commun, rare ou legendaire");
		}

		if (json.has("bpm") && !json.get("bpm").isJsonNull() && !(json.get("bpm").getAsDouble() > 0)) {
			throw new Problem("bpm invalide, mettre un nombre positif ou retirer la ligne");
		}

		for (JsonElement place : json.getAsJsonArray("lieux")) {
			if (!KNOWN_PLACES.contains(place.getAsString())) {
				warnings.add(id + " : lieu inconnu « " + place.getAsString() + " », aucun coffre ne l'utilise.");
			}
		}

		if (json.has("exemple")) {
			String example = json.get("exemple").getAsString();

			try {
				ExampleTracks.bpm(example);
			} catch (IllegalArgumentException exception) {
				throw new Problem(exception.getMessage());
			}

			return new Entry(json, id, example, null, 0, -1, 0);
		}

		if (!json.has("fichier")) {
			throw new Problem("il manque \"fichier\"");
		}

		Path file = music.resolve(json.get("fichier").getAsString()).normalize();

		if (!Files.isRegularFile(file)) {
			throw new Problem("fichier absent : music/" + json.get("fichier").getAsString());
		}

		if (!durations.containsKey(file)) {
			durations.put(file, duration(file));
		}

		double duration = durations.get(file);
		double start = time(json.get("debut"), "debut");
		boolean whole = json.get("fin").getAsString().isBlank() || plain(json.get("fin").getAsString()).equals("fin");
		double end = whole ? duration : time(json.get("fin"), "fin");
		double fade = json.has("fondu") ? json.get("fondu").getAsDouble() : settings.fade;

		if (end > duration + 0.05) {
			throw new Problem("la fin (" + clock(end) + ") dépasse la durée du fichier (" + clock(duration) + ")");
		}

		if (start >= end) {
			throw new Problem("le début (" + clock(start) + ") doit être avant la fin (" + clock(end) + ")");
		}

		if (fade < 0 || end - start < Math.max(1, 3 * fade)) {
			throw new Problem("passage trop court : il faut au moins 1 seconde et trois fois le fondu");
		}

		if (end - start > 180.5) {
			warnings.add(id + " dure " + clock(end - start) + " : plus de 3 minutes, il prendra beaucoup de mémoire.");
		}

		return new Entry(json, id, null, file, start, whole ? -1 : end, fade);
	}

	/** Accepte 95, "1:35", "1:35.5" ou "1:02:03". */
	private static double time(JsonElement value, String name) throws Problem {
		String text = value.getAsString().strip();

		if (!text.matches("\\d+(\\.\\d+)?|\\d+:[0-5]?\\d(\\.\\d+)?|\\d+:[0-5]?\\d:[0-5]?\\d(\\.\\d+)?")) {
			throw new Problem("timecode invalide pour " + name + " : « " + text + " », écrire par exemple 1:35 ou 1:02:03");
		}

		double seconds = 0;

		for (String part : text.split(":")) {
			seconds = seconds * 60 + Double.parseDouble(part);
		}

		return seconds;
	}

	// ---- son ----

	private void requireFfmpeg() throws InterruptedException, Problem {
		try {
			Process process = new ProcessBuilder(ffmpeg, "-version").redirectErrorStream(true).start();
			process.getInputStream().readAllBytes();

			if (process.waitFor() == 0) {
				return;
			}
		} catch (IOException exception) {
			// Message ci-dessous.
		}

		throw new Problem("ffmpeg est introuvable. Installe-le avec « winget install Gyan.FFmpeg », rouvre le terminal, puis relance. "
				+ "Sinon, mets son chemin complet dans la variable FFMPEG.");
	}

	private byte[] run(byte[] input, List<String> command) throws IOException, InterruptedException, Problem {
		Path log = Files.createTempFile("ffmpeg", ".log");

		try {
			Process process = new ProcessBuilder(command).redirectError(log.toFile()).start();

			// ffmpeg répond pendant qu'on lui écrit : sans second fil, les deux s'attendraient.
			Thread writer = Thread.ofVirtual().start(() -> {
				try (OutputStream stream = process.getOutputStream()) {
					stream.write(input);
				} catch (IOException exception) {
					// ffmpeg s'est arrêté : son code de sortie et son message le diront.
				}
			});
			byte[] result;

			try (InputStream stream = process.getInputStream()) {
				result = stream.readAllBytes();
			}

			writer.join();

			if (process.waitFor() != 0) {
				throw new Problem("ffmpeg a échoué : " + Files.readString(log, StandardCharsets.ISO_8859_1).strip());
			}

			return result;
		} finally {
			Files.deleteIfExists(log);
		}
	}

	private double duration(Path file) throws IOException, InterruptedException, Problem {
		Process process = new ProcessBuilder(ffmpeg, "-hide_banner", "-nostdin", "-i", file.toString()).redirectErrorStream(true).start();
		String text = new String(process.getInputStream().readAllBytes(), StandardCharsets.ISO_8859_1);
		process.waitFor();
		Matcher matcher = Pattern.compile("Duration: (\\d+):(\\d+):(\\d+\\.\\d+)").matcher(text);

		if (!matcher.find() || !text.contains("Audio:")) {
			throw new Problem("music/" + music.relativize(file) + " n'est pas un fichier audio lisible");
		}

		return Integer.parseInt(matcher.group(1)) * 3600 + Integer.parseInt(matcher.group(2)) * 60 + Double.parseDouble(matcher.group(3));
	}

	private float[] decode(Path file, double start, double seconds) throws IOException, InterruptedException, Problem {
		List<String> command = new ArrayList<>(List.of(ffmpeg, "-v", "error", "-nostdin", "-ss", String.format(Locale.ROOT, "%.6f", start), "-i", file.toString()));

		if (seconds > 0) {
			command.addAll(List.of("-t", String.format(Locale.ROOT, "%.6f", seconds)));
		}

		command.addAll(List.of("-map", "0:a:0", "-ac", "1", "-ar", "" + Dsp.RATE, "-f", "f32le", "-"));
		return floats(run(new byte[0], command));
	}

	private static float[] floats(byte[] bytes) {
		float[] samples = new float[bytes.length / 4];
		ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer().get(samples);
		return samples;
	}

	private static byte[] bytes(float[] samples) {
		ByteBuffer buffer = ByteBuffer.allocate(samples.length * 4).order(ByteOrder.LITTLE_ENDIAN);
		buffer.asFloatBuffer().put(samples);
		return buffer.array();
	}

	/** Passage demandé, raccordé sur lui-même par un fondu croisé. */
	private float[] extract(Entry entry) throws IOException, InterruptedException, Problem {
		if (entry.example != null) {
			return ExampleTracks.compose(entry.example);
		}

		double before = Math.min(entry.start, entry.fade);
		float[] source = decode(entry.file, entry.start - before, entry.end < 0 ? 0 : before + entry.end - entry.start + entry.fade);
		int fade = (int) Math.round(entry.fade * Dsp.RATE);
		int first = (int) Math.round(before * Dsp.RATE);
		int length = entry.end < 0 ? source.length - first : Math.min(source.length - first, (int) Math.round((entry.end - entry.start) * Dsp.RATE));
		int after = source.length - first - length;
		boolean useAfter = after >= fade;
		boolean useBefore = !useAfter && first >= fade;

		if (!useAfter && !useBefore) {
			length -= fade; // Fichier entier : la fin se fond dans le début.
		}

		length -= length % Dsp.LOW_RATIO;

		if (length < Dsp.RATE / 2) {
			throw new Problem("vinyle « " + entry.id + " » : le passage extrait est vide ou trop court");
		}

		float[] out = Arrays.copyOfRange(source, first, first + length);

		for (int i = 0; i < fade; i++) {
			double in = Math.sin(Math.PI / 2 * (i + 0.5) / fade);
			double down = Math.cos(Math.PI / 2 * (i + 0.5) / fade);

			if (useBefore) {
				int index = length - fade + i;
				out[index] = (float) (source[first + index] * down + source[first - fade + i] * in);
			} else {
				out[i] = (float) (source[first + i] * in + source[first + length + i] * down);
			}
		}

		return out;
	}

	private Result process(Entry entry, Settings settings) throws Exception {
		String key = key(entry, settings);
		Path folder = cache.resolve(entry.id);
		Path info = folder.resolve("info.json");

		if (Files.exists(info)) {
			JsonObject json = JsonParser.parseString(Files.readString(info)).getAsJsonObject();

			if (json.get("cle").getAsString().equals(key) && Stream.of(VOICES).allMatch(voice -> Files.exists(folder.resolve(voice + ".ogg")))
					&& Files.exists(folder.resolve("envelope.bin"))) {
				return new Result(json.get("echantillons").getAsInt(), json.get("lufs").getAsDouble(), json.get("crete").getAsDouble(), true, size(folder));
			}
		}

		System.out.println("Préparation de " + entry.id + "...");
		float[] mix = extract(entry);

		if (Dsp.peak(mix) < 1e-4) {
			throw new Problem("vinyle « " + entry.id + " » : le passage est silencieux");
		}

		Dsp.Voices voices = Dsp.split(mix, settings.lowCut, settings.highCut);
		double peak = Math.max(Dsp.peak(mix), Math.max(Dsp.peak(voices.bass()), Math.max(Dsp.peak(voices.kick()), Dsp.peak(voices.head()))));
		double wanted = Math.pow(10, (settings.loudness - Dsp.loudness(mix)) / 20);
		// Marge de 2 dB : l'encodage OGG dépasse toujours un peu.
		float gain = (float) Math.min(wanted, Math.pow(10, -2 / 20.0) / peak);

		for (float[] signal : List.of(mix, voices.bass(), voices.kick(), voices.head())) {
			for (int i = 0; i < signal.length; i++) {
				signal[i] *= gain;
			}
		}

		Files.createDirectories(folder);
		Files.deleteIfExists(info);
		encode(Dsp.decimate(voices.bass()), Dsp.RATE / Dsp.LOW_RATIO, 6, folder.resolve("bass.ogg"));
		encode(Dsp.decimate(voices.kick()), Dsp.RATE / Dsp.LOW_RATIO, 6, folder.resolve("kick.ogg"));
		encode(voices.head(), Dsp.RATE, 4, folder.resolve("head.ogg"));

		Files.write(folder.resolve("envelope.bin"), Dsp.punches(voices.bass(), voices.kick()));

		try (var channel = Channels.newChannel(Files.newOutputStream(folder.resolve("reference.f32")))) {
			channel.write(ByteBuffer.wrap(bytes(mix)));
		}

		Result result = new Result(mix.length, Dsp.loudness(mix), Dsp.decibels(peak * gain), false, size(folder));
		JsonObject json = new JsonObject();
		json.addProperty("cle", key);
		json.addProperty("echantillons", result.samples);
		json.addProperty("lufs", result.loudness);
		json.addProperty("crete", result.peak);
		Files.writeString(info, GSON.toJson(json));
		return result;
	}

	private static long size(Path folder) throws IOException {
		long size = 0;

		for (String voice : VOICES) {
			size += Files.size(folder.resolve(voice + ".ogg"));
		}

		return size;
	}

	/** Change dès que la source ou un réglage du son change. */
	private String key(Entry entry, Settings settings) throws Exception {
		String source = entry.example != null ? "exemple " + entry.example
				: Files.size(entry.file) + " " + Files.getLastModifiedTime(entry.file).toMillis() + " " + entry.file.getFileName();
		String text = String.join("|", VERSION, source, "" + entry.start, "" + entry.end, "" + entry.fade, settings.toString());
		return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));
	}

	private void encode(float[] samples, int rate, int quality, Path target) throws IOException, InterruptedException, Problem {
		byte[] ogg = run(bytes(samples), List.of(ffmpeg, "-v", "error", "-f", "f32le", "-ar", "" + rate, "-ac", "1", "-i", "-",
				"-map_metadata", "-1", "-fflags", "+bitexact", "-flags:a", "+bitexact", "-c:a", "libvorbis", "-q:a", "" + quality, "-f", "ogg", "-"));
		Files.write(target, ogg);
	}

	// ---- fichiers du mod ----

	private void write(List<Entry> entries, Map<String, Result> results) throws IOException {
		Map<Path, byte[]> files = new TreeMap<>();
		JsonObject sounds = new JsonObject();

		for (Entry entry : entries) {
			for (String voice : VOICES) {
				String path = "music/" + entry.id + "/" + voice;
				files.put(Path.of("assets/subcraft/sounds/" + path + ".ogg"), Files.readAllBytes(cache.resolve(entry.id).resolve(voice + ".ogg")));
				JsonObject sound = new JsonObject();
				sound.addProperty("name", "subcraft:" + path);
				sound.addProperty("stream", false);
				JsonArray list = new JsonArray();
				list.add(sound);
				JsonObject event = new JsonObject();
				event.addProperty("subtitle", "subtitles.subcraft.music");
				event.add("sounds", list);
				sounds.add("music." + entry.id + "." + voice, event);
			}

			files.put(Path.of("assets/subcraft/envelopes/" + entry.id + ".bin"), Files.readAllBytes(cache.resolve(entry.id).resolve("envelope.bin")));
			files.put(Path.of("data/subcraft/subcraft/track/" + entry.id + ".json"), json(track(entry, results.get(entry.id))));

			if (entry.example != null && entry.json.has("recette")) {
				files.put(Path.of("data/subcraft/recipe/vinyl_" + entry.id + ".json"), json(recipe(entry)));
				files.put(Path.of("data/subcraft/advancement/recipes/misc/vinyl_" + entry.id + ".json"), json(unlock(entry)));
			}
		}

		// Bruits des machines : le jeu ne lit qu'un seul sounds.json par mod.
		JsonObject machines = JsonParser.parseString(Files.readString(machineSounds)).getAsJsonObject();
		machines.entrySet().forEach(sound -> sounds.add(sound.getKey(), sound.getValue()));
		files.put(Path.of("assets/subcraft/sounds.json"), json(sounds));

		// Ce dossier n'appartient qu'à cet outil : on retire les vinyles qui ne sont plus dans la banque.
		if (Files.exists(output)) {
			try (Stream<Path> old = Files.walk(output)) {
				for (Path path : old.filter(Files::isRegularFile).toList()) {
					if (!files.containsKey(output.relativize(path))) {
						Files.delete(path);
					}
				}
			}
		}

		for (Map.Entry<Path, byte[]> file : files.entrySet()) {
			Path target = output.resolve(file.getKey());

			if (!Files.exists(target) || !Arrays.equals(Files.readAllBytes(target), file.getValue())) {
				Files.createDirectories(target.getParent());
				Files.write(target, file.getValue());
			}
		}
	}

	private static byte[] json(JsonObject object) {
		return (GSON.toJson(object) + "\n").getBytes(StandardCharsets.UTF_8);
	}

	private static JsonObject track(Entry entry, Result result) {
		JsonObject json = new JsonObject();
		json.addProperty("title", entry.text("titre"));
		json.addProperty("artist", entry.text("artiste"));
		json.addProperty("style", entry.text("style"));

		if (entry.json.has("bpm") && !entry.json.get("bpm").isJsonNull()) {
			json.addProperty("bpm", entry.json.get("bpm").getAsFloat());
		}

		json.addProperty("color", Integer.parseInt(entry.text("couleur").substring(1), 16));
		json.addProperty("pattern", plain(entry.text("motif")));
		json.addProperty("rarity", switch (plain(entry.text("rarete"))) {
			case "rare" -> "rare";
			case "legendaire" -> "legendary";
			default -> "common";
		});
		json.add("places", entry.json.get("lieux"));
		json.addProperty("length", result.seconds());
		return json;
	}

	private static JsonObject recipe(Entry entry) {
		JsonObject json = new JsonObject();
		json.addProperty("type", "minecraft:crafting_shapeless");
		json.addProperty("category", "misc");
		json.addProperty("group", "subcraft_vinyl");
		JsonArray ingredients = new JsonArray();
		JsonObject blank = new JsonObject();
		blank.addProperty("item", "subcraft:blank_vinyl");
		ingredients.add(blank);

		for (JsonElement element : entry.json.getAsJsonArray("recette")) {
			String name = element.getAsString();
			JsonObject ingredient = new JsonObject();
			ingredient.addProperty(name.startsWith("#") ? "tag" : "item", name.replace("#", ""));
			ingredients.add(ingredient);
		}

		json.add("ingredients", ingredients);
		JsonObject components = new JsonObject();
		components.addProperty("subcraft:track", "subcraft:" + entry.id);
		JsonObject result = new JsonObject();
		result.addProperty("id", "subcraft:vinyl");
		result.addProperty("count", 1);
		result.add("components", components);
		json.add("result", result);
		return json;
	}

	private static JsonObject unlock(Entry entry) {
		String recipe = "subcraft:vinyl_" + entry.id;
		return JsonParser.parseString("""
				{
					"parent": "minecraft:recipes/root",
					"criteria": {
						"has_blank_vinyl": {
							"trigger": "minecraft:inventory_changed",
							"conditions": {"items": [{"items": "subcraft:blank_vinyl"}]}
						},
						"has_the_recipe": {
							"trigger": "minecraft:recipe_unlocked",
							"conditions": {"recipe": "%s"}
						}
					},
					"requirements": [["has_the_recipe", "has_blank_vinyl"]],
					"rewards": {"recipes": ["%s"]}
				}
				""".formatted(recipe, recipe)).getAsJsonObject();
	}

	private void report(List<Entry> entries, Map<String, Result> results) {
		System.out.printf("%n%-24s %-12s %7s %8s %8s %8s  %s%n", "VINYLE", "RARETE", "DUREE", "VOLUME", "CRETE", "MEMOIRE", "ETAT");
		double memory = 0;
		long bytes = 0;

		for (Entry entry : entries) {
			Result result = results.get(entry.id);
			// 16 bits par échantillon : une voie à 44100 Hz et deux à 11025 Hz.
			double megabytes = result.samples * 2 * (1 + 2.0 / Dsp.LOW_RATIO) / 1048576;
			memory += megabytes;
			bytes += result.bytes;
			System.out.printf(Locale.ROOT, "%-24s %-12s %7s %8.1f %8.1f %5.1f Mo  %s%n", entry.id, plain(entry.text("rarete")), clock(result.seconds()),
					result.loudness, result.peak, megabytes, result.reused ? "inchangé" : "préparé");
		}

		System.out.printf(Locale.ROOT, "%n%d vinyle(s), %.1f Mo dans le jar, %.1f Mo de mémoire si tous jouaient en même temps.%n", entries.size(), bytes / 1048576.0, memory);
		warnings.forEach(warning -> System.out.println("ATTENTION : " + warning));
		System.out.println("Lance maintenant ./gradlew build ou ./gradlew runClient.");
	}

	private static String clock(double seconds) {
		int total = (int) Math.round(seconds);
		return total >= 3600 ? String.format("%d:%02d:%02d", total / 3600, total / 60 % 60, total % 60) : String.format("%d:%02d", total / 60, total % 60);
	}

	/** Minuscules sans accents. */
	private static String plain(String text) {
		return java.text.Normalizer.normalize(text.strip(), java.text.Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
	}

	private static String slug(String text) {
		String slug = plain(text).replaceAll("[^a-z0-9]+", "_").replaceAll("^_|_$", "");
		return slug.isEmpty() ? "vinyle" : slug;
	}

	private static String extension(String name) {
		return name.substring(name.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
	}

	// ---- checkMusic ----

	private boolean check() throws Exception {
		requireFfmpeg();
		Settings settings = settings(readBank());
		Path tracks = output.resolve("data/subcraft/subcraft/track");

		if (!Files.isDirectory(tracks)) {
			throw new Problem("aucun vinyle généré, lance d'abord ./gradlew buildMusic");
		}

		System.out.printf("%-24s %-5s %-6s %9s %9s %9s  %-20s %-20s %-20s%n", "VINYLE", "MONO", "DUREES", "CRETE", "RACCORD", "ECART", "BASSE <|=|>", "KICK <|=|>", "TETE <|=|>");
		boolean ok = true;

		try (Stream<Path> list = Files.list(tracks)) {
			for (Path path : list.sorted().toList()) {
				String id = path.getFileName().toString().replace(".json", "");
				float[][] voices = new float[3][];
				boolean mono = true;
				Path folder = output.resolve("assets/subcraft/sounds/music/" + id);

				for (int i = 0; i < 3; i++) {
					Path file = folder.resolve(VOICES[i] + ".ogg");
					byte[] header = Files.readAllBytes(file);
					int at = new String(header, 0, 100, StandardCharsets.ISO_8859_1).indexOf("vorbis") + 10;
					int rate = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN).getInt(at + 1);
					mono &= header[at] == 1 && rate == (i == 2 ? Dsp.RATE : Dsp.RATE / Dsp.LOW_RATIO);
					float[] decoded = floats(run(new byte[0], List.of(ffmpeg, "-v", "error", "-nostdin", "-i", file.toString(), "-f", "f32le", "-")));
					voices[i] = i == 2 ? decoded : Dsp.interpolate(decoded);
				}

				boolean lengths = voices[0].length == voices[1].length && voices[1].length == voices[2].length;
				int length = Math.min(voices[0].length, Math.min(voices[1].length, voices[2].length));
				float[] reference = floats(Files.readAllBytes(cache.resolve(id).resolve("reference.f32")));
				float[] sum = new float[length];
				double error = 0;
				double total = 0;
				double jump = 0;

				for (int i = 0; i < length; i++) {
					sum[i] = voices[0][i] + voices[1][i] + voices[2][i];
					double difference = sum[i] - reference[i];
					error += difference * difference;
					total += reference[i] * reference[i];
					jump = i > 0 ? Math.max(jump, Math.abs(sum[i] - sum[i - 1])) : 0;
				}

				double seam = Math.abs(sum[0] - sum[length - 1]) / jump;
				double peak = Dsp.decibels(Dsp.peak(sum));
				double gap = 10 * Math.log10(error / total);
				String[] bands = new String[3];
				boolean filtered = true;

				for (int i = 0; i < 3; i++) {
					double[] energy = Dsp.bands(voices[i], settings.lowCut, settings.highCut);
					bands[i] = String.format(Locale.ROOT, "%.1f|%.1f|%.1f%%", energy[0] * 100, energy[1] * 100, energy[2] * 100);
					filtered &= energy[i] >= energy[0] && energy[i] >= energy[1] && energy[i] >= energy[2];
				}

				boolean good = mono && lengths && length == reference.length && peak < 0 && gap < -15 && seam <= 1 && filtered;
				ok &= good;
				System.out.printf(Locale.ROOT, "%-24s %-5s %-6s %6.1f dB %9.2f %6.1f dB  %-20s %-20s %-20s %s%n", id, mono ? "oui" : "NON", lengths ? "égales" : "NON",
						peak, seam, gap, bands[0], bands[1], bands[2], good ? "OK" : "A REVOIR");
			}
		}

		System.out.println("CRETE : somme des 3 voies, sature à 0 dB. RACCORD : saut au point de boucle, 1 = le plus grand saut du morceau.");
		System.out.println("ECART : différence entre la somme des 3 voies et le morceau d'origine (perte de l'OGG).");
		return ok;
	}
}
