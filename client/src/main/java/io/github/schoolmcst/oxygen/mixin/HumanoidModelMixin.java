package io.github.schoolmcst.oxygen.mixin;

import io.github.schoolmcst.oxygen.Oxygen;
import io.github.schoolmcst.oxygen.cosmetics.Dance;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The body, its armor and its cape all dance the same dance. */
@Mixin(HumanoidModel.class)
public abstract class HumanoidModelMixin {
	@Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V", at = @At("TAIL"))
	private void oxygen$dance(HumanoidRenderState state, CallbackInfo ci) {
		Dance.Step s = state.getData(Dance.KEY);
		if (s != null) Oxygen.guard("Dancing", () -> Dance.pose((HumanoidModel<?>) (Object) this, s));
	}
}
