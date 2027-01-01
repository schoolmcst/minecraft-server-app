package io.github.schoolmcst.oxygen.mixin;

import io.github.schoolmcst.oxygen.servers.Tunnel;
import io.netty.channel.ChannelHandler;
import io.netty.channel.EventLoopGroup;
import net.minecraft.server.network.ServerConnectionListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Friends who come from far away are greeted by the game the same way as those in the house. */
@Mixin(ServerConnectionListener.class)
public abstract class ListenerMixin {
	@ModifyArg(method = "startTcpServerListener", at = @At(value = "INVOKE", target = "Lio/netty/bootstrap/ServerBootstrap;childHandler(Lio/netty/channel/ChannelHandler;)Lio/netty/bootstrap/ServerBootstrap;"))
	private ChannelHandler oxygen$greet(ChannelHandler h) {
		Tunnel.greet = h;
		return h;
	}

	@ModifyArg(method = "startTcpServerListener", at = @At(value = "INVOKE", target = "Lio/netty/bootstrap/ServerBootstrap;group(Lio/netty/channel/EventLoopGroup;)Lio/netty/bootstrap/ServerBootstrap;"))
	private EventLoopGroup oxygen$threads(EventLoopGroup g) {
		Tunnel.threads = g;
		return g;
	}

	@Inject(method = "stop", at = @At("HEAD"))
	private void oxygen$hangUp(CallbackInfo ci) { Tunnel.stop(); }
}
