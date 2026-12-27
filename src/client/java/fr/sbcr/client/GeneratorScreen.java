package fr.sbcr.client;

import java.util.Locale;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;

import fr.sbcr.energy.GeneratorMenu;

/** Interface du groupe : combustible, temps restant, production, marche et arrêt. */
public class GeneratorScreen extends MachineScreen<GeneratorMenu> {
	private Button power;

	public GeneratorScreen(GeneratorMenu menu, Inventory inventory, Component title) {
		super(menu, inventory, title);
		imageHeight = 174;
	}

	@Override
	protected void init() {
		super.init();
		power = addRenderableWidget(Button.builder(Component.empty(), button -> send(0)).bounds(leftPos + 100, topPos + 18, 64, 20).build());
	}

	@Override
	protected void containerTick() {
		power.setMessage(Component.translatable(menu.get(GeneratorMenu.RUNNING) == 1 ? "gui.subcraft.generator.off" : "gui.subcraft.generator.on"));
	}

	@Override
	protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
		super.renderBg(graphics, partialTick, mouseX, mouseY);

		for (Slot slot : menu.slots) {
			int x = leftPos + slot.x;
			int y = topPos + slot.y;
			graphics.fill(x - 1, y - 1, x + 17, y + 17, 0xFF5D5F66);
			graphics.fill(x, y, x + 16, y + 16, HOLE);
		}

		bar(graphics, 52, 56, 112, menu.get(GeneratorMenu.BURN_SHARE) / 1000.0, 0xFFE8883A);
		bar(graphics, 52, 78, 112, menu.get(GeneratorMenu.ENERGY_SHARE) / 1000.0, 0xFF7FE05A);
	}

	@Override
	protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
		line(graphics, title, 14, 8, TEXT);
		int production = menu.get(GeneratorMenu.PRODUCTION);
		line(graphics, Component.translatable("gui.subcraft.generator.production", production), 14, 24, production > 0 ? 0x7FE05A : DIM);
		int seconds = menu.get(GeneratorMenu.BURN_SECONDS);
		line(graphics, Component.translatable("gui.subcraft.generator.time", String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60)), 52, 46, TEXT);
		line(graphics, Component.translatable("gui.subcraft.generator.reserve", menu.get(GeneratorMenu.ENERGY_SHARE) / 10), 52, 68, TEXT);
	}
}
