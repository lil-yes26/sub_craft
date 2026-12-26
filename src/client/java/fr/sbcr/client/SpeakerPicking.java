package fr.sbcr.client;

import java.util.HashSet;
import java.util.Set;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import fr.sbcr.block.DoubleSpeakerBlock;
import fr.sbcr.block.SpeakerBlock;

/** Visée des enceintes, y compris là où elles dépassent de leurs cases. */
public final class SpeakerPicking {
	private SpeakerPicking() {
	}

	public static HitResult pick(HitResult original, Entity camera, double range, float partialTick) {
		Level level = camera.level();
		Vec3 from = camera.getEyePosition(partialTick);
		Vec3 view = camera.getViewVector(partialTick);
		Vec3 to = from.add(view.scale(range));
		BlockHitResult best = null;
		double distance = original.getType() == HitResult.Type.MISS ? Double.MAX_VALUE : original.getLocation().distanceToSqr(from) + 1.0E-6;
		Set<BlockPos> seen = new HashSet<>();

		for (double step = 0; step <= range; step += 0.5) {
			BlockPos center = BlockPos.containing(from.add(view.scale(step)));

			for (BlockPos near : BlockPos.withinManhattan(center, 2, 2, 2)) {
				if (Math.abs(near.getX() - center.getX()) + Math.abs(near.getZ() - center.getZ()) > 3 || !seen.add(near.immutable())) {
					continue;
				}

				BlockState state = level.getBlockState(near);

				if (state.getBlock() instanceof SpeakerBlock block && block.isMain(state)) {
					BlockHitResult hit = state.getShape(level, near).clip(from, to, near.immutable());

					if (hit != null && hit.getLocation().distanceToSqr(from) <= distance) {
						best = hit;
						distance = hit.getLocation().distanceToSqr(from);
					}
				}
			}
		}

		return best == null ? original : onNearestPart(level, best);
	}

	/**
	 * Rattache le point visé à la partie la plus proche. Le serveur refuse un point à plus d'un bloc du centre de la
	 * case : on l'y ramène, la pose sur une enceinte n'utilise de toute façon que ses bords.
	 */
	private static BlockHitResult onNearestPart(Level level, BlockHitResult hit) {
		BlockPos pos = hit.getBlockPos();
		BlockState state = level.getBlockState(pos);
		Vec3 point = hit.getLocation();

		if (state.getBlock() instanceof DoubleSpeakerBlock block) {
			BlockPos other = pos.relative(block.towardsOther(state));

			if (level.getBlockState(other) == block.otherPart(state) && other.distToCenterSqr(point) < pos.distToCenterSqr(point)) {
				pos = other;
			}
		}

		Vec3 center = Vec3.atCenterOf(pos);
		Vec3 clamped = new Vec3(clamp(point.x, center.x), clamp(point.y, center.y), clamp(point.z, center.z));
		return new BlockHitResult(clamped, hit.getDirection(), pos, false);
	}

	private static double clamp(double value, double center) {
		return Mth.clamp(value, center - 0.999, center + 0.999);
	}
}
