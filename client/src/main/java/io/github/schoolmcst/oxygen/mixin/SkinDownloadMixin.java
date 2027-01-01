package io.github.schoolmcst.oxygen.mixin;

import com.mojang.blaze3d.platform.NativeImage;
import io.github.schoolmcst.oxygen.Oxygen;
import io.github.schoolmcst.oxygen.cosmetics.Depth;
import io.github.schoolmcst.oxygen.cosmetics.Look;
import net.minecraft.client.renderer.texture.SkinTextureDownloader;
import net.minecraft.core.ClientAsset;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.concurrent.CompletableFuture;

/** Looks into every skin that the game gets, whether it says what its player wears. */
@Mixin(SkinTextureDownloader.class)
public abstract class SkinDownloadMixin {
	@Inject(method = "registerTextureInManager", at = @At("HEAD"))
	private void oxygen$look(ClientAsset.Texture what, NativeImage image, CallbackInfoReturnable<CompletableFuture<ClientAsset.Texture>> cir) {
		Oxygen.guard("Somebody's look", () -> Look.found(what.texturePath(), image));
		Oxygen.guard("Depth of a skin", () -> Depth.found(what.texturePath(), image));
	}
}
