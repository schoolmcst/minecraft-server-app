package io.github.schoolmcst.oxygen.mixin;

import io.github.schoolmcst.oxygen.features.Features;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** The time in front of every line in the chat. The game's log keeps the line as it was. */
@Mixin(ChatComponent.class)
public abstract class ChatMixin {
	@Unique
	private GuiMessage oxygen$from, oxygen$to;

	@ModifyArg(method = "addMessage", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/ChatComponent;addMessageToDisplayQueue(Lnet/minecraft/client/multiplayer/chat/GuiMessage;)V"))
	private GuiMessage oxygen$shown(GuiMessage m) {
		if (!Features.CHAT_CLOCK.on()) return m;
		oxygen$from = m;
		return oxygen$to = new GuiMessage(m.addedTime(), Component.empty().append(Component.literal(Features.chatTime()).withColor(0x9AA3B5)).append(m.content()), m.signature(), m.source(), m.tag());
	}

	@ModifyArg(method = "addMessage", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/ChatComponent;addMessageToQueue(Lnet/minecraft/client/multiplayer/chat/GuiMessage;)V"))
	private GuiMessage oxygen$kept(GuiMessage m) { return m == oxygen$from ? oxygen$to : m; }
}
