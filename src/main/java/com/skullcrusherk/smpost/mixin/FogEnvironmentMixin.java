package com.skullcrusherk.smpost.mixin;

import com.skullcrusherk.smpost.Config;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.environment.AtmosphericFogEnvironment;
import net.minecraft.client.renderer.fog.environment.LavaFogEnvironment;
import net.minecraft.client.renderer.fog.environment.PowderedSnowFogEnvironment;
import net.minecraft.client.renderer.fog.environment.WaterFogEnvironment;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Pushes fog out of sight. Blindness and darkness have their own classes, so they're left alone. */
@Mixin({AtmosphericFogEnvironment.class, LavaFogEnvironment.class, PowderedSnowFogEnvironment.class, WaterFogEnvironment.class})
public class FogEnvironmentMixin {
	@Inject(method = "setupFog", at = @At("TAIL"))
	private void smpost$clearFog(FogData fog, Camera camera, ClientLevel level, float renderDistance, DeltaTracker delta, CallbackInfo info) {
		Object self = this;
		Config config = Config.get();
		boolean clear;
		if (self instanceof WaterFogEnvironment) clear = config.clearWater;
		else if (self instanceof LavaFogEnvironment) clear = config.clearLava;
		else if (self instanceof PowderedSnowFogEnvironment) clear = config.clearPowderSnow;
		else clear = config.clearNether && level.dimension() == Level.NETHER;
		if (!clear) return;

		fog.environmentalStart = 100000.0F;
		fog.environmentalEnd = 100100.0F;
		fog.skyEnd = Math.max(fog.skyEnd, renderDistance);
		fog.cloudEnd = Math.max(fog.cloudEnd, renderDistance);
	}
}
