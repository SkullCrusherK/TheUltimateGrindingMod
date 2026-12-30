package com.skullcrusherk.smpost;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

/** Settings, saved to config/smpost.json. */
public class Config {
	public boolean hud = true;
	/** Color blocks from green to red as they break, instead of cracks. */
	public boolean miningColors = true;
	/** Draw an outline around cobwebs. */
	public boolean boxedCobwebs = true;
	public boolean clearNether = true;
	public boolean clearWater = true;
	public boolean clearLava = true;
	public boolean clearPowderSnow = true;
	/** Show the auto anvil panel next to anvils. */
	public boolean autoAnvil = true;
	public AutoAnvil.Combine anvilCombine = AutoAnvil.Combine.ASK;
	/** Show about how many uses the anvil has left. */
	public boolean anvilUses = true;
	/** Draw chosen dropped items bigger. */
	public boolean bigItems = true;
	/** How big, by item id. */
	public Map<String, Float> itemSizes = new HashMap<>();
	/** Whether the starting items were added, so ones the player removes stay removed. */
	public boolean itemPresetsAdded;
	/** Restock highlights and sounds are still in beta, so they start off. */
	public boolean highlight;
	/** Whether they were turned off once for players who had them from before. */
	public boolean restockBeta;
	/** How far away (in blocks) villagers are highlighted. */
	public int highlightRange = 48;
	public boolean restockCounts = true;
	public boolean restockSound;
	public boolean cureTimer = true;
	/** Check off villagers when their trades are opened. */
	public boolean autoCheck = true;
	public boolean duplicateWarning = true;
	/** Whether and how the villager checklist shows on screen. */
	public boolean villagerShown = true;
	public Checklists.View villagerView = Checklists.View.LEFT;
	/** Remember what's in opened chests and show the search bar. */
	public boolean chestSearch = true;
	/** Mark the places an End city could be. */
	public boolean endCities = true;
	/** The player does the breaking and placing, and the mod only checks the trades. */
	public boolean manualReroll;
	/** Keep the reroller and brewer going while the game isn't the active window. Off, they wait until you're back. */
	public boolean rerollTabbedOut = true;
	/** Where on-screen pieces were moved to, by id. */
	public Map<String, Hud.Place> hudPlaces = new HashMap<>();
	/** Last choices in the trade picker. */
	public boolean maxLevelOnly = true;
	public int maxPrice = 64;

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static Config instance = new Config();

	public static Config get() {
		return instance;
	}

	private static Path file(String name) {
		return FabricLoader.getInstance().getConfigDir().resolve(name);
	}

	public static void load() {
		// Settings from when the mod was called GrindKit carry over.
		Path path = Files.exists(file("smpost.json")) ? file("smpost.json") : file("grindkit.json");
		try {
			if (Files.exists(path)) {
				Config read = GSON.fromJson(Files.readString(path), Config.class);
				if (read != null) instance = read;
			}
		} catch (Exception e) {
			SMPost.LOGGER.warn("Could not read {}, using defaults", path, e);
		}
		if (!instance.restockBeta) {
			instance.highlight = false;
			instance.restockSound = false;
			instance.restockBeta = true;
			save();
		}
		if (instance.hudPlaces == null) instance.hudPlaces = new HashMap<>();
		if (instance.itemSizes == null) instance.itemSizes = new HashMap<>();
		if (instance.anvilCombine == null) instance.anvilCombine = AutoAnvil.Combine.ASK;
		if (!instance.itemPresetsAdded) {
			instance.itemSizes.putIfAbsent("minecraft:dragon_egg", 2.0F);
			instance.itemSizes.putIfAbsent("minecraft:elytra", 2.0F);
			instance.itemPresetsAdded = true;
		}
		if (instance.villagerView == null) {
			// Older versions had "Off" as a view.
			instance.villagerView = Checklists.View.LEFT;
			instance.villagerShown = false;
		}
	}

	public static void save() {
		try {
			Files.writeString(file("smpost.json"), GSON.toJson(instance));
		} catch (Exception e) {
			SMPost.LOGGER.warn("Could not save smpost.json", e);
		}
	}
}
