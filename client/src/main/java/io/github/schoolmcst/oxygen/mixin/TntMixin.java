package io.github.schoolmcst.oxygen.mixin;

import io.github.schoolmcst.oxygen.features.Features;
import net.minecraft.client.renderer.entity.TntRenderer;
import net.minecraft.client.renderer.entity.state.TntRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Locale;

/** Seconds above lit TNT, in the place of a name. */
@Mixin(TntRenderer.class)
public abstract class TntMixin {
	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/item/PrimedTnt;Lnet/minecraft/client/renderer/entity/state/TntRenderState;F)V", at = @At("TAIL"))
	private void oxygen$seconds(PrimedTnt tnt, TntRenderState state, float partial, CallbackInfo ci) {
		if (!Features.TNT.on()) return;
		float s = Math.max(0, state.fuseRemainingInTicks / 20);
		state.nameTag = Component.literal(String.format(Locale.ROOT, "%.1f", s)).withColor(s > 2.5f ? 0x7FE8B8 : s > 1.2f ? 0xFFD166 : 0xFF6257);
		state.nameTagAttachment = new Vec3(0, 1.05, 0);
	}
}
