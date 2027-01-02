package io.github.schoolmcst.oxygen.mixin;

import io.github.schoolmcst.oxygen.features.Room;
import io.github.schoolmcst.oxygen.ui.Glass;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.toasts.ToastManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Says when the messages at the corner are drawn, for {@link Glass} and {@link Room}. */
@Mixin(ToastManager.class)
public abstract class ToastManagerMixin {
	@Inject(method = "extractRenderState", at = @At("HEAD"))
	private void oxygen$start(GuiGraphicsExtractor g, CallbackInfo ci) { oxygen$now(true); }

	@Inject(method = "extractRenderState", at = @At("RETURN"))
	private void oxygen$end(GuiGraphicsExtractor g, CallbackInfo ci) { oxygen$now(false); }

	@Unique
	private static void oxygen$now(boolean now) {
		Glass.toasts(now);
		Room.toasts(now);
	}
}
