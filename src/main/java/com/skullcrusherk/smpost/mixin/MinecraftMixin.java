package com.skullcrusherk.smpost.mixin;

import com.skullcrusherk.smpost.RestockTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Turns on the vanilla glow outline, which shows through walls, for tracked villagers. */
@Mixin(Minecraft.class)
public class MinecraftMixin {
	@Inject(method = "shouldEntityAppearGlowing", at = @At("HEAD"), cancellable = true)
	private void smpost$glow(Entity entity, CallbackInfoReturnable<Boolean> info) {
		if (RestockTracker.highlightFor(entity) != null) info.setReturnValue(true);
	}
}
