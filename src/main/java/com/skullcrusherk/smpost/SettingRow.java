package com.skullcrusherk.smpost;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.Component;

/** A setting: its name, what it does, and an on/off switch. Clicking anywhere on it flips the switch. */
public class SettingRow extends AbstractButton {
	public static final int HEIGHT = 30;

	private final String about;
	/** Null for a row with no switch. */
	private final Boolean on;
	private final Runnable flip;

	public SettingRow(int x, int y, int width, String name, String about, Boolean on, Runnable flip) {
		super(x, y, width, HEIGHT, Component.literal(name));
		this.about = about;
		this.on = on;
		this.flip = flip;
		if (Minecraft.getInstance().font.width(about) > textSpace()) setTooltip(Tooltip.create(Component.literal(about)));
	}

	private int textSpace() {
		return width - (on == null ? 14 : 48);
	}

	@Override
	protected void renderContents(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
		Font font = Minecraft.getInstance().font;
		int x = getX();
		int y = getY();
		graphics.fill(x, y, x + width, y + height, on != null && isHoveredOrFocused() ? 0xFF31333C : 0xFF26272E);
		graphics.drawString(font, FlatButton.fit(font, getMessage().getString(), textSpace()), x + 8, y + 5, 0xFFECECF1);
		graphics.drawString(font, FlatButton.fit(font, about, textSpace()), x + 8, y + 17, 0xFFA9ABB7, false);
		if (on == null) return;

		int track = x + width - 34;
		graphics.fill(track, y + 8, track + 26, y + 21, on ? 0xFF2F9E55 : 0xFF50525E);
		int knob = on ? track + 15 : track + 2;
		graphics.fill(knob, y + 10, knob + 9, y + 19, 0xFFFFFFFF);
	}

	@Override
	public void onPress(InputWithModifiers input) {
		if (on != null) flip.run();
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
		defaultButtonNarrationText(output);
	}
}
