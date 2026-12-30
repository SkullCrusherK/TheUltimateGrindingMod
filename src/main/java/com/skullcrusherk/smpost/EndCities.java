package com.skullcrusherk.smpost;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Holder;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.gizmos.TextGizmo;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Marks the places an End city could be, so the player can pick an easy way there. The game splits the End into squares of 20 by 20 chunks,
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
	/** How far out spots get a marker. In blocks. */
	private static final int RANGE = 1000;
	private static final int FARTHEST = 60;

	/** Up to these distances, markers are green and then orange. Past that they're red. In blocks. */
	private static final int CLOSE = 400;
	private static final int MEDIUM = 700;
	private static final int GREEN = 0x3DDC68;
	private static final int ORANGE = 0xFF9A2E;
	private static final int RED = 0xFF4040;
	/** Roughly where the ground is on the big islands. */
	private static final int HEIGHT = 75;
	/** Markers past this are drawn this far away in the same direction, so they show at any render distance. */
	private static final double DRAWN = 100;
	/** How close to the crosshair a marker has to be to show its distance. In degrees. */
	private static final double AIMED = 8;

	private record Spot(double x, double z, double distance) { }

	private static final Gson GSON = new Gson();

	/** Spots already looked at, by world. */
	private static Map<String, Set<String>> worlds;
	private static String world;
	/** Which chunks of nearby spots we've looked at so far. */
	private static final Map<String, BitSet> partly = new HashMap<>();

	private static List<Spot> spots = List.of();

	private static Set<String> checked(Minecraft mc) {
		if (worlds == null) load();
		if (world == null) world = Checklists.worldKey(mc);
		return worlds.computeIfAbsent(world, key -> new HashSet<>());
	}

	public static void tick(Minecraft mc) {
		if (!Config.get().endCities || mc.level.dimension() != Level.END) {
			spots = List.of();
			return;
		}
		if (mc.level.getGameTime() % 10 != 0) return;
		look(mc);
		spots = findSpots(mc);
	}

	private static int square(double block) {
		return Math.floorDiv((int) Math.floor(block / 16), SPACING);
	}

	/** Mark off spots once every chunk in them has been close enough to see, or can't have a city. */
	private static void look(Minecraft mc) {
		Set<String> checked = checked(mc);
		boolean changed = false;
		int nearX = square(mc.player.getX());
		int nearZ = square(mc.player.getZ());
		for (int x = nearX - 2; x <= nearX + 2; x++) {
			for (int z = nearZ - 2; z <= nearZ + 2; z++) {
				String key = x + "," + z;
				if (checked.contains(key)) continue;
				BitSet seen = partly.computeIfAbsent(key, k -> new BitSet());
				for (int i = 0; i < SPOT * SPOT; i++) {
					int chunkX = x * SPACING + i % SPOT;
					int chunkZ = z * SPACING + i / SPOT;
					if (seen.get(i) || !mc.level.getChunkSource().hasChunk(chunkX, chunkZ)) continue;
					if (Math.hypot(chunkX * 16 + 8 - mc.player.getX(), chunkZ * 16 + 8 - mc.player.getZ()) <= LOOKED || isEmpty(mc, chunkX, chunkZ)) seen.set(i);
				}
				if (seen.cardinality() < SPOT * SPOT) continue;
				checked.add(key);
				partly.remove(key);
				changed = true;
			}
		}
		if (changed) save();
	}

	/** Cities only start on the big islands, so a loaded chunk with nothing but void or small islands can be ruled out. */
	private static boolean isEmpty(Minecraft mc, int chunkX, int chunkZ) {
		Holder<Biome> biome = mc.level.getChunk(chunkX, chunkZ).getNoiseBiome(chunkX * 4 + 1, 16, chunkZ * 4 + 1);
		return biome.is(Biomes.END_BARRENS) || biome.is(Biomes.SMALL_END_ISLANDS) || biome.is(Biomes.THE_END);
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

	/** Every spot in range we haven't looked at. If there are none, just the closest one. */
	private static List<Spot> findSpots(Minecraft mc) {
		Set<String> checked = checked(mc);
		int nearX = square(mc.player.getX());
		int nearZ = square(mc.player.getZ());
		List<Spot> found = new ArrayList<>();
		Spot closest = null;
		// Searches outward one ring of squares at a time.
		for (int ring = 0; ring <= FARTHEST; ring++) {
			double nearest = (ring - 1) * SPACING * 16.0;
			if (nearest > RANGE && closest != null && nearest > closest.distance) break;
			for (int x = nearX - ring; x <= nearX + ring; x++) {
				for (int z = nearZ - ring; z <= nearZ + ring; z++) {
					if (Math.max(Math.abs(x - nearX), Math.abs(z - nearZ)) != ring) continue;
					if (!possible(x, z) || checked.contains(x + "," + z)) continue;
					Spot spot = new Spot(middle(x), middle(z), Math.hypot(middle(x) - mc.player.getX(), middle(z) - mc.player.getZ()));
					if (spot.distance <= RANGE) found.add(spot);
					if (closest == null || spot.distance < closest.distance) closest = spot;
				}
			}
		}
		if (found.isEmpty() && closest != null) found.add(closest);
		return found;
	}

	public static boolean isActive() {
		return !spots.isEmpty();
	}

	/**
	 * Called every frame. These are part of the world instead of the HUD, so they move as smoothly as the blocks
	 * do, even with mods that redraw the HUD less often.
	 */
	public static void draw(Camera camera) {
		Vec3 eye = camera.position();
		Vec3 facing = new Vec3(camera.forwardVector().x(), camera.forwardVector().y(), camera.forwardVector().z());
		Spot aimed = null;
		double closest = Math.cos(Math.toRadians(AIMED));
		for (Spot spot : spots) {
			double match = new Vec3(spot.x, HEIGHT, spot.z).subtract(eye).normalize().dot(facing);
			if (match > closest) {
				closest = match;
				aimed = spot;
			}
		}
		for (Spot spot : spots) {
			if (spot != aimed) drawMarker(eye, spot, false);
		}
		// Last, so nothing covers its distance.
		if (aimed != null) drawMarker(eye, aimed, true);
	}

	private static void drawMarker(Vec3 eye, Spot spot, boolean aimed) {
		Vec3 offset = new Vec3(spot.x, HEIGHT, spot.z).subtract(eye);
		double away = Math.min(DRAWN, offset.length());
		Vec3 center = eye.add(offset.normalize().scale(away));

		// Closer spots are bigger and more solid, and the size drops off quickly.
		double flat = Math.hypot(offset.x, offset.z);
		double near = 1 - Math.clamp(flat / RANGE, 0.0, 1.0);
		double size = 0.0035 + 0.0185 * Math.pow(near, 1.5);
		// The one being looked at never gets too small to see.
		double half = Math.max(away, 20) * (aimed ? Math.max(size * 1.25, 0.008) : size);
		int color = flat <= CLOSE ? GREEN : flat <= MEDIUM ? ORANGE : RED;
		int fill = aimed ? 0xB0 : (int) (0x30 + 0x60 * near);
		Gizmos.cuboid(new AABB(center.x - half, center.y - half, center.z - half, center.x + half, center.y + half, center.z + half),
				GizmoStyle.strokeAndFill(0xFF000000 | (aimed ? 0xFFFFFF : color), aimed ? 3.0F : 2.0F, fill << 24 | color)).setAlwaysOnTop();
		if (!aimed) return;
		float textSize = (float) (Math.max(away, 20) * 0.045);
		Gizmos.billboardText(Math.round(flat) + " blocks", center.add(0, half + textSize * 0.8, 0), TextGizmo.Style.whiteAndCentered().withScale(textSize)).setAlwaysOnTop();
	}

	public static int count(Minecraft mc) {
		return checked(mc).size();
	}

	public static void forgetAll(Minecraft mc) {
		checked(mc).clear();
		partly.clear();
		spots = List.of();
		save();
	}

	public static void onDisconnect() {
		world = null;
		partly.clear();
		spots = List.of();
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
