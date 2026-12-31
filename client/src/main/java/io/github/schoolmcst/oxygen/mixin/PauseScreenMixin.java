package io.github.schoolmcst.oxygen.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.schoolmcst.oxygen.menu.PauseMenu;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.toasts.NowPlayingToast;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Puts OXYGEN's pause menu over the game's, which stays underneath with all of its buttons. */
@Mixin(PauseScreen.class)
public abstract class PauseScreenMixin extends Screen {
	@Shadow
	@Final
	private boolean showPauseMenu;

	@Unique
	private PauseMenu oxygen$menu;

	protected PauseScreenMixin(Component title) { super(title); }

	@Shadow
	public abstract boolean rendersNowPlayingToast();

	@Inject(method = "init", at = @At("RETURN"))
	private void oxygen$init(CallbackInfo ci) { oxygen$menu = showPauseMenu && PauseMenu.enabled() ? new PauseMenu((PauseScreen) (Object) this) : null; }

	@Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
	private void oxygen$draw(GuiGraphicsExtractor g, CallbackInfo ci) {
		if (oxygen$menu == null) return;
		oxygen$menu.draw(g);
		super.extractRenderState(g);
		if (rendersNowPlayingToast()) { // which music plays, at the lower edge because its usual place is taken
			g.pose().pushMatrix();
			g.pose().translate(width / 2f - 60, height - 34f);
			NowPlayingToast.extractToast(g, font);
			g.pose().popMatrix();
		}
		ci.cancel();
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent e, boolean doubled) {
		return super.mouseClicked(e, doubled) || oxygen$menu != null && oxygen$menu.click(e.x(), e.y(), e.button() == InputConstants.MOUSE_BUTTON_LEFT ? 0 : 1);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) { return oxygen$menu != null && oxygen$menu.drag(dx) || super.mouseDragged(e, dx, dy); }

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
