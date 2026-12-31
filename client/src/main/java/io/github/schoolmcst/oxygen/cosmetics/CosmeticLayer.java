package io.github.schoolmcst.oxygen.cosmetics;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import io.github.schoolmcst.oxygen.Oxygen;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;

import java.util.Map;

/** Draws the orbiting atoms, the halo, the wings, hats and pets, on you in a world and in the menus, and on others whose skin says so. */
public final class CosmeticLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
	private static final Identifier WHITE = Oxygen.id("textures/cosmetic/white.png");
	private static final int BRIGHT = 0xF000F0;

	/** How fast they beat, how far, and how far open they are in the middle of it. */
	private record Wings(float speed, float wide, float open) { }

	private static final Map<String, Wings> WINGS = Map.of("glasswings", new Wings(0.09f, 12, 28), "emberwings", new Wings(0.09f, 12, 28), "butterfly", new Wings(0.15f, 24, 38),
			"dragonwings", new Wings(0.06f, 14, 26), "angelwings", new Wings(0.055f, 10, 24), "icewings", new Wings(0.045f, 6, 26));

	public CosmeticLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) { super(parent); }

	@Override
	public void submit(PoseStack pose, SubmitNodeCollector out, int light, AvatarRenderState state, float yRot, float xRot) {
		Look look = state.getData(Look.KEY);
		if (look == null || state.isInvisible || state.isSpectator) return;
		float t = state.ageInTicks;
		Wear.Thing hat = Wear.find(Wear.HATS, look.hat()), pet = Wear.find(Wear.PETS, look.pet());
		if (hat != null) {
			pose.pushPose();
			getParentModel().getHead().translateAndRotate(pose);
			if (!state.headEquipment.isEmpty()) pose.scale(1.14f, 1.14f, 1.14f); // over a helmet
			Wear.draw(pose, out, hat, t, light);
			pose.popPose();
		}
		if (pet != null) { // next to your shoulder, a little behind you
			pose.pushPose();
			pose.translate(-0.70 + 0.03 * Math.sin(t * 0.05), -0.42 + 0.05 * Math.sin(t * 0.11), 0.10 + 0.03 * Math.cos(t * 0.05));
			pose.rotate(Axis.YP.rotationDegrees(8 * (float) Math.sin(t * 0.04f)));
			Wear.draw(pose, out, pet, t, light);
			pose.popPose();
		}
		String what = look.extra();
		if (what.isEmpty()) return;
		pose.pushPose();
		switch (what) {
			case "orbit" -> {
				for (int i = 0; i < 2; i++) {
					pose.pushPose();
					double a = t * 0.11 + i * Math.PI;
					pose.translate(Math.cos(a) * 0.62, -0.22 + Math.sin(a * 0.5 + i) * 0.12, Math.sin(a) * 0.62);
					pose.rotate(Axis.YP.rotationDegrees(t * 4));
					box(pose, out, 0.085f, 0.085f, 0.085f, 0xFFFF6257, BRIGHT);
					pose.popPose();
				}
			}
			case "halo" -> {
				getParentModel().getHead().translateAndRotate(pose);
				pose.translate(0, -0.74 + Math.sin(t * 0.08) * 0.015, 0);
				for (int i = 0; i < 16; i++) {
					pose.pushPose();
					pose.rotate(Axis.YP.rotationDegrees(i * 22.5f));
					pose.translate(0, 0, 0.27);
					box(pose, out, 0.056f, 0.02f, 0.025f, i % 2 == 0 ? 0xFFFFD98A : 0xFFFFCB59, BRIGHT);
					pose.popPose();
				}
			}
			default -> {
				Wings w = WINGS.get(what);
				if (w == null) break;
				getParentModel().body.translateAndRotate(pose);
				Identifier tex = Oxygen.id("textures/cosmetic/" + what + ".png");
				float flap = (float) Math.sin(t * (state.isFallFlying ? 0.5f : w.speed)) * w.wide, open = w.open + flap + Math.min(26f, state.walkAnimationSpeed * 18f);
				for (int side = -1; side <= 1; side += 2) {
					pose.pushPose();
					pose.translate(side * 0.05, 0.02, state.chestEquipment.isEmpty() ? 0.14 : 0.2);
					pose.rotate(Axis.YP.rotationDegrees(side * -open));
					wing(pose, out, tex, side, light);
					pose.popPose();
				}
			}
		}
		pose.popPose();
	}

	private static void wing(PoseStack pose, SubmitNodeCollector out, Identifier tex, int side, int light) {
		float w = 0.95f * side, y0 = -0.42f, y1 = 0.93f;
		int soft = Math.max(light, 0x900090);
		out.submitCustomGeometry(pose, RenderTypes.entityTranslucent(tex), (p, v) -> {
			corner(p, v, 0, y0, 0, 0, 0, 0xFFFFFFFF, soft, 0, 0, 1);
			corner(p, v, 0, y1, 0, 0, 1, 0xFFFFFFFF, soft, 0, 0, 1);
			corner(p, v, w, y1, 0, 1, 1, 0xFFFFFFFF, soft, 0, 0, 1);
			corner(p, v, w, y0, 0, 1, 0, 0xFFFFFFFF, soft, 0, 0, 1);
		});
	}

	private static void corner(PoseStack.Pose p, VertexConsumer v, float x, float y, float z, float u, float w, int color, int light, float nx, float ny, float nz) {
		v.addVertex(p, x, y, z).setColor(color).setUv(u, w).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, nx, ny, nz);
	}

	/** A box around the current point; the sizes are measured from the middle. */
	private static void box(PoseStack pose, SubmitNodeCollector out, float a, float b, float c, int color, int light) {
		out.submitCustomGeometry(pose, RenderTypes.entityCutout(WHITE), (p, v) -> {
			face(p, v, new float[]{-a, -b, -c, -a, b, -c, a, b, -c, a, -b, -c}, color, light, 0, 0, -1);
			face(p, v, new float[]{a, -b, c, a, b, c, -a, b, c, -a, -b, c}, color, light, 0, 0, 1);
			face(p, v, new float[]{-a, -b, c, -a, b, c, -a, b, -c, -a, -b, -c}, color, light, -1, 0, 0);
			face(p, v, new float[]{a, -b, -c, a, b, -c, a, b, c, a, -b, c}, color, light, 1, 0, 0);
			face(p, v, new float[]{-a, -b, c, -a, -b, -c, a, -b, -c, a, -b, c}, color, light, 0, -1, 0);
			face(p, v, new float[]{-a, b, -c, -a, b, c, a, b, c, a, b, -c}, color, light, 0, 1, 0);
		});
	}

	private static void face(PoseStack.Pose p, VertexConsumer v, float[] q, int color, int light, float nx, float ny, float nz) {
		for (int i = 0; i < 4; i++) corner(p, v, q[i * 3], q[i * 3 + 1], q[i * 3 + 2], i > 1 ? 1 : 0, i == 1 || i == 2 ? 1 : 0, color, light, nx, ny, nz);
	}
}
