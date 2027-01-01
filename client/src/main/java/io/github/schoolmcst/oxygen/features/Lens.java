package io.github.schoolmcst.oxygen.features;

import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import io.github.schoolmcst.oxygen.Config;
import io.github.schoolmcst.oxygen.Oxygen;
import io.github.schoolmcst.oxygen.mixin.PostChainAccessor;
import io.github.schoolmcst.oxygen.mixin.PostPassAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelTargetBundle;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.PostPass;
import net.minecraft.resources.Identifier;
import org.lwjgl.system.MemoryStack;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * What happens to the finished picture of the world, before the things on the screen are drawn over it: motion blur, and colors. Both are post effects like
 * the game's own for the eyes of a creeper, so they also work on top of shader packs. The numbers in them are ours to change at any moment.
 */
public final class Lens {
	private Lens() { }

	private static final Identifier MOTION = Oxygen.id("motion"), COLORS = Oxygen.id("colors");

	/** A look, as numbers: 1 is how the game is for the first three, 0 for the others. {@code dark} and {@code bright} are what such places lean to. */
	public record Mix(String name, float light, float contrast, float colors, float warm, float faded, float edges, float grain, int dark, float darkMuch, int bright, float brightMuch) { }

	public static final List<Mix> LOOKS = List.of(
			new Mix("None", 1, 1, 1, 0, 0, 0, 0, 0, 0, 0, 0),
			new Mix("Vivid", 1.04f, 1.35f, 1.5f, 0.06f, 0, 0.1f, 0, 0, 0, 0, 0),
			new Mix("Golden", 1.06f, 1.2f, 1.2f, 0.75f, 0.1f, 0.25f, 0, 0x4A2A5A, 0.25f, 0xFFE0A0, 0.5f),
			new Mix("Frost", 1.05f, 1.2f, 0.9f, -0.75f, 0.1f, 0.15f, 0, 0x12305E, 0.35f, 0xDCEEFF, 0.5f),
			new Mix("Film", 1.04f, 1.3f, 0.88f, 0.12f, 0.75f, 0.35f, 0.35f, 0x123C48, 0.5f, 0xFFDCB4, 0.55f),
			new Mix("Dream", 1.2f, 0.92f, 1.15f, 0.1f, 0.6f, 0, 0, 0x5A3C96, 0.45f, 0xFFD2F0, 0.6f),
			new Mix("Neon", 1.02f, 1.55f, 1.75f, -0.1f, 0, 0.45f, 0, 0x2E1078, 0.6f, 0xD8F4FF, 0.3f),
			new Mix("Moonlight", 0.9f, 1.25f, 0.62f, -0.6f, 0.15f, 0.5f, 0, 0x081A4C, 0.65f, 0xC6DAFF, 0.5f),
			new Mix("Noir", 1.02f, 1.75f, 0, 0, 0.1f, 0.6f, 0.3f, 0, 0, 0, 0),
			new Mix("Old film", 1.05f, 1.3f, 0.12f, 0.95f, 0.6f, 0.75f, 0.9f, 0x3A2412, 0.5f, 0xFFE6BE, 0.6f));

	static List<String> names() { return LOOKS.stream().map(Mix::name).toList(); }

	/** The game keeps a list of the effects that are asked for. What doesn't work it leaves out by itself. */
	static void tick(Minecraft mc) {
		ask(mc, MOTION, Features.MOTION.on());
		ask(mc, COLORS, Features.COLORS.on());
	}

	private static void ask(Minecraft mc, Identifier effect, boolean on) {
		List<Identifier> all = mc.gameRenderer.getRequestedPostEffects();
		if (on && !all.contains(effect)) all.add(effect);
		if (!on) all.remove(effect);
	}

	private static long last;

	/** Right before the effects are drawn. */
	public static void set(Minecraft mc) {
		long t = System.nanoTime();
		double past = Math.clamp((t - last) / 1e9, 0.0005, 0.1);
		last = t;
		// Measured in time and not in pictures: with 300 FPS the trail is as long as with 60.
		if (Features.MOTION.on()) put(mc, MOTION, "Motion", 16, b -> b.putVec4((float) Math.pow(0.34 + 0.056 * Config.num("f.motion.much", 5), past * 60), 0, 0, 0));
		if (Features.COLORS.on()) put(mc, COLORS, "Colors", 64, b -> {
			Mix m = LOOKS.get(Math.floorMod(Config.integer("f.colors.look", 1), LOOKS.size()));
			float p = (float) Config.num("f.colors.much", 1);
			b.putVec4(of(1, m.light, p) * (float) Config.num("f.colors.light", 1), of(1, m.contrast, p) * (float) Config.num("f.colors.contrast", 1),
					of(1, m.colors, p) * (float) Config.num("f.colors.colors", 1), m.warm * p + (float) Config.num("f.colors.warm", 0));
			b.putVec4(m.faded * p, Math.min(1, m.edges * p + (float) Config.num("f.colors.edges", 0)), m.grain * p, 0);
			tint(b, m.dark, m.darkMuch * p);
			tint(b, m.bright, m.brightMuch * p);
		});
	}

	private static float of(float plain, float look, float much) { return plain + (look - plain) * much; }

	private static void tint(Std140Builder b, int c, float much) { b.putVec4((c >> 16 & 255) / 255f, (c >> 8 & 255) / 255f, (c & 255) / 255f, much); }

	private static void put(Minecraft mc, Identifier effect, String block, int size, Consumer<Std140Builder> numbers) {
		PostChain chain = mc.getShaderManager().getPostChain(effect, LevelTargetBundle.MAIN_TARGETS);
		if (chain == null) return;
		for (PostPass pass : ((PostChainAccessor) chain).oxygen$passes()) {
			Map<String, GpuBuffer> all = ((PostPassAccessor) pass).oxygen$uniforms();
			GpuBuffer b = all.get(block);
			if (b == null) continue;
			if ((b.usage() & GpuBuffer.USAGE_COPY_DST) == 0) { // the game fills its own once and for all; this one can be written again
				GpuBuffer mine = RenderSystem.getDevice().createBuffer(() -> "OXYGEN " + block, GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, (long) size);
				all.put(block, mine);
				b.close();
				b = mine;
			}
			try (MemoryStack stack = MemoryStack.stackPush()) {
				Std140Builder w = Std140Builder.onStack(stack, size);
				numbers.accept(w);
				RenderSystem.getDevice().createCommandEncoder().writeToBuffer(b.slice(), w.get());
			}
		}
	}

	/** For the tests: whether the game draws both of them right now. */
	public static boolean works(Minecraft mc) { return mc.gameRenderer.getAppliedPostEffects().containsAll(Arrays.asList(MOTION, COLORS)); }
}
