package io.github.schoolmcst.oxygen.features;

import io.github.schoolmcst.oxygen.Config;
import io.github.schoolmcst.oxygen.ui.Skin;
import io.github.schoolmcst.oxygen.ui.Skin.Face;
import io.github.schoolmcst.oxygen.ui.Ui;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntList;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.component.FireworkExplosion;
import net.minecraft.world.level.levelgen.Heightmap;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

/**
 * New Year's Eve: a clock in the menus, the last ten seconds in large numbers, and at midnight, by the clock of the computer, fireworks over
 * wherever you are. Only on your own screen, and only this once a year.
 */
public final class NewYear {
	/** How many seconds the fireworks last. */
	private static final int SHOW = 80;
	private static final int[] COLORS = {0xFFC533, 0xFF6F5E, 0xF0529C, 0x5CE08A, 0x7CD7FF, 0xC7A6FF, 0xFFF3D0};
	private static final FireworkExplosion.Shape[] SHAPES = {FireworkExplosion.Shape.LARGE_BALL, FireworkExplosion.Shape.LARGE_BALL, FireworkExplosion.Shape.SMALL_BALL,
			FireworkExplosion.Shape.STAR, FireworkExplosion.Shape.BURST, FireworkExplosion.Shape.CREEPER};

	private static LocalDateTime pretended;
	private static long since;

	private NewYear() { }

	/** For tests: the clock goes on from this moment; null for the real one. */
	public static void pretend(LocalDateTime from) {
		pretended = from;
		since = System.nanoTime();
	}

	private static LocalDateTime now() { return pretended == null ? LocalDateTime.now() : pretended.plusNanos(System.nanoTime() - since); }

	/** Whether it is worth a switch on the Look page. */
	public static boolean near() {
		LocalDateTime d = now();
		return d.getMonthValue() == 12 && d.getDayOfMonth() > 25 || d.getDayOfYear() == 1;
	}

	/** Seconds until midnight on the last day of the year, below zero on the first day of the next one, and null on all the others or when it is switched off. */
	public static Double left() {
		LocalDateTime d = now();
		if (d.getDayOfYear() != 1 && (d.getMonthValue() != 12 || d.getDayOfMonth() != 31) || !Config.bool("look.newyear", true)) return null;
		LocalDateTime midnight = LocalDateTime.of(d.getDayOfYear() == 1 ? d.getYear() : d.getYear() + 1, 1, 1, 0, 0);
		return Duration.between(d, midnight).toMillis() / 1000.0;
	}

	/** For the menus: "2027 in 7:21:05", "Happy New Year!" on the day after, or null. */
	public static String line() {
		Double left = left();
		if (left == null) return null;
		if (left <= 0) return "Happy New Year!";
		long s = (long) Math.ceil(left);
		return now().getYear() + 1 + " in " + (s >= 3600 ? "%d:%02d:%02d".formatted(s / 3600, s / 60 % 60, s % 60) : "%d:%02d".formatted(s / 60, s % 60));
	}

	// ---------------------------------------------------------------- in the world

	static void draw(Ui ui, int sw, int sh) {
		Double left = left();
		if (left == null || left > 10 || left < -9) return;
		float mid = sw / 2f, base = sh * 0.36f;
		if (left > 0) {
			float part = (float) (Math.ceil(left) - left);
			ui.huge(String.valueOf((int) Math.ceil(left)), mid, base, 72, Skin.alpha(Skin.SUN, Math.clamp(Math.min(part / 0.1f, (1 - part) / 0.3f), 0.02f, 1)));
		} else {
			float light = (float) Math.clamp(Math.min(-left / 0.2, (9 + left) / 1.5), 0.02, 1);
			ui.huge(String.valueOf(now().getYear()), mid, base, 72, Skin.alpha(Skin.SUN, light));
			ui.largeOnSky("Happy New Year!", mid, base + 24, 15, Face.MEDIUM, Skin.white(light), 0.5f, sw - 20);
		}
	}

	/** A light on its way up. */
	private static final class Rocket {
		double x, y, z, step;
		int ticks;
	}

	private static final List<Rocket> FLYING = new ArrayList<>();
	private static final Random R = new Random();
	private static int wait;

	public static void tick(Minecraft mc) {
		if (mc.isPaused()) return;
		ClientLevel level = mc.level;
		Double left = level == null || mc.player == null ? null : left();
		if (left == null) {
			FLYING.clear();
			return;
		}
		if (left <= 0 && left > -SHOW && --wait <= 0) {
			boolean many = left > -4 || left < 12 - SHOW; // at the start and at the end
			wait = many ? 2 + R.nextInt(3) : 7 + R.nextInt(12);
			launch(mc, level);
		}
		for (Iterator<Rocket> i = FLYING.iterator(); i.hasNext(); ) {
			Rocket r = i.next();
			r.y += r.step;
			level.addParticle(ParticleTypes.FIREWORK, true, true, r.x, r.y, r.z, R.nextGaussian() * 0.03, -0.12, R.nextGaussian() * 0.03);
			if (--r.ticks > 0) continue;
			i.remove();
			int n = R.nextInt(3) == 0 ? 2 : 1;
			List<FireworkExplosion> bursts = new ArrayList<>();
			for (int j = 0; j < n; j++) bursts.add(new FireworkExplosion(SHAPES[R.nextInt(SHAPES.length)], colors(), R.nextBoolean() ? colors() : IntList.of(), R.nextInt(3) > 0, R.nextInt(3) == 0));
			level.createFireworks(r.x, r.y, r.z, 0, 0, 0, bursts, true);
		}
	}

	/** Most of them where you are looking, so that you don't miss them. */
	private static void launch(Minecraft mc, ClientLevel level) {
		double way = Math.toRadians(mc.player.getYRot() + 90 + R.nextGaussian() * 45), far = 16 + R.nextDouble() * 24;
		Rocket r = new Rocket();
		r.x = mc.player.getX() + Math.cos(way) * far;
		r.z = mc.player.getZ() + Math.sin(way) * far;
		double ground = Math.max(mc.player.getY() - 6, level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(r.x), (int) Math.floor(r.z)));
		r.y = ground;
		r.ticks = 14 + R.nextInt(8);
		r.step = (Math.max(ground, mc.player.getY()) + 14 + R.nextDouble() * 14 - ground) / r.ticks;
		FLYING.add(r);
		level.playLocalSound(r.x, r.y, r.z, SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.AMBIENT, 2, 0.95f + R.nextFloat() * 0.1f, false);
	}

	private static IntList colors() {
		IntList l = new IntArrayList();
		for (int i = 0, n = 1 + R.nextInt(2); i < n; i++) l.add(COLORS[R.nextInt(COLORS.length)]);
		return l;
	}
}
