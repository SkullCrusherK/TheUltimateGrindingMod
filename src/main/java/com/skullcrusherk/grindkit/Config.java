package com.skullcrusherk.grindkit;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;

/** Settings, saved to config/grindkit.json. */
public class Config {
	public boolean highlight = true;
	public boolean hud = true;
	public boolean restockSound = true;
	/** How far away (in blocks) villagers are highlighted. */
	public int highlightRange = 48;
	/** Last choices in the trade picker. */
	public boolean maxLevelOnly = true;
	public int maxPrice = 64;

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static Config instance = new Config();

	public static Config get() {
		return instance;
	}

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve("grindkit.json");
	}

	public static void load() {
		try {
			if (Files.exists(file())) {
				Config read = GSON.fromJson(Files.readString(file()), Config.class);
				if (read != null) instance = read;
			}
		} catch (Exception e) {
			GrindKit.LOGGER.warn("Could not read grindkit.json, using defaults", e);
		}
	}

	public static void save() {
		try {
			Files.writeString(file(), GSON.toJson(instance));
		} catch (Exception e) {
			GrindKit.LOGGER.warn("Could not save grindkit.json", e);
		}
	}
}
