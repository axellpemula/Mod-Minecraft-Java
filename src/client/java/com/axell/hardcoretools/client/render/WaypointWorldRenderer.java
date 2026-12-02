package com.axell.hardcoretools.client.render;

import java.util.List;
import java.util.Locale;

import com.axell.hardcoretools.HardcoreToolsMod;
import com.axell.hardcoretools.client.ClientStateSnapshot;
import com.axell.hardcoretools.client.ReturnByDeathClientController;
import com.axell.hardcoretools.client.gui.CrimsonTheme;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.state.CameraRenderState;
import net.minecraft.client.render.state.WorldRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/**
 * Renders 3D World Waypoint light-pillars in world space and crisp distance-aware
 * horizon markers on the in-game HUD.
 */
public final class WaypointWorldRenderer {
	private static final Identifier HOLO_WHITE_TEX =
			Identifier.of(HardcoreToolsMod.MOD_ID, "textures/gui/holo_white.png");
	private static final int FULLBRIGHT = LightmapTextureManager.MAX_LIGHT_COORDINATE;
	private static final double MAX_BEAM_DIST_SQ = 160.0D * 160.0D;

	private WaypointWorldRenderer() {
	}

	public static void renderWorldBeacons(
			MatrixStack matrices,
			WorldRenderState renderStates,
			OrderedRenderCommandQueue queue
	) {
		MinecraftClient client = MinecraftClient.getInstance();
		if (client == null || client.player == null || client.world == null || renderStates == null) {
			return;
		}
		if (client.options.hudHidden || ReturnByDeathClientController.isActive()) {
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

		String worldDim = client.world.getRegistryKey().getValue().toString();
		Vec3d camPos = camState.pos;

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
		float bob = 0.12F * MathHelper.sin((nowMs % 2800L) / 2800.0F * MathHelper.TAU);
		float pulse = 0.82F + 0.18F * MathHelper.sin((nowMs % 2000L) / 2000.0F * MathHelper.TAU);
		RenderLayer layer = RenderLayers.entityTranslucentEmissive(HOLO_WHITE_TEX);

		matrices.push();
		queue.getBatchingQueue(2).submitCustom(matrices, layer, (matEntry, vc) -> {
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
					fade = MathHelper.clamp(((float) Math.sqrt(distSq) - 1.0F) / 2.0F, 0.20F, 1.0F);
				} else if (distSq > 120.0D * 120.0D) {
					fade = MathHelper.clamp((160.0F - (float) Math.sqrt(distSq)) / 40.0F, 0.0F, 1.0F);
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
		matrices.pop();
	}

	public static void renderHud(DrawContext ctx) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc == null || mc.player == null || mc.world == null || mc.options.hudHidden) {
			return;
		}
		if (mc.currentScreen != null || ReturnByDeathClientController.isActive()) {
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

		String worldDim = mc.world.getRegistryKey().getValue().toString();
		Camera cam = mc.gameRenderer.getCamera();
		Vec3d camPos = cam.getCameraPos();
		Vec3d forward = Vec3d.fromPolar(cam.getPitch(), cam.getYaw()).normalize();
		Vec3d worldUp = new Vec3d(0.0D, 1.0D, 0.0D);
		Vec3d right = forward.crossProduct(worldUp);
		if (right.lengthSquared() < 1.0E-6D) {
			right = new Vec3d(1.0D, 0.0D, 0.0D);
		} else {
			right = right.normalize();
		}
		Vec3d up = right.crossProduct(forward).normalize();

		int sw = ctx.getScaledWindowWidth();
		int sh = ctx.getScaledWindowHeight();
		float cx = sw * 0.5F;
		float cy = sh * 0.5F;

		double fovDeg = MathHelper.clamp(SystemHologramWorldRenderer.getLastRenderedFov(), 15.0F, 155.0F);
		double focal = (sh * 0.5D) / Math.tan(Math.toRadians(fovDeg * 0.5D));
		TextRenderer tr = mc.textRenderer;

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

			float centerDistPx = MathHelper.sqrt((tx - cx) * (tx - cx) + (ty - cy) * (ty - cy));
			boolean focused = centerDistPx <= 36.0F;
			float scale = focused ? 0.84F : 0.74F;
			int baseRgb = 0xFF000000 | (wp.color & 0x00FFFFFF);
			int bgAlpha = focused ? 210 : 142;
			int borderAlpha = focused ? 225 : 145;
			int textAlpha = focused ? 255 : 210;

			String label = wp.name + " · " + distStr;
			int textW = tr.getWidth(label);
			float pillW = (textW + 14) * scale;
			float pillH = (focused ? 20.0F : 13.0F) * scale;
			float px = MathHelper.clamp(tx - pillW * 0.5F, 4.0F, sw - pillW - 4.0F);
			float py = MathHelper.clamp(ty - pillH - 5.0F, 4.0F, sh - pillH - 4.0F);

			// Diamond anchor dot at projected 3D anchor
			CrimsonTheme.drawRoundedRect(ctx, tx - 2.2F, ty - 2.2F, 4.4F, 4.4F, 2.2F,
					CrimsonTheme.withAlpha(baseRgb, borderAlpha));

			CrimsonTheme.drawRoundedRect(ctx, px, py, pillW, pillH, 3.5F,
					CrimsonTheme.withAlpha(0xFF090C14, bgAlpha));
			CrimsonTheme.drawRoundedOutline(ctx, px, py, pillW, pillH, 3.5F, 0.55F,
					CrimsonTheme.withAlpha(baseRgb, borderAlpha));
			CrimsonTheme.drawRoundedRect(ctx, px + 3.0F * scale, py + 3.0F * scale, 3.5F * scale, 7.0F * scale,
					1.5F, CrimsonTheme.withAlpha(baseRgb, textAlpha));

			ctx.getMatrices().pushMatrix();
			ctx.getMatrices().translate(px + 9.0F * scale, py + 2.6F * scale);
			ctx.getMatrices().scale(scale, scale);
			ctx.drawTextWithShadow(tr, label, 0, 0, CrimsonTheme.withAlpha(0xFFF5F8FF, textAlpha));
			if (focused) {
				String coords = ((int) Math.floor(wp.x)) + ", " + ((int) Math.floor(wp.y)) + ", " + ((int) Math.floor(wp.z));
				ctx.drawTextWithShadow(tr, coords, 0, 10, CrimsonTheme.withAlpha(baseRgb, 225));
			}
			ctx.getMatrices().popMatrix();
		}
	}

	private static void emitBox(
			MatrixStack.Entry entry,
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
			MatrixStack.Entry entry,
			VertexConsumer vc,
			float x, float y, float z,
			int argb,
			float nx, float ny, float nz
	) {
		vc.vertex(entry, x, y, z)
				.color(argb)
				.texture(0.5F, 0.5F)
				.overlay(OverlayTexture.DEFAULT_UV)
				.light(FULLBRIGHT)
				.normal(entry, nx, ny, nz);
	}
}
