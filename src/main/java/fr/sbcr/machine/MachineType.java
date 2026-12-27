package fr.sbcr.machine;

import java.util.Comparator;
import java.util.List;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;

/** Les machines : elles ne diffèrent que par leurs cases, leurs recettes et leur apparence. */
public enum MachineType {
	COIL_WINDER("coil_winder", "winding", 2, 1, false),
	/** Seconde sortie : le vinyle original, toujours rendu. */
	VINYL_PRESS("vinyl_press", "pressing", 3, 2, false),
	ASSEMBLER("assembler", "assembling", 9, 1, true);

	private final String block;
	private final String recipeName;
	private final int inputs;
	private final int outputs;
	private final boolean chosen;
	private RecipeType<MachineRecipe> recipes;
	private RecipeSerializer<MachineRecipe> serializer;

	MachineType(String block, String recipeName, int inputs, int outputs, boolean chosen) {
		this.block = block;
		this.recipeName = recipeName;
		this.inputs = inputs;
		this.outputs = outputs;
		this.chosen = chosen;
	}

	static void register() {
		for (MachineType machine : values()) {
			machine.recipes = Registry.register(BuiltInRegistries.RECIPE_TYPE, MachineRecipe.typeId(machine), new RecipeType<>() {
				@Override
				public String toString() {
					return machine.recipeName;
				}
			});
			machine.serializer = Registry.register(BuiltInRegistries.RECIPE_SERIALIZER, MachineRecipe.typeId(machine), new MachineRecipe.Serializer(machine));
		}
	}

	public String block() {
		return block;
	}

	public String recipeName() {
		return recipeName;
	}

	public int inputs() {
		return inputs;
	}

	public int outputs() {
		return outputs;
	}

	public int slots() {
		return inputs + outputs;
	}

	/** Vrai si le joueur choisit la recette. */
	public boolean isChosen() {
		return chosen;
	}

	public RecipeType<MachineRecipe> recipes() {
		return recipes;
	}

	public RecipeSerializer<MachineRecipe> serializer() {
		return serializer;
	}

	/** Recettes triées par identifiant : même ordre sur le serveur et chez les joueurs. */
	public List<RecipeHolder<MachineRecipe>> list(Level level) {
		return level.getRecipeManager().getAllRecipesFor(recipes).stream().sorted(Comparator.comparing(RecipeHolder::id)).toList();
	}
}
