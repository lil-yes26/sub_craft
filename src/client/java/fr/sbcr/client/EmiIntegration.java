package fr.sbcr.client;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import dev.emi.emi.api.EmiEntrypoint;
import dev.emi.emi.api.EmiPlugin;
import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.recipe.BasicEmiRecipe;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.stack.Comparison;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.WidgetHolder;

import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;

import fr.sbcr.Subcraft;
import fr.sbcr.item.ModItems;
import fr.sbcr.machine.MachineRecipe;
import fr.sbcr.machine.MachineType;
import fr.sbcr.machine.StamperItem;
import fr.sbcr.music.Track;
import fr.sbcr.music.VinylItem;

/** Recettes des machines dans EMI. Chargé par EMI lui-même : sans lui, cette classe n'est jamais lue. */
@EmiEntrypoint
public class EmiIntegration implements EmiPlugin {
	@Override
	public void register(EmiRegistry registry) {
		Comparison track = Comparison.compareData(stack -> List.of(String.valueOf(stack.get(ModItems.TRACK)), stack.get(ModItems.PIRATE) != null));
		registry.setDefaultComparison(ModItems.VINYL, track);
		registry.setDefaultComparison(ModItems.VINYL_STAMPER, track);
		Map<MachineType, EmiRecipeCategory> categories = new EnumMap<>(MachineType.class);

		for (MachineType machine : MachineType.values()) {
			EmiStack icon = EmiStack.of(BuiltInRegistries.ITEM.get(Subcraft.id(machine.block())));
			EmiRecipeCategory category = new EmiRecipeCategory(Subcraft.id(machine.recipeName()), icon);
			categories.put(machine, category);
			registry.addCategory(category);
			registry.addWorkstation(category, icon);

			for (RecipeHolder<MachineRecipe> recipe : registry.getRecipeManager().getAllRecipesFor(machine.recipes())) {
				if (recipe.value().track() == MachineRecipe.TrackAction.NONE) {
					List<EmiIngredient> inputs = needs(recipe.value());
					registry.addRecipe(new Page(category, recipe.id(), recipe.value(), inputs, List.of(), List.of(EmiStack.of(recipe.value().result()))));
				} else {
					addTracks(registry, category, recipe);
				}
			}
		}
	}

	private static List<EmiIngredient> needs(MachineRecipe recipe) {
		return new ArrayList<>(recipe.ingredients().stream().map(need -> EmiIngredient.of(need.ingredient(), need.count())).toList());
	}

	/** Une page par morceau de la banque. */
	private static void addTracks(EmiRegistry registry, EmiRecipeCategory category, RecipeHolder<MachineRecipe> recipe) {
		boolean stamper = recipe.value().track() == MachineRecipe.TrackAction.STAMPER;
		Minecraft.getInstance().level.registryAccess().registry(Track.REGISTRY).ifPresent(tracks -> tracks.entrySet().forEach(entry -> {
			ResourceLocation id = entry.getKey().location();
			ItemStack source = stamper ? VinylItem.of(id) : StamperItem.of(id);
			List<EmiIngredient> inputs = new ArrayList<>();
			recipe.value().ingredients().forEach(need -> inputs.add(need.ingredient().test(source) ? EmiStack.of(source)
					: EmiIngredient.of(need.ingredient(), need.count())));
			int crystals = stamper ? MachineRecipe.crystals(entry.getValue()) : 0;

			if (crystals > 0) {
				inputs.add(EmiStack.of(ModItems.RESONANCE_CRYSTAL, crystals));
			}

			List<EmiStack> outputs = stamper ? List.of(EmiStack.of(StamperItem.of(id)), EmiStack.of(source)) : List.of(EmiStack.of(VinylItem.copyOf(id)));
			ResourceLocation page = ResourceLocation.fromNamespaceAndPath(recipe.id().getNamespace(),
					"/" + recipe.id().getPath() + "/" + id.getNamespace() + "/" + id.getPath());
			registry.addRecipe(new Page(category, page, recipe.value(), inputs, List.of(EmiStack.of(source)), outputs));
		}));
	}

	private static final class Page extends BasicEmiRecipe {
		private final MachineRecipe recipe;
		private final List<EmiIngredient> shown;

		private Page(EmiRecipeCategory category, ResourceLocation id, MachineRecipe recipe, List<EmiIngredient> shown, List<EmiIngredient> kept,
				List<EmiStack> outputs) {
			super(category, id, 126, Math.max(1, (shown.size() + 2) / 3) * 18 + 14);
			this.recipe = recipe;
			this.shown = shown;
			// La matrice et l'original ne sont pas consommés : EMI les compte à part.
			this.inputs = shown.stream().filter(input -> kept.stream().noneMatch(one -> EmiIngredient.areEqual(one, input))).toList();
			this.catalysts = kept;
			this.outputs = outputs;
		}

		@Override
		public void addWidgets(WidgetHolder widgets) {
			int rows = (shown.size() + 2) / 3;

			for (int i = 0; i < shown.size(); i++) {
				widgets.addSlot(shown.get(i), i % 3 * 18, i / 3 * 18);
			}

			int middle = rows * 9 - 9;
			widgets.addFillingArrow(59, middle, recipe.duration() * 50);

			for (int i = 0; i < outputs.size(); i++) {
				widgets.addSlot(outputs.get(i), 88 + i * 18, middle).recipeContext(this);
			}

			widgets.addText(Component.translatable("gui.subcraft.emi.cost", recipe.duration() / 20, recipe.energy()), 0, height - 10, 0xFF9A9288, false);
		}
	}
}
