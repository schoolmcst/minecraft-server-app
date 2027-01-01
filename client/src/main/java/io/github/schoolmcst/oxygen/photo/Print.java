package io.github.schoolmcst.oxygen.photo;

import com.mojang.blaze3d.platform.NativeImage;
import io.github.schoolmcst.oxygen.Oxygen;
import io.github.schoolmcst.oxygen.ui.Ui;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.MipmapStrategy;
import net.minecraft.client.renderer.texture.TextureContents;
import net.minecraft.client.renderer.texture.TextureProvider2d;
import net.minecraft.client.resources.metadata.texture.TextureMetadataSection;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;

import java.awt.image.BufferedImage;

/** A picture that was just made, so that the game can show it. */
final class Print {
	private static int count;

	final int wide, high;
	private final Identifier id = Oxygen.id("photo/print" + count++);

	Print(BufferedImage i) {
		wide = i.getWidth();
		high = i.getHeight();
		int[] p = i.getRGB(0, 0, wide, high, null, 0, wide);
		Minecraft.getInstance().getTextureManager().registerProvider(id, new TextureProvider2d() {
			@Override
			public TextureContents prepareState(ResourceManager files, Identifier name) {
				NativeImage n = new NativeImage(wide, high, false);
				for (int y = 0; y < high; y++) for (int x = 0; x < wide; x++) n.setPixel(x, y, p[y * wide + x]);
				return new TextureContents(n, new TextureMetadataSection(true, true, MipmapStrategy.AUTO, 0f));
			}
		});
	}

	void draw(Ui ui, int x, int y, int w, int h) { ui.image(id, x, y, w, h, 0, 0, wide, high, wide, high, 0xFFFFFFFF); }

	/** One of {@code n} pictures that are next to each other. */
	void draw(Ui ui, int x, int y, int w, int h, int i, int n) { ui.image(id, x, y, w, h, i * (wide / (float) n), 0, wide / n, high, wide, high, 0xFFFFFFFF); }

	void drop() { Minecraft.getInstance().getTextureManager().release(id); }
}
