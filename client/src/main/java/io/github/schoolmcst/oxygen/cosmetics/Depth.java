package io.github.schoolmcst.oxygen.cosmetics;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.schoolmcst.oxygen.Config;
import io.github.schoolmcst.oxygen.Oxygen;
import io.github.schoolmcst.oxygen.features.Features;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.entity.player.PlayerModelType;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The second layer of a skin (hair, jacket, sleeves, trousers) with real depth. The game draws it as a thin shell around the body. Here every painted
 * spot stands out further, and where the paint ends there is a side down to the body, in the color of that spot.
 */
public final class Depth {
	private Depth() { }

	private static final int HAT = 0, JACKET = 1, RIGHT_SLEEVE = 2, LEFT_SLEEVE = 3, RIGHT_LEG = 4, LEFT_LEG = 5;
	/** How far each part stands out, in spots of the skin. No two the same: where they meet, surfaces in one plane would flicker. */
	private static final float[] OUT = {0.82f, 0.50f, 0.46f, 0.46f, 0.42f, 0.42f};

	/** What of somebody stands out in this frame; null where nothing does. */
	public record Now(Mesh[] parts) { }

	public static final RenderStateDataKey<Now> KEY = RenderStateDataKey.create(() -> "OXYGEN depth");

	// ---------------------------------------------------------------- which spots are painted

	/** One bit for each of the 64 by 64 spots. */
	private static final Map<Identifier, long[]> PAINT = new ConcurrentHashMap<>();
	private static final long[] NOTHING = {};

	/** The game got a skin. This may be on another thread. */
	public static void found(Identifier picture, NativeImage i) {
		if (i.getWidth() != 64 || i.getHeight() != 64) return; // capes come this way too
		long[] rows = new long[64];
		for (int y = 0; y < 64; y++) for (int x = 0; x < 64; x++) if ((i.getPixel(x, y) >>> 24) > 25) rows[y] |= 1L << x;
		PAINT.put(picture, rows);
	}

	/** The skins that come with the game are in its own files. */
	private static long[] paint(Identifier picture) {
		long[] p = PAINT.get(picture);
		if (p != null) return p;
		if (!picture.getPath().startsWith("textures/")) return NOTHING; // not here yet
		PAINT.put(picture, NOTHING);
		Minecraft.getInstance().getResourceManager().getResource(picture).ifPresent(r -> {
			try (InputStream in = r.open(); NativeImage i = NativeImage.read(in)) {
				found(picture, i);
			} catch (Exception e) {
				Oxygen.LOG.debug("No depth for {}", picture, e);
			}
		});
		return PAINT.get(picture);
	}

	// ---------------------------------------------------------------- building it

	/** Squares with four corners each: three numbers for the place, two for the spot of the skin, and one direction for the whole square. */
	public record Mesh(float[] at, float[] uv, float[] way, int[] color) { }

	private record Box(int u, int v, int w, int h, int d, float x, float y, float z) {
		/** A point on one of the six sides, {@code s} and {@code t} spots from its corner on the skin, with the box {@code out} larger all around. */
		float[] point(int side, float s, float t, float out) {
			float x0 = x - out, y0 = y - out, z0 = z - out, x1 = x + w + out, y1 = y + h + out, z1 = z + d + out;
			float across = s / wide(side), down = t / high(side);
			return switch (side) {
				case 0 -> new float[]{x0 + (x1 - x0) * across, y0, z1 - (z1 - z0) * down};
				case 1 -> new float[]{x0 + (x1 - x0) * across, y1, z1 - (z1 - z0) * down};
				case 2 -> new float[]{x0, y0 + (y1 - y0) * down, z1 - (z1 - z0) * across};
				case 3 -> new float[]{x0 + (x1 - x0) * across, y0 + (y1 - y0) * down, z0};
				case 4 -> new float[]{x1, y0 + (y1 - y0) * down, z0 + (z1 - z0) * across};
				default -> new float[]{x1 - (x1 - x0) * across, y0 + (y1 - y0) * down, z1};
			};
		}

		int wide(int side) { return side == 2 || side == 4 ? d : w; }

		int high(int side) { return side < 2 ? d : h; }

		int left(int side) { return u + switch (side) { case 0, 3 -> d; case 1, 4 -> d + w; case 5 -> 2 * d + w; default -> 0; }; }

		int top(int side) { return side < 2 ? v : v + d; }
	}

	private static final float[][] WAY = {{0, -1, 0}, {0, 1, 0}, {-1, 0, 0}, {0, 0, -1}, {1, 0, 0}, {0, 0, 1}};

	private static Box box(int part, boolean slim) {
		int arm = slim ? 3 : 4;
		return switch (part) {
			case HAT -> new Box(32, 0, 8, 8, 8, -4, -8, -4);
			case JACKET -> new Box(16, 32, 8, 12, 4, -4, 0, -2);
			case RIGHT_SLEEVE -> new Box(40, 32, arm, 12, 4, slim ? -2 : -3, -2, -2);
			case LEFT_SLEEVE -> new Box(48, 48, arm, 12, 4, -1, -2, -2);
			case RIGHT_LEG -> new Box(0, 32, 4, 12, 4, -2, 0, -2);
			default -> new Box(0, 48, 4, 12, 4, -2, 0, -2);
		};
	}

	private static int corner(float[] p) { return (Math.round(p[0]) + 16) << 12 | (Math.round(p[1]) + 16) << 6 | Math.round(p[2]) + 16; }

	private static long edge(float[] a, float[] b) {
		int p = corner(a), q = corner(b);
		return (long) Math.min(p, q) << 32 | Math.max(p, q);
	}

	static Mesh build(long[] rows, int part, boolean slim, float much) {
		Box b = box(part, slim);
		float out = OUT[part] * much;
		// How many painted spots touch each edge, around corners too. An edge with only one of them is where the paint ends.
		Map<Long, Integer> touch = new HashMap<>();
		for (int side = 0; side < 6; side++) for (int i = 0; i < b.wide(side); i++) for (int j = 0; j < b.high(side); j++) {
			if (!painted(rows, b, side, i, j)) continue;
			for (int e = 0; e < 4; e++) touch.merge(edge(end(b, side, i, j, e, 0), end(b, side, i, j, e + 1, 0)), 1, Integer::sum);
		}
		if (touch.isEmpty()) return null;
		List<float[]> at = new ArrayList<>(), uv = new ArrayList<>(), way = new ArrayList<>();
		List<Integer> color = new ArrayList<>();
		for (int side = 0; side < 6; side++) {
			int i0 = 99, i1 = -1, j0 = 99, j1 = -1;
			for (int i = 0; i < b.wide(side); i++) for (int j = 0; j < b.high(side); j++) {
				if (!painted(rows, b, side, i, j)) continue;
				i0 = Math.min(i0, i);
				i1 = Math.max(i1, i + 1);
				j0 = Math.min(j0, j);
				j1 = Math.max(j1, j + 1);
				float u = (b.left(side) + i + 0.5f) / 64, v = (b.top(side) + j + 0.5f) / 64;
				for (int e = 0; e < 4; e++) {
					float[] p = end(b, side, i, j, e, 0), q = end(b, side, i, j, e + 1, 0);
					if (touch.get(edge(p, q)) != 1) continue;
					float[] po = end(b, side, i, j, e, out), qo = end(b, side, i, j, e + 1, out), mid = b.point(side, i + 0.5f, j + 0.5f, 0);
					at.add(new float[]{po[0], po[1], po[2], qo[0], qo[1], qo[2], q[0], q[1], q[2], p[0], p[1], p[2]});
					uv.add(new float[]{u, v, u, v, u, v, u, v});
					way.add(new float[]{Math.signum((p[0] + q[0]) / 2 - mid[0]), Math.signum((p[1] + q[1]) / 2 - mid[1]), Math.signum((p[2] + q[2]) / 2 - mid[2])});
					color.add(0xFFDADADA); // a little darker than the top, like the side of a real edge
				}
			}
			if (i1 < 0) continue;
			float[] q = new float[12], t = new float[8];
			for (int c = 0; c < 4; c++) { // the whole side at once: where there is no paint, the picture of the skin is clear
				int i = c == 0 || c == 3 ? i0 : i1, j = c < 2 ? j0 : j1;
				System.arraycopy(b.point(side, i, j, out), 0, q, c * 3, 3);
				t[c * 2] = (b.left(side) + i) / 64f;
				t[c * 2 + 1] = (b.top(side) + j) / 64f;
			}
			at.add(q);
			uv.add(t);
			way.add(WAY[side]);
			color.add(0xFFFFFFFF);
		}
		int n = at.size();
		float[] a = new float[n * 12], t = new float[n * 8], w = new float[n * 3];
		int[] c = new int[n];
		for (int i = 0; i < n; i++) {
			for (int k = 0; k < 12; k++) a[i * 12 + k] = at.get(i)[k] / 16;
			System.arraycopy(uv.get(i), 0, t, i * 8, 8);
			System.arraycopy(way.get(i), 0, w, i * 3, 3);
			c[i] = color.get(i);
		}
		return new Mesh(a, t, w, c);
	}

	private static boolean painted(long[] rows, Box b, int side, int i, int j) { return (rows[b.top(side) + j] >>> (b.left(side) + i) & 1) != 0; }

	/** One of the four corners of a spot, going around it. */
	private static float[] end(Box b, int side, int i, int j, int e, float out) {
		e &= 3;
		return b.point(side, e == 1 || e == 2 ? i + 1 : i, e > 1 ? j + 1 : j, out);
	}

	// ---------------------------------------------------------------- who has it

	private record Who(Identifier picture, boolean slim) { }

	private static final Map<Who, Mesh[]> BUILT = new HashMap<>();
	private static final Mesh[] FLAT = {};
	private static float builtFor;

	private static Mesh[] of(Identifier picture, boolean slim) {
		float much = (float) Config.num("f.depth.much", 1);
		if (much != builtFor || BUILT.size() > 300) {
			BUILT.clear();
			builtFor = much;
		}
		Mesh[] m = BUILT.get(new Who(picture, slim));
		if (m != null) return m;
		long[] rows = paint(picture);
		if (rows.length == 0) return FLAT;
		m = new Mesh[6];
		for (int i = 0; i < 6; i++) m[i] = build(rows, i, slim, much);
		BUILT.put(new Who(picture, slim), m);
		return m;
	}

	/** A character is about to be drawn: takes its flat second layer away and hands over ours. Far away nobody would see the difference. */
	public static void look(AvatarRenderState s, boolean you) {
		s.setData(KEY, null);
		if (!Features.DEPTH.on() || s.isInvisible || s.isSpectator || s.skin == null || !you && (!Config.bool("f.depth.all", true) || s.distanceToCameraSq > 26 * 26)) return;
		Mesh[] all = of(s.skin.body().texturePath(), s.skin.model() == PlayerModelType.SLIM);
		if (all.length == 0) return;
		boolean[] show = {s.showHat, s.showJacket, s.showRightSleeve, s.showLeftSleeve, s.showRightPants, s.showLeftPants};
		Mesh[] now = new Mesh[6];
		for (int i = 0; i < 6; i++) if (show[i]) now[i] = all[i];
		s.setData(KEY, new Now(now));
		s.showHat = s.showJacket = s.showRightSleeve = s.showLeftSleeve = s.showRightPants = s.showLeftPants = false;
	}

	/** Whether your own sleeves, in front of you, are ours. */
	public static boolean has(Identifier picture) { return Features.DEPTH.on() && paint(picture).length > 0; }

	/** The sleeve on it, or null for none. */
	public static Mesh sleeve(Identifier picture, boolean right) {
		Minecraft mc = Minecraft.getInstance();
		if (!mc.options.isModelPartEnabled(right ? PlayerModelPart.RIGHT_SLEEVE : PlayerModelPart.LEFT_SLEEVE)) return null;
		Mesh[] all = of(picture, mc.player != null && mc.player.getSkin().model() == PlayerModelType.SLIM);
		return all.length == 0 ? null : all[right ? RIGHT_SLEEVE : LEFT_SLEEVE];
	}

	public static void draw(PoseStack pose, SubmitNodeCollector out, Mesh m, Identifier picture, int light, int overlay) {
		out.submitCustomGeometry(pose, RenderTypes.entityTranslucent(picture), (p, v) -> put(p, v, m, light, overlay));
	}

	private static void put(PoseStack.Pose p, VertexConsumer v, Mesh m, int light, int overlay) {
		for (int i = 0; i < m.color.length; i++) for (int c = 0; c < 4; c++) {
			int a = i * 12 + c * 3, t = i * 8 + c * 2;
			v.addVertex(p, m.at[a], m.at[a + 1], m.at[a + 2]).setColor(m.color[i]).setUv(m.uv[t], m.uv[t + 1]).setOverlay(overlay).setLight(light)
					.setNormal(p, m.way[i * 3], m.way[i * 3 + 1], m.way[i * 3 + 2]);
		}
	}

	/** Draws it on everybody who has it, each piece where the game has put the arm or leg that it is on. */
	public static final class Layer extends RenderLayer<AvatarRenderState, PlayerModel> {
		public Layer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) { super(parent); }

		@Override
		public void submit(PoseStack pose, SubmitNodeCollector out, int light, AvatarRenderState s, float yRot, float xRot) {
			Now now = s.getData(KEY);
			if (now == null) return;
			PlayerModel m = getParentModel();
			ModelPart[] on = {m.head, m.body, m.rightArm, m.leftArm, m.rightLeg, m.leftLeg};
			Identifier picture = s.skin.body().texturePath();
			int overlay = LivingEntityRenderer.getOverlayCoords(s, 0);
			for (int i = 0; i < 6; i++) {
				if (now.parts[i] == null || !on[i].visible) continue;
				pose.pushPose();
				on[i].translateAndRotate(pose);
				draw(pose, out, now.parts[i], picture, light, overlay);
				pose.popPose();
			}
		}
	}
}
