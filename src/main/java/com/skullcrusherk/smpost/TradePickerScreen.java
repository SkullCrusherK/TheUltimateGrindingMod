package com.skullcrusherk.smpost;

import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.enchantment.Enchantment;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** Click a trade and the search starts. For librarians, books you still need come first. */
public class TradePickerScreen extends MenuScreen {
	private final Villager villager;
	private final Job job;
	private EditBox search;

	public TradePickerScreen(Screen parent, Villager villager) {
		super("Choose a trade", Section.REROLLING, parent);
		this.villager = villager;
		this.job = Job.ofFresh(villager);
	}

	@Override
	protected String heading() {
		return job == null ? title.getString() : job.label() + ": choose a trade";
	}

	@Override
	protected void build() {
		if (job != Job.LIBRARIAN) return;
		String typed = search == null ? "" : search.getValue();
		search = textBox(left, top, narrow() ? right - left : right - left - 182, "Search books");
		search.setValue(typed);
		search.setResponder(text -> {
			scrollToTop();
			refresh();
		});
		setInitialFocus(search);
	}

	@Override
	protected void buildRows() {
		if (job == null) return;
		if (job != Job.LIBRARIAN) {
			list(job.trades, 2, top, bottom, LINE, (trade, x, y, cell) -> row(new FlatButton(x, y, cell, LINE, trade.label(), () -> {
				minecraft.gui.setScreen(null);
				TradeFinder.startTrade(minecraft, villager, job, trade);
			})));
			return;
		}

		Config config = Config.get();
		int bar = narrow() ? top + 22 : top;
		row(new FlatButton(right - 178, bar, 58, 18, config.maxLevelOnly ? "Max level" : "Any level", () -> {
			config.maxLevelOnly = !config.maxLevelOnly;
			refresh();
		}).hint("Only accept the highest level, or take any"));
		row(new FlatButton(right - 116, bar, 18, 18, "-", () -> price(-1)));
		row(new FlatButton(right - 96, bar, 76, 18, "Pay up to " + config.maxPrice, () -> { }).enabled(false).hint("The most emeralds you'll pay"));
		row(new FlatButton(right - 18, bar, 18, 18, "+", () -> price(1)));

		String query = search.getValue().toLowerCase(Locale.ROOT).trim();
		List<String> goals = Checklists.get(minecraft).goals;
		List<Holder<Enchantment>> books = Goals.books(minecraft).values().stream()
				.filter(book -> Goals.name(book).toLowerCase(Locale.ROOT).contains(query))
				.sorted(Comparator.comparing(book -> !needed(goals, book))).toList();
		list(books, 2, bar + 24, bottom, LINE, (book, x, y, cell) -> {
			int level = config.maxLevelOnly ? book.value().getMaxLevel() : 1;
			String label = config.maxLevelOnly ? Enchantment.getFullname(book, level).getString() : Goals.name(book);
			FlatButton button = new FlatButton(x, y, cell, LINE, label, () -> choose(book, level, label)).check(Checklists.has(minecraft, Goals.bookId(book)));
			row(needed(goals, book) ? button.accent(section.color) : button);
		});
	}

	/** No room for the search box and the options on one line. */
	private boolean narrow() {
		return right - left < 270;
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
			minecraft.gui.setScreen(null);
			TradeFinder.startBook(minecraft, villager, book, level, Config.get().maxPrice, label);
		};
		if (Config.get().duplicateWarning && Checklists.has(minecraft, Goals.bookId(book))) {
			confirm("You already have " + Goals.label(minecraft, Goals.bookId(book)), "Do you want another villager with this book?", start);
		} else {
			start.run();
		}
	}

	@Override
	public void removed() {
		Config.save();
	}
}
