package fr.sbcr.energy;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Tracé d'un câble, partagé par la visée et le rendu. Le câble longe la surface où il est fixé ; vers un câble fixé ailleurs, les
 * deux se rejoignent au même point du bord de la case, ce qui fait les coins entre sol, mur et plafond.
 */
public final class CableGeometry {
	/** Distance entre le centre de la case et celui du câble, en pixels. */
	private static final double OFFSET = 7;
	private static final double RADIUS = 1;
	private static final double PLUG = 1.6;

	/** Morceau de câble ou prise, en pixels. */
	public record Part(double x1, double y1, double z1, double x2, double y2, double z2, boolean plug) {
	}

	private CableGeometry() {
	}

	public static List<Part> parts(BlockGetter level, BlockPos pos, BlockState state) {
		Direction attach = state.getValue(CableBlock.ATTACH);
		double[] center = {8, 8, 8};
		add(center, attach, OFFSET);
		List<Part> parts = new ArrayList<>();
		parts.add(box(center, center, RADIUS + 0.2, false));

		for (Direction direction : Direction.values()) {
			if (!state.getValue(CableBlock.SIDES.get(direction))) {
				continue;
			}

			double[] target = {8, 8, 8};

			if (attach.getAxis() != direction.getAxis()) {
				add(target, attach, OFFSET);
			}

			BlockState next = level.getBlockState(pos.relative(direction));
			boolean cable = next.getBlock() instanceof CableBlock;

			if (cable && next.getValue(CableBlock.ATTACH) != attach && next.getValue(CableBlock.ATTACH).getAxis() != direction.getAxis()) {
				add(target, next.getValue(CableBlock.ATTACH), OFFSET);
			}

			double[] from = center.clone();
			int along = direction.getAxis().ordinal();

			for (int axis = 0; axis < 3; axis++) {
				if (axis != along && Math.abs(target[axis] - from[axis]) > 0.01) {
					double[] to = from.clone();
					to[axis] = target[axis];
					parts.add(box(from, to, RADIUS, false));
					from = to;
				}
			}

			double[] edge = from.clone();
			edge[along] = direction.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 16 : 0;
			parts.add(flush(box(from, edge, RADIUS, false), along, edge[along]));

			if (!cable) {
				double[] base = edge.clone();
				base[along] += edge[along] == 0 ? 1 : -1;
				parts.add(flush(box(base, edge, PLUG, true), along, edge[along]));
			}
		}

		return parts;
	}

	private static void add(double[] point, Direction direction, double distance) {
		point[0] += direction.getStepX() * distance;
		point[1] += direction.getStepY() * distance;
		point[2] += direction.getStepZ() * distance;
	}

	private static Part box(double[] a, double[] b, double radius, boolean plug) {
		return new Part(low(a[0], b[0], radius), low(a[1], b[1], radius), low(a[2], b[2], radius), high(a[0], b[0], radius), high(a[1], b[1], radius),
				high(a[2], b[2], radius), plug);
	}

	private static double low(double a, double b, double radius) {
		return Math.max(0, Math.min(a, b) - radius);
	}

	private static double high(double a, double b, double radius) {
		return Math.min(16, Math.max(a, b) + radius);
	}

	/** Arrête le dernier morceau pile au bord de la case. */
	private static Part flush(Part part, int axis, double edge) {
		double[] low = {part.x1, part.y1, part.z1};
		double[] high = {part.x2, part.y2, part.z2};
		(edge == 0 ? low : high)[axis] = edge;
		return new Part(low[0], low[1], low[2], high[0], high[1], high[2], part.plug);
	}
}
