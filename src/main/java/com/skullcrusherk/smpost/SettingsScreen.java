package com.skullcrusherk.smpost;

import net.minecraft.client.gui.components.EditBox;
import net.minecraft.world.entity.npc.villager.Villager;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/** The main menu: every setting, by section or by search. */
public class SettingsScreen extends MenuScreen {
	/** A row in the menu. The switch and the button are both optional. */
	private record Setting(Section section, String name, String about, Boolean on, Consumer<Boolean> set, String button, Runnable open) { }

	private static Section lastSection = Section.PVP;
	private EditBox search;

	/** Opens where the player left off. */
	public SettingsScreen() {
		this(lastSection);
	}

	public SettingsScreen(Section section) {
		super("SMPost", section, null);
		lastSection = section;
	}

	@Override
	protected String heading() {
		return query().isEmpty() ? section.label : "Search";
	}

	@Override
	protected void build() {
		String typed = search == null ? "" : search.getValue();
		int boxWidth = Math.min(140, (right - left) / 2);
		search = textBox(right - boxWidth, top - 26, boxWidth, "Search settings");
		search.setValue(typed);
		search.setResponder(text -> {
			scrollToTop();
			refresh();
		});
	}

	@Override
	protected void open(Section next) {
		if (next == Section.BREWING) {
			super.open(next);
			return;
		}
		section = next;
		lastSection = next;
		search.setValue("");
		scrollToTop();
		refresh();
	}

	private String query() {
		return search == null ? "" : search.getValue().toLowerCase(Locale.ROOT).trim();
	}

	@Override
	protected void buildRows() {
		String query = query();
		List<Setting> shown = settings().stream().filter(setting -> query.isEmpty()
				? setting.section == section
				: (setting.name + " " + setting.about).toLowerCase(Locale.ROOT).contains(query)).toList();
		list(shown, 1, top, bottom, SettingRow.HEIGHT, (setting, x, y, cell) -> {
			int rowWidth = setting.button == null ? cell : cell - 52;
			row(new SettingRow(x, y, rowWidth, setting.name, setting.about, setting.on, () -> {
				setting.set.accept(!setting.on);
				Config.save();
				refresh();
			}));
			if (setting.button != null) {
				row(new FlatButton(x + cell - 50, y, 50, SettingRow.HEIGHT, setting.button, setting.open).accent(setting.section.color));
			}
		});
	}

	private List<Setting> settings() {
		Config config = Config.get();
		List<Setting> all = new ArrayList<>();
		add(all, Section.PVP, "Mining colors", "Blocks go green to red as they break", config.miningColors, on -> config.miningColors = on);
		add(all, Section.PVP, "Clear nether", "No fog in the Nether", config.clearNether, on -> config.clearNether = on);
		add(all, Section.PVP, "Clear water", "No fog underwater", config.clearWater, on -> config.clearWater = on);
		add(all, Section.PVP, "Clear lava", "No fog in lava", config.clearLava, on -> config.clearLava = on);
		add(all, Section.PVP, "Clear powder snow", "No fog in powder snow", config.clearPowderSnow, on -> config.clearPowderSnow = on);

		all.add(new Setting(Section.VILLAGERS, "Trade finder", "Stand by a new villager, or press " + SMPost.pickKeyName(), null, null, "Choose", this::openPicker));
		add(all, Section.VILLAGERS, "Restock highlights", "Red is sold out, green is ready", config.highlight, on -> config.highlight = on);
		add(all, Section.VILLAGERS, "Restock counts", "How many nearby are ready", config.restockCounts, on -> config.restockCounts = on);
		add(all, Section.VILLAGERS, "Restock sound", "Plays when one restocks", config.restockSound, on -> config.restockSound = on);
		add(all, Section.VILLAGERS, "Cure timer", "Counts down zombie villager cures", config.cureTimer, on -> config.cureTimer = on);
		add(all, Section.VILLAGERS, "Duplicate warning", "Asks before finding a book twice", config.duplicateWarning, on -> config.duplicateWarning = on);
		add(all, Section.VILLAGERS, "Work while tabbed out", "Rerolls and brewing keep going", config.rerollTabbedOut, on -> config.rerollTabbedOut = on);

		Checklists.World world = Checklists.get(minecraft);
		long done = world.goals.stream().filter(goal -> Checklists.has(minecraft, goal)).count();
		all.add(new Setting(Section.CHECKLISTS, "Villager checklist", world.goals.isEmpty() ? "Not started yet" : done + " of " + world.goals.size() + " done",
				config.villagerShown, on -> config.villagerShown = on, "Open", () -> minecraft.setScreen(new VillagerListScreen(this))));
		for (Checklists.CustomList list : world.lists) {
			all.add(new Setting(Section.CHECKLISTS, list.name, list.doneCount() + " of " + list.items.size() + " done", list.shown, on -> {
				list.shown = on;
				Checklists.save();
			}, "Open", () -> minecraft.setScreen(new CustomListScreen(this, list))));
		}
		all.add(new Setting(Section.CHECKLISTS, "New checklist", "For farms, builds or anything else", null, null, "Create", () -> minecraft.setScreen(new NewListScreen(this))));
		add(all, Section.CHECKLISTS, "Check off by itself", "Marks a villager when you open it", config.autoCheck, on -> config.autoCheck = on);

		all.add(new Setting(Section.CHESTS, "Chest search", "Press " + SMPost.searchKeyName() + ", or use the bar in your inventory", config.chestSearch,
				on -> config.chestSearch = on, "Search", () -> {
					if (config.chestSearch) minecraft.setScreen(new ChestSearchScreen());
					else notice("Turn chest search on first");
				}));
		all.add(new Setting(Section.CHESTS, "Remembered chests", ChestMemory.count(minecraft) + " in this world", null, null, "Forget",
				() -> confirm("Forget every chest here?", "You'd need to open them again to search them.", () -> {
					ChestMemory.forgetAll(minecraft);
					refresh();
				})));

		all.add(new Setting(Section.BREWING, "Auto brewer", "Brews potions in up to 10 stands", null, null, "Open", () -> open(Section.BREWING)));

		all.add(new Setting(Section.GENERAL, "Move and resize", "Put what's on screen where you want it", null, null, "Edit", () -> minecraft.setScreen(new HudEditorScreen(this))));
		add(all, Section.GENERAL, "Show on screen", "Everything SMPost draws while you play. Key: " + SMPost.hudKeyName(), config.hud, on -> config.hud = on);
		return all;
	}

	private static void add(List<Setting> all, Section section, String name, String about, boolean on, Consumer<Boolean> set) {
		all.add(new Setting(section, name, about, on, set, null, null));
	}

	private void openPicker() {
		Villager villager = TradeFinder.target(minecraft, null);
		if (TradeFinder.isRunning()) notice("Already searching");
		else if (villager == null) notice("Stand next to a new villager first");
		else minecraft.setScreen(new TradePickerScreen(this, villager));
	}
}
