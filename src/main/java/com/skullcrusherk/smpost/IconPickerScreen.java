package com.skullcrusherk.smpost;

import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;

import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/** Pick any block or item as an icon. */
public class IconPickerScreen extends MenuScreen {
	private final Consumer<String> choose;
	private EditBox search;

	/** The choice is an item id, or {@link Icons#NONE}. */
	public IconPickerScreen(Screen parent, Consumer<String> choose) {
		super("Pick an icon", Section.CHECKLISTS, parent);
		this.choose = choose;
	}

	@Override
	protected void build() {
		String typed = search == null ? "" : search.getValue();
		search = textBox(left, top, right - left - 64, "Search blocks and items");
		search.setValue(typed);
		search.setResponder(text -> {
			scrollToTop();
			refresh();
		});
		addRenderableWidget(new FlatButton(right - 60, top, 60, 18, "No icon", () -> pick(Icons.NONE)));
		setInitialFocus(search);
	}

	private List<Icons.Choice> matches() {
		String query = search.getValue().toLowerCase(Locale.ROOT).trim();
		return Icons.choices().stream().filter(choice -> choice.name().toLowerCase(Locale.ROOT).contains(query)).toList();
	}

	@Override
	protected void buildRows() {
		int columns = Math.max(1, (right - left - 8 + GAP) / (20 + GAP));
		list(matches(), columns, top + 24, bottom, LINE, (choice, x, y, cell) ->
				row(new IconButton(x, y, cell, LINE, choice.stack(), choice.name(), () -> pick(Icons.id(choice.item())))));
	}

	@Override
	protected void submit() {
		List<Icons.Choice> matches = matches();
		if (!search.getValue().isBlank() && !matches.isEmpty()) pick(Icons.id(matches.getFirst().item()));
	}

	private void pick(String icon) {
		choose.accept(icon);
		Checklists.save();
		onClose();
	}
}
