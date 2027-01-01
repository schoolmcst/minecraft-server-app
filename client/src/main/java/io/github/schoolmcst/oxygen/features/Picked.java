package io.github.schoolmcst.oxygen.features;

import io.github.schoolmcst.oxygen.Config;
import io.github.schoolmcst.oxygen.ui.Sign;
import io.github.schoolmcst.oxygen.ui.Skin;
import io.github.schoolmcst.oxygen.ui.Ui;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;

/** What you just picked up: slides in, counts up when more of it comes, and slides out again. */
public final class Picked extends HudFeature {
	private static final int ROW = 20, WIDE = 128;
	private static final long STAYS = 4200, MOVES = 220;

	private static final class One {
		final ItemStack item;
		int many, have;
		long came, last;

		One(ItemStack item, int many, long now) {
			this.item = item;
			this.many = many;
			came = last = now;
		}
	}

	private static final List<One> LIST = new ArrayList<>();

	Picked() {
		super("picked", Sign.SAVE, "Picked up", "What goes into your bag, and how many you have", 1f, 0.72f, mc -> null);
		with(new Option.Flip("f.picked.have", "How many you have in all", true));
	}

	private static long now() { return System.nanoTime() / 1_000_000; }

	/** The server says that somebody takes something from the ground. */
	public static void taken(Minecraft mc, int what, int who, int many) {
		if (Features.PICKED == null || !Features.PICKED.on() || mc.player == null || mc.level == null || who != mc.player.getId()) return;
		Entity e = mc.level.getEntity(what);
		if (!(e instanceof ItemEntity i) || i.getItem().isEmpty()) return;
		add(i.getItem().copyWithCount(1), many);
	}

	static void add(ItemStack item, int many) {
		long t = now();
		for (One o : LIST) if (t - o.last < STAYS && ItemStack.isSameItemSameComponents(o.item, item)) {
			o.many += many;
			o.last = t;
			return;
		}
		LIST.add(new One(item, many, t));
		if (LIST.size() > 6) LIST.removeFirst();
	}

	@Override
	public void tick(Minecraft mc) {
		long t = now();
		LIST.removeIf(o -> t - o.last > STAYS + MOVES);
		if (mc.player == null) LIST.clear();
		for (One o : LIST) {
			o.have = 0;
			for (ItemStack s : mc.player.getInventory().getNonEquipmentItems()) if (s.getItem() == o.item.getItem()) o.have += s.getCount();
		}
	}

	private static List<One> shown(boolean sample) {
		if (!LIST.isEmpty() || !sample) return LIST;
		One a = new One(new ItemStack(Items.DIAMOND), 3, now() - 1000);
		a.have = 21;
		return List.of(a);
	}

	@Override
	public int[] measure(Ui ui, Minecraft mc, boolean sample) {
		List<One> l = shown(sample);
		return l.isEmpty() ? null : new int[]{WIDE, l.size() * ROW - 2};
	}

	@Override
	public void paint(Ui ui, Minecraft mc, int w, int h, boolean sample) {
		List<One> l = shown(sample);
		long t = now();
		boolean left = fx() < 0.5f, total = Config.bool("f.picked.have", true);
		for (int i = 0; i < l.size(); i++) {
			One o = l.get(i);
			float in = Math.clamp((t - o.came) / (float) MOVES, 0f, 1f), out = Math.clamp((t - o.last - STAYS) / (float) MOVES, 0f, 1f), much = (1 - (1 - in) * (1 - in)) * (1 - out * out);
			String name = o.item.getHoverName().getString(), many = "+" + o.many, have = total && o.have > o.many ? String.valueOf(o.have) : "";
			int end = have.isEmpty() ? 0 : ui.width(Skin.small(have)) + 5, room = WIDE - 34 - ui.width(Skin.hud(many)) - end;
			while (name.length() > 3 && ui.width(Skin.hud(name)) > room) name = name.substring(0, name.length() - 1);
			int wide = 31 + ui.width(Skin.hud(many)) + ui.width(Skin.hud(name)) + end, x = Math.round(left ? (much - 1) * (wide + 12) : w - wide + (1 - much) * (wide + 12)), y = i * ROW;
			ui.slab(x, y, wide, ROW - 2, 3, Skin.alpha(plate(), much));
			ui.g.item(o.item, x + 2, y + 1);
			float pop = Math.clamp(1 - (t - o.last) / 260f, 0f, 1f); // the number lights up when it grows
			ui.text(Skin.hud(many), x + 22, y + 5, Skin.mix(ink(), Skin.SUN, Math.max(0.35f, pop)));
			ui.text(Skin.hud(name), x + 26 + ui.width(Skin.hud(many)), y + 5, ink());
			if (!have.isEmpty()) ui.small(have, x + wide - end, y + 6, Skin.alpha(ink(), 0.6f));
		}
	}
}
