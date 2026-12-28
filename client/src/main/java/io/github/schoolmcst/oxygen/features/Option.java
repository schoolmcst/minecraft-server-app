package io.github.schoolmcst.oxygen.features;

import java.util.List;
import java.util.function.DoubleFunction;

/** One line on a feature's settings sheet. */
public sealed interface Option {
	String label();

	record Flip(String key, String label, boolean def) implements Option { }

	record Slide(String key, String label, double min, double max, double step, double def, DoubleFunction<String> show) implements Option { }

	record Pick(String key, String label, List<String> names, int def) implements Option { }

	record Color(String key, String label, int def) implements Option { }

	record Act(String label, String button, Runnable run) implements Option { }
}
