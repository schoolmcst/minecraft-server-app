package io.github.schoolmcst.oxygen.features;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** Marks on the ground where it is dark enough for monsters: red ones at any time, yellow ones only at night. */
final class Light {
	private static final int FAR = 10, HIGH = 5, RED = 0xFFFF5A50, YELLOW = 0xB0FFC533;

	private record Mark(BlockPos at, boolean always) { }

	private static List<Mark> marks = List.of();
	private static int ticks;

	private Light() { }

	static void tick(Minecraft mc) {
		ClientLevel level = mc.level;
		if (level == null || mc.player == null) return;
		if (ticks++ % 8 == 0) marks = look(level, mc.player.blockPosition());
		try (Gizmos.TemporaryCollection c = mc.collectPerTickGizmos()) {
			for (Mark m : marks) {
				double x = m.at.getX(), y = m.at.getY() + 0.02, z = m.at.getZ();
				int color = m.always ? RED : YELLOW;
				Gizmos.line(new Vec3(x + 0.28, y, z + 0.28), new Vec3(x + 0.72, y, z + 0.72), color, 2.5f);
				Gizmos.line(new Vec3(x + 0.72, y, z + 0.28), new Vec3(x + 0.28, y, z + 0.72), color, 2.5f);
			}
		}
	}

	private static List<Mark> look(ClientLevel level, BlockPos you) {
		List<Mark> found = new ArrayList<>();
		BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
		for (int x = -FAR; x <= FAR; x++) for (int z = -FAR; z <= FAR; z++) {
			if (x * x + z * z > FAR * FAR) continue;
			for (int y = -HIGH; y <= HIGH; y++) {
				at.set(you.getX() + x, you.getY() + y, you.getZ() + z);
				if (level.getBrightness(LightLayer.BLOCK, at) > 0 || !free(level, at)) continue;
				BlockPos under = at.below();
				BlockState ground = level.getBlockState(under);
				if (!ground.isFaceSturdy(level, under, Direction.UP) || !free(level, at.above())) continue;
				found.add(new Mark(at.immutable(), level.getBrightness(LightLayer.SKY, at) < 8));
			}
		}
		return found;
	}

	private static boolean free(ClientLevel level, BlockPos p) {
		BlockState s = level.getBlockState(p);
		return s.getCollisionShape(level, p).isEmpty() && s.getFluidState().isEmpty();
	}
}
