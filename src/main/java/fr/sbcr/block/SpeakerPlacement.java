package fr.sbcr.block;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import fr.sbcr.block.SpeakerGeometry.Offset;

/** Calcule où va une enceinte, la pose et la déplace. Le client et le serveur font exactement le même calcul. */
public record SpeakerPlacement(BlockPos mainPos, BlockState state, Offset offset) {
	/** Le jeu ne cherche les collisions que dans les cases voisines : une enceinte ne dépasse pas des siennes de plus d'un bloc. */
	private static final double MAX_OVERHANG = 16;
	private static final double EPSILON = 0.02;
	private static final int UPDATE_SILENT = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;

	/**
	 * Position voulue, en pixels dans le repère du mur : side = centre vers la droite du repère (facing tourné dans le
	 * sens horaire), bottom = dessous, front = façade, comptée vers l'arrière.
	 */
	public record Pose(SpeakerBlock block, Direction facing, int roll, double side, double bottom, double front, float yaw) {
		public SpeakerGeometry geometry() {
			return block.geometry(roll);
		}

		Extent extent() {
			double half = geometry().box().width() / 2;
			return new Extent(side - half, side + half, bottom, bottom + geometry().box().height(), front,
					front + geometry().box().depth());
		}

		/** Déplace la pose de quelques pixels dans une direction du monde. */
		public Pose move(Direction direction, double pixels) {
			Direction right = facing.getClockWise();
			Direction back = facing.getOpposite();
			return new Pose(block, facing, roll,
					side + pixels * dot(direction, right),
					bottom + pixels * dot(direction, Direction.UP),
					front + pixels * dot(direction, back), yaw);
		}
	}

	/** Boîte dans le repère du mur, en pixels. */
	record Extent(double left, double right, double bottom, double top, double front, double back) {
		static Extent of(AABB aabb, Direction facing) {
			double[] side = range(aabb, facing.getClockWise());
			double[] depth = range(aabb, facing.getOpposite());
			return new Extent(side[0], side[1], aabb.minY * 16, aabb.maxY * 16, depth[0], depth[1]);
		}

		private static double[] range(AABB aabb, Direction axis) {
			double min = aabb.min(axis.getAxis()) * 16;
			double max = aabb.max(axis.getAxis()) * 16;
			return axis.getAxisDirection() == Direction.AxisDirection.POSITIVE ? new double[] {min, max} : new double[] {-max, -min};
		}

		AABB toWorld(Direction facing) {
			Vec3 a = point(facing, left, bottom, front);
			Vec3 b = point(facing, right, top, back);
			return new AABB(a, b);
		}

		private static Vec3 point(Direction facing, double side, double y, double depth) {
			Direction right = facing.getClockWise();
			Direction back = facing.getOpposite();
			return new Vec3((right.getStepX() * side + back.getStepX() * depth) / 16, y / 16,
					(right.getStepZ() * side + back.getStepZ() * depth) / 16);
		}

		boolean overlapsHeight(Extent other) {
			return bottom < other.top - EPSILON && other.bottom < top - EPSILON;
		}

		boolean overlapsDepth(Extent other) {
			return front < other.back - EPSILON && other.front < back - EPSILON;
		}
	}

	private record Neighbor(BlockPos mainPos, Direction facing, AABB world) {
		Extent extent(Direction wall) {
			return Extent.of(world, wall);
		}
	}

	private static int dot(Direction a, Direction b) {
		return a.getStepX() * b.getStepX() + a.getStepY() * b.getStepY() + a.getStepZ() * b.getStepZ();
	}

	// ---- viser ----

	/** Positions possibles pour l'enceinte tenue en main, de la plus proche du curseur à la plus éloignée. */
	public static List<Pose> aim(BlockPlaceContext context, SpeakerBlock block, int roll) {
		Level level = context.getLevel();
		Direction facing = context.getHorizontalDirection().getOpposite();
		Direction right = facing.getClockWise();
		Direction back = facing.getOpposite();
		Direction face = context.getClickedFace();
		Vec3 hit = context.getClickLocation();
		BlockPos cell = context.getClickedPos();
		BlockPos clicked = context.replacingClickedOnBlock() ? cell : cell.relative(face.getOpposite());
		SpeakerGeometry geometry = block.geometry(roll);
		double half = geometry.box().width() / 2;
		double cursor = (hit.x * right.getStepX() + hit.z * right.getStepZ()) * 16;
		boolean free = context.isSecondaryUseActive();

		double bottom = 16 * cell.getY();
		double front = 16 * SpeakerGeometry.cell(cell, back) + geometry.box().z0();
		List<Double> sides = new ArrayList<>();
		BlockState target = level.getBlockState(clicked);
		double reach;

		if (target.getBlock() instanceof SpeakerBlock) {
			Extent extent = extent(level, clicked, target, facing);
			boolean sameWay = target.getValue(HorizontalDirectionalBlock.FACING) == facing;
			bottom = face == Direction.UP ? extent.top : face == Direction.DOWN ? extent.bottom - geometry.box().height() : extent.bottom;

			if (face == facing) {
				front = extent.front - geometry.box().depth();
			} else if (face == back) {
				front = extent.back;
			} else if (sameWay) {
				front = extent.front;
			}

			if (face == right || face == right.getOpposite()) {
				sides.add(face == right ? extent.right + half : extent.left - half);
				return poses(block, facing, roll, sides, bottom, front);
			}

			sides.add((double) Math.round(cursor));
			reach = 4;
		} else {
			if (face == Direction.UP && !context.replacingClickedOnBlock()) {
				bottom = hit.y * 16;
			}

			int column = SpeakerGeometry.cell(cell, right);
			double width = 8 * geometry.columns();
			sides.add(free ? Math.round(cursor)
					: face == right.getOpposite() ? 16 * (column + 1) - width
					: face == right || geometry.columns() == 1 ? 16 * column + width
					: (double) Math.round(cursor / 16) * 16);
			reach = 8;
		}

		if (!free) {
			Pose wanted = new Pose(block, facing, roll, sides.get(0), bottom, front, 0);
			Extent area = wanted.extent();
			List<Double> snaps = new ArrayList<>();
			double alignedFront = front;
			double nearest = Double.MAX_VALUE;

			for (Neighbor neighbor : neighbors(level, area.toWorld(facing), null)) {
				Extent other = neighbor.extent(facing);

				if (!area.overlapsDepth(other)) {
					continue;
				}

				if (Math.abs(other.top - bottom) < 0.1) { // posée dessus : bords alignés, centrée, ou à cheval sur un joint
					snaps.addAll(List.of(other.left + half, other.right - half, (other.left + other.right) / 2, other.left, other.right));
				} else if (area.overlapsHeight(other)) { // à côté : collée, façades alignées
					snaps.addAll(List.of(other.left - half, other.right + half));
					double distance = Math.abs((other.left + other.right) / 2 - cursor);

					if (neighbor.facing == facing && distance < nearest && !(target.getBlock() instanceof SpeakerBlock)) {
						nearest = distance;
						alignedFront = other.front;
					}
				}
			}

			snaps.removeIf(side -> Math.abs(side - cursor) > reach);
			snaps.sort(Comparator.comparingDouble(side -> Math.abs(side - cursor)));

			if (!snaps.isEmpty()) {
				front = alignedFront;
			}

			sides.addAll(0, snaps);
		}

		return poses(block, facing, roll, sides, bottom, front);
	}

	private static List<Pose> poses(SpeakerBlock block, Direction facing, int roll, List<Double> sides, double bottom, double front) {
		List<Pose> poses = new ArrayList<>();

		for (double side : sides) {
			poses.add(new Pose(block, facing, roll, side, bottom, front, 0));
		}

		return poses;
	}

	private static Extent extent(Level level, BlockPos pos, BlockState state, Direction facing) {
		return Extent.of(((SpeakerBlock) state.getBlock()).localBounds(state, SpeakerBlock.offset(level, pos)).move(pos), facing);
	}

	/** Position actuelle d'une enceinte posée. */
	public static Pose current(Level level, BlockPos mainPos, BlockState state) {
		Direction facing = state.getValue(HorizontalDirectionalBlock.FACING);
		Extent extent = extent(level, mainPos, state, facing);
		return new Pose((SpeakerBlock) state.getBlock(), facing, state.getValue(SpeakerBlock.ROLL), (extent.left + extent.right) / 2,
				extent.bottom, extent.front, SpeakerBlock.offset(level, mainPos).yaw());
	}

	// ---- trouver des cases ----

	/** Première position où l'enceinte a la place, ou null. */
	public static SpeakerPlacement findFirst(Level level, List<Pose> poses) {
		for (Pose pose : poses) {
			SpeakerPlacement placement = find(level, pose, null);

			if (placement != null) {
				return placement;
			}
		}

		return null;
	}

	/** Cherche des cases libres pour cette position ; ignored est la case principale de l'enceinte qu'on déplace. */
	public static SpeakerPlacement find(Level level, Pose pose, BlockPos ignored) {
		AABB world = pose.extent().toWorld(pose.facing);

		if (isBlocked(level, world, ignored)) {
			return null;
		}

		return candidates(pose).stream().filter(placement -> placement.hasCells(level, ignored)).findFirst().orElse(null);
	}

	/** Façons de rattacher la position à des cases, du plus petit décalage au plus grand. */
	public static List<SpeakerPlacement> candidates(Pose pose) {
		SpeakerGeometry geometry = pose.geometry();
		Direction right = pose.facing.getClockWise();
		Direction back = pose.facing.getOpposite();
		double side = pose.side - 8 * geometry.columns();
		double front = pose.front - geometry.box().z0();
		BlockState state = pose.block.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, pose.facing)
				.setValue(SpeakerBlock.ROLL, pose.roll);
		List<SpeakerPlacement> found = new ArrayList<>();

		for (int i = 0; i < 16; i++) {
			int column = floor(side) - 1 + (i & 3);
			int row = floor(pose.bottom) + (i >> 2 & 1);
			int depth = floor(front) + (i >> 3);
			Offset offset = new Offset(clean(side - 16 * column), clean(pose.bottom - 16 * row), clean(front - 16 * depth), pose.yaw);

			if (!geometry.staysNear(offset, MAX_OVERHANG + EPSILON)) {
				continue;
			}

			int x = SpeakerGeometry.uncell(column - geometry.minColumn(), right);
			int z = SpeakerGeometry.uncell(depth, back);
			boolean alongX = right.getAxis() == Direction.Axis.X;
			found.add(new SpeakerPlacement(new BlockPos(alongX ? x : z, row - geometry.minRow(), alongX ? z : x), state, offset));
		}

		found.sort(Comparator.comparingDouble(p -> Math.abs(p.offset.x()) + Math.abs(p.offset.y()) + Math.abs(p.offset.z())));
		return found;
	}

	private static int floor(double pixels) {
		return (int) Math.floor(pixels / 16 + 1.0E-4);
	}

	private static float clean(double pixels) {
		return Math.round(pixels * 100) / 100F;
	}

	public BlockPos otherPos() {
		return state.getBlock() instanceof DoubleSpeakerBlock block ? mainPos.relative(block.towardsOther(state)) : null;
	}

	private boolean hasCells(Level level, BlockPos ignored) {
		return isFree(level, mainPos, ignored) && (otherPos() == null || isFree(level, otherPos(), ignored));
	}

	private static boolean isFree(Level level, BlockPos pos, BlockPos ignored) {
		if (level.isOutsideBuildHeight(pos) || !level.getWorldBorder().isWithinBounds(pos)) {
			return false;
		}

		BlockState state = level.getBlockState(pos);
		return state.canBeReplaced() || state.getBlock() instanceof SpeakerBlock block && block.mainPos(state, pos).equals(ignored);
	}

	private static boolean isBlocked(Level level, AABB world, BlockPos ignored) {
		AABB inner = world.deflate(EPSILON / 16);

		for (Neighbor neighbor : neighbors(level, world, ignored)) {
			if (neighbor.world().intersects(inner)) {
				return true;
			}
		}

		for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(inner.minX, inner.minY - 1, inner.minZ),
				BlockPos.containing(inner.maxX, inner.maxY, inner.maxZ))) {
			BlockState state = level.getBlockState(pos);

			if (state.getBlock() instanceof SpeakerBlock || state.canBeReplaced()) {
				continue;
			}

			for (AABB part : state.getCollisionShape(level, pos).toAabbs()) {
				if (part.move(pos).intersects(inner)) {
					return true;
				}
			}
		}

		return !level.getEntitiesOfClass(LivingEntity.class, inner, entity -> entity.blocksBuilding && !entity.isSpectator()).isEmpty();
	}

	private static List<Neighbor> neighbors(Level level, AABB world, BlockPos ignored) {
		List<Neighbor> found = new ArrayList<>();
		AABB area = world.inflate(2.75);

		for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(area.minX, area.minY, area.minZ),
				BlockPos.containing(area.maxX, area.maxY, area.maxZ))) {
			BlockState state = level.getBlockState(pos);

			if (state.getBlock() instanceof SpeakerBlock block && block.isMain(state) && !pos.equals(ignored)) {
				Direction facing = state.getValue(HorizontalDirectionalBlock.FACING);
				found.add(new Neighbor(pos.immutable(), facing, block.localBounds(state, SpeakerBlock.offset(level, pos)).move(pos)));
			}
		}

		return found;
	}

	// ---- poser ----

	public void put(Level level) {
		level.setBlock(mainPos, state, UPDATE_SILENT);
		setOffset(level, mainPos);
		BlockPos otherPos = otherPos();

		if (otherPos != null) {
			level.setBlock(otherPos, ((DoubleSpeakerBlock) state.getBlock()).otherPart(state), UPDATE_SILENT);
			setOffset(level, otherPos);
			updateNeighbors(level, otherPos);
		}

		updateNeighbors(level, mainPos);
	}

	private void setOffset(Level level, BlockPos pos) {
		if (level.getBlockEntity(pos) instanceof SpeakerBlockEntity speaker) {
			speaker.setOffset(offset);
		}
	}

	private static void updateNeighbors(Level level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		level.blockUpdated(pos, state.getBlock());
		state.updateNeighbourShapes(level, pos, Block.UPDATE_ALL);
	}

	/** Déplace une enceinte posée ; faux, sans rien changer, s'il n'y a pas la place. */
	public static boolean move(Level level, BlockPos mainPos, BlockState state, Pose pose) {
		SpeakerPlacement placement = find(level, pose, mainPos);

		if (placement == null) {
			return false;
		}

		if (!placement.mainPos.equals(mainPos) || placement.state != state) {
			BlockPos otherPos = new SpeakerPlacement(mainPos, state, Offset.NONE).otherPos();
			level.setBlock(mainPos, Blocks.AIR.defaultBlockState(), UPDATE_SILENT);

			if (otherPos != null) {
				level.setBlock(otherPos, Blocks.AIR.defaultBlockState(), UPDATE_SILENT);
				updateNeighbors(level, otherPos);
			}

			updateNeighbors(level, mainPos);
		}

		placement.put(level);
		return true;
	}
}
