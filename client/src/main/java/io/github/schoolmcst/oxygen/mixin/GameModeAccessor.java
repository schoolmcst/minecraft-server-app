package io.github.schoolmcst.oxygen.mixin;

import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** How far you are with the block that you are mining. */
@Mixin(MultiPlayerGameMode.class)
public interface GameModeAccessor {
	@Accessor("destroyProgress")
	float oxygen$progress();

	@Accessor("destroyBlockPos")
	BlockPos oxygen$at();

	@Accessor("isDestroying")
	boolean oxygen$destroying();
}
