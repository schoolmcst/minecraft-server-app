package io.github.schoolmcst.oxygen.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.schoolmcst.oxygen.Oxygen;
import io.github.schoolmcst.oxygen.cosmetics.Aura;
import io.github.schoolmcst.oxygen.cosmetics.Cosmetics;
import io.github.schoolmcst.oxygen.cosmetics.Dance;
import io.github.schoolmcst.oxygen.cosmetics.Look;
import io.github.schoolmcst.oxygen.features.Badge;
import io.github.schoolmcst.oxygen.features.Features;
import io.github.schoolmcst.oxygen.photo.Studio;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.Avatar;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Hands you what you picked to wear, and others what their skin says. The game itself does the cape, wind and all. */
@Mixin(AvatarRenderer.class)
public abstract class AvatarRendererMixin {
	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V", at = @At("RETURN"))
	private void oxygen$cape(Avatar who, AvatarRenderState state, float partial, CallbackInfo ci) {
		Look l = Look.of(who, state.skin);
		state.setData(Look.KEY, l == Look.NONE ? null : l);
		Cosmetics.wearCape(state, l);
		Oxygen.guard("Ground", () -> Aura.look(who, state, l));
		if (Features.BADGE.on()) state.nameTag = Badge.with(state.nameTag, state.skin);
		boolean you = who == Minecraft.getInstance().player;
		state.setData(Dance.KEY, !you ? null : Studio.on() ? Studio.step(state.ageInTicks) : Dance.yours(state.ageInTicks));
		if (you) Studio.dress(who, state, partial);
	}

	/** The whole body moves too: it jumps, spins and lies down. */
	@Inject(method = "setupRotations(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;FF)V", at = @At("TAIL"))
	private void oxygen$dance(AvatarRenderState state, PoseStack pose, float bodyRot, float scale, CallbackInfo ci) {
		Dance.Step s = state.getData(Dance.KEY);
		if (s != null) Dance.place(s, pose);
	}
}
