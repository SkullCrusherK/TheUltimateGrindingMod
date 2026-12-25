package com.skullcrusherk.smpost;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Colors a block from green to red as it breaks. Drawn like any other block, so walls still hide it. */
public class MiningColors {
	private static final int LAST_STAGE = 9;

	public static void draw(BlockPos pos, int stage) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) return;
		VoxelShape shape = mc.level.getBlockState(pos).getShape(mc.level, pos);
		AABB box = (shape.isEmpty() ? new AABB(0, 0, 0, 1, 1, 1) : shape.bounds()).move(pos).inflate(0.004);

		int color = color(Math.clamp(stage, 0, LAST_STAGE) / (float) LAST_STAGE);
		Gizmos.cuboid(box, GizmoStyle.strokeAndFill(0xFF000000 | color, 3.0F, 0x80000000 | color));
	}

	/** 0 is green, halfway is yellow, 1 is red. */
	static int color(float progress) {
		int red = Math.round(255 * Math.min(1, progress * 2));
		int green = Math.round(255 * Math.min(1, (1 - progress) * 2));
		return red << 16 | green << 8 | 0x20;
	}
}
