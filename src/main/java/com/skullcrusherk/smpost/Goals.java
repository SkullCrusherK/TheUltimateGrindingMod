package com.skullcrusherk.smpost;

import net.minecraft.client.Minecraft;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.world.item.enchantment.Enchantment;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Everything that can go on the villager checklist. A goal is a short id: "book:minecraft:mending"
 * means a librarian selling Mending at its highest level, "job:minecraft:fletcher" means a fletcher, and
 * "note:..." is something the player typed in.
 */
public class Goals {
	public record Preset(String name, List<String> goals) { }

	private static final List<String> JOBS = Stream.of("fletcher", "farmer", "cleric", "armorer", "toolsmith",
			"weaponsmith", "mason", "cartographer", "butcher", "leatherworker", "shepherd", "fisherman")
			.map(job -> "job:minecraft:" + job).toList();
	private static final List<String> MAIN_JOBS = JOBS.subList(0, 6);

	private static final List<String> BAREBONES_BOOKS = books("mending", "unbreaking", "protection", "efficiency",
			"sharpness", "fortune", "feather_falling");
	private static final List<String> MAXED_BOOKS = join(BAREBONES_BOOKS, books("looting", "sweeping_edge",
			"fire_aspect", "silk_touch", "respiration", "aqua_affinity", "depth_strider"));
	public static final List<Preset> PRESETS = List.of(
			new Preset("Barebones", join(MAIN_JOBS, BAREBONES_BOOKS)),
			new Preset("Maxed", join(MAIN_JOBS, MAXED_BOOKS)));

	/** Books villagers can sell in this world, by id. Rebuilt for each world, since servers can change it. */
	private static final Map<String, Holder<Enchantment>> BOOKS = new LinkedHashMap<>();

	private static List<String> books(String... names) {
		return Stream.of(names).map(name -> "book:minecraft:" + name).toList();
	}

	private static List<String> join(List<String> a, List<String> b) {
		return Stream.concat(a.stream(), b.stream()).toList();
	}

	public static String bookId(Holder<Enchantment> enchantment) {
		return "book:" + enchantment.getRegisteredName();
	}

	/** Every book a villager can sell, sorted by name. */
	public static Map<String, Holder<Enchantment>> books(Minecraft mc) {
		if (BOOKS.isEmpty() && mc.level != null) {
			List<Holder<Enchantment>> found = new ArrayList<>();
			mc.level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT)
					.getTagOrEmpty(EnchantmentTags.TRADEABLE).forEach(found::add);
			found.sort(Comparator.comparing(Goals::name));
			found.forEach(e -> BOOKS.put(bookId(e), e));
		}
		return BOOKS;
	}

	public static void clear() {
		BOOKS.clear();
	}

	/** All possible goals, for editing the list. Curses are left out. */
	public static List<String> all(Minecraft mc) {
		List<String> all = new ArrayList<>(JOBS);
		books(mc).forEach((id, enchantment) -> {
			if (!enchantment.is(EnchantmentTags.CURSE)) all.add(id);
		});
		return all;
	}

	/** A preset without books this server's villagers don't sell. */
	public static List<String> goalsOf(Minecraft mc, Preset preset) {
		return preset.goals().stream().filter(id -> id.startsWith("job:") || books(mc).containsKey(id)).toList();
	}

	/** Jobs first, then books, then the player's own entries. */
	public static List<String> sorted(List<String> goals) {
		return goals.stream().sorted(Comparator.comparing(goal -> goal.startsWith("job:") ? 0 : goal.startsWith("book:") ? 1 : 2)).toList();
	}

	public static boolean isNote(String goal) {
		return goal.startsWith("note:");
	}

	/** Books on the checklist we don't have yet, by goal id. */
	public static Map<String, Holder<Enchantment>> neededBooks(Minecraft mc) {
		Map<String, Holder<Enchantment>> needed = new LinkedHashMap<>();
		for (String goal : Checklists.get(mc).goals) {
			Holder<Enchantment> book = books(mc).get(goal);
			if (book != null && !Checklists.has(mc, goal)) needed.put(goal, book);
		}
		return needed;
	}

	public static String label(Minecraft mc, String goal) {
		if (isNote(goal)) return goal.substring(5);
		Holder<Enchantment> enchantment = books(mc).get(goal);
		if (enchantment != null) {
			return Enchantment.getFullname(enchantment, enchantment.value().getMaxLevel()).getString();
		}
		String name = goal.substring(goal.lastIndexOf(':') + 1).replace('_', ' ');
		return Character.toUpperCase(name.charAt(0)) + name.substring(1);
	}

	public static String name(Holder<Enchantment> enchantment) {
		return enchantment.value().description().getString();
	}
}
