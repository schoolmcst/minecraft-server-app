package io.github.schoolmcst.oxygen.mixin;

import io.github.schoolmcst.oxygen.Oxygen;
import io.github.schoolmcst.oxygen.features.Picked;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundTakeItemEntityPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Somebody takes something from the ground. */
@Mixin(ClientPacketListener.class)
public abstract class TakeMixin {
	@Inject(method = "handleTakeItemEntity", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/ClientLevel;getEntity(I)Lnet/minecraft/world/entity/Entity;", ordinal = 0))
	private void oxygen$taken(ClientboundTakeItemEntityPacket p, CallbackInfo ci) {
		Oxygen.guard("Picked up", () -> Picked.taken(Minecraft.getInstance(), p.getItemId(), p.getPlayerId(), p.getAmount()));
	}
}
