package io.github.schoolmcst.oxygen.mixin;

import io.github.schoolmcst.oxygen.features.Room;
import io.github.schoolmcst.oxygen.ui.Glass;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.toasts.ToastManager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.BitSet;

/** Says when the messages at the corner are drawn, for {@link Glass}, and how far down they go, for {@link Room}. */
@Mixin(ToastManager.class)
public abstract class ToastManagerMixin {
	/** They stand one below the other in places that are 32 high. */
	@Shadow
	@Final
	private BitSet occupiedSlots;

	@Inject(method = "extractRenderState", at = @At("HEAD"))
	private void oxygen$start(GuiGraphicsExtractor g, CallbackInfo ci) {
		Glass.toasts(true);
		if (!occupiedSlots.isEmpty()) Room.note(Room.Of.TOASTS, g.guiWidth() - 160, 0, 160, 32 * occupiedSlots.length());
	}

	@Inject(method = "extractRenderState", at = @At("RETURN"))
	private void oxygen$end(GuiGraphicsExtractor g, CallbackInfo ci) { Glass.toasts(false); }
}
