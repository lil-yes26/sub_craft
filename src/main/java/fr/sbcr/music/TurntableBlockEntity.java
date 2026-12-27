package fr.sbcr.music;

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

import fr.sbcr.wall.Tier;
import fr.sbcr.wall.WallManager;
import fr.sbcr.wall.WallSound;

/** État d'une platine. Le serveur décide de tout, le client ne fait que recevoir et jouer. */
public class TurntableBlockEntity extends BlockEntity implements ExtendedScreenHandlerFactory<BlockPos> {
	private ItemStack vinyl = ItemStack.EMPTY;
	private boolean playing;
	private float volume = 0.8F;
	private int muted;
	/** Instant du début du morceau, sur MusicClock. */
	private double start;
	/** Change à chaque lancement : le client sait ainsi s'il doit repartir ou continuer. */
	private int session;
	/** Reçus du serveur, vides de son côté : il interroge {@link WallManager}. */
	private List<WallSound> walls = List.of();
	private float maximum;
	private float balance;
	private int tier;
	private float headphoneGain;
	private float headphoneRange;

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

	/** Voies coupées, un bit par voie. */
	public int getMuted() {
		return muted;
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

	/** Murs alimentés, côté client. */
	public List<WallSound> getWalls() {
		return walls;
	}

	/** Puissance maximale de tous les murs à un bloc, en dB, côté client. */
	public float getMaximum() {
		return maximum;
	}

	/** Équilibre de tous les caissons, de 0 à 100, côté client. */
	public float getBalance() {
		return balance;
	}

	/** Palier de tous les murs réunis, à pleine puissance, côté client ; voir fr.sbcr.wall.Tier. */
	public int getTier() {
		return tier;
	}

	public float getHeadphoneGain() {
		return headphoneGain;
	}

	public float getHeadphoneRange() {
		return headphoneRange;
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

	private void changed() {
		setChanged();
		sendUpdate();
	}

	/** Renvoie l'état aux joueurs, murs compris, à la fin du tick. */
	public void sendUpdate() {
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
			headphoneGain = tag.getFloat("headphone_gain");
			headphoneRange = tag.getFloat("headphone_range");
			maximum = tag.getFloat("maximum");
			balance = tag.getFloat("balance");
			tier = tag.getInt("tier");
			walls = tag.getList("walls", Tag.TAG_COMPOUND).stream().map(wall -> WallSound.load((CompoundTag) wall)).toList();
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
		tag.putFloat("headphone_gain", volume * SoundConfig.get().volume_casque);
		tag.putFloat("headphone_range", SoundConfig.get().portee_casque);
		double maximum = WallManager.maximum(this);
		tag.putFloat("maximum", (float) maximum);
		tag.putInt("tier", Tier.of(maximum, SoundConfig.get().mur).ordinal());
		tag.putFloat("balance", (float) WallManager.balance(this));
		ListTag list = new ListTag();
		WallManager.sounds(this).forEach(wall -> list.add(wall.save()));
		tag.put("walls", list);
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
