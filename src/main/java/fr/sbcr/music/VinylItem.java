package fr.sbcr.music;

import java.util.List;
import java.util.Optional;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Unit;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import fr.sbcr.item.ModItems;

/** Un seul objet pour tous les vinyles : le morceau est dans le composant subcraft:track. */
public class VinylItem extends Item {
	public VinylItem(Item.Properties properties) {
		super(properties);
	}

	public static ItemStack of(ResourceLocation track) {
		ItemStack stack = new ItemStack(ModItems.VINYL);
		stack.set(ModItems.TRACK, track);
		return stack;
	}

	/** Copie pirate, faite à la presse. */
	public static ItemStack copyOf(ResourceLocation track) {
		ItemStack stack = of(track);
		stack.set(ModItems.PIRATE, Unit.INSTANCE);
		return stack;
	}

	/** Vrai si une matrice peut en être tirée : morceau connu et pas une copie. */
	public static boolean isOriginal(ItemStack stack) {
		return !stack.has(ModItems.PIRATE) && track(stack).isPresent();
	}

	/** Vide si le vinyle est rayé, c'est-à-dire si son morceau n'existe plus. */
	public static Optional<Track> track(ItemStack stack) {
		return Tracks.get(stack.get(ModItems.TRACK));
	}

	@Override
	public Component getName(ItemStack stack) {
		return track(stack).<Component>map(track -> Component.translatable("item.subcraft.vinyl.named", track.title()).withStyle(track.rarity().color()))
				.orElseGet(() -> Component.translatable("item.subcraft.vinyl.scratched"));
	}

	@Override
	public boolean isFoil(ItemStack stack) {
		return super.isFoil(stack) || !stack.has(ModItems.PIRATE) && track(stack).filter(track -> track.rarity() == Track.Rarity.LEGENDARY).isPresent();
	}

	@Override
	public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> lines, TooltipFlag flag) {
		super.appendHoverText(stack, context, lines, flag);

		if (stack.has(ModItems.PIRATE)) {
			lines.add(Component.translatable("tooltip.subcraft.vinyl.pirate").withStyle(ChatFormatting.RED));
		}

		Optional<Track> found = track(stack);

		if (found.isEmpty()) {
			lines.add(Component.translatable("tooltip.subcraft.vinyl.scratched").withStyle(ChatFormatting.GRAY));
			return;
		}

		Track track = found.get();
		lines.add(Component.translatable("tooltip.subcraft.vinyl.artist", track.artist()).withStyle(ChatFormatting.GRAY));
		lines.add((track.bpm().isPresent() ? Component.translatable("tooltip.subcraft.vinyl.style_bpm", track.style(), bpm(track.bpm().get()))
				: Component.literal(track.style())).withStyle(ChatFormatting.GRAY));
		lines.add(Component.translatable("rarity.subcraft." + track.rarity().getSerializedName()).withStyle(track.rarity().color()));
	}

	private static String bpm(float bpm) {
		return bpm == Math.round(bpm) ? "" + Math.round(bpm) : "" + bpm;
	}
}
