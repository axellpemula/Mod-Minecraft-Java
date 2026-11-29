package com.axell.hardcoretools.client.render;

import com.axell.hardcoretools.HardcoreToolsMod;
import com.axell.hardcoretools.client.WheelClientController;

import net.minecraft.client.model.Dilation;
import net.minecraft.client.model.ModelData;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.model.ModelPartBuilder;
import net.minecraft.client.model.ModelPartData;
import net.minecraft.client.model.ModelTransform;
import net.minecraft.client.model.TexturedModelData;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.feature.FeatureRendererContext;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;

/**
 * Authentic 3D Overhead Dharma Wheel Renderer faithfully implementing
 * {@code xvoid_wheel.render_controllers.json} + {@code wheel_of_adaptation.geo.json} +
 * {@code wheel_of_adaptation_glow.geo.json}:
 * <ul>
 *   <li>Base / Emissive Wheel ({@code xvoid_wheel_lit}): switches from {@code wheel_of_adaptation.png}
 *       to {@code wheel_of_adaptation_lit_0..7.png} at fullbright when {@code v.glow > 0.05}.</li>
 *   <li>Additive Glow Shell ({@code xvoid_wheel_glow} / {@code entity_beam_additive}): uses
 *       {@link RenderLayers#eyes(Identifier)} (true {@code ONE, ONE} additive blending) across all 8
 *       {@code wheel_of_adaptation_glow_0..7.png} frames plus an outer golden corona shell at peak glow!</li>
 * </ul>
 */
public class WheelOfAdaptationFeatureRenderer extends FeatureRenderer<PlayerEntityRenderState, PlayerEntityModel> {
	private static final Identifier WHEEL_BASE_TEX =
			Identifier.of(HardcoreToolsMod.MOD_ID, "textures/entity/wheel_of_adaptation.png");

	private static final Identifier[] WHEEL_LIT_TEX = new Identifier[8];
	private static final Identifier[] WHEEL_GLOW_TEX = new Identifier[8];

	static {
		for (int i = 0; i < 8; i++) {
			WHEEL_LIT_TEX[i] = Identifier.of(
					HardcoreToolsMod.MOD_ID,
					"textures/entity/wheel_of_adaptation_lit_" + i + ".png"
			);
			WHEEL_GLOW_TEX[i] = Identifier.of(
					HardcoreToolsMod.MOD_ID,
					"textures/entity/wheel_of_adaptation_glow_" + i + ".png"
			);
		}
	}

	private final ModelPart baseWheelModel;
	private final ModelPart innerGlowModel;
	private final ModelPart outerCoronaModel;

	public WheelOfAdaptationFeatureRenderer(FeatureRendererContext<PlayerEntityRenderState, PlayerEntityModel> context) {
		super(context);
		this.baseWheelModel = createWheelModel(0.0F);
		this.innerGlowModel = createWheelModel(0.16F);
		this.outerCoronaModel = createWheelModel(0.36F);
	}

	@Override
	public void render(
			MatrixStack matrices,
			OrderedRenderCommandQueue queue,
			int light,
			PlayerEntityRenderState state,
			float limbAngle,
			float limbDistance
	) {
		if (state.spectator || state.invisible) {
			return;
		}
		WheelClientController.ComputedPose pose = WheelClientController.computePose(state.id);
		if (!pose.visible()) {
			return;
		}

		matrices.push();
		// Track head base transform (sneak, swim, elytra, inventory doll), floating ~0.825 blocks above eyes
		this.getContextModel().head.applyTransform(matrices);

		float floatY = (-15.0F - pose.liftPx()) / 16.0F;
		matrices.translate(0.0F, floatY, 0.0F);

		if (pose.pitchDeg() != 0.0F) {
			matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(pose.pitchDeg()));
		}
		if (pose.rollDeg() != 0.0F) {
			matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(pose.rollDeg()));
		}
		if (pose.yawDeg() != 0.0F) {
			matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(pose.yawDeg()));
		}
		if (pose.scaleBoost() != 1.0F) {
			float s = pose.scaleBoost();
			matrices.scale(s, s, s);
		}

		float glow = pose.glowIntensity();
		int stage = MathHelper.clamp((int) Math.floor(glow * 8.0F), 0, 7);

		// 1. xvoid_wheel_lit: unlit wheel_of_adaptation.png at rest; progressive fullbright lit_0..lit_7 when glowing!
		if (glow > 0.05F) {
			int emissiveLight = blendToFullbright(light, MathHelper.clamp(0.45F + glow * 0.75F, 0.0F, 1.0F));
			queue.submitModelPart(
					this.baseWheelModel,
					matrices,
					RenderLayers.entityCutoutNoCull(WHEEL_LIT_TEX[stage]),
					emissiveLight,
					OverlayTexture.DEFAULT_UV,
					null
			);
		} else {
			queue.submitModelPart(
					this.baseWheelModel,
					matrices,
					RenderLayers.entityCutoutNoCull(WHEEL_BASE_TEX),
					light,
					OverlayTexture.DEFAULT_UV,
					null
			);
		}

		// 2. xvoid_wheel_glow: true ADDITIVE (ONE, ONE) golden halo via RenderLayers.eyes(glow_1..7)!
		if (glow > 0.08F) {
			int glowStage = Math.max(1, stage);
			queue.submitModelPart(
					this.innerGlowModel,
					matrices,
					RenderLayers.eyes(WHEEL_GLOW_TEX[glowStage]),
					LightmapTextureManager.MAX_LIGHT_COORDINATE,
					OverlayTexture.DEFAULT_UV,
					null
			);

			// 3. Outer golden corona bloom during strong spins, full adaptation lock-in, and nullify flashes
			if (glow >= 0.42F) {
				int outerStage = MathHelper.clamp(glowStage - 2, 1, 7);
				queue.submitModelPart(
						this.outerCoronaModel,
						matrices,
						RenderLayers.eyes(WHEEL_GLOW_TEX[outerStage]),
						LightmapTextureManager.MAX_LIGHT_COORDINATE,
						OverlayTexture.DEFAULT_UV,
						null
				);
			}
		}

		matrices.pop();
	}

	private static int blendToFullbright(int worldLight, float t) {
		if (t <= 0.01F) return worldLight;
		if (t >= 0.99F) return LightmapTextureManager.MAX_LIGHT_COORDINATE;
		int block = LightmapTextureManager.getBlockLightCoordinates(worldLight);
		int sky = LightmapTextureManager.getSkyLightCoordinates(worldLight);
		int blendedBlock = Math.round(MathHelper.lerp(t, block, 15.0F));
		int blendedSky = Math.round(MathHelper.lerp(t, sky, 15.0F));
		return LightmapTextureManager.pack(blendedBlock, blendedSky);
	}

	private static ModelPart createWheelModel(float extraInflate) {
		ModelData modelData = new ModelData();
		ModelPartData root = modelData.getRoot();

		Dilation d0 = new Dilation(extraInflate);
		Dilation d1 = new Dilation(extraInflate + 0.01F);
		Dilation d2 = new Dilation(extraInflate + 0.02F);

		// 1. Central Hub + unrotated 0-deg spoke
		ModelPartData hub = root.addChild(
				"hub",
				ModelPartBuilder.create()
						.uv(12, 8).cuboid(-2.0F, -2.0F, -1.0F, 4.0F, 4.0F, 2.0F, d0)
						.uv(0, 2).cuboid(-2.0F, -1.0F, -2.0F, 4.0F, 2.0F, 4.0F, d1)
						.uv(0, 8).cuboid(-1.0F, -2.0F, -2.0F, 2.0F, 4.0F, 4.0F, d2)
						.uv(0, 0).cuboid(-6.5F, -0.5F, -0.5F, 13.0F, 1.0F, 1.0F, d0),
				ModelTransform.NONE
		);

		// Remaining 3 crossed spoke bars (45, 90, -45 deg -> 8 spokes total)
		float[] spokeAngles = {45.0F, 90.0F, -45.0F};
		for (int i = 0; i < spokeAngles.length; i++) {
			hub.addChild(
					"spoke_" + i,
					ModelPartBuilder.create()
							.uv(0, 0).cuboid(-6.5F, -0.5F, -0.5F, 13.0F, 1.0F, 1.0F, d0),
					ModelTransform.rotation(0.0F, spokeAngles[i] * MathHelper.RADIANS_PER_DEGREE, 0.0F)
			);
		}

		// 2. 16-segment Circular Dharma Ring (every 22.5 deg)
		for (int i = 0; i < 16; i++) {
			float deg = i * 22.5F;
			Dilation segDil = ((i & 1) == 1) ? d1 : d0;
			hub.addChild(
					"ring_" + i,
					ModelPartBuilder.create()
							.uv(24, 2).cuboid(6.5F, -0.5F, -1.5F, 1.0F, 1.0F, 3.0F, segDil),
					ModelTransform.rotation(0.0F, deg * MathHelper.RADIANS_PER_DEGREE, 0.0F)
			);
		}

		// 3. 8 Outer Dharma Handle Orbs (every 45 deg)
		for (int k = 0; k < 8; k++) {
			float deg = k * 45.0F;
			hub.addChild(
					"orb_" + k,
					ModelPartBuilder.create()
							.uv(16, 6).cuboid(7.5F, -0.5F, -0.5F, 2.0F, 1.0F, 1.0F, d0)
							.uv(12, 8).cuboid(8.5F, -2.0F, -1.0F, 4.0F, 4.0F, 2.0F, d0)
							.uv(0, 2).cuboid(8.5F, -1.0F, -2.0F, 4.0F, 2.0F, 4.0F, d1)
							.uv(0, 8).cuboid(9.5F, -2.0F, -2.0F, 2.0F, 4.0F, 4.0F, d2),
					ModelTransform.rotation(0.0F, deg * MathHelper.RADIANS_PER_DEGREE, 0.0F)
			);
		}

		return TexturedModelData.of(modelData, 32, 16).createModel();
	}
}
