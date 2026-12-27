package fr.sbcr.energy;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;

import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;

import net.minecraft.core.BlockPos;

import team.reborn.energy.api.EnergyStorage;

import fr.sbcr.music.Voice;

/** ./gradlew checkPower : énergie, réseaux et coupures, sans lancer le jeu. Fait partie de ./gradlew build. */
public final class PowerCheck {
	private static final EnergyConfig CONFIG = new EnergyConfig();
	private static final int BASS = Voice.BASS.bit();
	private static final int KICK = Voice.KICK.bit();
	private static final int HEAD = Voice.HEAD.bit();

	private static long time;
	private static int passed;
	private static int failed;

	private PowerCheck() {
	}

	public static void main(String[] args) {
		sharing();
		transactions();
		conservation();
		networks();
		overload();
		shortage();
		reload();
		scenarios();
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

	private static MachineStorage storage(long capacity, long in, long out, long amount) {
		MachineStorage storage = new MachineStorage(capacity, in, out, () -> time, () -> { });
		storage.setAmount(amount);
		return storage;
	}

	private static AmpStorage amp(long amount) {
		AmpStorage amp = new AmpStorage(CONFIG.capacite_ampli, () -> time, () -> { });
		amp.setAmount(amount);
		return amp;
	}

	// ---- partage et transactions ----

	private static void sharing() {
		check("parts égales", Arrays.equals(EnergyShare.split(90, new long[] {100, 100, 100}, 0), new long[] {30, 30, 30}));
		check("le reste va aux autres", Arrays.equals(EnergyShare.split(90, new long[] {10, 100, 100}, 0), new long[] {10, 40, 40}));
		check("jamais plus que la demande", Arrays.equals(EnergyShare.split(500, new long[] {10, 0, 20}, 0), new long[] {10, 0, 20}));
		check("rien à partager", EnergyShare.sum(EnergyShare.split(0, new long[] {5}, 0)) == 0 && EnergyShare.split(9, new long[0], 0).length == 0);
		long[] total = new long[3];

		for (int turn = 0; turn < 300; turn++) {
			long[] parts = EnergyShare.split(1, new long[] {9, 9, 9}, turn);

			for (int i = 0; i < 3; i++) {
				total[i] += parts[i];
			}
		}

		check("l'unité en trop tourne", Arrays.equals(total, new long[] {100, 100, 100}), Arrays.toString(total));
	}

	private static void transactions() {
		MachineStorage battery = storage(1000, 200, 200, 500);

		try (Transaction transaction = Transaction.openOuter()) {
			check("insertion limitée", battery.insert(900, transaction) == 200);
			check("limite par tick, pas par appel", battery.insert(900, transaction) == 0);
		}

		check("transaction annulée : rien ne reste", battery.getAmount() == 500);

		try (Transaction transaction = Transaction.openOuter()) {
			check("la limite annulée est rendue", battery.extract(900, transaction) == 200);
			transaction.commit();
		}

		check("transaction validée", battery.getAmount() == 300);
		time++;

		try (Transaction transaction = Transaction.openOuter()) {
			check("nouveau tick, nouvelle limite", battery.extract(900, transaction) == 200);
		}
	}

	/** Réseaux au hasard : l'énergie totale ne change jamais, quoi qu'il arrive. */
	private static void conservation() {
		Random random = new Random(11);

		for (int round = 0; round < 200; round++) {
			List<EnergyStorage> machines = new ArrayList<>();

			for (int i = random.nextInt(12); i >= 0; i--) {
				machines.add(switch (random.nextInt(3)) {
					case 0 -> storage(2000, 0, 40, random.nextInt(2001));
					case 1 -> storage(1000, 200, 200, random.nextInt(1001));
					default -> amp(random.nextInt(201));
				});
			}

			long before = machines.stream().mapToLong(EnergyStorage::getAmount).sum();
			PowerNetwork network = new PowerNetwork(Set.of(BlockPos.ZERO));

			for (int tick = 0; tick < 50; tick++) {
				time++;
				long[] amounts = machines.stream().mapToLong(EnergyStorage::getAmount).toArray();
				network.tick(machines, 400, time);
				long moved = 0;

				for (int i = 0; i < amounts.length; i++) {
					moved += Math.max(0, machines.get(i).getAmount() - amounts[i]);
				}

				check("débit du réseau", moved <= 400, moved);
			}

			check("énergie conservée", machines.stream().mapToLong(EnergyStorage::getAmount).sum() == before);
		}

		// Partage entre machines identiques, puis surplus dans la batterie.
		AmpStorage[] amps = {amp(0), amp(0), amp(0)};
		time++;
		new PowerNetwork(Set.of()).tick(List.of(storage(2000, 0, 90, 2000), amps[0], amps[1], amps[2]), 400, time);
		check("trois amplis servis pareil", amps[0].getAmount() == 30 && amps[1].getAmount() == 30 && amps[2].getAmount() == 30);
		MachineStorage battery = storage(1000, 200, 200, 0);
		time++;
		new PowerNetwork(Set.of()).tick(List.of(storage(2000, 0, 90, 2000), amp(150), battery), 400, time);
		check("les amplis avant la batterie", battery.getAmount() == 40, battery.getAmount());
		MachineStorage full = storage(1000, 200, 200, 1000);
		MachineStorage empty = storage(1000, 200, 200, 0);
		time++;
		new PowerNetwork(Set.of()).tick(List.of(full, empty), 400, time);
		check("pas de va-et-vient entre batteries", full.getAmount() == 1000 && empty.getAmount() == 0);
	}

	// ---- câbles ----

	private static void networks() {
		CableGraph graph = new CableGraph();

		for (int x : new int[] {0, 1, 3, 4}) {
			graph.add(new BlockPos(x, 0, 0));
		}

		graph.update();
		check("deux réseaux", graph.networks().size() == 2);
		graph.add(new BlockPos(2, 0, 0));
		graph.update();
		check("fusion", graph.networks().size() == 1 && graph.at(BlockPos.ZERO).cables().size() == 5 && graph.at(BlockPos.ZERO) == graph.at(new BlockPos(4, 0, 0)));
		graph.add(new BlockPos(50, 0, 0));
		PowerNetwork before = graph.at(BlockPos.ZERO);
		graph.update();
		check("un câble lointain ne refait pas les autres", graph.at(BlockPos.ZERO) == before && graph.networks().size() == 2);
		check("rien à refaire", !graph.update());
		graph.remove(new BlockPos(2, 0, 0));
		graph.update();
		check("coupure en deux", graph.networks().size() == 3 && graph.at(BlockPos.ZERO).cables().size() == 2 && graph.at(new BlockPos(2, 0, 0)) == null
				&& graph.at(BlockPos.ZERO) != graph.at(new BlockPos(3, 0, 0)));
		graph.remove(BlockPos.ZERO);
		graph.remove(new BlockPos(1, 0, 0));
		graph.update();
		check("réseau disparu", graph.networks().size() == 2);

		// Mille changements au hasard : mêmes réseaux qu'en repartant de zéro.
		Random random = new Random(5);
		CableGraph changing = new CableGraph();
		Set<BlockPos> placed = new HashSet<>();

		for (int i = 0; i < 1000; i++) {
			BlockPos pos = new BlockPos(random.nextInt(8), random.nextInt(3), random.nextInt(8));

			if (placed.remove(pos)) {
				changing.remove(pos);
			} else {
				placed.add(pos);
				changing.add(pos);
			}

			if (i % 4 == 0) {
				changing.update();
			}
		}

		changing.update();
		CableGraph fresh = new CableGraph();
		placed.forEach(fresh::add);
		fresh.update();
		check("mêmes réseaux qu'en repartant de zéro", changing.networks().size() == fresh.networks().size()
				&& placed.stream().allMatch(pos -> changing.at(pos).cables().equals(fresh.at(pos).cables())));
	}

	// ---- amplis ----

	private static void overload() {
		double[] demand = {80, 40, 10};
		WallFeed feed = new WallFeed(CONFIG);

		for (int tick = 1; tick < 200; tick++) {
			check("surcharge : consommation plafonnée", feed.tick(demand, 100, 200, 100) == 100);
		}

		check("pas encore disjoncté", !feed.isTripped() && feed.active() == 7 && feed.heat() == 199, feed.heat());
		feed.tick(demand, 100, 200, 100);
		check("disjonction après 10 secondes", feed.isTripped());
		check("disjoncté : plus de consommation", feed.tick(demand, 100, 200, 100) == 0 && feed.isTripped());
		feed.rearm();
		check("réarmé", !feed.isTripped() && feed.tick(demand, 100, 200, 100) == 100);

		for (int tick = 0; tick < 198; tick++) {
			feed.tick(demand, 100, 200, 100);
		}

		check("nouveau délai entier", !feed.isTripped());
		feed.tick(demand, 100, 200, 100);
		check("redisjoncte si rien n'a changé", feed.isTripped());

		WallFeed cooling = new WallFeed(CONFIG);

		for (int tick = 0; tick < 1000; tick++) {
			cooling.tick(tick % 200 < 90 ? demand : new double[] {20, 10, 5}, 100, 200, 100);
		}

		check("de courtes surcharges refroidissent", !cooling.isTripped() && cooling.heat() == 0, cooling.heat());

		WallFeed exact = new WallFeed(CONFIG);

		for (int tick = 0; tick < 500; tick++) {
			exact.tick(new double[] {60, 30, 10}, 100, 200, 100);
		}

		check("pile à la capacité : pas de surcharge", !exact.isTripped() && exact.heat() == 0);
	}

	/** Ampli relié à une source de tant de E par tick ; rend les voies actives à chaque tick. */
	private static final class Rig {
		private final WallFeed feed = new WallFeed(CONFIG);
		private final AmpStorage amp = amp(200);
		private long used;
		private int changes;

		private void run(double[] demand, long supply, int ticks) {
			for (int i = 0; i < ticks; i++) {
				amp.setAmount(Math.min(200, amp.getAmount() + Math.min(100, supply)));
				int before = feed.active();
				used += amp.use(feed.tick(demand, 100, amp.getAmount(), Math.min(supply, WallFeed.sum(demand, 7))));
				changes += before == feed.active() ? 0 : 1;
			}
		}
	}

	private static void shortage() {
		double[] demand = {50, 25, 10};
		Rig rig = new Rig();
		rig.run(demand, 40, 60);
		check("manque de courant : la basse lâche d'abord", rig.feed.active() == (KICK | HEAD), rig.feed.active());
		rig.run(demand, 15, 60);
		check("puis le kick", rig.feed.active() == HEAD, rig.feed.active());
		rig.run(demand, 0, 60);
		check("puis la tête", rig.feed.active() == 0, rig.feed.active());
		rig.changes = 0;
		rig.run(demand, 100, 3000);
		check("tout revient, une voie à la fois", rig.feed.active() == 7 && rig.changes == 3, rig.feed.active(), rig.changes);

		Rig order = new Rig();
		order.run(demand, 0, 60);
		List<Integer> seen = new ArrayList<>();

		for (int tick = 0; tick < 3000; tick++) {
			order.run(demand, 100, 1);

			if (seen.isEmpty() || seen.get(seen.size() - 1) != order.feed.active()) {
				seen.add(order.feed.active());
			}
		}

		check("retour : tête, kick, basse", seen.equals(List.of(0, HEAD, KICK | HEAD, 7)), seen);

		Rig steady = new Rig();
		steady.run(demand, 40, 6000);
		check("courant insuffisant mais stable : aucun clignotement", steady.changes == 1, steady.changes);

		// Pire cas : le réseau paraît suffisant pendant 5 secondes, puis lâche 5 secondes, pendant 10 minutes.
		Rig unstable = new Rig();

		for (int i = 0; i < 60; i++) {
			unstable.run(demand, 100, 100);
			unstable.run(demand, 5, 100);
		}

		check("courant instable : l'attente s'allonge", unstable.changes < 20, unstable.changes);

		Rig muted = new Rig();
		muted.run(new double[] {0, 25, 10}, 15, 100);
		check("une voie déjà coupée ne compte pas", muted.feed.active() == (BASS | HEAD) || muted.feed.active() == HEAD, muted.feed.active());

		Rig fraction = new Rig();
		fraction.run(new double[] {0.3, 0.1, 0.05}, 100, 1000);
		check("les fractions ne se perdent pas", Math.abs(fraction.used - 450) <= 1, fraction.used);
		Rig stopped = new Rig();
		stopped.run(new double[3], 100, 100);
		check("musique arrêtée : rien", stopped.used == 0);
	}

	private static void reload() {
		WallFeed feed = new WallFeed(CONFIG);

		for (int tick = 0; tick < 150; tick++) {
			feed.tick(new double[] {80, 40, 10}, 100, 200, 100);
		}

		WallFeed loaded = new WallFeed(CONFIG);
		loaded.restore(feed.heat(), feed.isTripped());

		for (int tick = 0; tick < 50; tick++) {
			loaded.tick(new double[] {80, 40, 10}, 100, 200, 100);
		}

		check("la surcharge reprend où elle en était", loaded.isTripped());
		WallFeed again = new WallFeed(CONFIG);
		again.restore(loaded.heat(), loaded.isTripped());
		check("disjoncté après rechargement", again.isTripped() && again.tick(new double[] {8, 5, 2}, 100, 200, 100) == 0);
	}

	// ---- cas demandés ----

	private static void scenarios() {
		for (String sub : new String[] {"mhb_4818", "mth46"}) {
			for (String kick : new String[] {"hd15", "hd215"}) {
				for (String head : new String[] {"mt130", "t3v"}) {
					String name = sub + " " + kick + " " + head;
					check("petit mur : " + name, holds(2, sub, 1, kick, 1, head, 1, 1));
					check("teknival : " + name, holds(25, sub, 12, kick, 13, head, 8, 3));
				}
			}
		}

		check("teknival avec deux amplis : ça disjoncte", !holds(25, "mhb_4818", 12, "hd15", 13, "mt130", 8, 2));
		check("teknival avec trois groupes : des voies lâchent", !holds(25, "mhb_4818", 12, "hd15", 13, "mt130", 3, 3));
	}

	/** Vrai si toutes les voies jouent encore après une minute à fond, sans disjoncter. */
	private static boolean holds(int subs, String sub, int kicks, String kick, int heads, String head, int generators, int amps) {
		double[] demand = {subs * CONFIG.consumption(sub), kicks * CONFIG.consumption(kick), heads * CONFIG.consumption(head)};
		List<MachineStorage> producers = new ArrayList<>();
		List<AmpStorage> sinks = new ArrayList<>();

		for (int i = 0; i < generators; i++) {
			producers.add(storage(CONFIG.reserve_groupe, 0, CONFIG.production_groupe, 0));
		}

		for (int i = 0; i < amps; i++) {
			sinks.add(amp(200));
		}

		List<EnergyStorage> machines = new ArrayList<>(producers);
		machines.addAll(sinks);
		PowerNetwork network = new PowerNetwork(Set.of());
		WallFeed feed = new WallFeed(CONFIG);

		for (int tick = 0; tick < 1200; tick++) {
			time++;
			producers.forEach(producer -> producer.setAmount(producer.getAmount() + CONFIG.production_groupe));
			sinks.forEach(sink -> {
				sink.sustained = 0;
				sink.desired = (long) Math.min(CONFIG.capacite_ampli, Math.ceil(WallFeed.sum(demand, 7) / amps));
			});
			network.tick(machines, CONFIG.debit_reseau, time);
			long used = feed.tick(demand, amps * CONFIG.capacite_ampli, sinks.stream().mapToLong(EnergyStorage::getAmount).sum(),
					sinks.stream().mapToLong(sink -> sink.sustained).sum());
			long[] parts = EnergyShare.split(used, sinks.stream().mapToLong(EnergyStorage::getAmount).toArray(), 0);

			for (int i = 0; i < parts.length; i++) {
				sinks.get(i).use(parts[i]);
			}
		}

		return feed.active() == 7 && !feed.isTripped() && feed.heat() == 0;
	}

	// ---- vitesse ----

	private static void speed() {
		double place = 0;
		double remove = 0;
		double tick = 0;

		for (int round = 0; round < 60; round++) {
			CableGraph graph = new CableGraph();

			for (int i = 0; i < 499; i++) {
				graph.add(new BlockPos(i, 0, 0));
			}

			graph.update();
			long a = System.nanoTime();
			graph.add(new BlockPos(499, 0, 0));
			graph.update();
			long b = System.nanoTime();
			graph.remove(new BlockPos(250, 0, 0));
			graph.update();
			long c = System.nanoTime();
			List<EnergyStorage> machines = new ArrayList<>(Collections.nCopies(10, null));
			machines.replaceAll(none -> storage(2000, 0, 40, 2000));
			machines.addAll(List.of(amp(0), amp(0), amp(0), amp(0), storage(100_000, 200, 200, 50_000)));
			PowerNetwork network = graph.at(BlockPos.ZERO);
			long d = System.nanoTime();

			for (int i = 0; i < 20; i++) {
				time++;
				graph.update();
				network.tick(machines, 400, time);
			}

			long e = System.nanoTime();

			if (round >= 30) { // Les premiers tours chauffent la machine Java.
				place += (b - a) / 30.0E6;
				remove += (c - b) / 30.0E6;
				tick += (e - d) / 20 / 30.0E6;
			}
		}

		System.out.printf(Locale.ROOT, "Réseau de 500 câbles : pose %.3f ms, casse %.3f ms, tick avec 15 machines %.4f ms.%n", place, remove, tick);
		check("pose et casse sous 10 ms, tick sous 1 ms", place < 10 && remove < 10 && tick < 1, place, remove, tick);
	}
}
