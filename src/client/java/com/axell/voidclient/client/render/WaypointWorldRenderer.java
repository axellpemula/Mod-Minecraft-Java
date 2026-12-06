package com.axell.voidclient.client.render;

import com.axell.voidclient.client.compat.ClientCompat;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.client.renderer.state.LevelRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import com.axell.voidclient.VoidMod;
import com.axell.voidclient.client.ClientStateSnapshot;
import com.axell.voidclient.client.ReturnByDeathClientController;
import com.axell.voidclient.client.compat.GuiCompat;
import com.axell.voidclient.client.gui.CrimsonTheme;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

/**
 * Renders 3D World Waypoint light-pillars in world space and crisp distance-aware
 * horizon markers on the in-game HUD.
 */
public final class WaypointWorldRenderer {
	private static final Identifier HOLO_WHITE_TEX =
			Identifier.fromNamespaceAndPath(VoidMod.MOD_ID, "textures/gui/holo_white.png");
	private static final int FULLBRIGHT = LightTexture.FULL_BRIGHT;
	private static final double MAX_BEAM_DIST_SQ = 160.0D * 160.0D;

	private WaypointWorldRenderer() {
	}

	public static void renderWorldBeacons(
			PoseStack matrices,
			LevelRenderState renderStates,
			SubmitNodeCollector queue
	) {
		Minecraft client = Minecraft.getInstance();
		if (client == null || client.player == null || client.level == null || renderStates == null) {
			return;
		}
		if (client.options.hideGui || ReturnByDeathClientController.isActive()) {
			return;
		}
		ClientStateSnapshot snap = ClientStateSnapshot.INSTANCE;
		if (!snap.waypointBeacons) {
			return;
		}
		List<ClientStateSnapshot.WaypointItem> wps = snap.waypoints;
		if (wps == null || wps.isEmpty()) {
			return;
		}
		CameraRenderState camState = renderStates.cameraRenderState;
		if (camState == null || camState.pos == null) {
			return;
		}

		String worldDim = client.level.dimension().identifier().toString();
		Vec3 camPos = camState.pos;

		boolean hasAnyInRange = false;
		for (int i = 0, n = wps.size(); i < n; i++) {
			ClientStateSnapshot.WaypointItem wp = wps.get(i);
			if (wp != null && worldDim.equals(wp.dimension)) {
				double dx = (wp.x + 0.5D) - camPos.x;
				double dy = wp.y - camPos.y;
				double dz = (wp.z + 0.5D) - camPos.z;
				if (dx * dx + dy * dy + dz * dz <= MAX_BEAM_DIST_SQ) {
					hasAnyInRange = true;
					break;
				}
			}
		}
		if (!hasAnyInRange) {
			return;
		}

		long nowMs = System.currentTimeMillis();
		float bob = 0.12F * Mth.sin((nowMs % 2800L) / 2800.0F * Mth.TWO_PI);
		float pulse = 0.82F + 0.18F * Mth.sin((nowMs % 2000L) / 2000.0F * Mth.TWO_PI);
		RenderType layer = RenderTypes.entityTranslucentEmissive(HOLO_WHITE_TEX);

		matrices.pushPose();
		queue.order(2).submitCustomGeometry(matrices, layer, (matEntry, vc) -> {
			for (int i = 0, n = wps.size(); i < n; i++) {
				ClientStateSnapshot.WaypointItem wp = wps.get(i);
				if (wp == null || !worldDim.equals(wp.dimension)) {
					continue;
				}
				double wx = wp.x + 0.5D;
				double wy = wp.y;
				double wz = wp.z + 0.5D;
				double dx = wx - camPos.x;
				double dy = wy - camPos.y;
				double dz = wz - camPos.z;
				double distSq = dx * dx + dy * dy + dz * dz;
				if (distSq > MAX_BEAM_DIST_SQ) {
					continue;
				}

				float fade = 1.0F;
				if (distSq < 9.0D) {
					fade = Mth.clamp(((float) Math.sqrt(distSq) - 1.0F) / 2.0F, 0.20F, 1.0F);
				} else if (distSq > 120.0D * 120.0D) {
					fade = Mth.clamp((160.0F - (float) Math.sqrt(distSq)) / 40.0F, 0.0F, 1.0F);
				}

				int rgb = wp.color & 0x00FFFFFF;
				float rx = (float) dx;
				float ry = (float) dy;
				float rz = (float) dz;

				int coreAlpha = Math.round(92.0F * pulse * fade);
				int glowAlpha = Math.round(36.0F * pulse * fade);
				int crystalAlpha = Math.round(190.0F * fade);

				// Base ring pad
				emitBox(matEntry, vc, rx - 0.28F, ry + 0.02F, rz - 0.28F, rx + 0.28F, ry + 0.07F, rz + 0.28F,
						(coreAlpha << 24) | rgb);
				// Inner core beam
				emitBox(matEntry, vc, rx - 0.055F, ry + 0.05F, rz - 0.055F, rx + 0.055F, ry + 16.0F, rz + 0.055F,
						(coreAlpha << 24) | rgb);
				// Soft outer halo beam
				emitBox(matEntry, vc, rx - 0.14F, ry + 0.05F, rz - 0.14F, rx + 0.14F, ry + 12.0F, rz + 0.14F,
						(glowAlpha << 24) | rgb);
				// Floating crystal marker
				float cy = ry + 1.35F + bob;
				emitBox(matEntry, vc, rx - 0.15F, cy - 0.15F, rz - 0.15F, rx + 0.15F, cy + 0.15F, rz + 0.15F,
						(crystalAlpha << 24) | rgb);
			}
		});
		matrices.popPose();
	}

	public static void renderHud(GuiGraphics ctx) {
		Minecraft mc = Minecraft.getInstance();
		if (mc == null || mc.player == null || mc.level == null || mc.options.hideGui) {
			return;
		}
		if (mc.screen != null || ReturnByDeathClientController.isActive()) {
			return;
		}
		ClientStateSnapshot snap = ClientStateSnapshot.INSTANCE;
		if (!snap.waypointBeacons) {
			return;
		}
		List<ClientStateSnapshot.WaypointItem> wps = snap.waypoints;
		if (wps == null || wps.isEmpty()) {
			return;
		}

		String worldDim = mc.level.dimension().identifier().toString();
		Camera cam = mc.gameRenderer.getMainCamera();
		Vec3 camPos = ClientCompat.camPos(cam);
		Vec3 forward = Vec3.directionFromRotation(ClientCompat.camPitch(cam), ClientCompat.camYaw(cam)).normalize();
		Vec3 worldUp = new Vec3(0.0D, 1.0D, 0.0D);
		Vec3 right = forward.cross(worldUp);
		if (right.lengthSqr() < 1.0E-6D) {
			right = new Vec3(1.0D, 0.0D, 0.0D);
		} else {
			right = right.normalize();
		}
		Vec3 up = right.cross(forward).normalize();

		int sw = ctx.guiWidth();
		int sh = ctx.guiHeight();
		float cx = sw * 0.5F;
		float cy = sh * 0.5F;

		double fovDeg = Mth.clamp(SystemHologramWorldRenderer.getLastRenderedFov(), 15.0F, 155.0F);
		double focal = (sh * 0.5D) / Math.tan(Math.toRadians(fovDeg * 0.5D));
		Font tr = mc.font;

		for (int i = 0, n = wps.size(); i < n; i++) {
			ClientStateSnapshot.WaypointItem wp = wps.get(i);
			if (wp == null || !worldDim.equals(wp.dimension)) {
				continue;
			}

			double wx = wp.x + 0.5D;
			double wy = wp.y + 1.85D;
			double wz = wp.z + 0.5D;
			double rx = wx - camPos.x;
			double ry = wy - camPos.y;
			double rz = wz - camPos.z;

			double zCam = rx * forward.x + ry * forward.y + rz * forward.z;
			if (zCam <= 0.35D) {
				continue;
			}

			double xCam = rx * right.x + ry * right.y + rz * right.z;
			double yCam = rx * up.x + ry * up.y + rz * up.z;
			float tx = cx + (float) ((xCam / zCam) * focal);
			float ty = cy - (float) ((yCam / zCam) * focal);

			if (tx < -48.0F || tx > sw + 48.0F || ty < -24.0F || ty > sh + 24.0F) {
				continue;
			}

			double trueDist = Math.sqrt(rx * rx + (wp.y - camPos.y) * (wp.y - camPos.y) + rz * rz);
			String distStr = trueDist >= 1000.0D
					? String.format(Locale.US, "%.1fkm", trueDist / 1000.0D)
					: (Math.round(trueDist) + "m");

			float centerDistPx = Mth.sqrt((tx - cx) * (tx - cx) + (ty - cy) * (ty - cy));
			boolean focused = centerDistPx <= 36.0F;
			float scale = focused ? 0.84F : 0.74F;
			int baseRgb = 0xFF000000 | (wp.color & 0x00FFFFFF);
			int bgAlpha = focused ? 210 : 142;
			int borderAlpha = focused ? 225 : 145;
			int textAlpha = focused ? 255 : 210;

			String label = wp.name + " · " + distStr;
			int textW = tr.width(label);
			float pillW = (textW + 14) * scale;
			float pillH = 13.0F * scale; // single line: name · distance (no coordinates)
			float px = Mth.clamp(tx - pillW * 0.5F, 4.0F, sw - pillW - 4.0F);
			float py = Mth.clamp(ty - pillH - 5.0F, 4.0F, sh - pillH - 4.0F);

			// Diamond anchor dot at projected 3D anchor
			CrimsonTheme.drawRoundedRect(ctx, tx - 2.2F, ty - 2.2F, 4.4F, 4.4F, 2.2F,
					CrimsonTheme.withAlpha(baseRgb, borderAlpha));

			CrimsonTheme.drawRoundedRect(ctx, px, py, pillW, pillH, 3.5F,
					CrimsonTheme.withAlpha(0xFF090C14, bgAlpha));
			CrimsonTheme.drawRoundedOutline(ctx, px, py, pillW, pillH, 3.5F, 0.55F,
					CrimsonTheme.withAlpha(baseRgb, borderAlpha));
			CrimsonTheme.drawRoundedRect(ctx, px + 3.0F * scale, py + 3.0F * scale, 3.5F * scale, 7.0F * scale,
					1.5F, CrimsonTheme.withAlpha(baseRgb, textAlpha));

			GuiCompat.push(ctx);
			GuiCompat.translate(ctx, px + 9.0F * scale, py + 2.6F * scale);
			GuiCompat.scale(ctx, scale, scale);
			ctx.drawString(tr, label, 0, 0, CrimsonTheme.withAlpha(0xFFF5F8FF, textAlpha));
			GuiCompat.pop(ctx);
		}
	}

	private static void emitBox(
			PoseStack.Pose entry,
			VertexConsumer vc,
			float x0, float y0, float z0,
			float x1, float y1, float z1,
			int argb
	) {
		// Top (+Y)
		vtx(entry, vc, x0, y1, z0, argb, 0, 1, 0);
		vtx(entry, vc, x0, y1, z1, argb, 0, 1, 0);
		vtx(entry, vc, x1, y1, z1, argb, 0, 1, 0);
		vtx(entry, vc, x1, y1, z0, argb, 0, 1, 0);
		// Bottom (-Y)
		vtx(entry, vc, x0, y0, z1, argb, 0, -1, 0);
		vtx(entry, vc, x0, y0, z0, argb, 0, -1, 0);
		vtx(entry, vc, x1, y0, z0, argb, 0, -1, 0);
		vtx(entry, vc, x1, y0, z1, argb, 0, -1, 0);
		// South (+Z)
		vtx(entry, vc, x0, y1, z1, argb, 0, 0, 1);
		vtx(entry, vc, x0, y0, z1, argb, 0, 0, 1);
		vtx(entry, vc, x1, y0, z1, argb, 0, 0, 1);
		vtx(entry, vc, x1, y1, z1, argb, 0, 0, 1);
		// North (-Z)
		vtx(entry, vc, x1, y1, z0, argb, 0, 0, -1);
		vtx(entry, vc, x1, y0, z0, argb, 0, 0, -1);
		vtx(entry, vc, x0, y0, z0, argb, 0, 0, -1);
		vtx(entry, vc, x0, y1, z0, argb, 0, 0, -1);
		// East (+X)
		vtx(entry, vc, x1, y1, z1, argb, 1, 0, 0);
		vtx(entry, vc, x1, y0, z1, argb, 1, 0, 0);
		vtx(entry, vc, x1, y0, z0, argb, 1, 0, 0);
		vtx(entry, vc, x1, y1, z0, argb, 1, 0, 0);
		// West (-X)
		vtx(entry, vc, x0, y1, z0, argb, -1, 0, 0);
		vtx(entry, vc, x0, y0, z0, argb, -1, 0, 0);
		vtx(entry, vc, x0, y0, z1, argb, -1, 0, 0);
		vtx(entry, vc, x0, y1, z1, argb, -1, 0, 0);
	}

	private static void vtx(
			PoseStack.Pose entry,
			VertexConsumer vc,
			float x, float y, float z,
			int argb,
			float nx, float ny, float nz
	) {
		vc.addVertex(entry, x, y, z)
				.setColor(argb)
				.setUv(0.5F, 0.5F)
				.setOverlay(OverlayTexture.NO_OVERLAY)
				.setLight(FULLBRIGHT)
				.setNormal(entry, nx, ny, nz);
	}
}
