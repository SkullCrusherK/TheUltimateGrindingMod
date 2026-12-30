package com.skullcrusherk.smpost;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** The villager checklist: check things off, reroll for them, and change what's on it. */
public class VillagerListScreen extends MenuScreen {
	public VillagerListScreen(Screen parent) {
		super("Villager checklist", Section.CHECKLISTS, parent);
	}

	private List<String> goals() {
		return Checklists.get(minecraft).goals;
	}

	@Override
	protected String heading() {
		long done = goals().stream().filter(goal -> Checklists.has(minecraft, goal)).count();
		return title.getString() + "  " + done + "/" + goals().size();
	}

	@Override
	protected void buildRows() {
		row(new FlatButton(right - 74, top - 26, 74, 18, "Reroll all", () -> RerollScreen.startAll(this)).accent(Section.REROLLING.color)
				.hint("Get every book you still need, one librarian after another"));
		int width = (right - left - GAP * 3) / 4;
		int x = left;
		for (Goals.Preset preset : Goals.PRESETS) {
			FlatButton button = new FlatButton(x, top, width, LINE, preset.name(), () -> use(preset));
			row(isCurrent(preset) ? button.accent(section.color) : button);
			x += width + GAP;
		}
		row(new FlatButton(x, top, width, LINE, "+ Add item", () -> minecraft.gui.setScreen(new AddItemScreen(this))));
		Checklists.View view = Config.get().villagerView;
		row(new FlatButton(x + width + GAP, top, width, LINE, view.label, () -> {
			Config.get().villagerView = view.next();
			Config.save();
			refresh();
		}).hint("On screen: what's left, or the full list"));

		list(Goals.sorted(goals()), 1, top + LINE + 6, bottom, LINE, (goal, cellX, y, cell) -> {
			boolean has = Checklists.has(minecraft, goal);
			boolean canReroll = goal.startsWith("book:") || Job.byGoal(goal) != null;
			int buttons = canReroll ? 24 + 52 : 24;
			ItemStack icon = Icons.ofGoal(Checklists.get(minecraft), goal);
			int iconWidth = IconButton.width(icon) + GAP;
			row(IconButton.forEntry(cellX, y, LINE, icon, () -> minecraft.gui.setScreen(new IconPickerScreen(this,
					chosen -> Checklists.get(minecraft).icons.put(goal, chosen)))));
			row(new FlatButton(cellX + iconWidth, y, cell - buttons - iconWidth, LINE, Goals.label(minecraft, goal), () -> {
				Checklists.setHas(minecraft, goal, !has);
				refresh();
			}).check(has));
			if (canReroll) row(new FlatButton(cellX + cell - 72, y, 48, LINE, "Reroll", () -> reroll(goal)).hint("Get this from the new villager next to you"));
			row(new FlatButton(cellX + cell - 20, y, 20, LINE, "x", () -> {
				goals().remove(goal);
				Checklists.save();
				refresh();
			}).hint("Take it off the list"));
		});
	}

	private void reroll(String goal) {
		if (TradeFinder.isRunning()) {
			notice("Already rerolling");
			return;
		}
		Holder<Enchantment> book = Goals.books(minecraft).get(goal);
		Job job = book != null ? Job.LIBRARIAN : Job.byGoal(goal);
		if (job == null) {
			notice("Villagers here don't sell that");
			return;
		}
		Villager villager = TradeFinder.target(minecraft, job);
		boolean anyone = Config.get().manualReroll && book != null;
		if (villager == null && !anyone) {
			notice("Stand next to a new " + job.label().toLowerCase() + " first");
		} else if (book == null) {
			minecraft.gui.setScreen(new TradePickerScreen(this, villager));
		} else {
			String label = Goals.label(minecraft, goal);
			Runnable start = () -> {
				minecraft.gui.setScreen(null);
				TradeFinder.startBook(minecraft, villager, book, book.value().getMaxLevel(), Config.get().maxPrice, label);
			};
			if (Config.get().duplicateWarning && Checklists.has(minecraft, goal)) {
				confirm("You already have " + label, "Do you want another villager with this book?", start);
			} else {
				start.run();
			}
		}
	}

	private static Set<String> withoutNotes(List<String> goals) {
		Set<String> result = new HashSet<>(goals);
		result.removeIf(Goals::isNote);
		return result;
	}

	private boolean isCurrent(Goals.Preset preset) {
		return withoutNotes(goals()).equals(new HashSet<>(Goals.goalsOf(minecraft, preset)));
	}

	private void use(Goals.Preset preset) {
		Runnable apply = () -> {
			List<String> next = new ArrayList<>(Goals.goalsOf(minecraft, preset));
			goals().stream().filter(Goals::isNote).forEach(next::add);
			Checklists.get(minecraft).goals = next;
			Checklists.save();
			scrollToTop();
			refresh();
		};
		boolean edited = !withoutNotes(goals()).isEmpty() && Goals.PRESETS.stream().noneMatch(this::isCurrent);
		if (edited) confirm("Switch to " + preset.name() + "?", "This replaces your list. Your check marks and own items stay.", apply);
		else apply.run();
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
		super.extractRenderState(graphics, mouseX, mouseY, delta);
		if (goals().isEmpty()) {
			graphics.centeredText(font, "Pick a preset, or add your own items", (left + right) / 2, (top + bottom) / 2, 0xFFA9ABB7);
		}
	}
}
