package io.github.schoolmcst.oxygen.menu;

import com.mojang.blaze3d.platform.cursor.CursorTypes;
import io.github.schoolmcst.oxygen.cosmetics.Person;
import io.github.schoolmcst.oxygen.ui.Ui;

/** Your character in a menu. It looks at the mouse. Drag it to turn it around, click it to change what it wears. */
final class Figure {
	private static float turn;

	private final Runnable wardrobe;
	private boolean turning;
	private double moved;
	private long let;

	/** Where its feet are and how tall it is, in the units of the menu. */
	float stand, floor, tall;

	Figure(Runnable wardrobe) { this.wardrobe = wardrobe; }

	/** {@code k} is how large one unit of the menu is in the game's scaled pixels. */
	void draw(Ui ui, float k, float swayX, float swayY) {
		float ago = (System.nanoTime() - let) / 1e9f;
		if (!turning && ago > 4) { // after a while it turns back to you
			float home = Math.round(turn / 360) * 360f;
			turn += (home - turn) * Math.min(1, (ago - 4) * 0.03f);
		}
		if (!turning && over(ui.mx, ui.my)) {
			ui.g.requestCursor(CursorTypes.POINTING_HAND);
			ui.tip("Change what you wear");
		}
		float dx = (ui.mx - stand) / 240f, dy = (ui.my - (floor - tall * 0.88f)) / 150f;
		float x = stand + swayX, y = floor + swayY;
		ui.slab(x - 25, y - 1, 50, 3, 0, 0x6004060F);
		ui.g.nextStratum();
		Person.draw(ui.g, x * k, y * k, tall * k, turn + 9, Math.clamp(dx, -1f, 1f), Math.clamp(dy, -1f, 1f));
		ui.g.nextStratum();
	}

	private boolean over(double x, double y) { return Math.abs(x - stand) < tall * 0.27f && y > floor - tall * 1.03f && y < floor; }

	/** All of these get the place of the mouse in the units of the menu. */
	boolean press(double x, double y, int button) {
		if (button != 0 || !over(x, y)) return false;
		turning = true;
		moved = 0;
		return true;
	}

	boolean drag(double dx) {
		if (!turning) return false;
		turn += (float) (dx * 1.2);
		moved += Math.abs(dx);
		return true;
	}

	void release() {
		if (!turning) return;
		turning = false;
		let = System.nanoTime();
		if (moved < 3) {
			Ui.sound();
			wardrobe.run();
		}
	}
}
