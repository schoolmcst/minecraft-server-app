package io.github.schoolmcst.oxygen.ui;

import com.mojang.blaze3d.platform.NativeImage;
import io.github.schoolmcst.oxygen.Oxygen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.MipmapStrategy;
import net.minecraft.client.renderer.texture.TextureContents;
import net.minecraft.client.renderer.texture.TextureProvider2d;
import net.minecraft.client.resources.metadata.texture.TextureMetadataSection;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Util;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/** Small pictures that don't come with the game: of worlds and of servers. */
public final class Photo {
	private Photo() { }

	private static final Map<Integer, Identifier> KNOWN = new HashMap<>();

	private static final class Taken {
		Identifier id;
		long when = Long.MIN_VALUE, looked;
	}

	private static final Map<Path, Taken> FILES = new HashMap<>();

	public static Identifier of(byte[] png) {
		return KNOWN.computeIfAbsent(Arrays.hashCode(png), k -> {
			Identifier id = Oxygen.id("photo/" + Integer.toHexString(k));
			Minecraft.getInstance().getTextureManager().registerProvider(id, new Picture(png));
			return id;
		});
	}

	/** The picture in a file. Null while it is being read, and when there is none. */
	public static Identifier of(Path file) {
		Taken t = FILES.computeIfAbsent(file, f -> new Taken());
		long now = Util.getMillis();
		if (t.looked == 0 || now - t.looked > 5000) { // the game makes a new one now and then
			t.looked = now;
			long had = t.when;
			Util.ioPool().execute(() -> {
				try {
					long when = Files.exists(file) ? Files.getLastModifiedTime(file).toMillis() : Long.MIN_VALUE;
					if (when == had) return;
					byte[] png = when == Long.MIN_VALUE || Files.size(file) > 4_000_000 ? null : Files.readAllBytes(file);
					Minecraft.getInstance().execute(() -> {
						t.id = png == null ? null : of(png);
						t.when = when;
					});
				} catch (IOException e) {
					Oxygen.LOG.debug("No picture in {}", file, e);
				}
			});
		}
		return t.id;
	}

	private static final class Picture extends TextureProvider2d {
		private final byte[] png;

		Picture(byte[] png) { this.png = png; }

		@Override
		public TextureContents prepareState(ResourceManager files, Identifier id) {
			NativeImage img;
			try {
				img = NativeImage.read(png);
			} catch (Exception e) {
				Oxygen.LOG.debug("A picture can't be read", e);
				img = new NativeImage(1, 1, true);
			}
			return new TextureContents(img, new TextureMetadataSection(true, true, MipmapStrategy.AUTO, 0f));
		}
	}
}
