package com.axell.hardcoretools.client;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.axell.hardcoretools.feature.AdaptationFeature;

import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.MathHelper;

public final class WheelClientController {
	public static final class WheelVisualState {
		public boolean equipped = false;
		public int mode = AdaptationFeature.MODE_BALANCE;
		public int totalSteps = 0;
		public float startYawDeg = 0.0F;
		public float targetYawDeg = 0.0F;
		public int animKind = AdaptationFeature.ANIM_NONE;
		public long animStartMs = 0L;
		public long animDurationMs = 750L;
	}

	public record ComputedPose(
			boolean visible,
			int mode,
			float yawDeg,
			float pitchDeg,
			float rollDeg,
			float bobOffsetPx,
			float glowIntensity
	) {
	}

	private static final Map<Integer, WheelVisualState> STATES = new ConcurrentHashMap<>();

	private WheelClientController() {
	}

	public static void clearAll() {
		STATES.clear();
	}

	public static void handleServerSync(int entityId, boolean equipped, int mode, int totalSteps, int animKind) {
		long now = System.currentTimeMillis();
		WheelVisualState ws = STATES.computeIfAbsent(entityId, k -> {
			WheelVisualState fresh = new WheelVisualState();
			fresh.startYawDeg = (totalSteps % 8) * 45.0F;
			fresh.targetYawDeg = fresh.startYawDeg;
			fresh.totalSteps = totalSteps;
			return fresh;
		});

		float currentYaw = evaluateYaw(ws, now);
		ws.equipped = equipped;
		ws.mode = mode;
		ws.totalSteps = totalSteps;

		if (!equipped) {
			ws.animKind = AdaptationFeature.ANIM_NONE;
			return;
		}

		if (animKind == AdaptationFeature.ANIM_STEP_45) {
			ws.startYawDeg = currentYaw;
			ws.targetYawDeg = snapNextNotch(currentYaw, 45.0F);
			ws.animKind = animKind;
			ws.animStartMs = now;
			ws.animDurationMs = 750L;
		} else if (animKind == AdaptationFeature.ANIM_FULL_360) {
			ws.startYawDeg = currentYaw;
			ws.targetYawDeg = snapNextNotch(currentYaw, 360.0F);
			ws.animKind = animKind;
			ws.animStartMs = now;
			ws.animDurationMs = 1250L;
		} else if (animKind == AdaptationFeature.ANIM_RAPID_720) {
			ws.startYawDeg = currentYaw;
			ws.targetYawDeg = snapNextNotch(currentYaw, 720.0F);
			ws.animKind = animKind;
			ws.animStartMs = now;
			ws.animDurationMs = 1450L;
		} else if (animKind == AdaptationFeature.ANIM_NULLIFY_PULSE) {
			ws.startYawDeg = currentYaw;
			ws.targetYawDeg = currentYaw;
			ws.animKind = animKind;
			ws.animStartMs = now;
			ws.animDurationMs = 680L;
		}
	}

	public static void syncLocalFallback(int localEntityId, boolean equipped, int mode, int totalSteps) {
		WheelVisualState ws = STATES.get(localEntityId);
		if (ws == null) {
			ws = new WheelVisualState();
			ws.equipped = equipped;
			ws.mode = mode;
			ws.totalSteps = totalSteps;
			ws.startYawDeg = (totalSteps % 8) * 45.0F;
			ws.targetYawDeg = ws.startYawDeg;
			STATES.put(localEntityId, ws);
		} else {
			ws.equipped = equipped;
			ws.mode = mode;
		}
	}

	public static ComputedPose computePose(int entityId) {
		WheelVisualState ws = STATES.get(entityId);
		MinecraftClient mc = MinecraftClient.getInstance();
		if (ws == null && mc != null && mc.player != null && mc.player.getId() == entityId) {
			ClientStateSnapshot s = ClientStateSnapshot.INSTANCE;
			if (s.wheelEquipped) {
				syncLocalFallback(entityId, true, s.adaptationMode, s.totalWheelSteps);
				ws = STATES.get(entityId);
			}
		}
		if (ws == null || !ws.equipped) {
			return new ComputedPose(false, AdaptationFeature.MODE_BALANCE, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F);
		}

		long now = System.currentTimeMillis();
		float idlePhase = ((now % 3000L) / 3000.0F) * MathHelper.TAU;
		float idlePitch = MathHelper.sin(idlePhase) * 0.85F;
		float idleRoll = MathHelper.cos(idlePhase) * 1.15F;
		float idleBobPx = (MathHelper.cos(idlePhase) - 1.0F) * 0.14F; // subtle -0.28..0 px float

		float yaw = evaluateYaw(ws, now);
		float tiltPitch = 0.0F;
		float liftPx = 0.0F;
		float glow = 0.10F + 0.04F * (0.5F + 0.5F * MathHelper.sin(idlePhase)); // clean subtle divine shimmer at idle

		long elapsed = now - ws.animStartMs;
		if (ws.animKind != AdaptationFeature.ANIM_NONE && elapsed >= 0L && elapsed <= ws.animDurationMs + 350L) {
			float totalWindow = (float) (ws.animDurationMs + 350L);
			float u = MathHelper.clamp(elapsed / totalWindow, 0.0F, 1.0F);
			// Smooth tilt & lift matching mahoraga_wheel.adapt (-12.5 deg tilt + +1.4 px lift during spin)
			if (ws.animKind != AdaptationFeature.ANIM_NULLIFY_PULSE) {
				float env = envelopeAttackHoldRelease(u, 0.14F, 0.72F);
				tiltPitch = -11.5F * env;
				liftPx = 1.25F * env;
			}
			float peakGlow = switch (ws.animKind) {
				case AdaptationFeature.ANIM_RAPID_720 -> 1.0F;
				case AdaptationFeature.ANIM_FULL_360 -> 0.96F;
				case AdaptationFeature.ANIM_STEP_45 -> 0.86F;
				case AdaptationFeature.ANIM_NULLIFY_PULSE -> 0.82F;
				default -> 0.0F;
			};
			float glowEnv = envelopeAttackHoldRelease(u, 0.10F, 0.48F);
			glow = Math.max(glow, peakGlow * glowEnv);
		}

		return new ComputedPose(
				true,
				ws.mode,
				yaw % 360.0F,
				idlePitch + tiltPitch,
				idleRoll,
				idleBobPx + liftPx,
				MathHelper.clamp(glow, 0.0F, 1.0F)
		);
	}

	private static float evaluateYaw(WheelVisualState ws, long now) {
		if (ws.animKind == AdaptationFeature.ANIM_NONE || ws.animKind == AdaptationFeature.ANIM_NULLIFY_PULSE) {
			return ws.targetYawDeg;
		}
		long elapsed = now - ws.animStartMs;
		if (elapsed <= 0L) return ws.startYawDeg;
		if (elapsed >= ws.animDurationMs) return ws.targetYawDeg;

		float t = elapsed / (float) ws.animDurationMs;
		float delta = ws.targetYawDeg - ws.startYawDeg;

		// Authentic Mahoraga heavy mechanical notch curve:
		// 0.00 -> 0.11: slight -5 deg wind-up click
		// 0.11 -> 0.62: heavy swing to +111% overshoot (+50 deg for a 45 deg turn)
		// 0.62 -> 0.82: crisp mechanical lock into 100% notch (+45 deg)
		// 0.82 -> 1.00: firm settle
		float frac;
		if (t < 0.11F) {
			float s = t / 0.11F;
			frac = -0.11F * smoothStep(s);
		} else if (t < 0.62F) {
			float s = (t - 0.11F) / 0.51F;
			frac = MathHelper.lerp(smoothStep(s), -0.11F, 1.11F);
		} else if (t < 0.82F) {
			float s = (t - 0.62F) / 0.20F;
			frac = MathHelper.lerp(smoothStep(s), 1.11F, 1.0F);
		} else {
			frac = 1.0F;
		}
		return ws.startYawDeg + delta * frac;
	}

	private static float snapNextNotch(float currentYaw, float addDegrees) {
		float snappedBase = Math.round(currentYaw / 45.0F) * 45.0F;
		return snappedBase + addDegrees;
	}

	private static float smoothStep(float x) {
		float c = MathHelper.clamp(x, 0.0F, 1.0F);
		return c * c * (3.0F - 2.0F * c);
	}

	private static float envelopeAttackHoldRelease(float u, float attackEnd, float holdEnd) {
		if (u < attackEnd) {
			return smoothStep(u / attackEnd);
		}
		if (u < holdEnd) {
			return 1.0F;
		}
		return 1.0F - smoothStep((u - holdEnd) / Math.max(0.01F, 1.0F - holdEnd));
	}
}
