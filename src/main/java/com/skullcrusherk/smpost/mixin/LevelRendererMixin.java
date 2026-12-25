package com.skullcrusherk.smpost.mixin;

import com.skullcrusherk.smpost.Config;
import com.skullcrusherk.smpost.MiningColors;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.state.LevelRenderState;
import net.minecraft.gizmos.Gizmos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Swaps the block-breaking cracks for a colored overlay. */
@Mixin(LevelRenderer.class)
public class LevelRendererMixin {
	@Inject(method = "extractBlockDestroyAnimation", at = @At("TAIL"))
	private void smpost$miningColors(Camera camera, LevelRenderState state, CallbackInfo info) {
		if (!Config.get().miningColors || state.blockBreakingRenderStates.isEmpty()) return;
		try (Gizmos.TemporaryCollection ignored = ((LevelRenderer) (Object) this).collectPerFrameGizmos()) {
			state.blockBreakingRenderStates.forEach(block -> MiningColors.draw(block.blockPos, block.progress));
		}
		state.blockBreakingRenderStates.clear();
	}
}
