package io.github.schoolmcst.oxygen.mixin;

import io.github.schoolmcst.oxygen.features.Hints;
import net.minecraft.client.gui.screens.inventory.tooltip.DefaultTooltipPositioner;
import org.joml.Vector2i;
import org.joml.Vector2ic;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(DefaultTooltipPositioner.class)
public abstract class HintMixin {
	@Inject(method = "positionTooltip(IIIIII)Lorg/joml/Vector2ic;", at = @At("RETURN"), cancellable = true)
	private void oxygen$long(int wide, int high, int x, int y, int w, int h, CallbackInfoReturnable<Vector2ic> cir) {
		Vector2ic at = cir.getReturnValue();
		int to = Hints.place(at.y(), h, high);
		if (to != at.y()) cir.setReturnValue(new Vector2i(at.x(), to));
	}
}
