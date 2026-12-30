package com.skullcrusherk.smpost;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/** Pick a potion and an amount, see what it takes, and start. */
public class BrewScreen extends MenuScreen {
	/** One line of the shopping list. Fuel is only a "maybe", since stands often have some already. */
	private record Need(String name, int have, int need, boolean maybe, List<ItemStack> find) {
		boolean met() {
			return maybe || have >= need;
		}
	}

	// Remembered while the game is open.
	private static Brew brew = Brew.SWIFTNESS;
	private static Brew.Power power = Brew.Power.NORMAL;
	private static Brew.Form form = Brew.Form.DRINK;
	private static int amount = 3;
	private static int maxStands = Brewer.MAX_STANDS;

	private static final int NEED_LINE = 11;
	private static final int FIND_WIDTH = 28;

	private int middle;
	private List<Need> needs = List.of();
	private int standsFound;
	/** Bottles that need filling, and how many of the potions will fit. */
	private int toFill;
	private int room;
	private boolean water;
	private int age;
	private String lastState = "";

	public BrewScreen() {
		super("Auto brewer", Section.BREWING, null);
	}

	private int batches() {
		return amount / 3;
	}

	private int standsUsed() {
		return Math.min(batches(), Math.min(maxStands, standsFound));
	}

	private List<Item> steps() {
		return brew.steps(power, form);
	}

	private String potionName() {
		String text = brew.label;
		if (power == Brew.Power.LONGER) text = "long " + text;
		if (power == Brew.Power.STRONGER) text = "strong " + text;
		if (form != Brew.Form.DRINK) text = form.name().toLowerCase() + " " + text;
		return text;
	}

	private int count(Predicate<ItemStack> wanted) {
		return Brewer.count(minecraft.player.getInventory(), wanted);
	}

	private void update() {
		standsFound = Math.min(Brewer.MAX_STANDS, Brewer.standsInReach(minecraft).size());
		List<Need> list = new ArrayList<>();
		// Leave out what the potions already brewing still need.
		Map<Item, Integer> reserved = Brewer.reserved();
		int allGlass = count(stack -> stack.is(Items.GLASS_BOTTLE));
		int bottles = Math.max(0, count(Brewer::isWater) + allGlass - Brewer.reservedBottles());
		int filled = Math.min(bottles, Math.max(0, count(Brewer::isWater) - Brewer.reservedBottles()));
		int glass = bottles - filled;
		list.add(new Need("Bottles, water or empty", bottles, amount, false, List.of(PotionContents.createItemStack(Items.POTION, Potions.WATER), new ItemStack(Items.GLASS_BOTTLE))));
		toFill = Math.max(0, Math.min(glass, amount - filled));
		water = toFill == 0 || Reach.water(minecraft) != null;
		// Potions take the place of water bottles. Empty bottles stack, so once filled they need more slots.
		room = Brewer.freeSlots(minecraft.player.getInventory()) + Math.min(filled, amount) - Brewer.potionsInStands();
		if (toFill == allGlass) {
			for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) {
				if (minecraft.player.getInventory().getItem(slot).is(Items.GLASS_BOTTLE)) room++;
			}
		}
		Map<Item, Integer> items = new LinkedHashMap<>();
		for (Item item : steps()) items.merge(item, batches(), Integer::sum);
		items.forEach((item, need) -> list.add(new Need(new ItemStack(item).getHoverName().getString(), Math.max(0, count(stack -> stack.is(item)) - reserved.getOrDefault(item, 0)), need, false, List.of(new ItemStack(item)))));
		// One blaze powder lasts a stand 20 steps.
		int spare = count(stack -> stack.is(Items.BLAZE_POWDER)) - items.getOrDefault(Items.BLAZE_POWDER, 0) - reserved.getOrDefault(Items.BLAZE_POWDER, 0);
		list.add(new Need("Fuel (blaze powder)", Math.max(0, spare), Math.max(1, standsUsed()), true, List.of(new ItemStack(Items.BLAZE_POWDER))));
		needs = list;
	}

	private boolean ready() {
		return standsFound > 0 && water && needs.stream().allMatch(Need::met);
	}

	@Override
	public void tick() {
		super.tick();
		if (minecraft.player == null || ++age % 5 != 0) return;
		update();
		String state = needs + " " + standsFound + " " + water + " " + Brewer.runs().stream().map(Brewer.Run::progress).toList();
		if (!state.equals(lastState)) {
			lastState = state;
			refresh();
		}
	}

	@Override
	protected void buildRows() {
		update();
		middle = left + Math.min(130, (right - left) * 2 / 5);
		list(List.of(Brew.values()), 1, left, middle - 8, top, bottom - Brewer.runs().size() * 22, 18, (choice, x, y, cell) -> {
			FlatButton button = new FlatButton(x, y, cell, 18, choice.label, () -> {
				brew = choice;
				if (!brew.allows(power)) power = Brew.Power.NORMAL;
				refresh();
			}).left();
			row(choice == brew ? button.accent(section.color) : button);
		});

		int third = (right - middle - GAP * 2) / 3;
		int y = top;
		for (Brew.Power each : Brew.Power.values()) {
			String text = switch (each) {
				case NORMAL -> "Normal";
				case LONGER -> "Longer";
				case STRONGER -> "Stronger";
			};
			FlatButton button = new FlatButton(middle + each.ordinal() * (third + GAP), y, third, 18, text, () -> {
				power = each;
				refresh();
			}).enabled(brew.allows(each));
			row(each == power ? button.accent(section.color) : button);
		}
		y += 21;
		for (Brew.Form each : Brew.Form.values()) {
			String text = switch (each) {
				case DRINK -> "Drink";
				case SPLASH -> "Splash";
				case LINGERING -> "Lingering";
			};
			FlatButton button = new FlatButton(middle + each.ordinal() * (third + GAP), y, third, 18, text, () -> {
				form = each;
				refresh();
			});
			row(each == form ? button.accent(section.color) : button);
		}
		y += 21;
		int half = (right - middle - GAP) / 2;
		stepper(middle, y, half, amount + " potions", "How many to make, 3 at a time", () -> amount = Math.max(3, amount - 3), () -> amount = Math.min(Brewer.MAX_POTIONS, amount + 3));
		stepper(middle + half + GAP, y, half, maxStands + (maxStands == 1 ? " stand" : " stands"), "The most stands to use at once",
				() -> maxStands = Math.max(1, maxStands - 1), () -> maxStands = Math.min(Brewer.MAX_STANDS, maxStands + 1));

		int line = top + 77;
		for (Need need : needs) {
			if (canFind(need)) row(new FlatButton(right - FIND_WIDTH, line - 1, FIND_WIDTH, 10, "Find", () -> find(need)).hint("Light up nearby chests with this"));
			line += NEED_LINE;
		}

		// What's brewing now, under the potions.
		List<Brewer.Run> runs = Brewer.runs();
		for (int i = 0; i < runs.size(); i++) {
			Brewer.Run run = runs.get(i);
			row(new FlatButton(left, bottom - (runs.size() - i) * 22 + 4, middle - 8 - left, 18, "x  " + run.progress(), () -> {
				Brewer.end(minecraft, run, "Stopped brewing " + run.name + ". Anything still brewing is in the stands.");
				refresh();
			}).left().accent(section.color).hint(run.status() + ". Click to stop it."));
		}

		boolean full = runs.size() >= Brewer.MAX_RUNS;
		row(new FlatButton(middle, bottom - 20, right - middle, 20, full ? "Wait for one to finish" : runs.isEmpty() ? "Start" : "Start this one too", () -> {
			minecraft.gui.setScreen(null);
			Brewer.start(minecraft, potionName(), steps(), batches(), maxStands);
		}).accent(section.color).enabled(ready() && !full));
	}

	private boolean canFind(Need need) {
		return need.have < need.need && (!need.maybe || need.have == 0);
	}

	private void find(Need need) {
		if (!Config.get().chestSearch) notice("Turn on search in the Search section first");
		else if (ChestSearch.find(minecraft, need.name, need.find)) minecraft.gui.setScreen(null);
		else notice("Not in any chest you've opened nearby");
	}

	private void stepper(int x, int y, int width, String text, String hint, Runnable less, Runnable more) {
		row(new FlatButton(x, y, 16, 18, "-", () -> {
			less.run();
			refresh();
		}));
		row(new FlatButton(x + 18, y, width - 36, 18, text, () -> { }).enabled(false).hint(hint));
		row(new FlatButton(x + width - 16, y, 16, 18, "+", () -> {
			more.run();
			refresh();
		}));
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
		super.extractRenderState(graphics, mouseX, mouseY, delta);
		int space = right - middle;
		int y = top + 66;
		graphics.text(font, "You need:", middle, y, 0xFFA9ABB7);
		y += 11;
		for (Need need : needs) {
			int end = canFind(need) ? right - FIND_WIDTH - 4 : right;
			String amountText = need.maybe ? need.have > 0 ? "\u2714" : "if empty" : Math.min(need.have, 999) + "/" + need.need;
			int color = need.maybe && need.have == 0 ? 0xFFFFD24A : need.met() ? 0xFF7FDB9A : 0xFFFF7B72;
			graphics.text(font, FlatButton.fit(font, need.name, end - middle - font.width(amountText) - 6), middle, y, color);
			graphics.text(font, amountText, end - font.width(amountText), y, color);
			y += NEED_LINE;
		}

		String summary;
		int color = 0xFFFF7B72;
		if (standsFound == 0) {
			summary = Brewer.isRunning() ? "No free brewing stands in reach" : "No brewing stands in reach";
		} else if (!water) {
			summary = "No water in reach to fill bottles";
		} else if (toFill > 0 && room < amount) {
			summary = "Your inventory only has room for " + room;
			color = 0xFFFFD24A;
		} else {
			long seconds = Brewer.seconds(steps().size(), batches(), standsUsed()) + toFill / 4;
			summary = "Takes about " + Brewer.clock(seconds) + " in " + standsUsed() + (standsUsed() == 1 ? " stand" : " stands");
			color = 0xFFECECF1;
		}
		graphics.text(font, FlatButton.fit(font, summary, space), middle, bottom - 32, color);
	}
}
