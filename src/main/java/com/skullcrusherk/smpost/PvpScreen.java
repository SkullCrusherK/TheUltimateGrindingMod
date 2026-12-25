package com.skullcrusherk.smpost;

import net.minecraft.client.gui.GuiGraphics;

public class PvpScreen extends MenuScreen {
	public PvpScreen() {
		super("PVP", Tab.PVP, null);
	}

	@Override
	protected void build() { }

	@Override
	protected void buildRows() {
		footer();
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
		super.render(graphics, mouseX, mouseY, delta);
		int middle = (top + bottom) / 2 - 16;
		text(graphics, "Coming soon", middle, 0xFFFF9A6B);
		text(graphics, "PvP overlays will live here.", middle + 14, 0xFFC9CFE4);
	}
}
