package io.github.schoolmcst.oxygen.mixin;

import io.github.schoolmcst.oxygen.cosmetics.Skins;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.player.PlayerSkin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A skin that you have just put on is there at once; the game would only show it after joining again. */
@Mixin(AbstractClientPlayer.class)
public abstract class ClientPlayerMixin {
	@Inject(method = "getSkin", at = @At("RETURN"), cancellable = true)
	private void oxygen$worn(CallbackInfoReturnable<PlayerSkin> cir) {
		if (Skins.worn() != null && (Object) this == Minecraft.getInstance().player) cir.setReturnValue(Skins.yours(cir.getReturnValue()));
	}
}
