package com.skullcrusherk.smpost;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Finds blocks the player could really click: close enough, with nothing in the way. */
public class Reach {
	private static final double RANGE = 4.5;
	/** Spots on a brewing stand to aim for: the rod, then the corners of its base. */
	private static final double[][] STAND_SPOTS = {{0.5, 0.5, 0.5}, {0.5, 0.85, 0.5}, {0.2, 0.1, 0.2}, {0.8, 0.1, 0.2}, {0.2, 0.1, 0.8}, {0.8, 0.1, 0.8}};
	private static final double[][] WATER_SPOTS = {{0.5, 0.8, 0.5}, {0.5, 0.4, 0.5}};

	/** Where to click a brewing stand. Null if it's too far away or behind something. */
	public static BlockHitResult stand(Minecraft mc, BlockPos pos) {
		return aim(mc, pos, STAND_SPOTS, ClipContext.Fluid.NONE);
	}

	/** Where to click the nearest water source. Null if there isn't one. */
	public static BlockHitResult water(Minecraft mc) {
		BlockPos center = mc.player.blockPosition();
		List<BlockPos> found = new ArrayList<>();
		for (BlockPos pos : BlockPos.betweenClosed(center.offset(-5, -4, -5), center.offset(5, 6, 5))) {
			FluidState fluid = mc.level.getFluidState(pos);
			if (fluid.is(FluidTags.WATER) && fluid.isSource()) found.add(pos.immutable());
		}
		found.sort(Comparator.comparingDouble(pos -> pos.distToCenterSqr(mc.player.getEyePosition())));
		for (BlockPos pos : found) {
			BlockHitResult hit = aim(mc, pos, WATER_SPOTS, ClipContext.Fluid.SOURCE_ONLY);
			if (hit != null) return hit;
		}
		return null;
	}

	private static BlockHitResult aim(Minecraft mc, BlockPos pos, double[][] spots, ClipContext.Fluid fluid) {
		LocalPlayer player = mc.player;
		Vec3 eye = player.getEyePosition();
		if (eye.distanceTo(Vec3.atCenterOf(pos)) > RANGE + 1) return null;
		for (double[] spot : spots) {
			Vec3 target = new Vec3(pos.getX() + spot[0], pos.getY() + spot[1], pos.getZ() + spot[2]);
			BlockHitResult hit = mc.level.clip(new ClipContext(eye, target, ClipContext.Block.OUTLINE, fluid, player));
			if (hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(pos) && eye.distanceTo(hit.getLocation()) <= RANGE) return hit;
		}
		return null;
	}
}
