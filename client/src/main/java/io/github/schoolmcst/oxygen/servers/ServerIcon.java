package io.github.schoolmcst.oxygen.servers;

import io.github.schoolmcst.oxygen.ui.Photo;
import io.github.schoolmcst.oxygen.ui.Sign;
import io.github.schoolmcst.oxygen.ui.Ui;
import net.minecraft.client.multiplayer.ServerData;

/** The picture of a server: its own, or a cube in one of a few colors as long as it has none. */
public final class ServerIcon {
	private ServerIcon() { }

	private static final int[] COLORS = {0xFF3FA9D8, 0xFFE8735A, 0xFF8A6CF0, 0xFF3DB98A, 0xFFD85A98, 0xFFD99A3A};

	public static void draw(Ui ui, ServerRows.Row r, float x, float y, float size) { draw(ui, r.data, r.local != null, x, y, size); }

	public static void draw(Ui ui, ServerData s, boolean home, float x, float y, float size) {
		byte[] png = s.getIconBytes();
		if (png != null) ui.picture(Photo.of(png), x, y, size, size * 0.24f, 0, 0, 64, 64, 64);
		else plain(ui, s.ip, home ? Sign.HOME : Sign.CUBE, x, y, size);
	}

	/** For what has no picture: a sign on a color that always stays the same for the same name. */
	public static void plain(Ui ui, String name, Sign sign, float x, float y, float size) {
		ui.slab(x, y, size, size, size * 0.24f, COLORS[Math.floorMod(name.hashCode(), COLORS.length)]);
		ui.sign(sign, x + size / 2, y + size / 2, size * 0.62f, 0xFFFFFFFF);
	}
}
