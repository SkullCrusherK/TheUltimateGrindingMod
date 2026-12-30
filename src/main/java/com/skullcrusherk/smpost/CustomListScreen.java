package com.skullcrusherk.smpost;

import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.item.ItemStack;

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
		box = textBox(left + 56, top, right - left - 110, "Add a farm or build");
		box.setValue(typed);
		addRenderableWidget(new FlatButton(right - 50, top, 50, 18, "Add", this::submit).accent(section.color));
		addRenderableWidget(new FlatButton(right - 50, top - 26, 50, 18, "Delete", () -> confirm("Delete \"" + list.name + "\"?", "You can't undo this.", () -> {
			Checklists.get(minecraft).lists.remove(list);
			Config.get().hudPlaces.remove("list:" + list.id);
			Config.save();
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
		ItemStack listIcon = Icons.of(list.icon, list.name);
		row(new IconButton(left, top, 52, 18, listIcon, listIcon.isEmpty() ? "Add an icon to this checklist" : "Change this checklist's icon",
				() -> minecraft.gui.setScreen(new IconPickerScreen(this, icon -> list.icon = icon))));
		row(new FlatButton(right - 124, top - 26, 70, 18, list.view.label, () -> {
			list.view = list.view.next();
			changed();
		}).hint("On screen: what's left, or the full list"));
		list(list.items, 1, top + 24, bottom, LINE, (item, x, y, cell) -> {
			ItemStack icon = Icons.of(item.icon, item.text);
			int iconWidth = IconButton.width(icon) + GAP;
			row(IconButton.forEntry(x, y, LINE, icon, () -> minecraft.gui.setScreen(new IconPickerScreen(this, chosen -> item.icon = chosen))));
			row(new FlatButton(x + iconWidth, y, cell - 24 - iconWidth, LINE, item.text, () -> {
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
