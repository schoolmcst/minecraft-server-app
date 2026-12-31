package io.github.schoolmcst.oxygen.features;

import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;

/** Hits in a row without being hit back. */
public final class Combo {
	private Combo() { }

	private static LivingEntity target;
	private static int waiting, idle, lastHurt, combo;
	private static double far;
	private static long hitAt;

	static void init() {
		AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (player == Minecraft.getInstance().player && entity instanceof LivingEntity e) {
				target = e;
				waiting = 12;
				var eye = player.getEyePosition();
				var box = e.getBoundingBox();
				far = eye.distanceTo(new net.minecraft.world.phys.Vec3(Math.clamp(eye.x, box.minX, box.maxX), Math.clamp(eye.y, box.minY, box.maxY), Math.clamp(eye.z, box.minZ, box.maxZ)));
				hitAt = System.currentTimeMillis();
			}
			return InteractionResult.PASS;
		});
	}

	static void tick(Minecraft mc) {
		if (mc.player == null) {
			combo = 0;
			target = null;
			return;
		}
		if (mc.player.hurtTime > lastHurt) combo = 0;
		lastHurt = mc.player.hurtTime;
		if (waiting > 0) {
			waiting--;
			// A victim turns red (hurtTime starts at its highest) only when the hit really landed.
			if (target != null && target.hurtTime >= 9) {
				combo++;
				idle = 0;
				waiting = 0;
			}
		}
		if (++idle > 70) combo = 0;
	}

	static int count() { return combo; }

	/** How far away the last one you hit was; null when that was a while ago. */
	static Double reach() { return System.currentTimeMillis() - hitAt > 3000 ? null : far; }
}
