package com.skullcrusherk.smpost;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

import java.util.List;
import java.util.Map;

/** Everything drawn on screen while playing, stacked down the left side. */
public class Hud {
	private static final int X = 6;
	private static final int LINE = 11;
	private static final int WHITE = 0xFFFFFFFF;
	private static final int GREEN = 0xFF55FF55;
	private static final int BACKGROUND = 0x70101420;

	private static int y;

	private record Line(String text, boolean done) { }

	public static void render(GuiGraphics graphics, DeltaTracker delta) {
		Minecraft mc = Minecraft.getInstance();
		if (!Config.get().hud || mc.options.hideGui || mc.level == null || mc.player == null) return;

		y = 6;
		if (TradeFinder.isRunning()) line(graphics, mc, TradeFinder.status(), 0xFF5CC8FF);
		if (Config.get().cureTimer) {
			for (String text : CureTimer.lines(mc)) line(graphics, mc, text, 0xFFFF9A6B);
		}
		if (Config.get().restockCounts) restocks(graphics, mc);

		Checklists.World world = Checklists.get(mc);
		if (!world.goals.isEmpty()) {
			List<Line> lines = world.goals.stream().map(goal -> new Line(Goals.label(mc, goal), Checklists.has(mc, goal))).toList();
			checklist(graphics, mc, "Villagers", Config.get().villagerView, lines, 0xFF5CC8FF);
		}
		for (Checklists.CustomList list : world.lists) {
			checklist(graphics, mc, list.name, list.view, list.items.stream().map(item -> new Line(item.text, item.done)).toList(), 0xFFFFD24A);
		}
	}

	private static void line(GuiGraphics graphics, Minecraft mc, String text, int color) {
		graphics.fill(X - 3, y - 2, X + mc.font.width(text) + 3, y + LINE - 2, BACKGROUND);
		graphics.drawString(mc.font, text, X, y, color);
		y += LINE;
	}

	private static void restocks(GuiGraphics graphics, Minecraft mc) {
		for (Map.Entry<String, int[]> job : RestockTracker.summary(mc).entrySet()) {
			int start = X;
			String name = job.getKey() + ": ";
			int width = mc.font.width(name);
			String[] parts = new String[3];
			for (RestockTracker.Stock stock : RestockTracker.Stock.values()) {
				int count = job.getValue()[stock.ordinal()];
				if (count == 0) continue;
				parts[stock.ordinal()] = count + switch (stock) {
					case READY -> " ready ";
					case SOLD_OUT -> " out ";
					case MAYBE -> " maybe ";
				};
				width += mc.font.width(parts[stock.ordinal()]);
			}
			graphics.fill(X - 3, y - 2, X + width, y + LINE - 2, BACKGROUND);
			graphics.drawString(mc.font, name, start, y, WHITE);
			start += mc.font.width(name);
			for (RestockTracker.Stock stock : RestockTracker.Stock.values()) {
				String part = parts[stock.ordinal()];
				if (part == null) continue;
				graphics.drawString(mc.font, part, start, y, 0xFF000000 | stock.color);
				start += mc.font.width(part);
			}
			y += LINE;
		}
	}

	private static void checklist(GuiGraphics graphics, Minecraft mc, String title, Checklists.View view, List<Line> all, int color) {
		if (view == Checklists.View.OFF) return;
		int bottom = graphics.guiHeight() - 50;
		if (y + 4 + LINE * 2 > bottom) return;

		y += 4;
		long done = all.stream().filter(Line::done).count();
		line(graphics, mc, title + " " + done + "/" + all.size(), color);

		List<Line> shown = view == Checklists.View.LEFT ? all.stream().filter(item -> !item.done()).toList() : all;
		if (shown.isEmpty() && !all.isEmpty()) line(graphics, mc, "\u2714 All done!", GREEN);
		for (int i = 0; i < shown.size(); i++) {
			int rest = shown.size() - i;
			if (rest > 1 && y + LINE * 2 > bottom) {
				line(graphics, mc, "+" + rest + " more", 0xFFB9C1DC);
				return;
			}
			Line item = shown.get(i);
			line(graphics, mc, (item.done() ? "\u2714 " : "- ") + item.text(), item.done() ? GREEN : WHITE);
		}
	}
}
