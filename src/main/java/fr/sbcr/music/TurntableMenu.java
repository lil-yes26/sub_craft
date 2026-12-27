package fr.sbcr.music;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;

import fr.sbcr.wall.SoundSystem;

/**
 * Interface de la platine, sans case. Les boutons passent par le paquet du jeu : avant clickMenuButton, il vérifie déjà que ce
 * menu est ouvert et que stillValid est vrai, donc que la platine existe et que le joueur est assez près.
 */
public class TurntableMenu extends AbstractContainerMenu {
	public static final int PLAY = 0;
	/** Puis une voie par bouton, dans l'ordre de Voice. */
	public static final int VOICES = 1;
	/** Puis un bouton par cran de volume. */
	public static final int VOLUME = 100;
	public static final int VOLUME_STEPS = 20;

	private final Inventory inventory;
	private final BlockPos pos;

	public TurntableMenu(int id, Inventory inventory, BlockPos pos) {
		super(ModMusic.TURNTABLE_MENU, id);
		this.inventory = inventory;
		this.pos = pos;
	}

	/** Platine ouverte, ou null si elle n'existe plus. */
	public TurntableBlockEntity turntable() {
		return inventory.player.level().getBlockEntity(pos) instanceof TurntableBlockEntity turntable ? turntable : null;
	}

	@Override
	public boolean stillValid(Player player) {
		TurntableBlockEntity turntable = turntable();
		return turntable != null && Container.stillValidBlockEntity(turntable, player);
	}

	@Override
	public boolean clickMenuButton(Player player, int button) {
		TurntableBlockEntity turntable = turntable();

		if (turntable == null || player.level().isClientSide) {
			return false;
		}

		if (button == PLAY) {
			if (!turntable.toggle()) {
				player.displayClientMessage(Component.translatable(turntable.getVinyl().isEmpty() ? "message.subcraft.no_vinyl"
						: "message.subcraft.scratched"), true);
			} else if (turntable.isPlaying() && player.level() instanceof ServerLevel level) {
				// Un mur qui se tait dit pourquoi.
				SoundSystem.walls(level, turntable.getBlockPos()).stream().map(wall -> SoundSystem.supply(level, wall).status())
						.filter(status -> !status.canPlay()).findFirst().ifPresent(status -> player.displayClientMessage(status.title(), true));
			}
		} else if (button >= VOICES && button < VOICES + Voice.ALL.length) {
			turntable.toggleMute(Voice.ALL[button - VOICES]);
		} else if (button >= VOLUME && button <= VOLUME + VOLUME_STEPS) {
			turntable.setVolume((button - VOLUME) / (float) VOLUME_STEPS);
		} else {
			return false;
		}

		return true;
	}

	@Override
	public ItemStack quickMoveStack(Player player, int slot) {
		return ItemStack.EMPTY;
	}
}
