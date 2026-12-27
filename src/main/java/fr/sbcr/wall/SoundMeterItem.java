package fr.sbcr.wall;

import java.util.List;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

import fr.sbcr.block.SpeakerBlock;
import fr.sbcr.energy.CableBlock;
import fr.sbcr.energy.MachineBlock;
import fr.sbcr.energy.NetworkSheetPayload;
import fr.sbcr.item.ModItems;

/** Sonomètre : le serveur mesure et envoie, le client ne fait qu'afficher. */
public class SoundMeterItem extends Item {
	private static final int MEASURE_TICKS = 4;

	public SoundMeterItem(Item.Properties properties) {
		super(properties);
	}

	public static void init() {
		PayloadTypeRegistry.playS2C().register(LevelPayload.TYPE, LevelPayload.CODEC);
		PayloadTypeRegistry.playS2C().register(WallSheetPayload.TYPE, WallSheetPayload.CODEC);
		ServerTickEvents.END_WORLD_TICK.register(SoundMeterItem::measure);
	}

	public static boolean isHeldBy(Player player) {
		return player.getMainHandItem().is(ModItems.SOUND_METER) || player.getOffhandItem().is(ModItems.SOUND_METER);
	}

	private static void measure(ServerLevel level) {
		if (level.getServer().getTickCount() % MEASURE_TICKS != 0) {
			return;
		}

		for (ServerPlayer player : level.players()) {
			if (isHeldBy(player)) {
				ServerPlayNetworking.send(player, new LevelPayload((float) SoundSystem.levelAt(level, player.getEyePosition())));
			}
		}
	}

	@Override
	public InteractionResult useOn(UseOnContext context) {
		Level level = context.getLevel();

		Block block = level.getBlockState(context.getClickedPos()).getBlock();

		if (block instanceof CableBlock || block instanceof MachineBlock) {
			if (level instanceof ServerLevel server && context.getPlayer() instanceof ServerPlayer player) {
				ServerPlayNetworking.send(player, NetworkSheetPayload.of(server, context.getClickedPos()));
			}

			return InteractionResult.sidedSuccess(level.isClientSide);
		}

		if (!(block instanceof SpeakerBlock)) {
			return InteractionResult.PASS;
		}

		if (level instanceof ServerLevel server && context.getPlayer() instanceof ServerPlayer player) {
			SoundSystem.wallAt(server, context.getClickedPos()).ifPresent(wall -> ServerPlayNetworking.send(player, WallSheetPayload.of(server, wall)));
		}

		return InteractionResult.sidedSuccess(level.isClientSide);
	}

	@Override
	public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> lines, TooltipFlag flag) {
		super.appendHoverText(stack, context, lines, flag);
		lines.add(Component.translatable("tooltip.subcraft.sound_meter").withStyle(ChatFormatting.GRAY));
	}
}
