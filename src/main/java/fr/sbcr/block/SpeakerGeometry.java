package fr.sbcr.block;

import org.joml.Matrix4f;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;

/**
 * Place d'une enceinte par rapport à sa case principale, en pixels, façade au nord.
 * On couche d'abord l'enceinte (roll quarts de tour), on la repose au sol de ses cases, puis on applique le décalage.
 */
public record SpeakerGeometry(int otherX, int otherY, float settleX, float settleY, Box box) {
	/** Boîte en pixels ; x = largeur, y = hauteur, z = profondeur depuis la façade. */
	public record Box(double x0, double y0, double z0, double x1, double y1, double z1) {
		Box roll(int roll) {
			Box box = this;

			for (int i = 0; i < roll; i++) {
				box = new Box(16 - box.y1, box.x0, z0, 16 - box.y0, box.x1, z1);
			}

			return box;
		}

		Box move(double x, double y, double z) {
			return new Box(x0 + x, y0 + y, z0 + z, x1 + x, y1 + y, z1 + z);
		}

		/** Boîte en blocs, une fois la façade tournée vers facing. */
		public AABB towards(Direction facing) {
			AABB px = switch (facing) {
				case EAST -> new AABB(16 - z1, y0, x0, 16 - z0, y1, x1);
				case SOUTH -> new AABB(16 - x1, y0, 16 - z1, 16 - x0, y1, 16 - z0);
				case WEST -> new AABB(z0, y0, 16 - x1, z1, y1, 16 - x0);
				default -> new AABB(x0, y0, z0, x1, y1, z1);
			};
			return new AABB(px.minX / 16, px.minY / 16, px.minZ / 16, px.maxX / 16, px.maxY / 16, px.maxZ / 16);
		}

		public double width() {
			return x1 - x0;
		}

		public double height() {
			return y1 - y0;
		}

		public double depth() {
			return z1 - z0;
		}
	}

	/** Décalage en pixels (droite du repère, haut, arrière) et angle en degrés pour ouvrir l'enceinte en éventail. */
	public record Offset(float x, float y, float z, float yaw) {
		public static final Offset NONE = new Offset(0, 0, 0, 0);
	}

	/** otherX, otherY : direction de la seconde case quand l'enceinte est debout (0, 0 si elle tient sur une case). */
	public static SpeakerGeometry of(Box upright, int otherX, int otherY, int roll) {
		Box box = upright.roll(roll);

		for (int i = 0; i < roll; i++) {
			int x = otherX;
			otherX = -otherY;
			otherY = x;
		}

		double centerX = 8 * otherX + 8;
		double floor = 16 * Math.min(0, otherY);
		float settleX = (float) (centerX - (box.x0 + box.x1) / 2);
		float settleY = (float) (floor - box.y0);
		return new SpeakerGeometry(otherX, otherY, settleX, settleY, box.move(settleX, settleY, 0));
	}

	public int columns() {
		return 1 + Math.abs(otherX);
	}

	public int minColumn() {
		return Math.min(0, otherX);
	}

	public int minRow() {
		return Math.min(0, otherY);
	}

	/** Vrai si l'enceinte décalée ne dépasse pas de ses cases de plus de overhang pixels. */
	boolean staysNear(Offset offset, double overhang) {
		Box moved = box.move(offset.x, offset.y, offset.z);
		return moved.x0 >= 16 * minColumn() - overhang && moved.x1 <= 16 * (minColumn() + columns()) + overhang
				&& moved.y0 >= 16 * minRow() - overhang && moved.y1 <= 16 * (minRow() + 1 + Math.abs(otherY)) + overhang
				&& moved.z0 >= -overhang && moved.z1 <= 16 + overhang;
	}

	public AABB bounds(Direction facing, Offset offset) {
		return box.move(offset.x, offset.y, offset.z).towards(facing);
	}

	/** Transformation du modèle debout, façade au nord, vers sa place réelle, en blocs depuis la case principale. */
	public Matrix4f matrix(Direction facing, int roll, Offset offset) {
		Box moved = box.move(offset.x, offset.y, offset.z);
		float cx = (float) (moved.x0 + moved.x1) / 32;
		float cz = (float) (moved.z0 + moved.z1) / 32;
		return new Matrix4f()
				.translate(0.5F, 0, 0.5F).rotateY((180 - facing.toYRot()) * Mth.DEG_TO_RAD).translate(-0.5F, 0, -0.5F)
				.translate(cx, 0, cz).rotateY(offset.yaw * Mth.DEG_TO_RAD).translate(-cx, 0, -cz)
				.translate((settleX + offset.x) / 16, (settleY + offset.y) / 16, offset.z / 16)
				.translate(0.5F, 0.5F, 0).rotateZ(roll * Mth.HALF_PI).translate(-0.5F, -0.5F, 0);
	}

	/** Coordonnée d'une case le long d'un axe, comptée dans le sens de cet axe. */
	static int cell(BlockPos pos, Direction axis) {
		int value = pos.get(axis.getAxis());
		return axis.getAxisDirection() == Direction.AxisDirection.POSITIVE ? value : -value - 1;
	}

	static int uncell(int cell, Direction axis) {
		return axis.getAxisDirection() == Direction.AxisDirection.POSITIVE ? cell : -cell - 1;
	}
}
