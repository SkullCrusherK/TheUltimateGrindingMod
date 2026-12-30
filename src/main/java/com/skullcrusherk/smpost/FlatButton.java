package com.skullcrusherk.smpost;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.Component;

/** The button used in every SMPost menu. It can also be a checkbox. */
public class FlatButton extends AbstractButton {
	private static final int GREEN = 0xFF2F9E55;

	private final Runnable action;
	private boolean checkbox;
	private boolean checked;
	private boolean left;
	private int accent;

	public FlatButton(int x, int y, int width, int height, String text, Runnable action) {
		super(x, y, width, height, Component.literal(text));
		this.action = action;
		if (Minecraft.getInstance().font.width(text) > width - 6) hint(text);
	}

	/** Show a checkbox on the left. */
	public FlatButton check(boolean on) {
		checkbox = true;
		checked = on;
		if (Minecraft.getInstance().font.width(getMessage()) > width - 24) hint(getMessage().getString());
		return this;
	}

	/** Line the text up on the left. */
	public FlatButton left() {
		left = true;
		return this;
	}

	/** A colored bar along the bottom, for the selected or most important button. */
	public FlatButton accent(int color) {
		accent = color;
		return this;
	}

	public FlatButton hint(String text) {
		setTooltip(Tooltip.create(Component.literal(text)));
		return this;
	}

	public FlatButton enabled(boolean enabled) {
		active = enabled;
		return this;
	}

	@Override
	protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
		Font font = Minecraft.getInstance().font;
		int x = getX();
		int y = getY();
		graphics.fill(x, y, x + width, y + height, active && isHoveredOrFocused() ? 0xFF464956 : checkbox ? 0xFF26272E : 0xFF33353F);
		if (accent != 0) graphics.fill(x, y + height - 2, x + width, y + height, accent);

		int color = active ? 0xFFECECF1 : 0xFF8B8D99;
		int textY = y + (height - 8) / 2;
		if (checkbox) {
			int box = y + (height - 10) / 2;
			graphics.fill(x + 5, box, x + 15, box + 10, checked ? GREEN : 0xFF8B8D99);
			if (checked) {
				// a pixel check mark
				graphics.fill(x + 7, box + 5, x + 9, box + 7, 0xFFFFFFFF);
				graphics.fill(x + 8, box + 6, x + 10, box + 8, 0xFFFFFFFF);
				graphics.fill(x + 10, box + 4, x + 12, box + 6, 0xFFFFFFFF);
				graphics.fill(x + 11, box + 2, x + 13, box + 4, 0xFFFFFFFF);
			} else {
				graphics.fill(x + 6, box + 1, x + 14, box + 9, 0xFF141519);
			}
			graphics.text(font, fit(font, getMessage().getString(), width - 24), x + 20, textY, checked ? 0xFF7FDB9A : color);
		} else {
			String text = fit(font, getMessage().getString(), width - 4);
			graphics.text(font, text, left ? x + 6 : x + (width - font.width(text)) / 2, textY, color);
		}
	}

	/** Shorten text that doesn't fit. */
	static String fit(Font font, String text, int space) {
		return font.width(text) <= space ? text : font.plainSubstrByWidth(text, space - font.width("..")).trim() + "..";
	}

	@Override
	public void onPress(InputWithModifiers input) {
		action.run();
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
		defaultButtonNarrationText(output);
	}
}
