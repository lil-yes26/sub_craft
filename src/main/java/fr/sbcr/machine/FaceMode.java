package fr.sbcr.machine;

import net.minecraft.core.Direction;

/** Rôle d'une face de machine. */
public enum FaceMode {
	INPUT("input", 0xFF4AA8FF), OUTPUT("output", 0xFFFF9A3D), ENERGY("energy", 0xFFFFD23D), CLOSED("closed", 0xFF5D5F66);

	private static final FaceMode[] ALL = values();
	private final String name;
	private final int color;

	FaceMode(String name, int color) {
		this.name = name;
		this.color = color;
	}

	public String key() {
		return "gui.subcraft.face." + name;
	}

	public int color() {
		return color;
	}

	public FaceMode next(int step) {
		return ALL[Math.floorMod(ordinal() + step, ALL.length)];
	}

	static FaceMode byOrdinal(int ordinal) {
		return ordinal >= 0 && ordinal < ALL.length ? ALL[ordinal] : CLOSED;
	}

	/** Face vue par rapport à la façade, gauche et droite pour un joueur qui la regarde. */
	public enum Side {
		FRONT(INPUT), BACK(ENERGY), LEFT(INPUT), RIGHT(INPUT), TOP(INPUT), BOTTOM(OUTPUT);

		public static final Side[] ALL = values();
		final FaceMode base;

		Side(FaceMode base) {
			this.base = base;
		}

		public String key() {
			return "gui.subcraft.side." + name().toLowerCase(java.util.Locale.ROOT);
		}

		static Side of(Direction facing, Direction side) {
			return side == Direction.UP ? TOP : side == Direction.DOWN ? BOTTOM : side == facing ? FRONT : side == facing.getOpposite() ? BACK
					: side == facing.getClockWise() ? LEFT : RIGHT;
		}
	}
}
