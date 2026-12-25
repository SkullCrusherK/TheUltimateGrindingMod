package com.skullcrusherk.smpost;

import net.minecraft.client.gui.components.EditBox;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.enchantment.Enchantment;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** Click a book and the search starts. Books you still need come first; ones you have are checked. */
public class TradePickerScreen extends MenuScreen {
	private final Villager villager;
	private EditBox search;

	public TradePickerScreen(Villager villager) {
		super("Choose a trade", Tab.GRINDING, null);
		this.villager = villager;
	}

	@Override
	protected void build() {
		String typed = search == null ? "" : search.getValue();
		search = textBox(left, top, right - left - 208, "Search books");
		search.setValue(typed);
		search.setResponder(text -> {
			firstPage();
			refresh();
		});
		setInitialFocus(search);
	}

	@Override
	protected void buildRows() {
		Config config = Config.get();
		row(new FlatButton(right - 204, top, 72, config.maxLevelOnly ? "Max level" : "Any level", () -> {
			config.maxLevelOnly = !config.maxLevelOnly;
			refresh();
		}).hint("Only accept the highest level, or take any"));
		row(new FlatButton(right - 128, top, 20, "-", () -> price(-1)));
		row(new FlatButton(right - 104, top, 80, "Pay up to " + config.maxPrice, () -> { }).enabled(false).hint("The most emeralds you'll pay"));
		row(new FlatButton(right - 20, top, 20, "+", () -> price(1)));

		String query = search.getValue().toLowerCase(Locale.ROOT).trim();
		List<String> goals = Checklists.get(minecraft).goals;
		List<Holder<Enchantment>> books = Goals.books(minecraft).values().stream()
				.filter(book -> Goals.name(book).toLowerCase(Locale.ROOT).contains(query))
				.sorted(Comparator.comparing(book -> !needed(goals, book))).toList();
		list(books, 3, top + ROW, bottom - ROW, (book, x, y, cell) -> {
			int level = config.maxLevelOnly ? book.value().getMaxLevel() : 1;
			String label = config.maxLevelOnly ? Enchantment.getFullname(book, level).getString() : Goals.name(book);
			FlatButton button = new FlatButton(x, y, cell, label, () -> choose(book, level, label)).check(Checklists.has(minecraft, Goals.bookId(book)));
			row(needed(goals, book) ? button.accent(tab.color) : button);
		});
		footer();
	}

	private boolean needed(List<String> goals, Holder<Enchantment> book) {
		String id = Goals.bookId(book);
		return goals.contains(id) && !Checklists.has(minecraft, id);
	}

	private void price(int by) {
		Config.get().maxPrice = Math.clamp(Config.get().maxPrice + by, 5, 64);
		refresh();
	}

	private void choose(Holder<Enchantment> book, int level, String label) {
		Runnable start = () -> {
			onClose();
			TradeFinder.start(minecraft, villager, book, level, Config.get().maxPrice, label);
		};
		if (Config.get().duplicateWarning && Checklists.has(minecraft, Goals.bookId(book))) {
			confirm("You already have " + Goals.label(minecraft, Goals.bookId(book)), "Do you want another villager with this book?", start);
		} else {
			start.run();
		}
	}

	@Override
	public void onClose() {
		Config.save();
		super.onClose();
	}
}
