package io.github.schoolmcst.oxygen.features;

import java.util.ArrayDeque;

/** Counts mouse clicks over the last second, and hits in a row. */
public final class Clicks {
	private Clicks() { }

	private static final ArrayDeque<Long> LEFT = new ArrayDeque<>(), RIGHT = new ArrayDeque<>();

	public static void pressed(boolean left) {
		ArrayDeque<Long> q = left ? LEFT : RIGHT;
		synchronized (q) { q.add(System.currentTimeMillis()); }
	}

	private static int count(ArrayDeque<Long> q) {
		long cut = System.currentTimeMillis() - 1000;
		synchronized (q) {
			while (!q.isEmpty() && q.peek() < cut) q.poll();
			return q.size();
		}
	}

	public static int left() { return count(LEFT); }

	public static int right() { return count(RIGHT); }
}
