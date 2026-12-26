package com.skullcrusherk.smpost.mixin;

import com.skullcrusherk.smpost.Brewer;
import com.skullcrusherk.smpost.Config;
import com.skullcrusherk.smpost.TradeFinder;
import com.skullcrusherk.smpost.VillagerMemory;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Keeps the trade finder and brewer going when tabbed out, and turns on the vanilla glow outline, which shows through walls, for tracked villagers. */
@Mixin(Minecraft.class)
public class MinecraftMixin {
	@Inject(method = "pauseGame", at = @At("HEAD"), cancellable = true)
	private void smpost$keepSearching(boolean pauseOnly, CallbackInfo info) {
		// Only when the game pauses itself for losing focus. Escape still works.
		boolean tabbedOut = !((Minecraft) (Object) this).isWindowActive();
		if (tabbedOut && (TradeFinder.isRunning() || Brewer.isRunning()) && Config.get().rerollTabbedOut) info.cancel();
	}

	@Inject(method = "shouldEntityAppearGlowing", at = @At("HEAD"), cancellable = true)
	private void smpost$glow(Entity entity, CallbackInfoReturnable<Boolean> info) {
		if (VillagerMemory.highlightFor(entity) != null) info.setReturnValue(true);
	}
}
