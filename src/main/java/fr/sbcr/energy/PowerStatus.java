package fr.sbcr.energy;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.Mth;

/** État de l'alimentation d'un mur, avec la cause quand il ne joue pas. */
public enum PowerStatus {
	READY("ready", ChatFormatting.GREEN),
	/** Une partie des voies est coupée. */
	LOW_POWER("low_power", ChatFormatting.GOLD),
	/** Demande supérieure à la capacité des amplis : il va disjoncter. */
	OVERLOAD("overload", ChatFormatting.RED),
	NO_AMP("no_amp", ChatFormatting.GRAY),
	NO_TURNTABLE("no_turntable", ChatFormatting.GRAY),
	NO_POWER("no_power", ChatFormatting.RED),
	TRIPPED("tripped", ChatFormatting.RED),
	/** Coupé de l'extérieur pendant une durée, voir SoundSystem.cutWall. */
	CUT("cut", ChatFormatting.LIGHT_PURPLE);

	private static final PowerStatus[] ALL = values();
	private final String name;
	private final ChatFormatting color;

	PowerStatus(String name, ChatFormatting color) {
		this.name = name;
		this.color = color;
	}

	/** Vrai si le mur peut jouer. */
	public boolean canPlay() {
		return this == READY || this == LOW_POWER || this == OVERLOAD;
	}

	public static PowerStatus byOrdinal(int ordinal) {
		return ALL[Mth.clamp(ordinal, 0, ALL.length - 1)];
	}

	public MutableComponent title() {
		return Component.translatable("power.subcraft." + name).withStyle(color);
	}
}
