package io.github.schoolmcst.oxygen.features;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.schoolmcst.oxygen.Config;
import io.github.schoolmcst.oxygen.Oxygen;
import io.github.schoolmcst.oxygen.Shine;
import io.github.schoolmcst.oxygen.mixin.GameModeAccessor;
import io.github.schoolmcst.oxygen.ui.Skin;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.BlockOutlineRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;

/**
 * The line around the block you look at, in place of the game's thin black one. It glides from block to block, can have a fill, and shows how
 * far you are while you mine. {@link OutlineView} draws the same on a small island for the settings.
 */
public final class Outline {
	private Outline() { }

	public static final List<String> STYLES = List.of("Line", "Neon", "Corners", "Only fill");
	public static final int LINE = 0, NEON = 1, CORNERS = 2, FILL = 3;
	/** Where its colors come from: one that you pick, the accent of the menus, all of them, or the block. */
	public static final int ONE = 0, MENU = 1, RAINBOW = 2, BLOCK = 3;
	private static final int WRONG = 0xFFFF3B3B;

	// ---------------------------------------------------------------- how it should look

	public static int style() { return Math.floorMod(Config.integer("f.outline.style", LINE), STYLES.size()); }

	/** Whoever had chosen a color before there was more than that keeps it. */
	public static int paint() {
		int was = Config.bool("f.outline.rainbow", false) ? RAINBOW : Config.integer("f.outline.color", -1) >= 0 ? ONE : MENU;
		return Math.floorMod(Config.integer("f.outline.paint", was), 4);
	}

	static float wide() { return (float) Config.num("f.outline.wide", 3); }

	/** How much of the fill there is; a fill alone must never be nothing. */
	static float fill() { return Math.max((float) Config.num("f.outline.fill", 0.15), style() == FILL ? 0.1f : 0); }

	static boolean glides() { return Config.bool("f.outline.glide", true); }

	static boolean whole() { return Config.bool("f.outline.whole", true); }

	static boolean mines() { return Config.bool("f.outline.mine", true); }

	static float breath(double t) { return Config.bool("f.outline.breathe", false) ? (float) (0.68 + 0.32 * Math.cos(t * 2 * Math.PI / 2.4)) : 1; }

	static int chosen() { return Skin.picked("f.outline.color", 0); }

	/** The color somewhere on the block: x, y and z go from 0 to 1 across it, {@code one} is the color where there is only one. */
	static int color(int paint, int one, double x, double y, double z, double t) {
		return switch (paint) {
			case MENU -> Skin.accent((float) (0.5 + 0.5 * Math.sin(2 * Math.PI * (t * 0.13 + 0.20 * x - 0.28 * y + 0.14 * z))));
			case RAINBOW -> 0xFF000000 | Color.HSBtoRGB((float) ((t * 0.14 + 0.15 * (x + y + z)) % 1), 0.72f, 1f);
			default -> one;
		};
	}

	/** A color that can be seen in front of a block of this color. */
	static int bright(int rgb) {
		float[] c = Color.RGBtoHSB(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255, null);
		return 0xFF000000 | Color.HSBtoRGB(c[0], Math.min(0.72f, c[1] * 1.15f), Math.max(0.94f, c[2]));
	}

	/** One step of something that goes from here to there, fast at first. */
	static double near(double now, double to, double dt, double speed) {
		double v = now + (to - now) * (1 - Math.exp(-dt * speed));
		return Math.abs(to - v) < 0.0004 ? to : v;
	}

	// ---------------------------------------------------------------- what you look at

	/** Edges and boxes of its shape, where 0 and 1 are the ends of the box around all of it. */
	private record Form(BlockPos at, VoxelShape shape, BlockState state, BlockState other, float[][] edges, float[][] boxes, double[] box, int color) { }

	private static Form form;
	/** The box around it in the world, as it is drawn right now: its two corners. */
	private static final double[] now = new double[6];
	private static double there, mined, wrong;
	private static long last;
	private static boolean broken;
	private static long pretend;

	/** For the picture tests: what the clock says, until it is 0 again. */
	public static void pretend(long nanos) { pretend = nanos; }

	private static long time() { return pretend != 0 ? pretend : System.nanoTime(); }

	static void init() {
		LevelExtractionEvents.AFTER_BLOCK_OUTLINE_EXTRACTION.register((c, hit) -> {
			if (Features.OUTLINE.on()) Oxygen.guard("Block outline", () -> look(c));
			else there = 0;
		});
		LevelRenderEvents.BEFORE_BLOCK_OUTLINE.register((c, o) -> broken || !Features.OUTLINE.on());
		LevelRenderEvents.COLLECT_SUBMITS.register(c -> {
			if (Features.OUTLINE.on()) Oxygen.guard("Drawing the block outline", () -> {
				broken = true; // until it has worked, and if it doesn't the game draws its own again
				draw(c);
				broken = false;
			});
		});
	}

	private static void look(LevelExtractionContext c) {
		Minecraft mc = Minecraft.getInstance();
		BlockOutlineRenderState o = c.levelState().blockOutlineRenderState;
		long time = time();
		double dt = Math.clamp((time - last) / 1e9, 0, 0.1);
		last = time;
		if (o == null || o.shape().isEmpty() || mc.player == null) {
			there = mc.gui.hud.isHidden() ? 0 : near(there, 0, dt, 14);
			mined = 0;
			return;
		}
		ClientLevel level = c.level();
		BlockPos at = o.pos();
		BlockState s = level.getBlockState(at);
		Direction way = whole() ? half(s) : null;
		BlockState other = way == null ? null : level.getBlockState(at.relative(way));
		if (form == null || !form.at.equals(at) || form.state != s || form.other != other || form.shape != o.shape()) form = form(level, at.immutable(), s, other, way, o.shape());

		double far = 0;
		for (int i = 0; i < 3; i++) far = Math.max(far, Math.abs(now[i] + now[i + 3] - form.box[i] - form.box[i + 3]) / 2);
		boolean jump = there < 0.02 || far > 3 || !glides();
		for (int i = 0; i < 6; i++) now[i] = jump ? form.box[i] : near(now[i], form.box[i], dt, 21);
		there = near(there, 1, dt, 18);
		GameModeAccessor mode = (GameModeAccessor) mc.gameMode;
		boolean mining = mines() && mode != null && mode.oxygen$destroying() && (at.equals(mode.oxygen$at()) || way != null && at.relative(way).equals(mode.oxygen$at()));
		mined = mining ? near(mined, Math.clamp(mode.oxygen$progress(), 0f, 1f), dt, 24) : near(mined, 0, dt, 16);
		wrong = near(wrong, Config.bool("f.outline.tool", false) && s.requiresCorrectToolForDrops() && !mc.player.getMainHandItem().isCorrectToolForDrops(s) ? 1 : 0, dt, 14);
	}

	/** Where its other half is, for what takes up two blocks. */
	private static Direction half(BlockState s) {
		if (s.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)) return s.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER ? Direction.UP : Direction.DOWN;
		if (s.getBlock() instanceof BedBlock) return BedBlock.getConnectedDirection(s);
		if (s.getBlock() instanceof ChestBlock && s.hasProperty(BlockStateProperties.CHEST_TYPE) && s.getValue(BlockStateProperties.CHEST_TYPE) != ChestType.SINGLE) return ChestBlock.getConnectedDirection(s);
		return null;
	}

	private static Form form(ClientLevel level, BlockPos at, BlockState s, BlockState other, Direction way, VoxelShape shape) {
		VoxelShape all = shape;
		if (other != null && other.getBlock() == s.getBlock()) all = Shapes.or(shape, other.getShape(level, at.relative(way)).move(way.getStepX(), way.getStepY(), way.getStepZ()));
		AABB b = all.bounds();
		double[] size = {Math.max(1e-4, b.maxX - b.minX), Math.max(1e-4, b.maxY - b.minY), Math.max(1e-4, b.maxZ - b.minZ)};
		List<float[]> edges = new ArrayList<>(), boxes = new ArrayList<>();
		all.forAllEdges((x0, y0, z0, x1, y1, z1) -> edges.add(part(b, size, x0, y0, z0, x1, y1, z1)));
		all.forAllBoxes((x0, y0, z0, x1, y1, z1) -> boxes.add(part(b, size, x0, y0, z0, x1, y1, z1)));
		double[] box = {at.getX() + b.minX, at.getY() + b.minY, at.getZ() + b.minZ, at.getX() + b.maxX, at.getY() + b.maxY, at.getZ() + b.maxZ};
		return new Form(at, shape, s, other, edges.toArray(float[][]::new), boxes.toArray(float[][]::new), box, bright(s.getMapColor(level, at).col));
	}

	private static float[] part(AABB b, double[] size, double x0, double y0, double z0, double x1, double y1, double z1) {
		return new float[]{(float) ((x0 - b.minX) / size[0]), (float) ((y0 - b.minY) / size[1]), (float) ((z0 - b.minZ) / size[2]),
				(float) ((x1 - b.minX) / size[0]), (float) ((y1 - b.minY) / size[1]), (float) ((z1 - b.minZ) / size[2])};
	}

	// ---------------------------------------------------------------- drawing it

	/** What is sent to the graphics card: lines with two ends, or squares with four corners. Everything is measured from the camera. */
	private static final class Pen {
		float[] at = new float[1024];
		int[] color = new int[256];
		int n;

		void put(float x, float y, float z, int c) {
			if (n == color.length) {
				at = java.util.Arrays.copyOf(at, at.length * 2);
				color = java.util.Arrays.copyOf(color, n * 2);
			}
			at[n * 3] = x;
			at[n * 3 + 1] = y;
			at[n * 3 + 2] = z;
			color[n++] = c;
		}
	}

	private static final Identifier WHITE = Oxygen.id("textures/cosmetic/white.png");
	/** The glow of neon is wider and wider lines over each other: how much wider than the line itself, and how strong. */
	private static final float[][] GLOW = {{10, 0.045f}, {7.4f, 0.06f}, {5.4f, 0.08f}, {3.8f, 0.11f}, {2.5f, 0.16f}, {1.6f, 0.24f}};

	private static void draw(LevelSubmitContext c) {
		Form f = form;
		if (f == null || there < 0.01) return;
		CameraRenderState cam = c.levelState().cameraRenderState;
		float[] o = {(float) (now[0] - cam.pos.x), (float) (now[1] - cam.pos.y), (float) (now[2] - cam.pos.z)}, size = new float[3];
		for (int i = 0; i < 3; i++) size[i] = (float) (now[i + 3] - now[i]);
		double t = time() / 1e9 % 10000;
		float there = (float) Outline.there, breath = breath(t), screen = c.gameRenderer().gameRenderState().windowRenderState.appropriateLineWidth / 2.5f, wide = wide() * screen;
		int paint = paint(), one = paint == BLOCK ? f.color : chosen(), style = style();
		// how long half a line's thickness is in the world, one block away: lines that meet in a corner have to overlap by that much
		float reach = wide / Math.max(1, c.gameRenderer().gameRenderState().windowRenderState.height) / Math.max(0.1f, Math.abs(cam.projectionMatrix.m11()));
		PoseStack pose = c.poseStack();

		float fill = fill() * breath * there;
		Pen sides = new Pen();
		if (fill > 0.004f || mined > 0) for (float[] b : f.boxes) {
			sides(sides, b, o, size, 0.002f, 1, paint, one, t, fill);
			if (mined > 0.01) sides(sides, b, o, size, 0.0035f, (float) mined, paint, one, t, (0.24f + 0.24f * (float) mined) * there);
		}
		if (sides.n > 0) c.submitNodeCollector().submitCustomGeometry(pose, Shine.of(WHITE), (p, v) -> {
			for (int i = 0; i < sides.n; i++) v.addVertex(p, sides.at[i * 3], sides.at[i * 3 + 1], sides.at[i * 3 + 2]).setColor(sides.color[i]).setUv(i % 4 < 2 ? 0 : 1, i % 4 == 1 || i % 4 == 2 ? 1 : 0)
					.setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(p, 0, 1, 0);
		});
		if (style == FILL) return;

		float[][] edges = style == CORNERS ? corners(size) : f.edges;
		if (style == NEON) for (int i = 0; i < GLOW.length; i++) submit(c, pose, lines(edges, o, size, reach, paint, one, t, GLOW[i][1] * breath * there, 0), wide * GLOW[i][0], false);
		submit(c, pose, lines(edges, o, size, reach, paint, one, t, (style == NEON ? 1 : breath) * there, style == NEON ? 0.55f : 0), wide, !c.gameRenderer().useImprovedTransparency());
	}

	/** {@code solid}: what is behind it, like water, must not be drawn over it later. */
	private static void submit(LevelSubmitContext c, PoseStack pose, Pen l, float wide, boolean solid) {
		c.submitNodeCollector().submitCustomGeometry(pose, solid ? RenderTypes.linesTranslucent() : RenderTypes.linesTranslucentNoDepthWrite(), (p, v) -> {
			for (int i = 0; i + 1 < l.n; i += 2) {
				float x0 = l.at[i * 3], y0 = l.at[i * 3 + 1], z0 = l.at[i * 3 + 2], x1 = l.at[i * 3 + 3], y1 = l.at[i * 3 + 4], z1 = l.at[i * 3 + 5];
				float dx = x1 - x0, dy = y1 - y0, dz = z1 - z0, far = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
				if (far < 1e-5f) continue;
				end(p, v, x0, y0, z0, l.color[i], dx / far, dy / far, dz / far, wide);
				end(p, v, x1, y1, z1, l.color[i + 1], dx / far, dy / far, dz / far, wide);
			}
		});
	}

	private static void end(PoseStack.Pose p, VertexConsumer v, float x, float y, float z, int color, float dx, float dy, float dz, float wide) {
		v.addVertex(p, x, y, z).setColor(color).setNormal(p, dx, dy, dz).setLineWidth(wide);
	}

	/** Short pieces at the eight corners, as long on a slab as on a whole block. */
	static float[][] corners(float[] size) {
		float[][] all = new float[24][];
		for (int i = 0; i < 24; i++) {
			int axis = i % 3, k = i / 3;
			float[] e = {k & 1, k >> 1 & 1, k >> 2 & 1, k & 1, k >> 1 & 1, k >> 2 & 1};
			float len = Math.min(0.36f, 0.27f / Math.max(0.01f, size[axis]));
			e[axis + 3] = e[axis] == 0 ? len : 1 - len;
			all[i] = e;
		}
		return all;
	}

	private static Pen lines(float[][] edges, float[] o, float[] size, float reach, int paint, int one, double t, float much, float white) {
		Pen l = new Pen();
		for (float[] e : edges) {
			float[] a = new float[3], b = new float[3];
			float long2 = 0;
			for (int i = 0; i < 3; i++) {
				a[i] = o[i] + e[i] * size[i];
				b[i] = o[i] + e[i + 3] * size[i];
				long2 += (b[i] - a[i]) * (b[i] - a[i]);
			}
			float len = (float) Math.sqrt(long2);
			if (len < 1e-5f) continue;
			float ea = reach * length(a) / len, eb = reach * length(b) / len; // a little longer at both ends
			int n = paint == MENU || paint == RAINBOW ? Math.max(1, Math.round(len * 4)) : 1;
			for (int k = 0; k < n; k++) for (int w = 0; w < 2; w++) {
				float q = (k + w) / (float) n, real = k + w == 0 ? -ea : k + w == n ? 1 + eb : q;
				int c = tint(color(paint, one, e[0] + (e[3] - e[0]) * q, e[1] + (e[4] - e[1]) * q, e[2] + (e[5] - e[2]) * q, t), white);
				l.put(a[0] + (b[0] - a[0]) * real, a[1] + (b[1] - a[1]) * real, a[2] + (b[2] - a[2]) * real, Skin.alpha(c, much));
			}
		}
		return l;
	}

	private static float length(float[] p) { return (float) Math.sqrt(p[0] * p[0] + p[1] * p[1] + p[2] * p[2]); }

	private static int tint(int c, float white) {
		if (wrong > 0) c = Skin.mix(c, WRONG, (float) wrong);
		return white > 0 ? Skin.mix(c, 0xFFFFFFFF, white) : c;
	}

	/** The sides of a box that you can see, {@code out} away from it. {@code part} is how large a piece in their middle. */
	private static void sides(Pen pen, float[] b, float[] o, float[] size, float out, float part, int paint, int one, double t, float much) {
		if (much <= 0.004f) return;
		for (int axis = 0; axis < 3; axis++) for (int w = 0; w < 2; w++) {
			int u = (axis + 1) % 3, v = (axis + 2) % 3;
			float place = o[axis] + b[axis + 3 * w] * size[axis] + (w == 0 ? -out : out);
			if (w == 0 ? place <= 0 : place >= 0) continue; // the camera is behind it
			for (int k = 0; k < 4; k++) {
				float[] at = new float[3], q = new float[3];
				q[axis] = b[axis + 3 * w];
				at[axis] = place;
				for (int side = 0; side < 2; side++) {
					int i = side == 0 ? u : v;
					boolean high = side == 0 ? k == 1 || k == 2 : k > 1;
					float mid = (b[i] + b[i + 3]) / 2, half = (b[i + 3] - b[i]) / 2 * part;
					q[i] = high ? mid + half : mid - half;
					at[i] = o[i] + q[i] * size[i] + (part < 1 ? 0 : high ? out : -out);
				}
				pen.put(at[0], at[1], at[2], Skin.alpha(tint(color(paint, one, q[0], q[1], q[2], t), 0), much));
			}
		}
	}
}
