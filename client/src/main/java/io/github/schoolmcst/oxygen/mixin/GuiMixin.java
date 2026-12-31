package io.github.schoolmcst.oxygen.mixin;

import io.github.schoolmcst.oxygen.servers.ServersScreen;
import io.github.schoolmcst.oxygen.worlds.WorldsScreen;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Where the game opens its own lists of servers and worlds, for example after leaving a server, OXYGEN's pages come instead. */
@Mixin(Gui.class)
public abstract class GuiMixin {
	@ModifyVariable(method = "setScreen", at = @At("HEAD"), argsOnly = true)
	private Screen oxygen$pages(Screen screen) { return WorldsScreen.instead(ServersScreen.instead(screen)); }
}
