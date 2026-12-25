package com.skullcrusherk.grindkit;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.phys.EntityHitResult;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Entry point: registers keys, events and the HUD, and passes ticks on to each feature. */
public class GrindKit implements ClientModInitializer {
	public static final Logger LOGGER = LoggerFactory.getLogger("grindkit");

	/** The villager the player last right-clicked, so we know whose trade screen is open. */
	private static Villager lastVillager;

	@Override
	public void onInitializeClient() {
		Config.load();

		KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("grindkit", "main"));
		KeyMapping pickKey = key("pick", GLFW.GLFW_KEY_V, category);
		KeyMapping highlightKey = key("highlight", GLFW.GLFW_KEY_H, category);
		KeyMapping hudKey = key("hud", GLFW.GLFW_KEY_J, category);

		UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (level.isClientSide()) {
				lastVillager = entity instanceof Villager villager ? villager : null;
			}
			return InteractionResult.PASS;
		});

		ScreenEvents.AFTER_INIT.register((mc, screen, width, height) -> {
			if (screen instanceof MerchantScreen && lastVillager != null && isFreshLibrarian(lastVillager)) {
				Villager villager = lastVillager;
				Screens.getButtons(screen).add(Button.builder(Component.literal("Choose trade..."), b -> {
					mc.player.closeContainer();
					mc.setScreen(new TradePickerScreen(villager));
				}).bounds(width / 2 - 50, Math.max(2, height / 2 - 108), 100, 20).build());
			}
		});

		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("grindkit", "hud"), Hud::render);

		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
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
				TradeFinder.reset();
				return;
			}
			RestockTracker.tick(mc, lastVillager);
			CureTimer.tick(mc);
			TradeFinder.tick(mc);
		});
	}

	private static KeyMapping key(String name, int code, KeyMapping.Category category) {
		return KeyBindingHelper.registerKeyBinding(
				new KeyMapping("key.grindkit." + name, InputConstants.Type.KEYSYM, code, category));
	}

	private static void onPickKey(Minecraft mc) {
		if (mc.player == null) return;
		if (TradeFinder.isRunning()) {
			TradeFinder.stop(mc, "Search stopped.");
		} else if (mc.hitResult instanceof EntityHitResult hit && hit.getEntity() instanceof Villager villager
				&& isFreshLibrarian(villager)) {
			mc.setScreen(new TradePickerScreen(villager));
		} else {
			say(mc, "Look at a novice librarian first.");
		}
	}

	/** Only level 1 librarians can still change their trades. */
	static boolean isFreshLibrarian(Villager villager) {
		return villager.getVillagerData().profession().is(VillagerProfession.LIBRARIAN)
				&& villager.getVillagerData().level() <= 1;
	}

	static void say(Minecraft mc, String text) {
		if (mc.player != null) mc.player.displayClientMessage(Component.literal("[GrindKit] " + text), false);
	}
}
