package com.skullcrusherk.smpost;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Everything drawn on screen while playing. Each piece can be moved and resized in the editor; pieces that
 * haven't been moved stack up in the top left.
 */
public class Hud {
	private static final String END_CITY = "endcity";
	private static final int LINE = 11;
	private static final int PAD = 3;
	private static final int ICON = 11;
	private static final int STACK_GAP = 4;
	private static final int WHITE = 0xFFFFFFFF;
	private static final int GREEN = 0xFF55FF55;
	private static final int BACKGROUND = 0x70101420;

	/** Where the player put a piece: its distance from the nearest edges, and its size. */
	public static class Place {
		public boolean fromRight;
		public boolean fromBottom;
		public int x;
		public int y;
		public float scale = 1.0F;
	}

	private record Part(String text, int color) { }

	/** The angle is for lines that start with an arrow. Null for the rest. */
	private record Line(ItemStack icon, List<Part> parts, Float angle) {
		Line(ItemStack icon, List<Part> parts) {
			this(icon, parts, null);
		}

		Line(List<Part> parts) {
			this(ItemStack.EMPTY, parts);
		}

		static Line arrow(float angle, String text, int color) {
			return new Line(ItemStack.EMPTY, List.of(new Part(text, color)), angle);
		}

		static Line of(String text, int color) {
			return new Line(List.of(new Part(text, color)));
		}

		static Line of(ItemStack icon, String text, int color) {
			return new Line(icon, List.of(new Part(text, color)));
		}

		int width(Minecraft mc) {
			return parts.stream().mapToInt(part -> mc.font.width(part.text)).sum() + (icon.isEmpty() ? 0 : ICON) + (angle == null ? 0 : ICON + 2);
		}
	}

	/** One entry on a checklist. */
	private record Entry(ItemStack icon, String text, boolean done) { }

	/** One movable piece. */
	public record Element(String id, String name, List<Line> lines) {
		int width(Minecraft mc) {
			return lines.stream().mapToInt(line -> line.width(mc)).max().orElse(0) + PAD * 2;
		}

		int height() {
			return lines.size() * LINE + PAD;
		}

		/** Shorten a long list so it fits. */
		Element fit(int maxLines) {
			if (lines.size() <= maxLines || maxLines < 2) return this;
			List<Line> shown = new ArrayList<>(lines.subList(0, maxLines - 1));
			shown.add(Line.of("+" + (lines.size() - shown.size()) + " more", 0xFFB9C1DC));
			return new Element(id, name, shown);
		}
	}

	/** A piece with its spot on screen worked out. Width and height include its scale. */
	public record Placed(Element element, int x, int y, int width, int height, float scale) {
		boolean contains(double px, double py) {
			return px >= x && px < x + width && py >= y && py < y + height;
		}
	}

	public static void render(GuiGraphics graphics, DeltaTracker delta) {
		Minecraft mc = Minecraft.getInstance();
		if (!Config.get().hud || mc.options.hideGui || mc.level == null || mc.player == null || mc.screen instanceof HudEditorScreen) return;
		for (Placed placed : layout(mc, graphics.guiWidth(), graphics.guiHeight(), false)) draw(graphics, mc, placed);
	}

	static void draw(GuiGraphics graphics, Minecraft mc, Placed placed) {
		Element element = placed.element;
		graphics.pose().pushMatrix();
		graphics.pose().translate(placed.x, placed.y);
		graphics.pose().scale(placed.scale, placed.scale);
		graphics.fill(0, 0, element.width(mc), element.height(), BACKGROUND);
		int y = PAD - 1;
		for (Line line : element.lines) {
			int x = PAD;
			if (!line.icon.isEmpty()) {
				graphics.pose().pushMatrix();
				graphics.pose().translate(x - 1, y - 1);
				graphics.pose().scale(0.625F, 0.625F);
				graphics.renderItem(line.icon, 0, 0);
				graphics.pose().popMatrix();
				x += ICON;
			}
			if (line.angle != null) {
				drawArrow(graphics, x + 5, y + 4, line.angle, line.parts.getFirst().color);
				x += ICON + 2;
			}
			for (Part part : line.parts) {
				graphics.drawString(mc.font, part.text, x, y, part.color);
				x += mc.font.width(part.text);
			}
			y += LINE;
		}
		graphics.pose().popMatrix();
	}

	/** An arrow that points straight up at angle 0 and turns clockwise. */
	private static void drawArrow(GuiGraphics graphics, int centerX, int centerY, float angle, int color) {
		graphics.pose().pushMatrix();
		graphics.pose().translate(centerX, centerY);
		graphics.pose().rotate(angle);
		// Drawn at quarter size so the edges stay smooth when it's turned.
		graphics.pose().scale(0.25F, 0.25F);
		for (int row = 0; row < 18; row++) graphics.fill(-row, -20 + row, row + 1, -19 + row, color);
		graphics.fill(-5, -2, 6, 20, color);
		graphics.pose().popMatrix();
	}

	/** Work out where everything goes. The editor also shows examples of pieces that are empty right now. */
	static List<Placed> layout(Minecraft mc, int screenWidth, int screenHeight, boolean examples) {
		Map<String, Place> places = Config.get().hudPlaces;
		List<Placed> result = new ArrayList<>();
		List<Element> stacked = new ArrayList<>();
		for (Element element : elements(mc, examples)) {
			Place place = places.get(element.id);
			if (place == null && element.id.equals(END_CITY)) {
				// This one starts at the top middle, where it's easy to follow while flying.
				int width = Math.round(element.width(mc) * 1.25F);
				result.add(new Placed(element, (screenWidth - width) / 2, 24, width, Math.round(element.height() * 1.25F), 1.25F));
				continue;
			}
			if (place == null) {
				stacked.add(element);
				continue;
			}
			Element fitted = element.fit((int) ((screenHeight / place.scale - PAD) / LINE));
			int width = Math.round(fitted.width(mc) * place.scale);
			int height = Math.round(fitted.height() * place.scale);
			int x = place.fromRight ? screenWidth - place.x - width : place.x;
			int y = place.fromBottom ? screenHeight - place.y - height : place.y;
			result.add(new Placed(fitted, Math.clamp(x, 0, Math.max(0, screenWidth - width)), Math.clamp(y, 0, Math.max(0, screenHeight - height)), width, height, place.scale));
		}

		// Share the free height, so a long list can't push the others off screen.
		int y = 4;
		int room = screenHeight - 50 - y;
		for (int i = 0; i < stacked.size(); i++) {
			int laterNeeds = 0;
			for (Element later : stacked.subList(i + 1, stacked.size())) laterNeeds += later.height() + STACK_GAP;
			int share = Math.max(room / (stacked.size() - i), room - laterNeeds);
			int lines = (share - STACK_GAP - PAD) / LINE;
			if (lines < 1) break;
			Element fitted = stacked.get(i).fit(lines);
			if (fitted.lines.size() > lines) continue;
			result.add(new Placed(fitted, 3, y, fitted.width(mc), fitted.height(), 1.0F));
			y += fitted.height() + STACK_GAP;
			room -= fitted.height() + STACK_GAP;
		}
		return result;
	}

	private static List<Element> elements(Minecraft mc, boolean examples) {
		Config config = Config.get();
		List<Element> all = new ArrayList<>();
		if (TradeFinder.isRunning()) add(all, "finder", "Rerolling", TradeFinder.status(), 0xFF5CC8FF);
		else if (ManualReroll.isActive()) add(all, "finder", "Rerolling", ManualReroll.status(), 0xFF5CC8FF);
		else if (examples) add(all, "finder", "Rerolling", "Rerolling for Mending: 12 tries", 0xFF5CC8FF);

		if (Brewer.isRunning()) all.add(new Element("brewer", "Auto brewer", Brewer.runs().stream().map(run -> Line.of(run.status(), 0xFFC79BFF)).toList()));
		else if (examples) add(all, "brewer", "Auto brewer", "Brewing Swiftness: 3/9, about 0:42 left", 0xFFC79BFF);

		if (ChestSearch.isActive()) add(all, "chests", "Search", ChestSearch.status(), 0xFFFFC73A);
		else if (examples && config.chestSearch) add(all, "chests", "Search", "\"diamond\": 3 chests, 128 items", 0xFFFFC73A);

		if (EndCities.isActive(mc)) all.add(new Element(END_CITY, "End city arrow", List.of(Line.arrow(EndCities.angle(mc), EndCities.text(mc), 0xFFE7B8FF))));
		else if (examples && config.endCities) all.add(new Element(END_CITY, "End city arrow", List.of(Line.arrow(0.8F, "Possible End city: 840 blocks", 0xFFE7B8FF))));

		if (config.cureTimer) {
			List<String> cures = CureTimer.lines(mc);
			if (cures.isEmpty() && examples) cures = List.of("Curing: 1:20 to 3:20");
			if (!cures.isEmpty()) all.add(new Element("cures", "Cure timer", cures.stream().map(text -> Line.of(text, 0xFFFF9A6B)).toList()));
		}
		if (config.restockCounts) {
			List<Line> restocks = restocks(mc);
			if (restocks.isEmpty() && examples) {
				restocks = List.of(new Line(List.of(new Part("Fletcher: ", WHITE), new Part("3 ready ", 0xFF55FF55), new Part("1 out ", 0xFFFF5555))));
			}
			if (!restocks.isEmpty()) all.add(new Element("restocks", "Restock counts", restocks));
		}

		Checklists.World world = Checklists.get(mc);
		if (config.villagerShown && !world.goals.isEmpty()) {
			List<Entry> items = Goals.sorted(world.goals).stream().map(goal -> new Entry(Icons.ofGoal(world, goal), Goals.label(mc, goal), Checklists.has(mc, goal))).toList();
			all.add(checklist("villagers", "Villagers", ItemStack.EMPTY, config.villagerView, 0xFF5CC8FF, items));
		} else if (config.villagerShown && examples) {
			all.add(checklist("villagers", "Villagers", ItemStack.EMPTY, Checklists.View.ALL, 0xFF5CC8FF,
					List.of(new Entry(ItemStack.EMPTY, "Fletcher", true), new Entry(ItemStack.EMPTY, "Mending", false))));
		}
		for (Checklists.CustomList list : world.lists) {
			if (!list.shown) continue;
			List<Entry> items = list.items.stream().map(item -> new Entry(Icons.of(item.icon, item.text), item.text, item.done)).toList();
			all.add(checklist("list:" + list.name, list.name, Icons.of(list.icon, list.name), list.view, 0xFFFFD24A, items));
		}
		return all;
	}

	private static void add(List<Element> all, String id, String name, String text, int color) {
		all.add(new Element(id, name, List.of(Line.of(text, color))));
	}

	private static Element checklist(String id, String name, ItemStack icon, Checklists.View view, int color, List<Entry> items) {
		long done = items.stream().filter(item -> item.done).count();
		List<Line> lines = new ArrayList<>();
		lines.add(Line.of(icon, name + " " + done + "/" + items.size(), color));
		if (view == Checklists.View.LEFT && done == items.size() && !items.isEmpty()) lines.add(Line.of("\u2714 All done!", GREEN));
		for (Entry item : items) {
			if (item.done && view == Checklists.View.LEFT) continue;
			lines.add(Line.of(item.icon, (item.done ? "\u2714 " : "- ") + item.text, item.done ? GREEN : WHITE));
		}
		return new Element(id, name, lines);
	}

	private static List<Line> restocks(Minecraft mc) {
		List<Line> lines = new ArrayList<>();
		for (Map.Entry<String, int[]> job : RestockTracker.summary(mc).entrySet()) {
			List<Part> parts = new ArrayList<>();
			parts.add(new Part(job.getKey() + ": ", WHITE));
			for (RestockTracker.Stock stock : RestockTracker.Stock.values()) {
				int count = job.getValue()[stock.ordinal()];
				if (count == 0) continue;
				parts.add(new Part(count + switch (stock) {
					case READY -> " ready ";
					case SOLD_OUT -> " out ";
					case MAYBE -> " maybe ";
				}, 0xFF000000 | stock.color));
			}
			lines.add(new Line(parts));
		}
		return lines;
	}
}
