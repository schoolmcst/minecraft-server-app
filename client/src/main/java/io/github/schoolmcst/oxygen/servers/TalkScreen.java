package io.github.schoolmcst.oxygen.servers;

import io.github.schoolmcst.oxygen.Config;
import io.github.schoolmcst.oxygen.Oxygen;
import io.github.schoolmcst.oxygen.ui.OxScreen;
import io.github.schoolmcst.oxygen.ui.Sign;
import io.github.schoolmcst.oxygen.ui.Skin;
import io.github.schoolmcst.oxygen.ui.Ui;
import io.github.schoolmcst.oxygen.worlds.Modrinth;
import io.github.schoolmcst.oxygen.worlds.Relaunch;
import io.github.schoolmcst.oxygen.worlds.WorldPacks;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ServerData;

import java.io.IOException;

/** Gets the mod for voice chat, starts the game once more, because mods only load then, and comes right back to the server. */
public final class TalkScreen extends OxScreen {
	private final ServerData server = Talk.missing(Oxygen.mc());
	private volatile String problem;
	private volatile int step; // 0 asks, 1 gets it, 2 starts again
	private volatile long got, size;

	public TalkScreen(Screen back) { super("Voice chat", back); }

	private void go() {
		step = 1;
		problem = null;
		got = 0;
		Thread t = new Thread(() -> {
			try {
				Modrinth.File f = Modrinth.fitting(Talk.PROJECT, WorldPacks.gameVersion(), "fabric", Talk.fits());
				if (f == null) throw new IOException("Voice chat isn't out for Minecraft " + WorldPacks.gameVersion() + " yet.");
				size = f.size();
				Modrinth.download(f, Talk.folder(), n -> got += n);
				step = 2;
				Relaunch.andClose(minecraft, null, server.ip);
			} catch (Exception e) {
				Oxygen.LOG.warn("Voice chat could not be set up", e);
				problem = e.getMessage() == null ? e.toString() : e.getMessage();
				step = 0;
			}
		}, "OXYGEN voice chat");
		t.setDaemon(true);
		t.start();
	}

	@Override
	protected void paint(Ui ui) {
		if (server == null) {
			onClose();
			return;
		}
		int w = Math.min(310, width - 24), h = 138, x = (width - w) / 2, y = (height - h) / 2;
		ui.page(x, y, w, h);
		ui.sign(Sign.MIC, x + 23, y + 20, 15, Skin.SUN);
		ui.text(Skin.title("Voice chat"), x + 36, y + 15, Skin.TEXT);
		ui.right(Skin.heavy(ui.trimHeavy(server.name, w - 64 - ui.width(Skin.title("Voice chat")))), x + w - 16, y + 15, Skin.MUTED);
		if (step > 0) {
			ui.wrap(step == 1 ? "Getting it…" : "Starting the game again. This window closes when the new one opens.", x + 16, y + 40, w - 32, Skin.TEXT, 3);
			int bw = w - 32;
			ui.bar(x + 16, y + h - 26, bw, 7, step == 1 && size > 0 ? Math.min(1, got / (float) size) : 0);
			if (step == 2) ui.lit(x + 16 + (bw - 50) * (float) (0.5 + 0.5 * Math.sin(System.nanoTime() / 4e8)), y + h - 26, 50, 7, 3.5f, 1f, 0f);
			return;
		}
		ui.wrap(problem != null ? "That didn't work: " + problem : "Talk with the players near you. OXYGEN gets the free mod Simple Voice Chat, starts once more and comes right back here.",
				x + 16, y + 38, w - 32, problem != null ? Skin.WARN : Skin.TEXT, 4);
		boolean offer = Config.bool("voice.offer", true);
		ui.toggle("offer", offer, x + 16, y + h - 56);
		ui.small("Tell me when a server has it", x + 42, y + h - 53, Skin.MUTED);
		ui.zone("offerz", x + 12, y + h - 59, 170, 18, () -> Config.set("voice.offer", !offer));
		ui.button("later", "Not now", x + 14, y + h - 32, 70, 19, Ui.Kind.GLASS, true, this::onClose);
		ui.button("get", problem != null ? "Try again" : "Get voice chat", x + w - 116, y + h - 32, 102, 19, Ui.Kind.PRIMARY, true, this::go);
	}

	@Override
	public boolean shouldCloseOnEsc() { return step == 0; }
}
