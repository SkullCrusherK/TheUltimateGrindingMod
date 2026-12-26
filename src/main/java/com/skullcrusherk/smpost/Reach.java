package com.skullcrusherk.smpost;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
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

	/** Where to click any block. Null if it's too far away or behind something. */
	public static BlockHitResult block(Minecraft mc, BlockPos pos) {
		List<double[]> spots = new ArrayList<>();
		double[] parts = {0.5, 0.1, 0.9};
		for (AABB box : mc.level.getBlockState(pos).getShape(mc.level, pos).toAabbs()) {
			for (double y : parts) {
				for (double x : parts) {
					for (double z : parts) {
						spots.add(new double[] {box.minX + box.getXsize() * x, box.minY + box.getYsize() * y, box.minZ + box.getZsize() * z});
					}
				}
			}
		}
		return aim(mc, pos, spots.toArray(double[][]::new), ClipContext.Fluid.NONE);
	}

	/** What to click to place a block here: the floor, or else a wall next to it. Null if none of them can be seen. */
	public static BlockHitResult toPlace(Minecraft mc, BlockPos pos) {
		Vec3 eye = mc.player.getEyePosition();
		double[] parts = {0.5, 0.15, 0.85};
		for (Direction side : Direction.values()) { // starts with down
			BlockPos next = pos.relative(side);
			// Clicking things like trapdoors would use them instead.
			if (side != Direction.DOWN && !mc.level.getBlockState(next).isCollisionShapeFullBlock(mc.level, next)) continue;
			for (double a : parts) {
				for (double b : parts) {
					double edge = side.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1.01 : -0.01;
					Vec3 target = switch (side.getAxis()) {
						case X -> new Vec3(pos.getX() + edge, pos.getY() + a, pos.getZ() + b);
						case Y -> new Vec3(pos.getX() + a, pos.getY() + edge, pos.getZ() + b);
						case Z -> new Vec3(pos.getX() + a, pos.getY() + b, pos.getZ() + edge);
					};
					BlockHitResult hit = mc.level.clip(new ClipContext(eye, target, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, mc.player));
					if (hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(next) && hit.getDirection() == side.getOpposite()
							&& eye.distanceTo(hit.getLocation()) <= RANGE) return hit;
				}
			}
		}
		return null;
	}

	/** Whether any part of an entity can be seen, with no block in the way. */
	public static boolean canSee(Minecraft mc, Entity entity) {
		Vec3 eye = mc.player.getEyePosition();
		AABB box = entity.getBoundingBox();
		for (double y : new double[] {0.9, 0.6, 0.3}) {
			for (double x : new double[] {0.5, 0.1, 0.9}) {
				for (double z : new double[] {0.5, 0.1, 0.9}) {
					Vec3 target = new Vec3(box.minX + box.getXsize() * x, box.minY + box.getYsize() * y, box.minZ + box.getZsize() * z);
					if (mc.level.clip(new ClipContext(eye, target, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, mc.player)).getType() == HitResult.Type.MISS) return true;
				}
			}
		}
		return false;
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
