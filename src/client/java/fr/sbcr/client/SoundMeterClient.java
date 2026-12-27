package fr.sbcr.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import fr.sbcr.block.SpeakerBlock;
import fr.sbcr.energy.NetworkSheetPayload;
import fr.sbcr.energy.PowerStatus;
import fr.sbcr.music.Voice;
import fr.sbcr.wall.Decibels;
import fr.sbcr.wall.LevelPayload;
import fr.sbcr.wall.SoundMeterItem;
import fr.sbcr.wall.SpeakerVolume;
import fr.sbcr.wall.WallSheetPayload;

/** Affichage du sonomètre : jauge en main, fiche du mur et contours colorés par voie. */
public final class SoundMeterClient {
	private static final int SHEET_MILLIS = 8000;
	private static final int MAX_LABELS = 24;
	private static final float SCALE_MIN = 40;
	private static final float SCALE_MAX = 140;
	/** Sub rouge, kick jaune, tête bleu. */
	private static final int[] COLORS = {0xFFFF4A3D, 0xFFFFD23D, 0xFF4AA8FF};
	private static final int CASE = 0xF0302F33;
	private static final int EDGE = 0xFF7B7D84;
	private static final int SCREEN = 0xFF14251A;
	private static final int GREEN = 0xFF8CF06A;
	private static final int DIM = 0xFF4E8A50;
	private static final int TITLE = 0xFFE8E0D0;
	private static final int GRAY = 0xFFB8B0A4;

	private static float level = Float.NEGATIVE_INFINITY;
	private static float needle = SCALE_MIN;
	private static WallSheetPayload sheet;
	private static NetworkSheetPayload network;
	private static long sheetEnd;

	private SoundMeterClient() {
	}

	public static void init() {
		ClientPlayNetworking.registerGlobalReceiver(LevelPayload.TYPE, (payload, context) -> level = payload.level());
		ClientPlayNetworking.registerGlobalReceiver(WallSheetPayload.TYPE, (payload, context) -> {
			sheet = payload;
			network = null;
			sheetEnd = System.currentTimeMillis() + SHEET_MILLIS;
		});
		ClientPlayNetworking.registerGlobalReceiver(NetworkSheetPayload.TYPE, (payload, context) -> {
			sheet = null;
			network = payload;
			sheetEnd = System.currentTimeMillis() + SHEET_MILLIS;
		});
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
			sheet = null;
			network = null;
			level = Float.NEGATIVE_INFINITY;
		});
		HudRenderCallback.EVENT.register(SoundMeterClient::hud);
		// Après les block entities : un caisson qui vibre recouvrirait les libellés.
		WorldRenderEvents.BEFORE_DEBUG_RENDER.register(SoundMeterClient::outlines);
	}

	private static void hud(GuiGraphics graphics, DeltaTracker delta) {
		Minecraft client = Minecraft.getInstance();

		if (client.player == null || client.options.hideGui) {
			return;
		}

		if (SoundMeterItem.isHeldBy(client.player)) {
			gauge(graphics, client.font, delta.getRealtimeDeltaTicks());
		} else {
			level = Float.NEGATIVE_INFINITY;
			needle = SCALE_MIN;
		}

		if (System.currentTimeMillis() < sheetEnd) {
			if (sheet != null) {
				sheet(graphics, client.font, sheet);
			} else if (network != null) {
				network(graphics, client.font, network);
			}
		}
	}

	private static void gauge(GuiGraphics graphics, Font font, float ticks) {
		float target = level == Float.NEGATIVE_INFINITY ? SCALE_MIN : Mth.clamp(level, SCALE_MIN, SCALE_MAX);
		needle += (target - needle) * (1 - (float) Math.exp(-ticks * 0.25));
		int x = graphics.guiWidth() - 72;
		int y = graphics.guiHeight() - 50;
		graphics.fill(x, y, x + 66, y + 44, EDGE);
		graphics.fill(x + 1, y + 1, x + 65, y + 43, CASE);
		graphics.fill(x + 4, y + 4, x + 62, y + 40, SCREEN);

		for (int mark = 0; mark <= 10; mark++) {
			double angle = Math.toRadians(-60 + 12 * mark);
			int px = (int) Math.round(x + 33 + 25 * Math.sin(angle));
			int py = (int) Math.round(y + 32 - 25 * Math.cos(angle));
			graphics.fill(px, py, px + 1, py + 2, mark >= 8 ? COLORS[0] : DIM);
		}

		PoseStack poses = graphics.pose();
		poses.pushPose();
		poses.translate(x + 33.5F, y + 32, 0);
		poses.mulPose(Axis.ZP.rotationDegrees(-60 + 120 * (needle - SCALE_MIN) / (SCALE_MAX - SCALE_MIN)));
		poses.scale(0.5F, 1, 1);
		graphics.fill(-1, -22, 1, -8, GREEN);
		poses.popPose();
		Component text = level == Float.NEGATIVE_INFINITY ? Component.translatable("gui.subcraft.meter.silence")
				: Component.translatable("gui.subcraft.meter.level", Decibels.shown(level));
		graphics.drawString(font, text, x + 33 - font.width(text) / 2, y + 30, GREEN, false);
	}

	private static void sheet(GuiGraphics graphics, Font font, WallSheetPayload sheet) {
		List<Component> lines = new ArrayList<>();
		List<Integer> colors = new ArrayList<>();
		int total = sheet.speakers().stream().mapToInt(List::size).sum();
		lines.add(Component.translatable("gui.subcraft.sheet.title", total));
		colors.add(TITLE);

		for (Voice voice : Voice.ALL) {
			lines.add(Component.translatable("gui.subcraft.sheet.voice", Component.translatable("gui.subcraft.voice." + voice.getSerializedName()),
					sheet.speakers().get(voice.ordinal()).size()));
			colors.add(COLORS[voice.ordinal()]);
		}

		lines.add(sheet.now() == Decibels.SILENCE ? Component.translatable("gui.subcraft.maximum", Decibels.shown(sheet.maximum()))
				: Component.translatable("gui.subcraft.level", Decibels.shown(sheet.now()), Decibels.shown(sheet.maximum())));
		lines.add(Component.translatable("gui.subcraft.tier", sheet.tier().title(), Math.round(sheet.balance())));
		lines.add(sheet.turntable().map(pos -> Component.translatable("gui.subcraft.sheet.turntable", pos.getX(), pos.getY(), pos.getZ()))
				.orElseGet(() -> Component.translatable("gui.subcraft.sheet.no_turntable")));
		// Sans courant, la cause passe avant les conseils de montage.
		lines.add(sheet.status() == PowerStatus.READY || sheet.status() == PowerStatus.NO_TURNTABLE ? Component.translatable(sheet.advice()) : sheet.status().title());

		while (colors.size() < lines.size()) {
			colors.add(colors.size() == lines.size() - 1 ? GREEN : GRAY);
		}

		panel(graphics, font, lines, colors);
	}

	private static void network(GuiGraphics graphics, Font font, NetworkSheetPayload network) {
		List<Component> lines = new ArrayList<>();
		lines.add(network.cables() == 0 ? Component.translatable("gui.subcraft.network.unplugged")
				: Component.translatable("gui.subcraft.network.title", network.cables()));
		lines.add(Component.translatable("gui.subcraft.network.production", String.format(Locale.ROOT, "%.1f", network.production())));
		lines.add(Component.translatable("gui.subcraft.network.consumption", String.format(Locale.ROOT, "%.1f", network.consumption())));
		lines.add(Component.translatable("gui.subcraft.network.stored", network.stored(), network.capacity()));
		lines.add(Component.translatable("gui.subcraft.network.machines", network.producers(), network.consumers(), network.batteries()));
		panel(graphics, font, lines, List.of(TITLE, GREEN, COLORS[1], COLORS[2], GRAY));
	}

	private static void panel(GuiGraphics graphics, Font font, List<Component> lines, List<Integer> colors) {
		int width = lines.stream().mapToInt(font::width).max().orElse(0) + 14;
		int height = lines.size() * 11 + 11;
		int x = graphics.guiWidth() - width - 6;
		int y = Math.max(4, graphics.guiHeight() / 2 - height / 2 - 20);
		graphics.fill(x, y, x + width, y + height, EDGE);
		graphics.fill(x + 1, y + 1, x + width - 1, y + height - 1, CASE);

		for (int i = 0; i < lines.size(); i++) {
			graphics.drawString(font, lines.get(i), x + 7, y + 6 + i * 11, colors.get(i), false);
		}
	}

	private static void outlines(WorldRenderContext context) {
		if (sheet == null || System.currentTimeMillis() >= sheetEnd) {
			return;
		}

		record Label(Vec3 position, Voice voice) {
		}

		Vec3 camera = context.camera().getPosition();
		PoseStack poses = context.matrixStack();
		List<Label> labels = new ArrayList<>();

		for (Voice voice : Voice.ALL) {
			int color = COLORS[voice.ordinal()];

			for (BlockPos pos : sheet.speakers().get(voice.ordinal())) {
				BlockState state = context.world().getBlockState(pos);

				if (!(state.getBlock() instanceof SpeakerBlock block)) {
					continue;
				}

				SpeakerVolume volume = block.volume(state, SpeakerBlock.offset(context.world(), pos), pos);
				poses.pushPose();
				poses.translate(volume.x() - camera.x, volume.y() - camera.y, volume.z() - camera.z);
				poses.mulPose(Axis.YP.rotation((float) volume.yaw()));
				double grow = 0.01;
				LevelRenderer.renderLineBox(poses, context.consumers().getBuffer(RenderType.lines()), -volume.halfX() - grow, -volume.halfY() - grow,
						-volume.halfZ() - grow, volume.halfX() + grow, volume.halfY() + grow, volume.halfZ() + grow, (color >> 16 & 255) / 255F,
						(color >> 8 & 255) / 255F, (color & 255) / 255F, 1);
				poses.popPose();
				labels.add(new Label(volume.center(), voice));
			}
		}

		Font font = Minecraft.getInstance().font;
		labels.stream().sorted(Comparator.comparingDouble(label -> label.position().distanceToSqr(camera))).limit(MAX_LABELS).forEach(label -> {
			Component text = Component.translatable("gui.subcraft.voice." + label.voice().getSerializedName());
			poses.pushPose();
			poses.translate(label.position().x - camera.x, label.position().y - camera.y, label.position().z - camera.z);
			poses.mulPose(context.camera().rotation());
			poses.scale(0.02F, -0.02F, 0.02F);
			font.drawInBatch(text, -font.width(text) / 2F, -4, COLORS[label.voice().ordinal()], false, poses.last().pose(), context.consumers(),
					Font.DisplayMode.SEE_THROUGH, 0x90000000, LightTexture.FULL_BRIGHT);
			poses.popPose();
		});
	}
}
