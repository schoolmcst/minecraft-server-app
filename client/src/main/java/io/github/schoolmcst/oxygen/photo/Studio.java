package io.github.schoolmcst.oxygen.photo;

import io.github.schoolmcst.oxygen.cosmetics.Dance;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.item.ItemStack;

/**
 * What the photo mode changes while it is open. All of it is only on your own screen: how your character stands, the time of day, the rain.
 * The view is the game's own one from the front (F5). It can go a little lower, so that all of you is in the picture, but nowhere else.
 */
public final class Studio {
	private Studio() { }

	static boolean on;
	static Dance pose;
	/** How far you are turned away from the camera, in degrees, and how much lower or higher it is, in blocks. */
	static float turn, height = -0.55f;
	static final float LOW = -1.2f, HIGH = 0.3f, WIDE = 0.75f, NEAR = 6;
	private static float closer = 1.25f, shown = 1;
	/** In ticks of a day, or -1 for the real one. */
	static int time = -1;
	static boolean clear, lamp, eyes = true, armor = true, hands = true;

	private static boolean hid;
	private static CameraType before;
	private static float since = Float.NaN;
	private static long last = System.nanoTime();

	static void start(Minecraft mc) {
		if (on) return;
		Dance d = Dance.now();
		if (d != null) { // a picture of what you are just doing
			pose = d;
			Dance.stop(mc);
		}
		on = true;
		shown = 1;
		since = Float.NaN;
		before = mc.options.getCameraType();
		mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
		hid = !mc.gui.hud.isHidden();
		if (hid) mc.gui.hud.toggle();
	}

	static void stop(Minecraft mc) {
		if (!on) return;
		on = false;
		if (before != null && mc.options.getCameraType() == CameraType.THIRD_PERSON_FRONT) mc.options.setCameraType(before);
		if (hid && mc.gui.hud.isHidden()) mc.gui.hud.toggle();
	}

	static void pose(Dance d) {
		pose = pose == d ? null : d;
		since = Float.NaN;
	}

	static float near() { return closer; }

	static void near(float v) { closer = Math.clamp(v, WIDE, NEAR); }

	// ---------------------------------------------------------------- for the game

	/** How many times closer everything is. */
	public static float closer() {
		long t = System.nanoTime();
		float dt = Math.min(0.1f, (t - last) / 1e9f);
		last = t;
		if (!on) return 1;
		shown += (closer - shown) * (1 - (float) Math.exp(-14 * dt));
		return shown;
	}

	/** How much higher the camera is than your eyes. */
	public static float lift() { return on ? height : 0; }

	/** The time of day that is shown, or -1. */
	public static int time() { return on ? time : -1; }

	public static boolean clear() { return on && clear; }

	/** What you do at this moment, or null. */
	public static Dance.Step step(float age) {
		if (!on || pose == null) return null;
		if (Float.isNaN(since)) since = age;
		return pose.step((age - since) / 20, Math.min(1, (age - since) / 5 + 0.05f));
	}

	public static boolean on() { return on; }

	/** You, just before you are drawn. */
	public static void dress(Avatar who, AvatarRenderState s, float partial) {
		if (!on || !(who instanceof LocalPlayer p) || p != Minecraft.getInstance().player) return;
		float away = Mth.wrapDegrees(turn);
		s.bodyRot = p.getViewYRot(partial) + away;
		s.yRot = eyes ? Math.clamp(-away, -72, 72) : 0;
		s.xRot = eyes && Math.abs(away) < 110 ? p.getViewXRot(partial) : 0;
		s.nameTag = null;
		if (lamp) s.lightCoords = 0xF000F0;
		if (!armor) {
			s.headEquipment = s.chestEquipment = s.legsEquipment = s.feetEquipment = ItemStack.EMPTY;
			s.headItem.clear();
			s.wornHeadType = null;
		}
		if (!hands) {
			s.rightHandItemState.clear();
			s.leftHandItemState.clear();
			s.rightHandItemStack = s.leftHandItemStack = ItemStack.EMPTY;
			s.rightArmPose = s.leftArmPose = HumanoidModel.ArmPose.EMPTY;
		}
	}
}
