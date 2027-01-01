package io.github.schoolmcst.oxygen.photo;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.LinearGradientPaint;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.font.TextAttribute;
import java.awt.geom.AffineTransform;
import java.awt.geom.Area;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.stream.IntStream;

/**
 * Makes a picture out of what the game has drawn: cuts it to a shape, gives it a look and puts a frame around it. It knows nothing of the
 * game, so that the launcher can use it as well (launcher/build.sh takes it along). Everything is measured in hundredths of the shorter side,
 * so small previews look like the real one.
 */
public final class Darkroom {
	private Darkroom() { }

	public enum Cut {
		WHOLE("Whole", 0), SQUARE("Square", 1), PHONE("Phone", 9 / 16.0), WIDE("Wide", 21 / 9.0);

		public final String label;
		public final double wide;

		Cut(String label, double wide) {
			this.label = label;
			this.wide = wide;
		}
	}

	public enum Tone {
		PLAIN("Plain"), SUNNY("Sunny"), ICE("Ice"), FILM("Film"), DREAM("Dream"), NEON("Neon"), NOIR("Noir"), OLD("Old"), POCKET("Pocket"), COMIC("Comic");

		public final String label;

		Tone(String label) { this.label = label; }
	}

	public enum Frame {
		NONE("None"), LINE("Line"), GLASS("Glass"), INSTANT("Instant"), STRIP("Film strip"), CARD("Postcard"), COVER("Cover"), GARDEN("Garden"), YEAR("New Year");

		public final String label;

		Frame(String label) { this.label = label; }

		/** Whether there is a place for words on it. */
		public boolean words() { return this != NONE && this != GARDEN; }
	}

	/** What to do. {@code shift} says from 0 to 1 which part stays when a side is cut, {@code date} is how the day is written, {@code year} a number for the New Year. */
	public record Order(Tone tone, Cut cut, float shift, Frame frame, String words, String date, String year) { }

	/** The whole work. With {@code most} above 0 the picture inside of the frame gets no wider or higher than that, for looking at it. */
	public static BufferedImage make(BufferedImage from, Order o, int most) { return frame(tone(cut(from, o.cut, o.shift, most), o.tone), o); }

	// ---------------------------------------------------------------- the shape

	public static BufferedImage cut(BufferedImage from, Cut c, float shift, int most) {
		int w = from.getWidth(), h = from.getHeight(), cw = w, ch = h;
		if (c != Cut.WHOLE) {
			if (w > h * c.wide) cw = Math.max(1, (int) Math.round(h * c.wide));
			else ch = Math.max(1, (int) Math.round(w / c.wide));
		}
		int x = Math.round((w - cw) * Math.clamp(shift, 0f, 1f)), y = Math.round((h - ch) * Math.clamp(shift, 0f, 1f));
		double k = most <= 0 ? 1 : Math.min(1, most / (double) Math.max(cw, ch));
		return scaled(from, x, y, cw, ch, Math.max(1, (int) Math.round(cw * k)), Math.max(1, (int) Math.round(ch * k)));
	}

	/** Part of a picture in another size. Going down it takes the average, so that nothing flickers. */
	public static BufferedImage scaled(BufferedImage from, int x, int y, int w, int h, int tw, int th) {
		BufferedImage at = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = at.createGraphics();
		g.drawImage(from, 0, 0, w, h, x, y, x + w, y + h, null);
		g.dispose();
		while (w / 2 >= tw && h / 2 >= th && w > 1 && h > 1) {
			w /= 2;
			h /= 2;
			at = step(at, w, h);
		}
		return w == tw && h == th ? at : step(at, tw, th);
	}

	private static BufferedImage step(BufferedImage from, int w, int h) {
		BufferedImage to = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = to.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
		g.drawImage(from, 0, 0, w, h, null);
		g.dispose();
		return to;
	}

	// ---------------------------------------------------------------- the look

	private interface Mix { void at(float[] c, int x, int y); }

	/** Every row on whatever part of the processor is free. */
	private static void each(BufferedImage i, Mix m) {
		int w = i.getWidth(), h = i.getHeight();
		int[] p = ((DataBufferInt) i.getRaster().getDataBuffer()).getData();
		IntStream.range(0, h).parallel().forEach(y -> {
			float[] c = new float[3];
			for (int x = 0, n = y * w; x < w; x++, n++) {
				c[0] = (p[n] >> 16 & 255) / 255f;
				c[1] = (p[n] >> 8 & 255) / 255f;
				c[2] = (p[n] & 255) / 255f;
				m.at(c, x, y);
				p[n] = 0xFF000000 | byteOf(c[0]) << 16 | byteOf(c[1]) << 8 | byteOf(c[2]);
			}
		});
	}

	private static int byteOf(float v) { return v <= 0 ? 0 : v >= 1 ? 255 : Math.round(v * 255); }

	private static float light(float[] c) { return 0.299f * c[0] + 0.587f * c[1] + 0.114f * c[2]; }

	private static void vivid(float[] c, float much) {
		float l = light(c);
		for (int i = 0; i < 3; i++) c[i] = l + (c[i] - l) * much;
	}

	/** More difference between dark and bright, softly. */
	private static float contrast(float v, float much) {
		float x = Math.clamp(v, 0f, 1f), s = x * x * (3 - 2 * x);
		return x + (s - x) * much;
	}

	private static void contrast(float[] c, float much) { for (int i = 0; i < 3; i++) c[i] = contrast(c[i], much); }

	private static void screen(float[] c, float r, float g, float b, float much) {
		c[0] = 1 - (1 - c[0]) * (1 - r * much);
		c[1] = 1 - (1 - c[1]) * (1 - g * much);
		c[2] = 1 - (1 - c[2]) * (1 - b * much);
	}

	private static void times(float[] c, float v) { for (int i = 0; i < 3; i++) c[i] *= v; }

	/** A little noise that is the same for every preview. */
	private static float grain(int x, int y) {
		int n = x * 374761393 + y * 668265263;
		n = (n ^ n >>> 13) * 1274126177;
		return ((n ^ n >>> 16) & 0xFFFF) / 65535f - 0.5f;
	}

	/** Runs through these colors, from dark to bright. */
	private static float ramp(float at, float... stops) {
		float p = Math.clamp(at, 0f, 1f) * (stops.length - 1);
		int i = Math.min(stops.length - 2, (int) p);
		return stops[i] + (stops[i + 1] - stops[i]) * (p - i);
	}

	public static BufferedImage tone(BufferedImage i, Tone t) {
		int w = i.getWidth(), h = i.getHeight(), least = Math.min(w, h);
		float cx = w / 2f, cy = h / 2f, far = cx * cx + cy * cy;
		int bit = Math.max(1, Math.round(least / 540f)); // how large a grain is
		switch (t) {
			case PLAIN -> { }
			case SUNNY -> {
				BufferedImage soft = soft(i, 14);
				int[] s = data(soft);
				each(i, (c, x, y) -> {
					contrast(c, 0.28f);
					vivid(c, 1.16f);
					c[0] = c[0] * 1.07f + 0.030f;
					c[1] = c[1] * 1.02f + 0.014f;
					c[2] = c[2] * 0.86f;
					int o = s[y * w + x];
					screen(c, (o >> 16 & 255) / 255f, (o >> 8 & 255) / 255f * 0.82f, (o & 255) / 255f * 0.45f, 0.16f);
				});
			}
			case ICE -> each(i, (c, x, y) -> {
				contrast(c, 0.32f);
				vivid(c, 0.86f);
				float l = light(c);
				c[0] = c[0] * 0.88f + 0.02f * l;
				c[1] = c[1] * 0.99f + 0.02f;
				c[2] = c[2] * 1.06f + 0.07f;
			});
			case FILM -> each(i, (c, x, y) -> {
				contrast(c, 0.45f);
				float l = light(c);
				vivid(c, 0.92f);
				c[0] = 0.055f + c[0] * 0.92f + 0.055f * (l - 0.35f);
				c[1] = 0.060f + c[1] * 0.89f + 0.010f * (l - 0.35f);
				c[2] = 0.085f + c[2] * 0.80f - 0.050f * (l - 0.45f);
				float d = ((x - cx) * (x - cx) + (y - cy) * (y - cy)) / far;
				times(c, 1 - 0.34f * d * d);
				float leak = Math.clamp((x / (float) w - 0.80f) / 0.20f, 0f, 1f) * (0.55f + 0.45f * (float) Math.sin(y * 3.1 / h + 0.4));
				screen(c, 1f, 0.42f, 0.12f, 0.50f * leak * leak);
				float n = grain(x / bit, y / bit) * 0.055f;
				for (int k = 0; k < 3; k++) c[k] += n;
			});
			case DREAM -> {
				BufferedImage soft = soft(i, 9);
				int[] s = data(soft);
				each(i, (c, x, y) -> {
					int o = s[y * w + x];
					float a = Math.clamp((light(c) - 0.1f) * 1.2f, 0f, 1f) * 0.42f + 0.10f, v = y / (float) h;
					screen(c, (o >> 16 & 255) / 255f, (o >> 8 & 255) / 255f, (o & 255) / 255f, a);
					vivid(c, 1.05f);
					screen(c, 0.98f - 0.28f * v, 0.42f + 0.10f * v, 0.80f + 0.16f * v, 0.26f);
				});
			}
			case NEON -> each(i, (c, x, y) -> {
				contrast(c, 0.85f);
				float l = contrast(light(c), 0.6f);
				vivid(c, 1.35f);
				float r = ramp(l, 0.05f, 0.32f, 0.98f, 0.98f, 0.80f), g = ramp(l, 0.02f, 0.05f, 0.16f, 0.72f, 1f), b = ramp(l, 0.16f, 0.52f, 0.72f, 0.98f, 1f);
				c[0] = c[0] * 0.36f + r * 0.64f;
				c[1] = c[1] * 0.36f + g * 0.64f;
				c[2] = c[2] * 0.36f + b * 0.64f;
			});
			case NOIR -> each(i, (c, x, y) -> {
				float l = contrast(0.36f * c[0] + 0.50f * c[1] + 0.14f * c[2], 0.95f), d = ((x - cx) * (x - cx) + (y - cy) * (y - cy)) / far;
				l = (l * 1.04f - 0.015f) * (1 - 0.48f * d * d) + grain(x / bit, y / bit) * 0.075f;
				c[0] = l;
				c[1] = l;
				c[2] = l * 1.01f;
			});
			case OLD -> each(i, (c, x, y) -> {
				float l = contrast(light(c), 0.25f), d = ((x - cx) * (x - cx) + (y - cy) * (y - cy)) / far;
				l = 0.10f + l * 0.84f + grain(x / bit, y / bit) * 0.06f + grain(x / (bit * 9), 7) * 0.018f;
				c[0] = l * 1.05f + 0.030f;
				c[1] = l * 0.90f + 0.012f;
				c[2] = l * 0.68f;
				times(c, 1 - 0.42f * d * d);
			});
			case POCKET -> pocket(i);
			case COMIC -> comic(i);
		}
		return i;
	}

	private static int[] data(BufferedImage i) { return ((DataBufferInt) i.getRaster().getDataBuffer()).getData(); }

	/** The same picture out of focus: {@code much} is how wide the blur is, in hundredths of the shorter side. */
	private static BufferedImage soft(BufferedImage i, double much) {
		int w = i.getWidth(), h = i.getHeight();
		double k = 2.6 / Math.max(2.6, much / 100 * Math.min(w, h));
		int tw = Math.max(2, (int) (w * k)), th = Math.max(2, (int) (h * k));
		BufferedImage s = blur(blur(scaled(i, 0, 0, w, h, tw, th)));
		while (tw * 2 < w) s = step(s, tw *= 2, th *= 2); // in steps, otherwise its squares can be seen
		return step(s, w, h);
	}

	private static BufferedImage blur(BufferedImage i) {
		int w = i.getWidth(), h = i.getHeight();
		int[] a = data(i), b = new int[a.length];
		for (int pass = 0; pass < 2; pass++) {
			int dx = pass == 0 ? 1 : 0, dy = 1 - dx;
			for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
				int r = 0, g = 0, l = 0, all = 0;
				for (int n = -2; n <= 2; n++) {
					int k = 3 - Math.abs(n), p = a[Math.clamp(y + n * dy, 0, h - 1) * w + Math.clamp(x + n * dx, 0, w - 1)];
					r += (p >> 16 & 255) * k;
					g += (p >> 8 & 255) * k;
					l += (p & 255) * k;
					all += k;
				}
				b[y * w + x] = 0xFF000000 | r / all << 16 | g / all << 8 | l / all;
			}
			System.arraycopy(b, 0, a, 0, a.length);
		}
		return i;
	}

	private static final int[] BAYER = {0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5};
	private static final int[] GREENS = {0xFF10261F, 0xFF2F5D45, 0xFF84AC58, 0xFFD6E69A};

	/** As on an old pocket console: large pixels in four greens. */
	private static void pocket(BufferedImage i) {
		int w = i.getWidth(), h = i.getHeight(), one = Math.max(1, Math.round(Math.min(w, h) / 150f)), sw = (w + one - 1) / one, sh = (h + one - 1) / one;
		int[] s = data(scaled(i, 0, 0, w, h, sw, sh)).clone(), p = data(i);
		for (int y = 0; y < sh; y++) for (int x = 0; x < sw; x++) {
			int c = s[y * sw + x];
			float l = contrast((0.299f * (c >> 16 & 255) + 0.587f * (c >> 8 & 255) + 0.114f * (c & 255)) / 255f, 0.55f);
			s[y * sw + x] = GREENS[Math.clamp((int) (l * 3 + (BAYER[y % 4 * 4 + x % 4] + 0.5f) / 16f), 0, 3)];
		}
		int line = one >= 5 ? 1 : 0;
		for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
			int c = s[y / one * sw + x / one];
			p[y * w + x] = line > 0 && (x % one == 0 || y % one == 0) ? mix(c, 0xFFC5D68C, 0.14f) : c;
		}
	}

	private static int mix(int a, int b, float t) {
		int c = 0xFF;
		for (int s = 16; s >= 0; s -= 8) c = c << 8 | Math.round((a >> s & 255) + ((b >> s & 255) - (a >> s & 255)) * t);
		return c;
	}

	/** Flat colors, dark edges, and dots in the shade. */
	private static void comic(BufferedImage i) {
		int w = i.getWidth(), h = i.getHeight(), least = Math.min(w, h);
		int[] s = data(soft(i, 0.5)).clone();
		float[] l = new float[w * h];
		for (int n = 0; n < l.length; n++) l[n] = (0.299f * (s[n] >> 16 & 255) + 0.587f * (s[n] >> 8 & 255) + 0.114f * (s[n] & 255)) / 255f;
		int d = Math.max(1, Math.round(least / 420f));
		float dot = Math.max(3, least / 120f);
		each(i, (c, x, y) -> {
			int n = y * w + x, o = s[n];
			c[0] = (o >> 16 & 255) / 255f;
			c[1] = (o >> 8 & 255) / 255f;
			c[2] = (o & 255) / 255f;
			vivid(c, 1.55f);
			float v = Math.max(0.02f, light(c)), flat = (float) Math.floor(contrast(v, 0.5f) * 5.2f + 0.5f) / 5f;
			times(c, 0.35f + 0.65f * Math.max(0.12f, flat) / v);
			if (v < 0.34f) { // dots, turned by a quarter of a right angle
				float a = (x + y) / dot * 0.7071f, b = (x - y) / dot * 0.7071f, u = a - Math.round(a), q = b - Math.round(b);
				if (u * u + q * q < 0.30f * (0.40f - v)) times(c, 0.55f);
			}
			int xl = Math.max(0, x - d), xr = Math.min(w - 1, x + d), yu = Math.max(0, y - d), yd = Math.min(h - 1, y + d);
			float gx = l[y * w + xr] - l[y * w + xl], gy = l[yd * w + x] - l[yu * w + x], edge = Math.clamp(((float) Math.sqrt(gx * gx + gy * gy) - 0.10f) * 7f, 0f, 1f);
			times(c, 1 - 0.88f * edge);
		});
	}

	// ---------------------------------------------------------------- the frame

	private static final Color NIGHT = new Color(0x151A30), INK = new Color(0x2A2446), PAPER = new Color(0xF8F4EA), GOLD = new Color(0xFFC94A), CORAL = new Color(0xFF6F5E), ROSE = new Color(0xF0529C);
	private static final Color[] PARTY = {GOLD, CORAL, ROSE, new Color(0x62DDA0), new Color(0x7CC8FF), new Color(0xB79BFF)};
	private static final Map<String, Font> FONTS = new HashMap<>();

	/** One of OXYGEN's files: the launcher has them all in one place. */
	private static InputStream file(String folder, String name) {
		InputStream in = Darkroom.class.getResourceAsStream("/assets/oxygen/" + folder + "/" + name);
		return in != null ? in : Darkroom.class.getResourceAsStream("/" + name);
	}

	private static synchronized Font font(String name, double size, String text) {
		Font f = FONTS.computeIfAbsent(name, n -> {
			try (InputStream in = file("font", n + ".ttf")) {
				return Font.createFont(Font.TRUETYPE_FONT, in);
			} catch (Exception e) {
				return new Font(Font.SANS_SERIF, Font.PLAIN, 1);
			}
		});
		if (f.canDisplayUpTo(text) >= 0) f = new Font(Font.SANS_SERIF, name.equals("regular") ? Font.PLAIN : Font.BOLD, 1);
		return f.deriveFont((float) size);
	}

	private static Graphics2D pen(BufferedImage i) {
		Graphics2D g = i.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
		g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
		g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
		return g;
	}

	/** Words that get smaller until they fit. {@code side} is 0 for x at their left end, 0.5 for the middle, 1 for the right end. Returns how wide they are. */
	private static double words(Graphics2D g, String text, String font, double size, double x, double base, double side, double most, Color c, Color shadow) {
		if (text == null || text.isBlank()) return 0;
		Font f = font(font, size, text);
		FontMetrics m = g.getFontMetrics(f);
		double w = m.getStringBounds(text, g).getWidth();
		if (w > most) {
			f = f.deriveFont((float) (size * most / w));
			w = most;
		}
		g.setFont(f);
		float px = (float) (x - w * side), py = (float) base;
		if (shadow != null) {
			g.setColor(shadow);
			float deep = Math.max(1, f.getSize2D() / 16);
			g.drawString(text, px + deep * 0.5f, py + deep);
		}
		g.setColor(c);
		g.drawString(text, px, py);
		return w;
	}

	private static Color fade(Color c, double a) { return new Color(c.getRed(), c.getGreen(), c.getBlue(), (int) Math.round(255 * Math.clamp(a, 0, 1))); }

	public static BufferedImage frame(BufferedImage in, Order o) {
		int w = in.getWidth(), h = in.getHeight();
		double m = Math.min(w, h) / 100.0;
		return switch (o.frame) {
			case NONE -> in;
			case LINE -> line(in, o, w, h, m);
			case GLASS -> glass(in, o, w, h, m);
			case INSTANT -> instant(in, o, w, h, m);
			case STRIP -> strip(in, o, w, h, m);
			case CARD -> card(in, o, w, h, m);
			case COVER -> cover(in, o, w, h, m);
			case GARDEN -> garden(in, w, h);
			case YEAR -> year(in, o, w, h, m);
		};
	}

	private static BufferedImage line(BufferedImage i, Order o, int w, int h, double m) {
		Graphics2D g = pen(i);
		double at = 4 * m, t = Math.max(1, 0.34 * m);
		Shape r = new RoundRectangle2D.Double(at, at, w - 2 * at, h - 2 * at, 5 * m, 5 * m);
		if (!o.words.isBlank()) { // the line makes room for them
			double tw = Math.min(w * 0.7, font("medium", 4.6 * m, o.words).getStringBounds(o.words, g.getFontRenderContext()).getWidth()) + 5 * m;
			Area a = new Area(new Rectangle2D.Double(0, 0, w, h));
			a.subtract(new Area(new Rectangle2D.Double((w - tw) / 2, h - at - 3 * m, tw, 6 * m)));
			g.setClip(a);
		}
		g.setColor(new Color(0, 0, 0, 60));
		g.setStroke(new BasicStroke((float) (t * 2.2)));
		g.draw(r);
		g.setColor(Color.WHITE);
		g.setStroke(new BasicStroke((float) t));
		g.draw(r);
		g.setClip(null);
		words(g, o.words, "medium", 4.6 * m, w / 2.0, h - at + 1.6 * m, 0.5, w * 0.7, Color.WHITE, new Color(0, 0, 0, 130));
		g.dispose();
		return i;
	}

	private static BufferedImage glass(BufferedImage i, Order o, int w, int h, double m) {
		boolean some = !o.words.isBlank();
		int e = (int) Math.round(7 * m), low = (int) Math.round((some ? 14 : 7) * m), W = w + 2 * e, H = h + e + low;
		BufferedImage out = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = pen(out);
		BufferedImage back = soft(step(i, w, h), 16);
		double k = Math.max(W / (double) w, H / (double) h) * 1.08;
		g.drawImage(back, AffineTransform.getTranslateInstance((W - w * k) / 2, (H - h * k) / 2), null);
		g.drawImage(back, new AffineTransform(k, 0, 0, k, (W - w * k) / 2, (H - h * k) / 2), null);
		g.setColor(fade(NIGHT, 0.34));
		g.fillRect(0, 0, W, H);
		double r = 7 * m;
		for (int n = 9; n > 0; n--) { // a soft shadow
			g.setColor(new Color(2, 4, 12, 13));
			double s = n * 0.42 * m;
			g.fill(new RoundRectangle2D.Double(e - s, e - s + 0.9 * m, w + 2 * s, h + 2 * s, r + 2 * s, r + 2 * s));
		}
		Shape round = new RoundRectangle2D.Double(e, e, w, h, r, r);
		rounded(g, i, round, e, e);
		g.setColor(new Color(255, 255, 255, 110));
		g.setStroke(new BasicStroke((float) Math.max(1, 0.28 * m)));
		g.draw(round);
		if (some) {
			double side = o.date.isBlank() ? 0 : words(g, o.date, "regular", 3.4 * m, W - e - 1.2 * m, H - 5.0 * m, 1, w * 0.4, new Color(255, 255, 255, 190), null) + 4 * m;
			words(g, o.words, "medium", 5 * m, e + 1.2 * m, H - 4.9 * m, 0, w - side - 3 * m, Color.WHITE, null);
		}
		g.dispose();
		return out;
	}

	/** A picture in a shape with smooth edges; a clip alone would leave steps. */
	private static void rounded(Graphics2D to, BufferedImage i, Shape s, int x, int y) {
		BufferedImage cut = new BufferedImage(i.getWidth(), i.getHeight(), BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = pen(cut);
		g.translate(-x, -y);
		g.fill(s);
		g.setComposite(AlphaComposite.SrcIn);
		g.drawImage(i, x, y, null);
		g.dispose();
		to.drawImage(cut, x, y, null);
	}

	private static BufferedImage instant(BufferedImage i, Order o, int w, int h, double m) {
		int e = (int) Math.round(6 * m), low = (int) Math.round(19 * m), W = w + 2 * e, H = h + e + low;
		BufferedImage out = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = pen(out);
		g.setPaint(new GradientPaint(0, 0, new Color(0xFCFAF4), 0, H, new Color(0xEFE9DC)));
		g.fillRect(0, 0, W, H);
		g.drawImage(i, e, e, null);
		g.setPaint(new LinearGradientPaint(0, e, 0, e + h, new float[]{0, 0.05f, 1}, new Color[]{new Color(0, 0, 0, 70), new Color(0, 0, 0, 0), new Color(0, 0, 0, 0)}));
		g.fillRect(e, e, w, h);
		g.setColor(new Color(0, 0, 0, 46));
		g.setStroke(new BasicStroke((float) Math.max(1, 0.25 * m)));
		g.draw(new Rectangle2D.Double(e, e, w, h));
		double base = e + h + low * 0.60;
		if (o.words.isBlank()) words(g, o.date, "medium", 5.6 * m, W / 2.0, base, 0.5, w * 0.9, fade(INK, 0.86), null);
		else {
			double side = o.date.isBlank() ? 0 : words(g, o.date, "regular", 3.5 * m, W - e - m, base, 1, w * 0.4, fade(INK, 0.55), null) + 4 * m;
			words(g, o.words, "medium", 7 * m, e + m, base, 0, w - side - 2 * m, fade(INK, 0.92), null);
		}
		g.dispose();
		return out;
	}

	private static BufferedImage strip(BufferedImage i, Order o, int w, int h, double m) {
		int bar = (int) Math.round(11 * m), H = h + 2 * bar;
		BufferedImage out = new BufferedImage(w, H, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = pen(out);
		g.setColor(new Color(0x0F0D12));
		g.fillRect(0, 0, w, H);
		g.drawImage(i, 0, bar, null);
		int n = Math.max(4, (int) Math.round(w / (8.6 * m)));
		double each = w / (double) n, hw = each * 0.50, hh = 4.6 * m;
		g.setColor(new Color(0xF1ECE0));
		for (int k = 0; k < n; k++) for (double y : new double[]{1.5 * m, H - 1.5 * m - hh}) g.fill(new RoundRectangle2D.Double(k * each + (each - hw) / 2, y, hw, hh, 1.6 * m, 1.6 * m));
		Color c = new Color(0xFFA24A);
		double size = 2.5 * m, up = bar - 1.5 * m, down = H - bar + 2.9 * m;
		words(g, "OXYGEN", "bold", size, 3 * m, up, 0, w, c, null);
		words(g, "27", "bold", size, w / 2.0, up, 0.5, w, c, null);
		words(g, o.date, "bold", size, w - 3 * m, up, 1, w * 0.4, c, null);
		words(g, o.words, "bold", size, 3 * m, down, 0, w * 0.7, c, null);
		words(g, "27A", "bold", size, w - 3 * m, down, 1, w, c, null);
		g.dispose();
		return out;
	}

	private static BufferedImage card(BufferedImage i, Order o, int w, int h, double m) {
		int e = (int) Math.round(4.2 * m), W = w + 2 * e, H = h + 2 * e;
		BufferedImage out = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = pen(out);
		g.setColor(PAPER);
		g.fillRect(0, 0, W, H);
		g.drawImage(i, e, e, null);
		if (!o.words.isBlank()) {
			g.setPaint(new GradientPaint(0, (float) (e + h * 0.66), new Color(4, 6, 15, 0), 0, e + h, new Color(4, 6, 15, 150)));
			g.fillRect(e, (int) (e + h * 0.66), w, h - (int) (h * 0.66));
			words(g, o.words, "medium", 11 * m, e + 5 * m, e + h - 6 * m, 0, w - 12 * m, Color.WHITE, new Color(4, 6, 15, 120));
		}
		double sw = 17 * m, sh = 20.5 * m, sx = W - e - 4.5 * m - sw, sy = e + 4.5 * m;
		g.rotate(Math.toRadians(3), sx + sw / 2, sy + sh / 2);
		stamp(g, sx, sy, sw, sh, m);
		g.rotate(-Math.toRadians(3), sx + sw / 2, sy + sh / 2);
		mark(g, o.date, sx - 3.5 * m, sy + sh * 0.66, 8.6 * m, m);
		g.dispose();
		return out;
	}

	/** A stamp with the sun over the lake. */
	private static void stamp(Graphics2D g, double x, double y, double w, double h, double m) {
		Area a = new Area(new Rectangle2D.Double(x, y, w, h));
		double bite = w / 9;
		for (int k = 0; k <= 9; k++) for (double yy : new double[]{y, y + h}) a.subtract(new Area(new Ellipse2D.Double(x + k * bite - bite * 0.28, yy - bite * 0.28, bite * 0.56, bite * 0.56)));
		int n = (int) Math.round(h / bite);
		for (int k = 1; k < n; k++) for (double xx : new double[]{x, x + w}) a.subtract(new Area(new Ellipse2D.Double(xx - bite * 0.28, y + k * h / n - bite * 0.28, bite * 0.56, bite * 0.56)));
		g.translate(0.3 * m, 0.5 * m);
		g.setColor(new Color(0, 0, 0, 60));
		g.fill(a);
		g.translate(-0.3 * m, -0.5 * m);
		g.setColor(new Color(0xFFFDF6));
		g.fill(a);
		double e = 1.5 * m, px = x + e, py = y + e, pw = w - 2 * e, ph = h - 2 * e, sea = py + ph * 0.62;
		Shape was = g.getClip();
		g.clip(new Rectangle2D.Double(px, py, pw, ph));
		g.setPaint(new LinearGradientPaint(0, (float) py, 0, (float) sea, new float[]{0, 0.55f, 1}, new Color[]{new Color(0x6A4FB8), ROSE, new Color(0xFFB45E)}));
		g.fill(new Rectangle2D.Double(px, py, pw, ph));
		double r = pw * 0.27;
		g.setColor(new Color(0xFFE9A8));
		g.fill(new Ellipse2D.Double(px + pw / 2 - r, sea - r * 1.15, 2 * r, 2 * r));
		g.setColor(new Color(0x3A3C8C));
		g.fill(new Rectangle2D.Double(px, sea, pw, ph));
		g.setColor(new Color(0xFFD98A));
		for (int k = 0; k < 4; k++) g.fill(new Rectangle2D.Double(px + pw / 2 - r * (0.95 - k * 0.2), sea + (0.9 + k * 1.3) * m, 2 * r * (0.95 - k * 0.2), 0.55 * m));
		g.setColor(new Color(0x1E1B4A));
		double gx = px + pw * 0.22, gw = pw * 0.56, gy = sea - ph * 0.30; // a gate in the water
		g.fill(new Rectangle2D.Double(gx - 0.8 * m, gy, gw + 1.6 * m, 1.0 * m));
		g.fill(new Rectangle2D.Double(gx, gy + 2.0 * m, gw, 0.7 * m));
		for (double q : new double[]{gx + 0.9 * m, gx + gw - 1.9 * m}) g.fill(new Rectangle2D.Double(q, gy, 1.0 * m, sea - gy + 0.4 * m));
		g.setClip(was);
		words(g, "OXYGEN", "bold", 1.9 * m, px + pw / 2, py + ph - 0.9 * m, 0.5, pw, Color.WHITE, null);
	}

	/** What the post office prints over it. */
	private static void mark(Graphics2D g, String date, double cx, double cy, double r, double m) {
		g.setColor(new Color(30, 26, 60, 190));
		g.setStroke(new BasicStroke((float) (0.5 * m)));
		g.draw(new Ellipse2D.Double(cx - r, cy - r, 2 * r, 2 * r));
		g.draw(new Ellipse2D.Double(cx - r * 0.66, cy - r * 0.66, 1.32 * r, 1.32 * r));
		for (int k = -2; k <= 2; k++) { // waves over the stamp
			Path2D p = new Path2D.Double();
			double y = cy + k * r * 0.34, x0 = cx + Math.sqrt(Math.max(0, r * r - (y - cy) * (y - cy)));
			p.moveTo(x0, y);
			for (int s = 0; s < 4; s++) {
				double a = x0 + s * 4.4 * m;
				p.curveTo(a + 1.1 * m, y - 1.3 * m, a + 1.1 * m, y - 1.3 * m, a + 2.2 * m, y);
				p.curveTo(a + 3.3 * m, y + 1.3 * m, a + 3.3 * m, y + 1.3 * m, a + 4.4 * m, y);
			}
			g.draw(p);
		}
		AffineTransform was = g.getTransform();
		g.rotate(Math.toRadians(-14), cx, cy);
		words(g, date, "bold", 2.2 * m, cx, cy + 0.8 * m, 0.5, r * 1.16, new Color(30, 26, 60, 210), null);
		g.setTransform(was);
		arc(g, "OXYGEN POST", cx, cy, r * 0.74, 1.9 * m);
	}

	private static void arc(Graphics2D g, String text, double cx, double cy, double r, double size) {
		Font f = font("bold", size, text);
		g.setFont(f);
		g.setColor(new Color(30, 26, 60, 210));
		FontMetrics m = g.getFontMetrics();
		double all = m.stringWidth(text) * 1.25 / r, a = -Math.PI / 2 - all / 2;
		AffineTransform was = g.getTransform();
		for (char c : text.toCharArray()) {
			double one = m.charWidth(c) * 1.25 / r;
			g.rotate(a + one / 2 + Math.PI / 2, cx, cy);
			g.drawString(String.valueOf(c), (float) (cx - m.charWidth(c) / 2.0), (float) (cy - r));
			g.setTransform(was);
			a += one;
		}
	}

	/** Like the cover of a game: dark below, with large words. */
	private static BufferedImage cover(BufferedImage i, Order o, int w, int h, double m) {
		Graphics2D g = pen(i);
		g.setPaint(new LinearGradientPaint(0, (float) (h * 0.45), 0, h, new float[]{0, 0.6f, 1}, new Color[]{new Color(6, 8, 18, 0), new Color(6, 8, 18, 130), new Color(6, 8, 18, 225)}));
		g.fillRect(0, (int) (h * 0.45), w, h);
		g.setPaint(new GradientPaint(0, 0, new Color(6, 8, 18, 110), 0, (float) (h * 0.2), new Color(6, 8, 18, 0)));
		g.fillRect(0, 0, w, (int) (h * 0.2));
		String big = (o.words.isBlank() ? "My world" : o.words).toUpperCase(java.util.Locale.ROOT);
		double size = 19 * m, e = 6 * m;
		Font f = font("chunky", size, big);
		double tw = f.getStringBounds(big, g.getFontRenderContext()).getWidth();
		if (tw > w - 2 * e) f = f.deriveFont((float) (size *= (w - 2 * e) / tw));
		double base = h - e - (o.date.isBlank() ? 0 : 6 * m);
		g.setFont(f);
		g.setColor(new Color(4, 6, 15, 200));
		g.drawString(big, (float) (e + size * 0.05), (float) (base + size * 0.05));
		g.setPaint(new LinearGradientPaint((float) e, 0, (float) (e + Math.max(1, Math.min(tw, w - 2 * e))), 0, new float[]{0, 0.55f, 1}, new Color[]{GOLD, CORAL, ROSE}));
		g.drawString(big, (float) e, (float) base);
		words(g, o.date, "medium", 4 * m, e, h - e, 0, w - 2 * e, new Color(255, 255, 255, 215), null);
		words(g, "OXYGEN", "chunky", 4.4 * m, w - e, e + 3.4 * m, 1, w, new Color(255, 255, 255, 230), new Color(4, 6, 15, 110));
		g.dispose();
		return i;
	}

	/** Pixel plants in the corners; tools/garden.py draws them. */
	private static BufferedImage garden(BufferedImage i, int w, int h) {
		Graphics2D g = i.createGraphics();
		int one = Math.max(1, Math.round(Math.min(w, h) / 135f));
		for (String n : new String[]{"upper", "lower"}) try (InputStream in = file("textures/photo", "garden_" + n + ".png")) {
			BufferedImage p = javax.imageio.ImageIO.read(in);
			int pw = p.getWidth() * one, ph = p.getHeight() * one;
			g.drawImage(p, n.equals("upper") ? 0 : w - pw, n.equals("upper") ? 0 : h - ph, pw, ph, null);
		} catch (Exception e) {
			// a picture without plants is still a picture
		}
		g.dispose();
		return i;
	}

	private static BufferedImage year(BufferedImage i, Order o, int w, int h, double m) {
		Graphics2D g = pen(i);
		Random r = new Random(2027);
		g.setPaint(new GradientPaint(0, (float) (h * 0.55), new Color(10, 8, 30, 0), 0, h, new Color(10, 8, 30, 205)));
		g.fillRect(0, (int) (h * 0.55), w, h);
		burst(g, w - 17 * m, 19 * m, 15 * m, m, r, GOLD, CORAL);
		burst(g, 15 * m, 24 * m, 11 * m, m, r, ROSE, new Color(0xB79BFF));
		if (w > h * 1.2) burst(g, w * 0.73, 11 * m, 7 * m, m, r, new Color(0x7CC8FF), new Color(0x62DDA0));
		int one = Math.max(1, (int) Math.round(m * 0.9));
		for (int n = 0; n < w / m * 0.55; n++) { // paper that falls
			double x = r.nextDouble() * w, y = Math.pow(r.nextDouble(), 1.7) * h * 0.95, s = one * (0.8 + r.nextDouble());
			AffineTransform was = g.getTransform();
			g.rotate(r.nextDouble() * Math.PI, x, y);
			g.setColor(fade(PARTY[r.nextInt(PARTY.length)], 0.92));
			g.fill(new Rectangle2D.Double(x, y, s * 1.7, s));
			g.setTransform(was);
		}
		double size = 30 * m, e = 6 * m;
		Font f = font("chunky", size, o.year);
		double tw = f.getStringBounds(o.year, g.getFontRenderContext()).getWidth(), base = h - e - (o.words.isBlank() ? 0 : 8.5 * m);
		g.setFont(f);
		g.setColor(new Color(10, 8, 30, 210));
		g.drawString(o.year, (float) ((w - tw) / 2 + size * 0.05), (float) (base + size * 0.05));
		g.setPaint(new LinearGradientPaint((float) ((w - tw) / 2), 0, (float) ((w + tw) / 2), 0, new float[]{0, 0.5f, 1}, new Color[]{GOLD, CORAL, ROSE}));
		g.drawString(o.year, (float) ((w - tw) / 2), (float) base);
		words(g, o.words, "medium", 6 * m, w / 2.0, h - e, 0.5, w * 0.84, Color.WHITE, new Color(10, 8, 30, 160));
		g.dispose();
		return i;
	}

	private static void burst(Graphics2D g, double cx, double cy, double r, double m, Random rnd, Color a, Color b) {
		for (int n = 0; n < 26; n++) {
			double w = Math.PI * 2 * n / 26 + rnd.nextDouble() * 0.1, far = r * (n % 2 == 0 ? 1 : 0.66) * (0.92 + rnd.nextDouble() * 0.16);
			for (int k = 2; k <= 7; k++) {
				double t = k / 7.0, x = cx + Math.cos(w) * far * t, y = cy + Math.sin(w) * far * t + 0.10 * r * t * t, s = m * (0.35 + 0.75 * t);
				g.setColor(fade(n % 2 == 0 ? a : b, 0.25 + 0.75 * t));
				g.fill(new Rectangle2D.Double(x - s / 2, y - s / 2, s, s));
			}
		}
	}
}
