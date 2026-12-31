package io.github.schoolmcst.oxygen.mixin;

import io.github.schoolmcst.oxygen.features.Features;
import net.minecraft.world.item.component.ItemContainerContents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The game's own list of the first five things in a box says less than the pictures. */
@Mixin(ItemContainerContents.class)
public abstract class DetailsTextMixin {
	@Inject(method = "addToTooltip", at = @At("HEAD"), cancellable = true)
	private void oxygen$pictures(CallbackInfo ci) {
		if (Features.DETAILS != null && Features.DETAILS.on()) ci.cancel();
	}
}
