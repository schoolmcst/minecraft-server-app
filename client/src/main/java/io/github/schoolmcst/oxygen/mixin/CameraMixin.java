package io.github.schoolmcst.oxygen.mixin;

import io.github.schoolmcst.oxygen.features.Zoom;
import io.github.schoolmcst.oxygen.photo.Studio;
import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Camera.class)
public abstract class CameraMixin {
	@Inject(method = "calculateFov", at = @At("RETURN"), cancellable = true)
	private void oxygen$zoom(float partial, CallbackInfoReturnable<Float> cir) {
		float z = Zoom.factor() * Studio.closer();
		if (Math.abs(z - 1) > 0.001f) cir.setReturnValue(cir.getReturnValueF() / z);
	}

	/** In the photo mode the camera goes up or down a little, so that all of you is in the picture. */
	@Inject(method = "alignWithEntity", at = @At("RETURN"))
	private void oxygen$lift(float partial, CallbackInfo ci) {
		if (Studio.on()) move(0, Studio.lift(), 0);
	}

	@Shadow protected abstract void move(float forward, float up, float left);
}
