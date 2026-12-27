package fr.sbcr.machine;

import java.util.List;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeInput;

/** Cases d'entrée d'une machine, vides comprises. */
public record MachineInput(List<ItemStack> stacks) implements RecipeInput {
	@Override
	public ItemStack getItem(int slot) {
		return stacks.get(slot);
	}

	@Override
	public int size() {
		return stacks.size();
	}
}
