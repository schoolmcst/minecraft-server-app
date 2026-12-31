package io.github.schoolmcst.oxygen.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.github.schoolmcst.oxygen.features.Room;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.BossHealthOverlay;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Notes where the game draws the bars of bosses: 182 wide and 5 high, under a name in the middle. */
@Mixin(BossHealthOverlay.class)
public abstract class RoomBossMixin {
	@WrapOperation(method = "extractRenderState", require = 0, at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;text(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;III)V"))
	private void oxygen$bosses(GuiGraphicsExtractor g, Font font, Component name, int x, int y, int color, Operation<Void> original) {
		original.call(g, font, name, x, y, color);
		int left = Math.min(x, g.guiWidth() / 2 - 91);
		Room.note(Room.Of.BOSSES, left, y, g.guiWidth() - 2 * left, 14);
	}
}
