package io.github.schoolmcst.oxygen.features;

import io.github.schoolmcst.oxygen.Config;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;

/**
 * More about food. The game counts two things: the drumsticks, and a reserve that is used up before them and that it never shows. Here the reserve is a gold
 * line under the drumsticks, and what you hold shows what it would add to both.
 */
public final class Food {
	private Food() { }

	private static final Identifier FULL = Identifier.withDefaultNamespace("hud/food_full"), HALF = Identifier.withDefaultNamespace("hud/food_half"), EMPTY = Identifier.withDefaultNamespace("hud/food_empty");
	private static final int GOLD = 0xFFFFCE4F, WIDE = 81;

	/** What eating this gives, or null if it can't be eaten. */
	private static FoodProperties of(ItemStack s) { return s.isEmpty() ? null : s.get(DataComponents.FOOD); }

	private static FoodProperties held(Player p) {
		FoodProperties f = of(p.getMainHandItem());
		return f != null ? f : of(p.getOffhandItem());
	}

	/** Over the game's own bar. {@code right} is where it starts, because it fills up from there. */
	public static void bar(GuiGraphicsExtractor g, Player p, int y, int right) {
		int have = p.getFoodData().getFoodLevel();
		float spare = Math.clamp(p.getFoodData().getSaturationLevel(), 0f, 20f);
		boolean line = Config.bool("f.meal.spare", true);
		if (line) {
			g.fill(right - WIDE, y + 9, right, y + 10, 0x70000000);
			gold(g, right, y + 9, 0, spare, 1);
		}
		FoodProperties f = Config.bool("f.meal.held", true) ? held(p) : null;
		if (f == null || have >= 20 && !f.canAlwaysEat()) return;
		float beat = 0.35f + 0.4f * (0.5f + 0.5f * (float) Math.sin(System.nanoTime() / 1.6e8 % 1000));
		int then = Math.min(20, have + f.nutrition());
		for (int i = 0; i < 10; i++) { // two points each
			if (then <= i * 2 || have > i * 2 + 1) continue;
			g.blitSprite(GuiPipeline.TEXTURED, then > i * 2 + 1 ? FULL : HALF, right - i * 8 - 9, y, 9, 9, beat);
		}
		if (line) gold(g, right, y + 9, spare, Math.min(then, spare + f.saturation()), beat);
	}

	private static void gold(GuiGraphicsExtractor g, int right, int y, float from, float to, float strong) {
		int a = Math.round(from / 20 * WIDE), b = Math.round(to / 20 * WIDE);
		if (b > a) g.fill(right - b, y, right - a, y + 1, Math.round(strong * 255) << 24 | GOLD & 0xFFFFFF);
	}

	// ---------------------------------------------------------------- in the hint of an item

	private record Meal(int food, float spare) implements TooltipComponent { }

	static TooltipComponent hint(ItemStack s) {
		if (Features.MEAL == null || !Features.MEAL.on() || !Config.bool("f.meal.hint", true)) return null;
		FoodProperties f = of(s);
		return f == null || f.nutrition() <= 0 ? null : new Meal(f.nutrition(), f.saturation());
	}

	static ClientTooltipComponent show(TooltipComponent c) { return c instanceof Meal m ? new Plate(m.food, m.spare) : null; }

	/** As many drumsticks as it fills, and the line under them for the reserve. */
	private record Plate(int food, float spare) implements ClientTooltipComponent {
		private int many() { return Math.min(10, Math.max((food + 1) / 2, (int) Math.ceil(spare / 2))); }

		@Override
		public int getHeight(Font font) { return 15; }

		@Override
		public int getWidth(Font font) { return many() * 8 + 1; }

		@Override
		public void extractImage(Font font, int x, int y, int w, int h, GuiGraphicsExtractor g) {
			for (int i = 0; i < many(); i++) {
				g.blitSprite(GuiPipeline.TEXTURED, EMPTY, x + i * 8, y + 1, 9, 9);
				if (food > i * 2) g.blitSprite(GuiPipeline.TEXTURED, food > i * 2 + 1 ? FULL : HALF, x + i * 8, y + 1, 9, 9);
			}
			int full = many() * 8 + 1;
			g.fill(x, y + 11, x + full, y + 13, 0x40FFFFFF);
			g.fill(x, y + 11, x + Math.min(full, Math.round(spare * 4)), y + 13, GOLD);
		}
	}

}
