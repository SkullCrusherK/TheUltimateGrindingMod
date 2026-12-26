package com.skullcrusherk.smpost;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Finds the cheapest order to combine an item with its books. It tries every order, using the anvil's own
 * rules for cost. Enchantments are just numbers here, so this can be checked without the game.
 */
public class AnvilPlan {
	/** The anvil refuses anything that costs this much. */
	public static final int TOO_EXPENSIVE = 40;
	/** Every order gets tried, so more books than this would take too long. */
	public static final int MAX_BOOKS = 10;

	/** For each enchantment: its highest level, what each level costs from a book, whether the item takes it, and which others it can't go with. */
	public record Rules(int[] max, int[] cost, boolean[] fits, boolean[][] clash) {
		int count() {
			return max.length;
		}
	}

	/** An item or book, with its enchantment levels and the penalty from earlier anvil uses. */
	public record Piece(int[] levels, int work) { }

	/** A piece, or two combined. The id is the book's number, or -1 for the item. */
	public record Node(int[] levels, int work, int cost, int total, int id, Node left, Node right) {
		boolean isLeaf() {
			return left == null;
		}

		/** Every use of the anvil, in order. */
		public List<Node> steps() {
			List<Node> steps = new ArrayList<>();
			collect(steps);
			return steps;
		}

		private void collect(List<Node> steps) {
			if (isLeaf()) return;
			left.collect(steps);
			right.collect(steps);
			steps.add(this);
		}
	}

	/** What the anvil makes from two pieces. Null if it refuses. */
	static Node combine(Rules rules, Node left, Node right, boolean ontoItem) {
		int cost = left.work + right.work;
		int[] levels = left.levels.clone();
		boolean added = false;
		for (int e = 0; e < levels.length; e++) {
			int level = right.levels[e];
			if (level == 0) continue;
			boolean allowed = !ontoItem || rules.fits[e];
			for (int other = 0; other < levels.length; other++) {
				if (levels[other] > 0 && other != e && rules.clash[e][other]) {
					allowed = false;
					cost++;
				}
			}
			if (!allowed) continue;
			added = true;
			levels[e] = Math.min(rules.max[e], levels[e] == level ? level + 1 : Math.max(levels[e], level));
			cost += rules.cost[e] * levels[e];
		}
		if (!added || cost >= TOO_EXPENSIVE) return null;
		return new Node(levels, Math.max(left.work, right.work) * 2 + 1, cost, left.total + right.total + cost, -2, left, right);
	}

	/**
	 * The fewest total levels to get every enchantment up to its goal, using all these books. Nothing may end up
	 * higher than its level in "most". Null if there's no way.
	 */
	public static Node cheapest(Rules rules, Piece item, List<Piece> books, int[] goal, int[] most) {
		int n = books.size();
		if (n == 0 || n > MAX_BOOKS) return null;
		int all = (1 << n) - 1;
		List<List<Node>> merged = new ArrayList<>();
		List<List<Node>> onItem = new ArrayList<>();
		for (int set = 0; set <= all; set++) {
			List<Node> choices = new ArrayList<>();
			if (Integer.bitCount(set) == 1) {
				int id = Integer.numberOfTrailingZeros(set);
				choices.add(new Node(books.get(id).levels, books.get(id).work, 0, 0, id, null, null));
			}
			for (int part = (set - 1) & set; part > 0; part = (part - 1) & set) {
				for (Node left : merged.get(part)) {
					for (Node right : merged.get(set ^ part)) keep(choices, combine(rules, left, right, false));
				}
			}
			merged.add(choices);

			List<Node> items = new ArrayList<>();
			if (set == 0) items.add(new Node(item.levels, item.work, 0, 0, -1, null, null));
			for (int part = set; part > 0; part = (part - 1) & set) {
				for (Node left : onItem.get(set ^ part)) {
					for (Node right : merged.get(part)) {
						Node node = combine(rules, left, right, true);
						if (node != null && within(node, most)) keep(items, node);
					}
				}
			}
			onItem.add(items);
		}

		Node best = null;
		for (Node node : onItem.get(all)) {
			boolean reached = true;
			for (int e = 0; e < goal.length; e++) reached &= node.levels[e] >= goal[e];
			if (reached && (best == null || node.total < best.total || node.total == best.total && node.work < best.work)) best = node;
		}
		return best;
	}

	/** Only checked on the item: a book can go higher if that enchantment gets refused by the item anyway. */
	private static boolean within(Node node, int[] most) {
		for (int e = 0; e < most.length; e++) {
			if (node.levels[e] > most[e]) return false;
		}
		return true;
	}

	/** Add a choice unless another one gives the same enchantments for no more levels and no more penalty. */
	private static void keep(List<Node> choices, Node node) {
		if (node == null) return;
		for (Node other : choices) {
			if (other.total <= node.total && other.work <= node.work && Arrays.equals(other.levels, node.levels)) return;
		}
		choices.removeIf(other -> node.total <= other.total && node.work <= other.work && Arrays.equals(other.levels, node.levels));
		choices.add(node);
	}

	/** The highest level these books can get the item to. It stays the same if they can't help. */
	public static int reachable(Rules rules, Piece item, List<Piece> books, int e) {
		for (int level = rules.max[e]; level > item.levels[e]; level--) {
			if (onto(item, books, e, level, new HashSet<>(), Set.of())) return level;
		}
		return item.levels[e];
	}

	/** The highest level any one of these pieces has, so nothing has to be combined to get it. */
	public static int highest(Piece item, List<Piece> books, int e) {
		return Math.max(item.levels[e], books.stream().mapToInt(book -> book.levels[e]).max().orElse(0));
	}

	/** The chance an anvil breaks within this many uses. It gets damaged 12% of the time, and breaks after a few of those. */
	public static double breakChance(int damageLeft, int uses) {
		double safe = 0;
		double exactly = Math.pow(0.88, uses);
		for (int damage = 0; damage < damageLeft && damage <= uses; damage++) {
			safe += exactly;
			exactly *= (uses - damage) / (damage + 1.0) * 0.12 / 0.88;
		}
		return 1 - safe;
	}

	/** Pick the books that get each enchantment to its goal, without using any that aren't needed. */
	public static List<Integer> pick(Piece item, List<Piece> books, int[] goal) {
		Set<Integer> picked = new HashSet<>();
		for (int e = 0; e < goal.length; e++) {
			if (goal[e] <= item.levels[e]) continue;
			Set<Integer> used = new HashSet<>();
			onto(item, books, e, goal[e], used, picked);
			picked.addAll(used);
		}
		return picked.stream().sorted().toList();
	}

	private static boolean onto(Piece item, List<Piece> books, int e, int level, Set<Integer> used, Set<Integer> prefer) {
		if (item.levels[e] >= level) return true;
		int book = find(books, e, level, used, prefer);
		if (book >= 0) return used.add(book);
		if (level <= 1) return false;
		Set<Integer> attempt = new HashSet<>(used);
		if (onto(item, books, e, level - 1, attempt, prefer) && make(books, e, level - 1, attempt, prefer)) {
			used.addAll(attempt);
			return true;
		}
		return false;
	}

	private static boolean make(List<Piece> books, int e, int level, Set<Integer> used, Set<Integer> prefer) {
		int book = find(books, e, level, used, prefer);
		if (book >= 0) return used.add(book);
		return level > 1 && make(books, e, level - 1, used, prefer) && make(books, e, level - 1, used, prefer);
	}

	/** An unused book with this exact level: one that's being used anyway, or else the one with the least else on it. */
	private static int find(List<Piece> books, int e, int level, Set<Integer> used, Set<Integer> prefer) {
		int best = -1;
		int bestScore = Integer.MAX_VALUE;
		for (int i = 0; i < books.size(); i++) {
			if (used.contains(i) || books.get(i).levels[e] != level) continue;
			int score = prefer.contains(i) ? -1 : books.get(i).work * 100 + (int) Arrays.stream(books.get(i).levels).filter(l -> l > 0).count();
			if (score < bestScore) {
				bestScore = score;
				best = i;
			}
		}
		return best;
	}
}
