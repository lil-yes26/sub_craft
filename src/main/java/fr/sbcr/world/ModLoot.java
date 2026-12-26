package fr.sbcr.world;

import java.util.Map;

import net.fabricmc.fabric.api.loot.v3.LootTableEvents;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.predicates.LootItemRandomChanceCondition;

import fr.sbcr.item.ModItems;

/** Cache des cristaux de résonance dans des coffres du jeu. */
public final class ModLoot {
	/** Chance de trouver un cristal dans chaque coffre. */
	private static final Map<ResourceKey<LootTable>, Float> CRYSTAL_CHANCES = Map.of(
			BuiltInLootTables.SIMPLE_DUNGEON, 0.10F,
			BuiltInLootTables.ABANDONED_MINESHAFT, 0.08F,
			BuiltInLootTables.ANCIENT_CITY, 0.15F);

	private ModLoot() {
	}

	public static void init() {
		LootTableEvents.MODIFY.register((key, table, source, registries) -> {
			Float chance = CRYSTAL_CHANCES.get(key);

			// Un pack de données qui remplace un coffre garde le contenu qu'il a choisi.
			if (chance != null && source.isBuiltin()) {
				table.withPool(LootPool.lootPool()
						.when(LootItemRandomChanceCondition.randomChance(chance))
						.add(LootItem.lootTableItem(ModItems.RESONANCE_CRYSTAL)));
			}
		});
	}
}
