package io.github.schoolmcst.oxygen.cosmetics;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.LocalPlayer;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.List;

/**
 * Moves for your character. Each is a function of time that says where every part of the body is; nothing is recorded or copied from anywhere.
 * They are on your own screen, like the trails.
 */
public record Dance(String id, String name, float seconds, float view, Move move) {
	/** Goes along with a character that is about to be drawn. */
	public static final RenderStateDataKey<Step> KEY = RenderStateDataKey.create(() -> "OXYGEN dance");

	/**
	 * All angles are in degrees. The whole body: moved by {@code x} (to its right), {@code y} (up) and {@code z} (back) in blocks, then turned around itself, leaned
	 * back and rolled to its left. From the hips up: bent forward, twisted, tilted to its left. The limbs: {@code [0]} swings an arm or leg back (minus is forward and
	 * up), {@code [1]} turns it, {@code [2]} lifts it to the side, away from the body on both sides.
	 */
	public static final class Body {
		float x, y, z, turn, lean, roll, bend, twist, tilt;
		final float[] head = new float[3], right = {0, 0, 4}, left = {0, 0, 4}, rightLeg = new float[3], leftLeg = new float[3];

		private void arms(float x, float y, float z) {
			set(right, x, y, z);
			set(left, x, y, z);
		}

		private void legs(float x, float y, float z) {
			set(rightLeg, x, y, z);
			set(leftLeg, x, y, z);
		}

		private static void set(float[] a, float x, float y, float z) {
			a[0] = x;
			a[1] = y;
			a[2] = z;
		}
	}

	private interface Move { void at(float t, Body b); }

	/** One moment of a dance, and how much of it there is: it starts and ends softly. */
	public static final class Step {
		private final Body b = new Body();
		private final float part;

		Step(Dance d, float t, float part) {
			this.part = part;
			d.move.at(t, b);
		}
	}

	// ---------------------------------------------------------------- the moves

	/** A wave between -1 and 1; one round is 1 long. */
	private static float s(double x) { return (float) Math.sin(x * 2 * Math.PI); }

	private static float up(double x) { return Math.abs(s(x / 2)); }

	/** From 0 to 1, soft at both ends. */
	private static float soft(double x) {
		double t = Math.clamp(x, 0, 1);
		return (float) (t * t * (3 - 2 * t));
	}

	/** Goes from one value to the next in short jerks. */
	private static float jerk(double t, float... values) {
		int i = (int) Math.floor(t);
		return values[Math.floorMod(i - 1, values.length)] + (values[Math.floorMod(i, values.length)] - values[Math.floorMod(i - 1, values.length)]) * soft((t - i) * 4);
	}

	/** Those with {@code seconds} end by themselves, the others go on until you move. {@code view} is from where a picture of it is seen best, in degrees. */
	public static final List<Dance> ALL = List.of(
			new Dance("wave", "Wave", 2.6f, 0, (t, b) -> {
				Body.set(b.right, 0, 0, 152 + 20 * s(t * 2.3));
				Body.set(b.left, 0, 0, 10);
				b.tilt = 5;
				b.head[2] = 7 * s(t * 1.15);
			}),
			new Dance("clap", "Clap", 0, 0, (t, b) -> {
				float in = 0.5f + 0.5f * s(t * 2.6);
				b.arms(-82 - 6 * in, 10 + 24 * in, 0);
				b.y = 0.03f * up(t * 2.6);
				b.head[0] = -6 + 5 * s(t * 1.3);
				b.tilt = 4 * s(t * 0.65);
			}),
			new Dance("cheer", "Cheer", 0, 0, (t, b) -> {
				float jump = up(t * 1.7);
				b.y = 0.24f * jump;
				b.arms(-8, 0, 158 + 14 * s(t * 3.4));
				Body.set(b.rightLeg, 16 * jump, 0, 7 * jump);
				Body.set(b.leftLeg, -16 * jump, 0, 7 * jump);
				b.head[0] = -12;
				b.turn = 10 * s(t * 0.425);
			}),
			new Dance("groove", "Groove", 0, 0, (t, b) -> {
				double p = t * 0.95;
				b.x = 0.07f * s(p);
				b.y = 0.035f * up(p * 4);
				b.tilt = -9 * s(p);
				b.twist = 16 * s(p + 0.08);
				Body.set(b.right, -42 - 34 * s(p * 2), 18, 14);
				Body.set(b.left, -42 + 34 * s(p * 2), 18, 14);
				Body.set(b.rightLeg, 15 * s(p), 0, 5);
				Body.set(b.leftLeg, -15 * s(p), 0, 5);
				b.head[0] = 7 * s(p * 2 + 0.2);
				b.head[2] = 6 * s(p);
			}),
			new Dance("robot", "Robot", 0, 0, (t, b) -> {
				double p = t * 2.2;
				Body.set(b.right, jerk(p, -90, -90, 0, -172, -90, 0, 0, -45), 0, jerk(p, 4, 4, 88, 4, 4, 88, 4, 4));
				Body.set(b.left, jerk(p, 0, -90, 0, 0, -90, -172, -45, 0), 0, jerk(p, 4, 4, 88, 88, 4, 4, 4, 4));
				b.twist = jerk(p, 0, 0, 24, 24, -24, -24, 0, 0);
				b.bend = jerk(p, 0, 0, 0, 14, 0, 0, 14, 0);
				b.head[1] = jerk(p, 0, 34, 0, -34, 0, 34, -34, 0);
				b.y = 0.02f * up(p * 2);
			}),
			new Dance("spin", "Spin", 2.4f, 0, (t, b) -> {
				float in = soft(t / 0.35) * soft((2.4 - t) / 0.35);
				b.turn = 1080 * soft(t / 2.4);
				b.arms(0, 0, 4 + 84 * in);
				Body.set(b.rightLeg, -34 * in, 0, 16 * in);
				b.y = 0.05f * in;
				b.head[0] = -8 * in;
			}),
			new Dance("sit", "Sit", 0, 30, (t, b) -> {
				b.y = -0.62f;
				b.lean = 6;
				b.legs(-86, -9, 0);
				b.arms(26, 0, 14);
				b.head[0] = 3 * s(t * 0.2);
				b.head[2] = 5 * s(t * 0.13);
			}),
			new Dance("bow", "Bow", 2.4f, 42, (t, b) -> {
				float in = soft(t / 0.6) * soft((2.4 - t) / 0.6);
				b.bend = 54 * in;
				Body.set(b.right, -64 * in, 42 * in, 4);
				Body.set(b.left, 34 * in, 0, 4 + 8 * in);
				b.head[0] = 12 * in;
			}),
			new Dance("ripple", "Ripple", 0, 0, (t, b) -> {
				double p = t * 0.8;
				Body.set(b.right, 0, 0, 88 + 26 * s(p));
				Body.set(b.left, 0, 0, 88 - 26 * s(p - 0.12));
				b.tilt = -8 * s(p - 0.06);
				b.x = 0.05f * s(p);
				b.head[2] = -10 * s(p - 0.06);
				b.rightLeg[2] = b.leftLeg[2] = 5;
			}),
			new Dance("guitar", "Air guitar", 0, 0, (t, b) -> {
				Body.set(b.left, -74, -34, 46);
				Body.set(b.right, -34 + 20 * s(t * 3.2), 34, 6);
				b.bend = -9 + 12 * up(t * 1.6);
				b.head[0] = 8 + 24 * up(t * 1.6);
				b.twist = -14;
				Body.set(b.rightLeg, 8, 0, 14);
				Body.set(b.leftLeg, -10, 0, 14);
				b.y = -0.03f;
			}),
			new Dance("floor", "Floor spin", 0, 18, (t, b) -> {
				b.lean = 76;
				b.y = 0.26f;
				b.z = -1.05f;
				b.turn = -430 * t;
				Body.set(b.rightLeg, -48 + 26 * s(t * 1.2), 0, 30);
				Body.set(b.leftLeg, -48 - 26 * s(t * 1.2), 0, 30);
				b.arms(-20, 0, 64);
				b.head[0] = 34;
			}),
			new Dance("jacks", "Star jumps", 0, 0, (t, b) -> {
				float out = 0.5f - 0.5f * (float) Math.cos(t * 1.5 * 2 * Math.PI);
				b.y = 0.17f * up(t * 3);
				b.arms(0, 0, 8 + 158 * out);
				b.legs(0, 0, 2 + 22 * out);
			}),
			new Dance("pushups", "Push-ups", 0, 64, (t, b) -> {
				float high = 0.5f + 0.5f * s(t * 0.75), a = 9 + 17 * high;
				b.lean = a - 90;
				b.y = 0.10f;
				b.z = 0.75f;
				b.arms(a - 90, 0, 6 + 62 * (1 - high));
				b.head[0] = -26;
			}),
			new Dance("waddle", "Waddle", 0, 0, (t, b) -> {
				double p = t * 1.5;
				b.roll = 10 * s(p);
				b.y = 0.05f * up(p * 2);
				b.arms(8 * s(p * 2), 0, 38 + 8 * s(p * 2));
				b.rightLeg[0] = 26 * s(p);
				b.leftLeg[0] = -26 * s(p);
				b.head[2] = -8 * s(p);
				b.turn = 14 * s(p / 4);
			}),
			new Dance("zombie", "Zombie", 0, 34, (t, b) -> {
				double p = t * 0.7;
				Body.set(b.right, -92 + 7 * s(p * 2), 4, 0);
				Body.set(b.left, -84 - 7 * s(p * 2 + 0.2), 4, 0);
				b.roll = 5 * s(p);
				b.bend = 8;
				b.rightLeg[0] = 20 * s(p);
				b.leftLeg[0] = -20 * s(p);
				Body.set(b.head, 6, 10 * s(p / 2), 16);
			}),
			new Dance("stars", "Stargaze", 0, 64, (t, b) -> {
				b.lean = 90;
				b.y = 0.13f;
				b.z = -0.9f;
				b.arms(-196, 0, 28);
				Body.set(b.rightLeg, -14 + 3 * s(t * 0.5), 0, -7);
				b.head[0] = 8;
				b.head[2] = 5 * s(t * 0.1);
			}));

	public static Dance find(String id) {
		for (Dance d : ALL) if (d.id.equals(id)) return d;
		return null;
	}

	/** For the menus, where it goes on and on. {@code t} is in seconds. */
	public Step loop(float t) { return new Step(this, seconds == 0 ? t : t % (seconds + 0.5f) > seconds ? 0 : t % (seconds + 0.5f), 1); }

	// ---------------------------------------------------------------- on a character

	/** Before anything of the character is drawn, with its feet where the pose is. */
	public static void place(Step s, PoseStack pose) {
		Body b = s.b;
		float k = s.part;
		pose.translate(0, b.y * k, 0);
		if (b.turn != 0) pose.rotate(Axis.YP.rotationDegrees((float) Math.IEEEremainder(b.turn, 360) * k));
		pose.translate(b.x * k, 0, b.z * k);
		if (b.lean != 0) pose.rotate(Axis.XP.rotationDegrees(b.lean * k));
		if (b.roll != 0) pose.rotate(Axis.ZP.rotationDegrees(b.roll * k));
	}

	private static final Quaternionf NOTHING = new Quaternionf();

	/** After the game has put the parts of the body where it wants them. */
	public static void pose(HumanoidModel<?> m, Step s) {
		Body b = s.b;
		Quaternionf hips = new Quaternionf().rotationZYX(rad(b.tilt), rad(b.twist), rad(b.bend));
		part(m.body, hips, 0, 0, 0, s.part);
		part(m.head, hips, b.head[0], b.head[1], b.head[2], s.part);
		part(m.rightArm, hips, b.right[0], -b.right[1], b.right[2], s.part);
		part(m.leftArm, hips, b.left[0], b.left[1], -b.left[2], s.part);
		part(m.rightLeg, NOTHING, b.rightLeg[0], -b.rightLeg[1], b.rightLeg[2], s.part);
		part(m.leftLeg, NOTHING, b.leftLeg[0], b.leftLeg[1], -b.leftLeg[2], s.part);
	}

	private static float rad(float deg) { return (float) Math.toRadians(deg); }

	/** Everything above the hips, which are 12 below the neck, moves along with them. */
	private static void part(ModelPart p, Quaternionf hips, float x, float y, float z, float k) {
		Vector3f at = hips.transform(new Vector3f(p.x, p.y - 12, p.z)).add(0, 12, 0);
		Vector3f a = new Quaternionf(hips).mul(new Quaternionf().rotationZYX(rad(z), rad(y), rad(x))).getEulerAnglesZYX(new Vector3f());
		p.x += (at.x - p.x) * k;
		p.y += (at.y - p.y) * k;
		p.z += (at.z - p.z) * k;
		p.xRot += (a.x - p.xRot) * k;
		p.yRot += (a.y - p.yRot) * k;
		p.zRot += (a.z - p.zRot) * k;
	}

	// ---------------------------------------------------------------- you, in a world

	private static final float SOFT = 0.22f;
	private static Dance now;
	private static float start, end;
	private static CameraType before;

	public static Dance now() { return now; }

	public static void play(Minecraft mc, Dance d) {
		LocalPlayer p = mc.player;
		if (p == null || !free(p)) return;
		if (now == null) before = mc.options.getCameraType();
		now = d;
		start = p.tickCount;
		end = Float.MAX_VALUE;
		mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
	}

	private static boolean free(LocalPlayer p) {
		return p.isAlive() && !p.isPassenger() && !p.isSleeping() && !p.isInWater() && !p.isFallFlying() && !p.isSpectator() && !p.isUsingItem() && p.hurtTime == 0;
	}

	/** It stops as soon as you do anything else. */
	public static void tick(Minecraft mc) {
		LocalPlayer p = mc.player;
		if (now == null) return;
		if (p == null) {
			now = null;
			return;
		}
		boolean keys = mc.options.keyUp.isDown() || mc.options.keyDown.isDown() || mc.options.keyLeft.isDown() || mc.options.keyRight.isDown() || mc.options.keyJump.isDown()
				|| mc.options.keyShift.isDown() || mc.options.keyAttack.isDown() || mc.options.keyUse.isDown();
		if (end == Float.MAX_VALUE && (keys || !free(p) || now.seconds > 0 && p.tickCount - start >= (now.seconds - SOFT) * 20)) {
			end = p.tickCount;
			if (mc.options.getCameraType() == CameraType.THIRD_PERSON_FRONT && before != null) mc.options.setCameraType(before);
			before = null;
		}
		if (p.tickCount - end > SOFT * 20) now = null;
	}

	/** What you do at this moment; {@code age} is your age in ticks, with the part of the tick that has gone by. */
	public static Step yours(float age) {
		if (now == null) return null;
		float t = (age - start) / 20, part = Math.min(1, t / SOFT);
		if (end != Float.MAX_VALUE) part = Math.min(part, 1 - (age - end) / 20 / SOFT);
		return part <= 0 ? null : new Step(now, Math.max(0, t), soft(part));
	}
}
