package com.axell.voidclient.feature;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.allay.Allay;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.animal.golem.AbstractGolem;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.piglin.AbstractPiglin;
import net.minecraft.world.entity.monster.piglin.PiglinBrute;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import com.axell.voidclient.compat.McCompat;
import com.axell.voidclient.state.PlayerProfile;
import com.axell.voidclient.state.VoidStateManager;

public final class CombatAimFeature {
	public static final double RANGED_MAX_DISTANCE = 52.0;

	public record AimConfig(
			boolean aimbotEnabled,
			boolean aimSilentEnabled,
			boolean aimShowFovCircle,
			boolean aimVisibleOnly,
			boolean aimWeaponOnly,
			int aimFovDegrees,
			int aimSmoothSpeed,
			int aimMaxReach,
			boolean protectPets,
			boolean protectVillagers,
			boolean protectPassive,
			boolean protectNeutral,
			boolean protectNamed,
			boolean protectPlayers,
			Set<String> excludedMobIds
	) {
		public static AimConfig fromProfile(PlayerProfile p) {
			Set<String> excl = p.aimExcludedMobs == null ? Set.of() : new HashSet<>(p.aimExcludedMobs);
			return new AimConfig(
					p.aimbotEnabled,
					p.aimSilentEnabled,
					p.aimShowFovCircle,
					p.aimVisibleOnly,
					p.aimWeaponOnly,
					p.aimFovDegrees,
					p.aimSmoothSpeed,
					p.aimMaxReach,
					p.aimProtectPets,
					p.aimProtectVillagers,
					p.aimProtectPassive,
					p.aimProtectNeutral,
					p.aimProtectNamed,
					p.aimProtectPlayers,
					excl
			);
		}
	}

	public record AimTargetResult(
			LivingEntity entity,
			Vec3 aimPoint,
			double centerAngleDeg,
			double edgeAngleDeg,
			double distance
	) {
	}

	public record MobFilterEntry(
			String id,
			String name,
			String group,
			boolean excluded
	) {
	}

	private CombatAimFeature() {
	}

	public static boolean isHoldingCombatWeapon(Player player, boolean requireWeapon) {
		if (!requireWeapon) {
			return true;
		}
		ItemStack main = player.getMainHandItem();
		if (main.isEmpty()) {
			return false;
		}
		return WeaponDamageFeature.isCatalogWeapon(main.getItem())
				|| WeaponDamageFeature.isCustomItemWeapon(main);
	}

	public static boolean isRangedWeaponHeld(Player player) {
		ItemStack main = player.getMainHandItem();
		if (main.isEmpty()) return false;
		Item item = main.getItem();
		if (item instanceof BowItem || item instanceof CrossbowItem || item instanceof ProjectileWeaponItem) {
			return true;
		}
		// Trident counts as ranged when the player is actively drawing it back to throw
		return item instanceof TridentItem && player.isUsingItem();
	}

	public static double getEffectiveRange(Player player, AimConfig cfg) {
		if (isRangedWeaponHeld(player)) {
			return Math.max(cfg.aimMaxReach(), RANGED_MAX_DISTANCE);
		}
		return cfg.aimMaxReach();
	}

	public static boolean isAllowedTarget(Player attacker, LivingEntity candidate, AimConfig cfg) {
		if (candidate == null || candidate == attacker || !candidate.isAlive() || candidate.isSpectator() || candidate.isInvulnerable()) {
			return false;
		}
		if (candidate instanceof ArmorStand) {
			return false;
		}
		if (attacker.getVehicle() == candidate || candidate.hasPassenger(attacker)) {
			return false;
		}

		String typeId = BuiltInRegistries.ENTITY_TYPE.getKey(candidate.getType()).toString();
		if (cfg.excludedMobIds() != null && cfg.excludedMobIds().contains(typeId)) {
			return false;
		}

		if (candidate instanceof Player) {
			return !cfg.protectPlayers();
		}

		if (cfg.protectNamed() && candidate.hasCustomName()) {
			return false;
		}

		if (cfg.protectPets()) {
			if (candidate instanceof TamableAnimal tame && tame.isTame()) {
				return false;
			}
			if (candidate instanceof AbstractHorse horse && horse.isTamed()) {
				return false;
			}
			if (candidate instanceof OwnableEntity t && t.getOwnerReference() != null) {
				return false;
			}
		}

		if (cfg.protectVillagers()) {
			if (candidate instanceof AbstractVillager || candidate instanceof AbstractGolem || candidate instanceof Allay) {
				return false;
			}
		}

		boolean isProvoked = isEntityAngryOrAttacking(candidate);
		boolean isMonster = (candidate instanceof Enemy)
				|| candidate.getType().getCategory() == MobCategory.MONSTER;

		if (cfg.protectPassive() && !isMonster && !isProvoked) {
			return false;
		}

		if (cfg.protectNeutral() && isNeutralSpecies(candidate) && !isProvoked) {
			return false;
		}

		return true;
	}

	private static boolean isNeutralSpecies(LivingEntity entity) {
		if (entity instanceof PiglinBrute) {
			return false;
		}
		return (entity instanceof EnderMan)
				|| (entity instanceof NeutralMob)
				|| (entity instanceof AbstractPiglin);
	}

	private static boolean isEntityAngryOrAttacking(LivingEntity entity) {
		if (entity instanceof EnderMan enderman && enderman.isCreepy()) {
			return true;
		}
		if (entity instanceof NeutralMob ang && ang.isAngry()) {
			return true;
		}
		if (entity instanceof Mob mob && mob.isAggressive()) {
			return true;
		}
		return false;
	}

	/**
	 * Resolves a clear aim point on the target's body. When requireVisible is true, checks 4 vertical
	 * anchor points along the target's hitbox using collider raycasting so peeking mobs are still detected
	 * while mobs fully behind solid blocks are ignored.
	 */
	public static Vec3 resolveAimPoint(Player viewer, LivingEntity target, boolean requireVisible, float tickDelta) {
		Vec3 eyePos = tickDelta >= 0.999F ? viewer.getEyePosition() : viewer.getEyePosition(tickDelta);
		Vec3 basePos = tickDelta >= 0.999F ? McCompat.pos(target) : target.getPosition(tickDelta);
		double h = target.getBbHeight();

		Vec3 upperChest = new Vec3(basePos.x, basePos.y + h * 0.72, basePos.z);
		if (!requireVisible) {
			return upperChest;
		}

		Vec3 headPt = new Vec3(basePos.x, basePos.y + Math.min(h * 0.90, target.getEyeHeight()), basePos.z);
		Vec3 midPt = new Vec3(basePos.x, basePos.y + h * 0.50, basePos.z);
		Vec3 lowPt = new Vec3(basePos.x, basePos.y + h * 0.22, basePos.z);

		for (Vec3 candidatePt : new Vec3[] { upperChest, headPt, midPt, lowPt }) {
			BlockHitResult hit = McCompat.world(viewer).clip(new ClipContext(
					eyePos,
					candidatePt,
					ClipContext.Block.COLLIDER,
					ClipContext.Fluid.NONE,
					viewer
			));
			if (hit.getType() == HitResult.Type.MISS) {
				return candidatePt;
			}
		}
		return null;
	}

	public static AimTargetResult findBestTarget(Player viewer, AimConfig cfg, double maxRange, float tickDelta) {
		if (viewer == null || McCompat.world(viewer) == null) {
			return null;
		}
		if (!isHoldingCombatWeapon(viewer, cfg.aimWeaponOnly())) {
			return null;
		}

		Vec3 eyePos = tickDelta >= 0.999F ? viewer.getEyePosition() : viewer.getEyePosition(tickDelta);
		Vec3 lookVec = (tickDelta >= 0.999F ? viewer.getLookAngle() : viewer.getViewVector(tickDelta)).normalize();

		AABB searchBox = viewer.getBoundingBox().inflate(maxRange + 2.5);
		List<LivingEntity> candidates = McCompat.world(viewer).getEntitiesOfClass(
				LivingEntity.class,
				searchBox,
				e -> isAllowedTarget(viewer, e, cfg)
		);

		AimTargetResult best = null;
		double bestScore = Double.MAX_VALUE;
		double fovLimit = cfg.aimFovDegrees();

		for (LivingEntity cand : candidates) {
			AABB targetBox = getInterpolatedBox(cand, tickDelta).inflate(cand.getPickRadius());
			double dist = Math.sqrt(targetBox.distanceToSqr(eyePos));
			if (dist > maxRange) {
				continue;
			}

			Vec3 aimPt = resolveAimPoint(viewer, cand, cfg.aimVisibleOnly(), tickDelta);
			if (aimPt == null) {
				continue;
			}

			double centerAngle = angleBetweenDegrees(lookVec, aimPt.subtract(eyePos));
			double edgeAngle = hitboxEdgeAngleDegrees(eyePos, lookVec, targetBox, centerAngle);
			if (edgeAngle > fovLimit) {
				continue;
			}

			// Primary priority: closest to crosshair center; gentle tie-breaker: closer distance
			double score = centerAngle + (dist * 0.08);
			if (score < bestScore) {
				bestScore = score;
				best = new AimTargetResult(cand, aimPt, centerAngle, edgeAngle, dist);
			}
		}
		return best;
	}

	private static AABB getInterpolatedBox(LivingEntity e, float tickDelta) {
		if (tickDelta >= 0.999F) {
			return e.getBoundingBox();
		}
		Vec3 cur = McCompat.pos(e);
		Vec3 lerp = e.getPosition(tickDelta);
		return e.getBoundingBox().move(lerp.x - cur.x, lerp.y - cur.y, lerp.z - cur.z);
	}

	public static double angleBetweenDegrees(Vec3 normalizedLook, Vec3 toTarget) {
		double lenSq = toTarget.lengthSqr();
		if (lenSq < 1e-8) return 0.0;
		double dot = normalizedLook.dot(toTarget.scale(1.0 / Math.sqrt(lenSq)));
		dot = Mth.clamp(dot, -1.0, 1.0);
		return Math.toDegrees(Math.acos(dot));
	}

	private static double hitboxEdgeAngleDegrees(Vec3 eyePos, Vec3 lookVec, AABB box, double centerAngle) {
		if (box.contains(eyePos)) {
			return 0.0;
		}
		Vec3 center = box.getCenter();
		double t = Math.max(0.05, center.subtract(eyePos).dot(lookVec));
		Vec3 rayPt = eyePos.add(lookVec.scale(t));
		double cx = Mth.clamp(rayPt.x, box.minX, box.maxX);
		double cy = Mth.clamp(rayPt.y, box.minY, box.maxY);
		double cz = Mth.clamp(rayPt.z, box.minZ, box.maxZ);
		double edge = angleBetweenDegrees(lookVec, new Vec3(cx - eyePos.x, cy - eyePos.y, cz - eyePos.z));
		return Math.min(centerAngle, edge);
	}

	public static Vec3 solveBallisticAimPoint(Vec3 shooterEye, LivingEntity target, Vec3 baseAimPt, double speed, double gravityPerTick) {
		if (speed <= 0.1) {
			return baseAimPt;
		}
		double dist = shooterEye.distanceTo(baseAimPt);
		double flightTicks = dist / speed;
		Vec3 vel = target.getDeltaMovement();
		double leadX = baseAimPt.x + vel.x * flightTicks * 0.82;
		double leadZ = baseAimPt.z + vel.z * flightTicks * 0.82;
		double dropComp = 0.5 * gravityPerTick * flightTicks * flightTicks * 1.03;
		double leadY = baseAimPt.y + dropComp;
		return new Vec3(leadX, leadY, leadZ);
	}

	public static float[] directionToYawPitch(Vec3 from, Vec3 to) {
		double dx = to.x - from.x;
		double dy = to.y - from.y;
		double dz = to.z - from.z;
		double horiz = Math.sqrt(dx * dx + dz * dz);
		float yaw = (float) (Mth.atan2(dz, dx) * (180.0 / Math.PI)) - 90.0F;
		float pitch = (float) (-(Mth.atan2(dy, horiz) * (180.0 / Math.PI)));
		return new float[] { yaw, Mth.clamp(pitch, -90.0F, 90.0F) };
	}

	/**
	 * Server-side validated Silent Aim melee strike.
	 */
	public static boolean executeSilentMeleeStrike(ServerPlayer player, int suggestedEntityId) {
		if (player == null || McCompat.server(player) == null || !VoidStateManager.canUseTools(player)) {
			return false;
		}
		PlayerProfile profile = VoidStateManager.getProfile(player);
		if (!profile.aimSilentEnabled) {
			return false;
		}

		AimConfig cfg = AimConfig.fromProfile(profile);
		if (!isHoldingCombatWeapon(player, cfg.aimWeaponOnly())) {
			return false;
		}

		double maxReach = cfg.aimMaxReach() + 1.25;
		LivingEntity resolved = null;

		if (suggestedEntityId >= 0) {
			Entity cand = McCompat.world(player).getEntity(suggestedEntityId);
			if (cand instanceof LivingEntity liv && isAllowedTarget(player, liv, cfg)) {
				AABB box = liv.getBoundingBox().inflate(liv.getPickRadius());
				double dist = Math.sqrt(box.distanceToSqr(player.getEyePosition()));
				Vec3 aimPt = resolveAimPoint(player, liv, cfg.aimVisibleOnly(), 1.0F);
				if (dist <= maxReach && aimPt != null) {
					Vec3 look = player.getLookAngle().normalize();
					double edgeAng = hitboxEdgeAngleDegrees(player.getEyePosition(), look, box,
							angleBetweenDegrees(look, aimPt.subtract(player.getEyePosition())));
					if (edgeAng <= cfg.aimFovDegrees() + 10.0) {
						resolved = liv;
					}
				}
			}
		}

		if (resolved == null) {
			AimTargetResult res = findBestTarget(player, cfg, cfg.aimMaxReach() + 0.75, 1.0F);
			if (res != null) {
				resolved = res.entity();
			}
		}

		if (resolved == null) {
			return false;
		}

		if (resolved instanceof EnderDragon dragon) {
			player.attack(dragon.head);
		} else {
			player.attack(resolved);
		}
		return true;
	}

	/**
	 * Server-side Silent Aim projectile steering for Bow, Crossbow (arrows & rockets), and Thrown Trident.
	 */
	public static Vec3 computeSilentProjectileVelocity(ServerPlayer shooter, Projectile projectile, double speed) {
		if (shooter == null || McCompat.server(shooter) == null || projectile == null || speed <= 0.05) {
			return null;
		}
		if (!(projectile instanceof AbstractArrow) && !(projectile instanceof FireworkRocketEntity)) {
			return null;
		}
		if (!VoidStateManager.canUseTools(shooter)) {
			return null;
		}
		PlayerProfile profile = VoidStateManager.getProfile(shooter);
		if (!profile.aimSilentEnabled) {
			return null;
		}

		AimConfig cfg = AimConfig.fromProfile(profile);
		AimTargetResult best = findBestTarget(shooter, cfg, Math.max(cfg.aimMaxReach(), RANGED_MAX_DISTANCE), 1.0F);
		if (best == null) {
			return null;
		}

		double gravity = (projectile instanceof FireworkRocketEntity) ? 0.0 : 0.05;
		Vec3 start = McCompat.pos(projectile);
		Vec3 solved = solveBallisticAimPoint(start, best.entity(), best.aimPoint(), speed, gravity);
		Vec3 dir = solved.subtract(start);
		if (dir.lengthSqr() < 1e-6) {
			return null;
		}
		return dir.normalize().scale(speed);
	}

	/**
	 * Optimization: entity-type registry iteration + name translation ran on every
	 * Dashboard snapshot. The static base (id/name/group) is built once; per-call work
	 * is only overlaying the player's excluded set and re-sorting (same comparator).
	 */
	private static volatile List<MobFilterEntry> cachedMobCatalogBase = null;

	public static List<MobFilterEntry> collectMobCatalog(Set<String> excludedIds) {
		List<MobFilterEntry> base = cachedMobCatalogBase;
		if (base == null) {
			base = buildMobCatalogBase();
			cachedMobCatalogBase = base;
		}
		if (excludedIds == null || excludedIds.isEmpty()) {
			return base;
		}
		List<MobFilterEntry> list = new ArrayList<>(base.size());
		for (MobFilterEntry e : base) {
			list.add(new MobFilterEntry(e.id(), e.name(), e.group(), excludedIds.contains(e.id())));
		}
		list.sort(Comparator
				.comparingInt((MobFilterEntry e) -> e.excluded() ? 0 : 1)
				.thenComparingInt(e -> groupOrder(e.group()))
				.thenComparing(e -> e.name().toLowerCase(Locale.ROOT)));
		return list;
	}

	private static List<MobFilterEntry> buildMobCatalogBase() {
		List<MobFilterEntry> list = new ArrayList<>();
		for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
			MobCategory sg = type.getCategory();
			Identifier id = BuiltInRegistries.ENTITY_TYPE.getKey(type);
			String path = id.getPath();
			boolean specialLiving = path.equals("villager") || path.equals("wandering_trader")
					|| path.equals("iron_golem") || path.equals("snow_golem")
					|| path.equals("allay") || path.equals("ender_dragon") || path.equals("wither");
			if (sg == MobCategory.MISC && !specialLiving) {
				continue;
			}

			String group = classifyMobGroup(sg, path);
			String idStr = id.toString();
			list.add(new MobFilterEntry(idStr, type.getDescription().getString(), group, false));
		}

		list.sort(Comparator
				.comparingInt((MobFilterEntry e) -> groupOrder(e.group()))
				.thenComparing(e -> e.name().toLowerCase(Locale.ROOT)));
		return java.util.Collections.unmodifiableList(list);
	}

	private static String classifyMobGroup(MobCategory sg, String path) {
		if (path.equals("villager") || path.equals("wandering_trader") || path.equals("iron_golem")
				|| path.equals("snow_golem") || path.equals("allay")) {
			return "friendly";
		}
		if (path.equals("enderman") || path.equals("zombified_piglin") || path.equals("piglin")
				|| path.equals("bee") || path.equals("wolf") || path.equals("polar_bear")
				|| path.equals("llama") || path.equals("trader_llama") || path.equals("panda")
				|| path.equals("dolphin") || path.equals("goat")) {
			return "neutral";
		}
		if (sg == MobCategory.MONSTER || path.equals("ender_dragon") || path.equals("wither")) {
			return "hostile";
		}
		return "passive";
	}

	private static int groupOrder(String g) {
		return switch (g) {
			case "friendly" -> 0;
			case "neutral" -> 1;
			case "passive" -> 2;
			case "hostile" -> 3;
			default -> 4;
		};
	}
}
