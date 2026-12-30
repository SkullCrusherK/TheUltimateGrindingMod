package com.skullcrusherk.smpost;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Pictures for checklists. The player can choose any item, and common farm names get one by themselves. */
public class Icons {
	/** Saved when the player removes an icon, so the automatic one doesn't come back. */
	public static final String NONE = "none";

	public record Choice(Item item, ItemStack stack, String name) { }

	/** Words that don't change what a list entry is about, so "make slime farm" is just "slime". */
	private static final Set<String> FILLER = Set.of("a", "an", "the", "my", "our", "new", "make", "build", "finish", "get", "auto",
			"automatic", "big", "small", "farm", "farms", "farming", "grinder");

	private static final Map<String, Item> BY_NAME = new HashMap<>();
	private static final Map<String, ItemStack> CACHE = new HashMap<>();
	private static List<Choice> choices;

	static {
		add(Items.SLIME_BLOCK, "slime", "slimes", "slime block");
		add(Items.HONEY_BLOCK, "honey", "honey block", "bee", "bees");
		add(Items.GUNPOWDER, "gunpowder", "gun powder", "creeper", "creepers");
		add(Items.SUGAR_CANE, "sugar cane", "sugarcane", "sugar");
		add(Items.BAMBOO, "bamboo");
		add(Items.COBWEB, "web", "webs", "cobweb", "cobwebs");
		add(Items.OAK_LOG, "wood", "tree", "trees", "log", "logs");
		add(Items.IRON_INGOT, "iron");
		add(Items.GOLD_INGOT, "gold");
		add(Items.EMERALD, "trading hall", "villager", "villagers", "villager hall", "raid");
		add(Items.EXPERIENCE_BOTTLE, "xp", "exp", "experience");
		add(Items.ENDER_PEARL, "enderman", "endermen", "ender");
		add(Items.BLAZE_ROD, "blaze", "blazes");
		add(Items.WOOL.white(), "wool", "sheep");
		add(Items.PRISMARINE_SHARD, "guardian", "guardians");
		add(Items.WITHER_SKELETON_SKULL, "wither skeleton", "wither skeletons");
		add(Items.SHULKER_SHELL, "shulker", "shulkers");
		add(Items.CHEST, "storage", "storage room", "storage system", "sorter", "item sorter");
		add(Items.COOKED_BEEF, "cow", "cows", "food");
		add(Items.FEATHER, "chicken", "chickens");
		add(Items.MAGMA_CREAM, "magma cube", "magma cubes");
	}

	private static void add(Item item, String... names) {
		for (String name : names) BY_NAME.put(name, item);
	}

	/** Every item in the game, for the icon menu. */
	public static List<Choice> choices() {
		if (choices == null) {
			choices = new ArrayList<>();
			for (Item item : BuiltInRegistries.ITEM) {
				if (item == Items.AIR) continue;
				ItemStack stack = new ItemStack(item);
				choices.add(new Choice(item, stack, stack.getHoverName().getString()));
			}
		}
		return choices;
	}

	public static String id(Item item) {
		return BuiltInRegistries.ITEM.getKey(item).toString();
	}

	/** The chosen icon, or else one that fits the name. Empty if there isn't one. */
	public static ItemStack of(String chosen, String name) {
		if (NONE.equals(chosen)) return ItemStack.EMPTY;
		if (chosen != null) return CACHE.computeIfAbsent("id:" + chosen, key -> byId(chosen));
		return CACHE.computeIfAbsent("name:" + name, key -> automatic(name));
	}

	/** The icon for an entry on the villager checklist. */
	public static ItemStack ofGoal(Checklists.World world, String goal) {
		String chosen = world.icons.get(goal);
		if (chosen != null || Goals.isNote(goal)) return of(chosen, Goals.isNote(goal) ? goal.substring(5) : goal);
		if (goal.startsWith("book:")) return of(id(Items.ENCHANTED_BOOK), goal);
		Job job = Job.byGoal(goal);
		if (job != null) return of(id(job.block.asItem()), goal);
		return of(id(goal.endsWith("fisherman") ? Items.BARREL : Items.CAULDRON), goal);
	}

	private static ItemStack byId(String id) {
		Identifier key = Identifier.tryParse(id);
		return key == null || !BuiltInRegistries.ITEM.containsKey(key) ? ItemStack.EMPTY : new ItemStack(BuiltInRegistries.ITEM.getValue(key));
	}

	private static ItemStack automatic(String text) {
		StringBuilder kept = new StringBuilder();
		for (String word : text.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}']+")) {
			if (word.isEmpty() || FILLER.contains(word)) continue;
			if (!kept.isEmpty()) kept.append(' ');
			kept.append(word);
		}
		String name = kept.toString();
		if (name.isEmpty()) return ItemStack.EMPTY;
		Item known = BY_NAME.get(name);
		if (known != null) return new ItemStack(known);
		// Anything named after an item gets that item, like "kelp farm".
		for (Choice choice : choices()) {
			String item = choice.name.toLowerCase(Locale.ROOT);
			if (item.equals(name) || (item + "s").equals(name)) return choice.stack;
		}
		return ItemStack.EMPTY;
	}
}
