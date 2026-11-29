package com.axell.hardcoretools.client;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.axell.hardcoretools.feature.AdaptationFeature;

import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.MathHelper;

/**
 * Evaluates the exact keyframe curves of {@code mahoraga_wheel.animation.json} and {@code v.glow}
 * ramp of {@code wheel_of_adaptation_full.json} / {@code xvoid_wheel.render_controllers.json}:
 * <ul>
 *   <li>{@code ANIM_FIRST} (3.95s): 6 jammed creaks (0..2.0s) -> full break-free spin (2.0..3.95s)</li>
 *   <li>{@code ANIM_SPIN}  (2.00s): -10 deg wind-up -> +405 deg smooth turn & click</li>
 *   <li>{@code ANIM_FAST}  (0.85s): rapid -8 -> +410 -> +405 deg snap turn</li>
 *   <li>{@code ANIM_FULL}  (3.80s): 3-ratchet golden buildup -> 1.875s explosive lock-in snap & v.glow=1.0</li>
 *   <li>{@code ANIM_REACT} (1.25s): -15 deg recoil + +8 deg hub deflection & golden nullify flash</li>
 *   <li>{@code ANIM_STEP}  (0.75s): -5 -> +50 -> +45 deg mechanical notch click</li>
 * </ul>
 */
public final class WheelClientController {
	public static final class WheelVisualState {
		public boolean equipped = false;
		public int mode = AdaptationFeature.MODE_BALANCE;
		public int totalSteps = 0;
		public float baseYawDeg = 0.0F;
		public float endYawDeg = 0.0F;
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
			float liftPx,
			float glowIntensity,
			float scaleBoost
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
			fresh.baseYawDeg = (totalSteps % 8) * 45.0F;
			fresh.endYawDeg = fresh.baseYawDeg;
			fresh.totalSteps = totalSteps;
			return fresh;
		});

		float currentYaw = currentRestingOrAnimatedYaw(ws, now);
		ws.equipped = equipped;
		ws.mode = mode;
		ws.totalSteps = totalSteps;

		if (!equipped) {
			ws.animKind = AdaptationFeature.ANIM_NONE;
			return;
		}
		if (animKind == AdaptationFeature.ANIM_NONE) {
			return;
		}

		float snappedStart = Math.round(currentYaw / 45.0F) * 45.0F;
		ws.baseYawDeg = snappedStart;
		ws.animKind = animKind;
		ws.animStartMs = now;

		switch (animKind) {
			case AdaptationFeature.ANIM_FIRST -> {
				ws.animDurationMs = 3950L;
				ws.endYawDeg = snappedStart + 405.0F;
			}
			case AdaptationFeature.ANIM_SPIN -> {
				ws.animDurationMs = 2000L;
				ws.endYawDeg = snappedStart + 405.0F;
			}
			case AdaptationFeature.ANIM_FAST -> {
				ws.animDurationMs = 850L;
				ws.endYawDeg = snappedStart + 405.0F;
			}
			case AdaptationFeature.ANIM_FULL -> {
				ws.animDurationMs = 3800L;
				ws.endYawDeg = snappedStart + 360.0F;
			}
			case AdaptationFeature.ANIM_REACT -> {
				ws.animDurationMs = 1250L;
				ws.endYawDeg = snappedStart;
			}
			case AdaptationFeature.ANIM_STEP -> {
				ws.animDurationMs = 750L;
				ws.endYawDeg = snappedStart + 45.0F;
			}
			default -> {
				ws.animDurationMs = 750L;
				ws.endYawDeg = snappedStart;
			}
		}
	}

	public static void syncLocalFallback(int localEntityId, boolean equipped, int mode, int totalSteps) {
		WheelVisualState ws = STATES.get(localEntityId);
		if (ws == null) {
			ws = new WheelVisualState();
			ws.equipped = equipped;
			ws.mode = mode;
			ws.totalSteps = totalSteps;
			ws.baseYawDeg = (totalSteps % 8) * 45.0F;
			ws.endYawDeg = ws.baseYawDeg;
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
			return new ComputedPose(false, AdaptationFeature.MODE_BALANCE, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 1.0F);
		}

		long now = System.currentTimeMillis();
		// mahoraga_wheel.idle (3.0s loop)
		float idlePhase = ((now % 3000L) / 3000.0F) * MathHelper.TAU;
		float idlePitch = MathHelper.sin(idlePhase) * 0.75F;
		float idleRoll = MathHelper.cos(idlePhase) * 1.125F;
		float idleLiftPx = (MathHelper.cos(idlePhase) - 1.0F) * 0.125F; // -0.25 .. 0 px

		long elapsedMs = now - ws.animStartMs;
		if (ws.animKind == AdaptationFeature.ANIM_NONE || elapsedMs < 0L || elapsedMs >= ws.animDurationMs) {
			return new ComputedPose(
					true,
					ws.mode,
					positiveMod360(ws.endYawDeg),
					idlePitch,
					idleRoll,
					idleLiftPx,
					0.0F,
					1.0F
			);
		}

		float tSec = elapsedMs / 1000.0F;
		float yawOffset = 0.0F;
		float animPitch = 0.0F;
		float animRoll = 0.0F;
		float animLiftPx = 0.0F;
		float glow = 0.0F;
		float scaleBoost = 1.0F;

		switch (ws.animKind) {
			case AdaptationFeature.ANIM_FIRST -> {
				// 3.95s: 6 jammed creaks (0..2.0s) -> sudden break-free 405-deg spin (2.0..3.95s)
				float mountEnv = envelopeSec(tSec, 0.25F, 3.55F, 3.95F);
				animPitch = -12.5F * mountEnv;
				animLiftPx = 1.5F * mountEnv;

				if (tSec < 2.00F) {
					yawOffset = sampleKeyframes(tSec,
							new float[]{0.0F, 0.25F, 0.42F, 0.67F, 0.92F, 1.17F, 1.38F, 1.58F, 1.75F, 1.92F, 2.00F},
							new float[]{0.0F, 4.5F,  -5.0F, 0.0F,  6.0F,  -4.0F, 0.0F,  5.5F,  -6.0F, 3.0F,  -8.0F});
					float creakPulse = Math.abs(yawOffset) / 6.0F;
					glow = 0.22F + 0.42F * creakPulse + 0.18F * (tSec / 2.0F);
				} else {
					float u = (tSec - 2.00F) / 1.95F;
					if (u < 0.74F) {
						yawOffset = MathHelper.lerp(smoothStep(u / 0.74F), -8.0F, 413.0F);
					} else if (u < 0.90F) {
						yawOffset = MathHelper.lerp(smoothStep((u - 0.74F) / 0.16F), 413.0F, 405.0F);
					} else {
						yawOffset = 405.0F;
					}
					glow = (tSec < 3.45F) ? 0.96F : Math.max(0.0F, 0.96F * (3.95F - tSec) / 0.50F);
					scaleBoost = 1.0F + 0.035F * envelopeSec(tSec - 2.0F, 0.12F, 1.25F, 1.85F);
				}
			}

			case AdaptationFeature.ANIM_SPIN -> {
				// 2.00s: -12.5 deg tilt, +1.5px lift, -10 deg wind-up -> +412 -> +405 deg settle
				float mountEnv = envelopeSec(tSec, 0.28F, 1.67F, 2.00F);
				animPitch = -12.5F * mountEnv;
				animLiftPx = 1.5F * mountEnv;
				yawOffset = sampleKeyframes(tSec,
						new float[]{0.00F, 0.21F, 1.52F, 1.76F, 2.00F},
						new float[]{0.0F,  -10.0F, 413.0F, 405.0F, 405.0F});
				glow = 0.90F * envelopeSec(tSec, 0.18F, 1.58F, 2.00F);
				scaleBoost = 1.0F + 0.025F * mountEnv;
			}

			case AdaptationFeature.ANIM_FAST -> {
				// 0.85s: rapid -8 -> +412 -> +405 deg snap spin
				float mountEnv = envelopeSec(tSec, 0.10F, 0.65F, 0.85F);
				animPitch = -13.5F * mountEnv;
				animLiftPx = 1.6F * mountEnv;
				yawOffset = sampleKeyframes(tSec,
						new float[]{0.00F, 0.10F, 0.62F, 0.76F, 0.85F},
						new float[]{0.0F,  -8.0F, 412.0F, 405.0F, 405.0F});
				glow = 0.94F * envelopeSec(tSec, 0.08F, 0.62F, 0.85F);
				scaleBoost = 1.0F + 0.03F * mountEnv;
			}

			case AdaptationFeature.ANIM_FULL -> {
				// 3.80s: exact wheel_of_adaptation_full.json + mahoraga_wheel.adapt_full!
				// 0..1.875s: 3-ratchet golden buildup -> 1.875s explosive lock-in snap & v.glow=1.0!
				animPitch = sampleKeyframes(tSec,
						new float[]{0.00F, 0.35F, 1.80F, 1.90F, 2.15F, 3.40F, 3.80F},
						new float[]{0.0F, -12.5F, -12.5F, -18.0F, -12.5F, -11.0F, 0.0F});
				animRoll = sampleKeyframes(tSec,
						new float[]{0.00F, 1.82F, 1.90F, 2.06F, 2.25F, 3.80F},
						new float[]{0.0F,  0.0F,  4.8F,  -2.4F, 0.0F,  0.0F});
				animLiftPx = sampleKeyframes(tSec,
						new float[]{0.00F, 0.35F, 1.82F, 1.92F, 2.20F, 3.40F, 3.80F},
						new float[]{0.0F,  1.8F,  2.0F,  2.8F,  2.0F,  1.6F,  0.0F});
				yawOffset = sampleKeyframes(tSec,
						new float[]{0.00F, 0.45F, 0.58F, 0.72F, 0.96F, 1.08F, 1.24F, 1.44F, 1.56F, 1.72F, 1.88F, 2.02F, 2.18F, 3.80F},
						new float[]{0.0F,  0.0F,  6.0F,  0.0F,  0.0F,  10.5F, 0.0F,  0.0F,  15.0F, -8.0F, 369.0F, 356.0F, 360.0F, 360.0F});

				if (tSec < 1.875F) {
					glow = (tSec / 1.875F) * 0.78F;
				} else if (tSec < 2.15F) {
					glow = 1.00F;
					scaleBoost = 1.06F;
				} else if (tSec < 3.40F) {
					glow = 0.92F;
					scaleBoost = 1.025F;
				} else {
					glow = Math.max(0.0F, 0.92F * (3.80F - tSec) / 0.40F);
				}
			}

			case AdaptationFeature.ANIM_REACT -> {
				// 1.25s: mahoraga_wheel.adapt_fx nullify recoil + bright golden shield flash!
				animPitch = sampleKeyframes(tSec,
						new float[]{0.00F, 0.09F, 0.24F, 0.55F, 1.25F},
						new float[]{0.0F, -15.5F, -11.5F, -8.0F, 0.0F});
				animRoll = sampleKeyframes(tSec,
						new float[]{0.00F, 0.08F, 0.22F, 0.42F, 1.25F},
						new float[]{0.0F,  3.2F,  -1.8F, 0.0F,  0.0F});
				animLiftPx = 1.45F * envelopeSec(tSec, 0.07F, 0.48F, 1.25F);
				yawOffset = sampleKeyframes(tSec,
						new float[]{0.00F, 0.08F, 0.20F, 0.34F, 0.50F, 0.68F, 1.25F},
						new float[]{0.0F,  8.5F,  -2.0F, 6.0F,  -3.0F, 0.0F,  0.0F});
				glow = 0.95F * envelopeSec(tSec, 0.05F, 0.42F, 1.25F);
				scaleBoost = 1.0F + 0.04F * envelopeSec(tSec, 0.05F, 0.28F, 0.75F);
			}

			case AdaptationFeature.ANIM_STEP -> {
				// 0.75s: mahoraga_wheel.step (-5 -> +50 -> +45 deg notch click)
				float mountEnv = envelopeSec(tSec, 0.10F, 0.52F, 0.75F);
				animPitch = -8.5F * mountEnv;
				animLiftPx = 1.0F * mountEnv;
				yawOffset = sampleKeyframes(tSec,
						new float[]{0.00F, 0.10F, 0.46F, 0.62F, 0.75F},
						new float[]{0.0F,  -5.0F, 50.5F, 45.0F, 45.0F});
				glow = 0.82F * envelopeSec(tSec, 0.08F, 0.48F, 0.75F);
			}

			default -> {
			}
		}

		return new ComputedPose(
				true,
				ws.mode,
				positiveMod360(ws.baseYawDeg + yawOffset),
				idlePitch + animPitch,
				idleRoll + animRoll,
				idleLiftPx + animLiftPx,
				MathHelper.clamp(glow, 0.0F, 1.0F),
				scaleBoost
		);
	}

	private static float currentRestingOrAnimatedYaw(WheelVisualState ws, long now) {
		long elapsed = now - ws.animStartMs;
		if (ws.animKind == AdaptationFeature.ANIM_NONE || elapsed <= 0L) {
			return ws.baseYawDeg;
		}
		if (elapsed >= ws.animDurationMs) {
			return ws.endYawDeg;
		}
		float frac = MathHelper.clamp(elapsed / (float) ws.animDurationMs, 0.0F, 1.0F);
		return MathHelper.lerp(smoothStep(frac), ws.baseYawDeg, ws.endYawDeg);
	}

	private static float sampleKeyframes(float t, float[] times, float[] values) {
		if (t <= times[0]) return values[0];
		int last = times.length - 1;
		if (t >= times[last]) return values[last];
		for (int i = 0; i < last; i++) {
			float t0 = times[i];
			float t1 = times[i + 1];
			if (t >= t0 && t <= t1) {
				float span = Math.max(1.0E-4F, t1 - t0);
				float u = smoothStep((t - t0) / span);
				return MathHelper.lerp(u, values[i], values[i + 1]);
			}
		}
		return values[last];
	}

	private static float envelopeSec(float t, float attackEnd, float holdEnd, float totalEnd) {
		if (t <= 0.0F || t >= totalEnd) return 0.0F;
		if (t < attackEnd) {
			return smoothStep(t / Math.max(0.001F, attackEnd));
		}
		if (t <= holdEnd) {
			return 1.0F;
		}
		return 1.0F - smoothStep((t - holdEnd) / Math.max(0.001F, totalEnd - holdEnd));
	}

	private static float smoothStep(float x) {
		float c = MathHelper.clamp(x, 0.0F, 1.0F);
		return c * c * (3.0F - 2.0F * c);
	}

	private static float positiveMod360(float deg) {
		float m = deg % 360.0F;
		return (m < 0.0F) ? (m + 360.0F) : m;
	}
}
