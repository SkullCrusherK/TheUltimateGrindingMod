package com.skullcrusherk.grindkit;

import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.zombie.ZombieVillager;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Times zombie villager cures. The server picks a random time from 3 to 5 minutes and doesn't tell
 * the client, so this shows the range. Nearby beds and iron bars can finish it slightly sooner.
 */
public class CureTimer {
	private static final int MIN_TICKS = 3600;
	private static final int MAX_TICKS = 6000;

	private static class Cure {
		long start;
		boolean sawStart;
		Vec3 pos;
	}

	private static final Map<UUID, Cure> CURES = new HashMap<>();
	/** Zombie villagers seen before their cure began, so we know the start time is exact. */
	private static final Set<UUID> SEEN_UNCURED = new HashSet<>();

	public static void tick(Minecraft mc) {
		long now = mc.level.getGameTime();
		if (now % 5 != 0) return;

		Set<UUID> loaded = new HashSet<>();
		List<Vec3> villagers = new ArrayList<>();
		for (Entity entity : mc.level.entitiesForRendering()) {
			if (entity instanceof Villager) villagers.add(entity.position());
			if (!(entity instanceof ZombieVillager zombie) || !zombie.isAlive()) continue;
			UUID id = zombie.getUUID();
			loaded.add(id);
			if (!zombie.isConverting()) {
				SEEN_UNCURED.add(id);
				continue;
			}
			Cure cure = CURES.computeIfAbsent(id, key -> {
				Cure fresh = new Cure();
				fresh.start = now;
				fresh.sawStart = SEEN_UNCURED.contains(key);
				return fresh;
			});
			cure.pos = zombie.position();
		}

		SEEN_UNCURED.retainAll(loaded);
		CURES.entrySet().removeIf(e -> {
			if (loaded.contains(e.getKey())) return false;
			Cure cure = e.getValue();
			for (Vec3 pos : villagers) {
				if (pos.distanceToSqr(cure.pos) < 2.25) {
					mc.player.playSound(SoundEvents.PLAYER_LEVELUP, 1.0F, 1.0F);
					GrindKit.say(mc, "A villager finished curing!");
					return true;
				}
			}
			// Not loaded: keep the timer until it must be over.
			return now - cure.start > MAX_TICKS;
		});
	}

	public static List<String> lines(Minecraft mc) {
		List<String> lines = new ArrayList<>();
		long now = mc.level.getGameTime();
		for (Cure cure : CURES.values()) {
			long age = now - cure.start;
			long latest = Math.max(0, MAX_TICKS - age);
			long earliest = cure.sawStart ? Math.max(0, MIN_TICKS - age) : 0;
			lines.add(earliest > 0
					? "Curing: " + clock(earliest) + " to " + clock(latest)
					: "Curing: any moment, " + clock(latest) + " at most");
		}
		return lines;
	}

	private static String clock(long ticks) {
		long seconds = ticks / 20;
		return String.format("%d:%02d", seconds / 60, seconds % 60);
	}

	public static void clear() {
		CURES.clear();
		SEEN_UNCURED.clear();
	}
}
