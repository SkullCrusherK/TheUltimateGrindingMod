package com.skullcrusherk.smpost;

import it.unimi.dsi.fastutil.objects.Object2IntMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.game.ClientboundMerchantOffersPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Gets a librarian to offer a chosen book by repeating what a player would do: check the trades,
 * break the lectern, wait for the villager to lose its job, put the lectern back, check again.
 * The server rolls the trades, so this can't set one directly; it just does the clicking.
 */
public class TradeFinder {
	private enum Step { IDLE, CHECK, WAIT_OFFERS, BREAK, WAIT_JOBLESS, PLACE, WAIT_JOB }

	private static final double REACH = 4.5;
	private static final double VILLAGER_REACH = 3.5;

	private static Step step = Step.IDLE;
	private static int ticks;
	private static int tries;
	private static int rolls;
	private static int openContainerId = -1;
	private static float startHealth;

	private static Villager villager;
	private static BlockPos lectern;
	private static String wantedId;
	private static String wantedName;
	private static int wantedLevel;
	private static int wantedPrice;

	public static boolean isRunning() {
		return step != Step.IDLE;
	}

	/** True while we mine the lectern, so vanilla doesn't cancel it for the mouse not being held. */
	public static boolean isBreaking() {
		return step == Step.BREAK;
	}

	public static String status() {
		return "Finding " + wantedName + " | rolls: " + rolls;
	}

	public static void start(Minecraft mc, Villager target, Holder<Enchantment> enchantment, int level, int maxPrice, String name) {
		villager = target;
		wantedId = enchantment.getRegisteredName();
		wantedLevel = level;
		wantedPrice = maxPrice;
		wantedName = name;
		lectern = findLectern(mc);
		if (lectern == null) {
			SMPost.say(mc, "No lectern in reach. Stand where you can reach both it and the librarian.");
			return;
		}
		rolls = 0;
		tries = 0;
		startHealth = mc.player.getHealth();
		RestockTracker.forget(villager.getUUID());
		Checklists.forget(mc, villager);
		SMPost.say(mc, "Looking for " + wantedName + ". Stay still; press the trade key again to stop.");
		go(Step.CHECK);
	}

	public static void stop(Minecraft mc, String why) {
		boolean breaking = isBreaking();
		reset();
		if (breaking && mc.gameMode != null) mc.gameMode.stopDestroyBlock();
		SMPost.say(mc, why);
	}

	public static void reset() {
		step = Step.IDLE;
		villager = null;
		openContainerId = -1;
	}

	private static void go(Step next) {
		step = next;
		ticks = 0;
	}

	public static void tick(Minecraft mc) {
		if (step == Step.IDLE) return;
		LocalPlayer player = mc.player;
		ticks++;

		if (villager.isRemoved() || !villager.isAlive()) {
			stop(mc, "Lost sight of the villager.");
			return;
		}
		if (player.getHealth() < startHealth) {
			stop(mc, "You took damage, so I stopped.");
			return;
		}
		startHealth = player.getHealth();
		if (distance(player, Vec3.atCenterOf(lectern)) > REACH || distance(player, villager.getEyePosition()) > VILLAGER_REACH) {
			stop(mc, "Too far from the lectern or villager.");
			return;
		}

		switch (step) {
			case CHECK -> {
				look(player, villager.getEyePosition());
				if (ticks < 4) return;
				go(Step.WAIT_OFFERS);
				mc.gameMode.interact(player, villager, InteractionHand.MAIN_HAND);
			}
			case WAIT_OFFERS -> {
				if (ticks > 40) {
					if (++tries >= 5) stop(mc, "The villager won't open its trades. Is it asleep, or busy with someone?");
					else go(Step.CHECK);
				}
			}
			case BREAK -> breakLectern(mc, player);
			case WAIT_JOBLESS -> {
				if (hasJob(VillagerProfession.NONE)) {
					tries = 0;
					go(Step.PLACE);
				} else if (ticks > 600) {
					stop(mc, "The villager kept its job. Is another lectern nearby, or has it been traded with?");
				}
			}
			case PLACE -> placeLectern(mc, player);
			case WAIT_JOB -> {
				if (hasJob(VillagerProfession.LIBRARIAN)) {
					tries = 0;
					go(Step.CHECK);
				} else if (ticks > 1200) {
					stop(mc, "The villager didn't take the lectern. Check that it's daytime and it can reach it.");
				}
			}
			default -> { }
		}
	}

	private static void breakLectern(Minecraft mc, LocalPlayer player) {
		if (!mc.level.getBlockState(lectern).is(Blocks.LECTERN)) {
			go(Step.WAIT_JOBLESS);
			return;
		}
		look(player, Vec3.atCenterOf(lectern));
		if (ticks == 1) {
			int axe = findInHotbar(player, true);
			if (axe >= 0) player.getInventory().setSelectedSlot(axe);
		}
		if (ticks < 3) return;
		if (ticks > 200) {
			stop(mc, "Couldn't break the lectern. Is it in a claim?");
			return;
		}
		ItemStack tool = player.getMainHandItem();
		if (tool.isDamageableItem() && tool.getMaxDamage() - tool.getDamageValue() < 10) {
			stop(mc, "Your tool is about to break, so I stopped.");
			return;
		}
		if (mc.gameMode.continueDestroyBlock(lectern, Direction.UP)) player.swing(InteractionHand.MAIN_HAND);
	}

	private static void placeLectern(Minecraft mc, LocalPlayer player) {
		if (mc.level.getBlockState(lectern).is(Blocks.LECTERN)) {
			// Give the server a moment to reject the placement before trusting it.
			if (ticks % 20 >= 10) go(Step.WAIT_JOB);
			return;
		}
		Vec3 spot = Vec3.atBottomCenterOf(lectern);
		look(player, spot);
		if (ticks % 20 != 3) return;
		if (++tries > 10) {
			stop(mc, "Couldn't place the lectern. Keep one in your offhand or hotbar and the spot clear.");
			return;
		}

		InteractionHand hand;
		if (player.getOffhandItem().is(Items.LECTERN)) {
			hand = InteractionHand.OFF_HAND;
		} else {
			int slot = findInHotbar(player, false);
			if (slot < 0) return; // the dropped one may still be on its way to us
			player.getInventory().setSelectedSlot(slot);
			hand = InteractionHand.MAIN_HAND;
		}
		mc.gameMode.useItemOn(player, hand, new BlockHitResult(spot, Direction.UP, lectern.below(), false));
		player.swing(hand);
	}

	/** Called when the server opens a trade screen. Returns true if we want to keep it hidden. */
	public static boolean onOpenMerchant(int containerId) {
		if (step != Step.WAIT_OFFERS) return false;
		openContainerId = containerId;
		return true;
	}

	/** Called when the server sends a villager's trades. */
	public static void onOffers(ClientboundMerchantOffersPacket packet) {
		if (openContainerId == -1 || packet.getContainerId() != openContainerId) return;
		Minecraft mc = Minecraft.getInstance();
		openContainerId = -1;
		mc.getConnection().send(new ServerboundContainerClosePacket(packet.getContainerId()));
		if (step != Step.WAIT_OFFERS) return;

		tries = 0;
		rolls++;
		for (MerchantOffer offer : packet.getOffers()) {
			if (!matches(offer)) continue;
			mc.player.playSound(SoundEvents.PLAYER_LEVELUP, 1.0F, 1.0F);
			stop(mc, "Got it! " + wantedName + " for " + offer.getCostA().getCount() + " emeralds after " + rolls
					+ " roll(s). Trade once to lock it in.");
			return;
		}
		if (packet.getVillagerXp() > 0 || packet.getVillagerLevel() > 1) {
			stop(mc, "This librarian has already been traded with, so its trades are locked.");
			return;
		}
		go(Step.BREAK);
	}

	private static boolean matches(MerchantOffer offer) {
		if (offer.getCostA().getCount() > wantedPrice) return false;
		ItemEnchantments stored = offer.getResult().getOrDefault(DataComponents.STORED_ENCHANTMENTS, ItemEnchantments.EMPTY);
		for (Object2IntMap.Entry<Holder<Enchantment>> entry : stored.entrySet()) {
			if (entry.getKey().getRegisteredName().equals(wantedId) && entry.getIntValue() >= wantedLevel) return true;
		}
		return false;
	}

	private static BlockPos findLectern(Minecraft mc) {
		BlockPos center = villager.blockPosition();
		BlockPos best = null;
		double bestDistance = Double.MAX_VALUE;
		for (BlockPos pos : BlockPos.betweenClosed(center.offset(-4, -3, -4), center.offset(4, 3, 4))) {
			if (!mc.level.getBlockState(pos).is(Blocks.LECTERN)) continue;
			if (distance(mc.player, Vec3.atCenterOf(pos)) > REACH) continue;
			double d = pos.distSqr(center);
			if (d < bestDistance) {
				bestDistance = d;
				best = pos.immutable();
			}
		}
		return best;
	}

	private static int findInHotbar(LocalPlayer player, boolean axe) {
		Inventory inventory = player.getInventory();
		for (int slot = 0; slot < 9; slot++) {
			ItemStack stack = inventory.getItem(slot);
			if (axe ? stack.is(ItemTags.AXES) : stack.is(Items.LECTERN)) return slot;
		}
		return -1;
	}

	private static boolean hasJob(net.minecraft.resources.ResourceKey<VillagerProfession> job) {
		return villager.getVillagerData().profession().is(job);
	}

	private static double distance(LocalPlayer player, Vec3 target) {
		return player.getEyePosition().distanceTo(target);
	}

	private static void look(LocalPlayer player, Vec3 target) {
		player.lookAt(EntityAnchorArgument.Anchor.EYES, target);
	}
}
