package com.skullcrusherk.smpost;

import net.minecraft.client.gui.components.EditBox;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/** The main menu: every setting, by section or by search. */
public class SettingsScreen extends MenuScreen {
	private static Section lastSection = Section.OVERLAYS;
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
		if (next == Section.BREWING || next == Section.REROLLING) {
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
				? setting.section() == section
				: (setting.name() + " " + setting.about()).toLowerCase(Locale.ROOT).contains(query)).toList();
		list(shown, 1, top, bottom, SettingRow.HEIGHT, this::settingRow);
	}

	private List<Setting> settings() {
		Config config = Config.get();
		List<Setting> all = new ArrayList<>();
		all.add(new Setting(Section.OVERLAYS, "Mining colors", "Mole PvP: see when cobwebs will break", config.miningColors, on -> config.miningColors = on)
				.detail("Blocks fade from green to red as they break. This is useful in mole PvP to know when cobwebs are about to break."));
		all.add(new Setting(Section.OVERLAYS, "Boxed cobwebs", "See who's inside a web and who isn't", config.boxedCobwebs, BoxedCobwebs::set)
				.detail("Draws an outline around each cobweb, so you can tell whether players are in or out of it. Walls still hide them."));
		add(all, Section.OVERLAYS, "Clear nether", "No fog in the Nether", config.clearNether, on -> config.clearNether = on);
		add(all, Section.OVERLAYS, "Clear water", "No fog underwater", config.clearWater, on -> config.clearWater = on);
		add(all, Section.OVERLAYS, "Clear lava", "No fog in lava", config.clearLava, on -> config.clearLava = on);
		add(all, Section.OVERLAYS, "Clear powder snow", "No fog in powder snow", config.clearPowderSnow, on -> config.clearPowderSnow = on);
		int big = config.itemSizes.size();
		all.add(new Setting(Section.OVERLAYS, "Bigger dropped items", big == 0 ? "Pick items and how big they look" : big + (big == 1 ? " item" : " items") + " chosen",
				config.bigItems, on -> config.bigItems = on, "Edit", () -> minecraft.gui.setScreen(new BigItemsScreen(this))));

		all.add(new Setting(Section.VILLAGERS, "Restock highlights", "Red is sold out, green is ready", config.highlight, on -> config.highlight = on)
				.detail("Beta: this is a best guess from the sounds villagers make, so it can be wrong. Opening a villager always corrects it.").markBeta());
		add(all, Section.VILLAGERS, "Restock counts", "How many nearby are ready", config.restockCounts, on -> config.restockCounts = on);
		all.add(new Setting(Section.VILLAGERS, "Restock sound", "Plays when one restocks", config.restockSound, on -> config.restockSound = on)
				.detail("Beta: this is a best guess from the sounds villagers make, so it can be wrong.").markBeta());
		add(all, Section.VILLAGERS, "Cure timer", "Counts down zombie villager cures", config.cureTimer, on -> config.cureTimer = on);

		all.add(new Setting(Section.REROLLING, "Auto villager reroller", "Gets the books and trades you want", null, null, "Open", () -> open(Section.REROLLING)));
		add(all, Section.REROLLING, "Duplicate warning", "Asks before getting a book twice", config.duplicateWarning, on -> config.duplicateWarning = on);
		add(all, Section.REROLLING, "Work while tabbed out", "Off: rerolls and brewing wait for you", config.rerollTabbedOut, on -> config.rerollTabbedOut = on);

		Checklists.World world = Checklists.get(minecraft);
		long done = world.goals.stream().filter(goal -> Checklists.has(minecraft, goal)).count();
		all.add(new Setting(Section.CHECKLISTS, "Villager checklist", world.goals.isEmpty() ? "Not started yet" : done + " of " + world.goals.size() + " done",
				config.villagerShown, on -> config.villagerShown = on, "Open", () -> minecraft.gui.setScreen(new VillagerListScreen(this))));
		for (Checklists.CustomList list : world.lists) {
			all.add(new Setting(Section.CHECKLISTS, list.name, list.doneCount() + " of " + list.items.size() + " done", list.shown, on -> {
				list.shown = on;
				Checklists.save();
			}, "Open", () -> minecraft.gui.setScreen(new CustomListScreen(this, list))).icon(Icons.of(list.icon, list.name)));
		}
		all.add(new Setting(Section.CHECKLISTS, "New checklist", "For farms, builds or anything else", null, null, "Create", () -> minecraft.gui.setScreen(new NewListScreen(this))));
		add(all, Section.CHECKLISTS, "Check off by itself", "Marks a villager when you open it", config.autoCheck, on -> config.autoCheck = on);

		all.add(new Setting(Section.CHESTS, "Chest and villager search", "Press " + SMPost.searchKeyName() + ", or use the bar in your inventory", config.chestSearch,
				on -> config.chestSearch = on, "Search", () -> {
					if (config.chestSearch) minecraft.gui.setScreen(new ChestSearchScreen());
					else notice("Turn search on first");
				}));
		all.add(new Setting(Section.CHESTS, "Remembered chests", ChestMemory.count(minecraft) + " in this world", null, null, "Forget",
				() -> confirm("Forget every chest here?", "You'd need to open them again to search them.", () -> {
					ChestMemory.forgetAll(minecraft);
					refresh();
				})));

		all.add(new Setting(Section.CHESTS, "Remembered villagers", VillagerMemory.count(minecraft) + " in this world", null, null, "Forget",
				() -> confirm("Forget every villager here?", "You'd need to open them again to search them.", () -> {
					VillagerMemory.forgetAll(minecraft);
					refresh();
				})));

		all.add(new Setting(Section.CHESTS, "End city finder", "Marks possible spots, " + EndCities.count(minecraft) + " checked", config.endCities, on -> config.endCities = on, "Reset",
				() -> confirm("Forget the spots you've checked?", "They'll get markers again.", () -> {
					EndCities.forgetAll(minecraft);
					refresh();
				})).detail("Boxes mark every spot within 1,000 blocks where an End city could be: green is close, orange is farther, and red is farthest. Look near one to see how far it is. Many spots are empty."));

		all.add(new Setting(Section.BREWING, "Auto brewer", "Brews potions in up to 10 stands", null, null, "Open", () -> open(Section.BREWING)));

		all.add(new Setting(Section.ANVIL, "Auto anvil", "Open an anvil to use it", config.autoAnvil, on -> config.autoAnvil = on, "Options", () -> minecraft.gui.setScreen(new AnvilOptionsScreen(this)))
				.detail("Puts the enchanted books in your inventory on a tool or armor piece in the cheapest order, and shows the levels you need."));

		all.add(new Setting(Section.GENERAL, "Move and resize", "Put what's on screen where you want it", null, null, "Edit", () -> minecraft.gui.setScreen(new HudEditorScreen(this))));
		add(all, Section.GENERAL, "Show on screen", "Everything SMPost draws while you play. Key: " + SMPost.hudKeyName(), config.hud, on -> config.hud = on);
		return all;
	}

	private static void add(List<Setting> all, Section section, String name, String about, boolean on, Consumer<Boolean> set) {
		all.add(new Setting(section, name, about, on, set));
	}
}
