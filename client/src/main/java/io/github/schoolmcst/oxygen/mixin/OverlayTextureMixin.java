package io.github.schoolmcst.oxygen.mixin;

import com.mojang.renderpearl.api.textures.GpuTextureView;
import io.github.schoolmcst.oxygen.features.Hits;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Your own color for hits: see {@link Hits}. */
@Mixin(OverlayTexture.class)
public abstract class OverlayTextureMixin {
	@ModifyArg(method = "<init>", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/platform/NativeImage;setPixel(III)V", ordinal = 0), index = 2)
	private int oxygen$color(int usual) { return Hits.making() != 0 ? Hits.making() : usual; }

	@Inject(method = "getTextureView", at = @At("HEAD"), cancellable = true)
	private void oxygen$mine(CallbackInfoReturnable<GpuTextureView> cir) {
		OverlayTexture o = Hits.mine();
		if (o != null && o != (Object) this) cir.setReturnValue(o.getTextureView());
	}
}
