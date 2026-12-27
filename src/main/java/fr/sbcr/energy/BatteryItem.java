package fr.sbcr.energy;

import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.Block;

import team.reborn.energy.api.base.SimpleEnergyItem;

import fr.sbcr.music.SoundConfig;

/** Batterie en objet : les chargeurs des autres mods la reconnaissent. */
public class BatteryItem extends BlockItem implements SimpleEnergyItem {
	public BatteryItem(Block block, Item.Properties properties) {
		super(block, properties);
	}

	@Override
	public long getEnergyCapacity(ItemStack stack) {
		return SoundConfig.get().energie.capacite_batterie;
	}

	@Override
	public long getEnergyMaxInput(ItemStack stack) {
		return SoundConfig.get().energie.debit_batterie;
	}

	@Override
	public long getEnergyMaxOutput(ItemStack stack) {
		return SoundConfig.get().energie.debit_batterie;
	}

	@Override
	public boolean isBarVisible(ItemStack stack) {
		return getStoredEnergy(stack) > 0;
	}

	@Override
	public int getBarWidth(ItemStack stack) {
		return (int) Math.min(13, Math.max(1, 13 * getStoredEnergy(stack) / getEnergyCapacity(stack)));
	}

	@Override
	public int getBarColor(ItemStack stack) {
		return 0x7FE05A;
	}

	@Override
	public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> lines, TooltipFlag flag) {
		super.appendHoverText(stack, context, lines, flag);
		lines.add(Component.translatable("tooltip.subcraft.energy", getStoredEnergy(stack), getEnergyCapacity(stack)).withStyle(ChatFormatting.GRAY));
	}
}
