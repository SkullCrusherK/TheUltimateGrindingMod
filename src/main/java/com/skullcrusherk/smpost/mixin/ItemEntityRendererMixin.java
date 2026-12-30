package com.skullcrusherk.smpost.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.skullcrusherk.smpost.BigItems;
import net.fabricmc.fabric.api.client.rendering.v1.FabricRenderState;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.ItemEntityRenderer;
import net.minecraft.client.renderer.entity.state.ItemEntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.entity.item.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Draws chosen dropped items bigger. They grow up from the ground, so they don't sink into it. */
@Mixin(ItemEntityRenderer.class)
public class ItemEntityRendererMixin {
	@Unique
	private static final RenderStateDataKey<Float> SMPOST$SCALE = RenderStateDataKey.create(() -> "smpost item size");

	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/item/ItemEntity;Lnet/minecraft/client/renderer/entity/state/ItemEntityRenderState;F)V", at = @At("TAIL"))
	private void smpost$readSize(ItemEntity entity, ItemEntityRenderState state, float delta, CallbackInfo info) {
		((FabricRenderState) state).setData(SMPOST$SCALE, BigItems.scaleOf(entity.getItem().getItem()));
	}

	@Inject(method = "submit(Lnet/minecraft/client/renderer/entity/state/ItemEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
			at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V", shift = At.Shift.AFTER))
	private void smpost$resize(ItemEntityRenderState state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera, CallbackInfo info) {
		float scale = ((FabricRenderState) state).getDataOrDefault(SMPOST$SCALE, 1.0F);
		if (scale != 1.0F) pose.scale(scale, scale, scale);
	}
}
