package fr.sbcr.wall;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

import fr.sbcr.block.SpeakerGeometry;
import fr.sbcr.block.SpeakerGeometry.Box;
import fr.sbcr.block.SpeakerGeometry.Offset;
import fr.sbcr.music.Voice;

/** ./gradlew checkWall : formules et groupes, sans lancer le jeu. Fait partie de ./gradlew build. */
public final class WallCheck {
	private static final WallConfig CONFIG = new WallConfig();
	private static final double PIXEL = 1 / 16.0;

	/** Modèle d'essai, avec les mêmes boîtes que ModBlocks. */
	private record Model(SpeakerSpec spec, Box box, int otherX, int otherY) {
		private Model(String name, Voice voice, Box box, int otherX, int otherY) {
			this(new SpeakerSpec(name, voice, box.width() * box.height() * box.depth() / 4096), box, otherX, otherY);
		}

		SpeakerVolume at(BlockPos pos, Direction facing, int roll, Offset offset) {
			return SpeakerVolume.of(SpeakerGeometry.of(box, otherX, otherY, roll).bounds(facing, offset).move(pos), offset.yaw());
		}
	}

	private static final Model SUB = new Model("mhb_4818", Voice.BASS, new Box(0, 0, -4, 16, 32, 16), 0, 1);
	private static final Model KICK = new Model("hd15", Voice.KICK, new Box(1.5, 0, 0, 14.5, 16, 16), 0, 0);
	private static final Model KICK_2 = new Model("hd215", Voice.KICK, new Box(1.5, 0, -0.25, 14.5, 32, 16), 0, 1);
	private static final Model HEAD = new Model("mt130", Voice.HEAD, new Box(1.2, 0, -0.8, 14.8, 16, 16), 0, 0);

	private static int passed;
	private static int failed;

	private WallCheck() {
	}

	public static void main(String[] args) {
		levels();
		sound();
		distances();
		contacts();
		groups();
		speed();
		System.out.println(passed + " contrôles réussis, " + failed + " échec(s).");

		if (failed > 0) {
			System.exit(1);
		}
	}

	private static void check(String name, boolean good, Object... details) {
		if (good) {
			passed++;
		} else {
			failed++;
			System.err.println("ECHEC : " + name + " " + List.of(details));
		}
	}

	private static void near(String name, double value, double expected) {
		check(name, value == expected || Math.abs(value - expected) < 0.01, value, "attendu", expected);
	}

	private static List<SpeakerSpec> speakers(Object... countsAndModels) {
		List<SpeakerSpec> list = new ArrayList<>();

		for (int i = 0; i < countsAndModels.length; i += 2) {
			list.addAll(Collections.nCopies((int) countsAndModels[i], ((Model) countsAndModels[i + 1]).spec));
		}

		return list;
	}

	// ---- formules ----

	private static void levels() {
		near("1 caisson", Decibels.voice(speakers(1, SUB), Voice.BASS, CONFIG), 107);
		near("10 identiques : +15 dB", Decibels.voice(speakers(10, SUB), Voice.BASS, CONFIG), 122);
		double mixed = Decibels.voice(speakers(1, KICK, 1, KICK_2), Voice.KICK, CONFIG);
		check("modèles différents entre les deux cas identiques", mixed > 104 + 15 * Math.log10(2) && mixed < 106 + 15 * Math.log10(2), mixed);
		near("addition en énergie", Decibels.add(100, 100), 103.01);
		near("addition avec un silence", Decibels.add(100, Decibels.SILENCE), 100);

		near("aucun caisson : silence", WallPower.of(List.of(), CONFIG).total(), Decibels.SILENCE);
		near("aucun caisson : équilibre", WallPower.of(List.of(), CONFIG).balance(), 0);
		near("50/25/25 : équilibre", Decibels.balance(50, 25, 25, CONFIG), 100);
		near("que des subs : équilibre", Decibels.balance(10, 0, 0, CONFIG), 0);
		check("sans tête : équilibre moyen", Math.abs(Decibels.balance(2, 1, 0, CONFIG) - 50) < 1);

		List<SpeakerSpec> balanced = speakers(4, SUB, 6, KICK, 6, HEAD);
		WallPower power = WallPower.of(balanced, CONFIG);
		check("mur équilibré", power.balance() >= 90, power.balance());
		near("bonus du mur équilibré", power.total() - Decibels.add(power.bass(), power.kick(), power.head()), 3 * power.balance() / 100);
		check("mur sans bonus", WallPower.of(speakers(4, SUB), CONFIG).bonus(CONFIG) == 0);

		WallPower muted = WallPower.of(balanced, Voice.BASS.bit(), CONFIG);
		check("voie coupée : plus faible", muted.total() < power.total() && muted.bass() == Decibels.SILENCE && muted.kick() == power.kick());
		near("tout coupé : silence", WallPower.of(balanced, 7, CONFIG).total(), Decibels.SILENCE);
		near("volume à moitié", Decibels.volume(0.5), -6.02);
		near("volume à zéro", Decibels.volume(0), Decibels.SILENCE);
		near("distance doublée", Decibels.atDistance(120, 8) - Decibels.atDistance(120, 16), 6.02);
		near("à un bloc ou moins", Decibels.atDistance(120, 0.2), 120);

		check("palier : un caisson", Tier.of(107, CONFIG) == Tier.SMALL);
		check("palier : bornes", Tier.of(108, CONFIG) == Tier.APERO && Tier.of(114.9, CONFIG) == Tier.APERO && Tier.of(115, CONFIG) == Tier.FREE_PARTY
				&& Tier.of(122, CONFIG) == Tier.BIG_SOUND && Tier.of(130, CONFIG) == Tier.TEKNIVAL);
		check("conseil : têtes", WallPower.of(speakers(2, SUB, 3, KICK), CONFIG).lacking(CONFIG) == Voice.HEAD);
		check("conseil : subs", WallPower.of(speakers(5, HEAD, 3, KICK), CONFIG).lacking(CONFIG) == Voice.BASS);
	}

	private static void sound() {
		near("volume de base", Decibels.gain(105, CONFIG), 0.6);
		float before = 0;

		for (double level = 40; level <= 200; level += 0.5) {
			float gain = Decibels.gain(level, CONFIG);
			check("volume croissant et plafonné", gain >= before && gain <= 1, level, gain);
			check("portée plafonnée", Decibels.range(level, 64, CONFIG) <= CONFIG.portee_max);
			before = gain;
		}

		check("gros mur : porte plus loin", Decibels.range(120, 64, CONFIG) > Decibels.range(107, 64, CONFIG));
		check("silence : rien", Decibels.gain(Decibels.SILENCE, CONFIG) == 0 && Decibels.range(Decibels.SILENCE, 64, CONFIG) == 0);
	}

	// ---- volumes ----

	/** Compare la distance calculée à une recherche point par point. */
	private static void distances() {
		Random random = new Random(3);

		for (int i = 0; i < 300; i++) {
			SpeakerVolume a = random(random);
			SpeakerVolume b = random(random);
			double exact = a.distanceTo(b);
			double searched = Double.MAX_VALUE;
			// Projections alternées : elles convergent vers la plus courte distance entre deux volumes convexes.
			Vec3 point = a.center();

			for (int k = 0; k < 400; k++) {
				Vec3 onB = closest(b, point);
				searched = Math.min(searched, onB.distanceTo(point));
				point = closest(a, onB);
				searched = Math.min(searched, onB.distanceTo(point));
			}

			check("distance entre deux volumes", Math.abs(exact - searched) < 0.02, exact, searched, a, b);
			check("distance symétrique", Math.abs(exact - b.distanceTo(a)) < 1.0E-9);
		}
	}

	private static SpeakerVolume random(Random random) {
		return new SpeakerVolume(random.nextDouble() * 4, random.nextDouble() * 3, random.nextDouble() * 4, 0.3 + random.nextDouble(),
				0.3 + random.nextDouble(), 0.3 + random.nextDouble(), random.nextDouble() * 6);
	}

	private static Vec3 closest(SpeakerVolume box, Vec3 point) {
		double cos = Math.cos(box.yaw());
		double sin = Math.sin(box.yaw());
		double dx = point.x - box.x();
		double dz = point.z - box.z();
		double u = Math.max(-box.halfX(), Math.min(box.halfX(), dx * cos - dz * sin));
		double v = Math.max(-box.halfZ(), Math.min(box.halfZ(), dx * sin + dz * cos));
		double y = Math.max(box.y() - box.halfY(), Math.min(box.y() + box.halfY(), point.y));
		return new Vec3(box.x() + u * cos + v * sin, y, box.z() - u * sin + v * cos);
	}

	// ---- groupes ----

	private static SpeakerGraph graph() {
		return new SpeakerGraph(4 * PIXEL, 256);
	}

	private static void put(SpeakerGraph graph, Model model, int x, int y, int z, int roll, float shiftX, float shiftY, float yaw) {
		BlockPos pos = new BlockPos(x, y, z);
		graph.put(pos, model.spec, model.at(pos, Direction.NORTH, roll, new Offset(shiftX, shiftY, 0, yaw)), 0);
	}

	private static void expect(String name, SpeakerGraph graph, int groups) {
		graph.update();
		check(name, graph.groups().size() == groups, graph.groups().size(), "attendu", groups);
	}

	private static void contacts() {
		SpeakerGraph graph = graph();
		put(graph, SUB, 0, 0, 0, 0, 0, 0, 0);
		put(graph, SUB, 1, 0, 0, 0, 0, 0, 0);
		expect("contact droit", graph, 1);

		graph = graph();
		put(graph, SUB, 0, 0, 0, 0, 0, 0, 0);
		put(graph, SUB, 1, 0, 0, 0, 0, 0, 0);
		put(graph, SUB, 0, 2, 0, 0, 8, 0, 0);
		put(graph, KICK, 0, 4, 0, 1, 8, 0, 0);
		expect("quinconce et caisson couché", graph, 1);

		// Un HD15 laisse 1,5 pixel de chaque côté de sa case : l'écart de départ est de 3 pixels.
		for (float shift : new float[] {0, 1, 1.5F, 4}) {
			graph = graph();
			put(graph, KICK, 0, 0, 0, 0, 0, 0, 0);
			put(graph, KICK, 1, 0, 0, 0, shift, 0, 0);
			expect("décalage de " + shift + " pixel(s) vers l'extérieur", graph, shift <= 1 ? 1 : 2);
		}

		graph = graph();
		put(graph, KICK, 0, 0, 0, 0, 0, 0, 0);
		put(graph, KICK, 2, 0, 0, 0, 0, 0, 0);
		expect("écart trop grand", graph, 2);

		graph = graph();
		put(graph, KICK, 0, 0, 0, 0, 0, 0, 0);
		put(graph, KICK, 0, 1, 0, 0, 0, 5, 0);
		expect("trop haut de 5 pixels", graph, 2);

		// Deux cases plus loin, le bord à 19 pixels ne touche que si on les ouvre assez pour que les coins se rapprochent.
		graph = graph();
		put(graph, SUB, 0, 0, 0, 0, 0, 0, 0);
		put(graph, SUB, 1, 0, 0, 0, 5, 0, 0);
		expect("écart de 5 pixels sans éventail", graph, 2);
		put(graph, SUB, 0, 0, 0, 0, 0, 0, 15);
		put(graph, SUB, 1, 0, 0, 0, 5, 0, -15);
		expect("même écart, ouvert en éventail : les coins se touchent", graph, 1);

		for (Direction facing : Direction.Plane.HORIZONTAL) {
			SpeakerVolume a = SUB.at(BlockPos.ZERO, facing, 0, Offset.NONE);
			SpeakerVolume b = SUB.at(BlockPos.ZERO.relative(facing.getClockWise()), facing, 0, new Offset(0, 0, 0, 20));
			check("éventail vers " + facing, a.distanceTo(b) < 1.0E-6, a.distanceTo(b));
		}
	}

	private static void groups() {
		SpeakerGraph graph = graph();

		for (int x : new int[] {0, 1, 3, 4}) {
			put(graph, SUB, x, 0, 0, 0, 0, 0, 0);
		}

		expect("deux murs", graph, 2);
		int first = graph.group(BlockPos.ZERO).id();
		put(graph, SUB, 2, 0, 0, 0, 0, 0, 0);
		SpeakerGraph.Changes changes = graph.update();
		check("fusion", graph.groups().size() == 1 && changes.changed().size() == 1 && changes.removed().size() == 1
				&& graph.group(new BlockPos(4, 0, 0)).id() == first && graph.group(BlockPos.ZERO).nodes().size() == 5);
		graph.remove(new BlockPos(2, 0, 0));
		changes = graph.update();
		check("coupure en deux", graph.groups().size() == 2 && changes.changed().size() == 2 && graph.group(BlockPos.ZERO).id() == first
				&& graph.group(BlockPos.ZERO) != graph.group(new BlockPos(3, 0, 0)));

		put(graph, SUB, 50, 0, 0, 0, 0, 0, 0);
		changes = graph.update();
		check("un mur lointain ne refait pas les autres", changes.changed().size() == 1 && changes.changed().get(0).nodes().size() == 1);
		changes = graph.update();
		check("rien à refaire", changes.changed().isEmpty() && changes.removed().isEmpty());
		put(graph, SUB, 50, 0, 0, 0, 0, 0, 0);
		check("même caisson rechargé : rien", graph.update().changed().isEmpty());

		limit();
		randomChanges();
	}

	private static void limit() {
		SpeakerGraph graph = new SpeakerGraph(4 * PIXEL, 10);

		for (int x = 0; x < 10; x++) {
			put(graph, SUB, x, 0, 0, 0, 0, 0, 0);
		}

		graph.update();
		SpeakerGraph.Group wall = graph.group(BlockPos.ZERO);
		check("à la limite", !wall.full() && wall.nodes().size() == 10);
		put(graph, SUB, -1, 0, 0, 0, 0, 0, 0);
		graph.update();
		check("au-delà : le mur garde ses caissons", graph.groups().size() == 2 && graph.group(BlockPos.ZERO).id() == wall.id()
				&& graph.group(BlockPos.ZERO).full() && graph.group(BlockPos.ZERO).nodes().size() == 10
				&& graph.group(new BlockPos(-1, 0, 0)).nodes().size() == 1);
		graph.remove(new BlockPos(9, 0, 0));
		graph.update();
		check("une place libérée est reprise", graph.groups().size() == 1 && !graph.group(BlockPos.ZERO).full());
	}

	/** Après mille changements au hasard, les groupes doivent être ceux d'un calcul fait de zéro. */
	private static void randomChanges() {
		Random random = new Random(7);
		SpeakerGraph graph = graph();
		Set<BlockPos> placed = new HashSet<>();

		for (int i = 0; i < 1000; i++) {
			BlockPos pos = new BlockPos(random.nextInt(12), random.nextInt(4), random.nextInt(3) * 3);

			if (placed.remove(pos)) {
				graph.remove(pos);
			} else {
				placed.add(pos);
				put(graph, KICK, pos.getX(), pos.getY(), pos.getZ(), 0, 0, 0, 0);
			}

			if (i % 3 == 0) {
				graph.update();
			}
		}

		graph.update();
		SpeakerGraph fresh = graph();
		placed.forEach(pos -> put(fresh, KICK, pos.getX(), pos.getY(), pos.getZ(), 0, 0, 0, 0));
		fresh.update();
		check("mêmes groupes qu'en repartant de zéro", partition(graph, placed).equals(partition(fresh, placed)) && graph.groups().size() == fresh.groups().size());
	}

	private static Set<Set<BlockPos>> partition(SpeakerGraph graph, Set<BlockPos> placed) {
		Set<Set<BlockPos>> parts = new HashSet<>();
		placed.forEach(pos -> {
			Set<BlockPos> part = new HashSet<>();
			graph.group(pos).nodes().forEach(node -> part.add(node.pos));
			parts.add(part);
		});
		return parts;
	}

	// ---- vitesse ----

	private static void speed() {
		double place = 0;
		double remove = 0;
		double idle = 0;

		for (int round = 0; round < 60; round++) {
			SpeakerGraph graph = graph();

			for (int i = 0; i < 255; i++) {
				put(graph, SUB, i % 32, i / 32 * 2, 0, 0, 0, 0, 0);
			}

			graph.update();
			long a = System.nanoTime();
			put(graph, SUB, 31, 14, 0, 0, 0, 0, 0);
			SpeakerGraph.Group group = graph.update().changed().get(0);
			WallPower.of(group.nodes().stream().map(node -> node.spec).toList(), CONFIG);
			long b = System.nanoTime();
			graph.update();
			long c = System.nanoTime();
			graph.remove(new BlockPos(16, 6, 0));
			graph.update();
			long d = System.nanoTime();

			if (round >= 30) { // Les premiers tours chauffent la machine Java.
				place += (b - a) / 30.0E6;
				idle += (c - b) / 30.0E6;
				remove += (d - c) / 30.0E6;
			}

			check("256 caissons dans un mur", group.nodes().size() == 256);
		}

		System.out.printf(Locale.ROOT, "Mur de 256 caissons : pose %.3f ms, casse %.3f ms, tick sans changement %.5f ms.%n", place, remove, idle);
		check("pose et casse sous 10 ms", place < 10 && remove < 10, place, remove);
	}
}
