package com.skullcrusherk.smpost;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;

import java.util.List;

/** The player's own checklists. */
public class MiscScreen extends MenuScreen {
	private EditBox name;

	public MiscScreen() {
		super("Misc", Tab.MISC, null);
	}

	@Override
	protected void build() {
		String typed = name == null ? "" : name.getValue();
		name = textBox(left, top, right - left - 84, "New checklist, like \"Farms to build\"");
		name.setValue(typed);
		addRenderableWidget(new FlatButton(right - 80, top, 80, "Create", this::submit).accent(tab.color));
	}

	@Override
	protected void submit() {
		String text = name.getValue().trim();
		if (text.isEmpty()) return;
		Checklists.CustomList list = new Checklists.CustomList();
		list.name = text;
		list.view = Checklists.View.LEFT;
		Checklists.get(minecraft).lists.add(list);
		Checklists.save();
		name.setValue("");
		minecraft.setScreen(new CustomListScreen(this, list));
	}

	@Override
	protected void buildRows() {
		List<Checklists.CustomList> lists = Checklists.get(minecraft).lists;
		list(lists, 1, top + ROW, bottom - ROW, (list, x, y, cell) -> {
			row(new FlatButton(x, y, cell - 148, list.name + "  " + list.doneCount() + "/" + list.items.size(),
					() -> minecraft.setScreen(new CustomListScreen(this, list))));
			row(new FlatButton(x + cell - 144, y, 120, "Screen: " + list.view.label, () -> {
				list.view = list.view.next();
				Checklists.save();
				refresh();
			}).hint("What this list shows while you play"));
			row(new FlatButton(x + cell - 20, y, 20, "x", () -> confirm("Delete \"" + list.name + "\"?", "You can't undo this.", () -> {
				lists.remove(list);
				Checklists.save();
				refresh();
			})).hint("Delete this list"));
		});
		footer();
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
		super.render(graphics, mouseX, mouseY, delta);
		if (Checklists.get(minecraft).lists.isEmpty()) {
			text(graphics, "Plan your farms and builds here. Name your first list above!", (top + bottom) / 2, 0xFFC9CFE4);
		}
	}
}
