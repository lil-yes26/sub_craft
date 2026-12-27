package fr.sbcr.machine;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.function.BiPredicate;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.HolderLookup;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;

import fr.sbcr.Subcraft;
import fr.sbcr.item.ModItems;
import fr.sbcr.music.SoundConfig;
import fr.sbcr.music.Track;
import fr.sbcr.music.VinylItem;

/**
 * Recette d'une machine, en JSON dans data/&lt;espace&gt;/recipe. Chaque ingrédient occupe sa propre case, dans n'importe quel ordre.
 *
 * @param machine donne le type de recette
 * @param result vide pour les recettes de morceau
 * @param duration en ticks
 * @param energy par tick
 * @param track recette qui suit le morceau d'un vinyle
 */
public record MachineRecipe(MachineType machine, List<Need> ingredients, ItemStack result, int duration, long energy, TrackAction track)
		implements Recipe<MachineInput> {
	/** Ingrédient et nombre d'objets pris à chaque fabrication. */
	public record Need(Ingredient ingredient, int count) {
		static final Codec<Need> CODEC = RecordCodecBuilder.create(instance -> instance.group(
				Ingredient.CODEC_NONEMPTY.fieldOf("ingredient").forGetter(Need::ingredient),
				Codec.intRange(1, 64).optionalFieldOf("count", 1).forGetter(Need::count)).apply(instance, Need::new));
		static final StreamCodec<RegistryFriendlyByteBuf, Need> STREAM_CODEC = StreamCodec.composite(Ingredient.CONTENTS_STREAM_CODEC, Need::ingredient,
				ByteBufCodecs.VAR_INT, Need::count, Need::new);
	}

	/** STAMPER : le vinyle original donne une matrice et ressort. COPY : la matrice s'use et donne une copie pirate. */
	public enum TrackAction implements StringRepresentable {
		NONE("none"), STAMPER("stamper"), COPY("copy");

		static final Codec<TrackAction> CODEC = StringRepresentable.fromEnum(TrackAction::values);
		private final String name;

		TrackAction(String name) {
			this.name = name;
		}

		@Override
		public String getSerializedName() {
			return name;
		}
	}

	/**
	 * Fabrication possible avec le contenu actuel.
	 *
	 * @param inputs cases d'entrée une fois les ingrédients pris
	 * @param outputs résultat, puis objet rendu ; un par case de sortie
	 */
	public record Craft(List<ItemStack> inputs, List<ItemStack> outputs) {
	}

	// ---- ingrédients et cases ----

	private boolean accepts(Need need, ItemStack stack) {
		if (!need.ingredient.test(stack)) {
			return false;
		}

		if (track == TrackAction.STAMPER && stack.is(ModItems.VINYL)) {
			return VinylItem.isOriginal(stack);
		}

		return track != TrackAction.COPY || !stack.is(ModItems.VINYL_STAMPER) || StamperItem.isUsable(stack);
	}

	/** Cristaux de résonance demandés par la rareté du vinyle. */
	public static int crystals(Track track) {
		MachineConfig config = SoundConfig.get().machines;
		return switch (track.rarity()) {
			case COMMON -> 0;
			case RARE -> config.cristaux_rare;
			case LEGENDARY -> config.cristaux_legendaire;
		};
	}

	private List<Need> needs(int crystals) {
		if (track != TrackAction.STAMPER || crystals <= 0) {
			return ingredients;
		}

		List<Need> needs = new ArrayList<>(ingredients);
		needs.add(new Need(Ingredient.of(ModItems.RESONANCE_CRYSTAL), crystals));
		return needs;
	}

	/** Vrai si chaque objet présent peut servir, sans regarder les quantités : c'est la règle d'entrée des machines. */
	public boolean fits(List<ItemStack> stacks) {
		List<Need> needs = needs(1);
		List<ItemStack> present = stacks.stream().filter(stack -> !stack.isEmpty()).toList();
		return assign(present.size(), needs.size(), (stack, need) -> accepts(needs.get(need), present.get(stack))) != null;
	}

	/** Premier ingrédient absent ou en quantité insuffisante, pour le message de l'interface. */
	public Optional<Need> missing(List<ItemStack> stacks) {
		int crystals = track != TrackAction.STAMPER ? 0
				: stacks.stream().flatMap(stack -> VinylItem.track(stack).stream()).mapToInt(MachineRecipe::crystals).max().orElse(0);
		return needs(crystals).stream().filter(need -> stacks.stream().noneMatch(stack -> accepts(need, stack) && stack.getCount() >= need.count)).findFirst();
	}

	/** Associe à chaque élément une place différente, ou rend null. */
	private static int[] assign(int count, int places, BiPredicate<Integer, Integer> allowed) {
		int[] chosen = new int[count];
		Arrays.fill(chosen, -1);
		return count <= places && assign(0, chosen, new boolean[places], allowed) ? chosen : null;
	}

	private static boolean assign(int index, int[] chosen, boolean[] taken, BiPredicate<Integer, Integer> allowed) {
		if (index == chosen.length) {
			return true;
		}

		for (int place = 0; place < taken.length; place++) {
			if (!taken[place] && allowed.test(index, place)) {
				taken[place] = true;
				chosen[index] = place;

				if (assign(index + 1, chosen, taken, allowed)) {
					return true;
				}

				taken[place] = false;
			}
		}

		return false;
	}

	/** Fabrication complète, ou vide s'il manque quelque chose. Ne modifie pas les objets reçus. */
	public Optional<Craft> craft(List<ItemStack> stacks) {
		ItemStack source = ItemStack.EMPTY;

		if (track != TrackAction.NONE) {
			source = stacks.stream().filter(stack -> track == TrackAction.STAMPER ? stack.is(ModItems.VINYL) && VinylItem.isOriginal(stack)
					: stack.is(ModItems.VINYL_STAMPER) && StamperItem.isUsable(stack)).findFirst().orElse(ItemStack.EMPTY);

			if (source.isEmpty()) {
				return Optional.empty();
			}
		}

		List<Need> needs = needs(track == TrackAction.STAMPER ? VinylItem.track(source).map(MachineRecipe::crystals).orElse(0) : 0);
		int[] slots = assign(needs.size(), stacks.size(), (need, slot) -> !stacks.get(slot).isEmpty()
				&& stacks.get(slot).getCount() >= needs.get(need).count && accepts(needs.get(need), stacks.get(slot)));

		if (slots == null) {
			return Optional.empty();
		}

		List<ItemStack> inputs = new ArrayList<>(stacks.stream().map(ItemStack::copy).toList());
		List<ItemStack> outputs = new ArrayList<>();
		outputs.add(switch (track) {
			case NONE -> result.copy();
			case STAMPER -> StamperItem.of(source.get(ModItems.TRACK));
			case COPY -> VinylItem.copyOf(source.get(ModItems.TRACK));
		});

		for (int i = 0; i < slots.length; i++) {
			ItemStack stack = inputs.get(slots[i]);

			if (track == TrackAction.COPY && stack.is(ModItems.VINYL_STAMPER)) {
				inputs.set(slots[i], StamperItem.worn(stack));
				continue;
			}

			ItemStack taken = stack.split(needs.get(i).count);
			ItemStack empty = taken.getRecipeRemainder();

			if (track == TrackAction.STAMPER && taken.is(ModItems.VINYL)) {
				outputs.add(taken);
			} else if (!empty.isEmpty()) {
				outputs.add(empty.copyWithCount(taken.getCount()));
			}
		}

		return Optional.of(new Craft(inputs, outputs));
	}

	// ---- recette du jeu ----

	@Override
	public boolean matches(MachineInput input, Level level) {
		return craft(input.stacks()).isPresent();
	}

	@Override
	public ItemStack assemble(MachineInput input, HolderLookup.Provider registries) {
		return craft(input.stacks()).map(craft -> craft.outputs().get(0)).orElse(ItemStack.EMPTY);
	}

	@Override
	public boolean canCraftInDimensions(int width, int height) {
		return true;
	}

	@Override
	public ItemStack getResultItem(HolderLookup.Provider registries) {
		return result;
	}

	/** Hors du livre de recettes, qui ne connaît que celles du jeu. */
	@Override
	public boolean isSpecial() {
		return true;
	}

	@Override
	public RecipeSerializer<?> getSerializer() {
		return machine.serializer();
	}

	@Override
	public RecipeType<?> getType() {
		return machine.recipes();
	}

	/** Un seul format pour les trois machines ; le type de la recette dit laquelle. */
	public static final class Serializer implements RecipeSerializer<MachineRecipe> {
		private final MapCodec<MachineRecipe> codec;
		private final StreamCodec<RegistryFriendlyByteBuf, MachineRecipe> streamCodec;

		Serializer(MachineType machine) {
			codec = RecordCodecBuilder.<MachineRecipe>mapCodec(instance -> instance.group(
					Need.CODEC.listOf(1, machine.inputs()).fieldOf("ingredients").forGetter(MachineRecipe::ingredients),
					ItemStack.STRICT_CODEC.optionalFieldOf("result", ItemStack.EMPTY).forGetter(MachineRecipe::result),
					ExtraCodecs.POSITIVE_INT.fieldOf("duration").forGetter(MachineRecipe::duration),
					Codec.LONG.validate(energy -> energy >= 0 ? DataResult.success(energy) : DataResult.error(() -> "énergie négative")).fieldOf("energy")
							.forGetter(MachineRecipe::energy),
					TrackAction.CODEC.optionalFieldOf("track", TrackAction.NONE).forGetter(MachineRecipe::track))
					.apply(instance, (ingredients, result, duration, energy, track) -> new MachineRecipe(machine, ingredients, result, duration, energy, track)))
					.validate(recipe -> recipe.result.isEmpty() == (recipe.track == TrackAction.NONE)
							? DataResult.error(() -> "il faut soit un résultat, soit une action sur un morceau") : DataResult.success(recipe));
			streamCodec = StreamCodec.composite(Need.STREAM_CODEC.apply(ByteBufCodecs.list()), MachineRecipe::ingredients,
					ItemStack.OPTIONAL_STREAM_CODEC, MachineRecipe::result, ByteBufCodecs.VAR_INT, MachineRecipe::duration, ByteBufCodecs.VAR_LONG,
					MachineRecipe::energy, ByteBufCodecs.VAR_INT.map(index -> TrackAction.values()[index], TrackAction::ordinal), MachineRecipe::track,
					(ingredients, result, duration, energy, track) -> new MachineRecipe(machine, ingredients, result, duration, energy, track));
		}

		@Override
		public MapCodec<MachineRecipe> codec() {
			return codec;
		}

		@Override
		public StreamCodec<RegistryFriendlyByteBuf, MachineRecipe> streamCodec() {
			return streamCodec;
		}
	}

	/** Nom du type de recette, comme dans les fichiers JSON. */
	static ResourceLocation typeId(MachineType machine) {
		return Subcraft.id(machine.recipeName());
	}
}
