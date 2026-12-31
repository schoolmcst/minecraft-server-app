package io.github.schoolmcst.oxygen.mixin;

import io.github.schoolmcst.oxygen.features.Details;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Optional;

/** Pictures of what is in a box, where bundles have theirs. */
@Mixin(ItemStack.class)
public abstract class DetailsMixin {
	@Inject(method = "getTooltipImage", at = @At("RETURN"), cancellable = true)
	private void oxygen$inside(CallbackInfoReturnable<Optional<TooltipComponent>> cir) {
		if (cir.getReturnValue().isPresent()) return;
		TooltipComponent c = Details.in((ItemStack) (Object) this);
		if (c != null) cir.setReturnValue(Optional.of(c));
	}
}
