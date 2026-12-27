package fr.sbcr.energy;

import java.util.function.LongSupplier;

import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import net.fabricmc.fabric.api.transfer.v1.transaction.base.SnapshotParticipant;

import team.reborn.energy.api.EnergyStorage;

/** Réserve d'une machine, avec un débit maximal par tick quel que soit le nombre de câbles branchés. */
public class MachineStorage extends SnapshotParticipant<MachineStorage.State> implements EnergyStorage {
	record State(long amount, long tick, long inserted, long extracted) {
	}

	private final long capacity;
	private final long maxInsert;
	private final long maxExtract;
	private final LongSupplier clock;
	private final Runnable changed;
	private State state = new State(0, 0, 0, 0);

	/**
	 * @param clock numéro du tick en cours
	 * @param changed appelé quand le contenu a vraiment changé
	 */
	public MachineStorage(long capacity, long maxInsert, long maxExtract, LongSupplier clock, Runnable changed) {
		this.capacity = capacity;
		this.maxInsert = maxInsert;
		this.maxExtract = maxExtract;
		this.clock = clock;
		this.changed = changed;
	}

	private State now() {
		long tick = clock.getAsLong();
		return state.tick == tick ? state : new State(state.amount, tick, 0, 0);
	}

	@Override
	public boolean supportsInsertion() {
		return maxInsert > 0;
	}

	@Override
	public boolean supportsExtraction() {
		return maxExtract > 0;
	}

	@Override
	public long insert(long maxAmount, TransactionContext transaction) {
		State now = now();
		long moved = Math.min(maxAmount, Math.min(maxInsert - now.inserted, capacity - now.amount));

		if (moved <= 0) {
			return 0;
		}

		updateSnapshots(transaction);
		state = new State(now.amount + moved, now.tick, now.inserted + moved, now.extracted);
		return moved;
	}

	@Override
	public long extract(long maxAmount, TransactionContext transaction) {
		State now = now();
		long moved = Math.min(maxAmount, Math.min(maxExtract - now.extracted, now.amount));

		if (moved <= 0) {
			return 0;
		}

		updateSnapshots(transaction);
		state = new State(now.amount - moved, now.tick, now.inserted, now.extracted + moved);
		return moved;
	}

	@Override
	public long getAmount() {
		return state.amount;
	}

	@Override
	public long getCapacity() {
		return capacity;
	}

	/** Pour la sauvegarde et la machine elle-même, jamais pour un échange avec une autre. */
	public void setAmount(long amount) {
		long safe = Math.max(0, Math.min(capacity, amount));

		if (safe != state.amount) {
			state = new State(safe, state.tick, state.inserted, state.extracted);
			changed.run();
		}
	}

	/** Énergie transformée par la machine : elle quitte le réseau. */
	public long use(long wanted) {
		long used = Math.max(0, Math.min(wanted, state.amount));
		setAmount(state.amount - used);
		return used;
	}

	@Override
	protected State createSnapshot() {
		return state;
	}

	@Override
	protected void readSnapshot(State snapshot) {
		state = snapshot;
	}

	@Override
	protected void onFinalCommit() {
		changed.run();
	}
}
