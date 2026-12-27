package fr.sbcr.energy;

import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** Interface du groupe : une case de combustible et un bouton. */
public class GeneratorMenu extends AbstractContainerMenu {
	public static final int BURN_SECONDS = 0;
	/** Parts sur 1000. */
	public static final int BURN_SHARE = 1;
	public static final int ENERGY_SHARE = 2;
	public static final int PRODUCTION = 3;
	public static final int RUNNING = 4;
	static final int DATA = 5;

	private final ContainerData data;
	/** Null côté client. */
	private final GeneratorBlockEntity generator;

	public GeneratorMenu(int id, Inventory inventory) {
		this(id, inventory, new SimpleContainer(1), new SimpleContainerData(DATA), null);
	}

	GeneratorMenu(int id, Inventory inventory, Container fuel, ContainerData data, GeneratorBlockEntity generator) {
		super(ModEnergy.GENERATOR_MENU, id);
		this.data = data;
		this.generator = generator;
		addSlot(new Slot(fuel, 0, 26, 44) {
			@Override
			public boolean mayPlace(ItemStack stack) {
				return GeneratorBlockEntity.burnTime(stack) > 0;
			}
		});

		for (int row = 0; row < 3; row++) {
			for (int column = 0; column < 9; column++) {
				addSlot(new Slot(inventory, column + row * 9 + 9, 8 + column * 18, 92 + row * 18));
			}
		}

		for (int column = 0; column < 9; column++) {
			addSlot(new Slot(inventory, column, 8 + column * 18, 150));
		}

		addDataSlots(data);
	}

	public int get(int index) {
		return data.get(index);
	}

	@Override
	public boolean clickMenuButton(Player player, int button) {
		if (generator == null || button != 0) {
			return false;
		}

		generator.toggle();
		return true;
	}

	@Override
	public boolean stillValid(Player player) {
		return generator == null || Container.stillValidBlockEntity(generator, player);
	}

	@Override
	public ItemStack quickMoveStack(Player player, int index) {
		Slot slot = slots.get(index);
		ItemStack stack = slot.getItem();
		ItemStack before = stack.copy();

		if (stack.isEmpty() || !(index == 0 ? moveItemStackTo(stack, 1, slots.size(), true) : moveItemStackTo(stack, 0, 1, false))) {
			return ItemStack.EMPTY;
		}

		slot.setByPlayer(stack.isEmpty() ? ItemStack.EMPTY : stack);
		slot.setChanged();
		return before;
	}
}
