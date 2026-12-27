package fr.sbcr.wall;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import fr.sbcr.Subcraft;

/** Niveau mesuré à la position du joueur, en dB, ou {@link Decibels#SILENCE}. */
public record LevelPayload(float level) implements CustomPacketPayload {
	public static final Type<LevelPayload> TYPE = new Type<>(Subcraft.id("level"));
	public static final StreamCodec<RegistryFriendlyByteBuf, LevelPayload> CODEC = StreamCodec.composite(ByteBufCodecs.FLOAT, LevelPayload::level,
			LevelPayload::new);

	@Override
	public Type<LevelPayload> type() {
		return TYPE;
	}
}
