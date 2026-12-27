package fr.sbcr.machine;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

/** Ce que fait une machine, ou ce qui la bloque. */
public enum ProcessorStatus {
	IDLE("idle", ChatFormatting.GRAY), RUNNING("running", ChatFormatting.GREEN), NO_POWER("no_power", ChatFormatting.RED),
	OUTPUT_FULL("output_full", ChatFormatting.GOLD), MISSING("missing", ChatFormatting.GOLD), NO_RECIPE("no_recipe", ChatFormatting.GRAY),
	REDSTONE("redstone", ChatFormatting.RED);

	private static final ProcessorStatus[] ALL = values();
	private final String name;
	private final ChatFormatting color;

	ProcessorStatus(String name, ChatFormatting color) {
		this.name = name;
		this.color = color;
	}

	public Component title() {
		return Component.translatable("machine.subcraft." + name).withStyle(color);
	}

	public static ProcessorStatus byOrdinal(int ordinal) {
		return ALL[Math.floorMod(ordinal, ALL.length)];
	}
}
