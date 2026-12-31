package io.github.schoolmcst.oxygen.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.github.schoolmcst.oxygen.features.Features;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.renderer.entity.ItemEntityRenderer;
import net.minecraft.client.renderer.entity.state.ItemEntityRenderState;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Items on the ground lie there instead of floating and turning. */
@Mixin(ItemEntityRenderer.class)
public abstract class ItemEntityMixin {
	@Unique
	private static final RenderStateDataKey<Boolean> oxygen$LIES = RenderStateDataKey.create(() -> "OXYGEN lying item");

	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/item/ItemEntity;Lnet/minecraft/client/renderer/entity/state/ItemEntityRenderState;F)V", at = @At("TAIL"))
	private void oxygen$ground(ItemEntity item, ItemEntityRenderState state, float partial, CallbackInfo ci) {
		state.setData(oxygen$LIES, Features.FLAT.on() && item.onGround() ? true : null);
	}

	@Unique
	private static boolean oxygen$thin(ItemEntityRenderState state) { return state.item.getModelBoundingBox().getZsize() < 0.1; }

	@WrapOperation(method = "submit(Lnet/minecraft/client/renderer/entity/state/ItemEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
			at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;translate(FFF)V"))
	private void oxygen$rest(PoseStack pose, float x, float y, float z, Operation<Void> original, @Local(argsOnly = true) ItemEntityRenderState state) {
		AABB box = state.getData(oxygen$LIES) == null ? null : state.item.getModelBoundingBox();
		original.call(pose, x, box == null ? y : box.getZsize() < 0.1 ? 0.025f : (float) -box.minY, z);
	}

	@WrapOperation(method = "submit(Lnet/minecraft/client/renderer/entity/state/ItemEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
			at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;rotate(Lcom/mojang/math/Axis;F)V"))
	private void oxygen$lie(PoseStack pose, Axis axis, float angle, Operation<Void> original, @Local(argsOnly = true) ItemEntityRenderState state) {
		boolean lies = state.getData(oxygen$LIES) != null;
		original.call(pose, axis, lies ? state.bobOffset : angle);
		if (lies && oxygen$thin(state)) pose.rotate(Axis.XP, (float) Math.PI / 2);
	}
}
