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

/** Shows an item, or "Add icon" when there isn't one. */
public class IconButton extends AbstractButton {
	private final ItemStack icon;
	private final Runnable action;
	private boolean dimmed;

	public IconButton(int x, int y, int width, int height, ItemStack icon, String hint, Runnable action) {
		super(x, y, width, height, Component.literal(hint));
		this.icon = icon;
		this.action = action;
		setTooltip(Tooltip.create(getMessage()));
	}

	/** Grayed out, for something that isn't there. The hint still shows. */
	public IconButton dimmed() {
		dimmed = true;
		active = false;
		return this;
	}

	/** An icon next to a list entry. It's wider when it has to say "Add icon". */
	public static IconButton forEntry(int x, int y, int height, ItemStack icon, Runnable action) {
		return new IconButton(x, y, width(icon), height, icon, icon.isEmpty() ? "Add icon" : "Change icon", action);
	}

	public static int width(ItemStack icon) {
		return icon.isEmpty() ? 52 : 20;
	}

	@Override
	protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
		int x = getX();
		int y = getY();
		graphics.fill(x, y, x + width, y + height, isHoveredOrFocused() ? 0xFF464956 : 0xFF33353F);
		if (icon.isEmpty()) {
			Font font = Minecraft.getInstance().font;
			graphics.text(font, "Add icon", x + (width - font.width("Add icon")) / 2, y + (height - 8) / 2, 0xFFB9BBC6);
		} else {
			graphics.item(icon, x + (width - 16) / 2, y + (height - 16) / 2);
			if (dimmed) graphics.fill(x, y, x + width, y + height, 0xB81B1C21);
		}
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
