package com.skullcrusherk.smpost;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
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
import net.minecraft.world.phys.Vec3;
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

	private static final double REACH = 4.5;
	private static final int BREW_TICKS = 400;
	private static final int VISIT_TICKS = 20;
	private static final int INGREDIENT_SLOT = 3;
	private static final int FUEL_SLOT = 4;
	private static final int FIRST_PLAYER_SLOT = 5;

	private static class Stand {
		final BlockPos pos;
		boolean busy;
		/** The next ingredient to add. */
		int step;
		/** When to look at it again. */
		long readyAt;

		Stand(BlockPos pos) {
			this.pos = pos;
		}
	}

	private enum Phase { IDLE, NEXT, OPENING, LOOKING, CLICKING, STARTING }

	private static Phase phase = Phase.IDLE;
	private static List<Item> steps = List.of();
	private static List<Stand> stands = new ArrayList<>();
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

	/** Brewing stands we can reach from here, nearest first. */
	public static List<BlockPos> standsInReach(Minecraft mc) {
		List<BlockPos> found = new ArrayList<>();
		BlockPos center = mc.player.blockPosition();
		for (BlockPos pos : BlockPos.betweenClosed(center.offset(-5, -4, -5), center.offset(5, 6, 5))) {
			if (mc.level.getBlockState(pos).is(Blocks.BREWING_STAND) && inReach(mc.player, pos)) found.add(pos.immutable());
		}
		found.sort(Comparator.comparingDouble(pos -> pos.distToCenterSqr(mc.player.position())));
		return found;
	}

	private static boolean inReach(LocalPlayer player, BlockPos pos) {
		return player.getEyePosition().distanceTo(Vec3.atCenterOf(pos)) <= REACH;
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

	public static void start(Minecraft mc, String potionName, List<Item> ingredients, int batchCount, int standCount) {
		if (TradeFinder.isRunning()) {
			SMPost.say(mc, "Stop the trade finder first.");
			return;
		}
		List<BlockPos> found = standsInReach(mc);
		if (found.isEmpty()) {
			SMPost.say(mc, "No brewing stand in reach.");
			return;
		}
		name = potionName;
		steps = List.copyOf(ingredients);
		batches = batchCount;
		stands = new ArrayList<>(found.stream().limit(Math.min(standCount, batchCount)).map(Stand::new).toList());
		started = 0;
		finished = 0;
		now = 0;
		openTries = 0;
		endsAt = seconds(steps.size(), batches, stands.size()) * 20;
		phase = Phase.NEXT;
		SMPost.say(mc, "Brewing " + batches * 3 + " " + name + ". Stay close to the stands; press " + SMPost.pickKeyName() + " to stop.");
	}

	public static void stop(Minecraft mc, String why) {
		close(mc);
		reset();
		SMPost.say(mc, why);
		if (!mc.isWindowActive()) GLFW.glfwRequestWindowAttention(mc.getWindow().handle());
	}

	public static void reset() {
		phase = Phase.IDLE;
		stands = new ArrayList<>();
		current = null;
		menu = null;
		clicks.clear();
		after = null;
	}

	public static void tick(Minecraft mc) {
		if (phase == Phase.IDLE) return;
		now++;
		LocalPlayer player = mc.player;
		for (Stand stand : stands) {
			if (!inReach(player, stand.pos)) {
				stop(mc, "You walked away, so I stopped. Anything still brewing is in the stands.");
				return;
			}
		}

		switch (phase) {
			case NEXT -> next(mc, player);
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
					stop(mc, "The brewing stand closed, so I stopped.");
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
			if (!stand.busy && started >= batches) continue;
			if (stand.readyAt <= now && (best == null || stand.readyAt < best.readyAt)) best = stand;
		}
		if (best == null) return;
		if (!mc.level.getBlockState(best.pos).is(Blocks.BREWING_STAND)) {
			stop(mc, "A brewing stand is gone, so I stopped.");
			return;
		}
		current = best;
		waited = 0;
		phase = Phase.OPENING;
		Vec3 target = Vec3.atCenterOf(best.pos);
		player.lookAt(EntityAnchorArgument.Anchor.EYES, target);
		mc.gameMode.useItemOn(player, InteractionHand.MAIN_HAND, new BlockHitResult(target, Direction.UP, best.pos, false));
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
			if (count(Brewer::isWater) < 3) {
				stop(mc, "Ran out of water bottles.");
				return;
			}
			current.busy = true;
			current.step = 0;
			started++;
			for (int slot = 0; slot < 3; slot++) {
				int target = slot;
				clicks.add(() -> click(mc, find(Brewer::isWater), 0, ClickType.PICKUP));
				clicks.add(() -> click(mc, target, 0, ClickType.PICKUP));
			}
			addIngredient(mc);
			return;
		}

		if (bottles < 3) {
			stop(mc, "Potions are missing from a stand, so I stopped.");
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

	/** Someone else's brew is in here. Leave it alone and carry on with the other stands. */
	private static void skip(Minecraft mc) {
		stands.remove(current);
		leave(mc);
		if (stands.isEmpty()) stop(mc, "The brewing stands are already in use. Empty them first.");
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
		for (int slot = 0; slot < 3; slot++) {
			if (menu.getSlot(slot).hasItem()) {
				stop(mc, "Your inventory is full. The rest of the potions are in the stands.");
				return;
			}
		}
		current.busy = false;
		current.readyAt = now;
		finished++;
		leave(mc);
		if (finished < batches) return;
		mc.player.playSound(SoundEvents.PLAYER_LEVELUP, 1.0F, 1.0F);
		stop(mc, "Done! You have " + batches * 3 + " " + name + " potions.");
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
