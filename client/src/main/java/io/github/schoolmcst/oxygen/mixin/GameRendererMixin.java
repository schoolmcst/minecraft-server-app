package io.github.schoolmcst.oxygen.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.mojang.blaze3d.vertex.PoseStack;
import io.github.schoolmcst.oxygen.features.Features;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** While you walk only the hand goes up and down, the world stays where it is. */
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
	@WrapWithCondition(method = "renderLevel", require = 0, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;bobView(Lnet/minecraft/client/renderer/state/level/CameraRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;)V"))
	private boolean oxygen$steady(GameRenderer me, CameraRenderState camera, PoseStack pose) { return !Features.STEADY.on(); }
}
