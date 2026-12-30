package com.skullcrusherk.smpost;

import java.lang.reflect.*;
import java.util.*;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.*;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.villager.Villager;

@SuppressWarnings("UnstableApiUsage")
public class PlayTest implements FabricClientGameTest {
	ClientGameTestContext c; TestServerContext server;
	void cmd(String... all) { for (String s : all) server.runCommand(s); c.waitTicks(3); }
	void shot(String n) { c.takeScreenshot(TestScreenshotOptions.of(n).withSize(1920, 1080)); }
	void cam(String at, int fov) { cmd("tp @a " + at); c.runOnClient(mc -> mc.options.fov().set(fov)); c.waitTicks(15); }
	void glow(boolean on) { try { glow0(on); } catch (Exception e) { throw new RuntimeException(e); } }
	void glow0(boolean on) throws Exception {
		c.runOnClient(mc -> {
			Field f = RestockTracker.class.getDeclaredField("ENTRIES"); f.setAccessible(true);
			Map<UUID, Object> m = (Map<UUID, Object>) f.get(null); m.clear();
			if (!on) return;
			Class<?> k = Class.forName("com.skullcrusherk.smpost.RestockTracker$Entry");
			Constructor<?> n = k.getDeclaredConstructor(); n.setAccessible(true);
			Field s = k.getDeclaredField("stock"); s.setAccessible(true);
			for (Entity e : mc.level.entitiesForRendering()) if (e instanceof Villager) {
				Object o = n.newInstance(); boolean red = e.getTags().contains("red") || (((int) Math.floor(e.getX()) + 100) / 2 + (int) e.getY() + 100) % 3 == 0;
				s.set(o, red ? RestockTracker.Stock.SOLD_OUT : RestockTracker.Stock.READY); m.put(e.getUUID(), o);
			}
		});
		c.waitTicks(4);
	}
	@Override public void runTest(ClientGameTestContext context) {
		c = context;
		try (TestSingleplayerContext world = c.worldBuilder().create()) {
			server = world.getServer(); c.waitTicks(60);
			c.runOnClient(mc -> { mc.options.hideGui = true; Config.get().hud = false; mc.options.renderDistance().set(8); });
			cmd("gamemode spectator @a", "kill @e[type=!player]", "time set 1500", "gamerule advance_time false", "weather clear");
			// a trading hall: two floors of booths, seen from the front
			cmd("fill -12 -61 -8 12 -61 12 spruce_planks", "fill -12 -60 9 12 -51 9 stone_bricks", "fill -12 -60 6 12 -51 8 air");
			for (int x = -11; x <= 11; x += 2) cmd("fill " + x + " -60 6 " + x + " -53 8 dark_oak_log");
			cmd("fill -11 -57 6 11 -57 8 dark_oak_planks", "fill -11 -53 5 11 -53 8 dark_oak_planks", "fill -11 -52 5 11 -52 8 dark_oak_slab");
			String[] jobs = {"librarian lectern", "farmer composter", "cleric brewing_stand", "fletcher fletching_table", "armorer blast_furnace", "weaponsmith grindstone[face=floor]", "cartographer cartography_table", "librarian lectern"};
			int i = 0;
			for (int floor : new int[] {-60, -56}) for (int x = -10; x <= 10; x += 2) {
				String[] j = jobs[i++ % jobs.length].split(" ");
				cmd("setblock " + x + " " + floor + " 6 " + j[1].replace("lectern", "lectern[facing=north]"), "setblock " + x + " " + (floor + 2) + " 6 lantern[hanging=true]",
					"summon villager " + x + ".5 " + floor + " 7.5 {NoAI:1b,Silent:1b,Rotation:[180f,0f],VillagerData:{profession:\"minecraft:" + j[0] + "\",level:" + (2 + i % 4) + ",type:\"minecraft:plains\"},Xp:10}");
			}
			c.waitTicks(40);
			String[][] cams = {{"0.5 -58.4 -1.5 0 0", "50"}, {"0.5 -59.2 2.2 0 -4", "60"}, {"-3.2 -59.3 1.6 -32 -6", "60"}};
			for (int k = 0; k < cams.length; k++) { cam(cams[k][0], Integer.parseInt(cams[k][1])); glow(false); shot("hall" + k + "-off"); glow(true); shot("hall" + k + "-on"); }
			// the same hall with a wall in front
			cmd("fill -12 -60 5 12 -53 5 stone_bricks"); cam(cams[0][0], 50); glow(false); shot("wall-off"); glow(true); shot("wall-on");
			// cobwebs and drops, outdoors
			glow(false);
			cmd("kill @e[type=!player]", "fill -14 -60 -14 14 -45 14 air", "fill -20 -61 -20 20 -61 40 grass_block", "setblock 0 -60 6 cobweb", "setblock 0 -59 6 cobweb", "setblock 2 -60 7 cobweb", "setblock -2 -60 8 cobweb", "setblock -3 -60 6 cobweb", "setblock 3 -60 5 cobweb");
			cam("0.5 -59.2 1.5 0 6", 60); c.runOnClient(mc -> BoxedCobwebs.set(false)); c.waitTicks(30); shot("web-off"); c.runOnClient(mc -> BoxedCobwebs.set(true)); c.waitTicks(30); shot("web-on");
			cmd("gamemode survival @a", "tp @a 0.5 -60 0.5 0 0"); c.setScreen(() -> new SettingsScreen(MenuScreen.Section.OVERLAYS)); c.waitTicks(5); shot("menu");
		}
	}
}
