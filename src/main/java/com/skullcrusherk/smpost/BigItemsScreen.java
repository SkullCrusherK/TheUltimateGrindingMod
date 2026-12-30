package com.skullcrusherk.smpost;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;

import java.util.List;
import java.util.Locale;

/** Search for an item, then choose how big it looks when it's dropped. */
public class BigItemsScreen extends MenuScreen {
	private EditBox search;

	public BigItemsScreen(Screen parent) {
		super("Bigger dropped items", Section.OVERLAYS, parent);
	}

	@Override
	protected void build() {
		String typed = search == null ? "" : search.getValue();
		search = textBox(left, top, right - left, "Search for an item to make bigger");
		search.setValue(typed);
		search.setResponder(text -> {
			scrollToTop();
			refresh();
		});
		setInitialFocus(search);
	}

	private String query() {
		return search.getValue().toLowerCase(Locale.ROOT).trim();
	}

	private List<Icons.Choice> matches() {
		String query = query();
		return Icons.choices().stream().filter(choice -> choice.name().toLowerCase(Locale.ROOT).contains(query)).toList();
	}

	private List<Icons.Choice> chosen() {
		return Icons.choices().stream().filter(choice -> Config.get().itemSizes.containsKey(Icons.id(choice.item()))).toList();
	}

	@Override
	protected void buildRows() {
		if (!query().isEmpty()) {
			list(matches(), 2, top + 24, bottom, LINE, (choice, x, y, cell) -> {
				row(new IconButton(x, y, 20, LINE, choice.stack(), choice.name(), () -> add(choice)));
				row(new FlatButton(x + 22, y, cell - 22, LINE, choice.name(), () -> add(choice)).left());
			});
			return;
		}
		int slider = Math.min(130, (right - left) * 2 / 5);
		list(chosen(), 1, top + 24, bottom, LINE, (choice, x, y, cell) -> {
			String id = Icons.id(choice.item());
			int name = cell - slider - 24 * 2 - 2;
			row(new IconButton(x, y, 20, LINE, choice.stack(), choice.name(), () -> { }));
			row(new FlatButton(x + 22, y, name, LINE, choice.name(), () -> { }).left());
			row(new SizeSlider(x + 22 + name + GAP, y, slider, LINE, Config.get().itemSizes.get(id), section.color, size -> BigItems.set(id, size)));
			row(new FlatButton(x + cell - 20, y, 20, LINE, "x", () -> {
				BigItems.set(id, null);
				refresh();
			}).hint("Back to normal size"));
		});
	}

	private void add(Icons.Choice choice) {
		String id = Icons.id(choice.item());
		if (!Config.get().itemSizes.containsKey(id)) BigItems.set(id, BigItems.START);
		// Clearing the search goes back to the list, where its size can be changed.
		search.setValue("");
	}

	@Override
	protected void submit() {
		List<Icons.Choice> matches = matches();
		if (!query().isEmpty() && !matches.isEmpty()) add(matches.getFirst());
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
		super.extractRenderState(graphics, mouseX, mouseY, delta);
		if (query().isEmpty() && Config.get().itemSizes.isEmpty()) {
			graphics.centeredText(font, "Search for an item, then choose its size", (left + right) / 2, (top + bottom) / 2, 0xFFA9ABB7);
		}
	}

	@Override
	public void removed() {
		Config.save();
	}
}
