package io.github.schoolmcst.oxygen.mixin;

import net.minecraft.client.gui.Font;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Lets text boxes use OXYGEN's lettering. */
@Mixin(Font.class)
public interface FontAccessor {
	@Accessor("provider")
	Font.Provider oxygen$provider();
}
