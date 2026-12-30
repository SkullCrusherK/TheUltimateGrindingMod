package com.skullcrusherk.smpost;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.phys.EntityHitResult;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Entry point: registers keys, events and the HUD, and passes ticks on to each feature. */
public class SMPost implements ClientModInitializer {
	public static final Logger LOGGER = LoggerFactory.getLogger("smpost");

	/** The villager the player last right-clicked, so we know whose trade screen is open. */
	private static Villager lastVillager;
	private static KeyMapping menuKey;
	private static KeyMapping pickKey;
	private static KeyMapping hudKey;
	private static KeyMapping searchKey;

	@Override
	public void onInitializeClient() {
		Config.load();
		BoxedCobwebs.register();

		KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("smpost", "main"));
		menuKey = key("menu", GLFW.GLFW_KEY_O, category);
		pickKey = key("pick", GLFW.GLFW_KEY_V, category);
		KeyMapping highlightKey = key("highlight", GLFW.GLFW_KEY_H, category);
		hudKey = key("hud", GLFW.GLFW_KEY_J, category);
		searchKey = key("search", GLFW.GLFW_KEY_K, category);

		UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (level.isClientSide()) {
				lastVillager = entity instanceof Villager villager ? villager : null;
			}
			return InteractionResult.PASS;
		});

		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			if (level.isClientSide()) {
				ChestMemory.onUse(Minecraft.getInstance(), hit.getBlockPos());
				AutoAnvil.onUse(Minecraft.getInstance(), hit.getBlockPos());
			}
			return InteractionResult.PASS;
		});

		ScreenEvents.AFTER_INIT.register((mc, screen, width, height) -> {
			ChestSearch.addBar(mc, screen, width, height);
			AutoAnvil.attach(screen);
			if (screen instanceof MerchantScreen) {
				ScreenEvents.afterExtract(screen).register((shown, graphics, mouseX, mouseY, delta) -> ManualReroll.render(graphics, shown.width, shown.height));
			}
			if (screen instanceof MerchantScreen && lastVillager != null && Job.ofFresh(lastVillager) != null) {
				Villager villager = lastVillager;
				Screens.getWidgets(screen).add(Button.builder(Component.literal("Choose trade..."), b -> {
					mc.player.closeContainer();
					mc.gui.setScreen(new TradePickerScreen(null, villager));
				}).bounds(width / 2 - 50, Math.max(2, height / 2 - 108), 100, 20).build());
			}
		});

		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("smpost", "hud"), Hud::render);

		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			while (menuKey.consumeClick()) {
				if (mc.player != null) mc.gui.setScreen(new SettingsScreen());
			}
			while (searchKey.consumeClick()) {
				if (mc.player == null) continue;
				if (Config.get().chestSearch) mc.gui.setScreen(new ChestSearchScreen());
				else say(mc, "Search is off. Turn it on in the SMPost menu.");
			}
			while (pickKey.consumeClick()) onPickKey(mc);
			while (highlightKey.consumeClick()) {
				Config.get().highlight = !Config.get().highlight;
				Config.save();
				say(mc, "Villager highlights " + (Config.get().highlight ? "on" : "off"));
			}
			while (hudKey.consumeClick()) {
				Config.get().hud = !Config.get().hud;
				Config.save();
			}

			if (mc.level == null || mc.player == null) {
				lastVillager = null;
				RestockTracker.onDisconnect();
				CureTimer.clear();
				Checklists.onDisconnect();
				ChestMemory.onDisconnect();
				VillagerMemory.onDisconnect();
				EndCities.onDisconnect();
				ChestSearch.setQuery("");
				Goals.clear();
				TradeFinder.reset();
				ManualReroll.reset();
				Brewer.reset();
				AutoAnvil.reset();
				return;
			}
			RestockTracker.tick(mc, lastVillager);
			if (lastVillager != null && !ManualReroll.isRejected() && mc.player.containerMenu instanceof MerchantMenu menu) {
				Checklists.onTrades(mc, lastVillager, menu.getOffers());
				if (mc.level.getGameTime() % 10 == 0) VillagerMemory.record(mc, lastVillager, menu.getOffers());
			}
			if (Config.get().cureTimer) CureTimer.tick(mc);
			TradeFinder.tick(mc);
			Brewer.tick(mc);
			AutoAnvil.tick(mc);
			ChestMemory.tick(mc);
			ChestSearch.tick(mc);
			EndCities.tick(mc);
			ManualReroll.tick(mc);
		});
	}

	private static KeyMapping key(String name, int code, KeyMapping.Category category) {
		return KeyMappingHelper.registerKeyMapping(
				new KeyMapping("key.smpost." + name, InputConstants.Type.KEYSYM, code, category));
	}

	private static void onPickKey(Minecraft mc) {
		if (mc.player == null) return;
		if (Brewer.isRunning()) {
			Brewer.stop(mc, "Brewing stopped. Anything still brewing is in the stands.");
		} else if (TradeFinder.isRunning()) {
			TradeFinder.stop(mc, "Rerolling stopped.");
		} else if (ManualReroll.isActive()) {
			ManualReroll.stop(mc, "Rerolling stopped.");
		} else if (mc.hitResult instanceof EntityHitResult hit && hit.getEntity() instanceof Villager villager
				&& Job.ofFresh(villager) != null) {
			mc.gui.setScreen(new TradePickerScreen(null, villager));
		} else {
			say(mc, "Look at a new villager with a job first.");
		}
	}

	/** The villager the player last right-clicked. Null if it was something else. */
	public static Villager lastVillager() {
		return lastVillager;
	}

	/** Whether the reroller and brewer should wait: the game is paused, or tabbed out with that setting off. */
	static boolean onHold(Minecraft mc) {
		return mc.isPaused() || !mc.isWindowActive() && !Config.get().rerollTabbedOut;
	}

	static String pickKeyName() {
		return pickKey.getTranslatedKeyMessage().getString();
	}

	static String hudKeyName() {
		return hudKey.getTranslatedKeyMessage().getString();
	}

	static String searchKeyName() {
		return searchKey.getTranslatedKeyMessage().getString();
	}

	static void say(Minecraft mc, String text) {
		if (mc.player != null) mc.player.sendSystemMessage(Component.literal("[SMPost] " + text));
	}
}
