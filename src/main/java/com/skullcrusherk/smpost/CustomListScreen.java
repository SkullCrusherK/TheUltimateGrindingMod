package com.skullcrusherk.smpost;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;

/** One of the player's own checklists. */
public class CustomListScreen extends MenuScreen {
	private final Checklists.CustomList list;
	private EditBox box;

	public CustomListScreen(Screen parent, Checklists.CustomList list) {
		super(list.name, Tab.MISC, parent);
		this.list = list;
	}

	@Override
	protected void build() {
		String typed = box == null ? "" : box.getValue();
		box = textBox(left, top + 14, right - left - 64, "Add a farm or build");
		box.setValue(typed);
		addRenderableWidget(new FlatButton(right - 60, top + 14, 60, "Add", this::submit).accent(tab.color));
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
		list(list.items, 1, top + 14 + ROW, bottom - ROW, (item, x, y, cell) -> {
			row(new FlatButton(x, y, cell - 24, item.text, () -> {
				item.done = !item.done;
				changed();
			}).check(item.done));
			row(new FlatButton(x + cell - 20, y, 20, "x", () -> {
				list.items.remove(item);
				changed();
			}).hint("Remove"));
		});
		footer();
	}

	private void changed() {
		Checklists.save();
		refresh();
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
		super.render(graphics, mouseX, mouseY, delta);
		text(graphics, list.name + "  " + list.doneCount() + "/" + list.items.size(), top, 0xFFFFD24A);
	}
}
