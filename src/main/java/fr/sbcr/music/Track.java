package fr.sbcr.music;

import java.util.List;
import java.util.Optional;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.ChatFormatting;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.util.StringRepresentable;

import fr.sbcr.Subcraft;

/**
 * Morceau gravé sur un vinyle, écrit par buildMusic dans data/subcraft/subcraft/track.
 *
 * @param places lieux où le trouver, voir {@link fr.sbcr.world.ModLoot}
 * @param length durée de la boucle en secondes
 */
public record Track(String title, String artist, String style, Optional<Float> bpm, int color, Pattern pattern, Rarity rarity,
		List<String> places, double length) {
	public static final ResourceKey<Registry<Track>> REGISTRY = ResourceKey.createRegistryKey(Subcraft.id("track"));

	public static final Codec<Track> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.STRING.fieldOf("title").forGetter(Track::title),
			Codec.STRING.fieldOf("artist").forGetter(Track::artist),
			Codec.STRING.fieldOf("style").forGetter(Track::style),
			ExtraCodecs.POSITIVE_FLOAT.optionalFieldOf("bpm").forGetter(Track::bpm),
			Codec.intRange(0, 0xFFFFFF).fieldOf("color").forGetter(Track::color),
			Pattern.CODEC.fieldOf("pattern").forGetter(Track::pattern),
			Rarity.CODEC.fieldOf("rarity").forGetter(Track::rarity),
			Codec.STRING.listOf().optionalFieldOf("places", List.of()).forGetter(Track::places),
			Codec.doubleRange(0.1, 36000).fieldOf("length").forGetter(Track::length)).apply(instance, Track::new));

	/** Son d'une voie, déclaré dans sounds.json. */
	public static ResourceLocation sound(ResourceLocation track, Voice voice) {
		return track.withPath(path -> "music." + path + "." + voice.getSerializedName());
	}

	/** Dessin de l'étiquette. */
	public enum Pattern implements StringRepresentable {
		PLAIN("uni"), SPIRAL("spirale"), BOLT("eclair"), SMILEY("smiley");

		static final Codec<Pattern> CODEC = StringRepresentable.fromEnum(Pattern::values);
		private final String name;

		Pattern(String name) {
			this.name = name;
		}

		@Override
		public String getSerializedName() {
			return name;
		}
	}

	public enum Rarity implements StringRepresentable {
		COMMON("common", ChatFormatting.WHITE), RARE("rare", ChatFormatting.AQUA), LEGENDARY("legendary", ChatFormatting.LIGHT_PURPLE);

		static final Codec<Rarity> CODEC = StringRepresentable.fromEnum(Rarity::values);
		private final String name;
		private final ChatFormatting color;

		Rarity(String name, ChatFormatting color) {
			this.name = name;
			this.color = color;
		}

		@Override
		public String getSerializedName() {
			return name;
		}

		public ChatFormatting color() {
			return color;
		}
	}
}
