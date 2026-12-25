package com.skullcrusherk.smpost.mixin;

import com.skullcrusherk.smpost.TradeFinder;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Vanilla cancels mining every tick the attack button isn't held; don't while we mine a lectern. */
@Mixin(MultiPlayerGameMode.class)
public class MultiPlayerGameModeMixin {
	@Inject(method = "stopDestroyBlock", at = @At("HEAD"), cancellable = true)
	private void smpost$keepMining(CallbackInfo info) {
		if (TradeFinder.isBreaking()) info.cancel();
	}
}
