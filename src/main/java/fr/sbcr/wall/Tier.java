package fr.sbcr.wall;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.Mth;

/** Palier d'un mur, selon son niveau total à un bloc. */
public enum Tier {
	SMALL("small", ChatFormatting.GRAY),
	APERO("apero", ChatFormatting.GREEN),
	FREE_PARTY("free_party", ChatFormatting.YELLOW),
	BIG_SOUND("big_sound", ChatFormatting.GOLD),
	TEKNIVAL("teknival", ChatFormatting.LIGHT_PURPLE);

	private static final Tier[] ALL = values();
	private final String name;
	private final ChatFormatting color;

	Tier(String name, ChatFormatting color) {
		this.name = name;
		this.color = color;
	}

	public static Tier of(double decibels, WallConfig config) {
		Tier found = SMALL;

		for (Tier tier : ALL) {
			// Un dixième de millième de marge : 108 dB calculés à 107,99999 comptent.
			if (decibels >= config.threshold(tier) - 1.0E-4) {
				found = tier;
			}
		}

		return found;
	}

	public static Tier byOrdinal(int ordinal) {
		return ALL[Mth.clamp(ordinal, 0, ALL.length - 1)];
	}

	public MutableComponent title() {
		return Component.translatable("tier.subcraft." + name).withStyle(color);
	}
}
