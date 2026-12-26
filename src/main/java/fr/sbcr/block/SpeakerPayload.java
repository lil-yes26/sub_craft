package fr.sbcr.block;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import fr.sbcr.Subcraft;
import fr.sbcr.block.SpeakerPlacement.Pose;

/** Demande d'un joueur : tourner l'enceinte tenue, ou tourner, pousser, ouvrir une enceinte posée. */
public record SpeakerPayload(int action, BlockPos pos, Direction direction, int amount) implements CustomPacketPayload {
	public static final int HELD_ROLL = 0;
	public static final int ROLL = 1;
	public static final int PIVOT = 2;
	public static final int MOVE = 3;
	public static final int YAW = 4;

	private static final int MAX_YAW = 30;

	public static final Type<SpeakerPayload> TYPE = new Type<>(Subcraft.id("speaker"));
	public static final StreamCodec<RegistryFriendlyByteBuf, SpeakerPayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, SpeakerPayload::action, BlockPos.STREAM_CODEC, SpeakerPayload::pos,
			Direction.STREAM_CODEC, SpeakerPayload::direction, ByteBufCodecs.VAR_INT, SpeakerPayload::amount, SpeakerPayload::new);

	@Override
	public Type<SpeakerPayload> type() {
		return TYPE;
	}

	public static void init() {
		PayloadTypeRegistry.playC2S().register(TYPE, CODEC);
		ServerPlayNetworking.registerGlobalReceiver(TYPE, (payload, context) -> payload.handle(context.player()));
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> SpeakerItem.SERVER_ROLLS.remove(handler.player.getUUID()));
	}

	public void handle(ServerPlayer player) {
		if (action == HELD_ROLL) {
			SpeakerItem.SERVER_ROLLS.put(player.getUUID(), Mth.positiveModulo(amount, 4));
			return;
		}

		Level level = player.level();

		if (!player.mayBuild() || !player.canInteractWithBlock(pos, 1) || !level.mayInteract(player, pos)
				|| !(level.getBlockState(pos).getBlock() instanceof SpeakerBlock block)) {
			return;
		}

		BlockPos mainPos = block.mainPos(level.getBlockState(pos), pos);
		BlockState state = level.getBlockState(mainPos);

		if (!state.is(block) || !block.isMain(state)) {
			return;
		}

		Pose pose = SpeakerPlacement.current(level, mainPos, state);
		Pose wanted = switch (action) {
			case ROLL -> new Pose(block, pose.facing(), (pose.roll() + 1) % 4, pose.side(), pose.bottom(), pose.front(), pose.yaw());
			case PIVOT -> pivot(block, pose);
			case MOVE -> pose.move(direction, Mth.clamp(amount, 1, 4));
			case YAW -> new Pose(block, pose.facing(), pose.roll(), pose.side(), pose.bottom(), pose.front(),
					Mth.clamp(pose.yaw() + 5 * Integer.signum(amount), -MAX_YAW, MAX_YAW));
			default -> pose;
		};

		if (!SpeakerPlacement.move(level, mainPos, state, wanted)) {
			player.displayClientMessage(Component.translatable("message.subcraft.no_room"), true);
		} else if (action == ROLL || action == PIVOT) {
			level.playSound(null, mainPos, SoundEvents.WOOD_PLACE, SoundSource.BLOCKS, 0.7F, 0.7F);
		}
	}

	/** Quart de tour sur place : le centre de l'enceinte ne bouge pas. */
	private static Pose pivot(SpeakerBlock block, Pose pose) {
		double depth = pose.geometry().box().depth();
		double center = pose.front() + depth / 2;
		// Après un quart de tour horaire, la nouvelle droite est l'ancien arrière et le nouvel arrière l'ancienne gauche.
		return new Pose(block, pose.facing().getClockWise(), pose.roll(), center, pose.bottom(), -pose.side() - depth / 2, pose.yaw());
	}
}
