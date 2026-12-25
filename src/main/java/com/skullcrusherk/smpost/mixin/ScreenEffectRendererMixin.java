package com.skullcrusherk.smpost.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.skullcrusherk.smpost.Config;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Hides the watery texture drawn over the screen while swimming. */
@Mixin(ScreenEffectRenderer.class)
public class ScreenEffectRendererMixin {
	@Inject(method = "renderWater", at = @At("HEAD"), cancellable = true)
	private static void smpost$clearWater(Minecraft minecraft, PoseStack pose, MultiBufferSource buffers, CallbackInfo info) {
		if (Config.get().clearWater) info.cancel();
	}
}
