package io.github.schoolmcst.oxygen.mixin;

import io.github.schoolmcst.oxygen.features.Features;
import io.github.schoolmcst.oxygen.photo.Studio;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.WeatherEffectRenderer;
import net.minecraft.client.renderer.state.level.WeatherRenderState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(WeatherEffectRenderer.class)
public abstract class WeatherMixin {
	@Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
	private void oxygen$clear(ClientLevel level, float partial, Vec3 camera, WeatherRenderState state, CallbackInfo ci) {
		if (Features.NO_RAIN.on() || Studio.clear()) ci.cancel();
	}
}
