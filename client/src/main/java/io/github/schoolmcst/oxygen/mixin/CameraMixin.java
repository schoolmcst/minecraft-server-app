package io.github.schoolmcst.oxygen.mixin;

import io.github.schoolmcst.oxygen.features.Zoom;
import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Camera.class)
public abstract class CameraMixin {
	@Inject(method = "calculateFov", at = @At("RETURN"), cancellable = true)
	private void oxygen$zoom(float partial, CallbackInfoReturnable<Float> cir) {
		float z = Zoom.factor();
		if (z > 1.001f) cir.setReturnValue(cir.getReturnValueF() / z);
	}
}
