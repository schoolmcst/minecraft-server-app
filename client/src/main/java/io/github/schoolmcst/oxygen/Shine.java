package io.github.schoolmcst.oxygen;

import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

/**
 * For what shines a little and can be seen through: auras, and the fill of the block outline. The game has a way of its own for that, but shader
 * packs take it for the eyes of spiders and make it blindingly white. So while a pack is on, such things are lit like everything else.
 */
public final class Shine {
	private Shine() { }

	/** Iris is optional, so it is asked without linking to it. */
	private static final MethodHandle IRIS = find();
	private static int pretend = -1;

	private static MethodHandle find() {
		try {
			Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
			Object it = api.getMethod("getInstance").invoke(null);
			return MethodHandles.publicLookup().findVirtual(api, "isShaderPackInUse", MethodType.methodType(boolean.class)).bindTo(it);
		} catch (ReflectiveOperationException | LinkageError e) {
			return null;
		}
	}

	/** Whether a shader pack is on right now. */
	public static boolean shaders() {
		try {
			return IRIS != null && (boolean) IRIS.invoke();
		} catch (Throwable t) {
			return false;
		}
	}

	/** For comparing in the picture tests: 0 is the game's own way, 1 like everything else, 2 plain color, -1 again what is best. */
	public static void pretend(int kind) { pretend = kind; }

	public static RenderType of(Identifier picture) {
		return switch (pretend >= 0 ? pretend : shaders() ? 1 : 0) {
			case 1 -> RenderTypes.entityTranslucent(picture);
			case 2 -> RenderTypes.debugQuads();
			default -> RenderTypes.entityTranslucentEmissive(picture);
		};
	}
}
