package fr.sbcr.client;

import org.lwjgl.glfw.GLFW;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.BlockHitResult;

import fr.sbcr.block.SpeakerBlock;
import fr.sbcr.block.SpeakerItem;
import fr.sbcr.block.SpeakerPayload;

/** Touches pour tourner et décaler les enceintes. */
public final class SpeakerControls {
	private static final KeyMapping ROLL = key("roll", GLFW.GLFW_KEY_R);
	private static final KeyMapping LEFT = key("left", GLFW.GLFW_KEY_LEFT);
	private static final KeyMapping RIGHT = key("right", GLFW.GLFW_KEY_RIGHT);
	private static final KeyMapping UP = key("up", GLFW.GLFW_KEY_UP);
	private static final KeyMapping DOWN = key("down", GLFW.GLFW_KEY_DOWN);

	private SpeakerControls() {
	}

	private static KeyMapping key(String name, int code) {
		return KeyBindingHelper.registerKeyBinding(new KeyMapping("key.subcraft." + name, code, "key.categories.subcraft"));
	}

	public static void init() {
		ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> SpeakerItem.clientRoll = 0);
		ClientTickEvents.END_CLIENT_TICK.register(SpeakerControls::tick);
	}

	static boolean holdsSpeaker(Minecraft client) {
		return client.player.getMainHandItem().getItem() instanceof SpeakerItem
				|| client.player.getOffhandItem().getItem() instanceof SpeakerItem;
	}

	private static void tick(Minecraft client) {
		if (client.player == null || client.level == null) {
			return;
		}

		boolean shift = Screen.hasShiftDown();
		Direction ahead = client.player.getDirection();

		while (ROLL.consumeClick()) {
			if (shift) {
				send(client, SpeakerPayload.PIVOT, ahead, 0);
			} else if (holdsSpeaker(client)) {
				SpeakerItem.clientRoll = (SpeakerItem.clientRoll + 1) % 4;
				ClientPlayNetworking.send(new SpeakerPayload(SpeakerPayload.HELD_ROLL, BlockPos.ZERO, ahead, SpeakerItem.clientRoll));
			} else {
				send(client, SpeakerPayload.ROLL, ahead, 0);
			}
		}

		while (LEFT.consumeClick()) {
			send(client, shift ? SpeakerPayload.YAW : SpeakerPayload.MOVE, ahead.getCounterClockWise(), shift ? -1 : 1);
		}

		while (RIGHT.consumeClick()) {
			send(client, shift ? SpeakerPayload.YAW : SpeakerPayload.MOVE, ahead.getClockWise(), 1);
		}

		while (UP.consumeClick()) {
			send(client, SpeakerPayload.MOVE, shift ? ahead : Direction.UP, 1);
		}

		while (DOWN.consumeClick()) {
			send(client, SpeakerPayload.MOVE, shift ? ahead.getOpposite() : Direction.DOWN, 1);
		}
	}

	/** Agit sur l'enceinte visée. */
	private static void send(Minecraft client, int action, Direction direction, int amount) {
		if (client.hitResult instanceof BlockHitResult hit && client.level.getBlockState(hit.getBlockPos()).getBlock() instanceof SpeakerBlock) {
			ClientPlayNetworking.send(new SpeakerPayload(action, hit.getBlockPos(), direction, amount));
		}
	}
}
