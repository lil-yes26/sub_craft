package fr.sbcr.machine;

import java.util.List;
import java.util.Optional;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import fr.sbcr.item.ModItems;
import fr.sbcr.music.SoundConfig;
import fr.sbcr.music.Track;
import fr.sbcr.music.Tracks;

/** Matrice : le morceau est dans subcraft:track, les copies restantes dans subcraft:stamper_uses. */
public class StamperItem extends Item {
	public StamperItem(Item.Properties properties) {
		super(properties);
	}

	public static ItemStack of(ResourceLocation track) {
		ItemStack stack = new ItemStack(ModItems.VINYL_STAMPER);
		stack.set(ModItems.TRACK, track);
		stack.set(ModItems.STAMPER_USES, SoundConfig.get().machines.usages_matrice);
		return stack;
	}

	private static Optional<Track> track(ItemStack stack) {
		return Tracks.get(stack.get(ModItems.TRACK));
	}

	public static int uses(ItemStack stack) {
		return stack.getOrDefault(ModItems.STAMPER_USES, 0);
	}

	static boolean isUsable(ItemStack stack) {
		return uses(stack) > 0 && track(stack).isPresent();
	}

	/** La même après une copie ; vide après la dernière. */
	static ItemStack worn(ItemStack stack) {
		int left = uses(stack) - 1;

		if (left <= 0) {
			return ItemStack.EMPTY;
		}

		ItemStack worn = stack.copy();
		worn.set(ModItems.STAMPER_USES, left);
		return worn;
	}

	@Override
	public Component getName(ItemStack stack) {
		return track(stack).<Component>map(track -> Component.translatable("item.subcraft.vinyl_stamper.named", track.title()).withStyle(track.rarity().color()))
				.orElseGet(() -> Component.translatable(stack.has(ModItems.TRACK) ? "item.subcraft.vinyl_stamper.scratched" : "item.subcraft.vinyl_stamper"));
	}

	@Override
	public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> lines, TooltipFlag flag) {
		super.appendHoverText(stack, context, lines, flag);
		lines.add(Component.translatable("tooltip.subcraft.stamper.uses", uses(stack)).withStyle(ChatFormatting.GRAY));
	}

	@Override
	public boolean isBarVisible(ItemStack stack) {
		return uses(stack) < SoundConfig.get().machines.usages_matrice;
	}

	@Override
	public int getBarWidth(ItemStack stack) {
		return Mth.clamp(Math.round(13F * uses(stack) / SoundConfig.get().machines.usages_matrice), 1, 13);
	}

	@Override
	public int getBarColor(ItemStack stack) {
		return 0xE08A4A;
	}
}
