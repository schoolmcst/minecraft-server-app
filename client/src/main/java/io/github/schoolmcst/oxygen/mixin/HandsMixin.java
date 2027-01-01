package io.github.schoolmcst.oxygen.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import io.github.schoolmcst.oxygen.Config;
import io.github.schoolmcst.oxygen.features.Features;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ShieldItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** What you hold: as large as you like, and as low. */
@Mixin(FirstPersonHandsAndItemsRenderer.class)
public abstract class HandsMixin {
	@Inject(method = "submitArmWithItem", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V", ordinal = 0, shift = At.Shift.AFTER))
	private void oxygen$lower(CallbackInfo ci, @Local(argsOnly = true) PoseStack pose, @Local(argsOnly = true) ItemStack item) {
		if (!Features.HAND.on()) return;
		double low = Config.num("f.hand.low", 0.06);
		if (item.getItem() instanceof ShieldItem && Config.bool("f.hand.shield", true)) low += 0.26;
		pose.translate(0, -low, 0);
	}

	@Inject(method = "submitArmWithItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/item/ItemStackRenderState;submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;III)V"))
	private void oxygen$size(CallbackInfo ci, @Local(argsOnly = true) PoseStack pose) {
		if (!Features.HAND.on()) return;
		float s = (float) Config.num("f.hand.size", 0.75);
		pose.scale(s, s, s);
	}
}
