package fr.sbcr.wall;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import net.minecraft.core.BlockPos;

/**
 * Contacts entre caissons et groupes qui en résultent. Ne dépend pas du monde : {@link WallManager} lui donne les caissons.
 * Seuls les groupes touchés par un changement sont refaits, au prochain {@link #update}.
 */
public final class SpeakerGraph {
	/** Côté d'une case de recherche, en blocs : plus grand que deux demi-caissons et la tolérance maximale. */
	private static final double CELL = 4;

	/** Caisson connu. */
	public static final class Node {
		final BlockPos pos;
		final SpeakerSpec spec;
		final SpeakerVolume volume;
		/** Palier déjà fêté par le mur de ce caisson. */
		int reached;
		private final Set<Node> touching = new HashSet<>();
		private Group group;

		private Node(BlockPos pos, SpeakerSpec spec, SpeakerVolume volume, int reached) {
			this.pos = pos;
			this.spec = spec;
			this.volume = volume;
			this.reached = reached;
		}
	}

	/** Caissons d'un même mur ; full si la limite a laissé des voisins dehors. */
	public record Group(int id, List<Node> nodes, boolean full) {
	}

	/** Groupes nouveaux ou modifiés, et numéros disparus. */
	public record Changes(List<Group> changed, List<Integer> removed) {
	}

	private final double tolerance;
	private final int limit;
	private final Map<BlockPos, Node> nodes = new HashMap<>();
	private final Map<Long, List<Node>> cells = new HashMap<>();
	private final Map<Integer, Group> groups = new TreeMap<>();
	private final Set<Node> fresh = new HashSet<>();
	private final Set<Group> broken = new HashSet<>();
	private int lastId;

	/** @param tolerance en blocs */
	public SpeakerGraph(double tolerance, int limit) {
		this.tolerance = tolerance + 1.0E-4;
		this.limit = limit;
	}

	public Node get(BlockPos pos) {
		return nodes.get(pos);
	}

	public Group group(BlockPos pos) {
		Node node = nodes.get(pos);
		return node == null ? null : node.group;
	}

	public Collection<Group> groups() {
		return groups.values();
	}

	/** Ajoute ou remplace un caisson. */
	public void put(BlockPos pos, SpeakerSpec spec, SpeakerVolume volume, int reached) {
		Node old = nodes.get(pos);

		if (old != null) {
			if (old.spec.equals(spec) && old.volume.equals(volume)) {
				old.reached = Math.max(old.reached, reached);
				return;
			}

			remove(pos);
		}

		Node node = new Node(pos.immutable(), spec, volume, reached);

		for (int x = -1; x <= 1; x++) {
			for (int y = -1; y <= 1; y++) {
				for (int z = -1; z <= 1; z++) {
					for (Node other : cells.getOrDefault(cell(volume, x, y, z), List.of())) {
						if (volume.distanceTo(other.volume) <= tolerance) {
							node.touching.add(other);
							other.touching.add(node);
						}
					}
				}
			}
		}

		nodes.put(node.pos, node);
		cells.computeIfAbsent(cell(volume, 0, 0, 0), key -> new ArrayList<>()).add(node);
		fresh.add(node);
	}

	public void remove(BlockPos pos) {
		Node node = nodes.remove(pos);

		if (node == null) {
			return;
		}

		node.touching.forEach(other -> other.touching.remove(node));
		long cell = cell(node.volume, 0, 0, 0);
		List<Node> inCell = cells.get(cell);
		inCell.remove(node);

		if (inCell.isEmpty()) {
			cells.remove(cell);
		}

		fresh.remove(node);

		if (node.group != null) {
			broken.add(node.group);
		}
	}

	private static long cell(SpeakerVolume volume, int x, int y, int z) {
		return BlockPos.asLong((int) Math.floor(volume.x() / CELL) + x, (int) Math.floor(volume.y() / CELL) + y, (int) Math.floor(volume.z() / CELL) + z);
	}

	/** Refait les groupes touchés. Ne coûte rien si rien n'a changé. */
	public Changes update() {
		if (fresh.isEmpty() && broken.isEmpty()) {
			return new Changes(List.of(), List.of());
		}

		// Tout ce qui est relié, même au-delà de la limite, à un caisson nouveau ou à un groupe cassé.
		Set<Node> area = new HashSet<>();
		ArrayDeque<Node> queue = new ArrayDeque<>(fresh);
		broken.forEach(group -> group.nodes.stream().filter(node -> nodes.get(node.pos) == node).forEach(queue::add));
		Map<Integer, Group> old = new TreeMap<>();
		broken.forEach(group -> old.put(group.id, group));

		while (!queue.isEmpty()) {
			Node node = queue.poll();

			if (area.add(node)) {
				queue.addAll(node.touching);

				if (node.group != null) {
					old.put(node.group.id, node.group);
				}
			}
		}

		List<Group> changed = new ArrayList<>();
		List<Integer> removed = new ArrayList<>();
		Set<Node> free = new HashSet<>(area);

		// Les murs existants gardent d'abord leurs caissons et leur numéro, du plus ancien au plus récent.
		for (Group group : old.values()) {
			Node start = group.nodes.stream().filter(free::contains).min(Comparator.comparing(node -> node.pos)).orElse(null);

			if (start == null) {
				groups.remove(group.id);
				removed.add(group.id);
				continue;
			}

			Group next = flood(start, free, group, group.id);

			if (next.full == group.full && next.nodes.size() == group.nodes.size() && new HashSet<>(next.nodes).equals(new HashSet<>(group.nodes))) {
				group.nodes.forEach(node -> node.group = group);
			} else {
				groups.put(next.id, next);
				changed.add(next);
			}
		}

		for (Node node : area.stream().sorted(Comparator.comparing(node -> node.pos)).toList()) {
			if (free.contains(node)) {
				Group next = flood(node, free, null, ++lastId);
				groups.put(next.id, next);
				changed.add(next);
			}
		}

		fresh.clear();
		broken.clear();
		return new Changes(changed, removed);
	}

	private Group flood(Node start, Set<Node> free, Group before, int id) {
		LinkedHashSet<Node> found = new LinkedHashSet<>();
		ArrayDeque<Node> members = new ArrayDeque<>(List.of(start));
		ArrayDeque<Node> others = new ArrayDeque<>();
		boolean full = false;

		while (!members.isEmpty() || !others.isEmpty()) {
			Node node = members.isEmpty() ? others.poll() : members.poll();

			if (!free.contains(node)) {
				continue;
			}

			if (found.size() == limit) {
				full = true;
				break;
			}

			free.remove(node);
			found.add(node);

			for (Node next : node.touching) {
				if (free.contains(next)) {
					(before != null && next.group == before ? members : others).add(next);
				}
			}
		}

		Group group = new Group(id, List.copyOf(found), full);
		found.forEach(node -> node.group = group);
		return group;
	}
}
