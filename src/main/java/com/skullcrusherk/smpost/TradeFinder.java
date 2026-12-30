package com.skullcrusherk.smpost;

import it.unimi.dsi.fastutil.objects.Object2IntMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.game.ClientboundMerchantOffersPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Gets a new villager to offer a chosen trade by repeating what a player would do: check the trades,
 * break its job block, wait for it to lose its job, put the block back, check again.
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
	private static Job job;
	private static BlockPos station;
	private static Predicate<MerchantOffer> wanted;
	private static String wantedName;

	/** Getting every book the checklist needs, one librarian after another. */
	private static boolean everything;
	private static int got;
	private static final Set<UUID> FINISHED = new HashSet<>();
	private static final Set<BlockPos> KEPT_STATIONS = new HashSet<>();

	public static boolean isRunning() {
		return step != Step.IDLE;
	}

	/** True while we mine the job block, so vanilla doesn't cancel it for the mouse not being held. */
	public static boolean isBreaking() {
		return step == Step.BREAK && !SMPost.onHold(Minecraft.getInstance());
	}

	public static String status() {
		return "Rerolling for " + wantedName + ": " + rolls + (rolls == 1 ? " try" : " tries") + (everything ? ", got " + got : "");
	}

	/** The villager to use for a job: the one we're looking at, or else the nearest one in reach. Null if none. */
	public static Villager target(Minecraft mc, Job wantedJob) {
		if (mc.hitResult instanceof EntityHitResult hit && hit.getEntity() instanceof Villager looked && fits(looked, wantedJob)) {
			return looked;
		}
		Villager best = null;
		double bestDistance = VILLAGER_REACH;
		for (Entity entity : mc.level.entitiesForRendering()) {
			if (!(entity instanceof Villager candidate) || !fits(candidate, wantedJob)) continue;
			double d = distance(mc.player, candidate.getEyePosition());
			if (d < bestDistance && Reach.canSee(mc, candidate)) {
				bestDistance = d;
				best = candidate;
			}
		}
		return best;
	}

	private static boolean fits(Villager candidate, Job wantedJob) {
		Job fresh = Job.ofFresh(candidate);
		return fresh != null && (wantedJob == null || fresh == wantedJob);
	}

	/** The nearest new librarian we can work on for the checklist. Null if none. */
	public static Villager nextLibrarian(Minecraft mc) {
		Villager best = null;
		double bestDistance = VILLAGER_REACH;
		for (Entity entity : mc.level.entitiesForRendering()) {
			if (!(entity instanceof Villager candidate) || !fits(candidate, Job.LIBRARIAN)) continue;
			if (FINISHED.contains(candidate.getUUID()) || Checklists.isKeeper(mc, candidate)) continue;
			double d = distance(mc.player, candidate.getEyePosition());
			if (d < bestDistance && Reach.canSee(mc, candidate)) {
				bestDistance = d;
				best = candidate;
			}
		}
		return best;
	}

	/** Reroll for every book the checklist still needs. */
	public static void startChecklist(Minecraft mc) {
		if (Config.get().manualReroll) {
			ManualReroll.startChecklist(mc);
			return;
		}
		if (Brewer.isRunning()) {
			SMPost.say(mc, "Stop the brewer first.");
			return;
		}
		job = Job.LIBRARIAN;
		if (!hasSpare(mc)) return;
		everything = true;
		got = 0;
		rolls = 0;
		startHealth = mc.player.getHealth();
		SMPost.say(mc, "Rerolling! Press " + SMPost.pickKeyName() + " to stop.");
		nextVillager(mc);
	}

	/** Move on to another librarian, or finish if there's nothing left to do here. */
	private static void nextVillager(Minecraft mc) {
		int left = Goals.neededBooks(mc).size();
		if (left == 0) {
			stop(mc, "You have every book on your checklist! Trade once with each villager to keep them.");
			return;
		}
		while ((villager = nextLibrarian(mc)) != null) {
			station = findStation(mc);
			if (station != null) {
				wantedName = left + (left == 1 ? " enchant" : " enchants");
				tries = 0;
				RestockTracker.forget(villager.getUUID());
				Checklists.forget(mc, villager);
				VillagerMemory.forget(mc, villager);
				go(Step.CHECK);
				return;
			}
			FINISHED.add(villager.getUUID());
		}
		stop(mc, got == 0 ? "No new librarian with its own lectern in reach."
				: "Got " + got + (got == 1 ? " enchant, " : " enchants, ") + left + " to go. Trade once with each to keep them, then stand by your next new librarian.");
	}

	/** What to do with a librarian's trades when we're after the whole checklist. */
	private static void checkForChecklist(Minecraft mc, ClientboundMerchantOffersPacket packet) {
		for (Map.Entry<String, Holder<Enchantment>> book : Goals.neededBooks(mc).entrySet()) {
			for (MerchantOffer offer : packet.getOffers()) {
				int price = offer.getCostA().getCount();
				if (price > Config.get().maxPrice || !sellsBook(offer, book.getValue().getRegisteredName(), book.getValue().value().getMaxLevel())) continue;
				got++;
				FINISHED.add(villager.getUUID());
				KEPT_STATIONS.add(station);
				Checklists.record(mc, villager, packet.getOffers());
				VillagerMemory.record(mc, villager, packet.getOffers());
				mc.player.playSound(SoundEvents.PLAYER_LEVELUP, 1.0F, 1.0F);
				SMPost.say(mc, "Got " + Goals.label(mc, book.getKey()) + " for " + price + " emeralds.");
				nextVillager(mc);
				return;
			}
		}
		if (packet.getVillagerXp() > 0 || packet.getVillagerLevel() > 1) {
			// Its trades are locked, so there's nothing to reroll.
			FINISHED.add(villager.getUUID());
			nextVillager(mc);
			return;
		}
		go(Step.BREAK);
	}

	public static void startBook(Minecraft mc, Villager target, Holder<Enchantment> enchantment, int level, int maxPrice, String name) {
		String id = enchantment.getRegisteredName();
		start(mc, target, Job.LIBRARIAN, name, offer -> offer.getCostA().getCount() <= maxPrice && sellsBook(offer, id, level));
	}

	public static void startTrade(Minecraft mc, Villager target, Job targetJob, Job.Trade trade) {
		start(mc, target, targetJob, trade.label().toLowerCase(), trade::matches);
	}

	private static void start(Minecraft mc, Villager target, Job targetJob, String name, Predicate<MerchantOffer> match) {
		if (Config.get().manualReroll) {
			ManualReroll.start(mc, targetJob, name, match);
			return;
		}
		if (Brewer.isRunning()) {
			SMPost.say(mc, "Stop the brewer first.");
			return;
		}
		everything = false;
		villager = target;
		job = targetJob;
		wanted = match;
		wantedName = name;
		station = findStation(mc);
		if (station == null) {
			SMPost.say(mc, "No " + job.blockName() + " in reach. Stand close to both it and the villager, with no blocks in between.");
			reset();
			return;
		}
		if (!hasSpare(mc)) {
			reset();
			return;
		}
		rolls = 0;
		tries = 0;
		startHealth = mc.player.getHealth();
		RestockTracker.forget(villager.getUUID());
		Checklists.forget(mc, villager);
		VillagerMemory.forget(mc, villager);
		SMPost.say(mc, "Rerolling! Press " + SMPost.pickKeyName() + " to stop.");
		go(Step.CHECK);
	}

	public static void stop(Minecraft mc, String why) {
		boolean breaking = isBreaking();
		reset();
		if (breaking && mc.gameMode != null) mc.gameMode.stopDestroyBlock();
		SMPost.say(mc, why);
		// Flash the taskbar if the player is doing something else.
		if (!mc.isWindowActive()) GLFW.glfwRequestWindowAttention(mc.getWindow().handle());
	}

	public static void reset() {
		step = Step.IDLE;
		villager = null;
		openContainerId = -1;
		everything = false;
		FINISHED.clear();
		KEPT_STATIONS.clear();
	}

	private static void go(Step next) {
		step = next;
		ticks = 0;
	}

	public static void tick(Minecraft mc) {
		if (step == Step.IDLE) return;
		if (SMPost.onHold(mc)) {
			if (step == Step.BREAK) mc.gameMode.stopDestroyBlock();
			return;
		}
		LocalPlayer player = mc.player;
		ticks++;

		if (villager.isRemoved() || !villager.isAlive()) {
			stop(mc, "Lost sight of the villager.");
			return;
		}
		if (player.getHealth() < startHealth) {
			stop(mc, "Rerolling stopped: you took damage.");
			return;
		}
		startHealth = player.getHealth();
		if (distance(player, Vec3.atCenterOf(station)) > REACH || distance(player, villager.getEyePosition()) > VILLAGER_REACH) {
			stop(mc, "Too far from the " + job.blockName() + " or villager.");
			return;
		}

		switch (step) {
			case CHECK -> {
				look(player, villager.getEyePosition());
				if (ticks < 4) return;
				if (!Reach.canSee(mc, villager)) {
					// It may just have walked behind something.
					if (ticks > 100) stop(mc, "Rerolling stopped: a block is between you and the villager.");
					return;
				}
				go(Step.WAIT_OFFERS);
				mc.gameMode.interact(player, villager, new EntityHitResult(villager, villager.getEyePosition()), InteractionHand.MAIN_HAND);
			}
			case WAIT_OFFERS -> {
				if (ticks > 40) {
					if (++tries >= 5) stop(mc, "The villager won't open its trades. Is it asleep, or busy with someone?");
					else go(Step.CHECK);
				}
			}
			case BREAK -> breakStation(mc, player);
			case WAIT_JOBLESS -> {
				if (hasJob(VillagerProfession.NONE)) {
					tries = 0;
					go(Step.PLACE);
				} else if (ticks > 600) {
					stop(mc, "The villager kept its job. Is another " + job.blockName() + " nearby, or has it been traded with?");
				}
			}
			case PLACE -> placeStation(mc, player);
			case WAIT_JOB -> {
				if (hasJob(job.profession)) {
					tries = 0;
					go(Step.CHECK);
				} else if (ticks > 1200) {
					stop(mc, "The villager didn't take the " + job.blockName() + ". Check that it's daytime and it can reach it.");
				}
			}
			default -> { }
		}
	}

	private static void breakStation(Minecraft mc, LocalPlayer player) {
		if (!mc.level.getBlockState(station).is(job.block)) {
			go(Step.WAIT_JOBLESS);
			return;
		}
		BlockHitResult hit = Reach.block(mc, station);
		if (hit == null) {
			mc.gameMode.stopDestroyBlock();
			if (ticks > 20) stop(mc, "Rerolling stopped: a block is in front of the " + job.blockName() + ".");
			return;
		}
		look(player, hit.getLocation());
		if (ticks == 1 && !selectTool(player, mc.level.getBlockState(station))) {
			stop(mc, "Put a pickaxe in your hotbar so the " + job.blockName() + " drops when it breaks.");
			return;
		}
		if (ticks < 3) return;
		if (ticks > 200) {
			stop(mc, "Couldn't break the " + job.blockName() + ". Is it in a claim?");
			return;
		}
		ItemStack tool = player.getMainHandItem();
		if (tool.isDamageableItem() && tool.getMaxDamage() - tool.getDamageValue() < 10) {
			stop(mc, "Rerolling stopped: your tool is about to break.");
			return;
		}
		if (mc.gameMode.continueDestroyBlock(station, hit.getDirection())) player.swing(InteractionHand.MAIN_HAND);
	}

	private static void placeStation(Minecraft mc, LocalPlayer player) {
		if (mc.level.getBlockState(station).is(job.block)) {
			// Give the server a moment to reject the placement before trusting it.
			if (ticks % 20 >= 10) go(Step.WAIT_JOB);
			return;
		}
		BlockHitResult spot = Reach.toPlace(mc, station);
		if (spot != null) look(player, spot.getLocation());
		if (ticks % 20 != 3) return;
		if (++tries > 10) {
			stop(mc, "Couldn't place the " + job.blockName() + ". Keep one in your offhand or hotbar and the spot clear.");
			return;
		}

		if (spot == null) return;

		InteractionHand hand;
		if (player.getOffhandItem().is(job.block.asItem())) {
			hand = InteractionHand.OFF_HAND;
		} else {
			int slot = stationSlot(player);
			if (slot < 0) return; // the dropped one may still be on its way to us
			player.getInventory().setSelectedSlot(slot);
			hand = InteractionHand.MAIN_HAND;
		}
		mc.gameMode.useItemOn(player, hand, spot);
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
		if (everything) {
			checkForChecklist(mc, packet);
			return;
		}
		for (MerchantOffer offer : packet.getOffers()) {
			if (!wanted.test(offer)) continue;
			mc.player.playSound(SoundEvents.PLAYER_LEVELUP, 1.0F, 1.0F);
			Checklists.record(mc, villager, packet.getOffers());
			VillagerMemory.record(mc, villager, packet.getOffers());
			stop(mc, "Got it after " + rolls + (rolls == 1 ? " try: " : " tries: ") + wantedName + (job == Job.LIBRARIAN ? " for " + offer.getCostA().getCount() + " emeralds" : "")
					+ ". Trade once to keep it.");
			return;
		}
		if (packet.getVillagerXp() > 0 || packet.getVillagerLevel() > 1) {
			stop(mc, "This villager has already been traded with, so its trades are locked.");
			return;
		}
		go(Step.BREAK);
	}

	static boolean sellsBook(MerchantOffer offer, String id, int level) {
		ItemEnchantments stored = offer.getResult().getOrDefault(DataComponents.STORED_ENCHANTMENTS, ItemEnchantments.EMPTY);
		for (Object2IntMap.Entry<Holder<Enchantment>> entry : stored.entrySet()) {
			if (entry.getKey().getRegisteredName().equals(id) && entry.getIntValue() >= level) return true;
		}
		return false;
	}

	private static BlockPos findStation(Minecraft mc) {
		BlockPos center = villager.blockPosition();
		BlockPos best = null;
		double bestDistance = Double.MAX_VALUE;
		for (BlockPos pos : BlockPos.betweenClosed(center.offset(-4, -3, -4), center.offset(4, 3, 4))) {
			if (!mc.level.getBlockState(pos).is(job.block)) continue;
			if (distance(mc.player, Vec3.atCenterOf(pos)) > REACH) continue;
			if (KEPT_STATIONS.contains(pos) || belongsToKeeper(mc, pos) || Reach.block(mc, pos) == null) continue;
			double d = pos.distSqr(center);
			if (d < bestDistance) {
				bestDistance = d;
				best = pos.immutable();
			}
		}
		return best;
	}

	/** Whether this block is closer to a villager we want to keep. Breaking it could reset that villager's trades. */
	private static boolean belongsToKeeper(Minecraft mc, BlockPos pos) {
		double ours = pos.distToCenterSqr(villager.position());
		for (Entity entity : mc.level.entitiesForRendering()) {
			if (entity instanceof Villager other && other != villager && hasJob(other, job.profession)
					&& Checklists.isKeeper(mc, other) && pos.distToCenterSqr(other.position()) < ours) return true;
		}
		return false;
	}

	/** Pick the fastest hotbar tool. False if this block needs a tool we don't have. */
	private static boolean selectTool(LocalPlayer player, BlockState state) {
		Inventory inventory = player.getInventory();
		int best = -1;
		float bestSpeed = 1.0F;
		for (int slot = 0; slot < 9; slot++) {
			ItemStack stack = inventory.getItem(slot);
			float speed = stack.getDestroySpeed(state);
			if (state.requiresCorrectToolForDrops() && !stack.isCorrectToolForDrops(state)) continue;
			if (speed > bestSpeed) {
				bestSpeed = speed;
				best = slot;
			}
		}
		if (best >= 0) inventory.setSelectedSlot(best);
		return best >= 0 || !state.requiresCorrectToolForDrops();
	}

	/** Rerolling needs one block placed and another in hand. Says so if there isn't one. */
	private static boolean hasSpare(Minecraft mc) {
		if (mc.player.getOffhandItem().is(job.block.asItem()) || stationSlot(mc.player) >= 0) return true;
		SMPost.say(mc, "You need at least 2 " + job.blockName() + "s: one placed, and a spare in your offhand or hotbar.");
		return false;
	}

	private static int stationSlot(LocalPlayer player) {
		for (int slot = 0; slot < 9; slot++) {
			if (player.getInventory().getItem(slot).is(job.block.asItem())) return slot;
		}
		return -1;
	}

	private static boolean hasJob(ResourceKey<VillagerProfession> profession) {
		return hasJob(villager, profession);
	}

	private static boolean hasJob(Villager who, ResourceKey<VillagerProfession> profession) {
		return who.getVillagerData().profession().is(profession);
	}

	private static double distance(LocalPlayer player, Vec3 target) {
		return player.getEyePosition().distanceTo(target);
	}

	private static void look(LocalPlayer player, Vec3 target) {
		player.lookAt(EntityAnchorArgument.Anchor.EYES, target);
	}
}
