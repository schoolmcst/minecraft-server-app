package io.github.schoolmcst.oxygen.features;

import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.rendering.v1.ClientTooltipComponentCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;

import java.util.List;

/** More about an item under the mouse: pictures of what is in a shulker box, and how much a tool has left. */
public final class Details {
	private Details() { }

	private record Inside(List<ItemStack> items) implements TooltipComponent { }

	static void init() {
		ClientTooltipComponentCallback.EVENT.register(c -> c instanceof Inside i ? new Slots(i.items) : Food.show(c));
		ItemTooltipCallback.EVENT.register((item, context, flag, lines) -> {
			if (Features.DETAILS.on() && item.isDamaged() && !flag.isAdvanced())
				lines.add(Component.literal("Durability " + (item.getMaxDamage() - item.getDamageValue()) + " / " + item.getMaxDamage()).withStyle(ChatFormatting.GRAY));
		});
	}

	/** A picture for its hint: what is in this box, or what this food gives. Null if there is nothing to show. */
	public static TooltipComponent in(ItemStack box) {
		ItemContainerContents c = Features.DETAILS != null && Features.DETAILS.on() ? box.get(DataComponents.CONTAINER) : null; // the first items are made before our features
		if (c == null) return Food.hint(box);
		List<ItemStack> all = c.itemCopies().toList();
		return all.stream().allMatch(ItemStack::isEmpty) ? null : new Inside(all);
	}

	private record Slots(List<ItemStack> items) implements ClientTooltipComponent {
		private static final int SIDE = 18;

		private int across() { return Math.min(9, items.size()); }

		@Override
		public int getHeight(Font font) { return (items.size() + 8) / 9 * SIDE + 4; }

		@Override
		public int getWidth(Font font) { return across() * SIDE; }

		@Override
		public void extractImage(Font font, int x, int y, int w, int h, GuiGraphicsExtractor g) {
			for (int i = 0; i < items.size(); i++) {
				int sx = x + i % 9 * SIDE, sy = y + 1 + i / 9 * SIDE;
				g.fill(sx, sy, sx + SIDE - 1, sy + SIDE - 1, 0x22FFFFFF);
				g.item(items.get(i), sx + 1, sy + 1);
				g.itemDecorations(font, items.get(i), sx + 1, sy + 1);
			}
		}
	}
}
