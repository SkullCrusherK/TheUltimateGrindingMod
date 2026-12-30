package com.skullcrusherk.smpost;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.DispenserMenu;
import net.minecraft.world.inventory.HopperMenu;
import net.minecraft.world.inventory.ShulkerBoxMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.EnderChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Remembers what was in each chest the last time the player opened it. The server doesn't tell us what's
 * in a chest any other way, so this can be out of date if someone else has been in it since.
 */
public class ChestMemory {
	/** One stack: everything it can be found by, and how many. */
	public static class Stored {
		public String text = "";
		public int count;
		/** Inside a shulker box (or another item) rather than loose. */
		public boolean nested;
	}

	public static class Chest {
		/** The other half of a double chest, or null. */
		public Long other;
		public List<Stored> items = new ArrayList<>();
	}

	private static final Gson GSON = new Gson();
	private static final int OPEN_WAIT = 60;
	/** Kept next to the dimensions, since every ender chest has the same things in it. */
	private static final String ENDER = "ender_chest";

	/** World, then dimension, then block position. */
	private static Map<String, Map<String, Map<Long, Chest>>> worlds;
	private static String world;

	private static BlockPos lastUsed;
	private static long lastUsedAt;
	private static AbstractContainerMenu openMenu;
	private static BlockPos openPos;
	private static int openTicks;

	/** The player right-clicked a block that may be about to open. */
	public static void onUse(Minecraft mc, BlockPos pos) {
		if (mc.level == null) return;
		BlockState state = mc.level.getBlockState(pos);
		if (!state.hasBlockEntity()) return;
		lastUsed = pos.immutable();
		lastUsedAt = mc.level.getGameTime();
	}

	public static void tick(Minecraft mc) {
		AbstractContainerMenu menu = mc.player.containerMenu;
		if (menu == openMenu) {
			if (openMenu != null && ++openTicks % 20 == 5) record(mc);
			return;
		}
		if (openMenu != null && openTicks > 2) record(mc);
		openMenu = null;
		if (menu == mc.player.inventoryMenu) return;

		boolean stores = menu instanceof ChestMenu || menu instanceof ShulkerBoxMenu || menu instanceof HopperMenu || menu instanceof DispenserMenu;
		if (Config.get().chestSearch && stores && lastUsed != null && mc.level.getGameTime() - lastUsedAt <= OPEN_WAIT) {
			openMenu = menu;
			openPos = lastUsed;
			openTicks = 0;
		}
		lastUsed = null;
	}

	private static void record(Minecraft mc) {
		Chest chest = new Chest();
		for (Slot slot : openMenu.slots) {
			if (!(slot.container instanceof Inventory) && slot.hasItem()) add(chest.items, slot.getItem(), false);
		}

		long pos = openPos.asLong();
		BlockState state = mc.level.getBlockState(openPos);
		if (!state.hasBlockEntity()) return;
		if (state.getBlock() instanceof EnderChestBlock) {
			here(mc);
			worlds.get(world).computeIfAbsent(ENDER, key -> new HashMap<>()).put(0L, chest);
			openedEnderChests(mc).put(pos, new Chest());
			here(mc).remove(pos); // whatever was here before is gone
			save();
			ChestSearch.changed();
			return;
		}
		Map<Long, Chest> here = here(mc);
		if (state.getBlock() instanceof ChestBlock && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
			long second = ChestBlock.getConnectedBlockPos(openPos, state).asLong();
			here.remove(Math.max(pos, second));
			chest.other = Math.max(pos, second);
			pos = Math.min(pos, second);
		}
		here.put(pos, chest);
		save();
		ChestSearch.changed();
	}

	/** Everything an item can be found by: its names and enchantments. */
	static String searchText(ItemStack stack) {
		StringBuilder text = new StringBuilder(stack.getHoverName().getString()).append(' ').append(stack.getItemName().getString());
		enchantments(text, stack.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY));
		enchantments(text, stack.getOrDefault(DataComponents.STORED_ENCHANTMENTS, ItemEnchantments.EMPTY));
		return text.toString().toLowerCase(Locale.ROOT);
	}

	private static void add(List<Stored> items, ItemStack stack, boolean nested) {
		Stored stored = new Stored();
		stored.text = searchText(stack);
		stored.nested = nested;
		stored.count = stack.getCount();
		items.add(stored);
		// Look inside shulker boxes and other items that hold items.
		for (ItemStack inside : stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).nonEmptyItemCopyStream().toList()) {
			add(items, inside, true);
		}
	}

	private static void enchantments(StringBuilder text, ItemEnchantments enchantments) {
		for (Object2IntMap.Entry<Holder<Enchantment>> entry : enchantments.entrySet()) {
			text.append(' ').append(Enchantment.getFullname(entry.getKey(), entry.getIntValue()).getString());
		}
	}

	/** Chests we know about in this world and dimension. */
	public static Map<Long, Chest> here(Minecraft mc) {
		if (worlds == null) load();
		if (world == null) world = Checklists.worldKey(mc);
		return worlds.computeIfAbsent(world, key -> new HashMap<>())
				.computeIfAbsent(mc.level.dimension().identifier().toString(), key -> new HashMap<>());
	}

	/** What was in the player's ender chest, or null if we haven't seen it. */
	public static Chest enderChest(Minecraft mc) {
		here(mc);
		return worlds.get(world).getOrDefault(ENDER, Map.of()).get(0L);
	}

	/** Where the player opened ender chests in this dimension. What's inside is kept once for all of them. */
	public static Map<Long, Chest> openedEnderChests(Minecraft mc) {
		here(mc);
		return worlds.get(world).computeIfAbsent(ENDER + "@" + mc.level.dimension().identifier(), key -> new HashMap<>());
	}

	/** How many matching items the player is carrying. Set nested to count the ones inside shulker boxes instead. */
	public static int carried(Minecraft mc, boolean nested) {
		List<Stored> items = new ArrayList<>();
		Inventory inventory = mc.player.getInventory();
		for (int i = 0; i < inventory.getContainerSize(); i++) {
			if (!inventory.getItem(i).isEmpty()) add(items, inventory.getItem(i), false);
		}
		return items.stream().filter(stored -> stored.nested == nested && ChestSearch.matches(stored.text)).mapToInt(stored -> stored.count).sum();
	}

	/** Whether an item, or something inside it, matches the search. */
	public static boolean matches(ItemStack stack) {
		List<Stored> found = new ArrayList<>();
		add(found, stack, false);
		return found.stream().anyMatch(stored -> ChestSearch.matches(stored.text));
	}

	public static int count(Minecraft mc) {
		here(mc);
		return worlds.get(world).entrySet().stream().filter(entry -> !entry.getKey().startsWith(ENDER + "@")).mapToInt(entry -> entry.getValue().size()).sum();
	}

	public static void forgetAll(Minecraft mc) {
		here(mc);
		worlds.get(world).clear();
		save();
		ChestSearch.changed();
	}

	public static void onDisconnect() {
		world = null;
		openMenu = null;
		lastUsed = null;
	}

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve("smpost-chests.json");
	}

	private static void load() {
		worlds = new HashMap<>();
		if (!Files.exists(file())) return;
		try {
			Map<String, Map<String, Map<Long, Chest>>> read = GSON.fromJson(Files.readString(file()),
					new TypeToken<HashMap<String, HashMap<String, HashMap<Long, Chest>>>>() { }.getType());
			if (read != null) worlds = read;
		} catch (Exception e) {
			SMPost.LOGGER.warn("Could not read remembered chests, starting over", e);
		}
	}

	public static void save() {
		try {
			Path temp = file().resolveSibling("smpost-chests.tmp");
			Files.writeString(temp, GSON.toJson(worlds));
			Files.move(temp, file(), StandardCopyOption.REPLACE_EXISTING);
		} catch (Exception e) {
			SMPost.LOGGER.warn("Could not save remembered chests", e);
		}
	}
}
