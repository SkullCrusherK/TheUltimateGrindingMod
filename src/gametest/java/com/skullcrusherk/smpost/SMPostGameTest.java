package com.skullcrusherk.smpost;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.npc.villager.Villager;
import org.lwjgl.glfw.GLFW;

/** Plays the real game: opens every menu, trades with villagers and checks the lists. */
@SuppressWarnings("UnstableApiUsage")
public class SMPostGameTest implements FabricClientGameTest {
	private ClientGameTestContext game;

	@Override
	public void runTest(ClientGameTestContext context) {
		game = context;
		context.getInput().resizeWindow(1280, 720);
		// The server runs in step with rendering, which is slow without a graphics card. It then thinks it's
		// behind and never loads chunks, so load them here.
		ServerTickEvents.START_SERVER_TICK.register(server -> {
			long end = System.nanoTime() + 25_000_000L;
			while (System.nanoTime() < end) {
				boolean busy = false;
				for (ServerLevel level : server.getAllLevels()) busy |= level.getChunkSource().pollTask();
				if (!busy) Thread.onSpinWait();
			}
		});
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			world.getClientWorld().waitForChunksRender();

			context.getInput().pressKey(GLFW.GLFW_KEY_O);
			context.waitForScreen(GrindingScreen.class);
			shot("1-grinding");
			click("Villager checklist");
			context.waitForScreen(VillagerListScreen.class);
			shot("2-empty-list");
			for (Goals.Preset preset : Goals.PRESETS) {
				click(preset.name());
				int size = context.computeOnClient(mc -> Checklists.get(mc).goals.size());
				System.out.println("SMPOST preset " + preset.name() + " has " + size + " of " + preset.goals().size());
				check(size == preset.goals().size(), "preset " + preset.name() + " has goals this version doesn't");
			}
			shot("3-ultra");
			click("Edit list");
			shot("4-edit");
			click("Done");
			click("Maxed");

			// A librarian that sells Mending, and a sold-out fletcher behind a wall.
			context.setScreen(() -> null);
			world.getServer().runCommand("time set 3000");
			world.getServer().runCommand("gamemode survival @a");
			world.getServer().runCommand("execute as @a at @s run tp @s ~ ~ ~ 0 10");
			summon(world, "~ ~ ~2", "librarian", "{id:\"minecraft:enchanted_book\",count:1,components:{\"minecraft:stored_enchantments\":{\"minecraft:mending\":1}}}", 0);
			context.waitTicks(20);
			trade();
			check(has("book:minecraft:mending"), "Mending wasn't checked off");
			check(!has("book:minecraft:sharpness"), "Sharpness shouldn't be checked");
			context.setScreen(() -> null);
			world.getServer().runCommand("tp @e[type=villager] ~ -200 ~");
			context.waitTicks(20);
			summon(world, "~ ~ ~2", "fletcher", "{id:\"minecraft:emerald\",count:1}", 12);
			context.waitTicks(20);
			trade();
			check(has("job:minecraft:fletcher"), "Fletcher wasn't checked off");
			context.setScreen(() -> null);
			world.getServer().runCommand("execute as @a at @s run tp @e[type=villager,limit=1,sort=nearest] ~ ~ ~6");
			world.getServer().runCommand("execute as @a at @s run fill ~-2 ~ ~4 ~2 ~3 ~4 minecraft:stone_bricks");
			context.waitTicks(20);
			shot("5-hud-left");
			context.runOnClient(mc -> Config.get().villagerView = Checklists.View.ALL);
			shot("6-hud-all");

			// The picker shows what we have, and warns about duplicates.
			context.setScreen(() -> new TradePickerScreen(nearestVillager(Minecraft.getInstance())));
			shot("7-picker");
			context.getInput().typeChars("mend");
			context.waitTicks(2);
			click("Mending");
			context.waitForScreen(ConfirmScreen.class);
			shot("8-duplicate");
			click("No");
			context.waitForScreen(TradePickerScreen.class);
			shot("8b-picker-search");
			context.setScreen(() -> null);

			// The player's own lists.
			context.setScreen(MiscScreen::new);
			click("New checklist");
			context.getInput().typeChars("Farms to build");
			context.getInput().pressKey(GLFW.GLFW_KEY_ENTER);
			context.waitForScreen(CustomListScreen.class);
			for (String item : new String[] {"Iron farm", "Creeper farm", "Trading hall"}) {
				context.getInput().typeChars(item);
				context.getInput().pressKey(GLFW.GLFW_KEY_ENTER);
				context.waitTicks(2);
			}
			click("Iron farm");
			check(context.computeOnClient(mc -> Checklists.get(mc).lists.getFirst().items.size()) == 3, "items weren't added");
			check(context.computeOnClient(mc -> Checklists.get(mc).lists.getFirst().doneCount()) == 1, "item wasn't checked");
			shot("9-custom-list");
			click("< Back");
			context.waitForScreen(MiscScreen.class);
			shot("10-misc");
			click("PVP");
			context.waitForScreen(PvpScreen.class);
			shot("11-pvp");
			context.setScreen(() -> null);
			context.runOnClient(mc -> Config.get().villagerView = Checklists.View.LEFT);
			shot("12-hud-both");

			// The smallest window the game supports well.
			context.getInput().resizeWindow(640, 480);
			context.setScreen(VillagerListScreenOpener::open);
			shot("13-small");
		}
		System.out.println("SMPOST all checks passed");
	}

	private static class VillagerListScreenOpener {
		static VillagerListScreen open() {
			return new VillagerListScreen(null);
		}
	}

	private void summon(TestSingleplayerContext world, String where, String job, String sells, int uses) {
		world.getServer().runCommand("execute as @a at @s run summon minecraft:villager " + where
				+ " {NoAI:1b,Silent:1b,Xp:10,VillagerData:{profession:\"minecraft:" + job + "\",level:2,type:\"minecraft:plains\"},"
				+ "Offers:{Recipes:[{buy:{id:\"minecraft:emerald\",count:20},sell:" + sells + ",uses:" + uses + ",maxUses:12}]}}");
	}

	private void trade() {
		game.getInput().pressKey(options -> options.keyUse);
		game.waitForScreen(MerchantScreen.class);
		game.waitTicks(10);
	}

	private static Villager nearestVillager(Minecraft mc) {
		for (var entity : mc.level.entitiesForRendering()) {
			if (entity instanceof Villager villager) return villager;
		}
		throw new AssertionError("no villager");
	}

	private boolean has(String goal) {
		return game.computeOnClient(mc -> Checklists.has(mc, goal));
	}

	/** Click the middle of the widget whose text starts like this, with the real mouse. */
	private void click(String text) {
		double[] spot = game.computeOnClient(mc -> {
			for (var child : mc.screen.children()) {
				if (child instanceof AbstractWidget widget && widget.getMessage().getString().startsWith(text)) {
					double scale = mc.getWindow().getGuiScale();
					return new double[] {(widget.getX() + widget.getWidth() / 2.0) * scale, (widget.getY() + widget.getHeight() / 2.0) * scale};
				}
			}
			throw new AssertionError("no button " + text + " on " + mc.screen);
		});
		game.getInput().setCursorPos(spot[0], spot[1]);
		game.waitTick();
		game.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
		game.waitTicks(2);
	}

	private void shot(String name) {
		game.waitTicks(3);
		game.takeScreenshot(name);
	}

	private static void check(boolean ok, String problem) {
		if (!ok) throw new AssertionError(problem);
	}
}
