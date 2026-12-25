package com.skullcrusherk.smpost;

import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Add villagers, books or your own words to the villager checklist. */
public class AddItemScreen extends MenuScreen {
	private EditBox box;

	public AddItemScreen(Screen parent) {
		super("Add to checklist", Section.CHECKLISTS, parent);
	}

	@Override
	protected void build() {
		String typed = box == null ? "" : box.getValue();
		box = textBox(left, top, right - left, "Search, or type your own item");
		box.setValue(typed);
		box.setResponder(text -> {
			scrollToTop();
			refresh();
		});
		setInitialFocus(box);
	}

	/** Everything that matches and isn't on the list, then the typed text itself. */
	private List<String> choices() {
		String typed = box.getValue().trim();
		List<String> goals = Checklists.get(minecraft).goals;
		List<String> choices = new ArrayList<>(Goals.all(minecraft).stream().filter(goal -> !goals.contains(goal)
				&& Goals.label(minecraft, goal).toLowerCase(Locale.ROOT).contains(typed.toLowerCase(Locale.ROOT))).toList());
		if (!typed.isEmpty() && !goals.contains("note:" + typed)) choices.add("note:" + typed);
		return choices;
	}

	@Override
	protected void buildRows() {
		list(choices(), 2, top + 24, bottom, LINE, (goal, x, y, cell) -> {
			String label = Goals.label(minecraft, goal);
			row(new FlatButton(x, y, cell, LINE, Goals.isNote(goal) ? "+ \"" + label + "\" (your own)" : "+ " + label, () -> add(goal)).left());
		});
	}

	private void add(String goal) {
		Checklists.get(minecraft).goals.add(goal);
		Checklists.save();
		notice("Added " + Goals.label(minecraft, goal));
		if (Goals.isNote(goal)) box.setValue("");
		refresh();
	}

	@Override
	protected void submit() {
		List<String> choices = choices();
		if (!box.getValue().isBlank() && !choices.isEmpty()) add(choices.getFirst());
	}
}
