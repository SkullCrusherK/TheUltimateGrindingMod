package com.skullcrusherk.grindkit;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

import java.util.Map;

/** Small text panel in the top left. */
public class Hud {
	private static final int WHITE = 0xFFFFFFFF;

	public static void render(GuiGraphics graphics, DeltaTracker delta) {
		Minecraft mc = Minecraft.getInstance();
		if (!Config.get().hud || mc.options.hideGui || mc.level == null || mc.player == null) return;

		int y = 6;
		if (TradeFinder.isRunning()) {
			graphics.drawString(mc.font, TradeFinder.status(), 6, y, 0xFF55FFFF);
			y += 11;
		}
		for (String line : CureTimer.lines(mc)) {
			graphics.drawString(mc.font, line, 6, y, 0xFFFFAA00);
			y += 11;
		}
		for (Map.Entry<String, int[]> job : RestockTracker.summary(mc).entrySet()) {
			int x = 6;
			graphics.drawString(mc.font, job.getKey() + ":", x, y, WHITE);
			x += mc.font.width(job.getKey() + ": ");
			for (RestockTracker.Stock stock : RestockTracker.Stock.values()) {
				int count = job.getValue()[stock.ordinal()];
				if (count == 0) continue;
				String text = count + switch (stock) {
					case READY -> " ready ";
					case SOLD_OUT -> " out ";
					case MAYBE -> " maybe ";
				};
				graphics.drawString(mc.font, text, x, y, 0xFF000000 | stock.color);
				x += mc.font.width(text);
			}
			y += 11;
		}
	}
}
