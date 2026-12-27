package com.skullcrusherk.smpost.mixin;

import com.skullcrusherk.smpost.ManualReroll;
import com.skullcrusherk.smpost.TradeFinder;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Keeps mining a lectern while the attack button isn't held, and guards one that just gave a good trade. */
@Mixin(MultiPlayerGameMode.class)
public class MultiPlayerGameModeMixin {
	@Inject(method = "stopDestroyBlock", at = @At("HEAD"), cancellable = true)
	private void smpost$keepMining(CallbackInfo info) {
		if (TradeFinder.isBreaking()) info.cancel();
	}

	@Inject(method = {"startDestroyBlock", "continueDestroyBlock"}, at = @At("HEAD"), cancellable = true)
	private void smpost$protect(BlockPos pos, Direction side, CallbackInfoReturnable<Boolean> info) {
		if (ManualReroll.isProtected(pos)) info.setReturnValue(false);
	}
}
