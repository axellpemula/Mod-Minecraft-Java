package com.axell.hardcoretools.client;

import com.axell.hardcoretools.client.mixin.CameraAccessor;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.option.Perspective;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.registry.Registries;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/**
 * Cinematic "Finger Snap" camera + character gesture for Chrono Time Stop.
 *
 * <h2>FREEZE (1.50s, anchored to the server {@code windup} packet)</h2>
 * <pre>
 *  0.00 ─ 0.36s  camera pulls out of the eyes and swings round to the caster's front-right (low hero angle)
 *                while the right arm rises high in front of the body
 *  0.40s         SNAP! arm flicks down — server freezes the world on this exact beat (8 ticks wind-up),
 *                so the existing shockwave / monochrome / astral clock FX erupt from the snap
 *  0.40 ─ 1.02s  dolly punch-in + slow orbit drift while the world drains to monochrome
 *  1.02 ─ 1.40s  camera whips back into the eyes, perspective is restored seamlessly
 * </pre>
 *
 * <h2>RESUME (0.80s)</h2>
 * Short swing to the caster's front-left while the right arm sweeps outward ("release"),
 * then the camera snaps back as color and the stacked damage burst return.
 *
 * <p>While the local player is the caster, movement + mouse look are locked (see KeyboardInputMixin /
 * EntityLookLockMixin). All timing is wall-clock based so it keeps animating while the
 * {@code TickManager} is frozen.</p>
 */
public final class TimeStopCinematicController {
	private enum Kind { NONE, FREEZE, RESUME }

	/** Must match {@code TimeStopFeature.WINDUP_TICKS} (8 ticks = 0.40s). */
	private static final float SNAP_AT = 0.40F;
	private static final float FREEZE_TOTAL = 1.50F;
	private static final float FREEZE_RETURN_START = 1.02F;
	private static final float RESUME_TOTAL = 0.80F;
	private static final float RESUME_RETURN_START = 0.50F;

	private static Kind kind = Kind.NONE;
	private static long startMs = 0L;
	private static int casterEntityId = -1;
	private static boolean localCaster = false;
	private static float lockedYaw = 0.0F;
	private static float lockedPitch = 0.0F;

	private static Perspective savedPerspective = null;
	private static boolean perspectiveForced = false;

	private static boolean snapPlayed = false;
	private static boolean sweepPlayed = false;

	private TimeStopCinematicController() {
	}

	// =========================================================================
	// Lifecycle (driven by TimeStopClientController packets & client tick)
	// =========================================================================

	public static void onWindup(int casterId) {
		start(Kind.FREEZE, casterId);
		if (localCaster) {
			// Soft rising crystalline swell while the hand comes up
			playSound("block.amethyst_block.resonate", 1.55F, 0.45F);
			playSound("item.armor.equip_chain", 1.35F, 0.35F);
		}
	}

	public static void onWindupCancel() {
		stop();
	}

	public static void onResume(int casterId) {
		if (casterId < 0) {
			// Emergency / disconnect resume: no gesture, just make sure nothing is left hanging.
			if (kind == Kind.FREEZE) {
				stop();
			}
			return;
		}
		start(Kind.RESUME, casterId);
	}

	public static void reset() {
		stop();
	}

	private static void start(Kind newKind, int casterId) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc == null || mc.player == null || mc.options == null || casterId < 0
				|| ReturnByDeathClientController.isActive()) {
			return;
		}
		kind = newKind;
		startMs = System.currentTimeMillis();
		casterEntityId = casterId;
		localCaster = mc.player.getId() == casterId;
		snapPlayed = false;
		sweepPlayed = false;

		if (localCaster) {
			lockedYaw = mc.player.getYaw();
			lockedPitch = mc.player.getPitch();
			// Force third-person so the caster's body (and the snap) is actually rendered.
			if (!perspectiveForced && mc.options.getPerspective().isFirstPerson()) {
				savedPerspective = mc.options.getPerspective();
				perspectiveForced = true;
				mc.options.setPerspective(Perspective.THIRD_PERSON_BACK);
			}
		}
	}

	private static void stop() {
		restorePerspective(MinecraftClient.getInstance());
		kind = Kind.NONE;
		casterEntityId = -1;
		localCaster = false;
	}

	private static void restorePerspective(MinecraftClient mc) {
		if (!perspectiveForced) {
			return;
		}
		if (mc != null && mc.options != null) {
			mc.options.setPerspective(savedPerspective == null ? Perspective.FIRST_PERSON : savedPerspective);
		}
		perspectiveForced = false;
		savedPerspective = null;
	}

	public static void onClientTick(MinecraftClient mc) {
		if (kind == Kind.NONE) {
			return;
		}
		if (mc == null || mc.player == null || ReturnByDeathClientController.isActive()) {
			stop();
			return;
		}
		float t = elapsedSec();

		if (localCaster && kind == Kind.FREEZE && !snapPlayed && t >= SNAP_AT - 0.03F) {
			snapPlayed = true;
			// Crisp finger SNAP (the freeze impact sounds follow from the server "freeze" packet)
			playSound("block.note_block.hat", 1.85F, 0.95F);
			playSound("block.tripwire.click_on", 1.95F, 0.70F);
		}
		if (localCaster && kind == Kind.RESUME && !sweepPlayed && t >= 0.16F) {
			sweepPlayed = true;
			playSound("entity.player.attack.sweep", 1.35F, 0.55F);
			playSound("block.note_block.hat", 1.55F, 0.70F);
		}

		if (perspectiveForced && t >= returnStart() && cameraOut(t) <= 0.03F) {
			restorePerspective(mc);
		}
		if (t >= total()) {
			stop();
		}
	}

	// =========================================================================
	// Queries
	// =========================================================================

	public static boolean isPlaying() {
		return kind != Kind.NONE && elapsedSec() < total();
	}

	/** True while the local player is performing the gesture: movement + mouse look are frozen. */
	public static boolean isInputLocked() {
		return localCaster && isPlaying();
	}

	public static boolean hasPoseFor(int entityId) {
		return entityId == casterEntityId && isPlaying();
	}

	private static float elapsedSec() {
		return Math.max(0L, System.currentTimeMillis() - startMs) / 1000.0F;
	}

	private static float total() {
		return kind == Kind.RESUME ? RESUME_TOTAL : FREEZE_TOTAL;
	}

	private static float returnStart() {
		return kind == Kind.RESUME ? RESUME_RETURN_START : FREEZE_RETURN_START;
	}

	/** 0 = camera at its normal home (eyes), 1 = fully out on the cinematic orbit. */
	private static float cameraOut(float t) {
		if (kind == Kind.RESUME) {
			return sampleKeyframes(t,
					new float[]{0.00F, 0.20F, RESUME_RETURN_START, 0.76F},
					new float[]{0.00F, 1.00F, 1.00F, 0.00F});
		}
		return sampleKeyframes(t,
				new float[]{0.00F, 0.36F, FREEZE_RETURN_START, 1.40F},
				new float[]{0.00F, 1.00F, 1.00F, 0.00F});
	}

	// =========================================================================
	// Camera (called from CameraMixin at the TAIL of Camera#update)
	// =========================================================================

	/**
	 * @return true if the cinematic camera owns this frame (other camera overrides should be skipped)
	 */
	public static boolean applyCamera(Camera camera, float tickProgress) {
		if (!localCaster || kind == Kind.NONE || camera == null) {
			return false;
		}
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc == null || mc.player == null) {
			return false;
		}
		float t = elapsedSec();
		if (t >= total()) {
			return false;
		}
		float out = cameraOut(t);
		if (!perspectiveForced && out <= 0.0005F) {
			return false;
		}

		CameraAccessor acc = (CameraAccessor) camera;
		Vec3d eye = mc.player.getCameraPosVec(tickProgress);

		// 1. Home pose: eyes (if we forced 3rd person) or the player's own vanilla 3rd-person camera.
		Vec3d basePos;
		float baseYaw;
		float basePitch;
		if (perspectiveForced) {
			basePos = eye;
			baseYaw = lockedYaw;
			basePitch = lockedPitch;
		} else {
			basePos = camera.getCameraPos();
			baseYaw = camera.getYaw();
			basePitch = camera.getPitch();
		}

		// 2. Orbit pose: camera faces the caster's front (yaw + 180) offset by orbitDeg, at a low hero angle.
		float orbitDeg;
		float orbitPitch;
		float dist;
		if (kind == Kind.FREEZE) {
			orbitDeg = sampleKeyframes(t,
					new float[]{0.00F, SNAP_AT, FREEZE_RETURN_START},
					new float[]{42.0F, 30.0F, 14.0F});
			orbitPitch = sampleKeyframes(t,
					new float[]{0.00F, SNAP_AT, FREEZE_RETURN_START},
					new float[]{-14.0F, -11.0F, -6.0F});
			// Dolly punch-in right on the snap
			dist = sampleKeyframes(t,
					new float[]{0.00F, 0.36F, 0.41F, 0.48F, 0.70F, FREEZE_RETURN_START},
					new float[]{3.40F, 3.20F, 3.20F, 2.55F, 2.85F, 3.00F});
		} else {
			orbitDeg = sampleKeyframes(t,
					new float[]{0.00F, RESUME_RETURN_START},
					new float[]{-58.0F, -74.0F});
			orbitPitch = sampleKeyframes(t,
					new float[]{0.00F, RESUME_RETURN_START},
					new float[]{-6.0F, -3.0F});
			dist = sampleKeyframes(t,
					new float[]{0.00F, 0.20F, RESUME_RETURN_START},
					new float[]{3.00F, 2.70F, 2.90F});
		}

		Vec3d target = eye.add(0.0D, -0.30D, 0.0D);
		float orbitYaw = lockedYaw + 180.0F + orbitDeg;
		acc.hardcoreTools$setPos(target);
		acc.hardcoreTools$setRotation(orbitYaw, orbitPitch);
		// Vanilla-style wall collision so the camera never ends up inside blocks
		acc.hardcoreTools$moveBy(-acc.hardcoreTools$clipToSpace(dist), 0.0F, 0.0F);
		Vec3d orbitPos = camera.getCameraPos();

		// 3. Blend home -> orbit. Rotation leads position so we never stare at the inside of the head.
		float wRot = 1.0F - (1.0F - out) * (1.0F - out);
		Vec3d finalPos = basePos.lerp(orbitPos, out);
		float yaw = baseYaw + MathHelper.wrapDegrees(orbitYaw - baseYaw) * wRot;
		float pitch = MathHelper.lerp(wRot, basePitch, orbitPitch);
		acc.hardcoreTools$setPos(finalPos);
		acc.hardcoreTools$setRotation(yaw, pitch);

		// Back home: switch to first person for the next frame (seamless hand-off).
		if (perspectiveForced && t >= returnStart() && out <= 0.03F) {
			restorePerspective(mc);
		}
		return true;
	}

	// =========================================================================
	// Character gesture (called from BipedEntityModelMixin after vanilla setAngles)
	// =========================================================================

	public static void applyPose(BipedEntityModel<?> model, int entityId) {
		if (model == null || !hasPoseFor(entityId)) {
			return;
		}
		float t = elapsedSec();

		if (kind == Kind.FREEZE) {
			float w = sampleKeyframes(t,
					new float[]{0.00F, 0.16F, 0.98F, 1.32F},
					new float[]{0.00F, 1.00F, 1.00F, 0.00F});
			if (w <= 0.001F) {
				return;
			}
			// Right arm: rises high in front -> SNAP flick down at 0.40s -> held out while the world freezes
			float[] raTimes = {0.00F, 0.26F, 0.37F, 0.41F, 0.47F, 0.62F, 1.00F};
			blendPart(model.rightArm, w,
					sampleKeyframes(t, raTimes, new float[]{0.00F, -1.90F, -2.05F, -1.50F, -1.62F, -1.58F, -1.58F}),
					sampleKeyframes(t, raTimes, new float[]{0.00F, -0.30F, -0.34F, -0.62F, -0.55F, -0.48F, -0.48F}),
					sampleKeyframes(t, raTimes, new float[]{0.00F, 0.06F, 0.06F, 0.00F, 0.00F, 0.00F, 0.00F}));
			// Left arm: relaxed, slightly back & out
			float[] laTimes = {0.00F, 0.30F};
			blendPart(model.leftArm, w,
					sampleKeyframes(t, laTimes, new float[]{0.00F, 0.30F}),
					model.leftArm.yaw,
					sampleKeyframes(t, laTimes, new float[]{0.00F, -0.18F}));
			// Head: chin lifts with confidence right after the snap
			float headPitch = sampleKeyframes(t,
					new float[]{0.00F, 0.30F, 0.44F, 0.75F},
					new float[]{-0.05F, -0.05F, -0.24F, -0.16F});
			model.head.pitch = MathHelper.lerp(w * 0.85F, model.head.pitch, headPitch);
			return;
		}

		if (kind == Kind.RESUME) {
			float w = sampleKeyframes(t,
					new float[]{0.00F, 0.10F, 0.55F, 0.78F},
					new float[]{0.00F, 1.00F, 1.00F, 0.00F});
			if (w <= 0.001F) {
				return;
			}
			// Right arm: comes up across the body, then sweeps outward ("release time")
			float[] raTimes = {0.00F, 0.12F, 0.18F, 0.34F, 0.55F};
			blendPart(model.rightArm, w,
					sampleKeyframes(t, raTimes, new float[]{-0.30F, -1.50F, -1.52F, -1.45F, -1.40F}),
					sampleKeyframes(t, raTimes, new float[]{-0.60F, -0.75F, -0.75F, 0.85F, 0.95F}),
					sampleKeyframes(t, raTimes, new float[]{0.00F, 0.00F, 0.00F, 0.10F, 0.10F}));
			blendPart(model.leftArm, w, 0.25F, model.leftArm.yaw, -0.12F);
			model.head.pitch = MathHelper.lerp(w * 0.8F, model.head.pitch, -0.10F);
		}
	}

	private static void blendPart(ModelPart part, float w, float pitch, float yaw, float roll) {
		part.pitch = MathHelper.lerp(w, part.pitch, pitch);
		part.yaw = MathHelper.lerp(w, part.yaw, yaw);
		part.roll = MathHelper.lerp(w, part.roll, roll);
	}

	// =========================================================================
	// Helpers
	// =========================================================================

	private static float sampleKeyframes(float t, float[] times, float[] values) {
		if (t <= times[0]) return values[0];
		int last = times.length - 1;
		if (t >= times[last]) return values[last];
		for (int i = 0; i < last; i++) {
			float t0 = times[i];
			float t1 = times[i + 1];
			if (t >= t0 && t <= t1) {
				float u = MathHelper.clamp((t - t0) / Math.max(1.0E-4F, t1 - t0), 0.0F, 1.0F);
				float smooth = u * u * (3.0F - 2.0F * u);
				return MathHelper.lerp(smooth, values[i], values[i + 1]);
			}
		}
		return values[last];
	}

	private static void playSound(String vanillaPath, float pitch, float volume) {
		try {
			MinecraftClient mc = MinecraftClient.getInstance();
			if (mc == null) return;
			SoundEvent ev = Registries.SOUND_EVENT.get(Identifier.ofVanilla(vanillaPath));
			if (ev != null) {
				mc.getSoundManager().play(PositionedSoundInstance.ui(ev, pitch, volume));
			}
		} catch (Exception ignored) {
		}
	}
}
