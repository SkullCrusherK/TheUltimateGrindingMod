package com.skullcrusherk.smpost;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

/** The villager checklist: pick a preset, edit it, and check things off. */
public class VillagerListScreen extends MenuScreen {
	private boolean editing;

	public VillagerListScreen(Screen parent) {
		super("Villager checklist", Tab.GRINDING, parent);
	}

	@Override
	protected void build() { }

	@Override
	protected void buildRows() {
		Checklists.World world = Checklists.get(minecraft);
		int width = (right - left - GAP * 3) / 4;
		for (int i = 0; i < Goals.PRESETS.size(); i++) {
			Goals.Preset preset = Goals.PRESETS.get(i);
			FlatButton button = new FlatButton(left + i * (width + GAP), top, width, preset.name(), () -> use(preset));
			row(isCurrent(preset) ? button.accent(tab.color) : button);
		}
		row(new FlatButton(left + 3 * (width + GAP), top, width, editing ? "Done" : "Edit list", () -> {
			editing = !editing;
			firstPage();
			refresh();
		}).accent(editing ? 0xFFFFD24A : 0));

		int from = top + ROW + (editing ? 12 : 0);
		List<String> goals = editing ? Goals.all(minecraft) : world.goals;
		list(goals, 3, from, bottom - ROW, (goal, x, y, cell) -> {
			boolean checked = editing ? world.goals.contains(goal) : Checklists.has(minecraft, goal);
			row(new FlatButton(x, y, cell, Goals.label(minecraft, goal), () -> click(goal, checked)).check(checked));
		});
		footer();
	}

	private void click(String goal, boolean checked) {
		if (editing) {
			List<String> goals = Checklists.get(minecraft).goals;
			if (checked) goals.remove(goal);
			else goals.add(goal);
			Checklists.save();
		} else {
			Checklists.setHas(minecraft, goal, !checked);
		}
		refresh();
	}

	private boolean isCurrent(Goals.Preset preset) {
		return new HashSet<>(Checklists.get(minecraft).goals).equals(new HashSet<>(Goals.goalsOf(minecraft, preset)));
	}

	private void use(Goals.Preset preset) {
		boolean edited = !Checklists.get(minecraft).goals.isEmpty() && Goals.PRESETS.stream().noneMatch(this::isCurrent);
		Runnable apply = () -> {
			Checklists.get(minecraft).goals = new ArrayList<>(Goals.goalsOf(minecraft, preset));
			Checklists.save();
			editing = false;
			firstPage();
			refresh();
		};
		if (edited) confirm("Switch to " + preset.name() + "?", "This replaces your edited list. Your check marks stay.", apply);
		else apply.run();
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
		super.render(graphics, mouseX, mouseY, delta);
		if (editing) {
			text(graphics, "Check everything you want on your list", top + ROW, 0xFFFFD24A);
		} else if (Checklists.get(minecraft).goals.isEmpty()) {
			text(graphics, "Pick a preset to start, or build your own with Edit list", (top + bottom) / 2, 0xFFC9CFE4);
		}
	}
}
