package fr.sbcr.wall;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Volume réel d'un caisson dans le monde, en blocs : une boîte droite, tournée de yaw (en radians) autour de son axe vertical.
 *
 * @param x centre ; halfX demi-largeur avant rotation
 */
public record SpeakerVolume(double x, double y, double z, double halfX, double halfY, double halfZ, double yaw) {
	/** Boîte alignée sur le monde, puis ouverte en éventail de degrees, comme le fait SpeakerGeometry.matrix. */
	public static SpeakerVolume of(AABB box, float degrees) {
		Vec3 center = box.getCenter();
		return new SpeakerVolume(center.x, center.y, center.z, box.getXsize() / 2, box.getYsize() / 2, box.getZsize() / 2, Math.toRadians(degrees));
	}

	public Vec3 center() {
		return new Vec3(x, y, z);
	}

	/** Distance la plus courte entre deux caissons, 0 s'ils se touchent. */
	public double distanceTo(SpeakerVolume other) {
		double vertical = Math.max(0, Math.abs(y - other.y) - halfY - other.halfY);
		return Math.hypot(vertical, flatDistance(other));
	}

	/** Distance la plus courte entre un point et ce caisson, 0 à l'intérieur. */
	public double distanceTo(Vec3 point) {
		return Math.hypot(Math.max(0, Math.abs(point.y - y) - halfY), flatDistance(point.x, point.z));
	}

	/** Distance entre les deux rectangles vus de dessus. */
	private double flatDistance(SpeakerVolume other) {
		if (!separated(other) && !other.separated(this)) {
			return 0;
		}

		// Deux rectangles séparés : le plus court chemin part toujours d'un coin de l'un.
		double best = Double.MAX_VALUE;

		for (int i = 0; i < 4; i++) {
			best = Math.min(best, Math.min(flatDistance(other.cornerX(i), other.cornerZ(i)), other.flatDistance(cornerX(i), cornerZ(i))));
		}

		return best;
	}

	private double flatDistance(double px, double pz) {
		double cos = Math.cos(yaw);
		double sin = Math.sin(yaw);
		double dx = px - x;
		double dz = pz - z;
		return Math.hypot(Math.max(0, Math.abs(dx * cos - dz * sin) - halfX), Math.max(0, Math.abs(dx * sin + dz * cos) - halfZ));
	}

	/** Vrai si un côté de ce rectangle sépare les deux. */
	private boolean separated(SpeakerVolume other) {
		double cos = Math.cos(yaw);
		double sin = Math.sin(yaw);
		double dx = other.x - x;
		double dz = other.z - z;
		double c = Math.abs(Math.cos(other.yaw - yaw));
		double s = Math.abs(Math.sin(other.yaw - yaw));
		return Math.abs(dx * cos - dz * sin) > halfX + other.halfX * c + other.halfZ * s
				|| Math.abs(dx * sin + dz * cos) > halfZ + other.halfX * s + other.halfZ * c;
	}

	private double cornerX(int corner) {
		return x + (corner < 2 ? halfX : -halfX) * Math.cos(yaw) + ((corner & 1) == 0 ? halfZ : -halfZ) * Math.sin(yaw);
	}

	private double cornerZ(int corner) {
		return z - (corner < 2 ? halfX : -halfX) * Math.sin(yaw) + ((corner & 1) == 0 ? halfZ : -halfZ) * Math.cos(yaw);
	}
}
