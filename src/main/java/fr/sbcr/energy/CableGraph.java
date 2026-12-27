package fr.sbcr.energy;

import java.util.ArrayDeque;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/** Câbles chargés et réseaux qu'ils forment. Seuls les réseaux touchés par un changement sont refaits, au prochain {@link #update}. */
public final class CableGraph {
	private final Map<BlockPos, PowerNetwork> cables = new HashMap<>();
	private final Set<PowerNetwork> networks = new LinkedHashSet<>();
	private final Set<BlockPos> fresh = new HashSet<>();
	private final Set<PowerNetwork> broken = new HashSet<>();

	public void add(BlockPos pos) {
		if (!cables.containsKey(pos)) {
			cables.put(pos.immutable(), null);
			fresh.add(pos.immutable());
		}
	}

	public void remove(BlockPos pos) {
		if (cables.containsKey(pos)) {
			PowerNetwork network = cables.remove(pos);
			fresh.remove(pos);

			if (network != null) {
				broken.add(network);
			}
		}
	}

	public PowerNetwork at(BlockPos pos) {
		return cables.get(pos);
	}

	public Collection<PowerNetwork> networks() {
		return networks;
	}

	/** Vrai si des réseaux ont été refaits. */
	public boolean update() {
		if (fresh.isEmpty() && broken.isEmpty()) {
			return false;
		}

		Set<BlockPos> starts = new LinkedHashSet<>(fresh);

		for (PowerNetwork network : broken) {
			networks.remove(network);
			network.cables().stream().filter(cables::containsKey).forEach(starts::add);
		}

		Set<BlockPos> done = new HashSet<>();

		for (BlockPos start : starts) {
			if (done.contains(start)) {
				continue;
			}

			Set<BlockPos> found = new HashSet<>(Set.of(start));
			ArrayDeque<BlockPos> queue = new ArrayDeque<>(found);

			while (!queue.isEmpty()) {
				BlockPos pos = queue.poll();

				for (Direction direction : Direction.values()) {
					BlockPos next = pos.relative(direction);

					if (cables.containsKey(next) && found.add(next)) {
						queue.add(next);
					}
				}
			}

			PowerNetwork network = new PowerNetwork(found);

			for (BlockPos pos : found) {
				PowerNetwork old = cables.put(pos, network);

				if (old != null) {
					networks.remove(old);
				}
			}

			networks.add(network);
			done.addAll(found);
		}

		fresh.clear();
		broken.clear();
		return true;
	}
}
