package io.github.schoolmcst.oxygen.features;

import io.github.schoolmcst.oxygen.Config;
import io.github.schoolmcst.oxygen.Oxygen;
import io.github.schoolmcst.oxygen.ui.Sign;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;
import net.minecraft.server.level.ParticleStatus;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** The game's own video settings in three steps, for everybody who just wants it fast or beautiful. What was set before is kept as "Yours". */
public final class Quality {
	private Quality() { }

	public record Step(String id, Sign sign, String name, String blurb, Map<String, String> values) { }

	/** One of the game's settings, and how its value is written down. */
	private record Knob<T>(String id, Function<Options, OptionInstance<T>> of, Function<String, T> read) {
		String now(Options o) { return String.valueOf(of.apply(o).get()); }

		void turn(Options o, String to) {
			if (to != null && !to.equals(now(o))) of.apply(o).set(read.apply(to));
		}
	}

	private static final List<Knob<?>> KNOBS = List.of(
			new Knob<>("distance", Options::renderDistance, Integer::valueOf),
			new Knob<>("alive", Options::simulationDistance, Integer::valueOf),
			new Knob<>("entities", Options::entityDistanceScaling, Double::valueOf),
			new Knob<>("clouds", Options::cloudStatus, CloudStatus::valueOf),
			new Knob<>("particles", Options::particles, ParticleStatus::valueOf),
			new Knob<>("shadows", Options::entityShadows, Boolean::valueOf),
			new Knob<>("corners", Options::ambientOcclusion, Boolean::valueOf),
			new Knob<>("leaves", Options::cutoutLeaves, Boolean::valueOf),
			new Knob<>("blend", Options::biomeBlendRadius, Integer::valueOf),
			new Knob<>("rain", Options::weatherRadius, Integer::valueOf),
			new Knob<>("vsync", Options::enableVsync, Boolean::valueOf),
			new Knob<>("limit", Options::framerateLimit, Integer::valueOf));

	/** The far one needs a gigabyte for the game, or it allows no more than 16. */
	private static final String FAR = Runtime.getRuntime().maxMemory() >= 1_000_000_000L ? "20" : "16";

	private static final List<Step> OURS = List.of(
			step("fast", Sign.BOLT, "Fast", "Most FPS", "8", "5", "0.75", "OFF", "DECREASED", "false", "true", "false", "1", "5", "false", "260"),
			step("even", Sign.GAUGE, "Balanced", "A bit of both", "12", "8", "1.0", "FAST", "ALL", "true", "true", "true", "2", "10", "true", "120"),
			step("pretty", Sign.SPARKLE, "Beautiful", "For a strong PC", FAR, "12", "1.5", "FANCY", "ALL", "true", "true", "true", "5", "10", "true", "120"));

	private static Step step(String id, Sign sign, String name, String blurb, String... values) {
		Map<String, String> m = new LinkedHashMap<>();
		for (int i = 0; i < values.length; i++) m.put(KNOBS.get(i).id, values[i]);
		return new Step(id, sign, name, blurb, m);
	}

	/** Ours, and before them what was set by hand, if one of ours has replaced it. */
	public static List<Step> all() {
		List<Step> all = new ArrayList<>(OURS);
		String mine = Config.str("quality.mine", "");
		if (mine.isEmpty()) return all;
		Map<String, String> m = new LinkedHashMap<>();
		for (String s : mine.split(";")) if (s.indexOf('=') > 0) m.put(s.substring(0, s.indexOf('=')), s.substring(s.indexOf('=') + 1));
		all.add(0, new Step("mine", Sign.USER, "Yours", "As it was", m));
		return all;
	}

	public static boolean on(Step s) {
		Options o = Oxygen.mc().options;
		for (Knob<?> k : KNOBS) if (s.values.containsKey(k.id) && !s.values.get(k.id).equals(k.now(o))) return false;
		return true;
	}

	public static void use(Step s) {
		Options o = Oxygen.mc().options;
		if (all().stream().noneMatch(Quality::on)) { // set by hand, not one of these
			StringBuilder mine = new StringBuilder();
			for (Knob<?> k : KNOBS) mine.append(mine.isEmpty() ? "" : ";").append(k.id).append('=').append(k.now(o));
			Config.set("quality.mine", mine.toString());
		}
		for (Knob<?> k : KNOBS) k.turn(o, s.values.get(k.id));
		o.save(); // also tells the server how far we look now
	}
}
