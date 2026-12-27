package fr.sbcr.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;

/** Cadre rouillé et dessins communs aux interfaces du groupe et de l'ampli. */
abstract class MachineScreen<T extends AbstractContainerMenu> extends AbstractContainerScreen<T> {
	static final int TEXT = 0xE8E0D0;
	static final int DIM = 0x9A9288;
	static final int HOLE = 0xFF17151A;

	MachineScreen(T menu, Inventory inventory, Component title) {
		super(menu, inventory, title);
	}

	void send(int button) {
		minecraft.gameMode.handleInventoryButtonClick(menu.containerId, button);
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

		for (int x : new int[] {leftPos + 5, right - 8}) {
			for (int y : new int[] {topPos + 5, bottom - 8}) {
				graphics.fill(x, y, x + 3, y + 3, 0xFF8B8D94);
				graphics.fill(x + 1, y + 1, x + 3, y + 3, 0xFF5D5F66);
			}
		}
	}

	/** Barre horizontale, share de 0 à 1. */
	void bar(GuiGraphics graphics, int x, int y, int width, double share, int color) {
		graphics.fill(leftPos + x, topPos + y, leftPos + x + width, topPos + y + 6, HOLE);
		graphics.fill(leftPos + x + 1, topPos + y + 1, leftPos + x + 1 + (int) Math.round((width - 2) * Math.min(1, share)), topPos + y + 5, color);
	}

	void line(GuiGraphics graphics, Component text, int x, int y, int color) {
		graphics.drawString(font, font.plainSubstrByWidth(text.getString(), imageWidth - x - 8), x, y, color, false);
	}
}
