package com.skullcrusherk.smpost;

import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;

/** One of the player's own checklists. */
public class CustomListScreen extends MenuScreen {
	private final Checklists.CustomList list;
	private EditBox box;

	public CustomListScreen(Screen parent, Checklists.CustomList list) {
		super(list.name, Section.CHECKLISTS, parent);
		this.list = list;
	}

	@Override
	protected String heading() {
		return FlatButton.fit(font, list.name, right - left - 180) + "  " + list.doneCount() + "/" + list.items.size();
	}

	@Override
	protected void build() {
		String typed = box == null ? "" : box.getValue();
		box = textBox(left, top, right - left - 54, "Add a farm or build");
		box.setValue(typed);
		addRenderableWidget(new FlatButton(right - 50, top, 50, 18, "Add", this::submit).accent(section.color));
		addRenderableWidget(new FlatButton(right - 50, top - 26, 50, 18, "Delete", () -> confirm("Delete \"" + list.name + "\"?", "You can't undo this.", () -> {
			Checklists.get(minecraft).lists.remove(list);
			Checklists.save();
			onClose();
		})));
		setInitialFocus(box);
	}

	@Override
	protected void submit() {
		String text = box.getValue().trim();
		if (text.isEmpty()) return;
		Checklists.Item item = new Checklists.Item();
		item.text = text;
		list.items.add(item);
		box.setValue("");
		changed();
	}

	@Override
	protected void buildRows() {
		row(new FlatButton(right - 124, top - 26, 70, 18, list.view.label, () -> {
			list.view = list.view.next();
			changed();
		}).hint("On screen: what's left, or the full list"));
		list(list.items, 1, top + 24, bottom, LINE, (item, x, y, cell) -> {
			row(new FlatButton(x, y, cell - 24, LINE, item.text, () -> {
				item.done = !item.done;
				changed();
			}).check(item.done));
			row(new FlatButton(x + cell - 20, y, 20, LINE, "x", () -> {
				list.items.remove(item);
				changed();
			}).hint("Remove"));
		});
	}

	private void changed() {
		Checklists.save();
		refresh();
	}
}
