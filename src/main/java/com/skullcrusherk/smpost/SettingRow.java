package com.skullcrusherk.smpost;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** A setting: its name, what it does, and an on/off switch. Clicking anywhere on it flips the switch. */
public class SettingRow extends AbstractButton {
	public static final int HEIGHT = 30;

	private final String about;
	private final ItemStack icon;
	/** Null for a row with no switch. */
	private final Boolean on;
	private final Runnable flip;
	private boolean beta;

	public SettingRow(int x, int y, int width, String name, String about, String detail, ItemStack icon, Boolean on, Runnable flip) {
		super(x, y, width, HEIGHT, Component.literal(name));
		this.about = about;
		this.icon = icon;
		this.on = on;
		this.flip = flip;
		if (detail != null) setTooltip(Tooltip.create(Component.literal(detail)));
		else if (Minecraft.getInstance().font.width(about) > textSpace()) setTooltip(Tooltip.create(Component.literal(about)));
	}

	/** Put a small "Beta" box next to the name. */
	SettingRow beta(boolean beta) {
		this.beta = beta;
		return this;
	}

	private int textSpace() {
		return width - (on == null ? 14 : 48) - indent();
	}

	private int indent() {
		return icon.isEmpty() ? 0 : 20;
	}

	@Override
	protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
		Font font = Minecraft.getInstance().font;
		int x = getX();
		int y = getY();
		graphics.fill(x, y, x + width, y + height, on != null && isHoveredOrFocused() ? 0xFF31333C : 0xFF26272E);
		if (!icon.isEmpty()) graphics.item(icon, x + 7, y + 7);
		int textX = x + 8 + indent();
<<<<<<< HEAD
		graphics.text(font, FlatButton.fit(font, getMessage().getString(), textSpace()), textX, y + 5, 0xFFECECF1);
		graphics.text(font, FlatButton.fit(font, about, textSpace()), textX, y + 17, 0xFFA9ABB7, false);
=======
		graphics.text(font, FlatButton.fit(font, getMessage().getString(), textSpace() - (beta ? 34 : 0)), textX, y + 5, 0xFFECECF1);
		if (beta) {
			int box = textX + font.width(FlatButton.fit(font, getMessage().getString(), textSpace() - 34)) + 5;
			int end = box + font.width("Beta") + 5;
			graphics.fill(box, y + 3, end, y + 14, 0xFFFFC73A);
			graphics.fill(box + 1, y + 4, end - 1, y + 13, 0xFF3A3222);
			graphics.text(font, "Beta", box + 3, y + 5, 0xFFFFC73A, false);
		}
		graphics.text(font, FlatButton.fit(font, about, textSpace()), textX, y + 17, 0xFFA9ABB7, false);
>>>>>>> abccd43 (Search the player's inventory, remember opened ender chests, and mark restock highlights as beta)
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
