package com.skullcrusherk.smpost;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.Component;

/** One arm of the signpost at the top of the menu. */
public class SignTab extends AbstractButton {
	private final MenuScreen.Tab tab;
	private final boolean selected;

	public SignTab(int x, int y, int width, MenuScreen.Tab tab, boolean selected) {
		super(x, y, width, 18, Component.literal(tab.name()));
		this.tab = tab;
		this.selected = selected;
	}

	@Override
	protected void renderContents(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
		Font font = Minecraft.getInstance().font;
		int color = selected ? tab.color : isHoveredOrFocused() ? tab.hover : tab.dim;
		int right = getX() + width - 8;
		graphics.fill(getX(), getY(), right, getY() + height, color);
		graphics.fill(right, getY() + 3, right + 4, getY() + height - 3, color);
		graphics.fill(right + 4, getY() + 6, right + 8, getY() + height - 6, color);
		String text = getMessage().getString();
		graphics.drawString(font, text, getX() + (width - 8 - font.width(text)) / 2, getY() + 5, selected ? 0xFF1A1430 : 0xFFF4F1E4, !selected);
	}

	@Override
	public void onPress(InputWithModifiers input) {
		if (!selected) Minecraft.getInstance().setScreen(tab.open());
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
		defaultButtonNarrationText(output);
	}
}
