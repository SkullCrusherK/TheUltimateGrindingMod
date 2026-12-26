package com.skullcrusherk.smpost;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.phys.AABB;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Remembers the trades of every villager the player opens, so search can find who buys or sells something. */
public class VillagerMemory {
	public static class Trade {
		/** Everything this trade can be found by. */
		public String text = "";
		/** What it costs in emeralds, or 0 if the villager is the one paying. */
		public int price;
	}

	public static class Known {
		public String job = "";
		public String dimension = "";
		public long pos;
		public List<Trade> trades = new ArrayList<>();
	}

	public static final int COLOR = 0x4FE3FF;
	private static final int RANGE = 64;
	/** Closer than this, the game would be showing us the villager if it were still there. */
	private static final int SURELY_VISIBLE = 24;
	private static final Gson GSON = new Gson();

	/** World, then villager. */
	private static Map<String, Map<String, Known>> worlds;
	private static String world;

	private static Set<UUID> glowing = new HashSet<>();
	/** Matching villagers too far away for the game to show. */
	private static List<AABB> distant = new ArrayList<>();
	private static int cheapest;

	private static Map<String, Known> here(Minecraft mc) {
		if (worlds == null) load();
		if (world == null) world = Checklists.worldKey(mc);
		return worlds.computeIfAbsent(world, key -> new HashMap<>());
	}

	public static void record(Minecraft mc, Villager villager, MerchantOffers offers) {
		if (!Config.get().chestSearch || offers == null || offers.isEmpty()) return;
		Known known = new Known();
		known.job = villager.getVillagerData().profession().value().name().getString();
		known.dimension = dimension(mc);
		known.pos = villager.blockPosition().asLong();
		for (MerchantOffer offer : offers) {
			ItemStack result = offer.getResult();
			ItemStack cost = offer.getCostA();
			Trade trade = new Trade();
			// Nearly every trade uses emeralds, so finding those wouldn't help.
			trade.text = (result.is(Items.EMERALD) ? "" : ChestMemory.searchText(result)) + "\n" + (cost.is(Items.EMERALD) ? "" : ChestMemory.searchText(cost));
			trade.price = cost.is(Items.EMERALD) ? cost.getCount() : 0;
			known.trades.add(trade);
		}
		String before = GSON.toJson(here(mc).put(villager.getStringUUID(), known));
		if (before.equals(GSON.toJson(known))) return;
		save();
		ChestSearch.changed();
	}

	/** Forget a villager whose trades are being rerolled. */
	public static void forget(Minecraft mc, Villager villager) {
		if (here(mc).remove(villager.getStringUUID()) != null) save();
	}

	/** Look for who buys or sells something. */
	static void search(Minecraft mc) {
		Set<UUID> matches = new HashSet<>();
		List<AABB> boxes = new ArrayList<>();
		int best = 0;
		Map<UUID, Entity> visible = new HashMap<>();
		for (Entity entity : mc.level.entitiesForRendering()) {
			if (entity instanceof Villager) visible.put(entity.getUUID(), entity);
		}
		for (Map.Entry<String, Known> entry : here(mc).entrySet()) {
			Known known = entry.getValue();
			if (!known.dimension.equals(dimension(mc))) continue;
			boolean match = ChestSearch.matches(known.job.toLowerCase(Locale.ROOT));
			int price = 0;
			for (Trade trade : known.trades) {
				if (trade.text.lines().noneMatch(ChestSearch::matches)) continue;
				match = true;
				if (trade.price > 0 && (price == 0 || trade.price < price)) price = trade.price;
			}
			if (!match) continue;

			UUID id = UUID.fromString(entry.getKey());
			Entity villager = visible.get(id);
			if (villager != null) {
				known.pos = villager.blockPosition().asLong();
			}
			BlockPos pos = BlockPos.of(known.pos);
			double distance = Math.sqrt(pos.distSqr(mc.player.blockPosition()));
			if (distance > RANGE || villager == null && distance < SURELY_VISIBLE) continue;
			matches.add(id);
			if (villager == null) boxes.add(new AABB(pos.getX() + 0.2, pos.getY(), pos.getZ() + 0.2, pos.getX() + 0.8, pos.getY() + 1.95, pos.getZ() + 0.8));
			if (price > 0 && (best == 0 || price < best)) best = price;
		}
		glowing = matches;
		distant = boxes;
		cheapest = best;
	}

	static void clearSearch() {
		glowing = new HashSet<>();
		distant = new ArrayList<>();
	}

	/** Like "2 villagers, from 12 emeralds". Empty if there aren't any. */
	static String result() {
		if (glowing.isEmpty()) return "";
		return glowing.size() + (glowing.size() == 1 ? " villager" : " villagers") + (cheapest == 0 ? "" : (glowing.size() == 1 ? ", " : ", from ") + cheapest + (cheapest == 1 ? " emerald" : " emeralds"));
	}

	static List<AABB> distant() {
		return distant;
	}

	/** The outline color for an entity, or null for none. A search takes over from the restock colors while it has matches. */
	public static Integer highlightFor(Entity entity) {
		if (!(entity instanceof Villager)) return null;
		if (!glowing.isEmpty()) return glowing.contains(entity.getUUID()) ? COLOR : null;
		RestockTracker.Stock stock = RestockTracker.highlightFor(entity);
		return stock == null ? null : stock.color;
	}

	public static int count(Minecraft mc) {
		return here(mc).size();
	}

	public static void forgetAll(Minecraft mc) {
		here(mc).clear();
		save();
		ChestSearch.changed();
	}

	public static void onDisconnect() {
		world = null;
		clearSearch();
	}

	private static String dimension(Minecraft mc) {
		return mc.level.dimension().identifier().toString();
	}

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve("smpost-villagers.json");
	}

	private static void load() {
		worlds = new HashMap<>();
		if (!Files.exists(file())) return;
		try {
			Map<String, Map<String, Known>> read = GSON.fromJson(Files.readString(file()), new TypeToken<HashMap<String, HashMap<String, Known>>>() { }.getType());
			if (read != null) worlds = read;
		} catch (Exception e) {
			SMPost.LOGGER.warn("Could not read remembered villagers, starting over", e);
		}
	}

	private static void save() {
		try {
			Path temp = file().resolveSibling("smpost-villagers.tmp");
			Files.writeString(temp, GSON.toJson(worlds));
			Files.move(temp, file(), StandardCopyOption.REPLACE_EXISTING);
		} catch (Exception e) {
			SMPost.LOGGER.warn("Could not save remembered villagers", e);
		}
	}
}
