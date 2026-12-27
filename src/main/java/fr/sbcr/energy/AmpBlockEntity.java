package fr.sbcr.energy;

import java.util.Arrays;
import java.util.Optional;

import net.fabricmc.fabric.api.screenhandler.v1.ExtendedScreenHandlerFactory;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import fr.sbcr.music.SoundConfig;
import fr.sbcr.music.Voice;
import fr.sbcr.wall.Wall;

/** Ampli : réserve, gains et disjoncteur. {@link PowerManager} le relie à un mur et décide de tout le reste. */
public class AmpBlockEntity extends BlockEntity implements ExtendedScreenHandlerFactory<BlockPos> {
	private final AmpStorage storage;
	/** De 0 à 100, par voie. */
	private final int[] gains = {100, 100, 100};
	private boolean tripped;
	private int heat;
	private long placed = -1;
	private long cutUntil;

	/** Résumé du mur, pour l'interface et la façade. */
	private PowerStatus status = PowerStatus.NO_AMP;
	private int active;
	private int speakers;
	private Optional<BlockPos> turntable = Optional.empty();
	private final int[] numbers = new int[AmpMenu.DATA];
	private final ContainerData data = new ContainerData() {
		@Override
		public int get(int index) {
			return numbers[index];
		}

		@Override
		public void set(int index, int value) {
		}

		@Override
		public int getCount() {
			return numbers.length;
		}
	};

	public AmpBlockEntity(BlockPos pos, BlockState state) {
		super(ModEnergy.AMP_ENTITY, pos, state);
		storage = new AmpStorage(SoundConfig.get().energie.capacite_ampli, () -> level == null ? 0 : level.getGameTime(), this::changed);
	}

	private void changed() {
		if (level != null) {
			level.blockEntityChanged(worldPosition);
		}
	}

	private void send() {
		if (level != null) {
			level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
		}
	}

	public AmpStorage storage() {
		return storage;
	}

	/** Tick de la pose : le plus ancien ampli d'un mur donne ses réglages aux autres. */
	long getPlaced() {
		if (placed < 0 && level != null) {
			placed = level.getGameTime();
			changed();
		}

		return placed;
	}

	// ---- réglages ----

	public float getGain(Voice voice) {
		return gains[voice.ordinal()] / 100F;
	}

	void setGain(Voice voice, int percent) {
		int safe = Mth.clamp(percent, 0, 100);

		if (gains[voice.ordinal()] != safe) {
			gains[voice.ordinal()] = safe;
			changed();
			send();
		}
	}

	void copyGains(AmpBlockEntity other) {
		for (Voice voice : Voice.ALL) {
			setGain(voice, other.gains[voice.ordinal()]);
		}
	}

	public boolean isTripped() {
		return tripped;
	}

	void setTripped(boolean tripped) {
		if (this.tripped != tripped) {
			this.tripped = tripped;
			changed();
		}
	}

	int getHeat() {
		return heat;
	}

	void setHeat(int heat) {
		if (this.heat != heat) {
			this.heat = heat;
			changed();
		}
	}

	/** Bouton de l'interface. */
	void rearm() {
		if (level instanceof ServerLevel server && tripped) {
			PowerManager.of(server).rearm(this);
			server.playSound(null, worldPosition, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.7F, 0.8F);
		}
	}

	public boolean isCut(long time) {
		return cutUntil > time;
	}

	/** Met l'ampli hors service pendant ce nombre de ticks. */
	public void cut(int ticks) {
		if (level != null) {
			cutUntil = Math.max(cutUntil, level.getGameTime() + ticks);
			changed();
		}
	}

	// ---- état affiché ----

	/** Appelé à chaque tick ; n'envoie rien aux joueurs si rien n'a changé. */
	void show(Wall wall, WallSupply supply, double heatShare, int amps) {
		PowerStatus status = supply == null ? PowerStatus.NO_AMP : level != null && isCut(level.getGameTime()) ? PowerStatus.CUT : supply.status();
		int active = supply == null ? 0 : supply.active();
		int speakers = wall == null ? 0 : wall.speakers().size();
		Optional<BlockPos> turntable = wall == null ? Optional.empty() : wall.turntable();

		if (status != this.status || active != this.active || speakers != this.speakers || !turntable.equals(this.turntable)) {
			this.status = status;
			this.active = active;
			this.speakers = speakers;
			this.turntable = turntable;
			send();
		}

		numbers[AmpMenu.DEMAND] = supply == null ? 0 : (int) Math.min(32_000, Math.round(supply.demand() * 10));
		numbers[AmpMenu.CAPACITY] = supply == null ? 0 : (int) Math.min(32_000, supply.capacity());
		numbers[AmpMenu.ENERGY] = (int) (1000 * storage.getAmount() / storage.getCapacity());
		numbers[AmpMenu.HEAT] = (int) Math.round(heatShare * 1000);
		numbers[AmpMenu.AMPS] = amps;
	}

	/** NO_AMP veut dire ici : aucun mur à portée. */
	public PowerStatus getStatus() {
		return status;
	}

	public boolean hasWall() {
		return speakers > 0;
	}

	public int getSpeakers() {
		return speakers;
	}

	public boolean isActive(Voice voice) {
		return (active & voice.bit()) != 0;
	}

	public Optional<BlockPos> getTurntable() {
		return turntable;
	}

	// ---- données ----

	@Override
	protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
		super.saveAdditional(tag, registries);
		tag.putLong("energy", storage.getAmount());
		tag.putIntArray("gains", gains);
		tag.putBoolean("tripped", tripped);
		tag.putInt("heat", heat);
		tag.putLong("placed", placed);
		tag.putLong("cut_until", cutUntil);
	}

	@Override
	protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
		super.loadAdditional(tag, registries);
		storage.setAmount(tag.getLong("energy"));
		int[] saved = tag.getIntArray("gains");

		for (int i = 0; i < gains.length && saved.length == gains.length; i++) {
			gains[i] = Mth.clamp(saved[i], 0, 100);
		}

		tripped = tag.getBoolean("tripped");
		heat = Math.max(0, tag.getInt("heat"));
		placed = tag.contains("placed") ? tag.getLong("placed") : -1;
		cutUntil = tag.getLong("cut_until");

		if (tag.contains("status")) {
			status = PowerStatus.byOrdinal(tag.getByte("status"));
			active = tag.getByte("active");
			speakers = tag.getInt("speakers");
			turntable = tag.contains("turntable") ? Optional.of(BlockPos.of(tag.getLong("turntable"))) : Optional.empty();
		}
	}

	@Override
	public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
		CompoundTag tag = saveCustomOnly(registries);
		tag.putByte("status", (byte) status.ordinal());
		tag.putByte("active", (byte) active);
		tag.putInt("speakers", speakers);
		turntable.ifPresent(pos -> tag.putLong("turntable", pos.asLong()));
		return tag;
	}

	@Override
	public Packet<ClientGamePacketListener> getUpdatePacket() {
		return ClientboundBlockEntityDataPacket.create(this);
	}

	// ---- interface ----

	@Override
	public Component getDisplayName() {
		return getBlockState().getBlock().getName();
	}

	@Override
	public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
		return new AmpMenu(id, inventory, worldPosition, data);
	}

	@Override
	public BlockPos getScreenOpeningData(ServerPlayer player) {
		return worldPosition;
	}

	/** Pour les essais. */
	@Override
	public String toString() {
		return status + " gains=" + Arrays.toString(gains) + " reserve=" + storage.getAmount() + " " + Arrays.toString(numbers);
	}
}
