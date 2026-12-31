package io.github.schoolmcst.oxygen.mixin;

import io.github.schoolmcst.oxygen.Config;
import io.github.schoolmcst.oxygen.ui.Glass;
import io.github.schoolmcst.oxygen.ui.Letters;
import io.github.schoolmcst.oxygen.ui.Skin;
import io.github.schoolmcst.oxygen.ui.Sky;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The options, world list and other menus of the game get the same sky as OXYGEN's own, and the same letters. */
@Mixin(Screen.class)
public abstract class ScreenMixin {
	@Shadow
	public int width;
	@Shadow
	public int height;
	@Mutable
	@Shadow
	@Final
	protected Font font;

	@Inject(method = "<init>(Lnet/minecraft/client/Minecraft;Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;)V", at = @At("RETURN"))
	private void oxygen$letters(Minecraft mc, Font f, Component title, CallbackInfo ci) {
		if (f == mc.font && Letters.menu(this)) font = Skin.menus();
	}

	@Inject(method = "extractRenderStateWithTooltipAndSubtitles", at = @At("HEAD"))
	private void oxygen$enter(GuiGraphicsExtractor g, CallbackInfo ci) {
		Glass.enter(this);
		Letters.enter(this);
	}

	@Inject(method = "extractRenderStateWithTooltipAndSubtitles", at = @At("RETURN"))
	private void oxygen$leave(GuiGraphicsExtractor g, CallbackInfo ci) {
		Letters.leave();
		Glass.leave();
	}

	@Inject(method = "extractPanorama", at = @At("HEAD"), cancellable = true)
	private void oxygen$sky(GuiGraphicsExtractor g, CallbackInfo ci) {
		if (!Config.bool("look.skyAll", true)) return;
		Sky.draw(g, width, height);
		ci.cancel();
	}
}
