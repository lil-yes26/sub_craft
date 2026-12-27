package fr.sbcr.client;

import java.util.ArrayList;
import java.util.List;

import com.mojang.blaze3d.systems.RenderSystem;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;

import fr.sbcr.machine.FaceMode;
import fr.sbcr.machine.MachineRecipe;
import fr.sbcr.machine.ProcessorBlockEntity;
import fr.sbcr.machine.ProcessorMenu;
import fr.sbcr.machine.ProcessorStatus;

/** Interface des trois machines : cases, progression, énergie, faces et, pour l'assembleuse, liste des recettes. */
public class ProcessorScreen extends MachineScreen<ProcessorMenu> {
	private static final int LIST_X = 12;
	private static final int LIST_Y = 20;
	private static final int LIST_ROWS = 5;
	private static final int FACE_X = 176;
	private static final int FACE_Y = 22;
	private static final int FACE_SIZE = 15;
	/** Patron déplié, dans l'ordre de FaceMode.Side : façade, arrière, gauche, droite, dessus, dessous. */
	private static final int[][] FACES = {{1, 1}, {2, 2}, {0, 1}, {2, 1}, {1, 0}, {1, 2}};
	private static final int AUTO_X = 171;
	private static final int AUTO_Y = 72;
	private static final int AUTO_WIDTH = 56;
	private int scroll;

	public ProcessorScreen(ProcessorMenu menu, Inventory inventory, Component title) {
		super(menu, inventory, title);
		imageWidth = 232;
		imageHeight = 196;
	}

	private static boolean inside(double x, double y, int left, int top, int width, int height) {
		return x >= left && x < left + width && y >= top && y < top + height;
	}

	private ProcessorStatus status() {
		return ProcessorStatus.byOrdinal(menu.get(ProcessorMenu.STATUS));
	}

	/** Recette de la liste sous la souris, ou -1. */
	private int recipeAt(double mouseX, double mouseY) {
		int x = (int) Math.floor((mouseX - leftPos - LIST_X) / 18);
		int y = (int) Math.floor((mouseY - topPos - LIST_Y) / 18);
		int index = (y + scroll) * 2 + x;
		return x >= 0 && x < 2 && y >= 0 && y < LIST_ROWS && index < menu.recipes().size() ? index : -1;
	}

	private int faceAt(double mouseX, double mouseY) {
		for (int i = 0; i < FACES.length; i++) {
			if (inside(mouseX - leftPos, mouseY - topPos, FACE_X + FACES[i][0] * 16, FACE_Y + FACES[i][1] * 16, FACE_SIZE, FACE_SIZE)) {
				return i;
			}
		}

		return -1;
	}

	private boolean isOnAuto(double mouseX, double mouseY) {
		return inside(mouseX - leftPos, mouseY - topPos, AUTO_X, AUTO_Y, AUTO_WIDTH, 14);
	}

	private int maxScroll() {
		return Math.max(0, (menu.recipes().size() + 1) / 2 - LIST_ROWS);
	}

	@Override
	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		int face = faceAt(mouseX, mouseY);
		int recipe = recipeAt(mouseX, mouseY);
		int sent = face >= 0 ? (button == 1 ? ProcessorMenu.FACE_BACK : ProcessorMenu.FACE_NEXT) + face : recipe >= 0 ? ProcessorMenu.RECIPES + recipe
				: isOnAuto(mouseX, mouseY) ? ProcessorMenu.AUTO : -1;

		if (sent < 0) {
			return super.mouseClicked(mouseX, mouseY, button);
		}

		minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1));
		send(sent);
		return true;
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double sideways, double amount) {
		if (inside(mouseX - leftPos, mouseY - topPos, LIST_X, LIST_Y, 36, LIST_ROWS * 18)) {
			scroll = Math.clamp(scroll - (int) Math.signum(amount), 0, maxScroll());
			return true;
		}

		return super.mouseScrolled(mouseX, mouseY, sideways, amount);
	}

	@Override
	protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
		super.renderBg(graphics, partialTick, mouseX, mouseY);
		ProcessorBlockEntity processor = menu.processor();

		for (Slot slot : menu.slots) {
			hole(graphics, slot.x, slot.y, slot.index >= menu.machine().inputs() && slot.index < menu.machine().slots() ? 0xFFB86A35 : 0xFF5D5F66);
		}

		// Flèche de progression.
		int x = leftPos + 119;
		int y = topPos + 48;
		int done = Math.round(26 * menu.get(ProcessorMenu.PROGRESS) / 1000F);

		for (int i = 0; i < 26; i++) {
			int half = i < 18 ? 2 : (26 - i) * 3 / 4;
			graphics.fill(x + i, y + 4 - half, x + i + 1, y + 4 + half, i < done ? 0xFFE8883A : 0xFF45424A);
		}

		bar(graphics, 60, 98, 108, menu.get(ProcessorMenu.ENERGY) / 1000.0, 0xFF7FE05A);

		if (processor == null) {
			return;
		}

		for (int i = 0; i < FACES.length; i++) {
			int left = leftPos + FACE_X + FACES[i][0] * 16;
			int top = topPos + FACE_Y + FACES[i][1] * 16;
			graphics.fill(left, top, left + FACE_SIZE, top + FACE_SIZE, faceAt(mouseX, mouseY) == i ? 0xFFE8E0D0 : 0xFF141216);
			graphics.fill(left + 1, top + 1, left + FACE_SIZE - 1, top + FACE_SIZE - 1, processor.mode(FaceMode.Side.ALL[i]).color());
		}

		int border = isOnAuto(mouseX, mouseY) ? 0xFFE8E0D0 : 0xFF141216;
		graphics.fill(leftPos + AUTO_X, topPos + AUTO_Y, leftPos + AUTO_X + AUTO_WIDTH, topPos + AUTO_Y + 14, border);
		graphics.fill(leftPos + AUTO_X + 1, topPos + AUTO_Y + 1, leftPos + AUTO_X + AUTO_WIDTH - 1, topPos + AUTO_Y + 13,
				processor.isAutoOutput() ? 0xFF8A4A1E : 0xFF3A373E);

		if (menu.machine().isChosen()) {
			recipes(graphics, processor, mouseX, mouseY);
			ghosts(graphics, processor);
		}
	}

	private void hole(GuiGraphics graphics, int x, int y, int border) {
		graphics.fill(leftPos + x - 1, topPos + y - 1, leftPos + x + 17, topPos + y + 17, border);
		graphics.fill(leftPos + x, topPos + y, leftPos + x + 16, topPos + y + 16, HOLE);
	}

	private void recipes(GuiGraphics graphics, ProcessorBlockEntity processor, int mouseX, int mouseY) {
		List<RecipeHolder<MachineRecipe>> recipes = menu.recipes();
		scroll = Math.min(scroll, maxScroll());

		for (int i = scroll * 2; i < Math.min(recipes.size(), (scroll + LIST_ROWS) * 2); i++) {
			int x = LIST_X + i % 2 * 18 + 1;
			int y = LIST_Y + (i / 2 - scroll) * 18 + 1;
			boolean chosen = recipes.get(i).id().equals(processor.getSelected());
			hole(graphics, x, y, chosen ? 0xFF7FE05A : recipeAt(mouseX, mouseY) == i ? 0xFFE8E0D0 : 0xFF45424A);
			// Fond clair : les caissons sont noirs.
			graphics.fill(leftPos + x, topPos + y, leftPos + x + 16, topPos + y + 16, 0xFF7D7A86);
			graphics.renderItem(recipes.get(i).value().result(), leftPos + x, topPos + y);
		}

		if (maxScroll() > 0) {
			int height = LIST_ROWS * 18;
			int top = topPos + LIST_Y + (height - 14) * scroll / maxScroll();
			graphics.fill(leftPos + LIST_X + 38, topPos + LIST_Y, leftPos + LIST_X + 40, topPos + LIST_Y + height, HOLE);
			graphics.fill(leftPos + LIST_X + 38, top, leftPos + LIST_X + 40, top + 14, 0xFF8B8D94);
		}
	}

	private List<ItemStack> inputs() {
		return menu.slots.subList(0, menu.machine().inputs()).stream().map(Slot::getItem).toList();
	}

	/** Montre dans les cases vides ce que la recette choisie attend encore. */
	private void ghosts(GuiGraphics graphics, ProcessorBlockEntity processor) {
		RecipeHolder<MachineRecipe> recipe = processor.selectedRecipe();

		if (recipe == null) {
			return;
		}

		List<Slot> empty = new ArrayList<>(menu.slots.subList(0, menu.machine().inputs()).stream().filter(slot -> !slot.hasItem()).toList());

		for (MachineRecipe.Need need : recipe.value().ingredients()) {
			if (empty.isEmpty() || inputs().stream().anyMatch(need.ingredient()::test)) {
				continue;
			}

			Slot slot = empty.remove(0);
			ItemStack shown = example(need).copyWithCount(need.count());
			graphics.renderItem(shown, leftPos + slot.x, topPos + slot.y);
			graphics.renderItemDecorations(font, shown, leftPos + slot.x, topPos + slot.y);
			RenderSystem.disableDepthTest();
			graphics.fill(RenderType.guiGhostRecipeOverlay(), leftPos + slot.x, topPos + slot.y, leftPos + slot.x + 16, topPos + slot.y + 16, 0xB017151A);
			RenderSystem.enableDepthTest();
		}
	}

	/** Un objet accepté par l'ingrédient ; il change toutes les secondes s'il y en a plusieurs. */
	private static ItemStack example(MachineRecipe.Need need) {
		ItemStack[] items = need.ingredient().getItems();
		return items.length == 0 ? ItemStack.EMPTY : items[(int) (System.currentTimeMillis() / 1000 % items.length)];
	}

	@Override
	protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
		line(graphics, title, 14, 8, TEXT);
		ProcessorStatus status = status();
		Component text = status.title();

		if (status == ProcessorStatus.MISSING) {
			MachineRecipe.Need need = missing();

			if (need != null) {
				text = Component.translatable("machine.subcraft.missing_item", need.count(), example(need).getHoverName()).withStyle(ChatFormatting.GOLD);
			}
		}

		Integer color = text.getStyle().getColor() == null ? null : text.getStyle().getColor().getValue();
		graphics.drawString(font, font.plainSubstrByWidth(text.getString(), 164), 60, 86, color == null ? TEXT : color, false);
		ProcessorBlockEntity processor = menu.processor();
		graphics.drawCenteredString(font, Component.translatable(processor != null && processor.isAutoOutput() ? "gui.subcraft.auto.on" : "gui.subcraft.auto.off"),
				AUTO_X + AUTO_WIDTH / 2, AUTO_Y + 3, TEXT);
	}

	/** Premier ingrédient qui manque, si le contenu ne laisse aucun doute sur la recette voulue. */
	private MachineRecipe.Need missing() {
		ProcessorBlockEntity processor = menu.processor();
		List<ItemStack> inputs = inputs();

		if (processor == null) {
			return null;
		}

		if (menu.machine().isChosen()) {
			RecipeHolder<MachineRecipe> recipe = processor.selectedRecipe();
			return recipe == null ? null : recipe.value().missing(inputs).orElse(null);
		}

		List<RecipeHolder<MachineRecipe>> possible = menu.machine().list(minecraft.level).stream().filter(recipe -> recipe.value().fits(inputs)).toList();
		return possible.size() == 1 ? possible.get(0).value().missing(inputs).orElse(null) : null;
	}

	@Override
	protected void renderTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
		super.renderTooltip(graphics, mouseX, mouseY);
		ProcessorBlockEntity processor = menu.processor();
		int face = faceAt(mouseX, mouseY);
		int recipe = recipeAt(mouseX, mouseY);

		if (processor == null || !menu.getCarried().isEmpty()) {
			return;
		}

		List<Component> lines = new ArrayList<>();

		if (face >= 0) {
			FaceMode.Side side = FaceMode.Side.ALL[face];
			lines.add(Component.translatable(side.key()));
			lines.add(Component.translatable(processor.mode(side).key()).withColor(processor.mode(side).color() & 0xFFFFFF));
			lines.add(Component.translatable("gui.subcraft.face.help").withStyle(ChatFormatting.DARK_GRAY));
		} else if (isOnAuto(mouseX, mouseY)) {
			lines.add(Component.translatable("gui.subcraft.auto.help"));
		} else if (inside(mouseX - leftPos, mouseY - topPos, 60, 96, 108, 10)) {
			long capacity = processor.storage().getCapacity();
			lines.add(Component.translatable("tooltip.subcraft.energy", capacity * menu.get(ProcessorMenu.ENERGY) / 1000, capacity));
			lines.add(Component.translatable("gui.subcraft.machine.consumption", menu.get(ProcessorMenu.CONSUMPTION)).withStyle(ChatFormatting.GRAY));
		} else if (recipe >= 0) {
			MachineRecipe value = menu.recipes().get(recipe).value();
			lines.add(value.result().getHoverName());
			value.ingredients().forEach(need -> lines.add(Component.translatable("gui.subcraft.need", need.count(), example(need).getHoverName())
					.withStyle(ChatFormatting.GRAY)));
		}

		if (!lines.isEmpty()) {
			graphics.renderComponentTooltip(font, lines, mouseX, mouseY);
		}
	}
}
