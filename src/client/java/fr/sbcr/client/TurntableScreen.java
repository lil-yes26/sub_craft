package fr.sbcr.client;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.player.Inventory;

import fr.sbcr.music.Track;
import fr.sbcr.music.TurntableBlockEntity;
import fr.sbcr.music.TurntableMenu;
import fr.sbcr.music.Voice;
import fr.sbcr.wall.Decibels;
import fr.sbcr.wall.Tier;
import fr.sbcr.wall.WallSound;

/** Interface de la platine. Elle montre l'état envoyé par le serveur et lui demande chaque changement. */
public class TurntableScreen extends AbstractContainerScreen<TurntableMenu> {
	private static final int TEXT = 0xE8E0D0;
	private static final int DIM = 0x9A9288;

	private final Button[] voices = new Button[3];
	private Button play;
	private VolumeSlider volume;

	public TurntableScreen(TurntableMenu menu, Inventory inventory, Component title) {
		super(menu, inventory, title);
		imageWidth = 200;
		imageHeight = 150;
	}

	@Override
	protected void init() {
		super.init();
		play = addRenderableWidget(Button.builder(Component.empty(), button -> send(TurntableMenu.PLAY)).bounds(leftPos + 12, topPos + 52, 60, 20).build());
		volume = addRenderableWidget(new VolumeSlider(leftPos + 78, topPos + 52, 110, 20));

		for (Voice voice : Voice.ALL) {
			int i = voice.ordinal();
			voices[i] = addRenderableWidget(Button.builder(Component.empty(), button -> send(TurntableMenu.VOICES + i))
					.bounds(leftPos + 12 + i * 60, topPos + 82, 56, 20).build());
		}

		refresh();
	}

	private void send(int button) {
		minecraft.gameMode.handleInventoryButtonClick(menu.containerId, button);
	}

	@Override
	protected void containerTick() {
		refresh();
	}

	private void refresh() {
		TurntableBlockEntity turntable = menu.turntable();

		if (turntable == null) {
			return;
		}

		play.active = turntable.isPlaying() || turntable.track().isPresent();
		play.setMessage(Component.translatable(turntable.isPlaying() ? "gui.subcraft.stop" : "gui.subcraft.play"));

		for (Voice voice : Voice.ALL) {
			boolean muted = turntable.isMuted(voice);
			MutableComponent name = Component.translatable("gui.subcraft.voice." + voice.getSerializedName());
			voices[voice.ordinal()].setMessage(name.withStyle(muted ? new ChatFormatting[] {ChatFormatting.RED, ChatFormatting.STRIKETHROUGH}
					: new ChatFormatting[] {ChatFormatting.GREEN}));
		}

		volume.follow(turntable.getVolume());
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		super.render(graphics, mouseX, mouseY, partialTick);
		renderTooltip(graphics, mouseX, mouseY);
	}

	@Override
	protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
		int right = leftPos + imageWidth;
		int bottom = topPos + imageHeight;
		graphics.fill(leftPos, topPos, right, bottom, 0xFF141216);
		graphics.fill(leftPos + 1, topPos + 1, right - 1, bottom - 1, 0xFF6B4A33);
		graphics.fill(leftPos + 3, topPos + 3, right - 1, bottom - 1, 0xFF3A2A20);
		graphics.fill(leftPos + 3, topPos + 3, right - 3, bottom - 3, 0xFF29262B);
		graphics.fill(leftPos + 8, topPos + 20, right - 8, topPos + 46, 0xFF17151A);

		// Vis dans les coins, comme sur les caissons.
		for (int x : new int[] {leftPos + 5, right - 8}) {
			for (int y : new int[] {topPos + 5, bottom - 8}) {
				graphics.fill(x, y, x + 3, y + 3, 0xFF8B8D94);
				graphics.fill(x + 1, y + 1, x + 3, y + 3, 0xFF5D5F66);
			}
		}

		TurntableBlockEntity turntable = menu.turntable();

		if (turntable != null) {
			turntable.track().ifPresent(track -> graphics.fill(leftPos + 8, topPos + 20, leftPos + 11, topPos + 46, 0xFF000000 | track.color()));
		}
	}

	@Override
	protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
		graphics.drawString(font, title, 14, 8, TEXT, false);
		TurntableBlockEntity turntable = menu.turntable();

		if (turntable == null) {
			return;
		}

		Track track = turntable.track().orElse(null);
		String first = track != null ? track.title() : Component.translatable(turntable.getVinyl().isEmpty() ? "gui.subcraft.empty"
				: "item.subcraft.vinyl.scratched").getString();
		graphics.drawString(font, font.plainSubstrByWidth(first, 170), 16, 24, TEXT, false);

		if (track != null) {
			String second = track.artist() + " - " + track.style() + track.bpm().map(bpm -> " " + Math.round(bpm) + " BPM").orElse("");
			graphics.drawString(font, font.plainSubstrByWidth(second, 170), 16, 35, DIM, false);
		}

		for (Voice voice : Voice.ALL) {
			long count = turntable.getWalls().stream().mapToLong(wall -> wall.speakers(voice).size()).sum();
			graphics.drawCenteredString(font, "x" + count, 40 + voice.ordinal() * 60, 106, count == 0 ? DIM : TEXT);
		}

		if (turntable.getWalls().isEmpty()) {
			centered(graphics, Component.translatable("gui.subcraft.headphone"), 122, DIM);
			return;
		}

		double now = Decibels.add(turntable.getWalls().stream().mapToDouble(WallSound::level).toArray());
		Tier tier = Tier.byOrdinal(turntable.getTier());
		centered(graphics, turntable.isPlaying() && now != Decibels.SILENCE
				? Component.translatable("gui.subcraft.level", Decibels.shown(now), Decibels.shown(turntable.getMaximum()))
				: Component.translatable("gui.subcraft.maximum", Decibels.shown(turntable.getMaximum())), 122, TEXT);
		centered(graphics, Component.translatable("gui.subcraft.tier", tier.title(), Math.round(turntable.getBalance())), 134, DIM);
	}

	private void centered(GuiGraphics graphics, Component text, int y, int color) {
		graphics.drawString(font, text, (imageWidth - font.width(text)) / 2, y, color, false);
	}

	/** Le menu du jeu garde le glissement de souris pour ses cases ; ici il sert au curseur de volume. */
	@Override
	public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
		return getFocused() != null && isDragging() && button == 0 ? getFocused().mouseDragged(mouseX, mouseY, button, dragX, dragY)
				: super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
	}

	@Override
	public boolean mouseReleased(double mouseX, double mouseY, int button) {
		volume.held = false;
		return super.mouseReleased(mouseX, mouseY, button);
	}

	private final class VolumeSlider extends AbstractSliderButton {
		private int sent = -1;
		private boolean held;

		private VolumeSlider(int x, int y, int width, int height) {
			super(x, y, width, height, Component.empty(), 0);
		}

		/** Suit le serveur, sauf pendant que le joueur tient le curseur. */
		private void follow(float value) {
			if (!held) {
				this.value = value;
				this.sent = step();
				updateMessage();
			}
		}

		private int step() {
			return (int) Math.round(value * TurntableMenu.VOLUME_STEPS);
		}

		@Override
		public void onClick(double mouseX, double mouseY) {
			held = true;
			super.onClick(mouseX, mouseY);
		}

		@Override
		protected void updateMessage() {
			setMessage(Component.translatable("gui.subcraft.volume", step() * 100 / TurntableMenu.VOLUME_STEPS));
		}

		@Override
		protected void applyValue() {
			if (step() != sent) {
				sent = step();
				send(TurntableMenu.VOLUME + sent);
			}
		}
	}
}
