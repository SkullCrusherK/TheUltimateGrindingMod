package com.skullcrusherk.smpost;

import net.minecraft.world.item.Item;

import java.util.IdentityHashMap;
import java.util.Map;

/** Dropped items the player wants drawn bigger. This only changes how they look. */
public class BigItems {
	public static final float MAX = 4.0F;
	public static final float START = 2.0F;

	/** Looked up for every dropped item, every frame, so it's kept by item instead of by name. */
	private static Map<Item, Float> sizes;

	public static float scaleOf(Item item) {
		if (!Config.get().bigItems) return 1.0F;
		if (sizes == null) {
			Map<Item, Float> read = new IdentityHashMap<>();
			for (Icons.Choice choice : Icons.choices()) {
				Float size = Config.get().itemSizes.get(Icons.id(choice.item()));
				if (size != null) read.put(choice.item(), Math.clamp(size, 1.0F, MAX));
			}
			sizes = read;
		}
		return sizes.getOrDefault(item, 1.0F);
	}

	/** Set an item's size, or take it off the list with null. */
	public static void set(String id, Float size) {
		if (size == null) Config.get().itemSizes.remove(id);
		else Config.get().itemSizes.put(id, size);
		sizes = null;
	}
}
