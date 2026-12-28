package io.github.schoolmcst.oxygen.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.schoolmcst.oxygen.menu.TitleMenu;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Puts OXYGEN's main menu in place of the game's. It stays the game's own title screen underneath, so other mods still recognize it. */
@Mixin(TitleScreen.class)
public abstract class TitleScreenMixin extends Screen {
	@Shadow
	private boolean fading;

	@Unique
	private TitleMenu oxygen$menu;

	protected TitleScreenMixin(Component title) { super(title); }

	@Inject(method = "init", at = @At("RETURN"))
	private void oxygen$init(CallbackInfo ci) {
		oxygen$menu = TitleMenu.enabled() ? new TitleMenu(this) : null;
		if (oxygen$menu == null) return;
		fading = false;
		clearWidgets();
	}

	@Inject(method = "extractBackground", at = @At("HEAD"), cancellable = true)
	private void oxygen$background(GuiGraphicsExtractor g, CallbackInfo ci) {
		if (oxygen$menu == null) return;
		oxygen$menu.background(g);
		ci.cancel();
	}

	@Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
	private void oxygen$draw(GuiGraphicsExtractor g, CallbackInfo ci) {
		if (oxygen$menu == null) return;
		oxygen$menu.draw(g);
		super.extractRenderState(g);
		ci.cancel();
	}

	@Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
	private void oxygen$click(MouseButtonEvent e, boolean doubled, CallbackInfoReturnable<Boolean> cir) {
		if (oxygen$menu != null) cir.setReturnValue(super.mouseClicked(e, doubled) || oxygen$menu.click(e.x(), e.y(), e.button() == InputConstants.MOUSE_BUTTON_LEFT ? 0 : 1));
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
		return oxygen$menu != null && oxygen$menu.drag(dx) || super.mouseDragged(e, dx, dy);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent e) {
		if (oxygen$menu != null) oxygen$menu.release();
		return super.mouseReleased(e);
	}

	@Override
	public boolean keyPressed(KeyEvent e) {
		if (oxygen$menu != null) {
			if (e.key() == InputConstants.KEY_TAB) {
				oxygen$menu.ui.focusNext((e.modifiers() & InputConstants.MOD_SHIFT) != 0);
				return true;
			}
			if ((e.key() == InputConstants.KEY_RETURN || e.key() == InputConstants.KEY_SPACE) && oxygen$menu.ui.pressFocused()) return true;
		}
		return super.keyPressed(e);
	}
}
