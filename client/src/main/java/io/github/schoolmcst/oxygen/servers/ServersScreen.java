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
		int w = 230, x = (width - w) / 2 + 12, y = height / 2 - 34;
		name = box(x, y, w - 24, "Name", 60);
		address = box(x, y + 32, w - 24, "Address, like play.example.net", 128);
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
		ui.panel(x, top, w, h, Skin.GLASS, Skin.LINE);
		header(ui, "Servers", rows.isEmpty() ? "None yet" : null, x + 10, top + 10);
		int bx = x + w - 10;
		bx -= 82;
		ui.button("add", "Add server", bx, top + 10, 82, 18, Ui.Kind.PRIMARY, true, () -> {
			adding = true;
			shown();
			setFocused(name);
		});
		bx -= 62;
		ui.button("full", "Full list", bx, top + 10, 58, 18, Ui.Kind.GLASS, true, this::openFull);
		bx -= 62;
		ui.button("again", "Refresh", bx, top + 10, 58, 18, Ui.Kind.GLASS, true, this::load);

		int ly = top + 38, lh = h - 48;
		if (rows.isEmpty()) {
			ui.center(Skin.heavy("No servers yet"), width / 2, top + h / 2 - 8, Skin.TEXT);
			ui.center(Skin.body("Add one with its address, or start one in the Minecraft Server app."), width / 2, top + h / 2 + 6, Skin.MUTED);
		}
		int off = ui.startScroll("rows", x + 10, ly, w - 20, lh), y = ly - off, start = y;
		boolean mine = false, others = false;
		for (int i = 0; i < rows.size(); i++) {
			Row r = rows.get(i);
			if (r.local != null && !mine) {
				mine = true;
				ui.text("On this PC", x + 12, y + 3, Skin.MUTED);
				if (LocalServers.appInstalled()) ui.button("app", "Open server app", x + w - 116, y - 1, 98, 15, Ui.Kind.GHOST, true, () -> note = LocalServers.openApp() ? "Opening the server app. Press Start there, then Refresh here." : "The server app did not open.");
				y += 17;
			}
			if (r.local == null && !others) {
				others = true;
				ui.text(mine ? "Saved" : "Your servers", x + 12, y + 3, Skin.MUTED);
				y += 17;
			}
			row(ui, r, i, x + 10, y, w - 26);
			y += 35;
		}
		ui.endScroll("rows", x + 10, ly, w - 20, lh, y - start);
		if (note != null) {
			int nw = Math.min(w - 20, ui.width(Skin.body(note)) + 16);
			ui.panel(width / 2 - nw / 2, top + h - 26, nw, 17, 0xFF06111A, Skin.accent());
			ui.center(Skin.body(ui.trim(note, nw - 10)), width / 2, top + h - 21, Skin.TEXT);
		}
	}

	private void row(Ui ui, Row r, int i, int x, int y, int w) {
		boolean on = r.state == 2 || r.data.players != null, hot = ui.hover(x, y, w, 31);
		ui.panel(x, y, w, 31, hot ? Skin.GLASS_UP : Skin.WELL, Skin.LINE);
		ui.plate(x + 9, y + 12, 7, 7, on ? Skin.MINT : r.state == 3 ? 0xFF6B7E8A : Skin.SUN);
		ui.heavy(ui.trim(r.data.name, w - 170), x + 24, y + 7, Skin.TEXT);
		String line;
		if (on) line = (r.data.players != null ? r.data.players.online() + " of " + r.data.players.max() + " playing" : "On") + (r.data.ping > 0 ? "  ·  " + r.data.ping + " ms" : "");
		else if (r.state == 3) line = r.local != null ? "Off. Start it in the server app." : "Can't be reached";
		else line = "Checking…";
		ui.text(ui.trim(line, w - 170), x + 24, y + 18, Skin.MUTED);
		if (r.local == null) {
			boolean del = ui.hover(x + w - 116, y + 7, 46, 17);
			if (hot || del || ui.focused("del" + i)) ui.button("del" + i, "Remove", x + w - 120, y + 7, 52, 17, Ui.Kind.DANGER, true, () -> {
				saved.remove(r.data);
				saved.save();
				rows.remove(r);
			});
		}
		ui.button("join" + i, "Join", x + w - 62, y + 7, 54, 17, on || r.local == null ? Ui.Kind.PRIMARY : Ui.Kind.GLASS, true, () -> join(r));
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
		g.fill(0, 0, width, height, 0xA0050C13);
		int w = 230, h = 122, x = (width - w) / 2, y = height / 2 - 66;
		ui.panel(x, y, w, h, 0xFF0E1C28, Skin.LINE_UP);
		ui.heavy("Add a server", x + 12, y + 11, Skin.TEXT);
		ui.panel(x + 8, y + 26, w - 16, 19, Skin.WELL, name.isFocused() ? Skin.accent() : Skin.LINE);
		ui.panel(x + 8, y + 58, w - 16, 19, Skin.WELL, address.isFocused() ? Skin.accent() : Skin.LINE);
		boolean ok = ServerAddress.isValidAddress(address.getValue().trim());
		ui.button("cancel", "Cancel", x + 8, y + h - 27, 66, 18, Ui.Kind.GLASS, true, this::stopAdding);
		ui.button("save", "Add server", x + w - 92, y + h - 27, 84, 18, Ui.Kind.PRIMARY, ok, () -> {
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
