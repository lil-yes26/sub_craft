package fr.sbcr.energy;

import java.util.function.LongSupplier;

/** Réserve d'un ampli. Il dit au réseau ce qu'il voudrait, et le réseau lui dit ce qu'il pourrait tenir dans la durée. */
public class AmpStorage extends MachineStorage {
	/** Demande de toutes les voies, même coupées, par tick. */
	long desired;
	/** Part que les réseaux peuvent fournir longtemps, par tick. */
	long sustained;

	public AmpStorage(long perTick, LongSupplier clock, Runnable changed) {
		super(perTick * 2, perTick, 0, clock, changed);
	}
}
