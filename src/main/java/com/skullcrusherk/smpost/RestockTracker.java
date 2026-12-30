package com.skullcrusherk.smpost;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;

/**
 * Remembers which villagers are sold out and works out when they restock.
 *
 * The server only sends trades while a trade screen is open, so between visits we listen for the
 * villager's work sound. In vanilla, a villager plays that sound and then restocks in the same
 * moment, as long as it has a restock left: two per day, with the second at least 2 minutes after
 * the first. Opening the villager always replaces the guess with the real answer.
 */
public class RestockTracker {
	public enum Stock {
		READY(0x55FF55), SOLD_OUT(0xFF5555), MAYBE(0xFFFF55);

		public final int color;

		Stock(int color) {
			this.color = color;
		}
	}

	private static class Entry {
		Stock stock = Stock.READY;
		/** Any trade used at all. A partly used villager still spends one of its restocks. */
		boolean used = false;
		int restocksToday = 0;
		long lastRestock = Long.MIN_VALUE / 2;
		long restockDay = -1;
		int unheardTicks = 0;
	}

	private static final int SECOND_RESTOCK_DELAY = 2400;
	private static final int HALF_DAY = 12000;
	/** Sounds carry 16 blocks; stay slightly under that. */
	private static final double HEARING_RANGE = 15.5;
	/** Working time missed out of earshot before a red villager turns yellow. */
	private static final int UNHEARD_LIMIT = 600;

	private static final Map<UUID, Entry> ENTRIES = new HashMap<>();

	public static void tick(Minecraft mc, Villager current) {
		if (current != null && mc.player.containerMenu instanceof MerchantMenu menu) {
			readOffers(current, menu.getOffers());
		}
		if (mc.level.getGameTime() % 20 == 0) checkEarshot(mc);
	}

	private static void readOffers(Villager villager, MerchantOffers offers) {
		if (offers == null || offers.isEmpty()) return;
		boolean soldOut = false;
		boolean used = false;
		for (MerchantOffer offer : offers) {
			if (offer.getUses() > 0) used = true;
			if (offer.isOutOfStock()) soldOut = true;
		}
		Entry entry = ENTRIES.computeIfAbsent(villager.getUUID(), id -> new Entry());
		if (soldOut && entry.stock != Stock.SOLD_OUT) entry.unheardTicks = 0;
		entry.stock = soldOut ? Stock.SOLD_OUT : Stock.READY;
		entry.used = used;
	}

	/** Called for every positioned sound the server sends. */
	public static void onSound(ClientboundSoundPacket packet) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null || mc.player == null || ENTRIES.isEmpty()) return;

		Villager worker = null;
		double best = 1.0;
		for (Entity entity : mc.level.entitiesForRendering()) {
			if (!(entity instanceof Villager villager)) continue;
			double distance = villager.distanceToSqr(packet.getX(), packet.getY(), packet.getZ());
			if (distance < best && packet.getSound().value().equals(villager.getVillagerData().profession().value().workSound())) {
				best = distance;
				worker = villager;
			}
		}
		if (worker == null) return;

		Entry entry = ENTRIES.get(worker.getUUID());
		if (entry == null || !entry.used) return;

		long now = mc.level.getGameTime();
		long day = mc.level.getOverworldClockTime() / 24000L;
		if (day != entry.restockDay || now - entry.lastRestock > HALF_DAY) entry.restocksToday = 0;
		boolean allowed = entry.restocksToday == 0
				|| (entry.restocksToday < 2 && now - entry.lastRestock > SECOND_RESTOCK_DELAY);
		if (!allowed) return;

		entry.restocksToday++;
		entry.lastRestock = now;
		entry.restockDay = day;
		entry.unheardTicks = 0;
		entry.used = false;
		boolean wasOut = entry.stock != Stock.READY;
		entry.stock = Stock.READY;
		if (!wasOut) return;

		if (!Config.get().restockSound && !Config.get().highlight) return;
		if (Config.get().restockSound) mc.player.playSound(SoundEvents.EXPERIENCE_ORB_PICKUP, 0.6F, 1.4F);
		mc.player.sendOverlayMessage(
				Component.empty().append(professionName(worker)).append(" restocked!").withColor(Stock.READY.color));
	}

	private static void checkEarshot(Minecraft mc) {
		long time = mc.level.getOverworldClockTime() % 24000L;
		if (time < 2000 || time > 9000) return; // villagers only work in this window

		Set<UUID> heard = new HashSet<>();
		for (Entity entity : mc.level.entitiesForRendering()) {
			if (entity instanceof Villager && entity.distanceToSqr(mc.player) < HEARING_RANGE * HEARING_RANGE) {
				heard.add(entity.getUUID());
			}
		}
		ENTRIES.forEach((id, entry) -> {
			if (entry.stock != Stock.SOLD_OUT || heard.contains(id)) return;
			entry.unheardTicks += 20;
			if (entry.unheardTicks >= UNHEARD_LIMIT) entry.stock = Stock.MAYBE;
		});
	}

	/** The highlight for this entity, or null for none. */
	public static Stock highlightFor(Entity entity) {
		if (!Config.get().highlight || !(entity instanceof Villager)) return null;
		Entry entry = ENTRIES.get(entity.getUUID());
		if (entry == null) return null;
		Minecraft mc = Minecraft.getInstance();
		double range = Config.get().highlightRange;
		if (mc.player == null || entity.distanceToSqr(mc.player) > range * range) return null;
		return entry.stock;
	}

	/** Counts per job for the HUD: {ready, sold out, maybe}. */
	public static Map<String, int[]> summary(Minecraft mc) {
		Map<String, int[]> counts = new TreeMap<>();
		double range = Config.get().highlightRange;
		for (Entity entity : mc.level.entitiesForRendering()) {
			if (!(entity instanceof Villager villager)) continue;
			Entry entry = ENTRIES.get(entity.getUUID());
			if (entry == null || entity.distanceToSqr(mc.player) > range * range) continue;
			counts.computeIfAbsent(professionName(villager).getString(), n -> new int[3])[entry.stock.ordinal()]++;
		}
		return counts;
	}

	private static Component professionName(Villager villager) {
		return villager.getVillagerData().profession().value().name();
	}

	/** Forget a villager whose trades are being rerolled. */
	public static void forget(UUID id) {
		ENTRIES.remove(id);
	}

	/** We can't hear anything while logged out, so red becomes "maybe". */
	public static void onDisconnect() {
		for (Entry entry : ENTRIES.values()) {
			if (entry.stock == Stock.SOLD_OUT) entry.stock = Stock.MAYBE;
		}
	}
}
