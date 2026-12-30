package com.skullcrusherk.smpost.mixin;

import com.skullcrusherk.smpost.BoxedCobwebs;
import net.minecraft.client.renderer.block.BlockStateModelSet;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Swaps in the boxed cobweb model. */
@Mixin(BlockStateModelSet.class)
public class BlockStateModelSetMixin {
	@Inject(method = "get", at = @At("HEAD"), cancellable = true)
	private void smpost$boxCobwebs(BlockState state, CallbackInfoReturnable<BlockStateModel> info) {
		if (!state.is(Blocks.COBWEB)) return;
		BlockStateModel model = BoxedCobwebs.model();
		if (model != null) info.setReturnValue(model);
	}
}
