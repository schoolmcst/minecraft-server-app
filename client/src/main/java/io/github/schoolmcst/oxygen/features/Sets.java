package io.github.schoolmcst.oxygen.features;

import io.github.schoolmcst.oxygen.Config;
import io.github.schoolmcst.oxygen.ui.Sign;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Features that go well together, on with one click. What you had on before is kept as a set of its own. */
public final class Sets {
	private Sets() { }

	public record Kit(String id, Sign sign, String name, String blurb, List<String> features) { }

	private static final List<Kit> OURS = List.of(
			new Kit("explore", Sign.COMPASS, "Explorer", "Compass, places, biome, day", List.of("coords", "compass", "biome", "day", "clock", "waypoints", "seen")),
			new Kit("build", Sign.CUBE, "Builder", "Outline, item count, light", List.of("coords", "held", "outline", "bright", "norain", "light", "details", "seen", "breaking")),
			new Kit("fight", Sign.BURST, "Fighter", "Keys, combo, reach, armor", List.of("keys", "cps", "combo", "reach", "armor", "potions", "ping", "lowfire", "noshake", "lowhealth", "hitcolor", "breaking")),
			new Kit("race", Sign.STOPWATCH, "Racer", "Stopwatch, speed, sprint", List.of("coords", "watch", "speed", "sprint", "fps")),
			new Kit("numbers", Sign.GAUGE, "Numbers", "FPS, ping, memory", List.of("fps", "ping", "memory", "server", "played", "pings")),
			new Kit("none", Sign.CROSS, "Nothing", "All of these off", List.of()));

	/** Only these are switched by a set. Zoom and the others stay as they are. */
	private static final Set<String> TOUCHED = new HashSet<>();

	static { for (Kit k : OURS) TOUCHED.addAll(k.features); }

	/** Ours, and before them what you had chosen yourself, if a set has replaced it. */
	public static List<Kit> all() {
		List<Kit> all = new ArrayList<>(OURS);
		String mine = Config.str("sets.mine", "");
		if (!mine.isEmpty()) all.add(0, new Kit("mine", Sign.USER, "Yours", "What you had before", List.of(mine.split(","))));
		return all;
	}

	private static Set<String> on() {
		Set<String> on = new HashSet<>();
		for (Feature f : Features.ALL) if (f.on() && TOUCHED.contains(f.id)) on.add(f.id);
		return on;
	}

	public static boolean on(Kit k) { return on().equals(Set.copyOf(k.features)); }

	public static void use(Kit k) {
		Set<String> on = on();
		if (all().stream().noneMatch(Sets::on)) Config.set("sets.mine", String.join(",", on)); // your own choice, not one of these
		for (Feature f : Features.ALL) if (TOUCHED.contains(f.id)) f.set(k.features.contains(f.id));
	}
}
