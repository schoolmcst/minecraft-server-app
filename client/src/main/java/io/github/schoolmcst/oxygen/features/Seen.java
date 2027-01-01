package io.github.schoolmcst.oxygen.features;

import io.github.schoolmcst.oxygen.Config;
import io.github.schoolmcst.oxygen.ui.Sign;
import io.github.schoolmcst.oxygen.ui.Skin;
import io.github.schoolmcst.oxygen.ui.Ui;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.BeehiveBlock;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.StemBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** What you look at: its picture, its name, and the one or two things that are good to know about it. Of other players it says nothing but the name. */
final class Seen extends HudFeature {
	private record What(ItemStack picture, String name, List<String> more, float part) { }

	private What now;

	Seen() {
		super("seen", Sign.CUBE, "What is this?", "Name of the block or animal you look at", 0.5f, 0.10f, mc -> null);
		with(new Option.Flip("f.seen.more", "Growth, hearts and tools", true));
	}

	@Override
	public void tick(Minecraft mc) { now = mc.level == null || mc.player == null ? null : look(mc, mc.hitResult); }

	private static What look(Minecraft mc, HitResult at) {
		boolean more = Config.bool("f.seen.more", true);
		if (at instanceof BlockHitResult b && b.getType() == HitResult.Type.BLOCK) {
			BlockState s = mc.level.getBlockState(b.getBlockPos());
			if (s.isAir()) return null;
			List<String> l = more ? about(s, mc.player.getMainHandItem()) : new ArrayList<>();
			from(BuiltInRegistries.BLOCK.getKey(s.getBlock()).getNamespace(), l);
			return new What(new ItemStack(s.getBlock()), s.getBlock().getName().getString(), l, -1);
		}
		if (at instanceof EntityHitResult e && e.getType() == HitResult.Type.ENTITY) {
			Entity who = e.getEntity();
			List<String> l = new ArrayList<>();
			float part = -1;
			if (more && who instanceof LivingEntity v && !(v instanceof Player)) {
				part = Math.clamp(v.getHealth() / Math.max(1, v.getMaxHealth()), 0f, 1f);
				l.add(hearts(v.getHealth()) + " of " + hearts(v.getMaxHealth()) + " hearts");
				if (v instanceof AbstractHorse h) { // what it was born with: both come from the server with the animal
					double j = h.getAttributeValue(Attributes.JUMP_STRENGTH);
					l.add(String.format(Locale.ROOT, "Runs %.1f blocks/s, jumps %.1f", h.getAttributeValue(Attributes.MOVEMENT_SPEED) * 42.16, -0.1817584952 * j * j * j + 3.689713992 * j * j + 2.128599134 * j - 0.343930367));
				}
			}
			from(BuiltInRegistries.ENTITY_TYPE.getKey(who.getType()).getNamespace(), l);
			return new What(ItemStack.EMPTY, who.getName().getString(), l, part);
		}
		return null;
	}

	private static String hearts(float health) {
		float h = Math.round(health) / 2f;
		return h == Math.floor(h) ? String.valueOf((int) h) : String.format(Locale.ROOT, "%.1f", h);
	}

	private static List<String> about(BlockState s, ItemStack held) {
		List<String> l = new ArrayList<>();
		boolean grows = s.getBlock() instanceof CropBlock || s.getBlock() instanceof StemBlock || s.getBlock() instanceof NetherWartBlock || s.getBlock() instanceof CocoaBlock || s.getBlock() instanceof SweetBerryBushBlock;
		for (Property<?> p : s.getProperties()) {
			if (!(p instanceof IntegerProperty n)) continue;
			int v = s.getValue(n), most = Collections.max(n.getPossibleValues());
			if (grows && p.getName().equals("age")) l.add(v >= most ? "Ready to harvest" : Math.round(100f * v / most) + "% grown");
			else if (s.getBlock() instanceof BeehiveBlock && p.getName().equals("honey_level")) l.add(v >= most ? "Full of honey" : "Honey " + v + " of " + most);
			else if (p.getName().equals("power") && most == 15) l.add("Power " + v);
		}
		if (s.requiresCorrectToolForDrops() && !held.isCorrectToolForDrops(s)) {
			String of = s.is(BlockTags.NEEDS_DIAMOND_TOOL) ? "a diamond " : s.is(BlockTags.NEEDS_IRON_TOOL) ? "an iron " : s.is(BlockTags.NEEDS_STONE_TOOL) ? "a stone " : "a ";
			String tool = s.is(BlockTags.MINEABLE_WITH_PICKAXE) ? "pickaxe" : s.is(BlockTags.MINEABLE_WITH_SHOVEL) ? "shovel" : s.is(BlockTags.MINEABLE_WITH_AXE) ? "axe" : s.is(BlockTags.MINEABLE_WITH_HOE) ? "hoe" : null;
			if (tool != null) l.add("Needs " + (of.equals("a ") && tool.equals("axe") ? "an " : of) + tool);
		}
		return l;
	}

	/** Which mod it comes from, if it isn't the game's own. */
	private static void from(String space, List<String> l) {
		if (!space.equals("minecraft")) l.add(FabricLoader.getInstance().getModContainer(space).map(m -> m.getMetadata().getName()).orElse(space));
	}

	@Override
	public int[] measure(Ui ui, Minecraft mc, boolean sample) {
		What w = now == null && sample ? new What(ItemStack.EMPTY, name, List.of(), -1) : now;
		if (w == null) return null;
		int wide = ui.width(Skin.hud(w.name));
		for (String s : w.more) wide = Math.max(wide, ui.width(Skin.small(s)));
		return new int[]{wide + 12 + (w.picture.isEmpty() ? 0 : 19), Math.max(w.picture.isEmpty() ? 16 : 20, 15 + w.more.size() * 10) + (w.part >= 0 ? 4 : 0)};
	}

	@Override
	public void paint(Ui ui, Minecraft mc, int w, int h, boolean sample) {
		What s = now == null ? new What(ItemStack.EMPTY, name, List.of(), -1) : now;
		back(ui, w, h);
		int x = 6, high = s.part >= 0 ? h - 4 : h;
		if (!s.picture.isEmpty()) {
			ui.g.item(s.picture, 3, (h - 16) / 2);
			x = 24;
		}
		int y = (high - 8 - s.more.size() * 10) / 2;
		ui.text(Skin.hud(s.name), x, y, ink());
		for (int i = 0; i < s.more.size(); i++) ui.small(s.more.get(i), x, y + 11 + i * 10, Skin.alpha(ink(), 0.75f));
		if (s.part >= 0) {
			ui.slab(6, h - 5, w - 12, 2, 1, Skin.white(0.22f));
			if (s.part > 0) ui.slab(6, h - 5, Math.max(2, (w - 12) * s.part), 2, 1, s.part > 0.5f ? 0xFF6FE3A1 : s.part > 0.25f ? Skin.SUN : Skin.CORAL);
		}
	}
}
