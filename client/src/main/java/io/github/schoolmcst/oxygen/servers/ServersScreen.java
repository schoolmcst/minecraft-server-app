package io.github.schoolmcst.oxygen.servers;

import io.github.schoolmcst.oxygen.menu.TitleMenu;
import io.github.schoolmcst.oxygen.ui.OxScreen;
import io.github.schoolmcst.oxygen.ui.Skin;
import io.github.schoolmcst.oxygen.ui.Ui;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.layouts.Layout;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.multiplayer.SafetyScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerList;
import net.minecraft.client.multiplayer.ServerStatusPinger;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.server.network.EventLoopGroupHolder;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;

/** Your own servers first, then the ones you saved, each with who is on and one button to join. */
public final class ServersScreen extends OxScreen {
	private static final class Row {
		final ServerData data;
		final LocalServers.Local local;
		volatile int state; // 0 not asked, 1 asking, 2 on, 3 off

		Row(ServerData data, LocalServers.Local local) {
			this.data = data;
			this.local = local;
		}
	}

	private final List<Row> rows = new ArrayList<>();
	private final ServerStatusPinger pinger = new ServerStatusPinger();
	private ServerList saved;
	private boolean adding;
	private EditBox name, address;
	private String note;

	private static WeakReference<Screen> full = new WeakReference<>(null);

	public ServersScreen(Screen back) { super("Servers", back); }

	/** This page in place of the game's own list, unless that one was asked for with "Full list". */
	public static Screen instead(Screen s) {
		if (s == null || s.getClass() != JoinMultiplayerScreen.class || !TitleMenu.enabled() || full.refersTo(s)) return s;
		return new ServersScreen(new TitleScreen());
	}

	private void openFull() {
		Screen s = new JoinMultiplayerScreen(this);
		full = new WeakReference<>(s);
		minecraft.gui.setScreen(s);
	}

	private void load() {
		rows.clear();
		for (LocalServers.Local l : LocalServers.list()) rows.add(new Row(new ServerData(l.name(), l.address(), ServerData.Type.OTHER), l));
		saved = new ServerList(minecraft);
		saved.load();
		for (int i = 0; i < saved.size(); i++) rows.add(new Row(saved.get(i), null));
		for (Row r : rows) ask(r);
	}

	private void ask(Row r) {
		r.state = 1;
		Thread t = new Thread(() -> {
			try {
				pinger.pingServer(r.data, () -> { }, () -> r.state = 2, EventLoopGroupHolder.remote(false));
				Thread.sleep(7000);
				if (r.state == 1) r.state = r.data.players != null ? 2 : 3;
			} catch (Exception e) {
				r.state = 3;
			}
		}, "OXYGEN server check");
		t.setDaemon(true);
		t.start();
	}

	@Override
	protected void init() {
		if (saved == null) load();
		String n = name == null ? "" : name.getValue(), a = address == null ? "" : address.getValue();
		int w = 236, x = (width - w) / 2 + 25, y = height / 2 - 29;
		name = box(x, y, w - 50, "Name", 60);
		address = box(x, y + 25, w - 50, "Address, like play.example.net", 128);
		name.setValue(n);
		address.setValue(a);
		addRenderableWidget(name);
		addRenderableWidget(address);
		shown();
	}

	private void shown() {
		name.setVisible(adding);
		address.setVisible(adding);
	}

	@Override
	public void tick() { pinger.tick(); }

	@Override
	public void removed() {
		pinger.removeAll();
		super.removed();
	}

	private void join(Row r) {
		if (!minecraft.allowsMultiplayer()) {
			note = "Multiplayer is turned off for this account.";
			return;
		}
		// The game shows its own online-play notice once; keep that.
		if (!minecraft.options.skipMultiplayerWarning) minecraft.gui.setScreen(new Notice(this, () -> LastPlayed.join(minecraft, this, r.data)));
		else LastPlayed.join(minecraft, this, r.data);
	}

	/** The game's notice, going on to the server you picked instead of to the game's own list. */
	private static final class Notice extends SafetyScreen {
		private final Runnable go;

		Notice(Screen back, Runnable go) {
			super(back);
			this.go = go;
		}

		@Override
		protected Layout addFooterButtons() {
			LinearLayout row = LinearLayout.horizontal().spacing(8);
			row.addChild(Button.builder(CommonComponents.GUI_PROCEED, b -> {
				if (stopShowing != null && stopShowing.selected()) {
					minecraft.options.skipMultiplayerWarning = true;
					minecraft.options.save();
				}
				go.run();
			}).build());
			row.addChild(Button.builder(CommonComponents.GUI_BACK, b -> onClose()).build());
			return row;
		}
	}

	@Override
	protected void paint(Ui ui) {
		int w = Math.min(420, width - 24), x = (width - w) / 2, top = Math.max(10, height / 2 - 140), h = height - top * 2;
		ui.pane(x, top, w, h, 13);
		header(ui, "Servers", null, x + 12, top + 12);
		int bx = x + w - 12;
		bx -= 78;
		ui.button("add", "Add server", bx, top + 12, 78, 18, Ui.Kind.PRIMARY, true, () -> {
			adding = true;
			shown();
			setFocused(name);
		});
		bx -= 56;
		ui.button("full", "Full list", bx, top + 12, 54, 18, Ui.Kind.GHOST, true, this::openFull);
		bx -= 56;
		ui.button("again", "Refresh", bx, top + 12, 54, 18, Ui.Kind.GHOST, true, this::load);

		int ly = top + 40, lh = h - 52;
		if (rows.isEmpty()) {
			ui.center(Skin.heavy("No servers yet"), width / 2, top + h / 2 - 8, Skin.TEXT);
			ui.center(Skin.small("Add one with its address, or start one in the Minecraft Server app."), width / 2, top + h / 2 + 6, Skin.MUTED);
		}
		int off = ui.startScroll("rows", x + 12, ly, w - 24, lh), y = ly - off, start = y;
		boolean mine = false, others = false;
		for (int i = 0; i < rows.size(); i++) {
			Row r = rows.get(i);
			if (r.local != null && !mine) {
				mine = true;
				ui.small("On this PC", x + 16, y + 3, Skin.MUTED);
				if (LocalServers.appInstalled()) ui.button("app", "Open server app", x + w - 119, y - 1, 100, 15, Ui.Kind.GHOST, true, () -> note = LocalServers.openApp() ? "Opening the server app. Press Start there, then Refresh here." : "The server app did not open.");
				y += 17;
			}
			if (r.local == null && !others) {
				others = true;
				ui.small(mine ? "Saved" : "Your servers", x + 16, y + 3, Skin.MUTED);
				y += 17;
			}
			row(ui, r, i, x + 12, y, w - 31);
			y += 37;
		}
		ui.endScroll("rows", x + 12, ly, w - 24, lh, y - start);
		if (note != null) {
			int nw = Math.min(w - 20, ui.width(Skin.body(note)) + 24);
			ui.round(width / 2 - nw / 2, top + h - 29, nw, 19, 9, 0xF5FFFFFF);
			ui.center(Skin.body(ui.trim(note, nw - 16)), width / 2, top + h - 23, Skin.INK);
		}
	}

	private void row(Ui ui, Row r, int i, int x, int y, int w) {
		boolean on = r.state == 2 || r.data.players != null, hot = ui.hover(x, y, w, 33);
		float t = ui.anim("srv" + i, hot, 16);
		ui.card("srv" + i, x, y, w, 33);
		ui.disc(x + 11, y + 13, 7, on ? Skin.MINT : r.state == 3 ? Skin.white(0.4f) : Skin.SUN);
		ui.heavy(ui.trim(r.data.name, w - 160), x + 27, y + 6, Skin.TEXT);
		String line;
		if (on) line = (r.data.players != null ? r.data.players.online() + " of " + r.data.players.max() + " playing" : "On") + (r.data.ping > 0 ? "  ·  " + r.data.ping + " ms" : "");
		else if (r.state == 3) line = r.local != null ? "Off. Start it in the server app." : "Can't be reached";
		else line = "Checking…";
		ui.small(ui.trimSmall(line, w - 160), x + 27, y + 18, Skin.MUTED);
		if (r.local == null) {
			if (hot || ui.focused("del" + i)) ui.button("del" + i, "Remove", x + w - 121, y + 8, 54, 18, Ui.Kind.DANGER, true, () -> {
				saved.remove(r.data);
				saved.save();
				rows.remove(r);
			});
		}
		ui.rowButton("join" + i, "Join", x + w - 63, y + 8, 54, 18, t, true, () -> join(r));
	}

	@Override
	public void extractRenderState(net.minecraft.client.gui.GuiGraphicsExtractor g) {
		if (!adding) {
			super.extractRenderState(g);
			return;
		}
		ui.begin(g);
		paint(ui);
		ui.block();
		g.nextStratum();
		int w = 236, h = 120, x = (width - w) / 2, y = height / 2 - 64;
		ui.dialog(x, y, w, h);
		ui.text(Skin.title("Add a server"), x + 17, y + 14, Skin.TEXT);
		ui.field(x + 14, y + 30, w - 28, 19, name.isFocused());
		ui.field(x + 14, y + 55, w - 28, 19, address.isFocused());
		boolean ok = ServerAddress.isValidAddress(address.getValue().trim());
		ui.button("cancel", "Cancel", x + 14, y + h - 33, 66, 19, Ui.Kind.GLASS, true, this::stopAdding);
		ui.button("save", "Add server", x + w - 98, y + h - 33, 84, 19, Ui.Kind.PRIMARY, ok, () -> {
			String a = address.getValue().trim(), n = name.getValue().isBlank() ? a : name.getValue().trim();
			saved.add(new ServerData(n, a, ServerData.Type.OTHER), false);
			saved.save();
			name.setValue("");
			address.setValue("");
			stopAdding();
			load();
		});
		name.extractRenderState(g);
		address.extractRenderState(g);
		ui.end(width, height);
	}

	private void stopAdding() {
		adding = false;
		setFocused(null);
		shown();
	}

	@Override
	public void onClose() {
		if (adding) stopAdding();
		else super.onClose();
	}
}
