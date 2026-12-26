package com.skullcrusherk.smpost;

import it.unimi.dsi.fastutil.objects.Object2IntMap;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AnvilScreen;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A panel next to the anvil that puts the books in your inventory on a tool or armor piece, in the cheapest
 * order. It makes the same clicks a player would, and checks the anvil's price before every one.
 */
public class AutoAnvil {
	static final int COLOR = 0xFF9DB8D9;
	private static final int RESULT = 2;
	private static final int FIRST_SLOT = 3;
	private static final int ROW = 15;
	/** Which enchantment to start with when two can't go together. */
	private static final List<String> FAVORITES = List.of("sharpness", "protection", "fortune", "mending", "depth_strider", "loyalty", "density", "multishot");

	private enum Phase { IDLE, CLEARING, PLACING, CHECKING, TAKEN }

	/** Something on the list: an enchantment the books can add or raise. */
	private record Offer(int index, String id, String label, int level) { }

	private static Screen screen;
	private static AnvilMenu menu;
	private static final List<AbstractWidget> widgets = new ArrayList<>();
	private static int seen;
	private static boolean dirty;

	// What's in the inventory.
	private static List<Integer> gear = List.of();
	private static int gearSlot = -1;
	private static boolean wasInAnvil;
	private static List<Holder<Enchantment>> enchantments = List.of();
	private static List<Integer> bookSlots = List.of();
	private static List<Offer> offers = List.of();
	private static final Set<Integer> chosen = new HashSet<>();
	private static AnvilPlan.Rules rules;
	private static AnvilPlan.Node plan;
	private static List<Integer> planBooks = List.of();

	// What the player clicked, by enchantment id.
	private static final Set<String> turnedOff = new HashSet<>();
	private static final Set<String> preferred = new HashSet<>();

	private static Phase phase = Phase.IDLE;
	private static List<AnvilPlan.Node> steps = List.of();
	private static final Map<AnvilPlan.Node, Integer> places = new IdentityHashMap<>();
	private static ItemStack wantedGear = ItemStack.EMPTY;
	private static int step;
	private static int waited;

	public static boolean isRunning() {
		return phase != Phase.IDLE;
	}

	/** Called whenever a screen opens or changes size. */
	public static void attach(Screen opened) {
		if (!Config.get().autoAnvil || !(opened instanceof AnvilScreen anvil)) return;
		if (menu != anvil.getMenu()) {
			reset();
			menu = anvil.getMenu();
		}
		screen = opened;
		widgets.clear();
		dirty = true;
	}

	public static void reset() {
		screen = null;
		menu = null;
		widgets.clear();
		seen = 0;
		gearSlot = -1;
		wasInAnvil = false;
		turnedOff.clear();
		preferred.clear();
		finish();
	}

	private static void finish() {
		phase = Phase.IDLE;
		steps = List.of();
		places.clear();
		wantedGear = ItemStack.EMPTY;
		dirty = true;
	}

	private static void stop(Minecraft mc, String why) {
		finish();
		SMPost.say(mc, why);
		if (!mc.isWindowActive()) GLFW.glfwRequestWindowAttention(mc.getWindow().handle());
	}

	public static void tick(Minecraft mc) {
		if (menu == null) return;
		if (mc.player.containerMenu != menu) {
			if (isRunning()) stop(mc, "Combining stopped: the anvil broke or was closed. Open another one to finish.");
			reset();
			return;
		}
		if (isRunning()) {
			if (!SMPost.onHold(mc)) run(mc);
		} else {
			int now = mc.player.experienceLevel;
			for (int slot = 0; slot < menu.slots.size(); slot++) {
				if (slot != RESULT) now = now * 31 + ItemStack.hashItemAndComponents(menu.getSlot(slot).getItem());
			}
			if (now != seen || dirty) {
				seen = now;
				scan(mc);
				dirty = true;
			}
		}
		if (dirty) {
			dirty = false;
			rebuild(mc);
		}
	}

	// Reading the inventory

	private static ItemStack at(int slot) {
		return menu.getSlot(slot).getItem();
	}

	private static ItemEnchantments enchantmentsOn(ItemStack stack) {
		return stack.getOrDefault(stack.is(Items.ENCHANTED_BOOK) ? DataComponents.STORED_ENCHANTMENTS : DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY);
	}

	private static boolean usableBook(ItemStack stack) {
		if (!stack.is(Items.ENCHANTED_BOOK) || enchantmentsOn(stack).isEmpty()) return false;
		return enchantmentsOn(stack).keySet().stream().noneMatch(enchantment -> enchantment.is(EnchantmentTags.CURSE));
	}

	private static void scan(Minecraft mc) {
		List<Integer> books = new ArrayList<>();
		for (int slot = 0; slot < menu.slots.size(); slot++) {
			if (slot != RESULT && usableBook(at(slot))) books.add(slot);
		}
		List<Integer> found = new ArrayList<>();
		for (int slot = 0; slot < menu.slots.size(); slot++) {
			ItemStack stack = at(slot);
			if (slot == RESULT || stack.isEmpty() || stack.getMaxStackSize() > 1 || stack.is(Items.ENCHANTED_BOOK)) continue;
			if (improvable(stack, books)) found.add(slot);
		}
		gear = found;

		int before = gearSlot;
		int held = FIRST_SLOT + 27 + mc.player.getInventory().getSelectedSlot();
		// Putting something in the anvil picks it, but the player can still pick another one after that.
		boolean inAnvil = gear.contains(0);
		if (inAnvil && !wasInAnvil) gearSlot = 0;
		else if (!gear.contains(gearSlot)) gearSlot = gear.contains(held) ? held : gear.isEmpty() ? -1 : gear.getFirst();
		wasInAnvil = inAnvil;
		if (gearSlot != before) {
			turnedOff.clear();
			preferred.clear();
		}
		makePlan(books);
	}

	private static boolean improvable(ItemStack stack, List<Integer> books) {
		ItemEnchantments has = enchantmentsOn(stack);
		for (int slot : books) {
			for (Object2IntMap.Entry<Holder<Enchantment>> entry : enchantmentsOn(at(slot)).entrySet()) {
				Holder<Enchantment> enchantment = entry.getKey();
				if (!enchantment.value().canEnchant(stack)) continue;
				int level = has.getLevel(enchantment);
				if (entry.getIntValue() < level || level >= enchantment.value().getMaxLevel()) continue;
				if (has.keySet().stream().allMatch(other -> other.equals(enchantment) || Enchantment.areCompatible(other, enchantment))) return true;
			}
		}
		return false;
	}

	private static AnvilPlan.Piece piece(ItemStack stack) {
		int[] levels = new int[enchantments.size()];
		for (int i = 0; i < levels.length; i++) levels[i] = enchantmentsOn(stack).getLevel(enchantments.get(i));
		return new AnvilPlan.Piece(levels, stack.getOrDefault(DataComponents.REPAIR_COST, 0));
	}

	private static void makePlan(List<Integer> allBooks) {
		plan = null;
		offers = List.of();
		chosen.clear();
		if (gearSlot < 0) return;
		ItemStack item = at(gearSlot);

		// Only the books with something for this item.
		bookSlots = allBooks.stream().filter(slot -> enchantmentsOn(at(slot)).keySet().stream().anyMatch(e -> e.value().canEnchant(item))).toList();
		Set<Holder<Enchantment>> all = new HashSet<>(enchantmentsOn(item).keySet());
		for (int slot : bookSlots) all.addAll(enchantmentsOn(at(slot)).keySet());
		enchantments = all.stream().sorted(Comparator.comparing(e -> e.value().description().getString())).toList();

		int count = enchantments.size();
		rules = new AnvilPlan.Rules(new int[count], new int[count], new boolean[count], new boolean[count][count]);
		for (int i = 0; i < count; i++) {
			Holder<Enchantment> enchantment = enchantments.get(i);
			rules.max()[i] = enchantment.value().getMaxLevel();
			rules.cost()[i] = Math.max(1, enchantment.value().getAnvilCost() / 2);
			rules.fits()[i] = enchantment.value().canEnchant(item);
			for (int j = 0; j < count; j++) rules.clash()[i][j] = i != j && !Enchantment.areCompatible(enchantment, enchantments.get(j));
		}

		AnvilPlan.Piece base = piece(item);
		List<AnvilPlan.Piece> books = bookSlots.stream().map(slot -> piece(at(slot))).toList();
		List<Offer> list = new ArrayList<>();
		for (int i = 0; i < count; i++) {
			if (!rules.fits()[i]) continue;
			boolean blocked = false;
			for (int j = 0; j < count; j++) blocked |= base.levels()[j] > 0 && rules.clash()[i][j];
			int level = AnvilPlan.reachable(rules, base, books, i);
			if (blocked || level <= base.levels()[i]) continue;
			list.add(new Offer(i, enchantments.get(i).getRegisteredName(), Enchantment.getFullname(enchantments.get(i), level).getString(), level));
		}
		offers = list;

		List<Offer> order = list.stream().filter(offer -> !turnedOff.contains(offer.id)).sorted(Comparator.comparingInt(AutoAnvil::priority)).toList();
		for (Offer offer : order) {
			if (clashWith(offer) != null) continue;
			chosen.add(offer.index);
			// Leave off whatever would need too many books at once.
			if (pickBooks(base, books).size() > AnvilPlan.MAX_BOOKS) chosen.remove(offer.index);
		}
		if (chosen.isEmpty()) return;
		planBooks = pickBooks(base, books);
		plan = AnvilPlan.cheapest(rules, base, planBooks.stream().map(books::get).toList(), goal(base));
	}

	private static int priority(Offer offer) {
		if (preferred.contains(offer.id)) return -1;
		int favorite = FAVORITES.indexOf(offer.id.substring(offer.id.indexOf(':') + 1));
		return favorite < 0 ? FAVORITES.size() : favorite;
	}

	/** A chosen enchantment that can't go with this one. */
	private static Offer clashWith(Offer offer) {
		for (Offer other : offers) {
			if (chosen.contains(other.index) && rules.clash()[offer.index][other.index]) return other;
		}
		return null;
	}

	private static int[] goal(AnvilPlan.Piece base) {
		int[] goal = base.levels().clone();
		for (Offer offer : offers) {
			if (chosen.contains(offer.index)) goal[offer.index] = offer.level;
		}
		return goal;
	}

	private static List<Integer> pickBooks(AnvilPlan.Piece base, List<AnvilPlan.Piece> books) {
		return AnvilPlan.pick(base, books, goal(base));
	}

	private static void toggle(Offer offer) {
		if (chosen.contains(offer.index)) {
			turnedOff.add(offer.id);
			preferred.remove(offer.id);
		} else {
			turnedOff.remove(offer.id);
			preferred.add(offer.id);
			for (Offer other : offers) {
				if (rules.clash()[offer.index][other.index]) preferred.remove(other.id);
			}
		}
		seen = 0;
		dirty = true;
	}

	// Doing it

	private static void start(Minecraft mc) {
		if (plan == null) return;
		if (!menu.getCarried().isEmpty()) {
			SMPost.say(mc, "Put down the item you're holding first.");
			return;
		}
		wantedGear = at(gearSlot).copy();
		for (int slot = 0; slot < RESULT; slot++) {
			if (!at(slot).isEmpty()) click(mc, slot, ClickType.QUICK_MOVE);
		}
		waited = 0;
		phase = Phase.CLEARING;
		dirty = true;
	}

	private static void run(Minecraft mc) {
		waited++;
		switch (phase) {
			case CLEARING -> {
				if (waited < 5) return;
				if (!at(0).isEmpty() || !at(1).isEmpty()) {
					stop(mc, "Combining stopped: make room in your inventory first.");
					return;
				}
				begin(mc);
			}
			case PLACING -> {
				AnvilPlan.Node node = steps.get(step);
				click(mc, places.get(node.left()), ClickType.PICKUP);
				click(mc, 0, ClickType.PICKUP);
				click(mc, places.get(node.right()), ClickType.PICKUP);
				click(mc, 1, ClickType.PICKUP);
				waited = 0;
				phase = Phase.CHECKING;
			}
			case CHECKING -> {
				if (waited < 5) return;
				AnvilPlan.Node node = steps.get(step);
				if (!matches(at(RESULT), node) || menu.getCost() != node.cost()) {
					if (waited > 40) stop(mc, "Combining stopped: this anvil's price or result isn't what it should be.");
					return;
				}
				if (!mc.player.hasInfiniteMaterials() && mc.player.experienceLevel < node.cost()) {
					stop(mc, "Combining stopped: not enough levels.");
					return;
				}
				// The first piece's old spot is free now.
				int spot = places.get(node.left());
				click(mc, RESULT, ClickType.PICKUP);
				click(mc, spot, ClickType.PICKUP);
				places.put(node, spot);
				waited = 0;
				phase = Phase.TAKEN;
			}
			case TAKEN -> {
				if (waited < 5) return;
				AnvilPlan.Node node = steps.get(step);
				if (!matches(at(places.get(node)), node)) {
					if (waited > 40) stop(mc, "Combining stopped: the anvil didn't work. Is it in a claim?");
					return;
				}
				dirty = true;
				if (++step < steps.size()) {
					phase = Phase.PLACING;
					return;
				}
				mc.player.playSound(SoundEvents.PLAYER_LEVELUP, 1.0F, 1.0F);
				stop(mc, "Done! " + wantedGear.getHoverName().getString() + " finished for " + node.total() + " levels.");
			}
			default -> { }
		}
	}

	/** The inputs are empty now, so find everything again and work out the final order. */
	private static void begin(Minecraft mc) {
		List<Integer> books = new ArrayList<>();
		gearSlot = -1;
		for (int slot = FIRST_SLOT; slot < menu.slots.size(); slot++) {
			if (usableBook(at(slot))) books.add(slot);
			else if (gearSlot < 0 && ItemStack.isSameItemSameComponents(at(slot), wantedGear)) gearSlot = slot;
		}
		makePlan(books);
		if (plan == null) {
			stop(mc, "Combining stopped: the item or books moved.");
			return;
		}
		steps = plan.steps();
		places.clear();
		for (AnvilPlan.Node node : steps) {
			for (AnvilPlan.Node part : List.of(node.left(), node.right())) {
				if (part.isLeaf()) places.put(part, part.id() < 0 ? gearSlot : bookSlots.get(planBooks.get(part.id())));
			}
		}
		step = 0;
		phase = Phase.PLACING;
	}

	private static boolean matches(ItemStack stack, AnvilPlan.Node node) {
		if (stack.isEmpty()) return false;
		ItemEnchantments has = enchantmentsOn(stack);
		for (int i = 0; i < enchantments.size(); i++) {
			if (has.getLevel(enchantments.get(i)) != node.levels()[i]) return false;
		}
		return true;
	}

	private static void click(Minecraft mc, int slot, ClickType type) {
		mc.gameMode.handleInventoryMouseClick(menu.containerId, slot, 0, type, mc.player);
	}

	// The panel

	private static void rebuild(Minecraft mc) {
		if (screen == null || mc.screen != screen) return;
		List<AbstractWidget> buttons = Screens.getButtons(screen);
		buttons.removeAll(widgets);
		widgets.clear();

		int x = (screen.width + 176) / 2 + 6;
		int width = Math.min(150, screen.width - x - 4);
		if (width < 70) return;
		int inside = width - 12;
		boolean running = isRunning();

		List<FormattedCharSequence> text = new ArrayList<>();
		List<Integer> colors = new ArrayList<>();
		int total = plan == null ? 0 : plan.total();
		boolean free = mc.player.hasInfiniteMaterials();
		boolean enough = free || mc.player.experienceLevel >= total;
		if (running) {
			line(mc, text, colors, inside, "Combining " + Math.min(step + 1, Math.max(1, steps.size())) + " of " + Math.max(1, steps.size()), COLOR);
		} else if (gear.isEmpty()) {
			line(mc, text, colors, inside, "Put a tool or armor and its enchanted books in your inventory.", 0xFFA9ABB7);
		} else if (chosen.isEmpty()) {
			line(mc, text, colors, inside, "Pick an enchantment", 0xFFA9ABB7);
		} else if (plan == null) {
			line(mc, text, colors, inside, "Too expensive. Try unchecking one.", 0xFFFF7B72);
		} else {
			line(mc, text, colors, inside, "Levels needed: " + total, 0xFFFFFFFF);
			if (!free) line(mc, text, colors, inside, "You have " + mc.player.experienceLevel, enough ? 0xFF7FDB9A : 0xFFFF7B72);
		}

		boolean list = !running && !gear.isEmpty();
		int fixed = 20 + (list ? 26 : 0) + text.size() * 10 + 6 + (gear.isEmpty() && !running ? 0 : 24);
		int rows = list ? Math.min(offers.size(), Math.max(1, (screen.height - 16 - fixed) / ROW)) : 0;
		int height = fixed + rows * ROW;
		int y = Math.max(8, Math.min((screen.height - 166) / 2, screen.height - 8 - height));
		Panel panel = new Panel(x, y, width, height, text, colors);
		widgets.add(panel);

		int line = y + 20;
		if (list) {
			int shown = Math.min(gear.size(), (inside + 2) / 22);
			for (int i = 0; i < shown; i++) {
				int slot = gear.get(i);
				ItemStack stack = at(slot);
				if (slot == gearSlot) panel.outlineX = x + 6 + i * 22;
				widgets.add(new IconButton(x + 6 + i * 22, line, 20, 20, stack, stack.getHoverName().getString(), () -> {
					if (gearSlot == slot) return;
					gearSlot = slot;
					turnedOff.clear();
					preferred.clear();
					seen = 0;
					dirty = true;
				}));
			}
			panel.outlineY = line;
			line += 26;
			for (Offer offer : offers.subList(0, rows)) {
				boolean on = chosen.contains(offer.index);
				FlatButton row = new FlatButton(x + 6, line, inside, ROW - 1, offer.label, () -> toggle(offer)).check(on);
				Offer clash = on ? null : clashWith(offer);
				if (clash != null) row.hint(offer.label + " can't go with " + clash.label);
				widgets.add(row);
				line += ROW;
			}
		}
		panel.textY = line + 2;
		if (running) {
			widgets.add(new FlatButton(x + 6, y + height - 24, inside, 18, "Stop", () -> stop(mc, "Combining stopped.")));
		} else if (!gear.isEmpty()) {
			boolean busy = Brewer.isRunning() || TradeFinder.isRunning();
			widgets.add(new FlatButton(x + 6, y + height - 24, inside, 18, "Combine", () -> start(mc)).accent(COLOR).enabled(plan != null && enough && !busy));
		}
		buttons.addAll(widgets);
	}

	private static void line(Minecraft mc, List<FormattedCharSequence> text, List<Integer> colors, int width, String words, int color) {
		for (FormattedCharSequence part : mc.font.split(Component.literal(words), width)) {
			text.add(part);
			colors.add(color);
		}
	}

	/** The panel's background and text. */
	private static class Panel extends AbstractWidget {
		private final List<FormattedCharSequence> text;
		private final List<Integer> colors;
		private int textY;
		private int outlineX = -1;
		private int outlineY;

		Panel(int x, int y, int width, int height, List<FormattedCharSequence> text, List<Integer> colors) {
			super(x, y, width, height, Component.literal("Auto anvil"));
			this.text = text;
			this.colors = colors;
			active = false;
		}

		@Override
		protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
			Font font = Minecraft.getInstance().font;
			graphics.fill(getX(), getY(), getX() + width, getY() + height, 0xF81B1C21);
			graphics.fill(getX(), getY(), getX() + width, getY() + 2, COLOR);
			graphics.drawString(font, "Auto anvil", getX() + 6, getY() + 7, 0xFFFFFFFF);
			if (outlineX >= 0) graphics.fill(outlineX - 1, outlineY - 1, outlineX + 21, outlineY + 21, COLOR);
			for (int i = 0; i < text.size(); i++) graphics.drawString(font, text.get(i), getX() + 6, textY + i * 10, colors.get(i));
		}

		@Override
		protected void updateWidgetNarration(NarrationElementOutput output) {
			defaultButtonNarrationText(output);
		}
	}
}
