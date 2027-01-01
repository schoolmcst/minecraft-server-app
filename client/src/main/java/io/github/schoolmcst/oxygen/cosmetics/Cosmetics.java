package io.github.schoolmcst.oxygen.cosmetics;

import io.github.schoolmcst.oxygen.Config;
import io.github.schoolmcst.oxygen.Oxygen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.core.ClientAsset;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Function;
import java.util.function.Supplier;

/** Everything you can wear. All free, all drawn for OXYGEN. {@link Look} is how friends see it. */
public final class Cosmetics {
	private Cosmetics() { }

	public record Cape(String id, String name) {
		public Identifier texture() { return Oxygen.id("textures/cape/" + id + ".png"); }
	}

	/** A sheet with a picture of each extra, each trail and each aura, in the order in which they are listed (tools/wear.py). */
	public static final Identifier MARKS = Oxygen.id("textures/gui/marks.png");

	public record Trail(String id, String name, Supplier<ParticleOptions> what, int every, double rise) { }

	public record Extra(String id, String name) { }

	/** Cape pictures are this many times finer than the game's own 64 by 32. */
	public static final int CAPE_W = 512, CAPE_H = 256;

	public static final List<Cape> CAPES = List.of(
			new Cape("o2", "Oxygen"), new Cape("lake", "The lake"), new Cape("koi", "Koi"), new Cape("galaxy", "Galaxy"),
			new Cape("fireworks", "Fireworks"), new Cape("aurora", "Aurora"), new Cape("rainbow", "Rainbow"), new Cape("checkers", "Checkers"),
			new Cape("bubbles", "Bubbles"), new Cape("tide", "Tide"), new Cape("ember", "Ember"), new Cape("canopy", "Canopy"),
			new Cape("sunrise", "Sunrise"), new Cape("frost", "Frost"), new Cape("night", "Night sky"), new Cape("petal", "Petals"),
			new Cape("table", "Periodic"), new Cape("lab", "Lab notes"));

	private static final int[] CONFETTI = {0xFFC94A, 0xFF6F5E, 0xF0529C, 0x62DDA0, 0x7CC8FF, 0xB79BFF};

	public static final List<Trail> TRAILS = List.of(
			new Trail("o2", "Oxygen dust", () -> new DustParticleOptions(0xFF6257, 1.1f), 1, 0.15),
			new Trail("mint", "Mint dust", () -> new DustParticleOptions(0x7FE0B0, 1.1f), 1, 0.15),
			new Trail("stars", "Stardust", () -> ParticleTypes.END_ROD, 3, 0.1),
			new Trail("embers", "Embers", () -> ParticleTypes.SMALL_FLAME, 2, 0.1),
			new Trail("snow", "Snow", () -> ParticleTypes.SNOWFLAKE, 1, 0.3),
			new Trail("hearts", "Hearts", () -> ParticleTypes.HEART, 6, 0.4),
			new Trail("notes", "Notes", () -> ParticleTypes.NOTE, 5, 0.4),
			new Trail("blossom", "Blossom", () -> ParticleTypes.CHERRY_LEAVES, 2, 0.9),
			new Trail("sparks", "Sparks", () -> ParticleTypes.ELECTRIC_SPARK, 1, 0.2),
			new Trail("souls", "Blue fire", () -> ParticleTypes.SOUL_FIRE_FLAME, 2, 0.1),
			new Trail("confetti", "Confetti", () -> new DustParticleOptions(CONFETTI[ThreadLocalRandom.current().nextInt(CONFETTI.length)], 1f), 1, 1.1),
			new Trail("rainbow", "Rainbow", () -> new DustParticleOptions(rainbow(System.currentTimeMillis() % 3000 / 3000f), 1.1f), 1, 0.15),
			new Trail("bubbles", "Bubbles", () -> ParticleTypes.BUBBLE_POP, 1, 0.8));

	public static final List<Extra> EXTRAS = List.of(
			new Extra("glasswings", "Glass wings"), new Extra("butterfly", "Butterfly"), new Extra("dragonwings", "Dragon wings"), new Extra("angelwings", "Angel wings"),
			new Extra("icewings", "Ice wings"), new Extra("emberwings", "Ember wings"), new Extra("orbit", "Orbiting atoms"), new Extra("halo", "Halo"));

	/** The color at this place of a rainbow, from 0 to 1. */
	private static int rainbow(float at) {
		int c = 0;
		for (int i = 0; i < 3; i++) c = c << 8 | Math.round(255 * Math.clamp(Math.abs((at * 6 + new int[]{0, 4, 2}[i]) % 6 - 3) - 1, 0.12f, 1f));
		return c;
	}

	/** What you wore before the last surprises. */
	private static final Deque<Look> EARLIER = new ArrayDeque<>();

	/** Something of everything, picked by chance. */
	public static void surprise() {
		EARLIER.push(Look.mine());
		put(new Look(any(CAPES, Cape::id, 0.9), any(Wear.HATS, Wear.Thing::id, 0.9), any(Wear.PETS, Wear.Thing::id, 0.85), any(EXTRAS, Extra::id, 0.75), any(TRAILS, Trail::id, 0.6), any(Aura.ALL, Aura.Thing::id, 0.6)));
	}

	private static <T> String any(List<T> all, Function<T, String> id, double often) {
		ThreadLocalRandom r = ThreadLocalRandom.current();
		return r.nextDouble() < often ? id.apply(all.get(r.nextInt(all.size()))) : "";
	}

	public static boolean earlier() { return !EARLIER.isEmpty(); }

	/** Back to what you wore before. */
	public static void back() { if (earlier()) put(EARLIER.pop()); }

	private static void put(Look l) {
		Config.set("wear.cape", l.cape());
		Config.set("wear.hat", l.hat());
		Config.set("wear.pet", l.pet());
		Config.set("wear.extra", l.extra());
		Config.set("wear.trail", l.trail());
		Config.set("wear.aura", l.aura());
	}

	public static String worn(String slot) { return Config.str("wear." + slot, ""); }

	public static void wear(String slot, String id) { Config.set("wear." + slot, id.equals(worn(slot)) ? "" : id); }

	private static Cape cape(String id) {
		for (Cape c : CAPES) if (c.id.equals(id)) return c;
		return null;
	}

	/** Puts the cape of this look on a character that is about to be drawn. */
	public static void wearCape(AvatarRenderState who, Look l) {
		Cape c = cape(l.cape());
		if (c == null) return;
		PlayerSkin s = who.skin;
		ClientAsset.Texture t = new ClientAsset.ResourceTexture(c.texture(), c.texture());
		who.skin = new PlayerSkin(s.body(), t, t, s.model(), s.secure());
		who.showCape = true;
	}

	private static final Map<Integer, Vec3> BEFORE = new HashMap<>();
	private static int ticks;

	/** You and everybody around you. */
	public static void tickTrails(Minecraft mc) {
		ClientLevel level = mc.level;
		if (level == null || mc.player == null || mc.isPaused()) {
			BEFORE.clear();
			return;
		}
		ticks++;
		if (ticks % 200 == 0) BEFORE.keySet().removeIf(id -> level.getEntity(id) == null);
		for (AbstractClientPlayer p : level.players()) trail(level, p, Look.of(p, p.getSkin()).trail());
	}

	private static void trail(ClientLevel level, AbstractClientPlayer p, String id) {
		if (id.isEmpty()) return;
		Vec3 now = p.position();
		Vec3 was = BEFORE.put(p.getId(), now);
		if (was == null || p.isInvisible() || p.isSpectator() || p.isShiftKeyDown()) return;
		double moved = Math.hypot(now.x - was.x, now.z - was.z);
		if (moved < 0.05 || moved > 8) return;
		for (Trail t : TRAILS) {
			if (!t.id.equals(id) || ticks % t.every != 0) continue;
			RandomSource r = p.getRandom();
			ParticleOptions what = t.what.get();
			for (int i = 0; i < (t.every == 1 ? 2 : 1); i++) {
				double k = r.nextDouble();
				level.addParticle(what, was.x + (now.x - was.x) * k + (r.nextDouble() - 0.5) * 0.45, now.y + 0.05 + r.nextDouble() * t.rise,
						was.z + (now.z - was.z) * k + (r.nextDouble() - 0.5) * 0.45, 0, 0.01, 0);
			}
		}
	}
}
