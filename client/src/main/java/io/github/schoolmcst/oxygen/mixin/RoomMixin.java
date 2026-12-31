package io.github.schoolmcst.oxygen.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.github.schoolmcst.oxygen.features.Room;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.Hud;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Notes where the game draws the pictures of effects and the scores at the side. */
@Mixin(Hud.class)
public abstract class RoomMixin {
	@WrapOperation(method = "extractEffects", require = 0, at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lnet/minecraft/client/gui/GuiPipeline;Lnet/minecraft/resources/Identifier;IIII)V"))
	private void oxygen$effects(GuiGraphicsExtractor g, GuiPipeline how, Identifier sprite, int x, int y, int w, int h, Operation<Void> original) {
		original.call(g, how, sprite, x, y, w, h);
		Room.note(Room.Of.EFFECTS, x, y, w, h);
	}

	@WrapOperation(method = "displayScoreboardSidebar", require = 0, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;fill(IIIII)V"))
	private void oxygen$scores(GuiGraphicsExtractor g, int x, int y, int right, int bottom, int color, Operation<Void> original) {
		original.call(g, x, y, right, bottom, color);
		Room.note(Room.Of.SCORES, x, y, right - x, bottom - y);
	}
}
