package com.axell.voidclient.client.render;

import com.axell.voidclient.VoidMod;
import com.axell.voidclient.client.WheelClientController;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/**
 * Authentic 3D Overhead Dharma Wheel Renderer faithfully implementing
 * {@code xvoid_wheel.render_controllers.json} + {@code wheel_of_adaptation.geo.json} +
 * {@code wheel_of_adaptation_glow.geo.json}:
 * <ul>
 *   <li>Base / Emissive Wheel ({@code xvoid_wheel_lit}): switches from {@code wheel_of_adaptation.png}
 *       to {@code wheel_of_adaptation_lit_0..7.png} at fullbright when {@code v.glow > 0.05}.</li>
 *   <li>Additive Glow Shell ({@code xvoid_wheel_glow} / {@code entity_beam_additive}): uses
 *       {@link RenderTypes#eyes(Identifier)} (true {@code ONE, ONE} additive blending) across all 8
 *       {@code wheel_of_adaptation_glow_0..7.png} frames plus an outer golden corona shell at peak glow!</li>
 * </ul>
 */
public class WheelOfAdaptationFeatureRenderer extends RenderLayer<AvatarRenderState, PlayerModel> {
	private static final Identifier WHEEL_BASE_TEX =
			Identifier.fromNamespaceAndPath(VoidMod.MOD_ID, "textures/entity/wheel_of_adaptation.png");

	private static final Identifier[] WHEEL_LIT_TEX = new Identifier[8];
	private static final Identifier[] WHEEL_GLOW_TEX = new Identifier[8];

	static {
		for (int i = 0; i < 8; i++) {
			WHEEL_LIT_TEX[i] = Identifier.fromNamespaceAndPath(
					VoidMod.MOD_ID,
					"textures/entity/wheel_of_adaptation_lit_" + i + ".png"
			);
			WHEEL_GLOW_TEX[i] = Identifier.fromNamespaceAndPath(
					VoidMod.MOD_ID,
					"textures/entity/wheel_of_adaptation_glow_" + i + ".png"
			);
		}
	}

	private final ModelPart baseWheelModel;
	private final ModelPart innerGlowModel;
	private final ModelPart outerCoronaModel;

	public WheelOfAdaptationFeatureRenderer(RenderLayerParent<AvatarRenderState, PlayerModel> context) {
		super(context);
		this.baseWheelModel = createWheelModel(0.0F);
		this.innerGlowModel = createWheelModel(0.16F);
		this.outerCoronaModel = createWheelModel(0.36F);
	}

	@Override
	public void submit(
			PoseStack matrices,
			SubmitNodeCollector queue,
			int light,
			AvatarRenderState state,
			float limbAngle,
			float limbDistance
	) {
		if (state.isSpectator || state.isInvisible) {
			return;
		}
		WheelClientController.ComputedPose pose = WheelClientController.computePose(state.id);
		if (!pose.visible()) {
			return;
		}

		matrices.pushPose();
		// Track head base transform (sneak, swim, elytra, inventory doll), floating ~0.825 blocks above eyes
		this.getParentModel().head.translateAndRotate(matrices);

		float floatY = (-15.0F - pose.liftPx()) / 16.0F;
		matrices.translate(0.0F, floatY, 0.0F);

		if (pose.pitchDeg() != 0.0F) {
			matrices.mulPose(Axis.XP.rotationDegrees(pose.pitchDeg()));
		}
		if (pose.rollDeg() != 0.0F) {
			matrices.mulPose(Axis.ZP.rotationDegrees(pose.rollDeg()));
		}
		if (pose.yawDeg() != 0.0F) {
			matrices.mulPose(Axis.YP.rotationDegrees(pose.yawDeg()));
		}
		if (pose.scaleBoost() != 1.0F) {
			float s = pose.scaleBoost();
			matrices.scale(s, s, s);
		}

		float glow = pose.glowIntensity();
		int stage = Mth.clamp((int) Math.floor(glow * 8.0F), 0, 7);

		// 1. xvoid_wheel_lit: unlit wheel_of_adaptation.png at rest; progressive fullbright lit_0..lit_7 when glowing!
		if (glow > 0.05F) {
			int emissiveLight = blendToFullbright(light, Mth.clamp(0.45F + glow * 0.75F, 0.0F, 1.0F));
			queue.submitModelPart(
					this.baseWheelModel,
					matrices,
					RenderTypes.entityCutoutNoCull(WHEEL_LIT_TEX[stage]),
					emissiveLight,
					OverlayTexture.NO_OVERLAY,
					null
			);
		} else {
			queue.submitModelPart(
					this.baseWheelModel,
					matrices,
					RenderTypes.entityCutoutNoCull(WHEEL_BASE_TEX),
					light,
					OverlayTexture.NO_OVERLAY,
					null
			);
		}

		// 2. xvoid_wheel_glow: true ADDITIVE (ONE, ONE) golden halo via RenderLayers.eyes(glow_1..7)!
		if (glow > 0.08F) {
			int glowStage = Math.max(1, stage);
			queue.submitModelPart(
					this.innerGlowModel,
					matrices,
					RenderTypes.eyes(WHEEL_GLOW_TEX[glowStage]),
					LightTexture.FULL_BRIGHT,
					OverlayTexture.NO_OVERLAY,
					null
			);

			// 3. Outer golden corona bloom during strong spins, full adaptation lock-in, and nullify flashes
			if (glow >= 0.42F) {
				int outerStage = Mth.clamp(glowStage - 2, 1, 7);
				queue.submitModelPart(
						this.outerCoronaModel,
						matrices,
						RenderTypes.eyes(WHEEL_GLOW_TEX[outerStage]),
						LightTexture.FULL_BRIGHT,
						OverlayTexture.NO_OVERLAY,
						null
				);
			}
		}

		matrices.popPose();
	}

	private static int blendToFullbright(int worldLight, float t) {
		if (t <= 0.01F) return worldLight;
		if (t >= 0.99F) return LightTexture.FULL_BRIGHT;
		int block = LightTexture.block(worldLight);
		int sky = LightTexture.sky(worldLight);
		int blendedBlock = Math.round(Mth.lerp(t, block, 15.0F));
		int blendedSky = Math.round(Mth.lerp(t, sky, 15.0F));
		return LightTexture.pack(blendedBlock, blendedSky);
	}

	private static ModelPart createWheelModel(float extraInflate) {
		MeshDefinition modelData = new MeshDefinition();
		PartDefinition root = modelData.getRoot();

		CubeDeformation d0 = new CubeDeformation(extraInflate);
		CubeDeformation d1 = new CubeDeformation(extraInflate + 0.01F);
		CubeDeformation d2 = new CubeDeformation(extraInflate + 0.02F);

		// 1. Central Hub + unrotated 0-deg spoke
		PartDefinition hub = root.addOrReplaceChild(
				"hub",
				CubeListBuilder.create()
						.texOffs(12, 8).addBox(-2.0F, -2.0F, -1.0F, 4.0F, 4.0F, 2.0F, d0)
						.texOffs(0, 2).addBox(-2.0F, -1.0F, -2.0F, 4.0F, 2.0F, 4.0F, d1)
						.texOffs(0, 8).addBox(-1.0F, -2.0F, -2.0F, 2.0F, 4.0F, 4.0F, d2)
						.texOffs(0, 0).addBox(-6.5F, -0.5F, -0.5F, 13.0F, 1.0F, 1.0F, d0),
				PartPose.ZERO
		);

		// Remaining 3 crossed spoke bars (45, 90, -45 deg -> 8 spokes total)
		float[] spokeAngles = {45.0F, 90.0F, -45.0F};
		for (int i = 0; i < spokeAngles.length; i++) {
			hub.addOrReplaceChild(
					"spoke_" + i,
					CubeListBuilder.create()
							.texOffs(0, 0).addBox(-6.5F, -0.5F, -0.5F, 13.0F, 1.0F, 1.0F, d0),
					PartPose.rotation(0.0F, spokeAngles[i] * Mth.DEG_TO_RAD, 0.0F)
			);
		}

		// 2. 16-segment Circular Dharma Ring (every 22.5 deg)
		for (int i = 0; i < 16; i++) {
			float deg = i * 22.5F;
			CubeDeformation segDil = ((i & 1) == 1) ? d1 : d0;
			hub.addOrReplaceChild(
					"ring_" + i,
					CubeListBuilder.create()
							.texOffs(24, 2).addBox(6.5F, -0.5F, -1.5F, 1.0F, 1.0F, 3.0F, segDil),
					PartPose.rotation(0.0F, deg * Mth.DEG_TO_RAD, 0.0F)
			);
		}

		// 3. 8 Outer Dharma Handle Orbs (every 45 deg)
		for (int k = 0; k < 8; k++) {
			float deg = k * 45.0F;
			hub.addOrReplaceChild(
					"orb_" + k,
					CubeListBuilder.create()
							.texOffs(16, 6).addBox(7.5F, -0.5F, -0.5F, 2.0F, 1.0F, 1.0F, d0)
							.texOffs(12, 8).addBox(8.5F, -2.0F, -1.0F, 4.0F, 4.0F, 2.0F, d0)
							.texOffs(0, 2).addBox(8.5F, -1.0F, -2.0F, 4.0F, 2.0F, 4.0F, d1)
							.texOffs(0, 8).addBox(9.5F, -2.0F, -2.0F, 2.0F, 4.0F, 4.0F, d2),
					PartPose.rotation(0.0F, deg * Mth.DEG_TO_RAD, 0.0F)
			);
		}

		return LayerDefinition.create(modelData, 32, 16).bakeRoot();
	}
}
