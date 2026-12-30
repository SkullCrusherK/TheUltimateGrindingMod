package com.skullcrusherk.smpost;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.network.chat.Component;

import java.util.function.Consumer;

/** Picks a size from normal (1x) up to the biggest, in quarter steps. */
public class SizeSlider extends AbstractSliderButton {
	private final int color;
	private final Consumer<Float> changed;

	public SizeSlider(int x, int y, int width, int height, float size, int color, Consumer<Float> changed) {
		super(x, y, width, height, Component.empty(), (size - 1) / (BigItems.MAX - 1));
		this.color = color;
		this.changed = changed;
		updateMessage();
	}

	private float size() {
		return Math.round((1 + value * (BigItems.MAX - 1)) * 4) / 4.0F;
	}

	@Override
	protected void updateMessage() {
		String text = String.valueOf(size());
		setMessage(Component.literal((text.endsWith(".0") ? text.substring(0, text.length() - 2) : text) + "x"));
	}

	@Override
	protected void applyValue() {
		changed.accept(size());
	}

	@Override
	public void extractWidgetRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
		Font font = Minecraft.getInstance().font;
		int x = getX();
		int y = getY();
		int knob = x + (int) (value * (width - 6));
		graphics.fill(x, y, x + width, y + height, isHoveredOrFocused() ? 0xFF3D404B : 0xFF33353F);
		graphics.fill(x, y + height - 2, knob, y + height, color);
		graphics.fill(knob, y, knob + 6, y + height, color);
		graphics.centeredText(font, getMessage(), x + width / 2, y + (height - 8) / 2, 0xFFFFFFFF);
	}
}
