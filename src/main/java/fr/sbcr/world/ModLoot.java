package fr.sbcr.world;

import java.util.HashMap;
import java.util.Map;

import net.fabricmc.fabric.api.loot.v3.LootTableEvents;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.predicates.LootItemRandomChanceCondition;

import fr.sbcr.item.ModItems;
import fr.sbcr.music.RandomVinylFunction;

/** Ajoute les cristaux de résonance et les vinyles aux coffres du jeu, sans rien retirer. */
public final class ModLoot {
	/** Chance de trouver un cristal dans chaque coffre. */
	private static final Map<ResourceKey<LootTable>, Float> CRYSTAL_CHANCES = Map.of(
			BuiltInLootTables.SIMPLE_DUNGEON, 0.10F,
			BuiltInLootTables.ABANDONED_MINESHAFT, 0.08F,
			BuiltInLootTables.ANCIENT_CITY, 0.15F);

	/** Lieu de chaque coffre et chance d'y trouver un vinyle. */
	private static final Map<ResourceKey<LootTable>, Place> PLACES = new HashMap<>();

	/** name est le nom écrit dans « lieux » de music/bank.json. */
	private record Place(String name, float chance) {
	}

	static {
		place("village", 0.12F, BuiltInLootTables.VILLAGE_WEAPONSMITH, BuiltInLootTables.VILLAGE_TOOLSMITH, BuiltInLootTables.VILLAGE_ARMORER,
				BuiltInLootTables.VILLAGE_CARTOGRAPHER, BuiltInLootTables.VILLAGE_MASON, BuiltInLootTables.VILLAGE_SHEPHERD,
				BuiltInLootTables.VILLAGE_BUTCHER, BuiltInLootTables.VILLAGE_FLETCHER, BuiltInLootTables.VILLAGE_FISHER,
				BuiltInLootTables.VILLAGE_TANNERY, BuiltInLootTables.VILLAGE_TEMPLE, BuiltInLootTables.VILLAGE_DESERT_HOUSE,
				BuiltInLootTables.VILLAGE_PLAINS_HOUSE, BuiltInLootTables.VILLAGE_TAIGA_HOUSE, BuiltInLootTables.VILLAGE_SNOWY_HOUSE,
				BuiltInLootTables.VILLAGE_SAVANNA_HOUSE);
		place("mine", 0.12F, BuiltInLootTables.ABANDONED_MINESHAFT);
		place("donjon", 0.15F, BuiltInLootTables.SIMPLE_DUNGEON);
		place("epave", 0.12F, BuiltInLootTables.SHIPWRECK_SUPPLY, BuiltInLootTables.SHIPWRECK_TREASURE);
		place("temple", 0.15F, BuiltInLootTables.DESERT_PYRAMID, BuiltInLootTables.JUNGLE_TEMPLE);
		place("cite_antique", 0.12F, BuiltInLootTables.ANCIENT_CITY);
		place("cite_end", 0.12F, BuiltInLootTables.END_CITY_TREASURE);
		// Lieux à venir, déjà acceptés dans bank.json : hangar, avant_poste, prison_dj, temple_frequences.
		// Leurs loot tables pourront aussi appeler directement la fonction subcraft:random_vinyl.
	}

	private ModLoot() {
	}

	@SafeVarargs
	private static void place(String name, float chance, ResourceKey<LootTable>... chests) {
		for (ResourceKey<LootTable> chest : chests) {
			PLACES.put(chest, new Place(name, chance));
		}
	}

	public static void init() {
		LootTableEvents.MODIFY.register((key, table, source, registries) -> {
			// Un pack de données qui remplace un coffre garde le contenu qu'il a choisi.
			if (!source.isBuiltin()) {
				return;
			}

			Float chance = CRYSTAL_CHANCES.get(key);
			Place place = PLACES.get(key);

			if (chance != null) {
				table.withPool(LootPool.lootPool()
						.when(LootItemRandomChanceCondition.randomChance(chance))
						.add(LootItem.lootTableItem(ModItems.RESONANCE_CRYSTAL)));
			}

			if (place != null) {
				table.withPool(LootPool.lootPool()
						.when(LootItemRandomChanceCondition.randomChance(place.chance))
						.add(LootItem.lootTableItem(ModItems.VINYL).apply(RandomVinylFunction.in(place.name))));
			}
		});
	}
}
