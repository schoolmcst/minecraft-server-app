package io.github.schoolmcst.oxygen.mixin;

import io.github.schoolmcst.oxygen.servers.Together;
import net.minecraft.client.server.IntegratedPlayerList;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.network.chat.Component;
import net.minecraft.server.players.NameAndId;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.net.SocketAddress;

/** Somebody wants to come into your own world. */
@Mixin(IntegratedPlayerList.class)
public abstract class KnockMixin {
	@Shadow
	public abstract IntegratedServer getServer();

	@Inject(method = "canPlayerLogin", at = @At("RETURN"), cancellable = true)
	private void oxygen$knock(SocketAddress from, NameAndId who, CallbackInfoReturnable<Component> cir) {
		if (cir.getReturnValue() != null || getServer().isSingleplayerOwner(who)) return;
		Component wait = Together.knock(who);
		if (wait != null) cir.setReturnValue(wait);
	}
}
