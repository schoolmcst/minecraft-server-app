package io.github.schoolmcst.oxygen.ui;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.Window;
import io.github.schoolmcst.oxygen.Config;
import io.github.schoolmcst.oxygen.Oxygen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.renderer.texture.MipmapStrategy;
import net.minecraft.client.renderer.texture.TextureContents;
import net.minecraft.client.renderer.texture.TextureProvider2d;
import net.minecraft.client.resources.metadata.texture.TextureMetadataSection;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import org.joml.Matrix3x2f;
import org.lwjgl.stb.STBImage;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.time.LocalTime;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * The background of every OXYGEN menu: islands in the sky, in the light of your own time of day. The pictures come from
 * tools/scene. The main menu shows them sharp, with the ledge you stand on in front; everywhere else they are out of focus,
 * and glass is always a window onto the soft pictures.
 */
public final class Sky {
	private Sky() { }

	private enum Light {
		NIGHT("night", 0xFF0A1C44), DAWN("dawn", 0xFF35345E), DAY("day", 0xFF11386E), DUSK("dusk", 0xFF3C2356);

		final String name;
		final int glass; // what panes are tinted with
		final Identifier far, near, farSoft, nearSoft;

		Light(String name, int glass) {
			this.name = name;
			this.glass = glass;
			far = Oxygen.id("scene/far_" + name);
			near = Oxygen.id("scene/near_" + name);
			farSoft = Oxygen.id("scene/far_" + name + "_soft");
			nearSoft = Oxygen.id("scene/near_" + name + "_soft");
		}
	}

	/** The choices in Client, Look. */
	public static final List<String> TIMES = List.of("My clock", "Morning", "Day", "Sunset", "Night");
	private static final float[] CHOSEN = {0, 6.5f, 12.5f, 18.6f, 23};
	/** Pairs of hours; in between, the light turns into the next one of {@link #NEXT}. */
	private static final float[] TURNS = {4.4f, 5.8f, 7f, 8.6f, 16.4f, 18f, 19.4f, 20.8f};
	private static final Light[] NEXT = {Light.DAWN, Light.DAY, Light.DUSK, Light.NIGHT};

	private static final Identifier BUBBLE = Oxygen.id("textures/gui/bubble.png"), SOFT = Oxygen.id("textures/gui/bubble_soft.png");
	private static final int BUBBLES = 11;
	private static final float[] BX = new float[BUBBLES], BS = new float[BUBBLES], BV = new float[BUBBLES], BP = new float[BUBBLES];
	private static final long START = System.nanoTime();
	/** Sizes of the pictures: the far one is wide enough for very wide windows, the near one tall enough for square ones. */
	private static final float FAR_W = 2560, FAR_H = 1080, NEAR_W = 1840, NEAR_H = 1620, UNIT = 4;

	static {
		Random r = new Random(8); // oxygen's number in the periodic table
		for (int i = 0; i < BUBBLES; i++) {
			BX[i] = r.nextFloat();
			BS[i] = 0.012f + r.nextFloat() * r.nextFloat() * 0.05f;
			BV[i] = 0.016f + BS[i] * 0.5f + r.nextFloat() * 0.01f;
			BP[i] = r.nextFloat() * 50;
		}
	}

	private static final Set<Identifier> ready = new HashSet<>();
	private static float testHour = -1;

	// this frame, in real pixels, so that glass shows the same place behind it
	private static int width, height;
	private static float dots = 1, time, part, farX, farY, farS, nearX, nearY, nearS, lookX, lookY;
	private static Light now = Light.DAY, next = Light.DAY;
	private static boolean ledge;
	private static long last;

	/** Only for the picture tests. */
	public static void pretendHour(float h) { testHour = h; }

	public static float hour() {
		if (testHour >= 0) return testHour;
		int chosen = Math.floorMod(Config.integer("look.time", 0), CHOSEN.length);
		if (chosen > 0) return CHOSEN[chosen];
		LocalTime t = LocalTime.now();
		return t.getHour() + t.getMinute() / 60f;
	}

	/** What glass is tinted with, so that it belongs to the light of the hour. */
	public static int tint() { return Skin.mix(now.glass, next.glass, part); }

	/** The background of all menus but the main one: out of focus and a little darker, so that lists on it are easy to read. */
	public static void draw(GuiGraphicsExtractor g, int w, int h) {
		start(g, false);
		paper(g, () -> {
			soft(g, 0, 0, width, height);
			g.fill(0, 0, width, height, Skin.alpha(tint(), 0.40f));
			bubbles(g, BUBBLE, 1f, 0, 0, width, height);
		});
		g.nextStratum();
	}

	/** The main menu. {@code unit} is one of its units in real pixels; you stand at {@code x}, {@code floor}, given in units. */
	public static void title(GuiGraphicsExtractor g, float unit, float x, float floor) {
		start(g, true);
		nearS = unit / UNIT;
		nearX = x * unit - NEAR_W / 2 * nearS + swayX();
		nearY = (floor - 216) * unit + swayY();
		paper(g, () -> {
			sharp(g, now, next);
			int dark = tint();
			g.fillGradient(0, 0, width, Math.round(height * 0.36f), Skin.alpha(dark, 0.30f), Skin.alpha(dark, 0));
			g.fillGradient(0, Math.round(height * 0.84f), width, height, Skin.alpha(dark, 0), Skin.alpha(dark, 0.62f));
		});
		g.nextStratum();
	}

	/** How far the ledge, and whoever stands on it, is moved by the mouse right now, in real pixels. */
	public static float swayX() { return -lookX * width * 0.011f; }

	public static float swayY() { return -lookY * height * 0.007f; }

	private static void sharp(GuiGraphicsExtractor g, Light a, Light b) {
		cut(g, need(a.far), farX, farY, FAR_W * farS, FAR_H * farS, 0, 0, width, height, 0xFFFFFFFF);
		if (part > 0) cut(g, need(b.far), farX, farY, FAR_W * farS, FAR_H * farS, 0, 0, width, height, Skin.white(part));
		bubbles(g, BUBBLE, 1f, 0, 0, width, height);
		cut(g, need(a.near), nearX, nearY, NEAR_W * nearS, NEAR_H * nearS, 0, 0, width, height, 0xFFFFFFFF);
		if (part > 0) cut(g, need(b.near), nearX, nearY, NEAR_W * nearS, NEAR_H * nearS, 0, 0, width, height, Skin.white(part));
	}

	/** The same, out of focus, only inside of one rectangle. */
	private static void soft(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1) {
		cut(g, need(now.farSoft), farX, farY, FAR_W * farS, FAR_H * farS, x0, y0, x1, y1, 0xFFFFFFFF);
		if (part > 0) cut(g, need(next.farSoft), farX, farY, FAR_W * farS, FAR_H * farS, x0, y0, x1, y1, Skin.white(part));
		if (!ledge) return;
		cut(g, need(now.nearSoft), nearX, nearY, NEAR_W * nearS, NEAR_H * nearS, x0, y0, x1, y1, 0xFFFFFFFF);
		if (part > 0) cut(g, need(next.nearSoft), nearX, nearY, NEAR_W * nearS, NEAR_H * nearS, x0, y0, x1, y1, Skin.white(part));
	}

	private static void start(GuiGraphicsExtractor g, boolean withLedge) {
		Window win = Minecraft.getInstance().getWindow();
		width = win.getWidth();
		height = win.getHeight();
		dots = win.getGuiScale();
		ledge = withLedge;
		long t = System.nanoTime();
		time = (t - START) / 1e9f;
		float dt = Math.min(0.1f, (t - last) / 1e9f), ease = 1 - (float) Math.exp(-5 * dt);
		last = t;
		// the view follows the mouse a little, the ledge more than what is far away
		lookX += (Math.clamp(g.mouseX() * dots / width * 2 - 1, -1f, 1f) - lookX) * ease;
		lookY += (Math.clamp(g.mouseY() * dots / height * 2 - 1, -1f, 1f) - lookY) * ease;
		farS = Math.max(height / FAR_H, width / FAR_W) * 1.02f;
		farX = (width - FAR_W * farS) / 2 - lookX * width * 0.005f;
		farY = (height - FAR_H * farS) / 2 - lookY * height * 0.004f;

		float h = hour();
		now = next = Light.NIGHT;
		part = 0;
		for (int i = 0; i < NEXT.length; i++) {
			if (h >= TURNS[i * 2 + 1]) now = NEXT[i];
			else if (h > TURNS[i * 2]) {
				float p = (h - TURNS[i * 2]) / (TURNS[i * 2 + 1] - TURNS[i * 2]);
				next = NEXT[i];
				part = p * p * (3 - 2 * p);
			}
		}
		if (part == 0) next = now;
	}

	// ---------------------------------------------------------------- pieces

	/** Runs {@code r} with one unit being one real pixel of the window. */
	private static void paper(GuiGraphicsExtractor g, Runnable r) {
		g.pose().pushMatrix();
		g.pose().identity().scale(1 / dots);
		r.run();
		g.pose().popMatrix();
	}

	/** The part of a picture that lies inside the given rectangle, when the whole picture lies at x, y. */
	private static void cut(GuiGraphicsExtractor g, Identifier tex, float x, float y, float w, float h, int x0, int y0, int x1, int y1, int color) {
		x0 = Math.max(x0, (int) Math.ceil(x));
		y0 = Math.max(y0, (int) Math.ceil(y));
		x1 = Math.min(x1, (int) Math.floor(x + w));
		y1 = Math.min(y1, (int) Math.floor(y + h));
		if (x1 <= x0 || y1 <= y0) return;
		int fine = 1 << 16;
		g.blit(GuiPipeline.TEXTURED, tex, x0, y0, (x0 - x) / w * fine, (y0 - y) / h * fine, x1 - x0, y1 - y0,
				Math.round((x1 - x0) / w * fine), Math.round((y1 - y0) / h * fine), fine, fine, color);
	}

	private static void bubbles(GuiGraphicsExtractor g, Identifier picture, float grow, int x0, int y0, int x1, int y1) {
		for (int k = 0; k < BUBBLES; k++) {
			float s = BS[k] * height, span = height + 2 * s + 20;
			float cy = height + s - ((time * BV[k] + BP[k]) * height % span) + s / 2;
			float cx = BX[k] * width + (float) Math.sin(time * 0.4f + BP[k]) * s * 0.6f;
			float size = s * grow;
			cut(g, picture, cx - size / 2, cy - size / 2, size, size, x0, y0, x1, y1, Skin.white(0.85f));
		}
	}

	/** What frosted glass at this place shows. The place is given in the current units. */
	static void frost(GuiGraphicsExtractor g, int x, int y, int w, int h, int r) {
		if (width == 0 || w <= 0 || h <= 0) return;
		Matrix3x2f m = new Matrix3x2f(g.pose());
		int x0 = Math.round((m.m00() * x + m.m20()) * dots), x1 = Math.round((m.m00() * (x + w) + m.m20()) * dots);
		int y0 = Math.round((m.m11() * y + m.m21()) * dots), y1 = Math.round((m.m11() * (y + h) + m.m21()) * dots);
		float round = Math.min(r * m.m00() * dots, Math.min(x1 - x0, y1 - y0) / 2f);
		int steps = Math.clamp(Math.round(round / 5), 2, 9);
		paper(g, () -> {
			int from = 0; // bands that follow the round corners
			for (int i = 1; i <= steps; i++) {
				int to = Math.round(round * i / steps);
				float up = round - (from + (to - from) * 0.4f);
				int in = Math.round(round - (float) Math.sqrt(Math.max(0, round * round - up * up)));
				frost(g, x0 + in, y0 + from, x1 - in, y0 + to);
				frost(g, x0 + in, y1 - to, x1 - in, y1 - from);
				from = to;
			}
			frost(g, x0, y0 + from, x1, y1 - from);
		});
	}

	private static void frost(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1) {
		if (x1 <= x0 || y1 <= y0) return;
		soft(g, x0, y0, x1, y1);
		if (!ledge) g.fill(x0, y0, x1, y1, Skin.alpha(tint(), 0.40f));
		bubbles(g, SOFT, 1.5f, x0, y0, x1, y1);
	}

	// ---------------------------------------------------------------- pictures

	/** The pictures are loaded when they are first shown, and only the ones for the current light. */
	private static Identifier need(Identifier id) {
		if (ready.add(id)) Minecraft.getInstance().getTextureManager().registerProvider(id, new Picture());
		return id;
	}

	/** In a world nobody sees them, so after a few seconds they make room. */
	public static void rest() {
		if (ready.isEmpty() || System.nanoTime() - last < 5_000_000_000L) return;
		for (Identifier id : ready) Minecraft.getInstance().getTextureManager().release(id);
		ready.clear();
	}

	/** Reads a JPEG, which the game itself does not do, and gives the ledge its outline. */
	private static final class Picture extends TextureProvider2d {
		@Override
		public TextureContents prepareState(ResourceManager files, Identifier id) throws IOException {
			String name = id.getPath();
			NativeImage img = null;
			try {
				img = color(files, name + ".jpg");
				if (name.startsWith("scene/near_")) outline(files, name.endsWith("_soft") ? "scene/near_edge_soft.png" : "scene/near_edge.png", img);
			} catch (IOException | RuntimeException e) {
				Oxygen.LOG.error("The picture {} can't be read", name, e);
				if (img != null) img.close();
				img = new NativeImage(NativeImage.Format.RGBA, 1, 1, false);
				img.setPixel(0, 0, name.startsWith("scene/near_") ? 0 : 0xFF3D7FBE);
			}
			return new TextureContents(img, new TextureMetadataSection(true, true, MipmapStrategy.AUTO, 0f));
		}

		private static ByteBuffer read(ResourceManager files, String path, int channels, IntBuffer w, IntBuffer h, IntBuffer c) throws IOException {
			byte[] all;
			try (InputStream in = files.open(Oxygen.id(path))) {
				all = in.readAllBytes();
			}
			ByteBuffer raw = MemoryUtil.memAlloc(all.length);
			try {
				raw.put(all).flip();
				ByteBuffer img = STBImage.stbi_load_from_memory(raw, w, h, c, channels);
				if (img == null) throw new IOException(path + ": " + STBImage.stbi_failure_reason());
				return img;
			} finally {
				MemoryUtil.memFree(raw);
			}
		}

		private static NativeImage color(ResourceManager files, String path) throws IOException {
			try (MemoryStack s = MemoryStack.stackPush()) {
				IntBuffer w = s.mallocInt(1), h = s.mallocInt(1), c = s.mallocInt(1);
				ByteBuffer img = read(files, path, 4, w, h, c);
				return new NativeImage(NativeImage.Format.RGBA, w.get(0), h.get(0), true, MemoryUtil.memAddress(img));
			}
		}

		private static void outline(ResourceManager files, String path, NativeImage img) throws IOException {
			try (MemoryStack s = MemoryStack.stackPush()) {
				IntBuffer w = s.mallocInt(1), h = s.mallocInt(1), c = s.mallocInt(1);
				ByteBuffer edge = read(files, path, 1, w, h, c);
				try {
					int n = w.get(0) * h.get(0);
					if (w.get(0) != img.getWidth() || h.get(0) != img.getHeight()) throw new IOException(path + " has another size");
					long to = img.getPointer();
					for (int i = 0; i < n; i++) MemoryUtil.memPutByte(to + i * 4L + 3, edge.get(i));
				} finally {
					STBImage.stbi_image_free(edge);
				}
			}
		}
	}
}
