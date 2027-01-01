package io.github.schoolmcst.oxygen.mixin;

import io.github.schoolmcst.oxygen.features.Badge;
import io.github.schoolmcst.oxygen.features.Features;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The sign in the list of players. */
@Mixin(PlayerTabOverlay.class)
public abstract class ListedNameMixin {
	@Inject(method = "getNameForDisplay", at = @At("RETURN"), cancellable = true)
	private void oxygen$badge(PlayerInfo who, CallbackInfoReturnable<Component> cir) {
		if (Features.BADGE.on()) cir.setReturnValue(Badge.with(cir.getReturnValue(), who.getSkin()));
	}
}
