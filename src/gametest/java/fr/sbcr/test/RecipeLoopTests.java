package fr.sbcr.test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.fabric.api.registry.FuelRegistry;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;

import fr.sbcr.item.ModItems;
import fr.sbcr.machine.MachineRecipe;
import fr.sbcr.machine.MachineType;

/** Aucune suite de recettes ne doit rendre plus que ce qu'elle a coûté. */
public class RecipeLoopTests implements FabricGameTest {
	/** Une recette, vue comme « des objets donnent un objet ». */
	private record Step(String id, List<List<Item>> inputs, List<Integer> counts, Item output, int made) {
	}

	private static List<Step> steps(GameTestHelper test) {
		List<Step> steps = new ArrayList<>();

		for (RecipeHolder<?> holder : test.getLevel().getRecipeManager().getRecipes()) {
			List<List<Item>> inputs = new ArrayList<>();
			List<Integer> counts = new ArrayList<>();
			ItemStack result;

			if (holder.value() instanceof MachineRecipe recipe) {
				recipe.ingredients().forEach(need -> {
					inputs.add(items(need.ingredient()));
					counts.add(need.count());
				});
				result = switch (recipe.track()) {
					case NONE -> recipe.result();
					case STAMPER -> new ItemStack(ModItems.VINYL_STAMPER);
					case COPY -> new ItemStack(ModItems.VINYL);
				};
			} else {
				for (Ingredient ingredient : holder.value().getIngredients()) {
					if (!ingredient.isEmpty()) {
						inputs.add(items(ingredient));
						counts.add(1);
					}
				}

				result = holder.value().getResultItem(test.getLevel().registryAccess());
			}

			if (!result.isEmpty() && !inputs.isEmpty()) {
				steps.add(new Step(holder.id().toString(), inputs, counts, result.getItem(), result.getCount()));
			}
		}

		return steps;
	}

	private static List<Item> items(Ingredient ingredient) {
		return Arrays.stream(ingredient.getItems()).map(ItemStack::getItem).toList();
	}

	private static boolean ours(Item item) {
		return BuiltInRegistries.ITEM.getKey(item).getNamespace().equals("subcraft");
	}

	/** Nos objets ne redeviennent jamais des objets du jeu, et aucun ne sert, même de loin, à se fabriquer lui-même. */
	@GameTest(template = EMPTY_STRUCTURE)
	public void noLoop(GameTestHelper test) {
		Map<Item, Set<Item>> madeFrom = new HashMap<>();

		for (Step step : steps(test)) {
			for (List<Item> choices : step.inputs) {
				for (Item input : choices) {
					if (ours(input)) {
						test.assertTrue(ours(step.output), step.id + " rend un objet du jeu à partir de " + input);

						// La copie sort d'une matrice tirée d'un vinyle : une copie ne fait pas de matrice, voir MachineTests.
						if (!step.id.equals("subcraft:pressing/stamper")) {
							madeFrom.computeIfAbsent(step.output, item -> new HashSet<>()).add(input);
						}
					}
				}
			}
		}

		for (Item item : madeFrom.keySet()) {
			Set<Item> all = new HashSet<>();
			List<Item> next = new ArrayList<>(madeFrom.get(item));

			while (!next.isEmpty()) {
				Item from = next.remove(next.size() - 1);

				if (all.add(from)) {
					next.addAll(madeFrom.getOrDefault(from, Set.of()));
				}
			}

			test.assertFalse(all.contains(item), "boucle de fabrication sur " + item);
		}

		test.assertTrue(madeFrom.size() > 15, "recettes non chargées");
		test.succeed();
	}

	/** Un produit ne brûle jamais plus longtemps que ses ingrédients. Seul le bidon gagne un peu, au prix de 2 fers perdus. */
	@GameTest(template = EMPTY_STRUCTURE)
	public void noFreeFuel(GameTestHelper test) {
		for (Step step : steps(test)) {
			Integer fuel = FuelRegistry.INSTANCE.get(step.output);

			if (!ours(step.output) || fuel == null || fuel == 0) {
				continue;
			}

			int cost = 0;

			for (int i = 0; i < step.inputs.size(); i++) {
				cost += step.counts.get(i) * step.inputs.get(i).stream().mapToInt(item -> {
					Integer value = FuelRegistry.INSTANCE.get(item);
					return value == null ? 0 : value;
				}).min().orElse(0);
			}

			if (step.output == ModItems.FUEL_CAN) {
				boolean iron = step.inputs.stream().anyMatch(choices -> choices.contains(Items.IRON_INGOT));
				test.assertTrue(iron && !step.output.hasCraftingRemainingItem() && fuel <= cost * 1.3, "bidon trop rentable");
				continue;
			}

			test.assertTrue(fuel * step.made <= cost, step.id + " crée du combustible : " + fuel * step.made + " pour " + cost);
		}

		test.succeed();
	}

	/** À la machine : jamais plus cher qu'à la main, au moins 1 de chaque, et environ 25 % de moins à l'assembleuse. */
	@GameTest(template = EMPTY_STRUCTURE)
	public void machineCosts(GameTestHelper test) {
		int compared = 0;

		for (RecipeHolder<MachineRecipe> holder : test.getLevel().getRecipeManager().getAllRecipesFor(MachineType.ASSEMBLER.recipes())) {
			MachineRecipe machine = holder.value();
			Step hand = steps(test).stream().filter(step -> step.output == machine.result().getItem() && !step.id.contains("assembling/")).findFirst().orElseThrow();
			int total = 0;
			int used = 0;

			for (MachineRecipe.Need need : machine.ingredients()) {
				int byHand = 0;

				for (int i = 0; i < hand.inputs.size(); i++) {
					if (hand.inputs.get(i).equals(items(need.ingredient()))) {
						byHand += hand.counts.get(i);
					}
				}

				test.assertTrue(need.count() >= 1 && need.count() <= byHand, holder.id() + " : " + need.count() + " au lieu de " + byHand);
				total += byHand;
				used += need.count();
			}

			test.assertTrue(total == hand.counts.stream().mapToInt(Integer::intValue).sum(), holder.id() + " oublie un ingrédient");
			double saved = 1 - used / (double) total;
			test.assertTrue(saved >= 0.15 && saved <= 0.30, holder.id() + " économise " + saved);
			compared++;
		}

		test.assertValueEqual(compared, 10, "recettes de l'assembleuse");
		test.succeed();
	}
}
