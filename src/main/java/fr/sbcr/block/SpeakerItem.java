package fr.sbcr.block;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.ChatFormatting;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.gameevent.GameEvent;

/** Pose une enceinte au pixel près, dans le sens choisi par le joueur. */
public class SpeakerItem extends BlockItem {
	/** Quarts de tour choisis par chaque joueur pour la prochaine enceinte, côté serveur. */
	public static final Map<UUID, Integer> SERVER_ROLLS = new ConcurrentHashMap<>();
	/** Même choix, côté client. */
	public static int clientRoll;

	public SpeakerItem(SpeakerBlock block, Item.Properties properties) {
		super(block, properties);
	}

	private static int roll(Level level, Player player) {
		return level.isClientSide ? clientRoll : player == null ? 0 : SERVER_ROLLS.getOrDefault(player.getUUID(), 0);
	}

	public List<SpeakerPlacement.Pose> aim(BlockPlaceContext context) {
		return SpeakerPlacement.aim(context, (SpeakerBlock) getBlock(), roll(context.getLevel(), context.getPlayer()));
	}

	@Override
	public InteractionResult place(BlockPlaceContext context) {
		Level level = context.getLevel();
		Player player = context.getPlayer();

		if (!getBlock().isEnabled(level.enabledFeatures())) {
			return InteractionResult.FAIL;
		}

		SpeakerPlacement placement = SpeakerPlacement.findFirst(level, aim(context));

		if (placement == null) {
			return InteractionResult.FAIL;
		}

		ItemStack stack = context.getItemInHand();
		BlockPos pos = placement.mainPos();
		placement.put(level);

		if (player instanceof ServerPlayer serverPlayer) {
			CriteriaTriggers.PLACED_BLOCK.trigger(serverPlayer, pos, stack);
		}

		SoundType sound = placement.state().getSoundType();
		level.playSound(player, pos, sound.getPlaceSound(), SoundSource.BLOCKS, (sound.getVolume() + 1) / 2, sound.getPitch() * 0.8F);
		level.gameEvent(GameEvent.BLOCK_PLACE, pos, GameEvent.Context.of(player, placement.state()));
		stack.consume(1, player);
		return InteractionResult.sidedSuccess(level.isClientSide);
	}

	@Override
	public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> lines, TooltipFlag flag) {
		super.appendHoverText(stack, context, lines, flag);
		lines.add(Component.translatable("tooltip.subcraft.roll", Component.keybind("key.subcraft.roll")).withStyle(ChatFormatting.GRAY));
		lines.add(Component.translatable("tooltip.subcraft.shift", Component.keybind("key.subcraft.left"), Component.keybind("key.subcraft.right"),
				Component.keybind("key.subcraft.up"), Component.keybind("key.subcraft.down")).withStyle(ChatFormatting.GRAY));
	}
}
