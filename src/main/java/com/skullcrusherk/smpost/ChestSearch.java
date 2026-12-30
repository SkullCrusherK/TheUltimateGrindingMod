package com.skullcrusherk.smpost;

import com.skullcrusherk.smpost.mixin.AbstractContainerScreenAccessor;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.AnvilScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.EnderChestBlockEntity;
import net.minecraft.world.phys.AABB;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** Finds an item in the chests and villagers we remember, and lights them up through walls. */
public class ChestSearch {
	private static final int RANGE = 64;
	private static final int COLOR = 0xFFC73A;
	private static final int ENDER_COLOR = 0xC86BFF;

	private static String query = "";
	/** When looking for certain items, what they can be found by. Then "Sugar" doesn't also find sugar cane. */
	private static Set<String> exact = Set.of();
	private static List<AABB> found = new ArrayList<>();
	private static int items;
	private static int carried;
	private static int carriedInShulkers;
	private static boolean dirty;

	private enum Ender { NO, LOOSE, IN_SHULKER }

	private static Ender ender = Ender.NO;
	/** Placed ender chests nearby, when what we're looking for is in the player's ender chest. */
	private static List<AABB> enderChests = List.of();

	public static boolean isActive() {
		return Config.get().chestSearch && !query.isBlank();
	}

	public static String query() {
		return query;
	}

	public static void setQuery(String text) {
		query = text;
		exact = Set.of();
		dirty = true;
	}

	/** Look for exactly these items. Returns false, and changes nothing, if there aren't any nearby. */
	public static boolean find(Minecraft mc, String label, List<ItemStack> wanted) {
		String before = query;
		Set<String> beforeExact = exact;
		query = label;
		exact = wanted.stream().map(ChestMemory::searchText).collect(Collectors.toSet());
		dirty = true;
		tick(mc);
		if (!found.isEmpty() || ender != Ender.NO || !VillagerMemory.result().isEmpty()) return true;
		query = before;
		exact = beforeExact;
		dirty = true;
		return false;
	}

	/** Whether something with this text is what we're looking for. */
	static boolean matches(String text) {
		return exact.isEmpty() ? text.contains(query.toLowerCase(Locale.ROOT).trim()) : exact.contains(text);
	}

	public static void changed() {
		dirty = true;
	}

	/** Like "3 chests, 128 items. 12 in your inventory". */
	public static String result() {
		List<String> parts = new ArrayList<>();
		if (carried > 0) parts.add(carried + " in your inventory");
		if (carriedInShulkers > 0) parts.add(carriedInShulkers + " in shulker boxes you're carrying");
		if (!found.isEmpty()) parts.add(found.size() + (found.size() == 1 ? " chest, " : " chests, ") + items + (items == 1 ? " item" : " items"));
		if (ender == Ender.LOOSE) parts.add("In your ender chest");
		if (ender == Ender.IN_SHULKER) parts.add("In a shulker box in your ender chest");
		if (!VillagerMemory.result().isEmpty()) parts.add(VillagerMemory.result());
		return parts.isEmpty() ? "Not in your inventory, or any chest or villager you've opened nearby" : String.join(". ", parts);
	}

	public static String status() {
		return "\"" + query.trim() + "\": " + result() + " (" + SMPost.searchKeyName() + " to change)";
	}

	public static void tick(Minecraft mc) {
		if (!isActive()) {
			found = new ArrayList<>();
			ender = Ender.NO;
			enderChests = List.of();
			carried = 0;
			carriedInShulkers = 0;
			VillagerMemory.clearSearch();
			return;
		}
		if (!dirty && mc.level.getGameTime() % 10 != 0) return;
		dirty = false;

		List<AABB> boxes = new ArrayList<>();
		List<Long> gone = new ArrayList<>();
		int total = 0;
		Map<Long, ChestMemory.Chest> chests = ChestMemory.here(mc);
		for (Map.Entry<Long, ChestMemory.Chest> entry : chests.entrySet()) {
			BlockPos pos = BlockPos.of(entry.getKey());
			if (pos.distSqr(mc.player.blockPosition()) > RANGE * RANGE) continue;
			if (mc.level.isLoaded(pos) && !mc.level.getBlockState(pos).hasBlockEntity()) {
				gone.add(entry.getKey());
				continue;
			}
			int count = 0;
			for (ChestMemory.Stored stored : entry.getValue().items) {
				if (matches(stored.text)) count += stored.count;
			}
			if (count == 0) continue;
			total += count;
			AABB box = new AABB(pos);
			if (entry.getValue().other != null) box = box.minmax(new AABB(BlockPos.of(entry.getValue().other)));
			boxes.add(box);
		}
		found = boxes;
		carried = ChestMemory.carried(mc, false);
		carriedInShulkers = ChestMemory.carried(mc, true);
		ender = findEnder(mc);
		enderChests = ender == Ender.NO ? List.of() : placedEnderChests(mc);
		VillagerMemory.search(mc);
		items = total;
		if (!gone.isEmpty()) {
			gone.forEach(chests::remove);
			ChestMemory.save();
		}
	}

	/** Ones the player opened, and any others the game has loaded nearby. They all hold the same things. */
	private static List<AABB> placedEnderChests(Minecraft mc) {
		Set<BlockPos> places = new HashSet<>();
		BlockPos center = mc.player.blockPosition();
		boolean gone = ChestMemory.openedEnderChests(mc).keySet().removeIf(key -> {
			BlockPos pos = BlockPos.of(key);
			return mc.level.isLoaded(pos) && !mc.level.getBlockState(pos).is(Blocks.ENDER_CHEST);
		});
		if (gone) ChestMemory.save();
		for (long key : ChestMemory.openedEnderChests(mc).keySet()) {
			if (BlockPos.of(key).distSqr(center) <= RANGE * RANGE) places.add(BlockPos.of(key));
		}
		for (int x = (center.getX() - RANGE) >> 4; x <= (center.getX() + RANGE) >> 4; x++) {
			for (int z = (center.getZ() - RANGE) >> 4; z <= (center.getZ() + RANGE) >> 4; z++) {
				if (!mc.level.hasChunk(x, z)) continue;
				for (BlockEntity block : mc.level.getChunk(x, z).getBlockEntities().values()) {
					if (block instanceof EnderChestBlockEntity && block.getBlockPos().distSqr(center) <= RANGE * RANGE) places.add(block.getBlockPos().immutable());
				}
			}
		}
		return places.stream().map(AABB::new).toList();
	}

	private static Ender findEnder(Minecraft mc) {
		ChestMemory.Chest chest = ChestMemory.enderChest(mc);
		Ender result = Ender.NO;
		if (chest == null) return result;
		for (ChestMemory.Stored stored : chest.items) {
			if (!matches(stored.text)) continue;
			if (!stored.nested) return Ender.LOOSE;
			result = Ender.IN_SHULKER;
		}
		return result;
	}

	/** Outline matching slots, shulker boxes with a match inside, and ender chests when the item is in yours. */
	private static void outlineSlots(GuiGraphicsExtractor graphics, AbstractContainerScreen<?> screen) {
		int left = ((AbstractContainerScreenAccessor) screen).smpost$left();
		int top = ((AbstractContainerScreenAccessor) screen).smpost$top();
		for (Slot slot : screen.getMenu().slots) {
			if (!slot.hasItem() || !slot.isActive()) continue;
			boolean enderChest = ender != Ender.NO && slot.getItem().is(Items.ENDER_CHEST);
			if (!enderChest && !ChestMemory.matches(slot.getItem())) continue;
			int color = enderChest ? 0xFF000000 | ENDER_COLOR : 0xFF000000 | COLOR;
			int x = left + slot.x - 1;
			int y = top + slot.y - 1;
			graphics.fill(x, y, x + 18, y + 1, color);
			graphics.fill(x, y + 17, x + 18, y + 18, color);
			graphics.fill(x, y, x + 1, y + 18, color);
			graphics.fill(x + 17, y, x + 18, y + 18, color);
			graphics.fill(x + 1, y + 1, x + 17, y + 17, color & 0x00FFFFFF | 0x40000000);
		}
	}

	/** Called while the frame is being put together. */
	public static void draw() {
		if (!isActive()) return;
		for (AABB box : found) {
			Gizmos.cuboid(box.inflate(0.01), GizmoStyle.strokeAndFill(0xFF000000 | COLOR, 3.0F, 0x48000000 | COLOR)).setAlwaysOnTop();
		}
		for (AABB box : enderChests) {
			Gizmos.cuboid(box.inflate(0.01), GizmoStyle.strokeAndFill(0xFF000000 | ENDER_COLOR, 3.0F, 0x48000000 | ENDER_COLOR)).setAlwaysOnTop();
		}
		for (AABB box : VillagerMemory.distant()) {
			Gizmos.cuboid(box, GizmoStyle.strokeAndFill(0xFF000000 | VillagerMemory.COLOR, 3.0F, 0x48000000 | VillagerMemory.COLOR)).setAlwaysOnTop();
		}
	}

	/** Put the search bar at the bottom of inventory and chest screens. */
	public static void addBar(Minecraft mc, Screen screen, int width, int height) {
		if (!Config.get().chestSearch || !(screen instanceof AbstractContainerScreen<?>) || screen instanceof CreativeModeInventoryScreen
				|| screen instanceof MerchantScreen || screen instanceof AnvilScreen) return;
		if (screen instanceof ContainerScreen && height < 268) return; // a double chest would cover it

		EditBox box = bar(mc, width, height);
		Screens.getWidgets(screen).add(box);
		ScreenKeyboardEvents.allowKeyPress(screen).register((current, event) -> {
			if (!box.isFocused()) return true;
			// Otherwise typing "e" would close the inventory.
			if (event.key() == GLFW.GLFW_KEY_ESCAPE || event.isConfirmation()) current.setFocused(null);
			else box.keyPressed(event);
			return false;
		});
		ScreenMouseEvents.beforeMouseClick(screen).register((current, event) -> {
			if (box.isFocused() && !box.isMouseOver(event.x(), event.y())) current.setFocused(null);
		});
		ScreenEvents.afterExtract(screen).register((current, graphics, mouseX, mouseY, delta) -> {
			if (!isActive()) return;
			outlineSlots(graphics, (AbstractContainerScreen<?>) current);
			String text = result();
			int textWidth = mc.font.width(text);
			graphics.fill(width / 2 - textWidth / 2 - 4, box.getY() - 14, width / 2 + textWidth / 2 + 4, box.getY() - 2, 0xC0101115);
			graphics.text(mc.font, text, width / 2 - textWidth / 2, box.getY() - 12, 0xFF000000 | COLOR);
		});
	}

	static EditBox bar(Minecraft mc, int width, int height) {
		EditBox box = new EditBox(mc.font, width / 2 - 85, height - 22, 170, 18, Component.literal("Search chests and villagers"));
		box.setHint(Component.literal("Search chests and villagers").withColor(0xFF9A9CA8));
		box.setMaxLength(48);
		box.setValue(query);
		box.setResponder(ChestSearch::setQuery);
		return box;
	}
}
