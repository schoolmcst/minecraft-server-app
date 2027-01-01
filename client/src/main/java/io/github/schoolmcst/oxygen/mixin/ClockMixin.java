package io.github.schoolmcst.oxygen.mixin;

import io.github.schoolmcst.oxygen.features.Features;
import io.github.schoolmcst.oxygen.photo.Studio;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Another time of day, only for your eyes: the server's clock stays as it is, and so does the number of the day. */
@Mixin(targets = "net.minecraft.client.ClientClockManager$ClientClockInstance")
public abstract class ClockMixin {
	@Inject(method = "totalTicks", at = @At("RETURN"), cancellable = true)
	private void oxygen$time(CallbackInfoReturnable<Long> cir) {
		int studio = Studio.time();
		if (studio >= 0 || Features.TIME.on()) cir.setReturnValue(Math.floorDiv(cir.getReturnValueJ(), 24000L) * 24000L + (studio >= 0 ? studio : Features.shownTime()));
	}
}
