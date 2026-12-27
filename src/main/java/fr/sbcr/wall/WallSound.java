package fr.sbcr.wall;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.LongArrayTag;

import fr.sbcr.energy.PowerStatus;
import fr.sbcr.music.Voice;

/**
 * Ce qu'un client doit savoir d'un mur pour le faire entendre et vibrer. Tout est calculé par le serveur.
 *
 * @param level niveau à un bloc, volume et voies coupées compris ; bassLevel est celui de la basse seule
 * @param status alimentation ; le mur ne joue que si status.canPlay()
 * @param gains volume de chaque voie, avant coupure ; ranges : portée en blocs
 * @param speakers cases principales des caissons, par voie
 */
public record WallSound(int id, float level, float bassLevel, Tier tier, PowerStatus status, float[] gains, float[] ranges, List<List<BlockPos>> speakers) {
	public List<BlockPos> speakers(Voice voice) {
		return speakers.get(voice.ordinal());
	}

	public CompoundTag save() {
		CompoundTag tag = new CompoundTag();
		tag.putInt("id", id);
		tag.putFloat("level", level);
		tag.putFloat("bass_level", bassLevel);
		tag.putByte("tier", (byte) tier.ordinal());
		tag.putByte("status", (byte) status.ordinal());

		for (Voice voice : Voice.ALL) {
			String name = voice.getSerializedName();
			tag.putFloat(name + "_gain", gains[voice.ordinal()]);
			tag.putFloat(name + "_range", ranges[voice.ordinal()]);
			tag.put(name, new LongArrayTag(speakers(voice).stream().mapToLong(BlockPos::asLong).toArray()));
		}

		return tag;
	}

	public static WallSound load(CompoundTag tag) {
		float[] gains = new float[3];
		float[] ranges = new float[3];
		List<List<BlockPos>> speakers = new ArrayList<>();

		for (Voice voice : Voice.ALL) {
			String name = voice.getSerializedName();
			gains[voice.ordinal()] = tag.getFloat(name + "_gain");
			ranges[voice.ordinal()] = tag.getFloat(name + "_range");
			List<BlockPos> positions = new ArrayList<>();

			for (long pos : tag.getLongArray(name)) {
				positions.add(BlockPos.of(pos));
			}

			speakers.add(List.copyOf(positions));
		}

		return new WallSound(tag.getInt("id"), tag.getFloat("level"), tag.getFloat("bass_level"), Tier.byOrdinal(tag.getByte("tier")),
				PowerStatus.byOrdinal(tag.getByte("status")), gains, ranges, List.copyOf(speakers));
	}
}
