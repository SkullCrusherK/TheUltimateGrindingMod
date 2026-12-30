package com.skullcrusherk.smpost;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.storage.LevelResource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** The villager checklist and the player's own lists. Each world or server has its own set. */
public class Checklists {
	public enum View {
		LEFT("What's left"), ALL("Full list");

		public final String label;

		View(String label) {
			this.label = label;
		}

		public View next() {
			return values()[(ordinal() + 1) % values().length];
		}
	}

	public static class Item {
		public String text = "";
		/** An item id, "none", or null to choose one from the name. */
		public String icon;
		public boolean done;
	}

	public static class CustomList {
		/** Where it is on screen is saved under this. Names can repeat, so they won't do. */
		public String id;
		public String name = "";
		public String icon;
		/** Whether it's on screen while playing. */
		public boolean shown = true;
		public View view = View.LEFT;
		public List<Item> items = new ArrayList<>();

		public long doneCount() {
			return items.stream().filter(item -> item.done).count();
		}
	}

	public static class World {
		/** What's on the villager checklist. */
		public List<String> goals = new ArrayList<>();
		/** Goals checked by hand. */
		public Set<String> manual = new LinkedHashSet<>();
		/** Goals we've seen a villager for, and which villagers. */
		public Map<String, Set<String>> villagers = new LinkedHashMap<>();
		public List<CustomList> lists = new ArrayList<>();
		/** Icons the player chose for goals. */
		public Map<String, String> icons = new LinkedHashMap<>();
	}

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static Map<String, World> worlds;
	private static String currentKey;

	/** The lists for the world we're in. */
	public static World get(Minecraft mc) {
		if (worlds == null) load();
		if (currentKey == null) currentKey = worldKey(mc);
		return worlds.computeIfAbsent(currentKey, key -> new World());
	}

	public static void onDisconnect() {
		currentKey = null;
	}

	static String worldKey(Minecraft mc) {
		if (mc.getSingleplayerServer() != null) {
			Path folder = mc.getSingleplayerServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
			return "world:" + folder.getFileName();
		}
		if (mc.getCurrentServer() != null) return "server:" + mc.getCurrentServer().ip.toLowerCase(Locale.ROOT);
		return "other";
	}

	public static boolean has(Minecraft mc, String goal) {
		World world = get(mc);
		return world.manual.contains(goal) || world.villagers.containsKey(goal);
	}

	public static void setHas(Minecraft mc, String goal, boolean has) {
		World world = get(mc);
		if (has) {
			world.manual.add(goal);
		} else {
			world.manual.remove(goal);
			world.villagers.remove(goal);
		}
		save();
	}

	/** Called while a villager's trades are open: checks off what it sells. */
	public static void onTrades(Minecraft mc, Villager villager, MerchantOffers offers) {
		if (Config.get().autoCheck && offers != null && !offers.isEmpty()) record(mc, villager, offers);
	}

	/** Whether this villager already covers something on the checklist, so it shouldn't be rerolled. */
	public static boolean isKeeper(Minecraft mc, Villager villager) {
		World world = get(mc);
		String id = villager.getStringUUID();
		return world.villagers.entrySet().stream().anyMatch(entry -> entry.getValue().contains(id) && world.goals.contains(entry.getKey()));
	}

	/** Check off everything this villager sells. */
	public static void record(Minecraft mc, Villager villager, MerchantOffers offers) {
		Set<String> sells = new HashSet<>();
		Holder<VillagerProfession> job = villager.getVillagerData().profession();
		if (!job.is(VillagerProfession.LIBRARIAN)) sells.add("job:" + job.getRegisteredName());
		for (MerchantOffer offer : offers) {
			ItemEnchantments stored = offer.getResult().getOrDefault(DataComponents.STORED_ENCHANTMENTS, ItemEnchantments.EMPTY);
			for (Object2IntMap.Entry<Holder<Enchantment>> entry : stored.entrySet()) {
				if (entry.getIntValue() >= entry.getKey().value().getMaxLevel()) sells.add(Goals.bookId(entry.getKey()));
			}
		}

		World world = get(mc);
		boolean changed = forget(world, villager, sells);
		for (String goal : sells) {
			boolean isNew = !has(mc, goal);
			if (!world.villagers.computeIfAbsent(goal, key -> new LinkedHashSet<>()).add(villager.getStringUUID())) continue;
			changed = true;
			if (isNew && world.goals.contains(goal)) {
				mc.player.displayClientMessage(Component.literal("\u2714 " + Goals.label(mc, goal) + " checked off!").withColor(0x55FF55), true);
			}
		}
		if (changed) save();
	}

	/** Forget a villager whose trades are about to be rerolled. */
	public static void forget(Minecraft mc, Villager villager) {
		if (forget(get(mc), villager, Set.of())) save();
	}

	/** Uncheck anything this villager used to sell and doesn't any more. */
	private static boolean forget(World world, Villager villager, Set<String> except) {
		String id = villager.getStringUUID();
		boolean changed = false;
		for (Map.Entry<String, Set<String>> entry : world.villagers.entrySet()) {
			if (!except.contains(entry.getKey()) && entry.getValue().remove(id)) changed = true;
		}
		world.villagers.values().removeIf(Set::isEmpty);
		return changed;
	}

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve("smpost-checklists.json");
	}

	private static void load() {
		worlds = new LinkedHashMap<>();
		if (!Files.exists(file())) return;
		try {
			Map<String, World> read = GSON.fromJson(Files.readString(file()), new TypeToken<LinkedHashMap<String, World>>() { }.getType());
			if (read == null) return;
			worlds = read;
			boolean added = false;
			for (World world : worlds.values()) {
				Set<String> ids = new LinkedHashSet<>();
				for (CustomList list : world.lists) {
					if (list.id == null) {
						// Older versions used the name, so keeping it keeps the list's spot on screen.
						list.id = ids.contains(list.name) ? UUID.randomUUID().toString() : list.name;
						added = true;
					}
					ids.add(list.id);
					// Older versions had "Off" as a view.
					if (list.view != null) continue;
					list.view = View.LEFT;
					list.shown = false;
				}
			}
			if (added) save();
		} catch (Exception e) {
			SMPost.LOGGER.warn("Could not read the checklists; keeping the old file as a backup", e);
			try {
				Files.move(file(), file().resolveSibling("smpost-checklists.broken.json"), StandardCopyOption.REPLACE_EXISTING);
			} catch (Exception ignored) {
				// nothing more we can do
			}
		}
	}

	public static void save() {
		try {
			// Write next to the real file first, so a crash can't leave half a list behind.
			Path temp = file().resolveSibling("smpost-checklists.tmp");
			Files.writeString(temp, GSON.toJson(worlds));
			Files.move(temp, file(), StandardCopyOption.REPLACE_EXISTING);
		} catch (Exception e) {
			SMPost.LOGGER.warn("Could not save the checklists", e);
		}
	}
}
