package fr.sbcr.energy;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;

import fr.sbcr.music.Voice;

/** Interface de l'ampli, sans case. Comme pour la platine, le jeu a déjà vérifié la distance et que ce menu est ouvert. */
public class AmpMenu extends AbstractContainerMenu {
	/** Consommation voulue du mur, en dixièmes de E par tick. */
	public static final int DEMAND = 0;
	public static final int CAPACITY = 1;
	/** Parts sur 1000. */
	public static final int ENERGY = 2;
	public static final int HEAT = 3;
	public static final int AMPS = 4;
	static final int DATA = 5;

	public static final int REARM = 0;
	/** Puis 100 boutons par voie, un par cran. */
	public static final int GAIN = 100;
	public static final int GAIN_STEPS = 20;

	private final Inventory inventory;
	private final BlockPos pos;
	private final ContainerData data;

	public AmpMenu(int id, Inventory inventory, BlockPos pos) {
		this(id, inventory, pos, new SimpleContainerData(DATA));
	}

	AmpMenu(int id, Inventory inventory, BlockPos pos, ContainerData data) {
		super(ModEnergy.AMP_MENU, id);
		this.inventory = inventory;
		this.pos = pos;
		this.data = data;
		addDataSlots(data);
	}

	public int get(int index) {
		return data.get(index);
	}

	/** Ampli ouvert, ou null s'il n'existe plus. */
	public AmpBlockEntity amp() {
		return inventory.player.level().getBlockEntity(pos) instanceof AmpBlockEntity amp ? amp : null;
	}

	@Override
	public boolean stillValid(Player player) {
		AmpBlockEntity amp = amp();
		return amp != null && Container.stillValidBlockEntity(amp, player);
	}

	@Override
	public boolean clickMenuButton(Player player, int button) {
		AmpBlockEntity amp = amp();

		if (amp == null || !(player.level() instanceof ServerLevel level)) {
			return false;
		}

		int voice = button / 100 - 1;
		int step = button % 100;

		if (button == REARM) {
			amp.rearm();
		} else if (button >= GAIN && voice < Voice.ALL.length && step <= GAIN_STEPS) {
			PowerManager.of(level).setGain(amp, Voice.ALL[voice], step * 100 / GAIN_STEPS);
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
