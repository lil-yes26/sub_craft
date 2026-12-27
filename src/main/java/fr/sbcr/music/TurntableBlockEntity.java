package fr.sbcr.music;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;

import net.fabricmc.fabric.api.screenhandler.v1.ExtendedScreenHandlerFactory;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** État d'une platine. Le serveur décide de tout, le client ne fait que recevoir et jouer. */
public class TurntableBlockEntity extends BlockEntity implements ExtendedScreenHandlerFactory<BlockPos> {
	/** Caisson relié : sa voie et son centre. */
	public record Speaker(Voice voice, Vec3 center) {
	}

	private ItemStack vinyl = ItemStack.EMPTY;
	private boolean playing;
	private float volume = 0.8F;
	private int muted;
	/** Instant du début du morceau, sur MusicClock. */
	private double start;
	/** Change à chaque lancement : le client sait ainsi s'il doit repartir ou continuer. */
	private int session;
	private List<Speaker> speakers = List.of();
	private SoundConfig config = SoundConfig.get();

	public TurntableBlockEntity(BlockPos pos, BlockState state) {
		super(ModMusic.TURNTABLE_ENTITY, pos, state);
	}

	public ItemStack getVinyl() {
		return vinyl;
	}

	public Optional<Track> track() {
		return VinylItem.track(vinyl);
	}

	public boolean isPlaying() {
		return playing;
	}

	public float getVolume() {
		return volume;
	}

	public boolean isMuted(Voice voice) {
		return (muted & voice.bit()) != 0;
	}

	public int getSession() {
		return session;
	}

	public double getStart() {
		return start;
	}

	/** Secondes écoulées depuis le lancement ; à ramener dans la durée de la boucle. */
	public double elapsed() {
		return playing ? Math.max(0, MusicClock.now() - start) : 0;
	}

	public List<Speaker> getSpeakers() {
		return speakers;
	}

	/** Réglages du serveur. */
	public SoundConfig getConfig() {
		return config;
	}

	// ---- actions, côté serveur ----

	public void setVinyl(ItemStack stack) {
		vinyl = stack;
		playing = false;
		changed();
	}

	/** Faux si le vinyle est absent ou rayé. */
	public boolean toggle() {
		if (!playing && track().isEmpty()) {
			return false;
		}

		playing = !playing;

		if (playing) {
			start = MusicClock.now();
			session = ThreadLocalRandom.current().nextInt();
		}

		changed();
		return true;
	}

	public void setVolume(float volume) {
		this.volume = Mth.clamp(volume, 0, 1);
		changed();
	}

	public void toggleMute(Voice voice) {
		muted ^= voice.bit();
		changed();
	}

	void setSpeakers(List<Speaker> speakers) {
		if (!this.speakers.equals(speakers)) {
			this.speakers = List.copyOf(speakers);
			changed();
		}
	}

	private void changed() {
		setChanged();

		if (level != null) {
			level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
		}
	}

	// ---- réception, côté client ----

	/**
	 * Cale le début du morceau sur le temps écoulé reçu. Un message en retard donne un début trop tardif : pour une même lecture,
	 * on garde donc toujours le plus ancien.
	 */
	public void sync(int session, double elapsed) {
		double candidate = MusicClock.now() - elapsed;
		start = this.session == session ? Math.min(start, candidate) : candidate;
		this.session = session;
	}

	// ---- données ----

	@Override
	protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
		super.saveAdditional(tag, registries);

		if (!vinyl.isEmpty()) {
			tag.put("vinyl", vinyl.save(registries));
		}

		tag.putBoolean("playing", playing);
		tag.putFloat("volume", volume);
		tag.putInt("muted", muted);
		tag.putDouble("elapsed", elapsed());
	}

	@Override
	protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
		super.loadAdditional(tag, registries);
		vinyl = tag.contains("vinyl", Tag.TAG_COMPOUND) ? ItemStack.parseOptional(registries, tag.getCompound("vinyl")) : ItemStack.EMPTY;
		playing = tag.getBoolean("playing");
		volume = tag.contains("volume") ? Mth.clamp(tag.getFloat("volume"), 0, 1) : 0.8F;
		muted = tag.getInt("muted") & 7;

		if (tag.contains("session")) {
			sync(tag.getInt("session"), tag.getDouble("elapsed"));
			config = SoundConfig.load(tag.getCompound("config"));
			List<Speaker> received = new ArrayList<>();

			for (Tag entry : tag.getList("speakers", Tag.TAG_COMPOUND)) {
				CompoundTag speaker = (CompoundTag) entry;
				received.add(new Speaker(Voice.ALL[Mth.clamp(speaker.getByte("voice"), 0, 2)],
						new Vec3(speaker.getDouble("x"), speaker.getDouble("y"), speaker.getDouble("z"))));
			}

			speakers = List.copyOf(received);
		} else {
			// Lecture depuis le disque : le morceau reprend là où il en était.
			start = MusicClock.now() - tag.getDouble("elapsed");
			session = ThreadLocalRandom.current().nextInt();
		}
	}

	@Override
	public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
		CompoundTag tag = saveCustomOnly(registries);
		tag.putInt("session", session);
		tag.put("config", config.save());
		ListTag list = new ListTag();

		for (Speaker speaker : speakers) {
			CompoundTag entry = new CompoundTag();
			entry.putByte("voice", (byte) speaker.voice().ordinal());
			entry.putDouble("x", speaker.center().x);
			entry.putDouble("y", speaker.center().y);
			entry.putDouble("z", speaker.center().z);
			list.add(entry);
		}

		tag.put("speakers", list);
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
		return new TurntableMenu(id, inventory, worldPosition);
	}

	@Override
	public BlockPos getScreenOpeningData(ServerPlayer player) {
		return worldPosition;
	}
}
