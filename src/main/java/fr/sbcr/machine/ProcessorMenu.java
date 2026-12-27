package fr.sbcr.machine;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;

/** Interface des trois machines. Les faces, la sortie automatique et la recette arrivent avec la block entity. */
public class ProcessorMenu extends AbstractContainerMenu {
	/** Part sur 1000. */
	public static final int PROGRESS = 0;
	public static final int ENERGY = 1;
	public static final int STATUS = 2;
	public static final int CONSUMPTION = 3;
	static final int DATA = 4;

	public static final int AUTO = 0;
	/** Puis une face par bouton. */
	public static final int FACE_NEXT = 10;
	public static final int FACE_BACK = 20;
	public static final int RECIPES = 100;

	public static final int INVENTORY_X = 35;
	public static final int INVENTORY_Y = 114;

	/** Données envoyées à l'ouverture. */
	public record Opening(BlockPos pos, MachineType machine) {
		static final StreamCodec<RegistryFriendlyByteBuf, Opening> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, Opening::pos,
				ByteBufCodecs.VAR_INT.map(index -> MachineType.values()[index], MachineType::ordinal), Opening::machine, Opening::new);
	}

	private final Inventory inventory;
	private final Opening opening;
	private final Container container;
	private final ContainerData data;

	public ProcessorMenu(int id, Inventory inventory, Opening opening) {
		this(id, inventory, opening, new SimpleContainer(opening.machine.slots()), new SimpleContainerData(DATA));
	}

	ProcessorMenu(int id, Inventory inventory, Opening opening, Container container, ContainerData data) {
		super(ModMachines.PROCESSOR_MENU, id);
		this.inventory = inventory;
		this.opening = opening;
		this.container = container;
		this.data = data;
		MachineType machine = opening.machine;

		for (int i = 0; i < machine.inputs(); i++) {
			boolean grid = machine.inputs() > 3;
			addSlot(new InputSlot(i, grid ? 60 + i % 3 * 18 : 78, grid ? 26 + i / 3 * 18 : 44 - (machine.inputs() - 1) * 9 + i * 18));
		}

		for (int i = 0; i < machine.outputs(); i++) {
			addSlot(new Slot(container, machine.inputs() + i, 152, 44 - (machine.outputs() - 1) * 11 + i * 22) {
				@Override
				public boolean mayPlace(ItemStack stack) {
					return false;
				}
			});
		}

		for (int row = 0; row < 3; row++) {
			for (int column = 0; column < 9; column++) {
				addSlot(new Slot(inventory, column + row * 9 + 9, INVENTORY_X + column * 18, INVENTORY_Y + row * 18));
			}
		}

		for (int column = 0; column < 9; column++) {
			addSlot(new Slot(inventory, column, INVENTORY_X + column * 18, INVENTORY_Y + 58));
		}

		addDataSlots(data);
	}

	private final class InputSlot extends Slot {
		private InputSlot(int index, int x, int y) {
			super(ProcessorMenu.this.container, index, x, y);
		}

		@Override
		public boolean mayPlace(ItemStack stack) {
			ProcessorBlockEntity processor = processor();
			return processor != null && ProcessorBlockEntity.accepts(
					ProcessorBlockEntity.candidates(inventory.player.level(), opening.machine, processor.getSelected()), opening.machine.inputs(), container,
					getContainerSlot(), stack);
		}
	}

	public MachineType machine() {
		return opening.machine;
	}

	public int get(int index) {
		return data.get(index);
	}

	/** Machine ouverte, ou null si elle n'existe plus. */
	public ProcessorBlockEntity processor() {
		return inventory.player.level().getBlockEntity(opening.pos) instanceof ProcessorBlockEntity processor && processor.machine() == opening.machine
				? processor : null;
	}

	public List<RecipeHolder<MachineRecipe>> recipes() {
		return opening.machine.isChosen() ? opening.machine.list(inventory.player.level()) : List.of();
	}

	@Override
	public boolean stillValid(Player player) {
		return container.stillValid(player);
	}

	/** Le jeu a déjà vérifié la distance et que ce menu est bien ouvert. */
	@Override
	public boolean clickMenuButton(Player player, int button) {
		ProcessorBlockEntity processor = processor();

		if (processor == null || player.level().isClientSide) {
			return false;
		}

		int faces = FaceMode.Side.ALL.length;

		if (button == AUTO) {
			processor.setAutoOutput(!processor.isAutoOutput());
		} else if (button >= FACE_NEXT && button < FACE_NEXT + faces) {
			FaceMode.Side side = FaceMode.Side.ALL[button - FACE_NEXT];
			processor.setMode(side, processor.mode(side).next(1));
		} else if (button >= FACE_BACK && button < FACE_BACK + faces) {
			FaceMode.Side side = FaceMode.Side.ALL[button - FACE_BACK];
			processor.setMode(side, processor.mode(side).next(-1));
		} else if (button >= RECIPES && button - RECIPES < recipes().size()) {
			processor.select(recipes().get(button - RECIPES).id(), player);
		} else {
			return false;
		}

		return true;
	}

	@Override
	public void clicked(int slot, int button, ClickType type, Player player) {
		super.clicked(slot, button, type, player);

		if (container instanceof ProcessorBlockEntity processor && (slot >= 0 && slot < opening.machine.inputs() || type == ClickType.QUICK_MOVE
				|| type == ClickType.QUICK_CRAFT)) {
			processor.markHandFed();
		}
	}

	@Override
	public ItemStack quickMoveStack(Player player, int index) {
		Slot slot = slots.get(index);
		ItemStack stack = slot.getItem();
		ItemStack before = stack.copy();
		int machine = opening.machine.slots();

		if (stack.isEmpty()
				|| !(index < machine ? moveItemStackTo(stack, machine, slots.size(), true) : moveItemStackTo(stack, 0, opening.machine.inputs(), false))) {
			return ItemStack.EMPTY;
		}

		slot.setByPlayer(stack.isEmpty() ? ItemStack.EMPTY : stack);
		slot.setChanged();
		return before;
	}
}
