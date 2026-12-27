package fr.sbcr.energy;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;

import fr.sbcr.Subcraft;

/** Fiche d'un réseau de câbles, demandée avec le sonomètre ; 0 câble quand la machine n'est branchée à rien. */
public record NetworkSheetPayload(float production, float consumption, long stored, long capacity, int cables, int producers, int consumers,
		int batteries) implements CustomPacketPayload {
	public static final Type<NetworkSheetPayload> TYPE = new Type<>(Subcraft.id("network_sheet"));
	public static final StreamCodec<RegistryFriendlyByteBuf, NetworkSheetPayload> CODEC = StreamCodec.ofMember(NetworkSheetPayload::write,
			NetworkSheetPayload::read);

	public static NetworkSheetPayload of(ServerLevel level, BlockPos pos) {
		PowerNetwork network = PowerManager.of(level).network(pos);

		if (network == null) {
			MachineStorage battery = level.getBlockEntity(pos) instanceof BatteryBlockEntity entity ? entity.storage() : null;
			return new NetworkSheetPayload(0, 0, battery == null ? 0 : battery.getAmount(), battery == null ? 0 : battery.getCapacity(), 0, 0, 0,
					battery == null ? 0 : 1);
		}

		PowerNetwork.Stats stats = network.stats();
		return new NetworkSheetPayload((float) stats.production(), (float) stats.consumption(), stats.stored(), stats.capacity(), network.cables().size(),
				stats.producers(), stats.consumers(), stats.batteries());
	}

	private void write(RegistryFriendlyByteBuf buffer) {
		buffer.writeFloat(production);
		buffer.writeFloat(consumption);
		buffer.writeVarLong(stored);
		buffer.writeVarLong(capacity);
		buffer.writeVarInt(cables);
		buffer.writeVarInt(producers);
		buffer.writeVarInt(consumers);
		buffer.writeVarInt(batteries);
	}

	private static NetworkSheetPayload read(RegistryFriendlyByteBuf buffer) {
		return new NetworkSheetPayload(buffer.readFloat(), buffer.readFloat(), buffer.readVarLong(), buffer.readVarLong(), buffer.readVarInt(),
				buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt());
	}

	@Override
	public Type<NetworkSheetPayload> type() {
		return TYPE;
	}
}
