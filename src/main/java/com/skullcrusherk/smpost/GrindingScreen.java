package com.skullcrusherk.smpost;

import net.minecraft.client.gui.GuiGraphics;

import java.util.function.Consumer;

public class GrindingScreen extends MenuScreen {
	public GrindingScreen() {
		super("Grinding", Tab.GRINDING, null);
	}

	@Override
	protected void build() { }

	@Override
	protected void buildRows() {
		Config config = Config.get();
		Checklists.World world = Checklists.get(minecraft);
		long done = world.goals.stream().filter(goal -> Checklists.has(minecraft, goal)).count();
		String count = world.goals.isEmpty() ? "" : "  " + done + "/" + world.goals.size();

		int half = (right - left - GAP) / 2;
		int second = left + half + GAP;
		row(new FlatButton(left, top, half, "Villager checklist" + count, () -> minecraft.setScreen(new VillagerListScreen(this))).accent(tab.color));
		row(new FlatButton(second, top, half, "On screen: " + config.villagerView.label, () -> {
			config.villagerView = config.villagerView.next();
			saveAndRefresh();
		}).hint("What the villager checklist shows while you play"));

		toggle(left, 1, half, "Restock highlights", config.highlight, on -> config.highlight = on, "Red when sold out, green when restocked, even through walls");
		toggle(second, 1, half, "Restock counts", config.restockCounts, on -> config.restockCounts = on, "How many nearby villagers are ready or sold out");
		toggle(left, 2, half, "Restock sound", config.restockSound, on -> config.restockSound = on, "Plays when a sold-out villager restocks");
		toggle(second, 2, half, "Cure timer", config.cureTimer, on -> config.cureTimer = on, "Counts down zombie villager cures");
		toggle(left, 3, half, "Auto check-off", config.autoCheck, on -> config.autoCheck = on, "Checks off a villager when you open its trades");
		toggle(second, 3, half, "Duplicate warning", config.duplicateWarning, on -> config.duplicateWarning = on, "Asks before finding a book you already have");
		footer();
	}

	private void toggle(int x, int line, int width, String name, boolean on, Consumer<Boolean> set, String hint) {
		row(new FlatButton(x, top + line * ROW, width, name, () -> {
			set.accept(!on);
			saveAndRefresh();
		}).toggle(on).hint(hint));
	}

	private void saveAndRefresh() {
		Config.save();
		refresh();
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
		super.render(graphics, mouseX, mouseY, delta);
		int y = top + 4 * ROW + 6;
		if (y + 10 < bottom - 22) text(graphics, "Look at a new librarian and press " + SMPost.pickKeyName() + " to choose its book", y, 0xFFC9CFE4);
	}
}
