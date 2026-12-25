package com.skullcrusherk.smpost;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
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
import net.minecraft.world.phys.AABB;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Finds an item in the chests we remember and lights them up through walls. */
public class ChestSearch {
	private static final int RANGE = 64;
	private static final int COLOR = 0xFFC73A;

	private static String query = "";
	private static List<AABB> found = new ArrayList<>();
	private static int items;
	private static boolean dirty;

	public static boolean isActive() {
		return Config.get().chestSearch && !query.isBlank();
	}

	public static String query() {
		return query;
	}

	public static void setQuery(String text) {
		query = text;
		dirty = true;
	}

	public static void changed() {
		dirty = true;
	}

	/** Like "3 chests, 128 items". */
	public static String result() {
		if (found.isEmpty()) return "Not in any chest you've opened nearby";
		return found.size() + (found.size() == 1 ? " chest, " : " chests, ") + items + (items == 1 ? " item" : " items");
	}

	public static String status() {
		return "\"" + query.trim() + "\": " + result() + " (" + SMPost.searchKeyName() + " to change)";
	}

	public static void tick(Minecraft mc) {
		if (!isActive()) {
			found = new ArrayList<>();
			return;
		}
		if (!dirty && mc.level.getGameTime() % 10 != 0) return;
		dirty = false;

		String wanted = query.toLowerCase(Locale.ROOT).trim();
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
				if (stored.text.contains(wanted)) count += stored.count;
			}
			if (count == 0) continue;
			total += count;
			AABB box = new AABB(pos);
			if (entry.getValue().other != null) box = box.minmax(new AABB(BlockPos.of(entry.getValue().other)));
			boxes.add(box);
		}
		found = boxes;
		items = total;
		if (!gone.isEmpty()) {
			gone.forEach(chests::remove);
			ChestMemory.save();
		}
	}

	/** Called while the frame is being put together. */
	public static void draw() {
		if (!isActive()) return;
		for (AABB box : found) {
			Gizmos.cuboid(box.inflate(0.01), GizmoStyle.strokeAndFill(0xFF000000 | COLOR, 3.0F, 0x48000000 | COLOR)).setAlwaysOnTop();
		}
	}

	/** Put the search bar at the bottom of inventory and chest screens. */
	public static void addBar(Minecraft mc, Screen screen, int width, int height) {
		if (!Config.get().chestSearch || !(screen instanceof AbstractContainerScreen<?>) || screen instanceof CreativeModeInventoryScreen
				|| screen instanceof MerchantScreen || screen instanceof AnvilScreen) return;
		if (screen instanceof ContainerScreen && height < 268) return; // a double chest would cover it

		EditBox box = bar(mc, width, height);
		Screens.getButtons(screen).add(box);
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
		ScreenEvents.afterRender(screen).register((current, graphics, mouseX, mouseY, delta) -> {
			if (isActive()) graphics.drawString(mc.font, result(), box.getX() + box.getWidth() + 6, box.getY() + 5, 0xFF000000 | COLOR);
		});
	}

	static EditBox bar(Minecraft mc, int width, int height) {
		EditBox box = new EditBox(mc.font, width / 2 - 85, height - 22, 170, 18, Component.literal("Search your chests"));
		box.setHint(Component.literal("Search your chests").withColor(0xFF9A9CA8));
		box.setMaxLength(48);
		box.setValue(query);
		box.setResponder(ChestSearch::setQuery);
		return box;
	}
}
