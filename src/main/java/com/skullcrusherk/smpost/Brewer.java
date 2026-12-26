package com.skullcrusherk.smpost;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.BrewingStandMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import java.util.function.Predicate;

/**
 * Brews potions in up to 10 stands at once. It visits one stand at a time and makes the same clicks a
 * player would: bottles in, ingredient in, wait, next ingredient, potions out.
 */
public class Brewer {
	public static final int MAX_STANDS = 10;
	/** Bottles and potions don't stack, so this is about what an inventory holds. */
	public static final int MAX_POTIONS = 30;

	private static final int BREW_TICKS = 400;
	private static final int VISIT_TICKS = 20;
	private static final int FILL_TICKS = 5;
	private static final int INGREDIENT_SLOT = 3;
	private static final int FUEL_SLOT = 4;
	private static final int FIRST_PLAYER_SLOT = 5;

	private static class Stand {
		final BlockPos pos;
		boolean busy;
		/** Still waiting for some of its bottles. */
		boolean loading;
		int loaded;
		/** The next ingredient to add. */
		int step;
		/** When to look at it again. */
		long readyAt;

		Stand(BlockPos pos) {
			this.pos = pos;
		}
	}

	private enum Phase { IDLE, NEXT, FILLING, OPENING, LOOKING, CLICKING, STARTING }

	private static Phase phase = Phase.IDLE;
	private static List<Item> steps = List.of();
	private static List<Stand> stands = new ArrayList<>();
	/** Other stands in reach, for when one of ours turns out to be in use. */
	private static final Deque<BlockPos> spares = new ArrayDeque<>();
	private static Stand current;
	private static BrewingStandMenu menu;
	private static final Deque<Runnable> clicks = new ArrayDeque<>();
	/** What to do once the clicks are done. */
	private static Runnable after;

	private static String name = "";
	private static int batches;
	private static int started;
	private static int finished;
	private static long now;
	private static long endsAt;
	private static int waited;
	private static int openTries;

	/** Potions that stayed in the stands because the inventory was full. */
	private static int leftBehind;
	/** Set when bottles couldn't be filled for every batch. */
	private static boolean cutShort;
	private static int fillTo;
	private static int emptyVisits;
	/** The hotbar slot to go back to after filling bottles, and the slot its item was swapped into. */
	private static int homeSlot = -1;
	private static int swappedWith = -1;

	public static boolean isRunning() {
		return phase != Phase.IDLE;
	}

	public static String status() {
		long seconds = Math.max(0, endsAt - now) / 20;
		return "Brewing " + name + ": " + finished * 3 + "/" + batches * 3 + ", " + (seconds > 0 ? "about " + clock(seconds) + " left" : "almost done");
	}

	public static String clock(long seconds) {
		return String.format("%d:%02d", seconds / 60, seconds % 60);
	}

	/** Brewing stands we can click from here, nearest first. Ones behind a wall don't count. */
	public static List<BlockPos> standsInReach(Minecraft mc) {
		List<BlockPos> found = new ArrayList<>();
		BlockPos center = mc.player.blockPosition();
		for (BlockPos pos : BlockPos.betweenClosed(center.offset(-5, -4, -5), center.offset(5, 6, 5))) {
			if (mc.level.getBlockState(pos).is(Blocks.BREWING_STAND) && Reach.stand(mc, pos) != null) found.add(pos.immutable());
		}
		found.sort(Comparator.comparingDouble(pos -> pos.distToCenterSqr(mc.player.position())));
		return found;
	}

	/** About how long a run takes, in seconds. */
	public static long seconds(int stepCount, int batchCount, int standCount) {
		if (standCount == 0) return 0;
		int used = Math.min(batchCount, standCount);
		int rounds = (batchCount + used - 1) / used;
		// Each stand needs a visit per step. With a lot of stands, they overlap with the brewing time.
		return ((long) rounds * stepCount * (BREW_TICKS + VISIT_TICKS) + (long) used * VISIT_TICKS + rounds * 20L) / 20;
	}

	public static boolean isWater(ItemStack stack) {
		return stack.is(Items.POTION) && stack.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY).is(Potions.WATER);
	}

	private static boolean isGlass(ItemStack stack) {
		return stack.is(Items.GLASS_BOTTLE);
	}

	public static int count(Inventory inventory, Predicate<ItemStack> wanted) {
		int total = 0;
		for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) {
			ItemStack stack = inventory.getItem(slot);
			if (wanted.test(stack)) total += stack.getCount();
		}
		return total;
	}

	public static int freeSlots(Inventory inventory) {
		int free = 0;
		for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) {
			if (inventory.getItem(slot).isEmpty()) free++;
		}
		return free;
	}

	public static void start(Minecraft mc, String potionName, List<Item> ingredients, int batchCount, int standCount) {
		if (TradeFinder.isRunning()) {
			SMPost.say(mc, "Stop the reroller first.");
			return;
		}
		List<BlockPos> found = standsInReach(mc);
		if (found.isEmpty()) {
			SMPost.say(mc, "No brewing stands in reach.");
			return;
		}
		name = potionName;
		steps = List.copyOf(ingredients);
		batches = batchCount;
		int using = Math.min(found.size(), Math.min(standCount, batchCount));
		stands = new ArrayList<>(found.subList(0, using).stream().map(Stand::new).toList());
		spares.clear();
		spares.addAll(found.subList(using, found.size()));
		started = 0;
		finished = 0;
		now = 0;
		openTries = 0;
		leftBehind = 0;
		cutShort = false;
		emptyVisits = 0;
		int toFill = Math.max(0, batches * 3 - count(mc.player.getInventory(), Brewer::isWater));
		endsAt = seconds(steps.size(), batches, stands.size()) * 20 + (long) toFill * FILL_TICKS;
		phase = Phase.NEXT;
		SMPost.say(mc, "Brewing " + batches * 3 + " " + name + ". Don't move around! Press " + SMPost.pickKeyName() + " to stop.");
		// Also above the hotbar, where it's hard to miss.
		mc.player.displayClientMessage(Component.literal("Don't move around while it brews!").withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD), true);
	}

	public static void stop(Minecraft mc, String why) {
		close(mc);
		putBack(mc);
		reset();
		SMPost.say(mc, why);
		if (!mc.isWindowActive()) GLFW.glfwRequestWindowAttention(mc.getWindow().handle());
	}

	public static void reset() {
		phase = Phase.IDLE;
		stands = new ArrayList<>();
		spares.clear();
		current = null;
		menu = null;
		clicks.clear();
		after = null;
		homeSlot = -1;
		swappedWith = -1;
	}

	public static void tick(Minecraft mc) {
		if (phase == Phase.IDLE) return;
		if (mc.isPaused()) return;
		// The stands keep brewing while we wait.
		now++;
		if (SMPost.onHold(mc)) return;
		LocalPlayer player = mc.player;
		boolean any = false;
		for (Stand stand : stands) {
			if (Reach.stand(mc, stand.pos) != null) {
				any = true;
			} else if (stand.busy) {
				any = false;
				break;
			}
		}
		if (!any) {
			boolean brewing = stands.stream().anyMatch(stand -> stand.busy);
			stop(mc, "Brewing stopped: no brewing stands in reach." + (brewing ? " Anything still brewing is in the stands." : ""));
			return;
		}

		switch (phase) {
			case NEXT -> next(mc, player);
			case FILLING -> fill(mc, player);
			case OPENING -> {
				if (++waited > 40) {
					if (++openTries >= 4) {
						stop(mc, "A brewing stand won't open. Is it in a claim?");
						return;
					}
					phase = Phase.NEXT;
				}
			}
			case LOOKING -> {
				// The contents come right after the window, then the fuel and progress.
				if (menu.getStateId() == 0 && ++waited < 40) return;
				if (++waited >= 3) look(mc);
			}
			case CLICKING -> {
				if (player.containerMenu != menu) {
					stop(mc, "Brewing stopped: the stand was closed.");
				} else if (!clicks.isEmpty()) {
					clicks.poll().run();
				} else {
					after.run();
				}
			}
			case STARTING -> {
				if (menu.getBrewingTicks() > 0) {
					current.readyAt = now + menu.getBrewingTicks() + 5;
					current.step++;
					leave(mc);
				} else if (++waited > 30) {
					stop(mc, "A stand didn't start brewing. Check that it has blaze powder.");
				}
			}
			default -> { }
		}
	}

	/** Pick the stand that needs us next, and open it. */
	private static void next(Minecraft mc, LocalPlayer player) {
		// Don't pull a window away from the player.
		if (mc.screen instanceof AbstractContainerScreen<?> || player.containerMenu != player.inventoryMenu || player.isShiftKeyDown()) return;

		Stand best = null;
		for (Stand stand : stands) {
			if (stand.loading) {
				// Finish filling one before looking after the others.
				best = stand;
				break;
			}
			if (!stand.busy && (started >= batches || Reach.stand(mc, stand.pos) == null)) continue;
			if (stand.readyAt <= now && (best == null || stand.readyAt < best.readyAt)) best = stand;
		}
		if (best == null) return;
		if (!mc.level.getBlockState(best.pos).is(Blocks.BREWING_STAND)) {
			stop(mc, "Brewing stopped: a stand is gone.");
			return;
		}
		current = best;
		if ((!best.busy || best.loading) && !bottlesReady(mc, player)) return;
		open(mc, player);
	}

	private static void open(Minecraft mc, LocalPlayer player) {
		BlockHitResult hit = Reach.stand(mc, current.pos);
		if (hit == null) {
			phase = Phase.NEXT;
			return;
		}
		waited = 0;
		phase = Phase.OPENING;
		player.lookAt(EntityAnchorArgument.Anchor.EYES, hit.getLocation());
		mc.gameMode.useItemOn(player, InteractionHand.MAIN_HAND, hit);
	}

	/** Make sure there's water for the current stand. False if bottles need filling first, or we had to stop. */
	private static boolean bottlesReady(Minecraft mc, LocalPlayer player) {
		int want = 3 - current.loaded;
		int water = count(player.getInventory(), Brewer::isWater);
		if (water >= want) return true;
		if (count(player.getInventory(), Brewer::isGlass) == 0) {
			if (water > 0 && water + current.loaded >= 3) return true;
			stop(mc, "Ran out of bottles.");
			return false;
		}
		if (bottleSlot(player.getInventory()) >= 0) {
			fillTo = want;
			waited = 0;
			phase = Phase.FILLING;
			return false;
		}
		if (water > 0) return true;
		// No room for even one filled bottle.
		if (current.loading || stands.stream().noneMatch(stand -> stand.busy)) {
			stop(mc, "Brewing stopped: no room to fill bottles. Empty a slot first.");
		} else {
			// Finish what's already brewing.
			batches = started;
			cutShort = true;
		}
		return false;
	}

	/** Fill one bottle at a time, until this stand has enough or the inventory has no room for another. */
	private static void fill(Minecraft mc, LocalPlayer player) {
		if (mc.screen instanceof AbstractContainerScreen<?> || player.containerMenu != player.inventoryMenu) return;
		if (++waited % FILL_TICKS != 0) return;
		Inventory inventory = player.getInventory();
		if (count(inventory, Brewer::isWater) >= fillTo || bottleSlot(inventory) < 0) {
			putBack(mc);
			open(mc, player);
			return;
		}
		BlockHitResult water = Reach.water(mc);
		if (water == null) {
			stop(mc, "No water in reach to fill bottles.");
			return;
		}
		if (!canFill(inventory, player.getMainHandItem())) holdBottle(mc, player);
		player.lookAt(EntityAnchorArgument.Anchor.EYES, water.getLocation());
		mc.gameMode.useItem(player, InteractionHand.MAIN_HAND);
		player.swing(InteractionHand.MAIN_HAND);
	}

	/** Filling the last bottle of a stack reuses its slot. Any other needs an empty one. */
	private static boolean canFill(Inventory inventory, ItemStack stack) {
		return isGlass(stack) && (stack.getCount() == 1 || freeSlots(inventory) > 0);
	}

	/** Bottles we have room to fill, hotbar first. -1 if none. */
	private static int bottleSlot(Inventory inventory) {
		for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) {
			if (canFill(inventory, inventory.getItem(slot))) return slot;
		}
		return -1;
	}

	private static void holdBottle(Minecraft mc, LocalPlayer player) {
		putBack(mc);
		Inventory inventory = player.getInventory();
		int slot = bottleSlot(inventory);
		homeSlot = inventory.getSelectedSlot();
		if (slot < Inventory.SELECTION_SIZE) {
			inventory.setSelectedSlot(slot);
		} else {
			mc.gameMode.handleInventoryMouseClick(player.inventoryMenu.containerId, slot, homeSlot, ClickType.SWAP, player);
			swappedWith = slot;
		}
	}

	/** Give the player back what they were holding. */
	private static void putBack(Minecraft mc) {
		if (homeSlot < 0 || mc.player == null) return;
		if (swappedWith >= 0 && mc.player.containerMenu == mc.player.inventoryMenu) {
			mc.gameMode.handleInventoryMouseClick(mc.player.inventoryMenu.containerId, swappedWith, homeSlot, ClickType.SWAP, mc.player);
		}
		mc.player.getInventory().setSelectedSlot(homeSlot);
		homeSlot = -1;
		swappedWith = -1;
	}

	/** Called when the server opens a brewing stand. Returns true if it's ours, so no window shows. */
	public static boolean onOpen(Minecraft mc, int containerId) {
		if (phase != Phase.OPENING) return false;
		menu = MenuType.BREWING_STAND.create(containerId, mc.player.getInventory());
		mc.player.containerMenu = menu;
		openTries = 0;
		waited = 0;
		phase = Phase.LOOKING;
		return true;
	}

	/** The stand is open: decide what it needs. */
	private static void look(Minecraft mc) {
		if (menu.getBrewingTicks() > 0) {
			current.readyAt = now + menu.getBrewingTicks() + 5;
			if (!current.busy) skip(mc);
			else leave(mc);
			return;
		}
		int bottles = 0;
		for (int slot = 0; slot < 3; slot++) {
			if (menu.getSlot(slot).hasItem()) bottles++;
		}

		if (!current.busy) {
			if (bottles > 0 || menu.getSlot(INGREDIENT_SLOT).hasItem()) {
				skip(mc);
				return;
			}
			current.busy = true;
			current.loading = true;
			current.step = 0;
			started++;
		}
		if (current.loading) {
			load(mc, bottles);
			return;
		}

		if (bottles < 3) {
			stop(mc, "Brewing stopped: potions are missing from a stand.");
			return;
		}
		if (current.step < steps.size()) {
			addIngredient(mc);
			return;
		}
		for (int slot = 0; slot < 3; slot++) {
			int from = slot;
			clicks.add(() -> click(mc, from, 0, ClickType.QUICK_MOVE));
		}
		// Dragon's breath leaves its bottle behind.
		if (menu.getSlot(INGREDIENT_SLOT).hasItem()) clicks.add(() -> click(mc, INGREDIENT_SLOT, 0, ClickType.QUICK_MOVE));
		after = () -> collected(mc);
		phase = Phase.CLICKING;
	}

	/** Put in the water bottles we have. If that's not all three, more get filled before the next visit. */
	private static void load(Minecraft mc, int bottles) {
		int adding = Math.min(3 - bottles, count(Brewer::isWater));
		if (adding == 0 && bottles < 3) {
			if (++emptyVisits >= 3) stop(mc, "The bottles won't fill. Is the water in a claim?");
			else leave(mc);
			return;
		}
		emptyVisits = 0;
		int placed = 0;
		for (int slot = 0; slot < 3 && placed < adding; slot++) {
			if (menu.getSlot(slot).hasItem()) continue;
			int target = slot;
			clicks.add(() -> click(mc, find(Brewer::isWater), 0, ClickType.PICKUP));
			clicks.add(() -> click(mc, target, 0, ClickType.PICKUP));
			placed++;
		}
		current.loaded = bottles + placed;
		if (current.loaded < 3) {
			after = () -> leave(mc);
			phase = Phase.CLICKING;
			return;
		}
		current.loading = false;
		addIngredient(mc);
	}

	/** This stand already has something in it. Leave it alone and try another one. */
	private static void skip(Minecraft mc) {
		stands.remove(current);
		leave(mc);
		while (!spares.isEmpty()) {
			BlockPos spare = spares.poll();
			if (Reach.stand(mc, spare) == null) continue;
			stands.add(new Stand(spare));
			break;
		}
		if (stands.isEmpty()) stop(mc, "Every brewing stand in reach already has something in it. Empty one first.");
		else endsAt = now + seconds(steps.size(), batches - finished, stands.size()) * 20;
	}

	private static void addIngredient(Minecraft mc) {
		Item ingredient = steps.get(current.step);
		if (count(stack -> stack.is(ingredient)) == 0) {
			clicks.clear();
			stop(mc, "Ran out of " + new ItemStack(ingredient).getHoverName().getString() + ".");
			return;
		}
		if (menu.getFuel() == 0 && !menu.getSlot(FUEL_SLOT).hasItem()) {
			if (count(stack -> stack.is(Items.BLAZE_POWDER)) == 0) {
				clicks.clear();
				stop(mc, "A stand is out of fuel. Bring some blaze powder.");
				return;
			}
			placeOne(mc, Items.BLAZE_POWDER, FUEL_SLOT);
		}
		placeOne(mc, ingredient, INGREDIENT_SLOT);
		after = () -> {
			waited = 0;
			phase = Phase.STARTING;
		};
		phase = Phase.CLICKING;
	}

	/** Pick up a stack, right-click one into the slot, and put the rest back. */
	private static void placeOne(Minecraft mc, Item item, int slot) {
		int[] from = new int[1];
		clicks.add(() -> {
			from[0] = find(stack -> stack.is(item));
			click(mc, from[0], 0, ClickType.PICKUP);
		});
		clicks.add(() -> click(mc, slot, 1, ClickType.PICKUP));
		clicks.add(() -> {
			if (!menu.getCarried().isEmpty()) click(mc, from[0], 0, ClickType.PICKUP);
		});
	}

	private static void collected(Minecraft mc) {
		int left = 0;
		for (int slot = 0; slot < 3; slot++) {
			if (menu.getSlot(slot).hasItem()) left++;
		}
		current.busy = false;
		current.loaded = 0;
		current.readyAt = now;
		finished++;
		if (left > 0) {
			// No room for these, so this stand is done. The others carry on.
			leftBehind += left;
			stands.remove(current);
		}
		leave(mc);
		if (finished < batches) {
			if (stands.isEmpty()) stop(mc, "Brewing stopped: your inventory is full. " + leftBehind + " potions are still in the stands.");
			return;
		}
		mc.player.playSound(SoundEvents.PLAYER_LEVELUP, 1.0F, 1.0F);
		stop(mc, "Done! You made " + batches * 3 + " " + name + " potions."
				+ (cutShort ? " There was no room for more." : "")
				+ (leftBehind > 0 ? " Your inventory is full, so " + leftBehind + (leftBehind == 1 ? " is" : " are") + " still in the stands." : ""));
	}

	private static void leave(Minecraft mc) {
		close(mc);
		phase = Phase.NEXT;
	}

	private static void close(Minecraft mc) {
		clicks.clear();
		if (menu == null || mc.player == null || mc.player.containerMenu != menu) return;
		mc.getConnection().send(new ServerboundContainerClosePacket(menu.containerId));
		mc.player.containerMenu = mc.player.inventoryMenu;
		menu = null;
	}

	private static void click(Minecraft mc, int slot, int button, ClickType type) {
		if (slot < 0) return;
		mc.gameMode.handleInventoryMouseClick(menu.containerId, slot, button, type, mc.player);
	}

	private static int find(Predicate<ItemStack> wanted) {
		for (int slot = FIRST_PLAYER_SLOT; slot < menu.slots.size(); slot++) {
			if (wanted.test(menu.getSlot(slot).getItem())) return slot;
		}
		return -1;
	}

	private static int count(Predicate<ItemStack> wanted) {
		int total = 0;
		for (int slot = FIRST_PLAYER_SLOT; slot < menu.slots.size(); slot++) {
			ItemStack stack = menu.getSlot(slot).getItem();
			if (wanted.test(stack)) total += stack.getCount();
		}
		return total;
	}
}
