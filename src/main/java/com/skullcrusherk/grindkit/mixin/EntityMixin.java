package com.skullcrusherk.grindkit.mixin;

import com.skullcrusherk.grindkit.RestockTracker;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Colors the glow outline by stock. */
@Mixin(Entity.class)
public class EntityMixin {
	@Inject(method = "getTeamColor", at = @At("HEAD"), cancellable = true)
	private void grindkit$stockColor(CallbackInfoReturnable<Integer> info) {
		Entity self = (Entity) (Object) this;
		if (!self.level().isClientSide()) return;
		RestockTracker.Stock stock = RestockTracker.highlightFor(self);
		if (stock != null) info.setReturnValue(stock.color);
	}
}
