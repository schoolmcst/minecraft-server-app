package io.github.schoolmcst.oxygen.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import io.github.schoolmcst.oxygen.ui.Letters;
import net.minecraft.client.StringSplitter;
import net.minecraft.client.gui.Font;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** While a menu is being drawn, texts are measured with the letters that they get, see {@link Letters}. So what should end at an edge does. */
@Mixin(Font.class)
public abstract class FontMixin {
	@ModifyExpressionValue(method = {
			"width(Ljava/lang/String;)I",
			"width(Lnet/minecraft/network/chat/FormattedText;)I",
			"width(Lnet/minecraft/util/FormattedCharSequence;)I",
			"plainSubstrByWidth(Ljava/lang/String;IZ)Ljava/lang/String;",
			"plainSubstrByWidth(Ljava/lang/String;I)Ljava/lang/String;",
			"substrByWidth(Lnet/minecraft/network/chat/FormattedText;I)Lnet/minecraft/network/chat/FormattedText;",
			"split(Lnet/minecraft/network/chat/FormattedText;I)Ljava/util/List;"
	}, at = @At(value = "FIELD", target = "Lnet/minecraft/client/gui/Font;splitter:Lnet/minecraft/client/StringSplitter;"))
	private StringSplitter oxygen$measure(StringSplitter usual) {
		Font me = (Font) (Object) this, shown = Letters.of(me);
		return shown == me ? usual : shown.getSplitter();
	}
}
