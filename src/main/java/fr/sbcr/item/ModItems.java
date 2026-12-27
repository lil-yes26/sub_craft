package fr.sbcr.item;

import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.util.Unit;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;

import fr.sbcr.Subcraft;
import fr.sbcr.machine.StamperItem;
import fr.sbcr.music.VinylItem;
import fr.sbcr.wall.SoundMeterItem;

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

	/** Morceau gravé sur un vinyle ; reste valable même si le morceau n'existe plus. */
	public static final DataComponentType<ResourceLocation> TRACK = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, Subcraft.id("track"),
			DataComponentType.<ResourceLocation>builder().persistent(ResourceLocation.CODEC).networkSynchronized(ResourceLocation.STREAM_CODEC).build());

	/** Marque une copie pirate : elle ne peut pas servir d'original. */
	public static final DataComponentType<Unit> PIRATE = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, Subcraft.id("pirate"),
			DataComponentType.<Unit>builder().persistent(Unit.CODEC).networkSynchronized(StreamCodec.unit(Unit.INSTANCE)).build());

	/** Copies qu'une matrice peut encore faire. */
	public static final DataComponentType<Integer> STAMPER_USES = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, Subcraft.id("stamper_uses"),
			DataComponentType.<Integer>builder().persistent(ExtraCodecs.NON_NEGATIVE_INT).networkSynchronized(ByteBufCodecs.VAR_INT).build());

	public static final Item VINYL = register("vinyl", new VinylItem(new Item.Properties().stacksTo(1)));

	public static final Item VINYL_PELLETS = register("vinyl_pellets", new Item.Properties());
	public static final Item VINYL_STAMPER = register("vinyl_stamper", new StamperItem(new Item.Properties().stacksTo(1)));

	public static final Item SOUND_METER = register("sound_meter", new SoundMeterItem(new Item.Properties().stacksTo(1)));

	/** Durée réglable, voir {@link fr.sbcr.energy.EnergyConfig}. */
	public static final Item FUEL_CAN = register("fuel_can", new Item.Properties().stacksTo(16));

	private ModItems() {
	}

	private static Item register(String name, Item.Properties properties) {
		return register(name, new Item(properties));
	}

	private static Item register(String name, Item item) {
		return Registry.register(BuiltInRegistries.ITEM, Subcraft.id(name), item);
	}

	/** Charge la classe, ce qui enregistre les objets. */
	public static void init() {
	}
}
