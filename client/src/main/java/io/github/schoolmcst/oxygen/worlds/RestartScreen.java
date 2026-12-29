package io.github.schoolmcst.oxygen.worlds;

import io.github.schoolmcst.oxygen.Oxygen;
import io.github.schoolmcst.oxygen.ui.OxScreen;
import io.github.schoolmcst.oxygen.ui.Skin;
import io.github.schoolmcst.oxygen.ui.Ui;
import net.minecraft.client.gui.screens.Screen;

/** Asks before the game restarts into a modded world, or back to the normal game. */
public final class RestartScreen extends OxScreen {
	private final WorldPacks.Pack pack;
	private volatile String problem;
	private volatile boolean going;
	private float spin;

	public RestartScreen(Screen back, WorldPacks.Pack pack) {
		super("Restart", back);
		this.pack = pack;
	}

	private void go() {
		going = true;
		problem = null;
		Thread t = new Thread(() -> {
			try {
				Process p = Relaunch.start(pack);
				if (p == null) return; // picture test
				for (int i = 0; i < 25; i++) {
					Thread.sleep(100);
					if (!p.isAlive()) throw new IllegalStateException("The new game closed right away (code " + p.exitValue() + ")");
				}
				minecraft.execute(minecraft::stop);
			} catch (Exception e) {
				Oxygen.LOG.error("Restart failed", e);
				problem = e.getMessage() == null ? e.toString() : e.getMessage();
				going = false;
			}
		}, "OXYGEN restart");
		t.setDaemon(true);
		t.start();
	}

	@Override
	protected void paint(Ui ui) {
		int w = Math.min(290, width - 24), h = 116, x = (width - w) / 2, y = (height - h) / 2;
		ui.page(x, y, w, h);
		String title = pack == null ? "Back to normal?" : "Ready to play";
		ui.text(Skin.title(title), x + 16, y + 15, Skin.TEXT);
		if (pack != null) ui.right(Skin.heavy(ui.trimHeavy(pack.name, w - 44 - ui.width(Skin.title(title)))), x + w - 16, y + 15, Skin.SUN);
		if (going) {
			spin += 0.04f;
			ui.wrap("Starting the game again. This window closes when the new one opens.", x + 16, y + 34, w - 32, Skin.MUTED, 3);
			int bw = w - 32;
			float p = (float) (0.5 + 0.5 * Math.sin(spin));
			ui.bar(x + 16, y + h - 26, bw, 7, 0);
			ui.lit(x + 17 + Math.round((bw - 52) * p), y + h - 25, 50, 5, 1f, 0f);
			return;
		}
		String text = pack == null ? "The game restarts without this world's mods. It takes about as long as starting it normally."
				: "Mods can only load while the game starts, so OXYGEN restarts once and then opens your world.";
		ui.wrap(problem == null ? text : "That didn't work: " + problem, x + 16, y + 34, w - 32, problem == null ? Skin.MUTED : Skin.WARN, 4);
		ui.button("later", "Not now", x + 14, y + h - 32, 70, 19, Ui.Kind.GLASS, true, this::onClose);
		ui.button("go", "Restart now", x + w - 102, y + h - 32, 88, 19, Ui.Kind.PRIMARY, true, this::go);
	}

	@Override
	public boolean shouldCloseOnEsc() { return !going; }
}
