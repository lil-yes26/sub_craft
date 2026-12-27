package fr.sbcr.music;

import java.util.List;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.functions.LootItemConditionalFunction;
import net.minecraft.world.level.storage.loot.functions.LootItemFunctionType;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;

import fr.sbcr.Subcraft;
import fr.sbcr.item.ModItems;

/**
 * Fonction de butin subcraft:random_vinyl : grave un morceau au hasard parmi ceux qui se trouvent dans place, ou ne donne rien
 * s'il n'y en a pas. Utilisable aussi dans une loot table JSON.
 */
public class RandomVinylFunction extends LootItemConditionalFunction {
	public static final MapCodec<RandomVinylFunction> CODEC = RecordCodecBuilder.mapCodec(instance -> commonFields(instance)
			.and(Codec.STRING.fieldOf("place").forGetter(function -> function.place)).apply(instance, RandomVinylFunction::new));
	public static final LootItemFunctionType<RandomVinylFunction> TYPE = Registry.register(BuiltInRegistries.LOOT_FUNCTION_TYPE,
			Subcraft.id("random_vinyl"), new LootItemFunctionType<>(CODEC));

	private final String place;

	private RandomVinylFunction(List<LootItemCondition> conditions, String place) {
		super(conditions);
		this.place = place;
	}

	public static LootItemConditionalFunction.Builder<?> in(String place) {
		return simpleBuilder(conditions -> new RandomVinylFunction(conditions, place));
	}

	public static void init() {
	}

	@Override
	public LootItemFunctionType<RandomVinylFunction> getType() {
		return TYPE;
	}

	@Override
	protected ItemStack run(ItemStack stack, LootContext context) {
		List<Holder.Reference<Track>> tracks = context.getLevel().registryAccess().registryOrThrow(Track.REGISTRY).holders()
				.filter(track -> track.value().places().contains(place)).toList();

		if (tracks.isEmpty()) {
			return ItemStack.EMPTY;
		}

		stack.set(ModItems.TRACK, tracks.get(context.getRandom().nextInt(tracks.size())).key().location());
		return stack;
	}
}
