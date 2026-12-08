package com.axell.voidclient.client;

import com.axell.voidclient.client.compat.GuiCompat;
import java.util.Locale;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import com.axell.voidclient.client.gui.CrimsonTheme;
import com.axell.voidclient.client.gui.GuiVectorRenderer;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;

/**
 * Hybrid Chrono-Shockwave & Astral Clockwork Client Controller for Time Stop:
 * <ul>
 *   <li><b>Freeze (0..950ms)</b>: Spatial FOV pull-in & sonic release + Dual UV Shockwave Lens Refraction
 *       + Negative Time-Rift Inversion band + Minimalist Astral Chrono Clock whose sweeping hand brakes
 *       across 3 heavy ratchets and slams dead-stop at XII (12:00) right as silver-slate Monochrome locks in,
 *       then fades 100% clean for unobstructed combat.</li>
 *   <li><b>Resume (0..720ms)</b>: Clock hand winds & whips forward as the Monochrome/Negative sphere
 *       implodes to a singularity point and shatters back into full world color alongside stacked damage burst.</li>
 * </ul>
 */
public final class TimeStopClientController {
	private static final Gson GSON = new Gson();
	private static final long FREEZE_TRANSITION_MS = 950L;
	private static final long RESUME_TRANSITION_MS = 720L;

	private static TextureTarget timestopSnapshotFbo = null;

	private static boolean active = false;
	private static boolean collapsing = false;
	private static long transitionStartMs = 0L;
	private static int stackedHits = 0;
	private static float stackedDamage = 0.0F;
	private static long lastHitPulseMs = 0L;

	private static int freezeAudioStep = 99;
	private static int resumeAudioStep = 99;
	private static int pendingFlushedHits = 0;

	private TimeStopClientController() {
	}

	public static boolean isActive() {
		return active;
	}

	/** Hits / damage stacked into the frozen world so far (the Auto Pilot reads them to know when to resume). */
	public static int getStackedHits() {
		return stackedHits;
	}

	public static float getStackedDamage() {
		return stackedDamage;
	}

	public static void reset() {
		active = false;
		collapsing = false;
		transitionStartMs = 0L;
		stackedHits = 0;
		stackedDamage = 0.0F;
		lastHitPulseMs = 0L;
		freezeAudioStep = 99;
		resumeAudioStep = 99;
		pendingFlushedHits = 0;
		TimeStopCinematicController.reset();
	}

	// =========================================================================
	// 1. Camera FOV Warp & Micro Temporal Snap Roll (hooked via GameRendererMixin)
	// =========================================================================

	public static float getFovMultiplier() {
		if (ReturnByDeathClientController.isActive()) {
			return 1.0F;
		}
		long now = System.currentTimeMillis();
		long elapsed = now - transitionStartMs;
		if (elapsed < 0L) {
			return 1.0F;
		}

		if (active && elapsed < FREEZE_TRANSITION_MS) {
			float t = elapsed / 1000.0F;
			// 0.00 -> 0.13s: sharp spatial pull-in (0.90x)
			// 0.13 -> 0.28s: sonic shockwave expansion (1.075x)
			// 0.28 -> 0.61s: tension hold -> 0.61s XII lock dip (0.985x) -> 0.85s clean 1.00x
			return sampleKeyframes(t,
					new float[]{0.00F, 0.13F, 0.28F, 0.56F, 0.62F, 0.84F, 0.95F},
					new float[]{1.00F, 0.90F, 1.075F, 1.015F, 0.982F, 1.00F, 1.00F});
		}

		if (collapsing && elapsed < RESUME_TRANSITION_MS) {
			float t = elapsed / 1000.0F;
			// 0.00 -> 0.19s: implosion pull-in (0.925x) -> 0.36s shatter release (1.055x) -> 0.72s 1.00x
			return sampleKeyframes(t,
					new float[]{0.00F, 0.19F, 0.36F, 0.62F, 0.72F},
					new float[]{1.00F, 0.925F, 1.055F, 1.00F, 1.00F});
		}

		return 1.0F;
	}

	public static float getTemporalCameraRollDegrees() {
		if (ReturnByDeathClientController.isActive()) {
			return 0.0F;
		}
		long now = System.currentTimeMillis();
		long elapsed = now - transitionStartMs;
		if (elapsed < 0L) {
			return 0.0F;
		}

		if (active && elapsed < FREEZE_TRANSITION_MS) {
			float t = elapsed / 1000.0F;
			return sampleKeyframes(t,
					new float[]{0.00F, 0.12F, 0.26F, 0.58F, 0.63F, 0.76F, 0.95F},
					new float[]{0.0F, -0.65F, 0.45F, 0.0F,  0.85F, 0.0F,  0.0F});
		}

		if (collapsing && elapsed < RESUME_TRANSITION_MS) {
			float t = elapsed / 1000.0F;
			return sampleKeyframes(t,
					new float[]{0.00F, 0.20F, 0.34F, 0.54F, 0.72F},
					new float[]{0.0F,  0.40F, -0.75F, 0.0F, 0.0F});
		}

		return 0.0F;
	}

	// =========================================================================
	// 2. Network Event Handling & Synchronized Clockwork Audio Choreography
	// =========================================================================

	public static void handleServerPayload(String json) {
		if (json == null || json.isBlank()) {
			return;
		}
		try {
			JsonObject obj = GSON.fromJson(json, JsonObject.class);
			if (obj == null) return;

			boolean newActive = obj.has("active") && obj.get("active").getAsBoolean();
			String event = obj.has("event") ? obj.get("event").getAsString() : "";
			int hits = obj.has("hits") ? obj.get("hits").getAsInt() : 0;
			float dmg = obj.has("damage") ? obj.get("damage").getAsFloat() : 0.0F;
			int casterId = obj.has("caster") ? obj.get("caster").getAsInt() : -1;

			long now = System.currentTimeMillis();
			ClientStateSnapshot.INSTANCE.timeStopActive = newActive;

			if ("windup".equals(event)) {
				// Finger-snap wind-up: cinematic camera + gesture; the world freezes on the snap.
				TimeStopCinematicController.onWindup(casterId);
				return;
			} else if ("resume_windup".equals(event)) {
				// Same finger-snap cinematic as the freeze; time restarts on the snap ("resume" packet).
				TimeStopCinematicController.onResumeWindup(casterId);
				return;
			} else if ("windup_cancel".equals(event)) {
				TimeStopCinematicController.onWindupCancel();
				return;
			} else if ("freeze".equals(event)) {
				active = true;
				collapsing = false;
				transitionStartMs = now;
				stackedHits = 0;
				stackedDamage = 0.0F;
				freezeAudioStep = 0;
				resumeAudioStep = 99;

				// 0ms Impact: Sub-bass drop + temporal rift ignition
				playSound("block.respawn_anchor.deplete", 0.50F, 0.95F);
				playSound("block.end_portal_frame.fill", 0.50F, 0.74F);
				playSound("entity.warden.sonic_boom", 0.50F, 0.22F);
			} else if ("hit".equals(event)) {
				active = true;
				stackedHits = hits;
				stackedDamage = dmg;
				lastHitPulseMs = now;

				float comboPitch = Math.min(1.45F, 0.74F + hits * 0.045F);
				playSound("block.amethyst_cluster.hit", comboPitch, 0.68F);
				playSound("entity.player.attack.crit", 0.68F, 0.48F);
			} else if ("resume".equals(event)) {
				active = false;
				collapsing = true;
				transitionStartMs = now;
				pendingFlushedHits = hits;
				stackedHits = 0;
				stackedDamage = 0.0F;
				freezeAudioStep = 99;
				resumeAudioStep = 0;

				// 0ms Resume: First winding clockwork tick
				playSound("ui.button.click", 0.78F, 0.55F);
				TimeStopCinematicController.onResume(casterId);
			} else if ("sync".equals(event)) {
				active = newActive;
				collapsing = false;
				transitionStartMs = newActive ? (now - FREEZE_TRANSITION_MS - 100L) : 0L;
				stackedHits = hits;
				stackedDamage = dmg;
			}
		} catch (Exception ignored) {
		}
	}

	public static void onClientTick(Minecraft client) {
		TimeStopCinematicController.onClientTick(client);
		if (client == null || client.player == null) {
			return;
		}
		long now = System.currentTimeMillis();

		// Freeze: 3-ratchet braking clock ticks aligned to 220ms, 410ms, and 610ms (12:00 Dead-Stop Lock!)
		if (active && freezeAudioStep < 3) {
			long elapsed = now - transitionStartMs;
			if (freezeAudioStep == 0 && elapsed >= 210L) {
				freezeAudioStep = 1;
				playSound("ui.button.click", 1.48F, 0.56F);
				playSound("block.amethyst_block.chime", 1.32F, 0.45F);
			} else if (freezeAudioStep == 1 && elapsed >= 405L) {
				freezeAudioStep = 2;
				playSound("ui.button.click", 1.00F, 0.56F);
			} else if (freezeAudioStep == 2 && elapsed >= 605L) {
				freezeAudioStep = 3;
				playSound("ui.button.click", 0.55F, 0.65F);
				playSound("block.iron_trapdoor.close", 1.85F, 0.25F);
				playSound("block.beacon.deactivate", 0.56F, 0.88F);
			}
		}

		// Resume: Accelerating clockwork ticks -> Singularity Shatter & Stacked Damage Release!
		if (collapsing && resumeAudioStep < 3) {
			long elapsed = now - transitionStartMs;
			if (resumeAudioStep == 0 && elapsed >= 110L) {
				resumeAudioStep = 1;
				playSound("ui.button.click", 1.18F, 0.55F);
			} else if (resumeAudioStep == 1 && elapsed >= 220L) {
				resumeAudioStep = 2;
				playSound("ui.button.click", 1.64F, 0.58F);
				playSound("block.beacon.activate", 1.38F, 0.90F);
				playSound("block.amethyst_cluster.break", 0.92F, 0.85F);
				playSound("block.respawn_anchor.charge", 1.32F, 0.72F);
				if (pendingFlushedHits > 0) {
					playSound("entity.player.attack.knockback", 0.82F, 0.92F);
					pendingFlushedHits = 0;
				}
			} else if (resumeAudioStep == 2 && elapsed >= RESUME_TRANSITION_MS) {
				resumeAudioStep = 3;
				collapsing = false;
			}
		} else if (collapsing && (now - transitionStartMs) >= RESUME_TRANSITION_MS) {
			collapsing = false;
		}
	}

	// =========================================================================
	// 3. Full-Screen GLSL Shockwave + Minimalist Astral Chrono Clock + Clean HUD
	// =========================================================================

	public static void renderTimeStopHud(GuiGraphics ctx, DeltaTracker tickCounter) {
		if (ReturnByDeathClientController.isActive()) {
			return;
		}
		if (!active && !collapsing) {
			return;
		}

		Minecraft mc = Minecraft.getInstance();
		if (mc == null || mc.level == null) {
			return;
		}

		int sw = mc.getWindow().getGuiScaledWidth();
		int sh = mc.getWindow().getGuiScaledHeight();
		if (sw <= 0 || sh <= 0) {
			return;
		}

		long now = System.currentTimeMillis();
		long elapsed = Math.max(0L, now - transitionStartMs);

		float waveFrac;
		float monoFrac;
		float warpStrength;
		float masterAlpha = 1.0F;

		if (active) {
			if (elapsed < FREEZE_TRANSITION_MS) {
				float t = elapsed / 1000.0F;
				// Leading Negative Shockwave blasts past corners quickly (0..0.52s)
				waveFrac = sampleKeyframes(t,
						new float[]{0.00F, 0.09F, 0.34F, 0.54F, 0.95F},
						new float[]{0.00F, 0.22F, 0.86F, 1.00F, 1.00F});
				// Trailing Monochrome Wave locks world in synchronization with the 0.61s XII clock slam!
				monoFrac = sampleKeyframes(t,
						new float[]{0.00F, 0.14F, 0.42F, 0.63F, 0.95F},
						new float[]{0.00F, 0.04F, 0.56F, 1.00F, 1.00F});
				// Full UV refraction & RGB split during shockwave, settling to 0.00 for crystal-clear combat!
				warpStrength = sampleKeyframes(t,
						new float[]{0.00F, 0.08F, 0.52F, 0.63F, 0.92F, 0.95F},
						new float[]{0.65F, 1.00F, 0.92F, 0.78F, 0.00F, 0.00F});
			} else {
				waveFrac = 1.0F;
				monoFrac = 1.0F;
				// Subtle micro-pulse on stacked hit without ever blurring crosshair
				long sinceHit = now - lastHitPulseMs;
				warpStrength = (sinceHit >= 0L && sinceHit < 160L)
						? (0.14F * (1.0F - (sinceHit / 160.0F)))
						: 0.0F;
			}
		} else {
			if (elapsed >= RESUME_TRANSITION_MS) {
				collapsing = false;
				return;
			}
			float t = elapsed / 1000.0F;
			// Implosion: Monochrome collapses first (0..0.46s), Negative rim trails right into center (0..0.52s)
			monoFrac = sampleKeyframes(t,
					new float[]{0.00F, 0.16F, 0.46F, 0.72F},
					new float[]{1.00F, 0.74F, 0.00F, 0.00F});
			waveFrac = sampleKeyframes(t,
					new float[]{0.00F, 0.18F, 0.52F, 0.72F},
					new float[]{1.00F, 0.88F, 0.00F, 0.00F});
			warpStrength = sampleKeyframes(t,
					new float[]{0.00F, 0.12F, 0.44F, 0.64F, 0.72F},
					new float[]{0.45F, 0.95F, 1.00F, 0.20F, 0.00F});
			masterAlpha = (t < 0.54F) ? 1.0F : Math.max(0.0F, 1.0F - ((t - 0.54F) / 0.18F));
		}

		// 1. Render Full-Screen GLSL Dual-Shockwave + Negative Rift + Clean Monochrome Composite
		renderWorldShaderComposite(ctx, mc, sw, sh, waveFrac, monoFrac, warpStrength, masterAlpha);

		// 2. Render Minimalist Astral Chrono Clock & Starburst ONLY during Freeze/Resume Transition!
		if (active && elapsed < FREEZE_TRANSITION_MS) {
			renderFreezeChronoClock(ctx, sw, sh, elapsed / 1000.0F);
		} else if (!active && collapsing && elapsed < RESUME_TRANSITION_MS) {
			renderResumeChronoClock(ctx, sw, sh, elapsed / 1000.0F);
		}

		// 3. Sleek Top-Center Frozen Status + Stacked Damage Pill (Clean Combat Mode)
		if (active) {
			ctx.fillGradient(0, 0, sw, 20, 0x3C05070B, 0x0005070B);
			ctx.fillGradient(0, sh - 20, sw, sh, 0x0005070B, 0x3C05070B);

			String statusText = stackedHits > 0
					? String.format(Locale.ROOT, "⏸ TIME STOPPED  ·  ⚔ %d %s (%.1f DMG)",
							stackedHits, stackedHits == 1 ? "Hit" : "Hits", stackedDamage)
					: "⏸ TIME STOPPED";

			long sinceHit = now - lastHitPulseMs;
			float hitGlow = (sinceHit >= 0L && sinceHit < 260L) ? (1.0F - (sinceHit / 260.0F)) : 0.0F;

			int textW = mc.font.width(statusText);
			int pillW = textW + 16;
			int pillH = 15;
			int pillX = (sw - pillW) / 2;
			int pillY = 8;

			int borderCol = stackedHits > 0
					? CrimsonTheme.lerpColor(0xFFB8D4F0, CrimsonTheme.GOLD, 0.45F + 0.55F * hitGlow)
					: 0xFF94A3B8;
			CrimsonTheme.drawRoundedRect(ctx, pillX, pillY, pillW, pillH, 4.5F, 0xCC090B10);
			CrimsonTheme.drawRoundedOutline(ctx, pillX, pillY, pillW, pillH, 4.5F, 0.55F, borderCol);
			ctx.drawString(mc.font, statusText, pillX + 8, pillY + 4,
					stackedHits > 0 ? (hitGlow > 0.2F ? CrimsonTheme.GOLD : 0xFFE2E8F0) : 0xFFE2E8F0);
		}
	}

	private static void renderWorldShaderComposite(
			GuiGraphics ctx,
			Minecraft mc,
			int sw,
			int sh,
			float waveFrac,
			float monoFrac,
			float warpStrength,
			float masterAlpha
	) {
		if (masterAlpha <= 0.004F || (waveFrac <= 0.002F && monoFrac <= 0.002F)) {
			return;
		}

		RenderTarget mainFbo = mc.getMainRenderTarget();
		boolean drewShader = false;

		if (mainFbo != null && mainFbo.width > 0 && mainFbo.height > 0) {
			try {
				int fbW = mainFbo.width;
				int fbH = mainFbo.height;
				if (timestopSnapshotFbo == null) {
					timestopSnapshotFbo = new TextureTarget("void_client_timestop_warp", fbW, fbH, false);
				} else if (timestopSnapshotFbo.width != fbW || timestopSnapshotFbo.height != fbH) {
					timestopSnapshotFbo.resize(fbW, fbH);
				}

				GpuTexture srcTex = mainFbo.getColorTexture();
				GpuTexture dstTex = timestopSnapshotFbo.getColorTexture();
				GpuTextureView dstView = timestopSnapshotFbo.getColorTextureView();
				if (srcTex != null && dstTex != null && dstView != null) {
					RenderSystem.getDevice().createCommandEncoder()
							.copyTextureToTexture(srcTex, dstTex, 0, 0, 0, 0, 0, fbW, fbH);

					TextureSetup texSetup = GuiCompat.singleTextureLinear(dstTex, dstView);

					int rByte = Mth.clamp(Math.round(waveFrac * 255.0F), 0, 255);
					int gByte = Mth.clamp(Math.round(monoFrac * 255.0F), 0, 255);
					int bByte = Mth.clamp(Math.round(warpStrength * 255.0F), 0, 255);
					int aByte = Mth.clamp(Math.round(masterAlpha * 255.0F), 0, 255);
					int packedParams = ARGB.color(aByte, rByte, gByte, bByte);

					GuiVectorRenderer.submitTexturedQuad(
							ctx,
							GuiVectorRenderer.TIMESTOP_WARP,
							texSetup,
							0.0F, 0.0F, (float) sw, (float) sh,
							0.0F, 1.0F, 1.0F, 0.0F,
							packedParams
					);
					drewShader = true;
				}
			} catch (Exception ignored) {
			}
		}

		if (!drewShader) {
			ReturnByDeathClientController.renderGrayscaleWorldCircle(ctx, sw, sh, monoFrac * 1.10F);
		}
	}

	private static void renderFreezeChronoClock(GuiGraphics ctx, int sw, int sh, float tSec) {
		float cx = sw * 0.5F;
		float cy = sh * 0.5F;
		float minDim = Math.min(sw, sh);

		// Alpha: crisp fade-in (0..0.11s), luminous hold through 0.61s XII slam, clean 0% fade-out by 0.95s!
		float clockAlpha = sampleKeyframes(tSec,
				new float[]{0.00F, 0.11F, 0.65F, 0.94F, 0.95F},
				new float[]{0.00F, 0.88F, 0.92F, 0.00F, 0.00F});

		float scale = sampleKeyframes(tSec,
				new float[]{0.00F, 0.14F, 0.60F, 0.63F, 0.72F, 0.95F},
				new float[]{0.78F, 1.00F, 1.00F, 1.035F, 1.00F, 1.06F});

		// Minute Hand sweeps clockwise -> 3 heavy braking ratchets -> DEAD-STOP at 270 deg (12:00 / XII straight UP!)
		float minuteDeg = sampleKeyframes(tSec,
				new float[]{0.00F, 0.22F, 0.27F, 0.36F, 0.41F, 0.47F, 0.56F, 0.61F, 0.65F, 0.70F, 0.95F},
				new float[]{-25.0F, 202.0F, 196.0F, 198.0F, 240.0F, 236.0F, 238.0F, 273.2F, 268.8F, 270.0F, 270.0F});
		float hourDeg = 135.0F + (minuteDeg + 25.0F) * 0.12F;

		drawAstralClockDial(ctx, cx, cy, minDim * 0.245F * scale, minuteDeg, hourDeg, clockAlpha);

		// At 0.61s (12:00 Dead-Stop Lock!): crisp golden-white 4-point Chrono Starburst + Expanding Hairline Shock-Ring!
		if (tSec >= 0.58F && tSec <= 0.92F) {
			float lockU = (tSec - 0.58F) / 0.34F;
			float burstAlpha = (float) Math.sin(Math.min(1.0F, lockU * 1.35F) * Math.PI) * (1.0F - lockU * 0.45F);
			float ringRadius = minDim * (0.245F + lockU * 0.46F);
			int ringA = Mth.clamp(Math.round(burstAlpha * 165.0F), 0, 255);
			if (ringA > 3) {
				GuiVectorRenderer.drawAnnulusRing(ctx, true, cx, cy,
						Math.max(0.0F, ringRadius - 2.2F), ringRadius + 2.2F, 72,
						(ringA << 24) | 0xFDE68A, 0x00FDE68A);
			}
			// Lock flash right at the XII marker (top of dial) & center pivot
			float xiiY = cy - minDim * 0.245F * scale;
			drawFourPointStar(ctx, cx, xiiY, 16.0F * (1.0F - lockU * 0.4F), 2.2F, burstAlpha * 0.95F, 0xFFFDE68A);
			drawFourPointStar(ctx, cx, cy, 22.0F * (1.0F - lockU * 0.35F), 2.5F, burstAlpha * 0.85F, 0xFFE0F2FE);
		}
	}

	private static void renderResumeChronoClock(GuiGraphics ctx, int sw, int sh, float tSec) {
		float cx = sw * 0.5F;
		float cy = sh * 0.5F;
		float minDim = Math.min(sw, sh);

		float clockAlpha = sampleKeyframes(tSec,
				new float[]{0.00F, 0.08F, 0.36F, 0.56F, 0.72F},
				new float[]{0.00F, 0.82F, 0.78F, 0.00F, 0.00F});
		float scale = sampleKeyframes(tSec,
				new float[]{0.00F, 0.18F, 0.48F, 0.72F},
				new float[]{1.00F, 0.95F, 0.62F, 0.40F});

		// Starts at 270 deg (12:00), ticks twice, then whips rapidly clockwise as time resumes!
		float minuteDeg = sampleKeyframes(tSec,
				new float[]{0.00F, 0.10F, 0.14F, 0.21F, 0.25F, 0.56F, 0.72F},
				new float[]{270.0F, 288.0F, 286.0F, 316.0F, 314.0F, 635.0F, 720.0F});
		float hourDeg = 170.0F + (minuteDeg - 270.0F) * 0.15F;

		if (clockAlpha > 0.02F) {
			drawAstralClockDial(ctx, cx, cy, minDim * 0.245F * scale, minuteDeg, hourDeg, clockAlpha);
		}

		// Singularity Shatter Burst (0.34s .. 0.70s) as natural color erupts back!
		if (tSec >= 0.34F && tSec <= 0.70F) {
			float shatU = (tSec - 0.34F) / 0.36F;
			float burstA = (float) Math.sin(shatU * Math.PI);
			float outR = minDim * (0.04F + shatU * 0.62F);
			int ringAlpha = Mth.clamp(Math.round(burstA * 175.0F), 0, 255);
			if (ringAlpha > 3) {
				GuiVectorRenderer.drawAnnulusRing(ctx, true, cx, cy,
						Math.max(0.0F, outR - 3.0F), outR + 3.0F, 72,
						(ringAlpha << 24) | 0xBAE6FD, 0x00FDE68A);
			}
			drawFourPointStar(ctx, cx, cy, 28.0F * (1.0F - shatU * 0.35F), 3.0F, burstA, 0xFFFDE68A);
		}
	}

	private static void drawAstralClockDial(
			GuiGraphics ctx,
			float cx,
			float cy,
			float radius,
			float minuteDeg,
			float hourDeg,
			float alpha
	) {
		if (alpha <= 0.01F || radius <= 6.0F) {
			return;
		}
		int aRim = Mth.clamp(Math.round(alpha * 168.0F), 0, 255);
		int aGlow = Mth.clamp(Math.round(alpha * 64.0F), 0, 255);
		int aSub = Mth.clamp(Math.round(alpha * 95.0F), 0, 255);
		int aHand = Mth.clamp(Math.round(alpha * 232.0F), 0, 255);

		int colIce = (aRim << 24) | 0xE2E8F0;
		int colGold = (aRim << 24) | 0xFDE68A;
		int colGlow = (aGlow << 24) | 0x93C5FD;
		int colSub = (aSub << 24) | 0xCBD5E1;

		// 1. Soft outer additive halo + hairline outer & inner escapement rings
		GuiVectorRenderer.drawAnnulusRing(ctx, true, cx, cy, radius - 4.5F, radius, 72, 0x0093C5FD, colGlow);
		GuiVectorRenderer.drawAnnulusRing(ctx, true, cx, cy, radius, radius + 4.5F, 72, colGlow, 0x0093C5FD);
		GuiVectorRenderer.drawAnnulusRing(ctx, true, cx, cy, radius - 0.85F, radius + 0.85F, 80, colIce, colIce);

		float innerR = radius * 0.58F;
		GuiVectorRenderer.drawAnnulusRing(ctx, true, cx, cy, innerR - 0.55F, innerR + 0.55F, 64, colSub, colSub);

		// 2. 48 precision chrono ticks + 12 hour marks (4 cardinal gold lances at XII, III, VI, IX)
		float bound = radius + 8.0F;
		GuiVectorRenderer.submitQuads(ctx, true, cx - bound, cy - bound, cx + bound, cy + bound, (vc, pose) -> {
			for (int i = 0; i < 48; i++) {
				double rad = (i * Math.PI * 2.0D) / 48.0D - (Math.PI * 0.5D);
				float cos = (float) Math.cos(rad);
				float sin = (float) Math.sin(rad);

				boolean isCardinal = (i % 12 == 0);
				boolean isHour = (i % 4 == 0);
				float rOuter = isCardinal ? (radius + 3.2F) : (radius - 1.2F);
				float rInner = isCardinal ? (radius - 10.5F) : (isHour ? (radius - 6.8F) : (radius - 3.4F));
				float halfW = isCardinal ? 1.35F : (isHour ? 0.85F : 0.45F);
				int c = isCardinal ? colGold : (isHour ? colIce : colSub);

				float ox = -sin * halfW;
				float oy = cos * halfW;
				float x0 = cx + cos * rInner, y0 = cy + sin * rInner;
				float x1 = cx + cos * rOuter, y1 = cy + sin * rOuter;
				GuiVectorRenderer.putQuad(vc, pose,
						x0 - ox, y0 - oy, c,
						x0 + ox, y0 + oy, c,
						x1 + ox, y1 + oy, c,
						x1 - ox, y1 - oy, c);
			}
		});

		// 3. Hour Hand (warm chrono gold) + Long Sweeping Minute Hand (ice-white + gold tip & counterweight tail)
		drawClockHand(ctx, cx, cy, hourDeg, -radius * 0.12F, radius * 0.50F, 1.9F, 0.65F,
				(aHand << 24) | 0xFCD34D, (aHand << 24) | 0xFEF08A);
		drawClockHand(ctx, cx, cy, minuteDeg, -radius * 0.18F, radius * 0.90F, 1.65F, 0.45F,
				(aHand << 24) | 0xF8FAFC, (aHand << 24) | 0xFDE68A);

		// 4. Crisp Center Escapement Jewel Pivot
		GuiVectorRenderer.drawRadialDisc(ctx, true, cx, cy, 4.2F, 20, (aHand << 24) | 0xFFFBEB, 0x00FDE68A);
		GuiVectorRenderer.drawAnnulusRing(ctx, true, cx, cy, 1.6F, 2.8F, 24, colGold, colGold);
	}

	private static void drawClockHand(
			GuiGraphics ctx,
			float cx,
			float cy,
			float angleDeg,
			float tailOffset,
			float tipLength,
			float baseHalfWidth,
			float tipHalfWidth,
			int baseCol,
			int tipCol
	) {
		double rad = angleDeg * (Math.PI / 180.0D);
		float cos = (float) Math.cos(rad);
		float sin = (float) Math.sin(rad);
		float px = -sin;
		float py = cos;

		float x0 = cx + cos * tailOffset;
		float y0 = cy + sin * tailOffset;
		float x1 = cx + cos * tipLength;
		float y1 = cy + sin * tipLength;

		float pad = Math.max(baseHalfWidth, tipHalfWidth) + 2.0F;
		float minX = Math.min(x0, x1) - pad;
		float minY = Math.min(y0, y1) - pad;
		float maxX = Math.max(x0, x1) + pad;
		float maxY = Math.max(y0, y1) + pad;

		GuiVectorRenderer.submitQuads(ctx, true, minX, minY, maxX, maxY, (vc, pose) ->
				GuiVectorRenderer.putQuad(vc, pose,
						x0 - px * baseHalfWidth, y0 - py * baseHalfWidth, baseCol,
						x0 + px * baseHalfWidth, y0 + py * baseHalfWidth, baseCol,
						x1 + px * tipHalfWidth,  y1 + py * tipHalfWidth,  tipCol,
						x1 - px * tipHalfWidth,  y1 - py * tipHalfWidth,  tipCol)
		);
	}

	private static void drawFourPointStar(
			GuiGraphics ctx,
			float cx,
			float cy,
			float armLen,
			float halfWidth,
			float alpha,
			int rgb
	) {
		int aCenter = Mth.clamp(Math.round(alpha * 230.0F), 0, 255);
		if (aCenter <= 3 || armLen <= 1.0F) {
			return;
		}
		int colCenter = (aCenter << 24) | (rgb & 0xFFFFFF);
		int colTip = rgb & 0x00FFFFFF;

		GuiVectorRenderer.submitQuads(ctx, true, cx - armLen - 1.0F, cy - armLen - 1.0F,
				cx + armLen + 1.0F, cy + armLen + 1.0F, (vc, pose) -> {
					// Horizontal tapered lances (bright center -> zero-alpha needle tips)
					GuiVectorRenderer.putTriangle(vc, pose,
							cx, cy - halfWidth, colCenter,
							cx, cy + halfWidth, colCenter,
							cx - armLen, cy, colTip);
					GuiVectorRenderer.putTriangle(vc, pose,
							cx, cy - halfWidth, colCenter,
							cx + armLen, cy, colTip,
							cx, cy + halfWidth, colCenter);
					// Vertical tapered lances
					GuiVectorRenderer.putTriangle(vc, pose,
							cx - halfWidth, cy, colCenter,
							cx + halfWidth, cy, colCenter,
							cx, cy - armLen, colTip);
					GuiVectorRenderer.putTriangle(vc, pose,
							cx - halfWidth, cy, colCenter,
							cx, cy + armLen, colTip,
							cx + halfWidth, cy, colCenter);
				});
	}

	private static float sampleKeyframes(float t, float[] times, float[] values) {
		if (t <= times[0]) return values[0];
		int last = times.length - 1;
		if (t >= times[last]) return values[last];
		for (int i = 0; i < last; i++) {
			float t0 = times[i];
			float t1 = times[i + 1];
			if (t >= t0 && t <= t1) {
				float u = Mth.clamp((t - t0) / Math.max(1.0E-4F, t1 - t0), 0.0F, 1.0F);
				float smooth = u * u * (3.0F - 2.0F * u);
				return Mth.lerp(smooth, values[i], values[i + 1]);
			}
		}
		return values[last];
	}

	private static void playSound(String vanillaPath, float pitch, float volume) {
		try {
			Minecraft mc = Minecraft.getInstance();
			if (mc == null) return;
			SoundEvent ev = BuiltInRegistries.SOUND_EVENT.getValue(Identifier.withDefaultNamespace(vanillaPath));
			if (ev != null) {
				mc.getSoundManager().play(SimpleSoundInstance.forUI(ev, pitch, volume));
			}
		} catch (Exception ignored) {
		}
	}
}
