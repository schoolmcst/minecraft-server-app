package io.github.schoolmcst.oxygen.features;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.schoolmcst.oxygen.Config;
import io.github.schoolmcst.oxygen.Oxygen;
import io.github.schoolmcst.oxygen.mixin.ContainerAccessor;
import io.github.schoolmcst.oxygen.ui.Glass;
import io.github.schoolmcst.oxygen.ui.Sign;
import io.github.schoolmcst.oxygen.ui.Skin;
import io.github.schoolmcst.oxygen.ui.Ui;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import java.util.Locale;

/**
 * Help with chests and your bag: a button that sorts, a search, and moving things by dragging and with the wheel. All of it is made of clicks that a hand could
 * make too, in the order in which the game itself would send them, so nothing can get lost.
 * Hypixel doesn't allow such help, so there only the search is left, which is nothing but light on your own screen.
 */
public final class Bags {
	private Bags() { }

	private record Click(int slot, int button, ContainerInput how) { }

	private static final Ui ui = new Ui();
	private static final Deque<Click> TODO = new ArrayDeque<>();
	private static AbstractContainerScreen<?> on;
	private static String find = "";
	private static boolean searching;
	private static Slot last; // where the mouse was while dragging

	// ---------------------------------------------------------------- hooking in

	/** A screen has opened (or was laid out again). */
	public static void add(Minecraft mc, Screen screen) {
		if (!Features.BAGS.on() || !(screen instanceof AbstractContainerScreen<?> s) || screen instanceof CreativeModeInventoryScreen) return;
		if (on != s) {
			on = s;
			TODO.clear();
			searching = false;
			find = "";
		}
		ScreenEvents.afterExtract(screen).register((x, g) -> Oxygen.guard("Inventory helper", () -> draw(mc, s, g)));
		ScreenEvents.afterTick(screen).register(x -> Oxygen.guard("Sorting", () -> work(mc, s)));
		ScreenEvents.remove(screen).register(x -> Oxygen.guard("Sorting", () -> finish(mc, s)));
		ScreenMouseEvents.allowMouseClick(screen).register((x, e) -> !click(s, e));
		ScreenMouseEvents.allowMouseDrag(screen).register((x, e, a, b) -> !drag(mc, s, e));
		ScreenMouseEvents.allowMouseRelease(screen).register((x, e) -> {
			last = null;
			return true;
		});
		ScreenMouseEvents.allowMouseScroll(screen).register((x, mx, my, a, b) -> !wheel(mc, s, b));
		ScreenKeyboardEvents.allowKeyPress(screen).register((x, e) -> !key(e));
		ScreenKeyboardEvents.allowCharType(screen).register((x, e) -> {
			if (!searching) return true;
			if (find.length() < 30) find += e.codepointAsString();
			return false;
		});
	}

	/** Whether this server is fine with help that clicks. */
	static boolean fine(Minecraft mc) {
		if (mc.getCurrentServer() == null) return true;
		String ip = mc.getCurrentServer().ip.toLowerCase(Locale.ROOT).replaceFirst(":\\d+$", "");
		return !ip.equals("hypixel.net") && !ip.endsWith(".hypixel.net");
	}

	private static boolean option(String name) { return Config.bool("f.bags." + name, true); }

	// ---------------------------------------------------------------- what is in front of you

	/** The places that can be sorted together: a chest, or your bag without the bar at the bottom. */
	private static List<Slot> part(AbstractContainerScreen<?> s, Slot.Section which) {
		List<Slot> l = new ArrayList<>();
		for (Slot x : s.getMenu().slots) if (x.getSection() == which && x.isActive() && !x.isFake()) l.add(x);
		return l;
	}

	/** Servers make menus out of chests, where every click does something. Those have names of their own and things with notes on them. */
	private static boolean menu(AbstractContainerScreen<?> s, List<Slot> in) {
		if (s.getTitle().getContents() instanceof TranslatableContents) return false;
		for (Slot x : in) if (x.getItem().has(DataComponents.LORE)) return true;
		return false;
	}

	private static void draw(Minecraft mc, AbstractContainerScreen<?> s, GuiGraphicsExtractor g) {
		ContainerAccessor at = (ContainerAccessor) s;
		int left = at.oxygen$left(), top = at.oxygen$top();
		ui.begin(g);
		if (searching && !find.isBlank()) {
			String want = find.trim().toLowerCase(Locale.ROOT);
			for (Slot x : s.getMenu().slots) {
				if (!x.isActive()) continue;
				boolean hit = fits(x.getItem(), want);
				if (!hit) g.fill(left + x.x, top + x.y, left + x.x + 16, top + x.y + 16, 0xB40B0D18);
				else ui.frame(left + x.x - 1, top + x.y - 1, 18, 18, Skin.accent());
			}
		}
		boolean sorts = option("sort") && fine(mc);
		for (Slot.Section which : new Slot.Section[]{Slot.Section.CONTAINER, Slot.Section.INVENTORY}) {
			List<Slot> in = part(s, which);
			if (in.size() < 9) continue;
			int right = in.stream().mapToInt(x -> x.x).max().orElse(0) + 17, y = in.stream().mapToInt(x -> x.y).min().orElse(0) - 14;
			if (sorts && !(which == Slot.Section.CONTAINER && menu(s, in))) {
				knob(s, "sort" + which, Sign.SORT, "Sort", left + right - 12, top + y, () -> sort(mc, s, in));
				right -= 14;
			}
			boolean first = which == Slot.Section.CONTAINER || part(s, Slot.Section.CONTAINER).size() < 9;
			if (!option("find") || !first) continue;
			if (searching) field(left + right - 82, top + y, 82);
			else knob(s, "find", Sign.SEARCH, "Search", left + right - 12, top + y, () -> searching = true);
		}
		ui.end(s.width, s.height);
	}

	private static void knob(AbstractContainerScreen<?> s, String id, Sign sign, String tip, int x, int y, Runnable act) {
		boolean over = ui.hover(x, y, 12, 12);
		float t = ui.anim(id, over, 16);
		if (t > 0.01f) ui.slab(x, y, 12, 12, 3, Skin.alpha(Glass.on() ? 0x55FFFFFF : 0x66202434, t));
		ui.sign(sign, x + 6, y + 6, 9, Glass.on() ? Skin.white(0.75f + 0.25f * t) : Skin.mix(0xFF50525E, 0xFFFFFFFF, t));
		if (over) ui.tip(tip);
		ui.zone(id, x, y, 12, 12, act);
	}

	private static void field(int x, int y, int w) {
		ui.slab(x, y, w, 12, 3, 0xF0181B2C);
		ui.frame(x, y, w, 12, Skin.accent());
		ui.sign(Sign.SEARCH, x + 7, y + 6, 7, Skin.white(0.8f));
		boolean blink = System.nanoTime() / 500_000_000L % 2 == 0;
		String shown = find;
		while (shown.length() > 1 && ui.width(Skin.small(shown)) > w - 30) shown = shown.substring(1);
		ui.small(shown + (blink ? "|" : ""), x + 13, y + 2, Skin.TEXT);
		ui.sign(Sign.CROSS, x + w - 7, y + 6, 6, Skin.white(ui.hover(x + w - 12, y, 12, 12) ? 1 : 0.6f));
		ui.zone("findoff", x + w - 12, y, 12, 12, Bags::stop);
	}

	private static void stop() {
		searching = false;
		find = "";
	}

	/** By its name, or because something like that is inside of it. */
	private static boolean fits(ItemStack i, String want) {
		if (i.isEmpty()) return false;
		if (i.getHoverName().getString().toLowerCase(Locale.ROOT).contains(want) || i.getItem().getName(i).getString().toLowerCase(Locale.ROOT).contains(want)) return true;
		ItemContainerContents c = i.get(DataComponents.CONTAINER);
		return c != null && c.itemCopies().anyMatch(x -> !x.isEmpty() && x.getHoverName().getString().toLowerCase(Locale.ROOT).contains(want));
	}

	/** For the tests. */
	public static boolean press(String button) { return ui.press(button); }

	/** For the tests: where this place is, in pixels of the window. */
	public static int[] place(int slot) {
		Slot x = on.getMenu().slots.get(slot);
		int k = (int) Minecraft.getInstance().getWindow().getGuiScale();
		return new int[]{(((ContainerAccessor) on).oxygen$left() + x.x + 8) * k, (((ContainerAccessor) on).oxygen$top() + x.y + 8) * k};
	}

	// ---------------------------------------------------------------- mouse and keys

	private static boolean click(AbstractContainerScreen<?> s, MouseButtonEvent e) {
		last = null;
		if (ui.click(e.x(), e.y(), e.button())) return true;
		SlotWidget under = ((ContainerAccessor) s).oxygen$under();
		Minecraft mc = Minecraft.getInstance();
		if (e.button() == InputConstants.MOUSE_BUTTON_MIDDLE && under != null && option("sort") && fine(mc) && !mc.player.hasInfiniteMaterials()) { // the wheel sorts what is under it
			Slot.Section which = under.slot().getSection() == Slot.Section.HOTBAR ? Slot.Section.INVENTORY : under.slot().getSection();
			List<Slot> in = part(s, which);
			if (in.size() >= 9 && !menu(s, in)) {
				sort(mc, s, in);
				return true;
			}
		}
		return false;
	}

	private static boolean key(KeyEvent e) {
		if (!searching) {
			if (option("find") && e.key() == InputConstants.KEY_F && Minecraft.getInstance().hasControlDown()) {
				searching = true;
				return true;
			}
			return false;
		}
		if (e.key() == InputConstants.KEY_ESCAPE) stop();
		else if (e.key() == InputConstants.KEY_BACKSPACE && !find.isEmpty()) find = Minecraft.getInstance().hasControlDown() ? "" : find.substring(0, find.length() - 1);
		return true; // letters are for the search now, not for the game's shortcuts
	}

	/** With Shift held, everything that the mouse passes over goes to the other side. */
	private static boolean drag(Minecraft mc, AbstractContainerScreen<?> s, MouseButtonEvent e) {
		if (!option("drag") || !fine(mc) || e.button() != InputConstants.MOUSE_BUTTON_LEFT || !mc.hasShiftDown() || !s.getMenu().getCarried().isEmpty()) return false;
		SlotWidget under = ((ContainerAccessor) s).oxygen$under();
		Slot now = under == null ? null : under.slot();
		if (now == last) return true;
		last = now;
		if (now != null && now.hasItem() && now.mayPickup(mc.player)) put(mc, s, new Click(now.index, 0, ContainerInput.QUICK_MOVE));
		return true;
	}

	/** One thing at a time: away from under the mouse, or back to it. */
	private static boolean wheel(Minecraft mc, AbstractContainerScreen<?> s, double by) {
		if (!option("wheel") || !fine(mc) || by == 0 || !s.getMenu().getCarried().isEmpty() || !TODO.isEmpty()) return false;
		SlotWidget under = ((ContainerAccessor) s).oxygen$under();
		if (under == null || !under.slot().hasItem() || !under.slot().mayPickup(mc.player) || under.slot().getItem().has(DataComponents.BUNDLE_CONTENTS)) return false;
		Slot here = under.slot();
		boolean mine = mine(here);
		if (here.getSection() != Slot.Section.CONTAINER && !mine) return false;
		ItemStack what = here.getItem();
		Slot from = by < 0 ? here : null, to = by < 0 ? null : here;
		for (Slot x : s.getMenu().slots) {
			if (!x.isActive() || x.isFake() || mine(x) == mine || !mine && !mine(x) || mine && x.getSection() != Slot.Section.CONTAINER) continue;
			if (by < 0) { // to one like it that has room, or else to the first empty place
				if (x.hasItem() ? ItemStack.isSameItemSameComponents(x.getItem(), what) && x.getItem().getCount() < x.getMaxStackSize(what) : to == null && x.mayPlace(what)) {
					to = x;
					if (x.hasItem()) break;
				}
			} else if (x.hasItem() && ItemStack.isSameItemSameComponents(x.getItem(), what) && x.mayPickup(mc.player)) from = x;
		}
		if (from == null || to == null || by > 0 && what.getCount() >= here.getMaxStackSize(what)) return true;
		boolean only = from.getItem().getCount() == 1;
		put(mc, s, new Click(from.index, 0, ContainerInput.PICKUP));
		put(mc, s, new Click(to.index, 1, ContainerInput.PICKUP));
		if (!only) put(mc, s, new Click(from.index, 0, ContainerInput.PICKUP));
		return true;
	}

	private static boolean mine(Slot x) { return x.getSection() == Slot.Section.INVENTORY || x.getSection() == Slot.Section.HOTBAR; }

	private static void put(Minecraft mc, AbstractContainerScreen<?> s, Click c) { mc.gameMode.handleContainerInput(s.getMenu().containerId, c.slot, c.button, c.how, mc.player); }

	// ---------------------------------------------------------------- sorting

	/** A few clicks with every tick. In a world of your own there is nobody to wait for. */
	private static void work(Minecraft mc, AbstractContainerScreen<?> s) {
		for (int n = mc.hasSingleplayerServer() ? 400 : 8; n > 0 && !TODO.isEmpty(); n--) put(mc, s, TODO.poll());
	}

	/** It was closed in the middle of it: the rest at once, or something from the bar at the bottom would stay in the chest. */
	private static void finish(Minecraft mc, AbstractContainerScreen<?> s) {
		if (on != s || mc.player == null || mc.gameMode == null) TODO.clear();
		while (!TODO.isEmpty()) put(mc, s, TODO.poll());
	}

	private static final Comparator<ItemStack> ORDER = Comparator.<ItemStack>comparingInt(i -> BuiltInRegistries.ITEM.getId(i.getItem()))
			.thenComparing(i -> i.getHoverName().getString()).thenComparingInt(ItemStack::getDamageValue).thenComparingInt(i -> i.getComponents().hashCode())
			.thenComparing(Comparator.comparingInt(ItemStack::getCount).reversed());

	static void sort(Minecraft mc, AbstractContainerScreen<?> s, List<Slot> in) {
		if (!TODO.isEmpty() || !s.getMenu().getCarried().isEmpty()) return;
		for (Slot x : in) if (x.hasItem() && !x.mayPickup(mc.player)) return;
		TODO.addAll(plan(in, mc.player.getInventory().getNonEquipmentItems()));
		work(mc, s);
	}

	/**
	 * First everything of the same kind goes onto as few heaps as possible. Then each heap goes straight to its place: one place of the bar at the bottom is used
	 * like a free hand, by the same swap as with the number keys. That never mixes two things, and at the end the bar is as it was.
	 */
	static List<Click> plan(List<Slot> in, List<ItemStack> bar) {
		List<Click> out = new ArrayList<>();
		int n = in.size();
		ItemStack[] is = new ItemStack[n];
		for (int i = 0; i < n; i++) is[i] = in.get(i).getItem().copy();
		for (int a = 0; a < n; a++) for (int b = n - 1; b > a; b--) {
			int room = is[a].isEmpty() ? 0 : Math.min(is[a].getMaxStackSize(), in.get(a).getMaxStackSize(is[a])) - is[a].getCount();
			if (room <= 0) break;
			if (is[b].isEmpty() || is[b].getCount() >= is[b].getMaxStackSize() || !ItemStack.isSameItemSameComponents(is[a], is[b])) continue;
			int go = Math.min(room, is[b].getCount());
			out.add(new Click(in.get(b).index, 0, ContainerInput.PICKUP));
			out.add(new Click(in.get(a).index, 0, ContainerInput.PICKUP));
			if (go < is[b].getCount()) out.add(new Click(in.get(b).index, 0, ContainerInput.PICKUP));
			is[a].grow(go);
			is[b].shrink(go);
			if (is[b].isEmpty()) is[b] = ItemStack.EMPTY;
		}

		List<Integer> heaps = new ArrayList<>();
		for (int i = 0; i < n; i++) if (!is[i].isEmpty()) heaps.add(i);
		heaps.sort(Comparator.comparing(i -> is[i], ORDER));
		int m = heaps.size();
		int[] to = new int[n]; // where each heap goes, -1 for an empty place
		Arrays.fill(to, -1);
		boolean[] taken = new boolean[m];
		for (int i = 0; i < m; i++) if (ItemStack.matches(is[i], is[heaps.get(i)])) { // what is right already stays, also among equals
			to[i] = i;
			taken[i] = true;
		}
		for (int h : heaps) for (int i = 0; i < m && to[h] < 0; i++) if (!taken[i] && ItemStack.matches(is[h], is[heaps.get(i)])) {
			to[h] = i;
			taken[i] = true;
		}

		int hand = -1;
		for (int i = 0; i < 9 && i < bar.size(); i++) { // best an empty one, otherwise one that may lie in there for a moment
			ItemStack held = bar.get(i);
			if (!held.isEmpty() && !in.stream().allMatch(x -> x.mayPlace(held) && held.getCount() <= x.getMaxStackSize(held))) continue;
			if (hand < 0 || held.isEmpty() && !bar.get(hand).isEmpty()) hand = i;
		}
		if (hand >= 0) for (int p : ways(to, bar.get(hand).isEmpty())) out.add(new Click(in.get(p).index, hand, ContainerInput.SWAP));
		return out;
	}

	/**
	 * In which order the places are swapped with the free hand, so that every heap gets to where it belongs. First the chains: they begin at a place where nothing comes
	 * and end at an empty one. Then only rings are left. What the hand held at first waits at the beginning of each.
	 */
	static List<Integer> ways(int[] to, boolean empty) {
		int n = to.length;
		List<Integer> out = new ArrayList<>();
		boolean[] comes = new boolean[n], done = new boolean[n];
		for (int t : to) if (t >= 0) comes[t] = true;
		for (int round = 0; round < 2; round++) for (int p = 0; p < n; p++) {
			if (done[p] || to[p] < 0 || to[p] == p || round == 0 && comes[p]) continue;
			out.add(p);
			done[p] = true;
			int go = to[p];
			while (go != p) {
				out.add(go);
				if (to[go] < 0) break;
				done[go] = true;
				go = to[go];
			}
			if (go == p || !empty) out.add(p);
		}
		return out;
	}
}
