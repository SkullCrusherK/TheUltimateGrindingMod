package com.skullcrusherk.smpost;

import net.fabricmc.fabric.api.client.model.loading.v1.ExtraModelKey;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.model.loading.v1.SimpleUnbakedExtraModel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.resources.Identifier;

/** Cobwebs with an outline around the block, so it's clear who's inside one. */
public class BoxedCobwebs {
	private static final ExtraModelKey<BlockStateModel> KEY = ExtraModelKey.create(() -> "smpost boxed cobweb");

	public static void register() {
		ModelLoadingPlugin.register(context -> context.addModel(KEY,
				SimpleUnbakedExtraModel.blockStateModel(Identifier.fromNamespaceAndPath("smpost", "block/boxed_cobweb"))));
	}

	/** The model to use instead of the normal one, or null to leave it alone. */
	public static BlockStateModel model() {
		return Config.get().boxedCobwebs ? Minecraft.getInstance().getModelManager().getModel(KEY) : null;
	}

	public static void set(boolean on) {
		Config.get().boxedCobwebs = on;
		// Webs that are already drawn need to be drawn again.
		Minecraft.getInstance().levelExtractor.allChanged();
	}
}
