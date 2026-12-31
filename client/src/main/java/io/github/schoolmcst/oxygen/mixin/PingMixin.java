package io.github.schoolmcst.oxygen.mixin;

import io.github.schoolmcst.oxygen.features.Features;
import io.github.schoolmcst.oxygen.ui.Skin;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A number instead of the bars in the list of players. */
@Mixin(PlayerTabOverlay.class)
public abstract class PingMixin {
	@Inject(method = "extractPingIcon", at = @At("HEAD"), cancellable = true)
	private void oxygen$number(GuiGraphicsExtractor g, int wide, int x, int y, PlayerInfo who, CallbackInfo ci) {
		if (!Features.PINGS.on()) return;
		int ms = Math.min(who.getLatency(), 999);
		Font font = Minecraft.getInstance().font;
		Component c = Skin.small(ms < 0 ? "?" : String.valueOf(ms));
		g.text(font, c, x + wide - 1 - font.width(c), y, ms < 0 || ms >= 200 ? 0xFFFF7A70 : ms < 90 ? Skin.MINT : Skin.SUN, false);
		ci.cancel();
	}
}
