package io.github.schoolmcst.oxygen.menu;

import io.github.schoolmcst.oxygen.Oxygen;
import io.github.schoolmcst.oxygen.features.Quick;
import io.github.schoolmcst.oxygen.ui.Skin;
import io.github.schoolmcst.oxygen.ui.Ui;
import net.minecraft.util.FormattedCharSequence;

import java.util.List;

/** Your quick messages. */
public final class QuickWheel extends Wheel {
	public QuickWheel() { super("Quick messages", Oxygen.quickKey); }

	@Override
	int count() { return Quick.COUNT; }

	@Override
	String name(int i) { return Quick.get(i).isBlank() ? "Empty" : "Send it"; }

	@Override
	void tile(Ui ui, int i, int x, int y, int side, boolean on) {
		String s = Quick.get(i);
		if (s.isBlank()) {
			ui.center(Skin.small("Empty"), x + side / 2, y + side / 2 - 4, Skin.white(0.35f));
			return;
		}
		List<FormattedCharSequence> all = ui.font.split(Skin.heavy(s), side - 12), lines = all.subList(0, Math.min(4, all.size()));
		for (int n = 0; n < lines.size(); n++) ui.g.text(ui.font, lines.get(n), x + (side - ui.font.width(lines.get(n))) / 2, y + side / 2 - lines.size() * 11 / 2 + 1 + n * 11, on ? Skin.TEXT : Skin.white(0.86f), false);
	}

	@Override
	void take(int i) { Quick.send(minecraft, i); }
}
