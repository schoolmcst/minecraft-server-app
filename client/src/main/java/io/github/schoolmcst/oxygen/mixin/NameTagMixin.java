package io.github.schoolmcst.oxygen.mixin;

import io.github.schoolmcst.oxygen.features.Features;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Your own name above you when you look at yourself, the way everybody else sees it. Not above the little figures in menus. */
@Mixin(LivingEntityRenderer.class)
public abstract class NameTagMixin {
	@Inject(method = "shouldShowName(Lnet/minecraft/world/entity/LivingEntity;D)Z", at = @At("RETURN"), cancellable = true)
	private void oxygen$mine(LivingEntity who, double far, CallbackInfoReturnable<Boolean> cir) {
		Minecraft mc = Minecraft.getInstance();
		if (cir.getReturnValueZ() || who != mc.player || who != mc.getCameraEntity() || !Features.MY_NAME.on()) return;
		if (mc.gui.hud.isHidden() || mc.gui.screen() != null && !(mc.gui.screen() instanceof ChatScreen)) return;
		cir.setReturnValue(true);
	}
}
