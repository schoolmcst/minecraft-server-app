package io.github.schoolmcst.oxygen.mixin;

import io.github.schoolmcst.oxygen.ui.Letters;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A text box in one of the game's menus also has to measure with the smooth letters, or the typing mark stands in the wrong place. */
@Mixin(EditBox.class)
public abstract class EditBoxMixin {
	@Mutable
	@Shadow
	@Final
	private Font font;

	@Inject(method = "extractWidgetRenderState", at = @At("HEAD"))
	private void oxygen$letters(GuiGraphicsExtractor g, CallbackInfo ci) { font = Letters.of(font); }
}
