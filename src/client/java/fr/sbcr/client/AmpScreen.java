package fr.sbcr.client;

import java.util.Locale;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

import fr.sbcr.energy.AmpBlockEntity;
import fr.sbcr.energy.AmpMenu;
import fr.sbcr.energy.PowerStatus;
import fr.sbcr.music.Voice;

/** Interface de l'ampli : gains, consommation, vumètre, voyants et réarmement. */
public class AmpScreen extends MachineScreen<AmpMenu> {
	private static final int SEGMENTS = 10;
	private final StepSlider[] gains = new StepSlider[3];
	private Button rearm;

	public AmpScreen(AmpMenu menu, Inventory inventory, Component title) {
		super(menu, inventory, title);
		imageWidth = 220;
		imageHeight = 176;
	}

	@Override
	protected void init() {
		super.init();

		for (Voice voice : Voice.ALL) {
			int i = voice.ordinal();
			gains[i] = addRenderableWidget(new StepSlider(leftPos + 12, topPos + 22 + i * 23, 118, 20, AmpMenu.GAIN_STEPS,
					percent -> Component.translatable("gui.subcraft.gain", Component.translatable("gui.subcraft.voice." + voice.getSerializedName()), percent),
					step -> send(AmpMenu.GAIN + 100 * i + step)));
		}

		rearm = addRenderableWidget(Button.builder(Component.translatable("gui.subcraft.amp.rearm"), button -> send(AmpMenu.REARM))
				.bounds(leftPos + 138, topPos + 68, 70, 20).build());
		containerTick();
	}

	@Override
	protected void containerTick() {
		AmpBlockEntity amp = menu.amp();

		if (amp != null) {
			for (Voice voice : Voice.ALL) {
				gains[voice.ordinal()].follow(amp.getGain(voice));
			}

			rearm.active = amp.isTripped() || amp.getStatus() == PowerStatus.TRIPPED;
		}
	}

	@Override
	protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
		super.renderBg(graphics, partialTick, mouseX, mouseY);
		AmpBlockEntity amp = menu.amp();

		if (amp == null) {
			return;
		}

		graphics.fill(leftPos + 138, topPos + 22, leftPos + 184, topPos + 64, HOLE);

		for (Voice voice : Voice.ALL) {
			int lit = Math.round(AmpRenderer.level(amp, voice) * SEGMENTS);

			for (int i = 0; i < SEGMENTS; i++) {
				int x = leftPos + 142 + voice.ordinal() * 14;
				int y = topPos + 59 - i * 4;
				graphics.fill(x, y, x + 10, y + 3, AmpRenderer.segment(i, SEGMENTS, i < lit));
			}
		}

		for (int lamp = 0; lamp < 3; lamp++) {
			graphics.fill(leftPos + 191, topPos + 24 + lamp * 14, leftPos + 201, topPos + 34 + lamp * 14, HOLE);
			graphics.fill(leftPos + 192, topPos + 25 + lamp * 14, leftPos + 200, topPos + 33 + lamp * 14, AmpRenderer.lamp(amp, lamp));
		}

		double capacity = menu.get(AmpMenu.CAPACITY);
		double demand = menu.get(AmpMenu.DEMAND) / 10.0;
		bar(graphics, 14, 104, 192, capacity == 0 ? 0 : demand / capacity, demand > capacity ? 0xFFFF4A3D : 0xFF7FE05A);
		bar(graphics, 14, 126, 192, menu.get(AmpMenu.ENERGY) / 1000.0, 0xFF4AA8FF);
		int heat = menu.get(AmpMenu.HEAT);

		if (heat > 0) {
			bar(graphics, 14, 162, 192, heat / 1000.0, 0xFFFF4A3D);
		}
	}

	@Override
	protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
		line(graphics, title, 14, 8, TEXT);
		AmpBlockEntity amp = menu.amp();

		if (amp == null) {
			return;
		}

		line(graphics, Component.translatable("gui.subcraft.amp.demand", String.format(Locale.ROOT, "%.1f", menu.get(AmpMenu.DEMAND) / 10.0),
				menu.get(AmpMenu.CAPACITY)), 14, 94, TEXT);
		line(graphics, Component.translatable("gui.subcraft.amp.reserve", menu.get(AmpMenu.ENERGY) / 10), 14, 116, TEXT);
		line(graphics, amp.hasWall() ? Component.translatable("gui.subcraft.amp.wall", amp.getSpeakers(), menu.get(AmpMenu.AMPS))
				: Component.translatable("gui.subcraft.amp.no_wall"), 14, 138, amp.hasWall() ? TEXT : DIM);

		if (amp.hasWall()) {
			graphics.drawString(font, amp.getStatus().title(), 14, 149, TEXT, false);
		}
	}

	/** Le menu du jeu garde le glissement de souris pour ses cases ; ici il sert aux curseurs. */
	@Override
	public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
		return getFocused() != null && isDragging() && button == 0 ? getFocused().mouseDragged(mouseX, mouseY, button, dragX, dragY)
				: super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
	}

	@Override
	public boolean mouseReleased(double mouseX, double mouseY, int button) {
		for (StepSlider gain : gains) {
			gain.letGo();
		}

		return super.mouseReleased(mouseX, mouseY, button);
	}
}
