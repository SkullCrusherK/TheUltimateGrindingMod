package com.skullcrusherk.smpost.mixin;

import com.skullcrusherk.smpost.VillagerMemory;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Colors the glow outline by stock, or for a search. */
@Mixin(Entity.class)
public class EntityMixin {
	@Inject(method = "getTeamColor", at = @At("HEAD"), cancellable = true)
	private void smpost$stockColor(CallbackInfoReturnable<Integer> info) {
		Entity self = (Entity) (Object) this;
		if (!self.level().isClientSide()) return;
		Integer color = VillagerMemory.highlightFor(self);
		if (color != null) info.setReturnValue(color);
	}
}
