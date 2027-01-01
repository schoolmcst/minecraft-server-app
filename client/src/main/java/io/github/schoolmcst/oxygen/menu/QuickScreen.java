package io.github.schoolmcst.oxygen.menu;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.schoolmcst.oxygen.Oxygen;
import io.github.schoolmcst.oxygen.features.Quick;
import io.github.schoolmcst.oxygen.ui.OxScreen;
import io.github.schoolmcst.oxygen.ui.Skin;
import io.github.schoolmcst.oxygen.ui.Ui;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;

/** Where the quick messages are written. */
public final class QuickScreen extends OxScreen {
	private final EditBox[] boxes = new EditBox[Quick.COUNT];

	public QuickScreen(Screen back) { super("Quick messages", back); }

	private int w() { return Math.min(width - 16, 372); }

	private int x(int i) { return (width - w()) / 2 + 12 + i % 2 * ((w() - 24 - 8) / 2 + 8); }

	private int y(int i) { return height / 2 - 104 + 50 + i / 2 * 27; }

	@Override
	protected void init() {
		for (int i = 0; i < boxes.length; i++) {
			int n = i;
			boxes[i] = box(x(i) + 11, y(i) + 6, (w() - 32) / 2 - 20, "Empty", 256);
			boxes[i].setValue(Quick.get(i));
			boxes[i].setResponder(s -> Quick.set(n, s));
			addRenderableWidget(boxes[i]);
		}
	}

	@Override
	protected void paint(Ui ui) {
		int w = w(), x = (width - w) / 2, y = height / 2 - 104;
		ui.page(x, y, w, 208);
		header(ui, "Quick messages", "Hold " + Oxygen.quickKey.getTranslatedKeyMessage().getString() + " in the game and pick one", x + 12, y + 12);
		for (int i = 0; i < boxes.length; i++) ui.field(boxes[i], x(i), y(i), (w - 32) / 2, 21);
		ui.small(ui.trimSmall("With a / in front it is a command.", w - 110), x + 14, y + 182, Skin.MUTED);
		ui.button("done", "Done", x + w - 12 - 64, y + 177, 64, 19, Ui.Kind.PRIMARY, true, this::onClose);
	}

	@Override
	public boolean keyPressed(KeyEvent e) {
		if (getFocused() instanceof EditBox && (e.key() == InputConstants.KEY_RETURN || e.key() == InputConstants.KEY_NUMPADENTER)) {
			setFocused(null);
			return true;
		}
		return super.keyPressed(e);
	}
}
