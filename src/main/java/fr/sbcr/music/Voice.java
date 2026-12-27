package fr.sbcr.music;

import net.minecraft.util.StringRepresentable;

/** Voie du crossover, dans l'ordre des boutons de la platine. */
public enum Voice implements StringRepresentable {
	BASS("bass"), KICK("kick"), HEAD("head");

	public static final Voice[] ALL = values();

	private final String name;

	Voice(String name) {
		this.name = name;
	}

	@Override
	public String getSerializedName() {
		return name;
	}

	public int bit() {
		return 1 << ordinal();
	}
}
