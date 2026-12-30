package com.skullcrusherk.smpost;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.npc.villager.Villager;

import java.util.ArrayList;
import java.util.List;

/** The auto villager reroller: how it works, and the buttons to start it. */
public class RerollScreen extends MenuScreen {
	private static final List<String> STEPS = List.of(
			"Find a new villager with a job that nobody has traded with.",
			"Have at least 2 of its workstation, which is a lectern for librarians: one placed, and a spare in your offhand.",
			"Stand near both the villager and its workstation, with no blocks in between.",
			"Keep an axe and pickaxe in your hotbar.",
			"Choose what you want. The workstation gets broken, then placed back in the same spot, until the villager has it.",
			"Trade with the villager once to keep it for good.");

	private static final List<String> MANUAL_STEPS = List.of(
			"Choose what you want below. You only need to do this once.",
			"Open a new villager that nobody has traded with. It tells you right away if it has what you want.",
			"If it doesn't, break its workstation, wait for it to lose its job, and put it back.",
			"Open the villager again to check the new trades.",
			"Trade with the villager once to keep it for good.");

	private final List<FormattedCharSequence> info = new ArrayList<>();
	private final List<Boolean> bullets = new ArrayList<>();
	private int actions;

	public RerollScreen() {
		super("Auto villager reroller", Section.REROLLING, null);
	}

	private void readSteps() {
		info.clear();
		bullets.clear();
		for (String step : Config.get().manualReroll ? MANUAL_STEPS : STEPS) {
			boolean first = true;
			for (FormattedCharSequence line : font.split(Component.literal(step), right - left - 22)) {
				info.add(line);
				bullets.add(first);
				first = false;
			}
		}
		actions = top + 20 + info.size() * 10 + 8;
	}

	@Override
	protected void buildRows() {
		readSteps();
		int half = (right - left - GAP) / 2;
		if (TradeFinder.isRunning() || ManualReroll.isActive()) {
			row(new FlatButton(left, actions, right - left, LINE, "Stop rerolling", () -> {
				stopAll();
				refresh();
			}).accent(section.color));
		} else {
			int needed = Goals.neededBooks(minecraft).size();
			row(new FlatButton(left, actions, half, LINE, needed == 0 ? "No enchants left to get" : "Reroll for " + needed + (needed == 1 ? " enchant" : " enchants"), () -> startAll(this))
					.accent(section.color).enabled(needed > 0).hint("Every book on your villager checklist, one librarian after another"));
			row(new FlatButton(left + half + GAP, actions, half, LINE, "Pick one trade", this::pickOne).hint("Any book, or a trade from another job"));
		}

		Config config = Config.get();
		int y = actions + LINE + GAP;
		row(new FlatButton(left, y, 18, 18, "-", () -> price(-1)));
		row(new FlatButton(left + 20, y, half - 40, 18, "Pay up to " + config.maxPrice, () -> { }).enabled(false).hint("The most emeralds you'll pay for a book"));
		row(new FlatButton(left + half - 18, y, 18, 18, "+", () -> price(1)));
		row(new FlatButton(left + half + GAP, y, half, 18, "Edit checklist", () -> minecraft.gui.setScreen(new VillagerListScreen(this))));

		List<Setting> settings = List.of(
				new Setting(section, "Manual mode", "You break and place, it checks the trades", config.manualReroll, on -> {
					stopAll();
					config.manualReroll = on;
				}).detail("For servers that don't allow automatic rerolling. It never breaks, places or opens anything for you. It only reads the trades when you open a villager."),
				new Setting(section, "Duplicate warning", "Asks before getting a book twice", config.duplicateWarning, on -> config.duplicateWarning = on),
				new Setting(section, "Work while tabbed out", "Off: rerolls and brewing wait for you", config.rerollTabbedOut, on -> config.rerollTabbedOut = on));
		list(settings, 1, y + 24, bottom, SettingRow.HEIGHT, this::settingRow);
	}

	private void stopAll() {
		if (TradeFinder.isRunning()) TradeFinder.stop(minecraft, "Rerolling stopped.");
		if (ManualReroll.isActive()) ManualReroll.stop(minecraft, "Rerolling stopped.");
	}

	private void price(int by) {
		Config.get().maxPrice = Math.clamp(Config.get().maxPrice + by, 5, 64);
		Config.save();
		refresh();
	}

	private void pickOne() {
		Villager villager = TradeFinder.target(minecraft, null);
		if (villager == null) notice("Stand next to a new villager first");
		else minecraft.gui.setScreen(new TradePickerScreen(this, villager));
	}

	/** Start on every book the checklist still needs. */
	static void startAll(MenuScreen from) {
		if (TradeFinder.isRunning() || ManualReroll.isActive()) {
			from.notice("Already rerolling");
		} else if (Goals.neededBooks(from.game()).isEmpty()) {
			from.notice("No enchants left to get");
		} else if (!Config.get().manualReroll && TradeFinder.nextLibrarian(from.game()) == null) {
			from.notice("Stand next to a new librarian first");
		} else {
			from.game().gui.setScreen(null);
			TradeFinder.startChecklist(from.game());
		}
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
		super.extractRenderState(graphics, mouseX, mouseY, delta);
		graphics.fill(left, top, right, actions - 6, 0xFF26272E);
		graphics.text(font, "How it works", left + 8, top + 5, section.color);
		int y = top + 17;
		for (int i = 0; i < info.size(); i++) {
			if (bullets.get(i)) graphics.fill(left + 8, y + 2, left + 11, y + 5, section.color);
			graphics.text(font, info.get(i), left + 16, y, 0xFFD7D9E2);
			y += 10;
		}
	}
}
