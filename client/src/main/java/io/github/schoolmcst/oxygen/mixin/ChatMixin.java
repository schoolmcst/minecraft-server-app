package io.github.schoolmcst.oxygen.mixin;

import io.github.schoolmcst.oxygen.features.Faces;
import io.github.schoolmcst.oxygen.features.Features;
import io.github.schoolmcst.oxygen.servers.Together;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.client.multiplayer.chat.GuiMessageSource;
import net.minecraft.client.multiplayer.chat.GuiMessageTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MessageSignature;
import net.minecraft.network.chat.MutableComponent;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The time and a face in front of every line in the chat. The game's log keeps the line as it was. */
@Mixin(ChatComponent.class)
public abstract class ChatMixin {
	@Unique
	private GuiMessage oxygen$from, oxygen$to;

	@ModifyArg(method = "addMessage", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/ChatComponent;addMessageToDisplayQueue(Lnet/minecraft/client/multiplayer/chat/GuiMessage;)V"))
	private GuiMessage oxygen$shown(GuiMessage m) {
		Component face = Features.FACES.on() ? Faces.of(m.content()) : null;
		if (!Features.CHAT_CLOCK.on() && face == null) return m;
		MutableComponent line = Component.empty();
		if (Features.CHAT_CLOCK.on()) line.append(Component.literal(Features.chatTime()).withColor(0x9AA3B5));
		if (face != null) line.append(face);
		oxygen$from = m;
		return oxygen$to = new GuiMessage(m.addedTime(), line.append(m.content()), m.signature(), m.source(), m.tag());
	}

	@ModifyArg(method = "addMessage", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/ChatComponent;addMessageToQueue(Lnet/minecraft/client/multiplayer/chat/GuiMessage;)V"))
	private GuiMessage oxygen$kept(GuiMessage m) { return m == oxygen$from ? oxygen$to : m; }

	@Shadow
	@Final
	private Minecraft minecraft;

	@Shadow
	protected abstract void addMessage(Component line, MessageSignature signature, GuiMessageSource source, GuiMessageTag tag);

	/**
	 * Simple Voice Chat says "Microphone unavailable" from a thread of its own (2.6.28). If a letter of it hasn't been shown before, the game would put it into its picture of letters
	 * right there, where there is no graphics card to talk to, and the whole game closes at once. So lines from elsewhere wait for the game's own thread.
	 */
	@Inject(method = "addMessage", at = @At("HEAD"), cancellable = true)
	private void oxygen$thread(Component line, MessageSignature signature, GuiMessageSource source, GuiMessageTag tag, CallbackInfo ci) {
		if (minecraft.isSameThread()) return;
		minecraft.execute(() -> addMessage(line, signature, source, tag));
		ci.cancel();
	}

	@Inject(method = "addClientSystemMessage", at = @At("HEAD"), cancellable = true)
	private void oxygen$address(Component line, CallbackInfo ci) {
		if (Together.heard(line)) ci.cancel();
	}
}
