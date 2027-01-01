package io.github.schoolmcst.oxygen.menu;

import io.github.schoolmcst.oxygen.Oxygen;
import io.github.schoolmcst.oxygen.cosmetics.Dance;
import io.github.schoolmcst.oxygen.cosmetics.Person;
import io.github.schoolmcst.oxygen.ui.Skin;
import io.github.schoolmcst.oxygen.ui.Ui;

/** Your dances and poses. It opens where you left it. */
public final class DanceWheel extends Wheel {
	private static int last;

	public DanceWheel() {
		super("Dances", Oxygen.danceKey);
		page = last;
	}

	@Override
	int count() { return Dance.ALL.size(); }

	@Override
	String name(int i) { return Dance.ALL.get(i).name(); }

	@Override
	void tile(Ui ui, int i, int x, int y, int side, boolean on) {
		Dance d = Dance.ALL.get(i);
		ui.g.enableScissor(x + 1, y + 1, x + side - 1, y + side - 14);
		Person.draw(ui.g, x + side / 2f, y + side - 17, side * 0.58f, d.view(), 0, 0, d);
		ui.g.disableScissor();
		ui.center(Skin.small(ui.trimSmall(d.name(), side - 4)), x + side / 2, y + side - 13, on ? Skin.TEXT : Skin.MUTED);
	}

	@Override
	void take(int i) { Dance.play(minecraft, Dance.ALL.get(i)); }

	@Override
	public void removed() {
		last = page;
		super.removed();
	}
}
