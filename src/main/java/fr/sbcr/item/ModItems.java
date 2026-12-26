package fr.sbcr.item;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;

import fr.sbcr.Subcraft;

/** Matériaux et composants des sound systems. */
public final class ModItems {
	public static final Item RAW_NEODYMIUM = register("raw_neodymium", new Item.Properties());
	public static final Item NEODYMIUM_MAGNET = register("neodymium_magnet", new Item.Properties());
	public static final Item COPPER_COIL = register("copper_coil", new Item.Properties());
	public static final Item SPEAKER_MEMBRANE = register("speaker_membrane", new Item.Properties());
	public static final Item PLYWOOD_PANEL = register("plywood_panel", new Item.Properties());
	public static final Item BASS_DRIVER = register("bass_driver", new Item.Properties());
	public static final Item KICK_DRIVER = register("kick_driver", new Item.Properties());
	public static final Item COMPRESSION_DRIVER = register("compression_driver", new Item.Properties());

	/** Ne se fabrique pas : voir {@link fr.sbcr.world.ModLoot}. */
	public static final Item RESONANCE_CRYSTAL = register("resonance_crystal", new Item.Properties().rarity(Rarity.RARE));

	public static final Item BLANK_VINYL = register("blank_vinyl", new Item.Properties());

	private ModItems() {
	}

	private static Item register(String name, Item.Properties properties) {
		return Registry.register(BuiltInRegistries.ITEM, Subcraft.id(name), new Item(properties));
	}

	/** Charge la classe, ce qui enregistre les objets. */
	public static void init() {
	}
}
