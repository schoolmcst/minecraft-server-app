package io.github.schoolmcst.oxygen.mixin;

import io.github.schoolmcst.oxygen.features.Features;
import net.minecraft.client.renderer.LightmapRenderStateExtractor;
import net.minecraft.client.renderer.state.LightmapRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LightmapRenderStateExtractor.class)
public abstract class LightmapMixin {
	@Unique
	private boolean oxygen$was;

	@Inject(method = "extract", at = @At("RETURN"))
	private void oxygen$bright(LightmapRenderState state, float partial, CallbackInfo ci) {
		boolean on = Features.BRIGHT.on();
		if (on) {
			state.nightVisionEffectIntensity = 1f;
			state.ambientColor = LightmapRenderStateExtractor.WHITE;
			state.darknessEffectScale = 0f;
		}
		if (on != oxygen$was) state.needsUpdate = true;
		oxygen$was = on;
	}
}
