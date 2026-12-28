package io.github.schoolmcst.oxygen.mixin;

import io.github.schoolmcst.oxygen.servers.ServersScreen;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Leaving a server opens the game's own server list; with OXYGEN's main menu on, that is OXYGEN's Servers page. */
@Mixin(Gui.class)
public abstract class GuiMixin {
	@ModifyVariable(method = "setScreen", at = @At("HEAD"), argsOnly = true)
	private Screen oxygen$servers(Screen screen) { return ServersScreen.instead(screen); }
}
