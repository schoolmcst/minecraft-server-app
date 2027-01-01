package io.github.schoolmcst.oxygen.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.schoolmcst.oxygen.Tell;
import io.github.schoolmcst.oxygen.features.Clicks;
import io.github.schoolmcst.oxygen.features.Hints;
import io.github.schoolmcst.oxygen.features.Zoom;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
public abstract class MouseHandlerMixin {
	@Inject(method = "onButton", at = @At("HEAD"))
	private void oxygen$count(long window, MouseButtonInfo button, int action, CallbackInfo ci) {
		if (action == InputConstants.PRESS) Tell.click();
		if (action == InputConstants.PRESS && Minecraft.getInstance().gui.screen() == null && (button.isLeftMouse() || button.isRightMouse())) Clicks.pressed(button.isLeftMouse());
	}

	@Inject(method = "onScroll", at = @At("HEAD"), cancellable = true)
	private void oxygen$zoom(long window, double x, double y, CallbackInfo ci) {
		if (y != 0 && (Zoom.scrolled(y) || Hints.scrolled(y))) ci.cancel();
	}
}
