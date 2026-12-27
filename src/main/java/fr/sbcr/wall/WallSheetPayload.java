package fr.sbcr.wall;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;

import fr.sbcr.Subcraft;
import fr.sbcr.energy.PowerStatus;
import fr.sbcr.music.SoundConfig;
import fr.sbcr.music.Voice;

/**
 * Fiche d'un mur, demandée avec le sonomètre.
 *
 * @param status alimentation du mur
 * @param advice clé de traduction du conseil
 * @param speakers cases principales des caissons, par voie
 */
public record WallSheetPayload(float maximum, float now, float balance, Tier tier, PowerStatus status, Optional<BlockPos> turntable, String advice,
		List<List<BlockPos>> speakers) implements CustomPacketPayload {
	public static final Type<WallSheetPayload> TYPE = new Type<>(Subcraft.id("wall_sheet"));
	public static final StreamCodec<RegistryFriendlyByteBuf, WallSheetPayload> CODEC = StreamCodec.ofMember(WallSheetPayload::write, WallSheetPayload::read);

	static WallSheetPayload of(ServerLevel level, Wall wall) {
		List<List<BlockPos>> speakers = new ArrayList<>();

		for (Voice voice : Voice.ALL) {
			speakers.add(wall.speakers().stream().filter(speaker -> speaker.spec().voice() == voice).map(Wall.Speaker::pos).toList());
		}

		return new WallSheetPayload((float) wall.power().total(), (float) SoundSystem.currentLevel(level, wall), (float) wall.power().balance(), wall.tier(),
				SoundSystem.supply(level, wall).status(), wall.turntable(), advice(wall), speakers);
	}

	private static String advice(Wall wall) {
		WallPower power = wall.power();

		if (wall.full()) {
			return "advice.subcraft.full";
		}

		if (wall.turntable().isEmpty()) {
			return "advice.subcraft.turntable";
		}

		Voice lacking = power.lacking(SoundConfig.get().mur);

		if (lacking == null || power.balance() >= 90) {
			return "advice.subcraft.balanced";
		}

		return "advice.subcraft." + (power.count(lacking) == 0 ? "missing." : "more.") + lacking.getSerializedName();
	}

	private void write(RegistryFriendlyByteBuf buffer) {
		buffer.writeFloat(maximum);
		buffer.writeFloat(now);
		buffer.writeFloat(balance);
		buffer.writeEnum(tier);
		buffer.writeEnum(status);
		buffer.writeOptional(turntable, BlockPos.STREAM_CODEC);
		buffer.writeUtf(advice);
		speakers.forEach(list -> buffer.writeCollection(list, BlockPos.STREAM_CODEC));
	}

	private static WallSheetPayload read(RegistryFriendlyByteBuf buffer) {
		return new WallSheetPayload(buffer.readFloat(), buffer.readFloat(), buffer.readFloat(), buffer.readEnum(Tier.class),
				buffer.readEnum(PowerStatus.class), buffer.readOptional(BlockPos.STREAM_CODEC), buffer.readUtf(), List.of(buffer.readList(BlockPos.STREAM_CODEC),
						buffer.readList(BlockPos.STREAM_CODEC), buffer.readList(BlockPos.STREAM_CODEC)));
	}

	@Override
	public Type<WallSheetPayload> type() {
		return TYPE;
	}
}
