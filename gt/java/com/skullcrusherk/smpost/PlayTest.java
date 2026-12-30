package com.skullcrusherk.smpost;

import java.lang.reflect.Method;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.*;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.*;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.phys.*;

@SuppressWarnings("UnstableApiUsage")
public class PlayTest implements FabricClientGameTest {
	ClientGameTestContext c; TestServerContext server; int failed;

	interface Part { void run() throws Exception; }
	void part(String name, Part p) {
		try { p.run(); System.out.println("@@OK " + name); }
		catch (Throwable t) { failed++; System.out.println("@@FAIL " + name + " " + t); t.printStackTrace(System.out); }
	}
	void cmd(String... all) { for (String s : all) server.runCommand(s); c.waitTicks(5); }
	void shot(String n) { c.takeScreenshot(n); }
	void clear() {
		c.setScreen(() -> null);
		cmd("kill @e[type=!player]", "clear @a", "fill -10 -60 -10 10 -52 10 air", "fill -10 -61 -10 10 -61 10 stone", "gamemode survival @a", "effect give @a minecraft:resistance infinite 9 true", "effect give @a minecraft:fire_resistance infinite 1 true", "effect give @a minecraft:night_vision infinite 1 true");
	}
	void stand(double x, double y, double z, float yaw, float pitch) { cmd("tp @a " + x + " " + y + " " + z + " " + yaw + " " + pitch); c.waitTicks(10); }
	void use(BlockPos pos, Direction side) {
		c.runOnClient(mc -> mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(pos), side, pos, false)));
		c.waitTicks(10);
	}
	static java.util.Map<String, Hud.Placed> lists(Minecraft mc, HudEditorScreen s) {
		java.util.Map<String, Hud.Placed> m = new java.util.TreeMap<>();
		for (Hud.Placed p : Hud.layout(mc, s.width, s.height, true, null)) if (p.element().id().startsWith("list:")) m.put(p.element().id(), p);
		return m;
	}
	String chat() { return ""; }

	@Override public void runTest(ClientGameTestContext context) {
		c = context;
		try (TestSingleplayerContext world = c.worldBuilder().create()) {
			server = world.getServer();
			c.waitTicks(60);
			part("cobwebs, big items, mining overlay", () -> {
				clear();
				cmd("give @a wooden_pickaxe", "setblock -2 -60 4 cobweb", "setblock -2 -59 4 cobweb", "setblock 2 -60 3 obsidian", "setblock 2 -59 3 obsidian",
					"summon item 0 -60 4 {Item:{id:\"minecraft:dragon_egg\",count:1},PickupDelay:32767}", "summon item 1 -60 5 {Item:{id:\"minecraft:elytra\",count:1},PickupDelay:32767}", "summon item -1 -60 5 {Item:{id:\"minecraft:diamond\",count:1},PickupDelay:32767}");
				stand(0.5, -60, 0.5, 0, 10); c.waitTicks(40); shot("webs-items");
				System.out.println("@@INFO egg scale " + c.computeOnClient(mc -> BigItems.scaleOf(Items.DRAGON_EGG)) + " web model " + c.computeOnClient(mc -> BoxedCobwebs.model()));
				c.runOnClient(mc -> BoxedCobwebs.set(false)); c.waitTicks(40); shot("webs-off"); c.runOnClient(mc -> BoxedCobwebs.set(true));
				stand(2.5, -60, 0.8, 0, 25);
				c.getInput().holdKey(o -> o.keyAttack); c.waitTicks(60); shot("mining"); c.getInput().releaseKey(o -> o.keyAttack);
			});
			part("fog", () -> {
				cmd("fill -4 -60 -4 4 -57 8 glass", "fill -3 -60 -3 3 -57 7 water");
				stand(0.5, -59.5, 0.5, 0, 0); shot("water-clear");
				cmd("fill -3 -60 -3 3 -57 7 lava"); stand(0.5, -59.5, 0.5, 0, 0); shot("lava-clear");
			});
			part("menus", () -> {
				clear(); stand(0.5, -60, 0.5, 0, 0);
				for (MenuScreen.Section s : MenuScreen.Section.values()) { c.setScreen(() -> new SettingsScreen(s)); c.waitTicks(3); shot("menu-" + s.name().toLowerCase()); }
				c.setScreen(BrewScreen::new); c.waitTicks(3); shot("menu-brew");
				c.setScreen(RerollScreen::new); c.waitTicks(3); shot("menu-reroll");
				c.setScreen(() -> new BigItemsScreen(null)); c.waitTicks(3); shot("menu-bigitems");
				c.setScreen(() -> new VillagerListScreen(null)); c.waitTicks(3); shot("menu-villagers");
				c.setScreen(() -> new AnvilOptionsScreen(null)); c.waitTicks(3);
				c.setScreen(() -> new IconPickerScreen(null, x -> {})); c.waitTicks(3); shot("menu-icons");
				c.setScreen(() -> new AddItemScreen(null)); c.waitTicks(3);
				c.setScreen(() -> new NewListScreen(null)); c.waitTicks(3);
				c.setScreen(() -> new HudEditorScreen(null)); c.waitTicks(3); shot("menu-hud");
			});
			part("chest search", () -> {
				clear();
				cmd("setblock 0 -60 3 chest", "item replace block 0 -60 3 container.4 with diamond 12", "item replace block 0 -60 3 container.13 with shulker_box[container=[{slot:0,item:{id:\"minecraft:elytra\"}}]]", "setblock 0 -60 5 stone");
				stand(0.5, -60, 0.5, 0, 20); use(new BlockPos(0, -60, 3), Direction.NORTH); c.waitTicks(20); shot("chest-open");
				c.runOnClient(mc -> mc.player.closeContainer()); c.waitTicks(5);
				c.runOnClient(mc -> ChestSearch.setQuery("elytra")); c.waitTicks(20); shot("chest-search");
				String r = c.computeOnClient(mc -> ChestSearch.result()); System.out.println("@@INFO search: " + r);
				c.setScreen(ChestSearchScreen::new); c.waitTicks(5); shot("chest-search-bar"); c.runOnClient(mc -> ChestSearch.setQuery(""));
			});
			part("ender chest", () -> {
				clear();
				System.out.println("@@INFO defaults highlight=" + Config.get().highlight + " sound=" + Config.get().restockSound);
				cmd("setblock 0 -60 3 ender_chest", "setblock 4 -60 8 ender_chest", "fill 2 -60 7 6 -57 7 stone", "item replace entity @a enderchest.3 with totem_of_undying", "give @a ender_chest 2", "give @a diamond 12", "give @a shulker_box[container=[{slot:0,item:{id:\"minecraft:diamond\",count:5}}]]");
				stand(0.5, -60, -1.5, 0, 15); use(new BlockPos(0, -60, 3), Direction.NORTH); c.waitTicks(20);
				c.runOnClient(mc -> mc.player.closeContainer()); c.waitTicks(5);
				System.out.println("@@INFO remembered ender " + c.computeOnClient(mc -> ChestMemory.openedEnderChests(mc).size()));
				c.runOnClient(mc -> ChestSearch.setQuery("totem")); c.waitTicks(20); shot("V-ender-search");
				c.setScreen(ChestSearchScreen::new); c.waitTicks(5); shot("V-ender-bar");
				c.runOnClient(mc -> ChestSearch.setQuery("diamond")); c.waitTicks(15); shot("V-inventory-bar");
				String r = c.computeOnClient(mc -> ChestSearch.result()); System.out.println("@@INFO inventory: " + r);
				if (!r.contains("12 in your inventory") || !r.contains("5 in shulker")) throw new IllegalStateException(r);
				c.setScreen(() -> null); c.setScreen(() -> new net.minecraft.client.gui.screens.inventory.InventoryScreen(net.minecraft.client.Minecraft.getInstance().player)); c.waitTicks(15); shot("V-inventory");
				c.runOnClient(mc -> ChestSearch.setQuery("totem")); cmd("setblock 0 -60 3 air"); c.setScreen(() -> null); c.waitTicks(20);
				System.out.println("@@INFO remembered after breaking " + c.computeOnClient(mc -> ChestMemory.openedEnderChests(mc).size()));
				c.runOnClient(mc -> ChestSearch.setQuery(""));
				c.setScreen(() -> new SettingsScreen(MenuScreen.Section.VILLAGERS)); c.waitTicks(3); shot("V-menu-villagers"); c.setScreen(() -> null);
			});
			part("moving checklists", () -> {
				c.runOnClient(mc -> {
					for (String name : new String[] {"Farm", "Farm", "Base"}) { Checklists.CustomList l = new Checklists.CustomList(); l.name = name; for (int i = 0; i < 3; i++) { Checklists.Item it = new Checklists.Item(); it.text = "Thing " + i; l.items.add(it); } Checklists.get(mc).lists.add(l); }
					Checklists.save();
					java.lang.reflect.Field w = Checklists.class.getDeclaredField("worlds"); w.setAccessible(true); w.set(null, null);
				});
				c.setScreen(() -> new HudEditorScreen(null)); c.waitTicks(3);
				HudEditorScreen s = c.computeOnClient(mc -> new HudEditorScreen(null));
				c.setScreen(() -> s); c.waitTicks(3); shot("lists-before");
				for (int turn = 0; turn < 3; turn++) {
					final int t = turn;
					c.runOnClient(mc -> {
						java.util.Map<String, Hud.Placed> before = lists(mc, s);
						if (before.size() != 3) throw new IllegalStateException("lists " + before.keySet());
						String id = "list:" + Checklists.get(mc).lists.get(t).id; Hud.Placed p = before.get(id);
						double x = p.x() + 5, y = p.y() + 5;
						var info = new net.minecraft.client.input.MouseButtonInfo(0, 0);
						s.mouseClicked(new net.minecraft.client.input.MouseButtonEvent(x, y, info), false);
						for (int i = 1; i <= 10; i++) s.mouseDragged(new net.minecraft.client.input.MouseButtonEvent(x + i * (8 + t), y + i, info), 8, 1);
						s.mouseReleased(new net.minecraft.client.input.MouseButtonEvent(x + 80 + 10 * t, y + 10, info));
						java.util.Map<String, Hud.Placed> after = lists(mc, s);
						for (String k : before.keySet()) {
							int dx = after.get(k).x() - before.get(k).x(), dy = after.get(k).y() - before.get(k).y();
							boolean right = k.equals(id) ? dx != 0 && dy != 0 : dx == 0 && dy == 0;
							System.out.println("@@INFO moved " + t + ": " + (k.equals(id) ? "dragged" : "other") + " by " + dx + "," + dy);
							if (!right) throw new IllegalStateException("list " + k + " moved by " + dx + "," + dy);
						}
					});
				}
				c.waitTicks(3); shot("lists-after");
				c.runOnClient(mc -> { Checklists.get(mc).lists.clear(); Config.get().hudPlaces.clear(); });
			});
			part("auto anvil", () -> {
				clear();
				cmd("experience set @a 100 levels", "setblock 0 -60 2 chipped_anvil", "give @a diamond_sword", "give @a enchanted_book[stored_enchantments={sharpness:5}]", "give @a enchanted_book[stored_enchantments={unbreaking:3}]", "give @a enchanted_book[stored_enchantments={looting:3}]", "give @a enchanted_book[stored_enchantments={mending:1}]");
				stand(0.5, -60, 0.5, 0, 30); use(new BlockPos(0, -60, 2), Direction.UP); c.waitTicks(20); shot("anvil");
				c.runOnClient(mc -> { Method m = AutoAnvil.class.getDeclaredMethod("press", Minecraft.class); m.setAccessible(true); m.invoke(null, mc); });
				for (int i = 0; i < 60 && c.computeOnClient(mc -> AutoAnvil.isRunning()); i++) c.waitTicks(5);
				c.waitTicks(10); shot("anvil-done");
				int n = c.computeOnClient(mc -> { int best = 0; for (int i = 0; i < 36; i++) { ItemStack s = mc.player.getInventory().getItem(i); if (s.is(Items.DIAMOND_SWORD)) best = s.getEnchantments().size(); } return best; });
				System.out.println("@@INFO sword enchants " + n); if (n != 4) throw new IllegalStateException("sword has " + n);
			});
			part("brewer", () -> {
				clear();
				cmd("setblock 0 -60 2 brewing_stand", "give @a blaze_powder 4", "give @a nether_wart 4", "give @a sugar 4", "give @a potion[potion_contents={potion:\"minecraft:water\"}]", "give @a potion[potion_contents={potion:\"minecraft:water\"}]", "give @a potion[potion_contents={potion:\"minecraft:water\"}]");
				stand(0.5, -60, 0.5, 0, 30);
				c.runOnClient(mc -> Brewer.start(mc, "Swiftness", List.of(Items.NETHER_WART, Items.SUGAR), 1, 1)); c.waitTicks(60); shot("brewing");
				for (int i = 0; i < 100 && c.computeOnClient(mc -> Brewer.isRunning()); i++) c.waitTicks(10);
				int n = c.computeOnClient(mc -> Brewer.count(mc.player.getInventory(), s -> s.is(Items.POTION) && s.getHoverName().getString().contains("Swiftness")));
				shot("brew-done"); System.out.println("@@INFO swiftness potions " + n); if (n != 3) throw new IllegalStateException("potions " + n);
			});
			part("reroller", () -> {
				clear();
				cmd("time set 3000", "give @a lectern 8", "give @a diamond_axe", "setblock -1 -60 4 stone", "setblock 1 -60 4 stone", "setblock 0 -60 5 stone", "setblock 0 -60 3 lectern", "setblock -1 -59 4 glass", "setblock 1 -59 4 glass", "setblock 0 -59 5 glass", "summon villager 0.5 -60 4.5");
				stand(0.5, -60, 1.0, 0, 20); c.waitTicks(200); shot("reroll-start");
				c.runOnClient(mc -> {
					Villager v = null; for (Entity e : mc.level.entitiesForRendering()) if (e instanceof Villager x) v = x;
					TradeFinder.startBook(mc, v, mc.level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.MENDING), 1, 10, "Mending");
				});
				String seen = "";
				for (int i = 0; i < 90; i++) { c.waitTicks(10); String s = c.computeOnClient(mc -> TradeFinder.isRunning() ? TradeFinder.status() : "stopped"); if (!s.equals(seen)) System.out.println("@@INFO reroll: " + s); seen = s; if (i == 30) shot("reroll-running"); if (s.equals("stopped")) break; }
				shot("reroll-end"); c.runOnClient(mc -> { if (TradeFinder.isRunning()) TradeFinder.stop(mc, "Test over."); });
			});
			part("trade screen and highlight", () -> {
				c.waitTicks(20);
				c.runOnClient(mc -> { for (Entity e : mc.level.entitiesForRendering()) if (e instanceof Villager v) mc.player.connection.getClass(); });
				cmd("setblock 0 -60 3 air", "setblock 0 -60 2 stone", "setblock 0 -59 2 stone", "setblock 0 -58 2 stone"); stand(0.5, -60, 0.0, 0, 10); c.waitTicks(20);
				System.out.println("@@INFO highlight " + c.computeOnClient(mc -> { String o = ""; for (Entity e : mc.level.entitiesForRendering()) if (e instanceof Villager) o += VillagerMemory.highlightFor(e) + " "; return o; }));
				shot("highlight-through-wall");
			});
			part("end cities", () -> {
				cmd("execute in minecraft:the_end run fill 990 60 990 1010 60 1010 end_stone", "execute in minecraft:the_end run tp @a 1000.5 100 1000.5 0 5", "gamemode spectator @a"); c.waitTicks(200); shot("end");
				System.out.println("@@INFO end spots " + c.computeOnClient(mc -> EndCities.isActive()));
			});
		}
		System.out.println("@@DONE failed=" + failed);
	}
}
