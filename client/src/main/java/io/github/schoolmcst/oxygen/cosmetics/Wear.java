package io.github.schoolmcst.oxygen.cosmetics;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import io.github.schoolmcst.oxygen.Oxygen;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Hats and pets: small models made of boxes. tools/wear.py makes them, and a sheet with a picture of each. */
public final class Wear {
	private Wear() { }

	/** The sheet: one picture next to the other, hats first, each this large. */
	public static final Identifier SHEET = Oxygen.id("textures/gui/wear.png");
	public static final int PICTURE = 128;

	private static final Identifier WHITE = Oxygen.id("textures/cosmetic/white.png");
	private static final int BRIGHT = 0xF000F0;

	/** Corners in a sixteenth of a block, y goes down. {@code how} is glass, glow, or a word for how it moves. */
	private record Box(float x0, float y0, float z0, float x1, float y1, float z1, int color, String how) { }

	/** {@code tail} is where its tail begins; one that is {@code calm} is made of several boxes and swings slowly. */
	public record Thing(String id, String name, int place, List<Box> boxes, float tail, boolean calm) { }

	public static final List<Thing> HATS = new ArrayList<>(), PETS = new ArrayList<>();

	static {
		try (InputStreamReader in = new InputStreamReader(Wear.class.getResourceAsStream("/assets/oxygen/wear.json"), StandardCharsets.UTF_8)) {
			JsonObject all = JsonParser.parseReader(in).getAsJsonObject();
			read(all.getAsJsonArray("hats"), HATS, 0);
			read(all.getAsJsonArray("pets"), PETS, HATS.size());
		} catch (Exception e) {
			Oxygen.LOG.error("The hats and pets can't be read", e);
		}
	}

	private static void read(JsonArray from, List<Thing> to, int first) {
		for (JsonElement e : from) {
			JsonObject o = e.getAsJsonObject();
			List<Box> boxes = new ArrayList<>();
			for (JsonElement b : o.getAsJsonArray("boxes")) {
				JsonArray a = b.getAsJsonArray();
				String c = a.get(6).getAsString().substring(1);
				boxes.add(new Box(a.get(0).getAsFloat(), a.get(1).getAsFloat(), a.get(2).getAsFloat(), a.get(3).getAsFloat(), a.get(4).getAsFloat(), a.get(5).getAsFloat(),
						(int) Long.parseLong(c.length() == 8 ? c : "FF" + c, 16), a.get(7).getAsString()));
			}
			to.add(new Thing(o.get("id").getAsString(), o.get("name").getAsString(), first + to.size(), List.copyOf(boxes),
					(float) boxes.stream().filter(b -> b.how.equals("tail")).mapToDouble(b -> b.z0).min().orElse(0), boxes.stream().filter(b -> b.how.equals("tail")).count() > 1));
		}
	}

	static Thing find(List<Thing> all, String id) {
		for (Thing t : all) if (t.id.equals(id)) return t;
		return null;
	}

	/** How many pictures are on the sheet. */
	public static int pictures() { return HATS.size() + PETS.size(); }

	/** Draws one where the pose is now; one unit of the pose is a block. {@code t} is the time in ticks. */
	static void draw(PoseStack pose, SubmitNodeCollector out, Thing what, float t, int light) {
		pose.pushPose();
		pose.scale(1 / 16f, 1 / 16f, 1 / 16f);
		List<Box> solid = new ArrayList<>(), glass = new ArrayList<>();
		int drop = 0;
		for (Box b : what.boxes) {
			switch (b.how) {
				case "", "glow" -> solid.add(b);
				case "glass" -> glass.add(b);
				default -> {
					pose.pushPose();
					move(pose, b, t, drop, what);
					if (b.how.equals("drop") || b.how.equals("sway")) drop++;
					boxes(pose, out, List.of(b), light);
					pose.popPose();
				}
			}
		}
		if (!solid.isEmpty()) boxes(pose, out, solid, light);
		if (!glass.isEmpty()) boxes(pose, out, glass, light);
		pose.popPose();
	}

	private static void move(PoseStack pose, Box b, float t, int n, Thing of) {
		switch (b.how) {
			case "left", "right" -> { // a little wing: it turns around its upper edge
				float x = b.how.equals("left") ? b.x1 : b.x0, a = 18 + 22 * (float) Math.sin(t * 0.5f) * (0.35f + 0.65f * Math.max(0, (float) Math.sin(t * 0.045f)));
				pose.translate(x, b.y0, 0);
				pose.rotate(Axis.ZP.rotationDegrees(b.how.equals("left") ? a : -a));
				pose.translate(-x, -b.y0, 0);
			}
			case "tail" -> {
				pose.translate(0, 0, of.tail);
				pose.rotate(Axis.YP.rotationDegrees(of.calm ? 20 * (float) Math.sin(t * 0.13f) : 26 * (float) Math.sin(t * 0.35f)));
				pose.translate(0, 0, -of.tail);
			}
			case "spin" -> pose.rotate(Axis.YP.rotationDegrees(t * 23 % 360));
			case "sway" -> { // it hangs in the water
				float x = (b.x0 + b.x1) / 2, z = (b.z0 + b.z1) / 2;
				pose.translate(x, b.y0, z);
				pose.rotate(Axis.ZP.rotationDegrees(11 * (float) Math.sin(t * 0.11f + n * 0.9f)));
				pose.rotate(Axis.XP.rotationDegrees(9 * (float) Math.sin(t * 0.083f + n * 1.7f)));
				pose.translate(-x, -b.y0, -z);
			}
			case "drop" -> {
				float down = (t * 0.045f + n * 0.37f) % 1f, s = 1 - 0.7f * down, x = (b.x0 + b.x1) / 2, y = (b.y0 + b.y1) / 2, z = (b.z0 + b.z1) / 2;
				pose.translate(x, y + 6 * down, z);
				pose.scale(s, s, s);
				pose.translate(-x, -y, -z);
			}
			case "flame" -> {
				float s = 0.8f + 0.25f * (float) Math.sin(t * 0.9f);
				pose.translate(0, b.y0, 0);
				pose.scale(s, s, s);
				pose.translate(0, -b.y0, 0);
			}
			default -> { }
		}
	}

	private static void boxes(PoseStack pose, SubmitNodeCollector out, List<Box> all, int light) {
		boolean clear = all.get(0).color >>> 24 < 255;
		out.submitCustomGeometry(pose, clear ? RenderTypes.entityTranslucent(WHITE) : RenderTypes.entityCutout(WHITE), (p, v) -> { for (Box b : all) box(p, v, b, b.how.equals("glow") ? BRIGHT : light); });
	}

	private static void box(PoseStack.Pose p, VertexConsumer v, Box b, int light) {
		float x0 = b.x0, y0 = b.y0, z0 = b.z0, x1 = b.x1, y1 = b.y1, z1 = b.z1;
		face(p, v, b.color, light, 0, 0, -1, x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0);
		face(p, v, b.color, light, 0, 0, 1, x1, y0, z1, x1, y1, z1, x0, y1, z1, x0, y0, z1);
		face(p, v, b.color, light, -1, 0, 0, x0, y0, z1, x0, y1, z1, x0, y1, z0, x0, y0, z0);
		face(p, v, b.color, light, 1, 0, 0, x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1);
		face(p, v, b.color, light, 0, -1, 0, x0, y0, z1, x0, y0, z0, x1, y0, z0, x1, y0, z1);
		face(p, v, b.color, light, 0, 1, 0, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0);
	}

	private static void face(PoseStack.Pose p, VertexConsumer v, int color, int light, float nx, float ny, float nz, float... q) {
		for (int i = 0; i < 4; i++) v.addVertex(p, q[i * 3], q[i * 3 + 1], q[i * 3 + 2]).setColor(color).setUv(i > 1 ? 1 : 0, i == 1 || i == 2 ? 1 : 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, nx, ny, nz);
	}
}
