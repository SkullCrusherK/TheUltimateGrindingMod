package com.skullcrusherk.smpost;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.Component;

/** The button used in every SMPost menu. It can also be a checkbox or an on/off switch. */
public class FlatButton extends AbstractButton {
	private static final int GREEN = 0xFF4CC46A;

	private enum Kind { PLAIN, CHECK, SWITCH }

	private final Runnable action;
	private Kind kind = Kind.PLAIN;
	private boolean on;
	private int accent;

	public FlatButton(int x, int y, int width, String text, Runnable action) {
		super(x, y, width, 20, Component.literal(text));
		this.action = action;
		if (Minecraft.getInstance().font.width(text) > width - 10) hint(text);
	}

	/** Show a checkbox on the left. */
	public FlatButton check(boolean checked) {
		kind = Kind.CHECK;
		on = checked;
		if (Minecraft.getInstance().font.width(getMessage()) > width - 22) hint(getMessage().getString());
		return this;
	}

	/** Show an ON/OFF switch on the right. */
	public FlatButton toggle(boolean enabled) {
		kind = Kind.SWITCH;
		on = enabled;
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
	protected void renderContents(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
		Font font = Minecraft.getInstance().font;
		int x = getX();
		int y = getY();
		boolean lit = active && isHoveredOrFocused();
		graphics.fill(x, y, x + width, y + height, lit ? 0xFF3D4870 : 0xFF283150);
		if (accent != 0) graphics.fill(x, y + height - 2, x + width, y + height, accent);

		int textColor = active ? 0xFFF4F1E4 : 0xFF8A93B3;
		int textY = y + 6;
		switch (kind) {
			case PLAIN -> {
				String text = fit(font, width - 6);
				graphics.drawString(font, text, x + (width - font.width(text)) / 2, textY, textColor);
			}
			case CHECK -> {
				graphics.fill(x + 5, y + 5, x + 15, y + 15, on ? GREEN : 0xFF8A93B3);
				if (on) {
					// a pixel check mark
					graphics.fill(x + 7, y + 10, x + 9, y + 12, 0xFFFFFFFF);
					graphics.fill(x + 8, y + 11, x + 10, y + 13, 0xFFFFFFFF);
					graphics.fill(x + 10, y + 9, x + 12, y + 11, 0xFFFFFFFF);
					graphics.fill(x + 11, y + 7, x + 13, y + 9, 0xFFFFFFFF);
				} else {
					graphics.fill(x + 6, y + 6, x + 14, y + 14, 0xFF161B2E);
				}
				graphics.drawString(font, fit(font, width - 22), x + 19, textY, on ? 0xFF8FE3A3 : textColor);
			}
			case SWITCH -> {
				graphics.drawString(font, fit(font, width - 36), x + 6, textY, textColor);
				String state = on ? "ON" : "OFF";
				graphics.fill(x + width - 28, y + 4, x + width - 4, y + 16, on ? 0xFF2E8F4B : 0xFF4A5272);
				graphics.drawString(font, state, x + width - 16 - font.width(state) / 2, textY, 0xFFFFFFFF);
			}
		}
	}

	private String fit(Font font, int space) {
		String text = getMessage().getString();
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
