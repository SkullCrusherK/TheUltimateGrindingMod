package com.skullcrusherk.smpost;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

import java.util.ArrayList;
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

	private record Panel(String title, int color, List<Line> lines) { }

	public static void render(GuiGraphics graphics, DeltaTracker delta) {
		Minecraft mc = Minecraft.getInstance();
		if (!Config.get().hud || mc.options.hideGui || mc.level == null || mc.player == null) return;

		y = 6;
		if (TradeFinder.isRunning()) line(graphics, mc, TradeFinder.status(), 0xFF5CC8FF);
		if (ChestSearch.isActive()) line(graphics, mc, ChestSearch.status(), 0xFFFFC73A);
		if (Config.get().cureTimer) {
			for (String text : CureTimer.lines(mc)) line(graphics, mc, text, 0xFFFF9A6B);
		}
		if (Config.get().restockCounts) restocks(graphics, mc);

		List<Panel> panels = new ArrayList<>();
		Checklists.World world = Checklists.get(mc);
		if (Config.get().villagerShown && !world.goals.isEmpty()) {
			add(panels, "Villagers", Config.get().villagerView, 0xFF5CC8FF,
					Goals.sorted(world.goals).stream().map(goal -> new Line(Goals.label(mc, goal), Checklists.has(mc, goal))).toList());
		}
		for (Checklists.CustomList list : world.lists) {
			if (!list.shown) continue;
			add(panels, list.name, list.view, 0xFFFFD24A, list.items.stream().map(item -> new Line(item.text, item.done)).toList());
		}
		panels(graphics, mc, panels);
	}

	private static void add(List<Panel> panels, String name, Checklists.View view, int color, List<Line> all) {
		long done = all.stream().filter(Line::done).count();
		List<Line> shown = view == Checklists.View.LEFT ? all.stream().filter(line -> !line.done()).toList() : all;
		if (shown.isEmpty() && !all.isEmpty()) shown = List.of(new Line("All done!", true));
		panels.add(new Panel(name + " " + done + "/" + all.size(), color, shown));
	}

	/** Share the free height between the lists, so a long one can't push the others off screen. */
	private static void panels(GuiGraphics graphics, Minecraft mc, List<Panel> panels) {
		int room = graphics.guiHeight() - 50 - y;
		for (int i = 0; i < panels.size(); i++) {
			Panel panel = panels.get(i);
			int laterNeeds = 0;
			for (Panel later : panels.subList(i + 1, panels.size())) laterNeeds += height(later.lines().size());
			int share = Math.max(room / (panels.size() - i), room - laterNeeds);
			int fits = (share - height(0)) / LINE;
			if (fits < 1) return;

			List<String> texts = new ArrayList<>();
			List<Integer> colors = new ArrayList<>();
			texts.add(panel.title());
			colors.add(panel.color());
			boolean cut = panel.lines().size() > fits;
			int count = cut ? fits - 1 : panel.lines().size();
			for (Line line : panel.lines().subList(0, count)) {
				texts.add((line.done() ? "\u2714 " : "- ") + line.text());
				colors.add(line.done() ? GREEN : WHITE);
			}
			if (cut) {
				texts.add("+" + (panel.lines().size() - count) + " more");
				colors.add(0xFFB9C1DC);
			}

			y += 4;
			int width = texts.stream().mapToInt(mc.font::width).max().orElse(0);
			graphics.fill(X - 3, y - 2, X + width + 3, y + LINE * texts.size() - 2, BACKGROUND);
			for (int t = 0; t < texts.size(); t++) {
				graphics.drawString(mc.font, texts.get(t), X, y, colors.get(t));
				y += LINE;
			}
			room -= 4 + LINE * texts.size();
		}
	}

	/** Height of a list with its title and the gap above it. */
	private static int height(int lines) {
		return 4 + LINE * (lines + 1);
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
}
