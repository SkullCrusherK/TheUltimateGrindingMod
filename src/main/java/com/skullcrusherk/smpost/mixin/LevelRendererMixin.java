package com.skullcrusherk.smpost.mixin;

import com.skullcrusherk.smpost.ChestSearch;
import com.skullcrusherk.smpost.Config;
import com.skullcrusherk.smpost.EndCities;
import com.skullcrusherk.smpost.MiningColors;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.gizmos.Gizmos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Swaps the block-breaking cracks for a colored overlay, and draws search results and End city markers. */
@Mixin(LevelRenderer.class)
public class LevelRendererMixin {
	@Inject(method = "extractBlockDestroyAnimation", at = @At("TAIL"))
	private void smpost$overlays(Camera camera, LevelRenderState state, CallbackInfo info) {
		boolean mining = Config.get().miningColors && !state.blockBreakingRenderStates.isEmpty();
		if (!mining && !ChestSearch.isActive() && !EndCities.isActive()) return;
		try (Gizmos.TemporaryCollection ignored = ((LevelRenderer) (Object) this).collectPerFrameGizmos()) {
			ChestSearch.draw();
			EndCities.draw(camera);
			if (mining) state.blockBreakingRenderStates.forEach(block -> MiningColors.draw(block.blockPos(), block.progress()));
		}
		if (mining) state.blockBreakingRenderStates.clear();
	}
}
