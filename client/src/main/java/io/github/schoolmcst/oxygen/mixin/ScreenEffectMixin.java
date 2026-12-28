package io.github.schoolmcst.oxygen.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.schoolmcst.oxygen.features.Features;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ScreenEffectRenderer.class)
public abstract class ScreenEffectMixin {
	@Inject(method = "submitFire", at = @At("HEAD"))
	private static void oxygen$down(PoseStack pose, SubmitNodeCollector out, TextureAtlasSprite fire, CallbackInfo ci) {
		pose.pushPose();
		if (Features.LOW_FIRE.on()) pose.translate(0f, -0.32f, 0f);
	}

	@Inject(method = "submitFire", at = @At("RETURN"))
	private static void oxygen$back(PoseStack pose, SubmitNodeCollector out, TextureAtlasSprite fire, CallbackInfo ci) { pose.popPose(); }
}
