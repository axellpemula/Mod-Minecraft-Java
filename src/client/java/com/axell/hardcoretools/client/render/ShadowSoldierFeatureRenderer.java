package com.axell.hardcoretools.client.render;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import com.axell.hardcoretools.HardcoreToolsMod;

import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.feature.FeatureRendererContext;
import net.minecraft.client.render.entity.model.EntityModel;
import net.minecraft.client.render.entity.model.ModelWithHead;
import net.minecraft.client.render.entity.state.EntityRenderState;
import net.minecraft.client.render.entity.state.LivingEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;

/**
 * Universal FeatureRenderer attached to all non-player {@link LivingEntityRenderer}s.
 * Renders the Solo Leveling Shadow Monarch layers on extracted Shadow Soldiers:
 * <ol>
 *   <li>Unifying Abyssal Shadow Veil over the semi-translucent darkened 3D body</li>
 *   <li>Upward-flowing {@code shadow_aura.png} shadow-smoke tendrils ({@link RenderLayers#energySwirl})</li>
 *   <li>Fullbright slanted Manhwa glowing eyes + sweeping outer-corner mana wisps tracked to the head bone</li>
 * </ol>
 */
public class ShadowSoldierFeatureRenderer<S extends LivingEntityRenderState, M extends EntityModel<S>> extends FeatureRenderer<S, M> {
	private static final Identifier HOLO_WHITE_TEX =
			Identifier.of(HardcoreToolsMod.MOD_ID, "textures/gui/holo_white.png");
	private static final Identifier SHADOW_AURA_TEX =
			Identifier.of(HardcoreToolsMod.MOD_ID, "textures/entity/shadow_aura.png");

	private static final int FULLBRIGHT = LightmapTextureManager.MAX_LIGHT_COORDINATE;

	private static final Map<EntityModel<?>, HeadRig> HEAD_RIG_CACHE =
			Collections.synchronizedMap(new WeakHashMap<>());

	private record HeadRig(
			boolean valid,
			List<ModelPart> boneChain,
			ModelPart headPart,
			float centerX,
			float eyeY,
			float frontZ,
			float headW,
			float headH
	) {
		static final HeadRig NONE = new HeadRig(false, List.of(), null, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F);
	}

	public ShadowSoldierFeatureRenderer(FeatureRendererContext<S, M> context) {
		super(context);
	}

	@SuppressWarnings({"unchecked", "rawtypes"})
	public static void registerFor(
			LivingEntityFeatureRendererRegistrationCallback.RegistrationHelper helper,
			LivingEntityRenderer<?, ?, ?> renderer
	) {
		registerTyped(helper, (FeatureRendererContext) renderer);
	}

	private static <S extends LivingEntityRenderState, M extends EntityModel<S>> void registerTyped(
			LivingEntityFeatureRendererRegistrationCallback.RegistrationHelper helper,
			FeatureRendererContext<S, M> context
	) {
		helper.register(new ShadowSoldierFeatureRenderer<>(context));
	}

	@Override
	public void render(
			MatrixStack matrices,
			OrderedRenderCommandQueue queue,
			int light,
			S state,
			float limbAngle,
			float limbDistance
	) {
		int grade = ((ShadowRenderStateAccess) state).hardcoreTools$getShadowGrade();
		if (grade <= 0 || state.invisible) {
			return;
		}

		M model = this.getContextModel();
		float age = state.age;

		// 1. Unifying translucent dark-violet shadow veil over the 3D body
		int veilCol = ShadowSoldierVisuals.computeVeilOverlayColor(grade, age);
		queue.getBatchingQueue(1).submitModel(
				model,
				state,
				matrices,
				RenderLayers.entityTranslucent(HOLO_WHITE_TEX),
				light,
				OverlayTexture.DEFAULT_UV,
				veilCol,
				null,
				EntityRenderState.NO_OUTLINE,
				null
		);

		// 2. Flowing upward shadow-smoke tendrils (energySwirl) tinted by Manhwa Grade
		float uScroll = (age * 0.009F) % 1.0F;
		float vScroll = (-age * 0.026F) % 1.0F;
		int swirlCol = ShadowSoldierVisuals.computeSwirlAuraColor(grade, age);
		queue.getBatchingQueue(2).submitModel(
				model,
				state,
				matrices,
				RenderLayers.energySwirl(SHADOW_AURA_TEX, uScroll, vScroll),
				FULLBRIGHT,
				OverlayTexture.DEFAULT_UV,
				swirlCol,
				null,
				EntityRenderState.NO_OUTLINE,
				null
		);

		// 3. Piercing Fullbright Slanted Manhwa Eyes + Eye-Corner Light Wisps
		HeadRig rig = resolveHeadRig(model);
		if (!rig.valid || rig.headPart == null || !rig.headPart.visible || rig.headPart.hidden) {
			return;
		}

		matrices.push();
		List<ModelPart> chain = rig.boneChain;
		for (int i = 0, n = chain.size(); i < n; i++) {
			chain.get(i).applyTransform(matrices);
		}

		int outerEyeCol = ShadowSoldierVisuals.getEyeOuterColor(grade, age);
		int bloomEyeCol = ShadowSoldierVisuals.scaleRgb(outerEyeCol, 0.42F);
		int coreEyeCol = ShadowSoldierVisuals.getEyeCoreColor(grade);
		int trailTipCol = ShadowSoldierVisuals.scaleRgb(outerEyeCol, 0.12F);

		float cx = rig.centerX;
		float ey = rig.eyeY;
		float fz = rig.frontZ;
		float sep = rig.headW * 0.225F;
		float ew = Math.max(0.025F, rig.headW * 0.135F);
		float eh = Math.max(0.016F, rig.headH * 0.056F);
		float wispBob = MathHelper.sin(age * 0.30F) * (eh * 0.35F);
		float trailScale = switch (grade) {
			case 4 -> 2.35F;
			case 3 -> 1.85F;
			case 2 -> 1.35F;
			default -> 0.90F;
		};

		RenderLayer eyeGlowLayer = RenderLayers.eyes(HOLO_WHITE_TEX);
		queue.getBatchingQueue(3).submitCustom(matrices, eyeGlowLayer, (entry, vc) -> {
			// Render symmetrical Left (-1) and Right (+1) slanted Manhwa eyes
			emitManhwaEye(entry, vc, cx, ey, fz, -1.0F, sep, ew, eh, trailScale, wispBob, bloomEyeCol, outerEyeCol, coreEyeCol, trailTipCol);
			emitManhwaEye(entry, vc, cx, ey, fz, 1.0F, sep, ew, eh, trailScale, wispBob, bloomEyeCol, outerEyeCol, coreEyeCol, trailTipCol);
		});

		matrices.pop();
	}

	private static void emitManhwaEye(
			MatrixStack.Entry entry,
			VertexConsumer vc,
			float centerX,
			float eyeY,
			float frontZ,
			float sideSign,
			float sep,
			float ew,
			float eh,
			float trailScale,
			float wispBob,
			int bloomCol,
			int irisCol,
			int coreCol,
			int trailTipCol
	) {
		// In EntityModel space: -Y is UP toward forehead, +Y is DOWN toward chin, -Z is FORWARD
		float innerX = centerX + sideSign * (sep - ew * 0.92F);
		float outerX = centerX + sideSign * (sep + ew * 1.08F);

		float innerMidY = eyeY + eh * 0.32F;
		float outerMidY = eyeY - eh * 0.78F;

		// 1. Soft Outer Socket Halo Bloom
		float bxIn = centerX + sideSign * (sep - ew * 1.55F);
		float bxOut = centerX + sideSign * (sep + ew * 1.75F);
		float bHalfH = eh * 2.15F;
		emitDoubleSidedQuad(
				entry, vc,
				bxIn, innerMidY - bHalfH, frontZ + 0.002F,
				bxIn, innerMidY + bHalfH, frontZ + 0.002F,
				bxOut, outerMidY + bHalfH, frontZ + 0.002F,
				bxOut, outerMidY - bHalfH, frontZ + 0.002F,
				bloomCol, bloomCol, bloomCol, bloomCol
		);

		// 2. Sharp Slanted Manhwa Iris Blade
		emitDoubleSidedQuad(
				entry, vc,
				innerX, innerMidY - eh * 0.72F, frontZ,
				innerX, innerMidY + eh * 0.85F, frontZ,
				outerX, outerMidY + eh * 0.80F, frontZ,
				outerX, outerMidY - eh * 1.05F, frontZ,
				irisCol, irisCol, irisCol, irisCol
		);

		// 3. Blazing White-Violet Inner Slit Core
		float coreInX = centerX + sideSign * (sep - ew * 0.58F);
		float coreOutX = centerX + sideSign * (sep + ew * 0.72F);
		float coreInY = eyeY + eh * 0.18F;
		float coreOutY = eyeY - eh * 0.52F;
		emitDoubleSidedQuad(
				entry, vc,
				coreInX, coreInY - eh * 0.36F, frontZ - 0.002F,
				coreInX, coreInY + eh * 0.40F, frontZ - 0.002F,
				coreOutX, coreOutY + eh * 0.38F, frontZ - 0.002F,
				coreOutX, coreOutY - eh * 0.48F, frontZ - 0.002F,
				coreCol, coreCol, coreCol, coreCol
		);

		// 4. Sweeping Outer-Corner Manhwa Light Trail (tilts upward & slightly back along temple)
		float tipX = outerX + sideSign * (ew * 1.15F * trailScale);
		float tipY = outerMidY - (eh * 1.45F * trailScale) + wispBob;
		float tipZ = frontZ + (ew * 0.85F * trailScale);
		emitDoubleSidedQuad(
				entry, vc,
				outerX - sideSign * (ew * 0.20F), outerMidY - eh * 0.85F, frontZ - 0.001F,
				outerX - sideSign * (ew * 0.10F), outerMidY + eh * 0.45F, frontZ - 0.001F,
				tipX, tipY + eh * 0.18F, tipZ,
				tipX, tipY - eh * 0.22F, tipZ,
				irisCol, irisCol, trailTipCol, trailTipCol
		);
	}

	private static void emitDoubleSidedQuad(
			MatrixStack.Entry entry,
			VertexConsumer vc,
			float x0, float y0, float z0,
			float x1, float y1, float z1,
			float x2, float y2, float z2,
			float x3, float y3, float z3,
			int c0, int c1, int c2, int c3
	) {
		vc.vertex(entry, x0, y0, z0).color(c0).texture(0.0F, 0.0F).overlay(OverlayTexture.DEFAULT_UV).light(FULLBRIGHT).normal(entry, 0.0F, 0.0F, -1.0F);
		vc.vertex(entry, x1, y1, z1).color(c1).texture(0.0F, 1.0F).overlay(OverlayTexture.DEFAULT_UV).light(FULLBRIGHT).normal(entry, 0.0F, 0.0F, -1.0F);
		vc.vertex(entry, x2, y2, z2).color(c2).texture(1.0F, 1.0F).overlay(OverlayTexture.DEFAULT_UV).light(FULLBRIGHT).normal(entry, 0.0F, 0.0F, -1.0F);
		vc.vertex(entry, x3, y3, z3).color(c3).texture(1.0F, 0.0F).overlay(OverlayTexture.DEFAULT_UV).light(FULLBRIGHT).normal(entry, 0.0F, 0.0F, -1.0F);

		vc.vertex(entry, x3, y3, z3).color(c3).texture(1.0F, 0.0F).overlay(OverlayTexture.DEFAULT_UV).light(FULLBRIGHT).normal(entry, 0.0F, 0.0F, 1.0F);
		vc.vertex(entry, x2, y2, z2).color(c2).texture(1.0F, 1.0F).overlay(OverlayTexture.DEFAULT_UV).light(FULLBRIGHT).normal(entry, 0.0F, 0.0F, 1.0F);
		vc.vertex(entry, x1, y1, z1).color(c1).texture(0.0F, 1.0F).overlay(OverlayTexture.DEFAULT_UV).light(FULLBRIGHT).normal(entry, 0.0F, 0.0F, 1.0F);
		vc.vertex(entry, x0, y0, z0).color(c0).texture(0.0F, 0.0F).overlay(OverlayTexture.DEFAULT_UV).light(FULLBRIGHT).normal(entry, 0.0F, 0.0F, 1.0F);
	}

	private static HeadRig resolveHeadRig(EntityModel<?> model) {
		HeadRig cached = HEAD_RIG_CACHE.get(model);
		if (cached != null) {
			return cached;
		}
		HeadRig built = computeHeadRig(model);
		HEAD_RIG_CACHE.put(model, built);
		return built;
	}

	private static HeadRig computeHeadRig(EntityModel<?> model) {
		ModelPart root = model.getRootPart();
		if (root == null) {
			return HeadRig.NONE;
		}

		List<ModelPart> chain = new ArrayList<>();
		ModelPart foundHead = null;

		if (model instanceof ModelWithHead mwh) {
			ModelPart target = mwh.getHead();
			if (target != null && findChainByRef(root, target, chain)) {
				foundHead = target;
			}
		}
		if (foundHead == null) {
			chain.clear();
			foundHead = findChainByName(root, chain);
		}
		if (foundHead == null) {
			return HeadRig.NONE;
		}

		final ModelPart.Cuboid[] primary = new ModelPart.Cuboid[1];
		foundHead.forEachCuboid(new MatrixStack(), (entry, path, index, cuboid) -> {
			if (primary[0] == null && (path == null || path.isEmpty() || "/".equals(path))) {
				primary[0] = cuboid;
			}
		});
		if (primary[0] == null) {
			foundHead.forEachCuboid(new MatrixStack(), (entry, path, index, cuboid) -> {
				if (primary[0] == null) {
					primary[0] = cuboid;
				}
			});
		}
		if (primary[0] == null) {
			return HeadRig.NONE;
		}

		ModelPart.Cuboid c = primary[0];
		float headW = Math.abs(c.maxX - c.minX) / 16.0F;
		float headH = Math.abs(c.maxY - c.minY) / 16.0F;
		if (headW < 0.08F || headH < 0.08F) {
			return HeadRig.NONE;
		}
		float centerX = ((c.minX + c.maxX) * 0.5F) / 16.0F;
		float eyeY = (c.minY + (c.maxY - c.minY) * 0.49F) / 16.0F;
		float frontZ = (Math.min(c.minZ, c.maxZ) / 16.0F) - 0.009F;

		return new HeadRig(true, List.copyOf(chain), foundHead, centerX, eyeY, frontZ, headW, headH);
	}

	private static boolean findChainByRef(ModelPart current, ModelPart target, List<ModelPart> pathOut) {
		pathOut.add(current);
		if (current == target) {
			return true;
		}
		final boolean[] matched = {false};
		current.forEachChild((name, child) -> {
			if (!matched[0] && findChainByRef(child, target, pathOut)) {
				matched[0] = true;
			}
		});
		if (matched[0]) {
			return true;
		}
		pathOut.remove(pathOut.size() - 1);
		return false;
	}

	private static ModelPart findChainByName(ModelPart current, List<ModelPart> pathOut) {
		pathOut.add(current);
		final ModelPart[] directHit = new ModelPart[1];
		current.forEachChild((name, child) -> {
			if (directHit[0] == null && isHeadBoneName(name)) {
				directHit[0] = child;
			}
		});
		if (directHit[0] != null) {
			pathOut.add(directHit[0]);
			return directHit[0];
		}

		final ModelPart[] deepHit = new ModelPart[1];
		current.forEachChild((name, child) -> {
			if (deepHit[0] == null) {
				ModelPart res = findChainByName(child, pathOut);
				if (res != null) {
					deepHit[0] = res;
				}
			}
		});
		if (deepHit[0] != null) {
			return deepHit[0];
		}
		pathOut.remove(pathOut.size() - 1);
		return null;
	}

	private static boolean isHeadBoneName(String name) {
		if (name == null) return false;
		return "head".equals(name) || "real_head".equals(name) || "head_part".equals(name);
	}
}
