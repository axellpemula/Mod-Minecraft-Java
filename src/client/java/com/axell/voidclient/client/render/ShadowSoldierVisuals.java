package com.axell.voidclient.client.render;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import com.axell.voidclient.client.ClientStateSnapshot;

/**
 * Solo Leveling Manhwa-Evolution visual system for extracted Shadow Soldiers:
 * <ul>
 *   <li>Grade 1 ({@code Normal}): Abyssal Midnight Blue-Black body + Ice-Cyan eyes</li>
 *   <li>Grade 2 ({@code Elite}): Deep Indigo-Violet shadow body + Electric Violet eyes</li>
 *   <li>Grade 3 ({@code Knight}): Royal Shadow Monarch Violet-Black body + Blazing Monarch Purple eyes</li>
 *   <li>Grade 4 ({@code Commander}): Sovereign Crimson-Violet Abyss body + Crimson-Magenta Monarch eyes</li>
 * </ul>
 */
public final class ShadowSoldierVisuals {
	private static int particleTickCounter = 0;

	private ShadowSoldierVisuals() {
	}

	/**
	 * Returns {@code 0} if {@code entity} is a normal mob, or {@code 1..4}
	 * ({@code Normal}, {@code Elite}, {@code Knight}, {@code Commander}) if it is a Shadow Soldier.
	 */
	public static int resolveShadowGrade(LivingEntity entity) {
		if (entity == null || entity instanceof Player) {
			return 0;
		}
		ClientStateSnapshot snap = ClientStateSnapshot.INSTANCE;
		Integer syncedGrade = snap.activeShadowEntityGrades.get(entity.getId());
		if (syncedGrade != null && syncedGrade > 0) {
			return Mth.clamp(syncedGrade, 1, 4);
		}
		if (snap.activeShadowEntityIds.contains(entity.getId())) {
			int parsed = parseGradeFromCustomName(entity.getCustomName());
			return parsed > 0 ? parsed : 1;
		}
		return parseGradeFromCustomName(entity.getCustomName());
	}

	public static int resolveShadowGradeForEntity(Entity entity) {
		if (entity instanceof LivingEntity liv) {
			return resolveShadowGrade(liv);
		}
		return 0;
	}

	private static int parseGradeFromCustomName(Component customName) {
		if (customName == null) {
			return 0;
		}
		String raw = customName.getString();
		if (raw == null || !raw.startsWith("« Shadow ") || !raw.endsWith(" »")) {
			return 0;
		}
		if (raw.contains("[Commander]")) {
			return 4;
		}
		if (raw.contains("[Knight]")) {
			return 3;
		}
		if (raw.contains("[Elite]")) {
			return 2;
		}
		TextColor tc = customName.getStyle().getColor();
		if (tc != null) {
			int rgb = tc.getValue();
			if (ChatFormatting.LIGHT_PURPLE.getColor() != null && rgb == ChatFormatting.LIGHT_PURPLE.getColor()) {
				return 4;
			}
			if ((ChatFormatting.DARK_PURPLE.getColor() != null && rgb == ChatFormatting.DARK_PURPLE.getColor())
					|| (ChatFormatting.AQUA.getColor() != null && rgb == ChatFormatting.AQUA.getColor())) {
				return 3;
			}
			if (ChatFormatting.BLUE.getColor() != null && rgb == ChatFormatting.BLUE.getColor()) {
				return 2;
			}
		}
		return 1;
	}

	/**
	 * Semi-translucent dark abyssal mix color applied to the entity's base texture
	 * via {@code LivingEntityRenderer#getMixColor}.
	 */
	public static int computeBodyMixColor(int grade, float age) {
		float pulse = 0.5F + 0.5F * Mth.sin(age * 0.14F);
		return switch (grade) {
			case 4 -> packArgb(
					228,
					Math.round(Mth.lerp(pulse, 48.0F, 76.0F)),
					Math.round(Mth.lerp(pulse, 11.0F, 18.0F)),
					Math.round(Mth.lerp(pulse, 66.0F, 96.0F))
			);
			case 3 -> packArgb(
					220,
					Math.round(Mth.lerp(pulse, 38.0F, 58.0F)),
					Math.round(Mth.lerp(pulse, 14.0F, 22.0F)),
					Math.round(Mth.lerp(pulse, 82.0F, 116.0F))
			);
			case 2 -> packArgb(
					212,
					Math.round(Mth.lerp(pulse, 28.0F, 42.0F)),
					Math.round(Mth.lerp(pulse, 20.0F, 30.0F)),
					Math.round(Mth.lerp(pulse, 76.0F, 102.0F))
			);
			default -> packArgb(
					204,
					Math.round(Mth.lerp(pulse, 20.0F, 30.0F)),
					Math.round(Mth.lerp(pulse, 32.0F, 46.0F)),
					Math.round(Mth.lerp(pulse, 66.0F, 90.0F))
			);
		};
	}

	/**
	 * Thin translucent dark-violet shadow sheen rendered over the 3D silhouette so even
	 * pitch-black mobs (e.g. Wither Skeletons) carry a cohesive Manhwa shadow hue.
	 */
	public static int computeVeilOverlayColor(int grade, float age) {
		float pulse = 0.5F + 0.5F * Mth.sin(age * 0.16F + 0.9F);
		return switch (grade) {
			case 4 -> packArgb(
					64,
					Math.round(Mth.lerp(pulse, 42.0F, 68.0F)),
					8,
					Math.round(Mth.lerp(pulse, 54.0F, 78.0F))
			);
			case 3 -> packArgb(
					58,
					Math.round(Mth.lerp(pulse, 30.0F, 48.0F)),
					10,
					Math.round(Mth.lerp(pulse, 64.0F, 92.0F))
			);
			case 2 -> packArgb(
					52,
					22,
					16,
					Math.round(Mth.lerp(pulse, 56.0F, 80.0F))
			);
			default -> packArgb(
					48,
					14,
					24,
					Math.round(Mth.lerp(pulse, 48.0F, 68.0F))
			);
		};
	}

	/**
	 * Additive RGB tint for the upward-flowing {@code shadow_aura.png} {@code energySwirl} pass.
	 */
	public static int computeSwirlAuraColor(int grade, float age) {
		float wave = 0.5F + 0.5F * Mth.sin(age * 0.18F);
		return switch (grade) {
			case 4 -> packArgb(
					255,
					Math.round(Mth.lerp(wave, 128.0F, 168.0F)),
					Math.round(Mth.lerp(wave, 22.0F, 34.0F)),
					Math.round(Mth.lerp(wave, 176.0F, 124.0F))
			);
			case 3 -> packArgb(
					255,
					Math.round(Mth.lerp(wave, 96.0F, 132.0F)),
					Math.round(Mth.lerp(wave, 28.0F, 42.0F)),
					Math.round(Mth.lerp(wave, 152.0F, 192.0F))
			);
			case 2 -> packArgb(
					255,
					Math.round(Mth.lerp(wave, 54.0F, 78.0F)),
					Math.round(Mth.lerp(wave, 36.0F, 52.0F)),
					Math.round(Mth.lerp(wave, 132.0F, 168.0F))
			);
			default -> packArgb(
					255,
					Math.round(Mth.lerp(wave, 22.0F, 36.0F)),
					Math.round(Mth.lerp(wave, 62.0F, 86.0F)),
					Math.round(Mth.lerp(wave, 116.0F, 148.0F))
			);
		};
	}

	public static int getEyeOuterColor(int grade, float age) {
		float flick = 0.5F + 0.5F * Mth.sin(age * 0.28F);
		return switch (grade) {
			case 4 -> packArgb(
					255,
					Math.round(Mth.lerp(flick, 232.0F, 255.0F)),
					Math.round(Mth.lerp(flick, 36.0F, 68.0F)),
					Math.round(Mth.lerp(flick, 175.0F, 128.0F))
			);
			case 3 -> packArgb(
					255,
					Math.round(Mth.lerp(flick, 186.0F, 224.0F)),
					Math.round(Mth.lerp(flick, 48.0F, 76.0F)),
					255
			);
			case 2 -> packArgb(
					255,
					Math.round(Mth.lerp(flick, 124.0F, 156.0F)),
					Math.round(Mth.lerp(flick, 82.0F, 112.0F)),
					255
			);
			default -> packArgb(
					255,
					Math.round(Mth.lerp(flick, 42.0F, 74.0F)),
					Math.round(Mth.lerp(flick, 168.0F, 204.0F)),
					255
			);
		};
	}

	public static int getEyeCoreColor(int grade) {
		return switch (grade) {
			case 4 -> 0xFFFFE4F2;
			case 3 -> 0xFFFAE8FF;
			case 2 -> 0xFFEDE9FE;
			default -> 0xFFDFF7FF;
		};
	}

	public static int getManaRingColor(int grade) {
		return switch (grade) {
			case 4 -> 0xFFF43F8E;
			case 3 -> 0xFFC026D3;
			case 2 -> 0xFF8B5CF6;
			default -> 0xFF38BDF8;
		};
	}

	/**
	 * Spawns subtle rising dark shadow vapor & grade-colored mana motes around nearby Shadow Soldiers.
	 */
	public static void tickClientShadowParticles(Minecraft client) {
		if (client == null || client.isPaused() || client.level == null || client.player == null) {
			return;
		}
		particleTickCounter++;
		if ((particleTickCounter & 1) != 0) {
			return;
		}

		ClientLevel world = client.level;
		AABB searchBox = client.player.getBoundingBox().inflate(26.0D);
		List<LivingEntity> nearby = world.getEntitiesOfClass(LivingEntity.class, searchBox, Entity::isAlive);
		if (nearby.isEmpty()) {
			return;
		}

		RandomSource rng = world.getRandom();
		for (int i = 0, n = nearby.size(); i < n; i++) {
			LivingEntity ent = nearby.get(i);
			int grade = resolveShadowGrade(ent);
			if (grade <= 0) {
				continue;
			}

			float w = Math.max(0.45F, ent.getBbWidth());
			float h = Math.max(0.8F, ent.getBbHeight());

			// Rising dark abyssal smoke from shadow pool & body
			double sx = ent.getX() + (rng.nextDouble() - 0.5D) * w * 0.95D;
			double sy = ent.getY() + rng.nextDouble() * h * 0.72D;
			double sz = ent.getZ() + (rng.nextDouble() - 0.5D) * w * 0.95D;
			world.addParticle(
					grade >= 3 && rng.nextInt(4) == 0 ? ParticleTypes.LARGE_SMOKE : ParticleTypes.SMOKE,
					sx, sy, sz,
					(rng.nextDouble() - 0.5D) * 0.008D,
					0.018D + rng.nextDouble() * 0.018D,
					(rng.nextDouble() - 0.5D) * 0.008D
			);

			// Grade-evolved mana motes clinging to the shadow silhouette
			if (rng.nextInt(grade >= 3 ? 2 : 3) == 0) {
				double mx = ent.getX() + (rng.nextDouble() - 0.5D) * w * 0.85D;
				double my = ent.getY() + 0.15D + rng.nextDouble() * h * 0.85D;
				double mz = ent.getZ() + (rng.nextDouble() - 0.5D) * w * 0.85D;
				if (grade == 1) {
					world.addParticle(
							ParticleTypes.SCULK_SOUL,
							mx, my, mz,
							0.0D, 0.012D, 0.0D
					);
				} else {
					world.addParticle(
							rng.nextBoolean() ? ParticleTypes.WITCH : ParticleTypes.REVERSE_PORTAL,
							mx, my, mz,
							(rng.nextDouble() - 0.5D) * 0.012D,
							0.015D + rng.nextDouble() * 0.015D,
							(rng.nextDouble() - 0.5D) * 0.012D
					);
				}
			}
		}
	}

	public static int scaleRgb(int argb, float factor) {
		int a = (argb >>> 24) & 0xFF;
		int r = Mth.clamp(Math.round(((argb >>> 16) & 0xFF) * factor), 0, 255);
		int g = Mth.clamp(Math.round(((argb >>> 8) & 0xFF) * factor), 0, 255);
		int b = Mth.clamp(Math.round((argb & 0xFF) * factor), 0, 255);
		return (a << 24) | (r << 16) | (g << 8) | b;
	}

	private static int packArgb(int a, int r, int g, int b) {
		return ((a & 0xFF) << 24)
				| (Mth.clamp(r, 0, 255) << 16)
				| (Mth.clamp(g, 0, 255) << 8)
				| Mth.clamp(b, 0, 255);
	}
}
