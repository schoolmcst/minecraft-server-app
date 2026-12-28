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
		int w = Math.min(300, width - 24), h = 124, x = (width - w) / 2, y = (height - h) / 2;
		ui.panel(x, y, w, h, Skin.GLASS, Skin.LINE);
		ui.fill(x + 1, y, w - 2, 2, pack == null ? Skin.SKY : Skin.SUN);
		ui.heavy(ui.trim(pack == null ? "Back to your normal game?" : pack.name + " is ready", w - 24), x + 12, y + 14, Skin.TEXT);
		if (going) {
			spin += 0.04f;
			ui.wrap("Starting the game again. This window closes when the new one opens.", x + 12, y + 30, w - 24, Skin.MUTED, 3);
			int bw = w - 24;
			float p = (float) (0.5 + 0.5 * Math.sin(spin));
			ui.fill(x + 12, y + 74, bw, 3, 0x46D4E9F4);
			ui.fill(x + 12 + Math.round((bw - 50) * p), y + 74, 50, 3, Skin.accent());
			return;
		}
		String text = pack == null ? "The game restarts without this world's mods. It takes about as long as starting it normally."
				: "Mods can only load while the game starts, so OXYGEN restarts once and then opens your world.";
		ui.wrap(problem == null ? text : "That didn't work: " + problem, x + 12, y + 30, w - 24, problem == null ? Skin.MUTED : 0xFFFFB4AD, 5);
		ui.button("later", "Not now", x + 12, y + h - 28, 70, 18, Ui.Kind.GLASS, true, this::onClose);
		ui.button("go", "Restart now", x + w - 100, y + h - 28, 88, 18, Ui.Kind.PRIMARY, true, this::go);
	}

	@Override
	public boolean shouldCloseOnEsc() { return !going; }
}
