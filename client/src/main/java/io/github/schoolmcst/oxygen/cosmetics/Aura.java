package io.github.schoolmcst.oxygen.cosmetics;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.schoolmcst.oxygen.Oxygen;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.List;

/**
 * What lies on the ground around your feet. Each picture (tools/aura.py) is two squares next to each other that turn against each other. In a
 * world it lies on whatever is there: on steps, slabs and snow too, and it stays on the ground while you jump.
 */
public final class Aura {
	private Aura() { }

	/** {@code one} and {@code two} are how fast its two squares turn, in degrees in a second. */
	public record Thing(String id, String name, float one, float two) {
		Identifier picture() { return Oxygen.id("textures/aura/" + id + ".png"); }
	}

	/** The order has to be the one of tools/aura.py. */
	public static final List<Thing> ALL = List.of(
			new Thing("runes", "Runes", 14, -22), new Thing("sunrise", "Sunrise", 11, -20), new Thing("ripples", "Ripples", 0, 12), new Thing("blossoms", "Blossoms", 10, -26),
			new Thing("snow", "Snowflake", 13, -9), new Thing("flames", "Ring of fire", 32, -55), new Thing("galaxy", "Galaxy", -30, -14), new Thing("hearts", "Hearts", 17, -27),
			new Thing("storm", "Storm", 0, 0), new Thing("floor", "Dance floor", 0, 0));

	static Thing find(String id) {
		for (Thing t : ALL) if (t.id.equals(id)) return t;
		return null;
	}

	/** How far it goes from the middle, in blocks. */
	static final float FAR = 1.1f;

	/** A piece of ground, measured from the feet, and how much of the aura is on it. */
	private record Piece(float x0, float z0, float x1, float z1, float y, float much) { }

	/** The ground under somebody who is about to be drawn; nothing for one in a menu. */
	private static final RenderStateDataKey<List<Piece>> GROUND = RenderStateDataKey.create(() -> "OXYGEN ground");

	/** Looks what is under the feet. */
	public static void look(Avatar who, AvatarRenderState s, Look l) {
		s.setData(GROUND, null);
		if (l.aura().isEmpty() || find(l.aura()) == null) return;
		List<Piece> all = new ArrayList<>();
		s.setData(GROUND, all);
		if (who.isPassenger() || who.isSleeping() || who.isFallFlying() || s.isCrouching || s.distanceToCameraSq > 64 * 64) return;
		Level level = who.level();
		float r = FAR * s.scale;
		int feet = (int) Math.floor(s.y + 0.55);
		BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
		for (int x = (int) Math.floor(s.x - r); x <= (int) Math.floor(s.x + r); x++) for (int z = (int) Math.floor(s.z - r); z <= (int) Math.floor(s.z + r); z++) for (int y = feet; y >= feet - 3; y--) {
			BlockState b = level.getBlockState(at.set(x, y, z));
			if (b.isAir()) continue;
			VoxelShape shape = b.getBlock() instanceof SnowLayerBlock ? b.getShape(level, at) : b.getCollisionShape(level, at);
			if (shape.isEmpty()) continue;
			boolean[] whole = {false};
			double bx = x - s.x, by = y - s.y, bz = z - s.z;
			shape.forAllBoxes((ax, ay, az, cx, cy, cz) -> {
				if (ax < 0.01 && az < 0.01 && cx > 0.99 && cz > 0.99) whole[0] = true;
				float top = (float) (by + cy), x0 = (float) Math.max(bx + ax, -r), z0 = (float) Math.max(bz + az, -r), x1 = (float) Math.min(bx + cx, r), z1 = (float) Math.min(bz + cz, r);
				if (top > 0.55f || top < -1.7f || x1 <= x0 || z1 <= z0) return;
				all.add(new Piece(x0, z0, x1, z1, top, 1 - Math.clamp((-top - 0.15f) / 1.5f, 0f, 1f)));
			});
			if (whole[0]) break; // nothing below it can be seen
		}
	}

	/** Puts it under somebody in a menu, where there is no ground. */
	public static void flat(AvatarRenderState s) { s.setData(GROUND, null); }

	/** With the feet where the pose is. Nothing of the body has moved yet, so it stays where it is while you dance. */
	public static void draw(PoseStack pose, SubmitNodeCollector out, AvatarRenderState s) {
		Look l = s.getData(Look.KEY);
		Thing a = l == null || l.aura().isEmpty() || s.isInvisible || s.isSpectator ? null : find(l.aura());
		if (a == null) return;
		float big = FAR * s.scale, t = s.ageInTicks / 20;
		List<Piece> ground = s.getData(GROUND);
		if (ground == null) ground = List.of(new Piece(-big, -big, big, big, 0, 1));
		if (ground.isEmpty()) return;
		s.shadowPieces.clear(); // the game draws its round shadow after this, right over the middle
		switch (a.id) {
			case "ripples" -> {
				for (int i = 0; i < 3; i++) {
					float p = (t * 0.42f + i / 3f) % 1;
					square(pose, out, a, ground, 0, 0, big * (0.12f + 0.88f * p), (float) Math.pow(Math.sin(Math.PI * p), 0.8), i);
				}
				square(pose, out, a, ground, 1, t * a.two, big * 0.9f, 0.55f + 0.35f * wave(t * 0.5f), 3);
			}
			case "storm" -> { // it jumps
				int now = (int) Math.floor(t * 11);
				square(pose, out, a, ground, 0, now * 73 % 360, big, 0.55f + 0.45f * Math.abs(wave(now * 0.37f)), 0);
				square(pose, out, a, ground, 1, -now * 119 % 360, big * (0.9f + 0.1f * wave(now * 0.61f)), 0.45f + 0.55f * Math.abs(wave(now * 0.23f)), 1);
			}
			case "floor" -> floor(pose, out, ground, big * 0.95f, t);
			default -> {
				float beat = switch (a.id) {
					case "hearts" -> 0.93f + 0.07f * (float) Math.pow(Math.abs(wave(t * 0.6f)), 3);
					case "flames" -> 0.96f + 0.025f * wave(t * 1.3f) + 0.015f * wave(t * 2.9f);
					default -> 1;
				};
				float inner = a.id.equals("sunrise") ? 0.95f + 0.05f * wave(t * 0.4f) : a.id.equals("flames") ? 0.8f + 0.2f * (t * 0.7f % 1) : beat;
				square(pose, out, a, ground, 0, t * a.one, big * beat, 0.95f, 0);
				square(pose, out, a, ground, 1, t * a.two, big * inner, a.id.equals("flames") ? 1 - 0.8f * (t * 0.7f % 1) : 0.95f, 1);
			}
		}
	}

	private static float wave(float x) { return (float) Math.sin(x * 2 * Math.PI); }

	/** One of the two squares of its picture, turned, on every piece of the ground. {@code r} is half as wide as what is drawn in it. */
	private static void square(PoseStack pose, SubmitNodeCollector out, Thing a, List<Piece> ground, int half, float degrees, float r, float much, int above) {
		float angle = (float) Math.toRadians(degrees % 360), k = 0.5f / (r * 1.41422f), c = (float) Math.cos(angle) * k, s = (float) Math.sin(angle) * k;
		out.submitCustomGeometry(pose, RenderTypes.entityTranslucentEmissive(a.picture()), (p, v) -> {
			for (Piece g : ground) {
				float x0 = Math.max(g.x0, -r), z0 = Math.max(g.z0, -r), x1 = Math.min(g.x1, r), z1 = Math.min(g.z1, r), y = g.y + 0.012f + 0.004f * above;
				if (x1 <= x0 || z1 <= z0) continue;
				int color = Math.round(255 * Math.clamp(much * g.much, 0f, 1f)) << 24 | 0xFFFFFF;
				corner(p, v, x0, y, z0, half, c, s, color);
				corner(p, v, x0, y, z1, half, c, s, color);
				corner(p, v, x1, y, z1, half, c, s, color);
				corner(p, v, x1, y, z0, half, c, s, color);
			}
		});
	}

	private static void corner(PoseStack.Pose p, VertexConsumer v, float x, float y, float z, int half, float c, float s, int color) {
		float u = 0.5f + x * c - z * s, w = 0.5f + x * s + z * c;
		v.addVertex(p, x, y, z).setColor(color).setUv((half + Math.clamp(u, 0.002f, 0.998f)) / 2, w).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(p, 0, 1, 0);
	}

	private static final Identifier WHITE = Oxygen.id("textures/cosmetic/white.png");
	private static final int[] LAMPS = {0xFF6F5E, 0xFFC533, 0x6FE3A1, 0x7CC8FF, 0xB79BFF, 0xF0529C};

	/** Squares of light that change with the beat. */
	private static void floor(PoseStack pose, SubmitNodeCollector out, List<Piece> ground, float r, float t) {
		int n = 6, beat = (int) Math.floor(t * 2.1f);
		float one = 2 * r / n, gap = one * 0.06f, fresh = 1 - Math.min(1, (t * 2.1f - beat) * 1.6f);
		out.submitCustomGeometry(pose, RenderTypes.entityTranslucentEmissive(WHITE), (p, v) -> {
			for (int i = 0; i < n * n; i++) {
				int mix = (i * 7 + beat * 5 + (i / n) * (beat % 3 + 1)) * 31 >>> 2, lamp = LAMPS[mix % 6];
				float x0 = -r + i % n * one + gap, z0 = -r + i / n * one + gap, x1 = x0 + one - 2 * gap, z1 = z0 + one - 2 * gap, a = (mix / 6 % 3 == 0 ? 0.92f : 0.55f) + 0.25f * fresh;
				for (Piece g : ground) {
					float ax = Math.max(x0, g.x0), az = Math.max(z0, g.z0), bx = Math.min(x1, g.x1), bz = Math.min(z1, g.z1), y = g.y + 0.012f;
					if (bx <= ax || bz <= az) continue;
					int color = Math.round(255 * Math.clamp(a * g.much, 0f, 1f)) << 24 | lamp;
					for (int k = 0; k < 4; k++) v.addVertex(p, k < 2 ? ax : bx, y, k == 1 || k == 2 ? bz : az).setColor(color).setUv(k < 2 ? 0 : 1, k == 1 || k == 2 ? 1 : 0)
							.setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(p, 0, 1, 0);
				}
			}
		});
	}
}
