package com.skullcrusherk.smpost;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.network.protocol.game.ClientboundMerchantOffersPacket;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.trading.MerchantOffer;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * For servers that don't allow automatic rerolling. The player breaks and places the workstation and opens
 * the villager; this only reads the trades on screen and says whether they're the right ones.
 */
public class ManualReroll {
	private static final int GOOD = 0xFF7FDB9A;
	private static final int BAD = 0xFFFF7B72;
	private static final int NEUTRAL = 0xFFFFD24A;

	private static boolean active;
	/** Looking for anything on the checklist, instead of one trade. */
	private static boolean everything;
	private static Job job;
	private static Predicate<MerchantOffer> wanted;
	private static String wantedName = "";
	private static int rolls;
	private static final Set<UUID> FINISHED = new HashSet<>();

	/** What to show on the trade screen that's open. */
	private static int containerId = -1;
	private static String result = "";
	private static int resultColor;
	private static boolean rejected;

	/** Keeps the player from breaking the workstation right after a good trade. Counts down once the trades are closed. */
	private static final int PROTECT_TICKS = 20;
	private static int protect;

	public static void tick(Minecraft mc) {
		if (protect > 0 && mc.gui.screen() == null) protect--;
	}

	public static boolean isProtected(BlockPos pos) {
		Minecraft mc = Minecraft.getInstance();
		return protect > 0 && mc.level != null && mc.level.getBlockState(pos).is(job.block);
	}

	public static boolean isActive() {
		return active;
	}

	/** True while the open villager has the wrong trades, so they don't get saved as ones we have. */
	public static boolean isRejected() {
		return active && rejected;
	}

	public static String status() {
		return "Looking for " + wantedName + ": " + rolls + (rolls == 1 ? " try" : " tries");
	}

	static void start(Minecraft mc, Job targetJob, String name, Predicate<MerchantOffer> match) {
		begin(mc, targetJob, name);
		wanted = match;
	}

	static void startChecklist(Minecraft mc) {
		begin(mc, Job.LIBRARIAN, enchants(Goals.neededBooks(mc).size()));
		everything = true;
	}

	private static void begin(Minecraft mc, Job targetJob, String name) {
		reset();
		active = true;
		job = targetJob;
		wantedName = name;
		rolls = 0;
		SMPost.say(mc, "Looking for " + name + ". Open the villager to check its trades. Press " + SMPost.pickKeyName() + " to stop.");
	}

	public static void stop(Minecraft mc, String why) {
		active = false;
		everything = false;
		FINISHED.clear();
		SMPost.say(mc, why);
	}

	public static void reset() {
		active = false;
		everything = false;
		rejected = false;
		containerId = -1;
		protect = 0;
		result = "";
		FINISHED.clear();
	}

	/** Called when the trades arrive for a villager the player opened. */
	public static void onOffers(Minecraft mc, Villager villager, ClientboundMerchantOffersPacket packet) {
		// The game sends the trades again after leveling up. The answer hasn't changed.
		if (packet.getContainerId() == containerId) return;
		result = "";
		rejected = false;
		containerId = packet.getContainerId();
		if (!active || villager == null || !villager.getVillagerData().profession().is(job.profession)) return;

		boolean locked = packet.getVillagerXp() > 0 || packet.getVillagerLevel() > 1;
		boolean seen = FINISHED.contains(villager.getUUID());
		if (!locked) {
			if (!seen) rolls++;
			// These may be new trades, so whatever it had before is gone.
			Checklists.forget(mc, villager);
			VillagerMemory.forget(mc, villager);
		}
		for (MerchantOffer offer : packet.getOffers()) {
			String found = match(mc, offer);
			if (found == null) continue;
			found(mc, villager, packet, offer, found, seen);
			return;
		}
		if (locked) {
			show("Already traded with, so its trades won't change", NEUTRAL);
			return;
		}
		FINISHED.remove(villager.getUUID());
		rejected = true;
		show(job == Job.LIBRARIAN ? "Not this one (paying up to " + Config.get().maxPrice + ")" : "Not this one", BAD);
	}

	/** The name of what this trade gets us, or null if it isn't what we want. */
	private static String match(Minecraft mc, MerchantOffer offer) {
		if (!everything) return wanted.test(offer) ? wantedName : null;
		if (offer.getCostA().getCount() > Config.get().maxPrice) return null;
		for (Map.Entry<String, Holder<Enchantment>> book : Goals.neededBooks(mc).entrySet()) {
			if (TradeFinder.sellsBook(offer, book.getValue().getRegisteredName(), book.getValue().value().getMaxLevel())) return Goals.label(mc, book.getKey());
		}
		return null;
	}

	private static void found(Minecraft mc, Villager villager, ClientboundMerchantOffersPacket packet, MerchantOffer offer, String name, boolean seen) {
		String price = job == Job.LIBRARIAN ? " for " + offer.getCostA().getCount() + " emeralds" : "";
		Checklists.record(mc, villager, packet.getOffers());
		VillagerMemory.record(mc, villager, packet.getOffers());
		show("Got it: " + name + price + "! Trade once to keep it", GOOD);
		protect = PROTECT_TICKS;
		if (seen) return;

		mc.player.playSound(SoundEvents.PLAYER_LEVELUP, 1.0F, 1.0F);
		if (!everything) {
			stop(mc, "Got it after " + rolls + (rolls == 1 ? " try: " : " tries: ") + name + price + ". Trade once to keep it.");
			return;
		}
		FINISHED.add(villager.getUUID());
		int left = Goals.neededBooks(mc).size();
		if (left == 0) {
			stop(mc, "Got " + name + price + ". That's every book on your checklist! Trade once with each villager to keep them.");
			return;
		}
		wantedName = enchants(left);
		SMPost.say(mc, "Got " + name + price + ". " + left + " to go.");
	}

	private static String enchants(int count) {
		return count + (count == 1 ? " enchant" : " enchants");
	}

	private static void show(String text, int color) {
		result = text;
		resultColor = color;
	}

	/** The answer, right under the trade window. */
	public static void render(GuiGraphicsExtractor graphics, int width, int height) {
		if (result.isEmpty() || Minecraft.getInstance().player == null || Minecraft.getInstance().player.containerMenu.containerId != containerId) return;
		Font font = Minecraft.getInstance().font;
		int half = font.width(result) / 2 + 8;
		int y = Math.min(height - 20, height / 2 + 88);
		graphics.fill(width / 2 - half, y, width / 2 + half, y + 18, 0xF81B1C21);
		graphics.fill(width / 2 - half, y, width / 2 + half, y + 2, resultColor);
		graphics.centeredText(font, result, width / 2, y + 6, resultColor);
	}
}
