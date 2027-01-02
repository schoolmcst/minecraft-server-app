package io.github.schoolmcst.oxygen.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.github.schoolmcst.oxygen.features.Room;
import io.github.schoolmcst.oxygen.ui.Glass;
import io.github.schoolmcst.oxygen.ui.Letters;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Smooth letters for what the game's menus write, see {@link Letters}. */
@Mixin(GuiGraphicsExtractor.class)
public abstract class GuiGraphicsMixin {
	@WrapMethod(method = "text(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;IIIZ)V")
	private void oxygen$text(Font font, FormattedCharSequence s, int x, int y, int color, boolean shadow, Operation<Void> original) {
		Font f = Letters.of(font);
		boolean smooth = Letters.smooth(f);
		original.call(f, smooth ? Glass.readable(Letters.bold(s), color) : s, x, y, Glass.ink(color), shadow && !smooth);
	}

	// inventories in dark glass, see Glass
	@ModifyVariable(method = "blit(Lnet/minecraft/client/gui/GuiPipeline;Lnet/minecraft/resources/Identifier;IIFFIIIIIII)V", at = @At("HEAD"), argsOnly = true)
	private Identifier oxygen$back(Identifier picture) { return Glass.swap(picture); }

	@Inject(method = "blitSprite(Lnet/minecraft/client/gui/GuiPipeline;Lnet/minecraft/resources/Identifier;IIIII)V", at = @At("HEAD"), cancellable = true)
	private void oxygen$part(GuiPipeline how, Identifier part, int x, int y, int w, int h, int color, CallbackInfo ci) {
		Room.part((GuiGraphicsExtractor) (Object) this, x, y, w, h);
		if (Glass.part((GuiGraphicsExtractor) (Object) this, how, part, x, y, w, h, color)) ci.cancel();
	}

	@Inject(method = "blitSprite(Lnet/minecraft/client/gui/GuiPipeline;Lnet/minecraft/resources/Identifier;IIIIIIIII)V", at = @At("HEAD"), cancellable = true)
	private void oxygen$piece(GuiPipeline how, Identifier part, int pw, int ph, int u, int v, int x, int y, int w, int h, int color, CallbackInfo ci) {
		if (Glass.piece((GuiGraphicsExtractor) (Object) this, how, part, pw, ph, u, v, x, y, w, h, color)) ci.cancel();
	}

	/** The digits on a stack keep their pixels and their shadow, or nobody could read them on the item. */
	@WrapMethod(method = "itemCount")
	private void oxygen$count(Font font, ItemStack item, int x, int y, String text, Operation<Void> original) {
		boolean was = Letters.pause(true);
		original.call(font, item, x, y, text);
		Letters.pause(was);
	}

	@ModifyVariable(method = {
			"centeredText(Lnet/minecraft/client/gui/Font;Ljava/lang/String;III)V",
			"centeredText(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;III)V",
			"centeredText(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;III)V"
	}, at = @At("HEAD"), argsOnly = true)
	private Font oxygen$middle(Font f) { return Letters.of(f); }

	@ModifyVariable(method = "setTooltipForNextFrameInternal(Lnet/minecraft/client/gui/Font;Ljava/util/List;IILnet/minecraft/client/gui/screens/inventory/tooltip/ClientTooltipPositioner;Lnet/minecraft/resources/Identifier;ZI)V", at = @At("HEAD"), argsOnly = true)
	private Font oxygen$tip(Font f) { return Letters.of(f); }
}
