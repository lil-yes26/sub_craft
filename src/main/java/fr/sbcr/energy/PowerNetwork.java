package fr.sbcr.energy;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;

import net.minecraft.core.BlockPos;

import team.reborn.energy.api.EnergyStorage;
import team.reborn.energy.api.EnergyStorageUtil;

/** Câbles reliés entre eux. Ne garde aucune énergie : couper ou décharger un réseau n'en perd donc jamais. */
public final class PowerNetwork {
	/** Une batterie ne compte dans la durée que pour ce qu'elle tient pendant ce temps, en ticks. */
	private static final int SUSTAINED_TICKS = 200;

	/** Mesures affichées par le sonomètre, par tick, lissées sur une seconde. */
	public record Stats(double production, double consumption, long stored, long capacity, int producers, int consumers, int batteries) {
		static final Stats EMPTY = new Stats(0, 0, 0, 0, 0, 0, 0);
	}

	private final Set<BlockPos> cables;
	/** Vrai si les machines voisines doivent être cherchées à nouveau. */
	boolean rescan = true;
	List<PowerManager.Endpoint> endpoints = List.of();
	private Stats stats = Stats.EMPTY;

	PowerNetwork(Set<BlockPos> cables) {
		this.cables = cables;
	}

	public Set<BlockPos> cables() {
		return cables;
	}

	public Stats stats() {
		return stats;
	}

	/** Groupes d'abord, batteries ensuite ; le surplus des groupes recharge les batteries. Jamais de batterie à batterie. */
	public void tick(List<EnergyStorage> machines, long limit, long turn) {
		if (machines.isEmpty()) {
			stats = Stats.EMPTY;
			return;
		}

		List<EnergyStorage> producers = new ArrayList<>();
		List<EnergyStorage> batteries = new ArrayList<>();
		List<EnergyStorage> consumers = new ArrayList<>();

		for (EnergyStorage machine : machines) {
			if (machine.supportsExtraction()) {
				(machine.supportsInsertion() ? batteries : producers).add(machine);
			} else if (machine.supportsInsertion()) {
				consumers.add(machine);
			}
		}

		long[] produced = simulate(producers, limit, true);
		long[] discharged = simulate(batteries, limit, true);
		long[] wanted = simulate(consumers, limit, false);
		promise(consumers, wanted, produced, batteries, discharged, limit, turn);

		long fromProducers = move(producers, produced, consumers, wanted, limit, turn);
		long fromBatteries = move(batteries, discharged, consumers, wanted, limit - fromProducers, turn);
		long charged = move(producers, produced, batteries, simulate(batteries, limit, false), limit - fromProducers - fromBatteries, turn);

		long stored = 0;
		long capacity = 0;

		for (EnergyStorage battery : batteries) {
			stored += battery.getAmount();
			capacity += battery.getCapacity();
		}

		stats = new Stats(smooth(stats.production, fromProducers + charged), smooth(stats.consumption, fromProducers + fromBatteries), stored, capacity,
				producers.size(), consumers.size(), batteries.size());
	}

	private static double smooth(double before, double now) {
		double next = before + (now - before) * 0.1;
		return Math.abs(next - now) < 0.05 ? now : next;
	}

	private static long[] simulate(List<EnergyStorage> machines, long limit, boolean extract) {
		long[] amounts = new long[machines.size()];

		for (int i = 0; i < amounts.length; i++) {
			// Transaction jamais validée : tout est annulé en sortant.
			try (Transaction test = Transaction.openOuter()) {
				amounts[i] = extract ? machines.get(i).extract(limit, test) : machines.get(i).insert(limit, test);
			}
		}

		return amounts;
	}

	/** Annonce aux amplis ce que le réseau pourrait leur fournir dans la durée. */
	private static void promise(List<EnergyStorage> consumers, long[] wanted, long[] produced, List<EnergyStorage> batteries, long[] discharged, long limit,
			long turn) {
		long steady = EnergyShare.sum(produced);

		for (int i = 0; i < discharged.length; i++) {
			steady += Math.min(discharged[i], batteries.get(i).getAmount() / SUSTAINED_TICKS);
		}

		long[] wishes = new long[wanted.length];

		for (int i = 0; i < wishes.length; i++) {
			wishes[i] = consumers.get(i) instanceof AmpStorage amp ? amp.desired : wanted[i];
		}

		long[] shares = EnergyShare.split(Math.min(limit, steady), wishes, turn);

		for (int i = 0; i < shares.length; i++) {
			if (consumers.get(i) instanceof AmpStorage amp) {
				amp.sustained += shares[i];
			}
		}
	}

	/** Déplace l'énergie et retire des deux tableaux ce qui a été pris et donné. */
	private static long move(List<EnergyStorage> from, long[] offers, List<EnergyStorage> to, long[] wants, long budget, long turn) {
		long total = Math.min(budget, Math.min(EnergyShare.sum(offers), EnergyShare.sum(wants)));

		if (total <= 0) {
			return 0;
		}

		long[] out = EnergyShare.split(total, offers, turn);
		long[] in = EnergyShare.split(total, wants, turn);
		long done = 0;
		int source = 0;

		for (int sink = 0; sink < in.length; sink++) {
			while (in[sink] > 0 && source < out.length) {
				long part = Math.min(in[sink], out[source]);

				if (part > 0) {
					// move ne retire que ce qui a pu être inséré : rien ne se perd, rien ne se crée.
					long moved = EnergyStorageUtil.move(from.get(source), to.get(sink), part, null);
					offers[source] -= moved;
					wants[sink] -= moved;
					done += moved;
					in[sink] -= part;
					out[source] -= part;
				}

				if (out[source] == 0) {
					source++;
				}
			}
		}

		return done;
	}
}
