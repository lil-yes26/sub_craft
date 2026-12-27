package fr.sbcr.music;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import fr.sbcr.Subcraft;

/** Rappel régulier du temps réel écoulé d'une platine en lecture, pour corriger un premier message arrivé en retard. */
public record SyncPayload(BlockPos pos, int session, double elapsed) implements CustomPacketPayload {
	public static final Type<SyncPayload> TYPE = new Type<>(Subcraft.id("sync"));
	public static final StreamCodec<RegistryFriendlyByteBuf, SyncPayload> CODEC = StreamCodec.composite(
			BlockPos.STREAM_CODEC, SyncPayload::pos, ByteBufCodecs.INT, SyncPayload::session, ByteBufCodecs.DOUBLE, SyncPayload::elapsed,
			SyncPayload::new);

	@Override
	public Type<SyncPayload> type() {
		return TYPE;
	}
}
