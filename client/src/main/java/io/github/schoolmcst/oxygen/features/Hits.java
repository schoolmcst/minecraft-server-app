package io.github.schoolmcst.oxygen.features;

import io.github.schoolmcst.oxygen.Config;
import io.github.schoolmcst.oxygen.Oxygen;
import io.github.schoolmcst.oxygen.ui.Skin;
import net.minecraft.client.renderer.texture.OverlayTexture;

/**
 * The color that whoever has just been hit takes on for a moment. The game keeps it in a small picture that it makes once, when it starts. So
 * there is a second one of the same kind in your color, and {@code OverlayTextureMixin} hands it out instead.
 */
public final class Hits {
	private Hits() { }

	private static OverlayTexture mine;
	private static int painted;
	/** The color for the one that is being made right now, or 0. */
	private static int making;

	/** The upper byte is how much of the one who is hit can still be seen; the game's own is 0xB2FF0000. */
	private static int wanted() {
		int c = Skin.ACCENTS[Math.floorMod(Config.integer("f.hitcolor.color", 1), Skin.ACCENTS.length)];
		return (int) Math.round(255 * (1 - Config.num("f.hitcolor.much", 0.5))) << 24 | c & 0xFFFFFF;
	}

	static void tick() {
		if (!Features.HIT_COLOR.on()) {
			drop();
			return;
		}
		int want = wanted();
		if (mine != null && want == painted) return;
		drop();
		painted = want;
		Oxygen.guard("Hit color", () -> {
			making = want;
			try {
				mine = new OverlayTexture();
			} finally {
				making = 0;
			}
		});
	}

	private static void drop() {
		if (mine == null) return;
		OverlayTexture old = mine;
		mine = null;
		old.close();
	}

	public static int making() { return making; }

	/** The one that the game should use, or null for its own. */
	public static OverlayTexture mine() { return mine; }
}
