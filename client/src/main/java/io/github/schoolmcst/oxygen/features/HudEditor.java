package io.github.schoolmcst.oxygen.features;

import io.github.schoolmcst.oxygen.ui.OxScreen;
import io.github.schoolmcst.oxygen.ui.Skin;
import io.github.schoolmcst.oxygen.ui.Ui;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;

import java.util.LinkedHashMap;
import java.util.Map;

/** Drag things where you want them. They snap to the edges and the middle. */
public final class HudEditor extends OxScreen {
	private final Map<HudFeature, int[]> boxes = new LinkedHashMap<>();
	private HudFeature held;
	private double grabX, grabY;
	private boolean snapX, snapY;

	public HudEditor(Screen back) { super("Move things around", back); }

	@Override
	public void extractBackground(GuiGraphicsExtractor g) {
		if (minecraft.level == null) super.extractBackground(g);
		else g.fill(0, 0, width, height, 0x500A0D1C);
	}

	@Override
	protected void paint(Ui ui) {
		if (held != null && snapX) ui.fill(width / 2, 0, 1, height, Skin.alpha(Skin.accent(), 0.7f));
		if (held != null && snapY) ui.fill(0, height / 2, width, 1, Skin.alpha(Skin.accent(), 0.7f));
		boxes.clear();
		boolean any = false;
		for (HudFeature f : Features.HUD) {
			if (!f.on()) continue;
			any = true;
			int[] b = HudLayer.one(ui, minecraft, f, width, height, true);
			if (b == null) continue;
			boxes.put(f, b);
			boolean hot = held == f || (held == null && ui.hover(b[0], b[1], b[2], b[3]));
			ui.frame(b[0] - 1, b[1] - 1, b[2] + 2, b[3] + 2, 4, Skin.white(hot ? 1f : 0.45f));
			if (hot && held == null) ui.tip(f.name + "  ·  scroll to resize, right-click to reset");
		}
		int w = 250, x = (width - w) / 2, y = height / 2 - 24;
		if (!any) {
			ui.page(x, y, w, 48);
			ui.center(Skin.heavy("Nothing is switched on yet"), width / 2, y + 12, Skin.TEXT);
			ui.center(Skin.small("Switch on something from On screen, then come back."), width / 2, y + 27, Skin.MUTED);
		}
		if (held == null) ui.button("done", "Done", width / 2 - 34, height - 27, 68, 19, Ui.Kind.PRIMARY, true, this::onClose);
	}

	private HudFeature at(double x, double y) {
		HudFeature hit = null;
		for (Map.Entry<HudFeature, int[]> e : boxes.entrySet()) {
			int[] b = e.getValue();
			if (x >= b[0] && x < b[0] + b[2] && y >= b[1] && y < b[1] + b[3]) hit = e.getKey();
		}
		return hit;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent e, boolean doubled) {
		if (super.mouseClicked(e, doubled)) return true; // a button, even where something lies under it
		HudFeature f = at(e.x(), e.y());
		if (f != null) {
			if (e.isRightMouse()) {
				f.resetPlace();
				Ui.sound();
			} else {
				int[] b = boxes.get(f);
				held = f;
				grabX = e.x() - b[0];
				grabY = e.y() - b[1];
			}
			return true;
		}
		return false;
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
		if (held == null) return super.mouseDragged(e, dx, dy);
		int[] b = boxes.get(held);
		if (b == null) return true;
		double x = e.x() - grabX, y = e.y() - grabY, fw = Math.max(1, width - b[2] - 2 * HudLayer.AIR), fh = Math.max(1, height - b[3] - 2 * HudLayer.AIR);
		snapX = Math.abs(x + b[2] / 2.0 - width / 2.0) < 5;
		snapY = Math.abs(y + b[3] / 2.0 - height / 2.0) < 5;
		x -= HudLayer.AIR;
		y -= HudLayer.AIR;
		if (snapX) x = fw / 2;
		if (snapY) y = fh / 2;
		if (x < 4) x = 0;
		if (y < 4) y = 0;
		if (x > fw - 4) x = fw;
		if (y > fh - 4) y = fh;
		held.move((float) (x / fw), (float) (y / fh));
		return true;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent e) {
		held = null;
		snapX = snapY = false;
		return super.mouseReleased(e);
	}

	@Override
	public boolean mouseScrolled(double x, double y, double h, double v) {
		HudFeature f = at(x, y);
		if (f == null) return false;
		f.resize(f.scale() + (float) Math.signum(v) * 0.1f);
		return true;
	}
}
