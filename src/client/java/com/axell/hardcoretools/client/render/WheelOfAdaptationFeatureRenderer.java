package com.axell.hardcoretools.client.render;

import com.axell.hardcoretools.HardcoreToolsMod;
import com.axell.hardcoretools.client.WheelClientController;
import com.axell.hardcoretools.feature.AdaptationFeature;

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
import net.minecraft.util.math.ColorHelper;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;

/**
 * 3D Overhead Dharma Wheel Renderer built from the exact 8-spoke geometry of
 * {@code wheel_of_adaptation.geo.json} (32x16 UV).
 * Cleanly spins & emits fullbright golden divine radiance on adaptation/nullify
 * with zero noisy particle clutter.
 */
public class WheelOfAdaptationFeatureRenderer extends FeatureRenderer<PlayerEntityRenderState, PlayerEntityModel> {
	private static final Identifier WHEEL_TEX = Identifier.of(HardcoreToolsMod.MOD_ID, "textures/entity/wheel_of_adaptation.png");
	private static final Identifier WHEEL_LIT_TEX = Identifier.of(HardcoreToolsMod.MOD_ID, "textures/entity/wheel_of_adaptation_lit.png");
	private static final Identifier WHEEL_GLOW_TEX = Identifier.of(HardcoreToolsMod.MOD_ID, "textures/entity/wheel_of_adaptation_glow.png");

	private final ModelPart baseWheelModel;
	private final ModelPart glowWheelModel;

	public WheelOfAdaptationFeatureRenderer(FeatureRendererContext<PlayerEntityRenderState, PlayerEntityModel> context) {
		super(context);
		this.baseWheelModel = createWheelModel(0.0F);
		this.glowWheelModel = createWheelModel(0.18F);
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
		// Follow head base position (sneaking, swimming, gliding, doll look), floating 15 px above head pivot
		this.getContextModel().head.applyTransform(matrices);

		float floatY = (-15.0F - pose.bobOffsetPx()) / 16.0F;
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

		float glow = pose.glowIntensity();
		int wheelLight = blendToFullbright(light, MathHelper.clamp(glow * 1.15F, 0.0F, 1.0F));
		Identifier mainTex = (glow >= 0.22F) ? WHEEL_LIT_TEX : WHEEL_TEX;

		queue.submitModelPart(
				this.baseWheelModel,
				matrices,
				RenderLayers.entityCutoutNoCull(mainTex),
				wheelLight,
				OverlayTexture.DEFAULT_UV,
				null
		);

		// Minimalist, radiant emissive glow directly on the 3D Wheel shell when spinning / adapting / nullifying
		if (glow > 0.04F) {
			int alpha = MathHelper.clamp(Math.round(glow * 228.0F), 8, 238);
			int glowColor = switch (pose.mode()) {
				case AdaptationFeature.MODE_DEFENSE -> ColorHelper.getArgb(alpha, 255, 232, 148);
				case AdaptationFeature.MODE_ATTACK -> ColorHelper.getArgb(alpha, 255, 206, 120);
				default -> ColorHelper.getArgb(alpha, 255, 226, 128);
			};
			queue.submitModelPart(
					this.glowWheelModel,
					matrices,
					RenderLayers.entityTranslucentEmissive(WHEEL_GLOW_TEX),
					LightmapTextureManager.MAX_LIGHT_COORDINATE,
					OverlayTexture.DEFAULT_UV,
					null,
					glowColor,
					null
			);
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
