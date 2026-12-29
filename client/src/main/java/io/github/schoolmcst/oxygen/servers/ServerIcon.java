package io.github.schoolmcst.oxygen.servers;

import com.mojang.blaze3d.platform.NativeImage;
import io.github.schoolmcst.oxygen.Oxygen;
import io.github.schoolmcst.oxygen.ui.Sign;
import io.github.schoolmcst.oxygen.ui.Ui;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.MipmapStrategy;
import net.minecraft.client.renderer.texture.TextureContents;
import net.minecraft.client.renderer.texture.TextureProvider2d;
import net.minecraft.client.resources.metadata.texture.TextureMetadataSection;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/** The picture of a server: its own, or a cube in one of a few colors as long as it has none. */
public final class ServerIcon {
	private ServerIcon() { }

	private static final int[] COLORS = {0xFF3FA9D8, 0xFFE8735A, 0xFF8A6CF0, 0xFF3DB98A, 0xFFD85A98, 0xFFD99A3A};
	private static final Map<Integer, Identifier> KNOWN = new HashMap<>();

	private static Identifier picture(byte[] png) {
		return KNOWN.computeIfAbsent(Arrays.hashCode(png), k -> {
			Identifier id = Oxygen.id("server_icon/" + Integer.toHexString(k));
			Minecraft.getInstance().getTextureManager().registerProvider(id, new Picture(png));
			return id;
		});
	}

	public static void draw(Ui ui, ServerRows.Row r, float x, float y, float size) {
		byte[] png = r.data.getIconBytes();
		if (png != null) {
			ui.g.pose().pushMatrix();
			ui.g.pose().translate(x, y);
			ui.g.pose().scale(size / 16, size / 16);
			ui.image(picture(png), 0, 0, 16, 16, 0xFFFFFFFF);
			ui.g.pose().popMatrix();
			return;
		}
		int c = COLORS[Math.floorMod(r.data.ip.hashCode(), COLORS.length)];
		ui.slab(x, y, size, size, c);
		ui.sign(r.local != null ? Sign.HOME : Sign.CUBE, x + size / 2, y + size / 2, size * 0.68f, 0xFFFFFFFF);
	}

	/** Reads the picture out of what the server sent. */
	private static final class Picture extends TextureProvider2d {
		private final byte[] png;

		Picture(byte[] png) { this.png = png; }

		@Override
		public TextureContents prepareState(ResourceManager files, Identifier id) {
			NativeImage img;
			try {
				img = NativeImage.read(png);
			} catch (Exception e) {
				Oxygen.LOG.debug("The picture of a server can't be read", e);
				img = new NativeImage(1, 1, true);
			}
			return new TextureContents(img, new TextureMetadataSection(true, true, MipmapStrategy.AUTO, 0f));
		}
	}
}
