package io.github.schoolmcst.oxygen.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import io.github.schoolmcst.oxygen.Oxygen;
import io.github.schoolmcst.oxygen.cosmetics.Aura;
import io.github.schoolmcst.oxygen.cosmetics.Cosmetics;
import io.github.schoolmcst.oxygen.cosmetics.Dance;
import io.github.schoolmcst.oxygen.cosmetics.Depth;
import io.github.schoolmcst.oxygen.cosmetics.Look;
import io.github.schoolmcst.oxygen.features.Badge;
import io.github.schoolmcst.oxygen.features.Features;
import io.github.schoolmcst.oxygen.photo.Studio;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Avatar;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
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
		state.setData(Dance.KEY, !you ? Dance.theirs(who.getUUID()) : Studio.on() ? Studio.step(state.ageInTicks) : Dance.yours(state.ageInTicks));
		if (you) Studio.dress(who, state, partial);
		Oxygen.guard("Depth", () -> Depth.look(state, you));
	}

	/** The whole body moves too: it jumps, spins and lies down. */
	@Inject(method = "setupRotations(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;FF)V", at = @At("TAIL"))
	private void oxygen$dance(AvatarRenderState state, PoseStack pose, float bodyRot, float scale, CallbackInfo ci) {
		Dance.Step s = state.getData(Dance.KEY);
		if (s != null) Dance.place(s, pose);
	}

	@Unique
	private boolean oxygen$sleeve;

	/** Your own arm in front of you: with depth, the sleeve on it is ours and not the game's flat one. */
	@ModifyVariable(method = "submitHand", at = @At("HEAD"), argsOnly = true)
	private boolean oxygen$flat(boolean sleeve, @Local(argsOnly = true) Identifier picture) {
		oxygen$sleeve = Depth.has(picture); // the game asks your character, whose flat sleeves are off then
		return sleeve && !oxygen$sleeve;
	}

	@Inject(method = "submitHand", at = @At("TAIL"))
	private void oxygen$deep(PoseStack pose, SubmitNodeCollector out, int light, Identifier picture, ModelPart arm, boolean sleeve, CallbackInfo ci) {
		if (!oxygen$sleeve) return;
		Depth.Mesh m = Depth.sleeve(picture, arm == ((PlayerModel) ((AvatarRenderer<?>) (Object) this).getModel()).rightArm);
		if (m == null) return;
		pose.pushPose();
		arm.translateAndRotate(pose);
		Depth.draw(pose, out, m, picture, light, OverlayTexture.NO_OVERLAY);
		pose.popPose();
	}
}
