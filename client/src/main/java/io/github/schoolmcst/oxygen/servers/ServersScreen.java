package io.github.schoolmcst.oxygen.servers;

import io.github.schoolmcst.oxygen.menu.TitleMenu;
import io.github.schoolmcst.oxygen.ui.OxScreen;
import io.github.schoolmcst.oxygen.ui.Sign;
import io.github.schoolmcst.oxygen.ui.Skin;
import io.github.schoolmcst.oxygen.ui.Ui;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.layouts.Layout;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.multiplayer.SafetyScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.CommonComponents;

import java.lang.ref.WeakReference;
import java.util.List;

/** Your own servers first, then the ones you saved, each with who is on and one button to join. */
public final class ServersScreen extends OxScreen {
	private final ServerRows list = new ServerRows();
	private boolean loaded, adding;
	private EditBox name, address;
	private String note, copied;

	private static WeakReference<Screen> full = new WeakReference<>(null);

	public ServersScreen(Screen back) { super("Servers", back); }

	/** The same page with the form for a new server open. */
	public ServersScreen adding() {
		adding = true;
		return this;
	}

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
		loaded = true;
		list.load(200);
	}

	@Override
	protected void init() {
		if (!loaded) load();
		copied = Together.copied(minecraft);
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
	public void tick() { list.tick(); }

	@Override
	public void removed() {
		list.close();
		super.removed();
	}

	private void join(ServerRows.Row r) {
		if (!minecraft.allowsMultiplayer()) note = "Multiplayer is turned off for this account.";
		else join(minecraft, this, r.data);
	}

	/** Onto a server; {@code back} is where you are when it ends. */
	public static void join(Minecraft mc, Screen back, ServerData server) {
		if (!mc.allowsMultiplayer()) return;
		// The game shows its own online-play notice once; keep that.
		if (!mc.options.skipMultiplayerWarning) mc.gui.setScreen(new Notice(back, () -> LastPlayed.join(mc, back, server)));
		else LastPlayed.join(mc, back, server);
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
		int w = Math.min(430, width - 24), x = (width - w) / 2, top = Math.max(10, height / 2 - 140), h = height - top * 2;
		ui.page(x, top, w, h);
		header(ui, "Servers", null, x + 12, top + 11);
		int bx = x + w - 12;
		bx -= ui.button("add", Sign.PLUS, "Add server", bx - 86, top + 11, 86, 19, Ui.Kind.PRIMARY, true, () -> {
			adding = true;
			shown();
			setFocused(name);
		}) + 5;
		bx -= ui.button("full", "Full list", bx - 56, top + 11, 56, 19, Ui.Kind.GLASS, true, this::openFull) + 5;
		ui.button("again", Sign.REFRESH, null, bx - 19, top + 11, 19, 19, Ui.Kind.GLASS, true, this::load);
		if (ui.hover(bx - 19, top + 11, 19, 19)) ui.tip("Ask again who is on");

		int ly = top + 40, lh = h - 41;
		if (copied != null) { // a friend has sent the address of their world
			int cx = x + 12, cw = w - 24;
			ui.slab(cx, ly, cw, 30, 6, Skin.alpha(Skin.SUN, 0.10f));
			ui.lit(cx, ly, cw, 30, 6, 0, 1);
			ui.sign(Sign.LINK, cx + 15, ly + 15, 13, Skin.TEXT);
			ui.text(Skin.heavy("Join your friend's world"), cx + 29, ly + 6, Skin.TEXT);
			ui.small(ui.trimSmall("You copied " + copied, cw - 110), cx + 29, ly + 17, Skin.MUTED);
			ui.button("friend", "Join", cx + cw - 62, ly + 6, 56, 18, Ui.Kind.PRIMARY, true, () -> join(minecraft, this, new ServerData("A friend's world", copied, ServerData.Type.OTHER)));
			ly += 36;
			lh -= 36;
		}
		List<ServerRows.Row> rows = list.rows;
		if (rows.isEmpty()) {
			int mid = ly + lh / 2 - 20;
			ui.sign(Sign.RACK, width / 2f, mid - 28, 32, Skin.white(0.5f));
			ui.center(Skin.heavy("No servers yet"), width / 2, mid, Skin.TEXT);
			ui.center(Skin.small("Add one with its address, or start one in the Minecraft Server app."), width / 2, mid + 14, Skin.MUTED);
		}
		int off = ui.startScroll("rows", x + 12, ly, w - 24, lh), y = ly - off, start = y;
		boolean mine = false, others = false;
		for (int i = 0; i < rows.size(); i++) {
			ServerRows.Row r = rows.get(i);
			if (r.local != null && !mine) {
				mine = true;
				ui.small("On this PC", x + 14, y + 3, Skin.MUTED);
				if (LocalServers.appInstalled()) ui.button("app", "Open server app", x + w - 122, y - 1, 103, 15, Ui.Kind.GHOST, true, () -> note = LocalServers.openApp() ? "Opening the server app. Press Start there, then ask again here." : "The server app did not open.");
				y += 17;
			}
			if (r.local == null && !others) {
				others = true;
				ui.small(mine ? "Saved" : "Your servers", x + 14, y + 3, Skin.MUTED);
				y += 17;
			}
			row(ui, r, i, x + 12, y, w - 31);
			y += 38;
		}
		ui.endScroll("rows", x + 12, ly, w - 24, lh, y - start - 4, 10);
		if (note != null) {
			int nw = Math.min(w - 20, ui.width(Skin.body(note)) + 24);
			ui.slab(width / 2f - nw / 2f, top + h - 30, nw, 19, 0xF5151A30);
			ui.lit(width / 2f - nw / 2f, top + h - 30, nw, 19, 0.25f, 1f);
			ui.center(Skin.body(ui.trim(note, nw - 16)), width / 2, top + h - 24, Skin.TEXT);
		}
	}

	private void row(Ui ui, ServerRows.Row r, int i, int x, int y, int w) {
		boolean on = r.on(), hot = ui.hover(x, y, w, 34);
		float t = ui.anim("srv" + i, hot, 16);
		ui.card("srv" + i, x, y, w, 34);
		ServerIcon.draw(ui, r, x + 5, y + 5, 24);
		ui.heavy(ui.trimHeavy(r.data.name, w - 164), x + 37, y + 7, Skin.TEXT);
		String line;
		if (on) line = (r.data.players != null ? r.data.players.online() + " of " + r.data.players.max() + " playing" : "On") + (r.data.ping > 0 ? "  ·  " + r.data.ping + " ms" : "");
		else if (r.off()) line = r.local != null ? "Off. Start it in the server app." : "Can't be reached";
		else line = "Checking…";
		ui.slab(x + 37, y + 21, 4, 4, 2, on ? Skin.MINT : r.off() ? 0xFF8790AC : Skin.SUN);
		ui.small(ui.trimSmall(line, w - 170), x + 45, y + 19, Skin.MUTED);
		if (r.local == null && (hot || ui.focused("del" + i))) ui.button("del" + i, "Remove", x + w - 123, y + 8, 56, 18, Ui.Kind.DANGER, true, () -> list.remove(r));
		ui.rowButton("join" + i, "Join", x + w - 62, y + 8, 54, 18, t, true, () -> join(r));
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
		ui.text(Skin.title("Add a server"), x + 15, y + 14, Skin.TEXT);
		ui.field(name, x + 14, y + 30, w - 28, 19);
		ui.field(address, x + 14, y + 55, w - 28, 19);
		boolean ok = ServerAddress.isValidAddress(address.getValue().trim());
		ui.button("cancel", "Cancel", x + 14, y + h - 33, 66, 19, Ui.Kind.GLASS, true, this::stopAdding);
		ui.button("save", "Add server", x + w - 98, y + h - 33, 84, 19, Ui.Kind.PRIMARY, ok, () -> {
			String a = address.getValue().trim(), n = name.getValue().isBlank() ? a : name.getValue().trim();
			list.add(new ServerData(n, a, ServerData.Type.OTHER));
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
