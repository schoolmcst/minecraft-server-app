package io.github.schoolmcst.oxygen.mixin;

import io.github.schoolmcst.oxygen.cosmetics.Cosmetics;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.core.ClientAsset;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.player.PlayerSkin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Hands your own character the cape you picked; the game does the rest, wind and all. */
@Mixin(AvatarRenderer.class)
public abstract class AvatarRendererMixin {
	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V", at = @At("RETURN"))
	private void oxygen$cape(Avatar who, AvatarRenderState state, float partial, CallbackInfo ci) {
		if (who != Minecraft.getInstance().player) return;
		Cosmetics.Cape c = Cosmetics.cape();
		if (c == null) return;
		PlayerSkin s = state.skin;
		ClientAsset.Texture t = new ClientAsset.ResourceTexture(c.texture(), c.texture());
		state.skin = new PlayerSkin(s.body(), t, t, s.model(), s.secure());
		state.showCape = true;
	}
}
