package com.skullcrusherk.smpost;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

/** Just the search bar over the game, so you can watch things light up as you type. */
public class ChestSearchScreen extends Screen {
	private EditBox box;

	public ChestSearchScreen() {
		super(Component.literal("Search chests and villagers"));
	}

	@Override
	protected void init() {
		box = addRenderableWidget(ChestSearch.bar(minecraft, width, height));
		addRenderableWidget(new FlatButton(box.getX() + box.getWidth() + 4, box.getY(), 40, 18, "Clear", () -> {
			ChestSearch.setQuery("");
			onClose();
		}));
		setInitialFocus(box);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.isConfirmation() && getFocused() == box) {
			onClose();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
		// Keep the world clear so the highlighted chests are easy to see.
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
		super.extractRenderState(graphics, mouseX, mouseY, delta);
		String text = ChestSearch.isActive() ? ChestSearch.result() : "Finds items in chests and villagers you've opened";
		graphics.fill(width / 2 - font.width(text) / 2 - 4, height - 38, width / 2 + font.width(text) / 2 + 4, height - 25, 0xA0101115);
		graphics.centeredText(font, text, width / 2, height - 35, 0xFFFFC73A);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
