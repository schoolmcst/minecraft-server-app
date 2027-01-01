package io.github.schoolmcst.oxygen.mixin;

import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Where an inventory is on the screen, and what is under the mouse in it. */
@Mixin(AbstractContainerScreen.class)
public interface ContainerAccessor {
	@Accessor("leftPos")
	int oxygen$left();

	@Accessor("topPos")
	int oxygen$top();

	@Accessor("imageWidth")
	int oxygen$wide();

	@Invoker("getHoveredSlot")
	SlotWidget oxygen$under();
}
