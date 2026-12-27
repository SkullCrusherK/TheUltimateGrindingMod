package com.skullcrusherk.smpost;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.Level;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.BitSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Points to the nearest place an End city could be. The game splits the End into squares of 20 by 20 chunks,
 * and a city can only start in the first 9 by 9 chunks of each one. That's the same for every seed, so this
 * needs nothing but the player's position. It doesn't know which spots really have a city.
 */
public class EndCities {
	private static final int SPACING = 20;
	private static final int SPOT = 9;
	/** Everything this close to the middle is the main island and the empty space around it. In chunks. */
	private static final int NO_CITIES = 64;
	/** How close a chunk has to be before we count it as looked at. In blocks. */
	private static final int LOOKED = 192;
	private static final int FARTHEST = 60;
	private static final Gson GSON = new Gson();

	/** Spots already looked at, by world. */
	private static Map<String, Set<String>> worlds;
	private static String world;
	/** Which chunks of nearby spots we've looked at so far. */
	private static final Map<String, BitSet> partly = new HashMap<>();

	private static boolean found;
	private static double targetX;
	private static double targetZ;

	private static Set<String> checked(Minecraft mc) {
		if (worlds == null) load();
		if (world == null) world = Checklists.worldKey(mc);
		return worlds.computeIfAbsent(world, key -> new HashSet<>());
	}

	public static void tick(Minecraft mc) {
		if (!Config.get().endCities || mc.level.dimension() != Level.END) {
			found = false;
			return;
		}
		if (found && mc.level.getGameTime() % 10 != 0) return;
		look(mc);
		findNext(mc);
	}

	private static int square(double block) {
		return Math.floorDiv((int) Math.floor(block / 16), SPACING);
	}

	/** Mark off spots once every chunk in them has been close enough to see. */
	private static void look(Minecraft mc) {
		Set<String> checked = checked(mc);
		boolean changed = false;
		int nearX = square(mc.player.getX());
		int nearZ = square(mc.player.getZ());
		for (int x = nearX - 1; x <= nearX + 1; x++) {
			for (int z = nearZ - 1; z <= nearZ + 1; z++) {
				String key = x + "," + z;
				if (checked.contains(key)) continue;
				BitSet seen = partly.computeIfAbsent(key, k -> new BitSet());
				for (int i = 0; i < SPOT * SPOT; i++) {
					int chunkX = x * SPACING + i % SPOT;
					int chunkZ = z * SPACING + i / SPOT;
					if (seen.get(i) || !mc.level.getChunkSource().hasChunk(chunkX, chunkZ)) continue;
					if (Math.hypot(chunkX * 16 + 8 - mc.player.getX(), chunkZ * 16 + 8 - mc.player.getZ()) <= LOOKED) seen.set(i);
				}
				if (seen.cardinality() < SPOT * SPOT) continue;
				checked.add(key);
				partly.remove(key);
				changed = true;
			}
		}
		if (changed) save();
	}

	/** Whether any part of a spot is far enough out for cities. */
	private static boolean possible(int x, int z) {
		long farX = Math.max(Math.abs(x * SPACING), Math.abs(x * SPACING + SPOT - 1));
		long farZ = Math.max(Math.abs(z * SPACING), Math.abs(z * SPACING + SPOT - 1));
		return farX * farX + farZ * farZ > (long) NO_CITIES * NO_CITIES;
	}

	private static double middle(int square) {
		return (square * SPACING + SPOT / 2.0) * 16;
	}

	/** The closest spot we haven't looked at, searching outward one ring of squares at a time. */
	private static void findNext(Minecraft mc) {
		Set<String> checked = checked(mc);
		int nearX = square(mc.player.getX());
		int nearZ = square(mc.player.getZ());
		double best = Double.MAX_VALUE;
		for (int ring = 0; ring <= FARTHEST; ring++) {
			// Nothing in this ring or past it can be closer than what we have.
			if (best < (ring - 1) * SPACING * 16.0) break;
			for (int x = nearX - ring; x <= nearX + ring; x++) {
				for (int z = nearZ - ring; z <= nearZ + ring; z++) {
					if (Math.max(Math.abs(x - nearX), Math.abs(z - nearZ)) != ring) continue;
					if (!possible(x, z) || checked.contains(x + "," + z)) continue;
					double distance = Math.hypot(middle(x) - mc.player.getX(), middle(z) - mc.player.getZ());
					if (distance >= best) continue;
					best = distance;
					targetX = middle(x);
					targetZ = middle(z);
				}
			}
		}
		found = best < Double.MAX_VALUE;
	}

	public static boolean isActive(Minecraft mc) {
		return found && Config.get().endCities && mc.level.dimension() == Level.END;
	}

	public static String text(Minecraft mc) {
		return "Possible End city: " + Math.round(Math.hypot(targetX - mc.player.getX(), targetZ - mc.player.getZ())) + " blocks";
	}

	/** Which way to turn, in radians. 0 is straight ahead, and more is to the right. */
	public static float angle(Minecraft mc) {
		double yaw = Math.atan2(-(targetX - mc.player.getX()), targetZ - mc.player.getZ());
		return (float) (yaw - Math.toRadians(mc.player.getYRot()));
	}

	public static int count(Minecraft mc) {
		return checked(mc).size();
	}

	public static void forgetAll(Minecraft mc) {
		checked(mc).clear();
		partly.clear();
		found = false;
		save();
	}

	public static void onDisconnect() {
		world = null;
		partly.clear();
		found = false;
	}

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve("smpost-endcities.json");
	}

	private static void load() {
		worlds = new HashMap<>();
		if (!Files.exists(file())) return;
		try {
			Map<String, Set<String>> read = GSON.fromJson(Files.readString(file()), new TypeToken<HashMap<String, HashSet<String>>>() { }.getType());
			if (read != null) worlds = read;
		} catch (Exception e) {
			SMPost.LOGGER.warn("Could not read checked End city spots, starting over", e);
		}
	}

	private static void save() {
		try {
			Path temp = file().resolveSibling("smpost-endcities.tmp");
			Files.writeString(temp, GSON.toJson(worlds));
			Files.move(temp, file(), StandardCopyOption.REPLACE_EXISTING);
		} catch (Exception e) {
			SMPost.LOGGER.warn("Could not save checked End city spots", e);
		}
	}
}
