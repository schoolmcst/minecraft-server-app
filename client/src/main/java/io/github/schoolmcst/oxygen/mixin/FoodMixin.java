package io.github.schoolmcst.oxygen.mixin;

import io.github.schoolmcst.oxygen.Oxygen;
import io.github.schoolmcst.oxygen.features.Features;
import io.github.schoolmcst.oxygen.features.Food;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** More over the game's drumsticks. */
@Mixin(Hud.class)
public abstract class FoodMixin {
	@Inject(method = "extractFood", at = @At("TAIL"))
	private void oxygen$meal(GuiGraphicsExtractor g, Player who, int y, int right, CallbackInfo ci) {
		if (Features.MEAL.on()) Oxygen.guard("Food preview", () -> Food.bar(g, who, y, right));
	}
}
