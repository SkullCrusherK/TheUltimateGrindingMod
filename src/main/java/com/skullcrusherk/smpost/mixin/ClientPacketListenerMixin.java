package com.skullcrusherk.smpost.mixin;

import com.skullcrusherk.smpost.ManualReroll;
import com.skullcrusherk.smpost.Brewer;
import com.skullcrusherk.smpost.RestockTracker;
import com.skullcrusherk.smpost.SMPost;
import com.skullcrusherk.smpost.TradeFinder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundMerchantOffersPacket;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.world.inventory.MenuType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Listens to the packets we need. These points all run on the main game thread. */
@Mixin(ClientPacketListener.class)
public class ClientPacketListenerMixin {
	@Inject(method = "handleSoundEvent", at = @At("TAIL"))
	private void smpost$sound(ClientboundSoundPacket packet, CallbackInfo info) {
		RestockTracker.onSound(packet);
	}

	@Inject(method = "handleOpenScreen", cancellable = true, at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/gui/screens/MenuScreens;create(Lnet/minecraft/world/inventory/MenuType;Lnet/minecraft/client/Minecraft;ILnet/minecraft/network/chat/Component;)V"))
	private void smpost$hideScreen(ClientboundOpenScreenPacket packet, CallbackInfo info) {
		if (packet.getType() == MenuType.MERCHANT && TradeFinder.onOpenMerchant(packet.getContainerId())) info.cancel();
		else if (packet.getType() == MenuType.BREWING_STAND && Brewer.onOpen(Minecraft.getInstance(), packet.getContainerId())) info.cancel();
	}

	@Inject(method = "handleMerchantOffers", at = @At("TAIL"))
	private void smpost$offers(ClientboundMerchantOffersPacket packet, CallbackInfo info) {
		TradeFinder.onOffers(packet);
		if (!TradeFinder.isRunning()) ManualReroll.onOffers(Minecraft.getInstance(), SMPost.lastVillager(), packet);
	}
}
