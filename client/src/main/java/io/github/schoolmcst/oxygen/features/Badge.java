package io.github.schoolmcst.oxygen.features;

import io.github.schoolmcst.oxygen.Oxygen;
import io.github.schoolmcst.oxygen.cosmetics.Look;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.world.entity.player.PlayerSkin;

/** A small sign in front of the names of those who play with OXYGEN and show their look: it is in their skin. */
public final class Badge {
	private Badge() { }

	private static final Style STYLE = Style.EMPTY.withFont(new FontDescription.Resource(Oxygen.id("badge"))).withColor(0xFFFFFF);

	public static Component with(Component name, PlayerSkin skin) {
		if (name == null || !Features.BADGE.on() || Look.of(skin) == Look.NONE) return name;
		return Component.empty().append(Component.literal("\ue000").withStyle(STYLE)).append(Component.literal(" ")).append(name);
	}
}
