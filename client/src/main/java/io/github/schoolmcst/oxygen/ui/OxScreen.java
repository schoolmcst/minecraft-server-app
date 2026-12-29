package io.github.schoolmcst.oxygen.ui;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.schoolmcst.oxygen.Config;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Base of every OXYGEN screen. */
public abstract class OxScreen extends Screen {
	protected final Screen back;
	public final Ui ui = new Ui();

	protected OxScreen(String title, Screen back) {
		super(Component.literal(title));
		this.back = back;
	}

	protected abstract void paint(Ui ui);

	@Override
	public void extractBackground(GuiGraphicsExtractor g) {
		if (minecraft.level == null) Sky.draw(g, width, height);
		extractBlurredBackground(g); // the pixel landscape becomes soft, and so does the world
		if (minecraft.level != null) g.fill(0, 0, width, height, 0x480A0D1C);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g) {
		ui.begin(g);
		paint(ui);
		super.extractRenderState(g);
		overlay(ui);
		ui.end(width, height);
	}

	/** Drawn above text boxes. */
	protected void overlay(Ui ui) { }

	/** A text box without the game's own frame; the screen draws the frame. */
	protected EditBox box(int x, int y, int w, String hint, int max) {
		EditBox b = new EditBox(Skin.typing(), x, y, w, 10, Component.literal(hint));
		b.setBordered(false);
		b.setMaxLength(max);
		b.setTextColor(Skin.TEXT);
		b.setTextShadow(false);
		return b;
	}

	/** Back arrow, title and an optional line under it. */
	protected void header(Ui ui, String title, String sub, int x, int y) {
		ui.button("back", Sign.BACK, null, x, y, 19, 19, Ui.Kind.GLASS, true, this::onClose);
		ui.text(Skin.title(title), x + 27, y + (sub == null ? 6 : 1), Skin.TEXT);
		if (sub != null) ui.small(sub, x + 27, y + 13, Skin.MUTED);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent e, boolean doubled) {
		if (super.mouseClicked(e, doubled)) return true;
		setFocused(null);
		return ui.click(e.x(), e.y(), e.button() == InputConstants.MOUSE_BUTTON_LEFT ? 0 : 1);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
		return ui.drag(e.x()) || super.mouseDragged(e, dx, dy);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent e) {
		ui.release();
		return super.mouseReleased(e);
	}

	@Override
	public boolean mouseScrolled(double x, double y, double h, double v) {
		return ui.scroll(x, y, v) || super.mouseScrolled(x, y, h, v);
	}

	@Override
	public boolean keyPressed(KeyEvent e) {
		boolean typing = getFocused() instanceof EditBox;
		if (e.key() == InputConstants.KEY_TAB) {
			setFocused(null);
			ui.focusNext((e.modifiers() & InputConstants.MOD_SHIFT) != 0);
			return true;
		}
		if (!typing && (e.key() == InputConstants.KEY_RETURN || e.key() == InputConstants.KEY_SPACE) && ui.pressFocused()) return true;
		return super.keyPressed(e);
	}

	@Override
	public void onClose() {
		Config.save();
		minecraft.gui.setScreen(back);
	}

	@Override
	public void removed() {
		Config.save();
		super.removed();
	}

	@Override
	public boolean isPauseScreen() { return false; }
}
