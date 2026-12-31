package io.github.schoolmcst.oxygen.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.github.schoolmcst.oxygen.features.Room;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Notes where the game draws the list of players, while its key is held. */
@Mixin(PlayerTabOverlay.class)
public abstract class RoomPlayersMixin {
	@WrapOperation(method = "extractContents", require = 0, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;fill(IIIII)V"))
	private void oxygen$players(GuiGraphicsExtractor g, int x, int y, int right, int bottom, int color, Operation<Void> original) {
		original.call(g, x, y, right, bottom, color);
		Room.note(Room.Of.PLAYERS, x, y, right - x, bottom - y);
	}
}
