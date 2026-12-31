package io.github.schoolmcst.oxygen.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import io.github.schoolmcst.oxygen.ui.Letters;
import net.minecraft.client.gui.Font;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** The labels of buttons, sliders and headings go another way than all other text. */
@Mixin(targets = "net.minecraft.client.gui.GuiGraphicsExtractor$RenderingTextCollector")
public abstract class TextCollectorMixin {
	@ModifyExpressionValue(method = {
			"accept(Lnet/minecraft/client/gui/TextAlignment;IILnet/minecraft/client/gui/ActiveTextCollector$Parameters;Lnet/minecraft/util/FormattedCharSequence;)V",
			"acceptScrolling(Lnet/minecraft/network/chat/Component;IIIIILnet/minecraft/client/gui/ActiveTextCollector$Parameters;)V"
	}, at = @At(value = "FIELD", target = "Lnet/minecraft/client/Minecraft;font:Lnet/minecraft/client/gui/Font;"))
	private Font oxygen$letters(Font f) { return Letters.of(f); }

	private static final String OXYGEN$LINE = "accept(Lnet/minecraft/client/gui/TextAlignment;IILnet/minecraft/client/gui/ActiveTextCollector$Parameters;Lnet/minecraft/util/FormattedCharSequence;)V";
	private static final String OXYGEN$MADE = "Lnet/minecraft/client/renderer/state/gui/GuiTextRenderState;<init>(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;Lorg/joml/Matrix3x2fc;IIIIZZLnet/minecraft/client/gui/navigation/ScreenRectangle;)V";

	@ModifyArg(method = OXYGEN$LINE, at = @At(value = "INVOKE", target = OXYGEN$MADE), index = 1)
	private FormattedCharSequence oxygen$bold(FormattedCharSequence s) { return Letters.inside() ? Letters.bold(s) : s; }

	@ModifyArg(method = OXYGEN$LINE, at = @At(value = "INVOKE", target = OXYGEN$MADE), index = 7)
	private boolean oxygen$shadow(boolean shadow) { return shadow && !Letters.inside(); }
}
