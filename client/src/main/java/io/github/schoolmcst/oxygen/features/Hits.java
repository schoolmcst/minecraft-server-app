package io.github.schoolmcst.oxygen.features;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import io.github.schoolmcst.oxygen.Config;
import io.github.schoolmcst.oxygen.Oxygen;
import io.github.schoolmcst.oxygen.ui.Skin;
import net.minecraft.client.Minecraft;

/** The color that whoever has just been hit takes on for a moment. The game keeps it in a small picture, which is painted anew when it changes. */
final class Hits {
	private Hits() { }

	/** What the game itself has there: three tenths of red. */
	private static final int USUAL = 0xB2FF0000;
	private static int painted = USUAL;

	/** The upper byte is how much of the one who is hit can still be seen. */
	static int wanted() {
		if (!Features.HIT_COLOR.on()) return USUAL;
		int c = Skin.ACCENTS[Math.floorMod(Config.integer("f.hitcolor.color", 1), Skin.ACCENTS.length)];
		return (int) Math.round(255 * (1 - Config.num("f.hitcolor.much", 0.5))) << 24 | c & 0xFFFFFF;
	}

	static void tick(Minecraft mc) {
		int want = wanted();
		if (want == painted) return;
		painted = want;
		Oxygen.guard("Hit color", () -> {
			try (NativeImage i = new NativeImage(16, 16, false)) {
				for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) i.setPixel(x, y, y < 8 ? want : (int) ((1 - x / 15f * 0.75f) * 255) << 24 | 0xFFFFFF); // the lower half is for creepers and TNT
				i.writeToGpuTexture(RenderSystem.getDevice().createCommandEncoder(), mc.gameRenderer.overlayTexture().getTextureView().texture());
			}
		});
	}
}
