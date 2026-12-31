package io.github.schoolmcst.oxygen.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.github.schoolmcst.oxygen.ui.Letters;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Smooth letters for what the game's menus write, see {@link Letters}. */
@Mixin(GuiGraphicsExtractor.class)
public abstract class GuiGraphicsMixin {
	@WrapMethod(method = "text(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;IIIZ)V")
	private void oxygen$text(Font font, FormattedCharSequence s, int x, int y, int color, boolean shadow, Operation<Void> original) {
		Font f = Letters.of(font);
		boolean smooth = Letters.smooth(f);
		original.call(f, smooth ? Letters.bold(s) : s, x, y, color, shadow && !smooth);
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
