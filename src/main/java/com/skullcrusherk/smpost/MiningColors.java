package com.skullcrusherk.smpost;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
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
		if (box.contains(mc.gameRenderer.getMainCamera().position())) {
			drawInside(box.deflate(0.02), color);
			return;
		}
		Gizmos.cuboid(box, GizmoStyle.strokeAndFill(0xFF000000 | color, 3.0F, 0x80000000 | color));
	}

	/** From inside the block, like when you're stuck in a cobweb: color the walls around you, but keep them see-through. */
	private static void drawInside(AABB box, int color) {
		GizmoStyle fill = GizmoStyle.fill(0x48000000 | color);
		Gizmos.cuboid(box, GizmoStyle.stroke(0xFF000000 | color, 4.0F));
		for (Direction side : Direction.values()) {
			Vec3[] corners = new Vec3[4];
			for (int i = 0; i < 4; i++) {
				boolean first = i == 1 || i == 2;
				boolean second = i >= 2;
				boolean far = side.getAxisDirection() == Direction.AxisDirection.POSITIVE;
				corners[i] = switch (side.getAxis()) {
					case X -> new Vec3(far ? box.maxX : box.minX, first ? box.maxY : box.minY, second ? box.maxZ : box.minZ);
					case Y -> new Vec3(first ? box.maxX : box.minX, far ? box.maxY : box.minY, second ? box.maxZ : box.minZ);
					case Z -> new Vec3(first ? box.maxX : box.minX, second ? box.maxY : box.minY, far ? box.maxZ : box.minZ);
				};
			}
			// Both ways around, since the game only draws the side that faces out.
			Gizmos.rect(corners[0], corners[1], corners[2], corners[3], fill);
			Gizmos.rect(corners[3], corners[2], corners[1], corners[0], fill);
		}
	}

	/** 0 is green, halfway is yellow, 1 is red. */
	static int color(float progress) {
		int red = Math.round(255 * Math.min(1, progress * 2));
		int green = Math.round(255 * Math.min(1, (1 - progress) * 2));
		return red << 16 | green << 8 | 0x20;
	}
}
