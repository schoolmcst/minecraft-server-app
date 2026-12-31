package io.github.schoolmcst.oxygen.mixin;

import io.github.schoolmcst.oxygen.features.Features;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** The line around the block you look at. */
@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixin {
	private static final String OXYGEN$LINE = "Lnet/minecraft/client/renderer/LevelRenderer;submitHitOutline(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/rendertype/RenderType;Lnet/minecraft/client/renderer/state/level/BlockOutlineRenderState;IFZ)V";

	@ModifyArg(method = "submitBlockOutline", at = @At(value = "INVOKE", target = OXYGEN$LINE), index = 4)
	private int oxygen$color(int color) { return Features.OUTLINE.on() ? Features.outlineColor() : color; }

	@ModifyArg(method = "submitBlockOutline", at = @At(value = "INVOKE", target = OXYGEN$LINE), index = 5)
	private float oxygen$width(float width) { return Features.OUTLINE.on() ? Features.outlineWidth() : width; }
}
