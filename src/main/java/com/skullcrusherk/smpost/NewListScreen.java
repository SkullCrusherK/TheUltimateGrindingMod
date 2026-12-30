package com.skullcrusherk.smpost;

import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;

/** Name a new checklist. */
public class NewListScreen extends MenuScreen {
	private final Screen back;
	private EditBox name;

	public NewListScreen(Screen parent) {
		super("New checklist", Section.CHECKLISTS, parent);
		back = parent;
	}

	@Override
	protected void build() {
		String typed = name == null ? "" : name.getValue();
		name = textBox(left, top, right - left - 64, "Name, like \"Farms to build\"");
		name.setValue(typed);
		addRenderableWidget(new FlatButton(right - 60, top, 60, 18, "Create", this::submit).accent(section.color));
		setInitialFocus(name);
	}

	@Override
	protected void buildRows() { }

	@Override
	protected void submit() {
		String text = name.getValue().trim();
		if (text.isEmpty()) return;
		Checklists.CustomList list = new Checklists.CustomList();
		list.id = java.util.UUID.randomUUID().toString();
		list.name = text;
		Checklists.get(minecraft).lists.add(list);
		Checklists.save();
		minecraft.gui.setScreen(new CustomListScreen(back, list));
	}
}
