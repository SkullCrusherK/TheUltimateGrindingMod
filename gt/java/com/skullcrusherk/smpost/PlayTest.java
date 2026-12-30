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
	void shot(String n) { c.takeScreenshot(TestScreenshotOptions.of(n).withSize(1500, 1440)); }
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
				Object o = n.newInstance(); boolean red = e.getX() < 0.5;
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
			String[][] looks = {{"librarian", "fletcher", "bookshelf", "dark_oak_log"}, {"farmer", "armorer", "bookshelf", "stripped_spruce_log"}, {"librarian", "armorer", "deepslate_bricks", "dark_oak_log"}};
			for (int k = 0; k < looks.length; k++) {
				String[] l = looks[k];
				cmd("kill @e[type=!player]", "fill -8 -60 -2 8 -50 10 air", "fill -12 -61 -8 12 -61 12 spruce_planks", "fill -8 -60 9 8 -51 9 " + l[2], "fill -8 -57 6 8 -57 8 dark_oak_planks", "fill -8 -56 6 8 -56 8 dark_oak_slab");
				for (int x = -8; x <= 8; x += 2) cmd("fill " + x + " -60 8 " + x + " -58 8 " + l[3], "fill " + x + " -60 6 " + x + " -58 7 " + l[3]);
				for (int x = -7; x <= 7; x += 2) cmd("setblock " + x + " -58 8 lantern[hanging=true]");
				cmd("fill -8 -60 5 8 -60 5 spruce_slab", "fill -6 -57 2 6 -57 2 light[level=15]", "fill -7 -58 6 7 -58 6 light[level=15] replace air", "fill -7 -60 7 7 -60 7 light[level=12] replace air");
				cmd("summon villager -0.5 -60 6.5 {NoAI:1b,Silent:1b,Tags:[\"red\"],Rotation:[180f,0f],VillagerData:{profession:\"minecraft:" + l[0] + "\",level:5,type:\"minecraft:plains\"},Xp:10}",
					"summon villager 1.5 -60 6.5 {NoAI:1b,Silent:1b,Rotation:[180f,0f],VillagerData:{profession:\"minecraft:" + l[1] + "\",level:5,type:\"minecraft:plains\"},Xp:10}");
				c.waitTicks(30); cam("0.5 -59.85 2.4 0 0", 50); glow(false); shot("two" + k + "-off"); glow(true); shot("two" + k + "-on");
			}
		}
	}
}
