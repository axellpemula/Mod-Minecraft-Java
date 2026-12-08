package com.axell.voidclient.client.autopilot;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Witch;
import net.minecraft.world.entity.monster.illager.Pillager;
import net.minecraft.world.entity.monster.piglin.AbstractPiglin;
import net.minecraft.world.entity.monster.skeleton.AbstractSkeleton;
import net.minecraft.world.entity.monster.skeleton.WitherSkeleton;
import net.minecraft.world.entity.monster.zombie.ZombifiedPiglin;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import com.axell.voidclient.client.ClientStateSnapshot;
import com.axell.voidclient.client.render.ShadowSoldierVisuals;
import com.axell.voidclient.compat.McCompat;
import com.axell.voidclient.feature.CombatAimFeature;

/**
 * Melee combat &amp; survival brain.
 *
 * <ul>
 *   <li><b>Hit &amp; run (tarik ulur)</b>: approach, strike only at full attack cooldown,
 *       then back off while the cooldown recharges so mobs rarely land a hit.</li>
 *   <li><b>Shield</b> (off hand): raised in front of a hissing creeper (blocks the whole blast),
 *       while a skeleton draws its bow, and between swings against melee mobs. It is lowered one
 *       tick before every swing, exactly like a player has to.</li>
 *   <li><b>Creepers</b>: sprint-hit for knockback, then back off to a safe distance. A hissing
 *       creeper is answered with the shield, or by running — preferably around a corner, which
 *       breaks its line of sight and defuses it. Without a shield at low HP creepers are kept
 *       at arm's length instead of fought.</li>
 *   <li><b>Archers</b>: strafe sideways while they aim (skeletons don't lead their shots), sprint
 *       in while they reload, side-step arrows that are already flying at us, and take cover when
 *       the archer can't be reached.</li>
 *   <li><b>Crowds</b>: with 2+ mobs close by the bot keeps retreating away from the weighted
 *       centre of the group and only strikes whoever steps into reach.</li>
 *   <li><b>Flee</b>: below the HP threshold (or when fighting is disabled) it runs along the
 *       safest open direction away from danger, preferring spots out of sight of archers and
 *       creepers, never into lava or off cliffs.</li>
 *   <li><b>Build to survive</b>: seals a tunnel behind itself, shields itself from a hissing
 *       creeper it can't outrun, or pillars up and waits to heal when cornered by melee mobs.</li>
 * </ul>
 * Every hit is a real left click and the shield is the real right click.
 */
final class CombatBrain {
	enum Mode { NONE, FIGHT, FLEE }

	private static final double SCAN_RADIUS = 18.0;

	private Mode mode = Mode.NONE;
	private LivingEntity target;
	private int retreatTicks;
	private int alertTicks;
	private int calmTicks;
	private int fleeTicks;
	private int strafeTimer;
	private int strafeDir = 1;
	private boolean critJump;
	private double nearestDist = Double.MAX_VALUE;
	private String status = "";
	/** Damage we take per tick (EMA, τ ≈ 200 ticks) and whether the fight is being lost (predictive flee). */
	private double dmgRate;
	private float lastHp = -1.0F;
	private boolean losing;
	private double fleeDirX, fleeDirZ;
	private int fleeDirAge;
	/** Total health of the threats we are fighting this tick (the Auto Pilot's Time Stop release check). */
	private double relevantHp;
	private int fleeRun;
	private int rethink;
	private int stuckTicks;
	private boolean perched;
	private int perchTicks;
	private int buildCooldown;

	// shield / archers / arrows
	private boolean shieldWanted;
	private boolean lastDrawing;
	private int dodgeTicks;
	private double dodgeX, dodgeZ;
	private LivingEntity trackTarget;
	private double approachBest;
	private int approachTicks;
	private int coverTicks;
	private LivingEntity coverFrom;
	private Minecraft mc;
	/** α-β filtered position/velocity of every threat (lead aim, contact timing, spacing). */
	private final CombatMath.Tracker tracker = new CombatMath.Tracker();
	private final CombatMath.Spacing spacing = new CombatMath.Spacing();
	/** Auto Critical is on: every hit crits anyway, no need to jump for it. */
	boolean autoCrit;

	Mode mode() {
		return mode;
	}

	String status() {
		return status;
	}

	/** True when the bot wants the real right-click held this tick (shield raised). */
	boolean wantsShield() {
		return shieldWanted;
	}

	void reset() {
		mode = Mode.NONE;
		target = null;
		retreatTicks = 0;
		alertTicks = 0;
		calmTicks = 0;
		fleeTicks = 0;
		critJump = false;
		nearestDist = Double.MAX_VALUE;
		dmgRate = 0.0;
		lastHp = -1.0F;
		losing = false;
		fleeDirAge = 0;
		rethink = 0;
		stuckTicks = 0;
		perched = false;
		perchTicks = 0;
		buildCooldown = 0;
		shieldWanted = false;
		lastDrawing = false;
		dodgeTicks = 0;
		trackTarget = null;
		approachTicks = 0;
		coverTicks = 0;
		coverFrom = null;
		tracker.clear();
		spacing.reset();
	}

	/** No hostile mob close enough to interrupt eating / inventory work. */
	boolean isSafe(double radius) {
		return nearestDist > radius;
	}

	// ------------------------------------------------------------------ threat detection

	static boolean isThreat(LivingEntity e, LocalPlayer p) {
		if (e == null || e == p || !e.isAlive() || !(e instanceof Enemy)) return false;
		if (ShadowSoldierVisuals.resolveShadowGrade(e) > 0) return false; // our own Shadow Army
		if (e instanceof EnderMan ender && !ender.isCreepy()) return false;
		if ((e instanceof ZombifiedPiglin || e instanceof AbstractPiglin)
				&& !(e instanceof Mob mob && mob.isAggressive())) return false;
		return true;
	}

	static boolean isRanged(LivingEntity e) {
		if (e instanceof WitherSkeleton) return false; // sword, not bow
		return e instanceof AbstractSkeleton || e instanceof Pillager
				|| e instanceof Blaze || e instanceof Witch;
	}

	/** A creeper whose fuse is burning. */
	static boolean isHissing(LivingEntity e) {
		return e instanceof Creeper c && (c.getSwellDir() > 0 || c.getSwelling(0.0F) > 0.15F);
	}

	private List<LivingEntity> scan(Minecraft client, LocalPlayer p) {
		AABB box = p.getBoundingBox().inflate(SCAN_RADIUS, 8.0, SCAN_RADIUS);
		List<LivingEntity> out = new ArrayList<>();
		for (LivingEntity e : client.level.getEntitiesOfClass(LivingEntity.class, box, e -> isThreat(e, p))) {
			double d = p.distanceTo(e);
			if (d < 2.5 || p.hasLineOfSight(e)) { // walled-off mobs stop counting
				out.add(e);
			}
		}
		return out;
	}

	/** Nearest archer that has its bow drawn and sees us. */
	private static LivingEntity drawingArcher(List<LivingEntity> list, LocalPlayer p) {
		LivingEntity best = null;
		double bd = Double.MAX_VALUE;
		for (LivingEntity e : list) {
			if (!isRanged(e) || !e.isUsingItem() || !p.hasLineOfSight(e)) continue;
			double d = p.distanceTo(e);
			if (d < bd) {
				bd = d;
				best = e;
			}
		}
		return best;
	}

	private static LivingEntity nearestHissing(List<LivingEntity> list, LocalPlayer p) {
		LivingEntity best = null;
		double bd = Double.MAX_VALUE;
		for (LivingEntity e : list) {
			if (!isHissing(e)) continue;
			double d = p.distanceTo(e);
			if (d < bd) {
				bd = d;
				best = e;
			}
		}
		return best;
	}

	private static boolean creeperWithin(List<LivingEntity> list, LocalPlayer p, double r) {
		for (LivingEntity e : list) if (e instanceof Creeper && p.distanceTo(e) < r) return true;
		return false;
	}

	private static boolean meleeWithin(List<LivingEntity> list, LocalPlayer p, double r) {
		for (LivingEntity e : list) if (!isRanged(e) && !(e instanceof Creeper) && p.distanceTo(e) < r) return true;
		return false;
	}

	/** Archers (that see us) and creepers: the mobs worth hiding from. */
	private static List<LivingEntity> hideTargets(List<LivingEntity> list, LocalPlayer p) {
		List<LivingEntity> out = new ArrayList<>();
		for (LivingEntity e : list) {
			if (out.size() >= 3) break;
			if (e instanceof Creeper && p.distanceTo(e) < 9.0) out.add(e);
			else if (isRanged(e) && p.hasLineOfSight(e)) out.add(e);
		}
		return out;
	}

	/**
	 * Aims at a mob like a good player: at the point it will be at when the camera arrives (α-β velocity, lead grows
	 * with the angle still to turn), with the angular-rate feed-forward so a strafing mob stays under the crosshair.
	 */
	private void aimAt(Motor motor, LocalPlayer p, LivingEntity e, double heightFrac, float speed) {
		CombatMath.Track tr = tracker.observe(e);
		if (tr.samples < 3) {
			motor.lookAt(p, new Vec3(e.getX(), e.getY() + e.getBbHeight() * heightFrac, e.getZ()), speed);
			return;
		}
		Vec3 selfV = p.getDeltaMovement();
		double lead = 1.0 + Math.min(2.0, motor.aimError(p) / 10.0);
		Vec3 aim = CombatMath.leadPoint(tr, e.getBbHeight() * heightFrac, e.onGround(), selfV, lead);
		Vec3 rel = new Vec3(tr.vx - selfV.x, (e.onGround() ? 0.0 : tr.vy) - (p.onGround() ? 0.0 : selfV.y), tr.vz - selfV.z);
		float[] rate = CombatMath.angularRate(p.getEyePosition(), aim, rel);
		motor.lookAtTracking(p, aim, rate[0], rate[1], speed);
	}

	/** Damage per second a mob deals to us, weighted by how close it is. */
	private static double threatDps(LivingEntity e, double dist) {
		double dps;
		double full;
		if (e instanceof Creeper) {
			dps = isHissing(e) ? 40.0 : 12.0;
			full = 3.5;
		} else if (isRanged(e)) {
			dps = e.isUsingItem() ? 3.0 : 2.0;
			full = 16.0;
		} else {
			double dmg = 3.0;
			if (e.getAttributes().hasAttribute(Attributes.ATTACK_DAMAGE)) {
				dmg = Math.max(1.0, e.getAttributeValue(Attributes.ATTACK_DAMAGE));
			}
			dps = dmg; // melee mobs swing about once a second
			full = 3.0;
		}
		return dps * CombatMath.proximityWeight(dist, full);
	}

	/** Our damage per second with the held weapon (damage × swings per second at full charge). */
	private static double ourDps(LocalPlayer p) {
		double dmg = Math.max(1.0, p.getAttributeValue(Attributes.ATTACK_DAMAGE));
		return dmg * 20.0 / Math.max(1.0F, p.getCurrentItemAttackStrengthDelay());
	}

	// ------------------------------------------------------------------ shield

	/** Shield in the off hand and not disabled by an axe hit. */
	static boolean shieldReady(LocalPlayer p) {
		ItemStack off = p.getOffhandItem();
		return off.is(Items.SHIELD) && !p.getCooldowns().isOnCooldown(off);
	}

	/**
	 * Holding right click really raises the shield: the main hand has nothing of its own to do
	 * (no block to place, food to eat, bow to draw) and the crosshair isn't on a door / chest /
	 * log that the click would open or strip.
	 */
	private static boolean shieldUsable(Minecraft client, LocalPlayer p) {
		if (!shieldReady(p)) return false;
		if (p.isUsingItem() && !p.getUseItem().is(Items.SHIELD)) return false;
		ItemStack main = p.getMainHandItem();
		boolean tool = main.is(ItemTags.AXES) || main.is(ItemTags.SHOVELS) || main.is(ItemTags.HOES);
		if (!main.isEmpty() && !main.is(ItemTags.SWORDS) && !main.is(ItemTags.PICKAXES) && !tool) return false;
		BlockHitResult b = Hands.blockUnderCrosshair(p);
		if (b != null) {
			BlockState st = client.level.getBlockState(b.getBlockPos());
			if (BlockSkills.isInteractive(st)) return false;
			if (tool && (st.is(BlockTags.LOGS) || st.is(BlockTags.DIRT) || st.is(BlockTags.CAMPFIRES)
					|| BuiltInRegistries.BLOCK.getKey(st.getBlock()).getPath().contains("copper"))) return false;
		}
		return true;
	}

	/** Puts a weapon / pickaxe in the main hand so a right click goes to the shield. */
	private static void prepShieldHand(Minecraft client, LocalPlayer p) {
		if (!shieldReady(p)) return;
		ItemStack main = p.getMainHandItem();
		if (main.isEmpty() || main.is(ItemTags.SWORDS) || main.is(ItemTags.PICKAXES)) return;
		Inventory inv = p.getInventory();
		int idx = InventoryBrain.bestWeapon(inv);
		if (idx < 0) {
			for (int i = 0; i < 9 && idx < 0; i++) {
				if (inv.getItem(i).is(ItemTags.PICKAXES)) idx = i;
			}
		}
		if (idx >= 0 && idx != McCompat.selectedSlot(inv)) {
			InventoryBrain.selectSlot(client, idx, InventoryBrain.spareHotbarSlot(inv, -1));
		}
	}

	/** Shield up toward {@code from}. */
	private void block(Motor motor, LocalPlayer p, LivingEntity from) {
		shieldWanted = true;
		aimAt(motor, p, from, 0.6, 26.0F);
	}

	// ------------------------------------------------------------------ arrows

	/** Looks for an arrow that will pass through us within ~0.7 s and plans a side-step. */
	private void detectArrow(Minecraft client, LocalPlayer p, WorldModel w) {
		if (dodgeTicks > 0) {
			dodgeTicks--;
			return;
		}
		AABB area = p.getBoundingBox().inflate(24.0, 10.0, 24.0);
		double px = p.getX(), py = p.getY(), pz = p.getZ();
		double bestT = Double.MAX_VALUE;
		Vec3 bestV = null;
		double offX = 0, offZ = 0;
		Vec3 feet = p.position();
		Vec3 selfV = new Vec3(p.getDeltaMovement().x, 0.0, p.getDeltaMovement().z);
		double[] off = new double[2];
		for (AbstractArrow a : client.level.getEntitiesOfClass(AbstractArrow.class, area,
				a -> a.getOwner() != p)) {
			Vec3 v = a.getDeltaMovement();
			if (v.x * v.x + v.z * v.z < 0.04) continue; // stuck in a wall / lying around
			// tick-by-tick flight (drag + gravity) against where our hitbox will be
			int t = CombatMath.arrowImpact(a.position(), v, feet, selfV, p.getBbWidth() * 0.5, p.getBbHeight(), 16, off);
			if (t < 0) continue;
			if (t < bestT) {
				bestT = t;
				bestV = v;
				offX = off[0];
				offZ = off[1];
			}
		}
		if (bestV == null) return;
		if (p.isBlocking() && facing(p, -bestV.x, -bestV.z, 75.0)) return; // the shield takes it
		double l = Math.sqrt(bestV.x * bestV.x + bestV.z * bestV.z);
		double sx = -bestV.z / l, sz = bestV.x / l;
		// step to the side we are already off the arrow's line; if dead centre, to the open side
		double side = offX * sx + offZ * sz;
		if (Math.abs(side) < 0.08) {
			int y = Mth.floor(py + 0.2);
			boolean leftOk = stepSafe(w, Mth.floor(px + sx), y, Mth.floor(pz + sz))
					&& w.isPassable(Mth.floor(px + sx), y, Mth.floor(pz + sz));
			side = leftOk ? 1.0 : -1.0;
		}
		double sign = Math.signum(side);
		dodgeX = sx * sign;
		dodgeZ = sz * sign;
		dodgeTicks = (int) Math.ceil(bestT) + 3;
	}

	private static boolean facing(LocalPlayer p, double dx, double dz, double maxDeg) {
		float want = Motor.yawTo(dx, dz);
		return Math.abs(Mth.wrapDegrees(want - p.getYRot())) <= maxDeg;
	}

	/** Overrides this tick's footwork with the side-step (camera untouched). */
	private boolean applyDodge(WorldModel w, Motor motor, LocalPlayer p) {
		if (dodgeTicks <= 0 || shieldWanted) return false;
		motor.forward = motor.back = motor.left = motor.right = false;
		motor.sprint = false;
		safeMove(w, motor, p, dodgeX, dodgeZ);
		return true;
	}

	// ------------------------------------------------------------------ main tick

	/**
	 * @return true when combat (fight or flee) controls the player this tick.
	 */
	boolean tick(Minecraft client, WorldModel w, Motor motor, BlockSkills blocks, boolean fightEnabled, int fleeHp) {
		LocalPlayer p = client.player;
		mc = client;
		shieldWanted = false;
		List<LivingEntity> threats = scan(client, p);
		tracker.beginTick();
		for (LivingEntity e : threats) tracker.observe(e);
		float hpNow = p.getHealth();
		// (τ ≈ 200 ticks: one unlucky burst must not look like a lost fight)
		if (lastHp >= 0.0F) dmgRate = dmgRate * 0.995 + Math.max(0.0F, lastHp - hpNow) * 0.005;
		lastHp = hpNow;
		nearestDist = Double.MAX_VALUE;
		for (LivingEntity e : threats) nearestDist = Math.min(nearestDist, p.distanceTo(e));

		if (p.hurtTime > 0) alertTicks = 80;
		else if (alertTicks > 0) alertTicks--;
		if (fleeDirAge > 0) fleeDirAge--;
		if (buildCooldown > 0) buildCooldown--;
		if (coverTicks > 0) coverTicks--;
		detectArrow(client, p, w);

		LivingEntity hiss = nearestHissing(threats, p);

		// --- a build started earlier (pillar / barrier) is finished first
		if (blocks.pillarForCombat()) {
			if (hiss != null && p.distanceTo(hiss) < 7.0) {
				blocks.cancelPillar(); // a pillar is no place to meet a creeper blast
			} else {
				int r = blocks.tickPillar(client, w, p, motor);
				status = blocks.status();
				if (r == BlockSkills.DONE) {
					perched = true;
					perchTicks = 0;
				} else if (r == BlockSkills.FAIL) {
					buildCooldown = 200;
				}
				return true;
			}
		}
		if (blocks.busyBuilding()) {
			int r = blocks.tickBarrier(client, p, motor);
			status = blocks.status();
			if (r == BlockSkills.RUN) return true;
			buildCooldown = r == BlockSkills.DONE ? 160 : 100;
		}
		if (perched && tickPerch(client, motor, p, threats, fleeHp)) return true;

		double engage = alertTicks > 0 ? 16.0 : 9.0;
		List<LivingEntity> relevant = new ArrayList<>();
		for (LivingEntity e : threats) {
			double d = p.distanceTo(e);
			boolean aiming = isRanged(e) && e.isUsingItem() && d <= 16.0;
			// a mob that is chasing us (aggressive flag, synced to the client) stays a threat until it is dead or
			// lost: walking off to explore while two husks follow us 12 blocks behind only drags the fight along
			boolean chasing = e instanceof Mob m && m.isAggressive() && d <= 20.0;
			if (d <= engage || (isHissing(e) && d < 8.0) || aiming || chasing) relevant.add(e);
		}
		relevantHp = 0.0;
		for (LivingEntity e : relevant) relevantHp += e.getHealth() + e.getAbsorptionAmount();
		if (!relevant.isEmpty()) alertTicks = Math.max(alertTicks, 60); // mid-fight: keep the wide radius

		float hp = p.getHealth();
		if (relevant.isEmpty()) {
			if (mode == Mode.FLEE && calmTicks < 30 && !threats.isEmpty()) {
				calmTicks++;
				flee(w, motor, p, threats);
				applyDodge(w, motor, p);
				status = "Fleeing";
				return true;
			}
			if (dodgeTicks > 0) { // an arrow from someone we can't see
				applyDodge(w, motor, p);
				status = "Dodging arrow";
				return true;
			}
			mode = Mode.NONE;
			target = null;
			calmTicks = 0;
			fleeTicks = 0;
			stuckTicks = 0;
			return false;
		}
		calmTicks = 0;
		prepShieldHand(client, p);

		boolean canBuild = buildCooldown == 0 && !p.getAbilities().instabuild && p.onGround()
				&& !p.isInWater() && BlockSkills.countBlocks(p.getInventory()) >= 2;
		boolean shieldOk = shieldUsable(client, p);

		// --- a creeper's fuse is burning: shield up, or get out of the blast / out of its sight
		if (hiss != null && relevant.contains(hiss)) {
			double hd = p.distanceTo(hiss);
			double ax = p.getX() - hiss.getX(), az = p.getZ() - hiss.getZ();
			target = hiss;
			// where can we be when it blows (fuse left × run speed) and what would the blast do there?
			double fuse = CombatMath.fuseLeft(((Creeper) hiss).getSwelling(1.0F));
			double runSpeed = sprintOk(p) ? 0.26 : 0.19;
			double escaped = hd + runSpeed * Math.max(0.0, fuse - 3.0); // ~3 ticks to turn and get going
			double runDamage = CombatMath.afterArmor(CombatMath.blastDamage(escaped, CombatMath.CREEPER_POWER), p.getArmorValue());
			// hit & run: a charged hit still fits in the fuse if, after it, there is time to get past the blast's
			// safe radius (blastDamage(5.5, 3) ≈ 3); the hit's knockback also pushes it ~1.5 blocks back.
			// Running away at the first hiss instead resets the fuse and the dance starts over — forever.
			float cdNow = p.getAttackStrengthScale(0.5F);
			double reachH = swingReach(p);
			double eyeH = eyeToBox(p, hiss.getBoundingBox());
			double escapeT = Math.max(0.0, 5.5 - hd - 1.5) / runSpeed + 4.0;
			if (cdNow >= 0.92F && eyeH <= reachH + 0.3 && fuse > escapeT + 2.0 && !p.isUsingItem()) {
				aimAt(motor, p, hiss, 0.5, 30.0F);
				if (eyeH <= reachH && strike(client, p)) {
					safeMove(w, motor, p, -ax, -az); // lean into the hit: sprint knockback
					motor.sprint = sprintOk(p);
				} else {
					safeMove(w, motor, p, ax, az);   // back-pedal while the crosshair gets there
				}
				mode = Mode.FIGHT;
				status = "Creeper! Hit & run";
				return true;
			}
			if (shieldOk && (runDamage > 1.0 || stuckTicks > 2)) {
				block(motor, p, hiss);
				safeMove(w, motor, p, ax, az); // edge away behind the shield
				mode = Mode.FIGHT;
				status = "Creeper! Shield up";
				return true;
			}
			if (canBuild && stuckTicks > 3 && runDamage > p.getHealth() * 0.5) {
				List<BlockPos> cells = BlockSkills.barrierToward(w, p, -ax, -az, true);
				if (!cells.isEmpty() && !cellsOccupied(client, cells)) {
					blocks.queueBarrier(cells);
					blocks.tickBarrier(client, p, motor);
					status = "Creeper! Blocking";
					return true;
				}
			}
			mode = Mode.FIGHT;
			runAway(w, motor, p, ax, az, true, List.of(hiss));
			status = "Creeper! Running";
			return true;
		}

		// --- an archer we couldn't reach: get out of its sight for a while
		if (coverTicks > 0 && coverFrom != null && coverFrom.isAlive() && relevant.contains(coverFrom)
				&& !meleeWithin(relevant, p, 4.0)) {
			mode = Mode.FLEE;
			if (shieldOk && coverFrom.isUsingItem()) {
				block(motor, p, coverFrom);
				safeMove(w, motor, p, p.getX() - coverFrom.getX(), p.getZ() - coverFrom.getZ());
			} else {
				runAway(w, motor, p, p.getX() - coverFrom.getX(), p.getZ() - coverFrom.getZ(), sprintOk(p), List.of(coverFrom));
				applyDodge(w, motor, p);
			}
			status = "Taking cover";
			return true;
		}

		boolean lowHp = hp <= fleeHp;
		boolean recovered = hp >= Math.min(p.getMaxHealth(), fleeHp + 6);
		if (mode == Mode.FLEE && !recovered) lowHp = true;
		// predictive flee (Lanchester-style race): at the damage rate we are really taking, do we die before we
		// kill what is left? Leave before the HP threshold is reached instead of finding out at 4 hearts.
		double left = 0.0;
		for (LivingEntity e : relevant) if (!(e instanceof Creeper)) left += e.getHealth() + e.getAbsorptionAmount();
		double winTicks = left / Math.max(0.05, ourDps(p) / 20.0) * 1.33 + 20.0; // ~75 % of swings land, + walking
		double deathTicks = (hp - 1.0) / Math.max(1.0E-4, dmgRate);
		if (!losing) losing = left > 0.0 && hp < p.getMaxHealth() * 0.6F && deathTicks < winTicks;
		else if (deathTicks > winTicks * 2.0 || hp >= p.getMaxHealth() - 1.0F || left <= 0.0) losing = false;
		if (losing) lowHp = true;
		// the Auto Pilot's own Time Stop window: nothing can hurt us while the world is frozen — stand and
		// finish the kills instead of running (the controller clicks the keybind back off when enough damage
		// is stacked to kill what is left)
		if (ClientStateSnapshot.INSTANCE.timeStopActive) lowHp = false;

		boolean cornered = mode == Mode.FLEE && fleeTicks > 160 && nearestDist < 2.5;
		LivingEntity archer = drawingArcher(relevant, p);
		// a pillar only helps against melee mobs: creepers blow it up, archers shoot us on top
		boolean pillarSafe = !creeperWithin(relevant, p, 8.0) && (shieldOk || archer == null);
		// cornered at low HP: tower up out of melee reach and wait to heal
		if (lowHp && canBuild && pillarSafe && (cornered || (stuckTicks > 10 && nearestDist < 3.0))) {
			blocks.startPillar(2, true);
			blocks.tickPillar(client, w, p, motor);
			status = blocks.status();
			mode = Mode.FLEE;
			return true;
		}
		if ((lowHp || !fightEnabled) && !cornered) {
			if (mode != Mode.FLEE) fleeTicks = 0;
			mode = Mode.FLEE;
			fleeTicks++;
			// an archer is aiming and nothing is in our face: back off behind the shield
			if (archer != null && shieldOk && !meleeWithin(relevant, p, 4.0) && !creeperWithin(relevant, p, 5.0)) {
				target = archer;
				block(motor, p, archer);
				safeMove(w, motor, p, p.getX() - archer.getX(), p.getZ() - archer.getZ());
				status = "Fleeing · shield up";
				return true;
			}
			// running down a tunnel? wall it off behind us
			if (canBuild && trySeal(client, w, motor, blocks, p, relevant)) {
				status = blocks.status();
				return true;
			}
			flee(w, motor, p, relevant);
			applyDodge(w, motor, p);
			status = lowHp ? "Fleeing · low HP" : "Avoiding mobs";
			return true;
		}

		mode = Mode.FIGHT;
		fight(client, w, motor, blocks, p, relevant, canBuild, shieldOk, archer);
		return true;
	}

	private static boolean sprintOk(LocalPlayer p) {
		return p.getFoodData().getFoodLevel() > 6;
	}

	/** Block the 1-wide tunnel between us and the mobs chasing us (feet + head block). */
	private boolean trySeal(Minecraft client, WorldModel w, Motor motor, BlockSkills blocks, LocalPlayer p,
			List<LivingEntity> relevant) {
		LivingEntity near = null;
		double nd = Double.MAX_VALUE;
		for (LivingEntity e : relevant) {
			double d = p.distanceTo(e);
			if (d < nd) {
				nd = d;
				near = e;
			}
		}
		if (near == null || nd < 3.0 || nd > 7.0) return false;
		double tx = near.getX() - p.getX(), tz = near.getZ() - p.getZ();
		double tl = Math.sqrt(tx * tx + tz * tz);
		if (tl < 1.0E-3) return false;
		for (LivingEntity e : relevant) { // everyone must be on that side of us
			double ex = e.getX() - p.getX(), ez = e.getZ() - p.getZ();
			double el = Math.sqrt(ex * ex + ez * ez);
			if (el > 1.0E-3 && (ex * tx + ez * tz) / (el * tl) < 0.55) return false;
		}
		List<BlockPos> cells = BlockSkills.barrierToward(w, p, tx, tz, false);
		if (cells.isEmpty() || cellsOccupied(client, cells)) return false;
		blocks.queueBarrier(cells);
		blocks.tickBarrier(client, p, motor);
		return true;
	}

	private static boolean cellsOccupied(Minecraft client, List<BlockPos> cells) {
		for (BlockPos c : cells) {
			if (!client.level.getEntities((net.minecraft.world.entity.Entity) null, new AABB(c), e -> e instanceof LivingEntity).isEmpty()) return true;
		}
		return false;
	}

	/** Standing on our pillar: don't move, hit whatever reaches up, come down once healed. */
	private boolean tickPerch(Minecraft client, Motor motor, LocalPlayer p, List<LivingEntity> threats, int fleeHp) {
		perchTicks++;
		boolean shieldOk = shieldUsable(client, p);
		LivingEntity archer = drawingArcher(threats, p);
		// a creeper at the foot of the pillar blows it (and us) up; without a shield an archer
		// just shoots us off — get down and deal with it on the ground
		if (creeperWithin(threats, p, 6.0) || (archer != null && !shieldOk)) {
			perched = false;
			return false;
		}
		boolean recovered = p.getHealth() >= Math.min(p.getMaxHealth(), fleeHp + 6);
		LivingEntity near = null;
		double nd = Double.MAX_VALUE;
		for (LivingEntity e : threats) {
			double d = p.distanceTo(e);
			if (d < nd) {
				nd = d;
				near = e;
			}
		}
		if (perchTicks > 900 || (recovered && perchTicks > 40) || (nd > 7.0 && perchTicks > 60) || p.isInWater()) {
			perched = false;
			return false;
		}
		status = "On a pillar · healing";
		double reach = swingReach(p);
		boolean swing = near != null && eyeToBox(p, near.getBoundingBox()) <= reach && p.getAttackStrengthScale(0.5F) >= 0.92F;
		if (archer != null && !swing) {
			block(motor, p, archer);
			status = "On a pillar · blocking";
			return true;
		}
		if (near != null) {
			target = near;
			aimAt(motor, p, near, 0.7, 22.0F);
			if (swing) strike(client, p);
		}
		return true;
	}

	// ------------------------------------------------------------------ fight

	private void fight(Minecraft client, WorldModel w, Motor motor, BlockSkills blocks, LocalPlayer p,
			List<LivingEntity> relevant, boolean canBuild, boolean shieldOk, LivingEntity archer) {
		// target choice (Smith's rule): kill first the mob with the highest threat ÷ (time to reach + time to
		// kill) — that order minimises the damage taken over the whole fight. The current target gets +35 %
		// (hysteresis), so the camera doesn't flick between two mobs that score about the same.
		double ourDps = ourDps(p);
		double reachNow = swingReach(p);
		LivingEntity best = null;
		double bestPrio = -1.0;
		for (LivingEntity e : relevant) {
			double d = p.distanceTo(e);
			double reachTicks = Math.max(0.0, eyeToBox(p, e.getBoundingBox()) - reachNow) / 0.22;
			double prio = CombatMath.killPriority(threatDps(e, d), e.getHealth() + e.getAbsorptionAmount(), ourDps, reachTicks);
			if (e == target && target.isAlive()) prio *= 1.35;
			if (prio > bestPrio) {
				bestPrio = prio;
				best = e;
			}
		}
		if (best != target) spacing.reset();
		target = best;
		if (target == null) return;

		int weapon = InventoryBrain.bestWeapon(p.getInventory());
		if (weapon >= 0 && weapon != McCompat.selectedSlot(p.getInventory())) {
			InventoryBrain.selectSlot(client, weapon, InventoryBrain.spareHotbarSlot(p.getInventory(), -1));
		}

		aimAt(motor, p, target, 0.6, 24.0F);

		double dist = p.distanceTo(target);
		double reach = swingReach(p);
		double eyeDist = eyeToBox(p, target.getBoundingBox());
		float cooldown = p.getAttackStrengthScale(0.5F);
		boolean ready = cooldown >= 0.9F;
		int crowd = 0;
		for (LivingEntity e : relevant) if (p.distanceTo(e) < 6.0) crowd++;

		// away vector (from weighted crowd centre)
		double ax = 0, az = 0;
		for (LivingEntity e : relevant) {
			double d = Math.max(0.6, p.distanceTo(e));
			ax += (p.getX() - e.getX()) / (d * d);
			az += (p.getZ() - e.getZ()) / (d * d);
		}
		double toTx = target.getX() - p.getX(), toTz = target.getZ() - p.getZ();

		// aim first; click when the crosshair is on the mob, or (Aim Silent) when the feature would resolve the hit
		boolean canHit = eyeDist <= reach && canSwingAt(p, target);

		if (target instanceof Creeper) {
			fightCreeper(client, w, motor, blocks, p, dist, canHit, ready, shieldOk, canBuild, toTx, toTz);
			applyDodge(w, motor, p);
			return;
		}

		boolean ranged = isRanged(target);
		boolean drawing = ranged && target.isUsingItem();
		boolean justShot = lastDrawing && !drawing;
		lastDrawing = drawing;

		// --- crit jump: jump at full cooldown and strike while falling
		if (critJump) {
			if (!p.onGround() && p.getDeltaMovement().y < -0.05 && canHit && cooldown >= 0.9F) {
				strike(client, p);
				retreatTicks = crowd >= 2 ? 14 : 8;
				critJump = false;
			} else if (p.onGround() && p.getDeltaMovement().y <= 0.0) {
				critJump = false;
			}
			safeMove(w, motor, p, toTx, toTz);
			status = "Fighting " + target.getName().getString();
			return;
		}

		// ---- geometry from the α-β track: hitbox gap, how fast it shrinks, when the mob can reach us
		CombatMath.Track tr = tracker.observe(target);
		Vec3 selfV = p.getDeltaMovement();
		double rx = tr.x - p.getX(), rz = tr.z - p.getZ();
		double rlen = Math.max(1.0E-3, Math.sqrt(rx * rx + rz * rz));
		double ux = rx / rlen, uz = rz / rlen;
		double relVx = tr.vx - selfV.x, relVz = tr.vz - selfV.z;
		double gap = CombatMath.boxGap(rlen, p.getBbWidth(), target.getBbWidth());
		double gapRate = rx / rlen * relVx + rz / rlen * relVz;            // < 0: closing in
		double mobClosing = Math.max(0.0, -(tr.vx * ux + tr.vz * uz));     // the mob's own speed toward us
		double contactR = CombatMath.MOB_ATTACK_REACH + (p.getBbWidth() + target.getBbWidth()) * 0.5;
		double mobTtc = CombatMath.timeToContact(rx, rz, relVx, relVz, contactR + 0.15);
		float delay = p.getCurrentItemAttackStrengthDelay();
		double tReady = CombatMath.ticksUntilCharged(cooldown, 0.92F, delay);
		// our hit reaches this gap; the mob's attack box (+ what it closes during our ~3-tick reaction) that one
		double hitGap = Math.max(0.5, reach - p.getBbWidth() * 0.5 - 0.15);
		double mobGap = CombatMath.MOB_ATTACK_REACH + 0.2 + mobClosing * 3.0;
		boolean swingNow = canHit && cooldown >= 0.92F;

		// what the shield should face while we wait for the next swing
		LivingEntity blockFrom = null;
		if (shieldOk && !swingNow) {
			if (!ranged && crowd <= 2 && mobTtc < 6.0 && tReady > mobTtc) blockFrom = target; // it hits before we can
			else if (archer != null && p.distanceTo(archer) > 3.0 && !meleeWithin(relevant, p, 4.0)) blockFrom = archer;
			else if (crowd >= 2 && stuckTicks > 5) blockFrom = target;                         // pinned down
		}

		if (swingNow) {
			// (the shield drops this tick; strike() waits until it is really down)
			boolean crit = crowd <= 1 && p.onGround() && !p.isInWater()
					&& eyeDist < Math.min(reach, vanillaReach(p)) - 0.4
					&& target.getHealth() > 3.0F && !p.isUsingItem() && !autoCrit
					&& (mobTtc > 8.0 || ranged); // a crit jump takes ~8 ticks: only when the mob can't hit us meanwhile
			if (crit) {
				motor.jump = true;
				critJump = true;
			} else {
				strike(client, p);
			}
		} else if (blockFrom != null) {
			block(motor, p, blockFrom);
			retreatTicks = 0;
			if (blockFrom == target && gap > hitGap - 0.2) {
				safeMove(w, motor, p, toTx, toTz); // keep closing in (slowly) behind the shield
			} else if (crowd >= 2) {
				safeMove(w, motor, p, ax, az);
			}
			status = blockFrom == archer ? "Blocking arrows" : "Shield up · " + target.getName().getString();
			trackApproach(p, ranged, dist, relevant);
			return;
		}

		if (ranged) {
			// archers: still close all the way in — holding at Aim Silent range just eats arrows
			if (dist > vanillaReach(p) - 0.3) {
				// skeletons aim where we are, not where we will be: keep sliding sideways while
				// the bow is drawn and only switch sides right after it shoots; sprint straight in
				// while it reloads
				if (justShot) strafeDir = -strafeDir;
				double side = drawing && dist > 3.5 ? 0.9 : (dist > 7.0 ? 0.3 : 0.0);
				double mx = toTx - toTz * side * strafeDir;
				double mz = toTz + toTx * side * strafeDir;
				safeMove(w, motor, p, mx, mz);
				motor.sprint = dist > 3.0 && sprintOk(p);
			} else if (crowd >= 2) {
				safeMove(w, motor, p, ax, az);
			}
		} else {
			// ---- spacing (PD on the hitbox gap): stay where our sword reaches but its arm doesn't; step in
			// only when the swing will be charged on arrival, back off while it recharges
			double want = tReady <= 2.0 ? hitGap - 0.45 : Math.max(mobGap, hitGap - 0.1);
			int radial = spacing.command(gap, gapRate, want);
			double mx = ux * radial, mz = uz * radial;
			if (crowd >= 2) {
				// potential field: 1/d² push from every other mob nearby + a circle-strafe, so they can't surround us
				double px = 0.0, pz = 0.0;
				for (LivingEntity e : relevant) {
					if (e == target) continue;
					double ex = p.getX() - e.getX(), ez = p.getZ() - e.getZ();
					double d2 = Math.max(0.36, ex * ex + ez * ez);
					if (d2 > 36.0) continue;
					px += ex / d2 * 2.0;
					pz += ez / d2 * 2.0;
				}
				mx += px - uz * 0.5 * strafeDir;
				mz += pz + ux * 0.5 * strafeDir;
			}
			if (mx * mx + mz * mz > 0.04) {
				safeMove(w, motor, p, mx, mz);
				motor.sprint = radial > 0 && gap > hitGap + 1.5 && sprintOk(p);
			}
		}
		if (!ranged && ++strafeTimer > 40) {
			strafeTimer = 0;
			strafeDir = -strafeDir;
		}
		trackApproach(p, ranged, dist, relevant);
		applyDodge(w, motor, p);
		status = (crowd >= 2 ? "Kiting " + crowd + " mobs" : "Fighting " + target.getName().getString());
	}

	/** Archer not getting closer for 5 s (on a ledge, across a ravine...)? Take cover instead. */
	private void trackApproach(LocalPlayer p, boolean ranged, double dist, List<LivingEntity> relevant) {
		if (!ranged) {
			trackTarget = null;
			return;
		}
		if (target != trackTarget) {
			trackTarget = target;
			approachBest = dist;
			approachTicks = 0;
			return;
		}
		if (dist < approachBest - 0.75) {
			approachBest = dist;
			approachTicks = 0;
		} else if (++approachTicks > 100 && !meleeWithin(relevant, p, 4.0)) {
			coverFrom = target;
			coverTicks = 120;
			approachTicks = 0;
			approachBest = dist;
		}
	}

	private void fightCreeper(Minecraft client, WorldModel w, Motor motor, BlockSkills blocks, LocalPlayer p,
			double dist, boolean canHit, boolean ready, boolean shieldOk, boolean canBuild, double toTx, double toTz) {
		// without a shield a creeper blast at low HP is a death sentence: keep it at arm's length
		boolean careful = !shieldOk && p.getHealth() + p.getArmorValue() * 0.6F < 15.0F;
		if (careful) {
			if (canBuild && trySeal(client, w, motor, blocks, p, List.of(target))) {
				status = blocks.status();
				return;
			}
			if (dist < 5.0) runAway(w, motor, p, -toTx, -toTz, sprintOk(p), List.of(target));
			else if (dist < 7.0) safeMove(w, motor, p, -toTx, -toTz);
			status = "Creeper · keeping away";
			return;
		}
		if (canHit && ready) {
			// keep running into it while clicking: a sprint hit knocks it back much further
			safeMove(w, motor, p, toTx, toTz);
			motor.sprint = sprintOk(p);
			if (strike(client, p)) retreatTicks = 24;
		} else if (retreatTicks > 0 || (dist < 3.8 && !ready)) {
			// back off to a safe distance before the next poke
			retreatTicks = dist >= 5.0 ? 0 : Math.max(0, retreatTicks - 1);
			safeMove(w, motor, p, -toTx, -toTz);
		} else if (ready) {
			safeMove(w, motor, p, toTx, toTz);
			motor.sprint = sprintOk(p);
		} else if (dist < 5.0) {
			safeMove(w, motor, p, -toTx, -toTz);
		}
		status = "Fighting Creeper";
	}

	/** Our vanilla swing reach (crosshair raycast range, minus a little slack). */
	private static double vanillaReach(LocalPlayer p) {
		return Math.max(2.5, p.entityInteractionRange() - 0.25);
	}

	/**
	 * Swing reach with the player's features factored in: Aim Silent resolves the hit server-side out to
	 * {@code aimMaxReach}, so when that feature is on the bot holds at sword's-length-plus instead of
	 * face-hugging every mob — the spacing controller, the kill-priority clock and the creeper poke all
	 * follow this number.
	 */
	private static double swingReach(LocalPlayer p) {
		double r = vanillaReach(p);
		ClientStateSnapshot s = ClientStateSnapshot.INSTANCE;
		if (s.aimSilentEnabled) r = Math.max(r, s.aimMaxReach - 0.5);
		return r;
	}

	/**
	 * May we swing at {@code t} right now? Vanilla wants the crosshair exactly on the box; Aim Silent swings
	 * whenever the feature itself would resolve a hit (weapon in hand, inside the FOV cone, line of sight) —
	 * swinging without that gate would just mine the wall behind the mob.
	 */
	private static boolean canSwingAt(LocalPlayer p, LivingEntity t) {
		ClientStateSnapshot s = ClientStateSnapshot.INSTANCE;
		if (!s.aimSilentEnabled) return Hands.lookingAt(p, t);
		CombatAimFeature.AimTargetResult best =
				CombatAimFeature.findBestTarget(p, s.toAimConfig(), s.aimMaxReach, 1.0F);
		return best != null && best.entity() == t;
	}

	/** One real left click — only when the swing would actually land and the shield is down. */
	private boolean strike(Minecraft client, LocalPlayer p) {
		if (target == null || !target.isAlive() || !canSwingAt(p, target)) return false;
		if (p.isUsingItem()) return false; // vanilla ignores clicks while the shield is up
		Hands.tapAttack(client);
		return true;
	}

	LivingEntity target() {
		return target;
	}

	/** Total health left in the threats being fought this tick (Time Stop release check). */
	double relevantHealth() {
		return relevantHp;
	}

	// ------------------------------------------------------------------ flee

	private void flee(WorldModel w, Motor motor, LocalPlayer p, List<LivingEntity> threats) {
		double ax = 0, az = 0;
		for (LivingEntity e : threats) {
			double d = Math.max(0.6, p.distanceTo(e));
			ax += (p.getX() - e.getX()) / (d * d);
			az += (p.getZ() - e.getZ()) / (d * d);
		}
		runAway(w, motor, p, ax, az, sprintOk(p), hideTargets(threats, p));
	}

	/**
	 * Picks the safest open direction roughly away from (ax, az) and sprints along it. Each of 16
	 * directions is walked ahead up to 5 blocks; a spot out of sight of {@code hideFrom} (around
	 * a corner) scores high — a creeper that loses sight of us defuses, an archer can't shoot.
	 */
	private void runAway(WorldModel w, Motor motor, LocalPlayer p, double ax, double az, boolean sprint,
			List<LivingEntity> hideFrom) {
		double len = Math.sqrt(ax * ax + az * az);
		if (len < 1.0E-4) {
			double yaw = Math.toRadians(p.getYRot());
			ax = Math.sin(yaw);
			az = -Math.cos(yaw);
			len = 1.0;
		}
		ax /= len;
		az /= len;
		if (--rethink <= 0 || fleeDirAge <= 0) {
			rethink = 4;
			boolean hasPrev = fleeDirAge > 0;
			double bestScore = -Double.MAX_VALUE;
			double bx = ax, bz = az;
			int bestRun = 0;
			for (int i = 0; i < 16; i++) {
				double ang = i * (Math.PI * 2.0 / 16.0);
				double dx = Math.cos(ang), dz = Math.sin(ang);
				int[] probe = probeRun(w, p, dx, dz, hideFrom);
				if (probe[0] < 0) continue; // lava / cliff
				double away = dx * ax + dz * az;
				double score = away + Math.min(probe[0], 4) * 0.3;
				if (probe[0] == 0) score -= 1.5;
				if (probe[1] > 0) score += 2.2 - probe[1] * 0.3;
				if (!hideFrom.isEmpty() && away < -0.3) score -= 1.0; // never run back past the danger
				// hysteresis: prefer to keep running the way we already run (no camera whiplash)
				if (hasPrev) score += (dx * fleeDirX + dz * fleeDirZ) * 0.6;
				if (score > bestScore) {
					bestScore = score;
					bx = dx;
					bz = dz;
					bestRun = probe[0];
				}
			}
			fleeDirX = bx;
			fleeDirZ = bz;
			fleeRun = bestRun;
		}
		fleeDirAge = 25;
		boolean blocked = p.horizontalCollision && p.getDeltaMovement().horizontalDistanceSqr() < 0.002;
		if (fleeRun <= 0 || blocked) stuckTicks++;
		else stuckTicks = 0;
		motor.look(Motor.yawTo(fleeDirX, fleeDirZ), 5.0F, 22.0F);
		if (motor.yawError(p) < 50.0F) {
			motor.forward = true;
			motor.sprint = sprint;
		} else {
			safeMove(w, motor, p, fleeDirX, fleeDirZ);
		}
		if (p.horizontalCollision && p.onGround()) motor.jump = true;
		if (p.isInWater()) motor.jump = true;
	}

	/**
	 * Walks a direction ahead: {run length 0..5 (-1 = deadly first step), first step that is out
	 * of sight of every mob in hideFrom (0 = none)}.
	 */
	private int[] probeRun(WorldModel w, LocalPlayer p, double dx, double dz, List<LivingEntity> hideFrom) {
		int y = Mth.floor(p.getY() + 0.2);
		int run = 0, hideAt = 0;
		for (int k = 1; k <= 5; k++) {
			int x = Mth.floor(p.getX() + dx * k);
			int z = Mth.floor(p.getZ() + dz * k);
			if (!stepSafe(w, x, y, z)) {
				if (k == 1) return new int[]{-1, 0};
				break;
			}
			if (w.isPassable(x, y, z) && w.isPassable(x, y + 1, z)) {
				int ny = y;
				while (ny > y - 3 && w.isPassable(x, ny - 1, z) && !w.isWater(x, ny - 1, z)) ny--;
				y = ny;
			} else if (w.isStandable(x, y, z) && w.isPassable(x, y + 1, z) && w.isPassable(x, y + 2, z)) {
				y = y + 1; // one-block step up
			} else {
				break;
			}
			run = k;
			if (hideAt == 0 && !hideFrom.isEmpty() && hiddenFrom(hideFrom, new Vec3(x + 0.5, y + 1.5, z + 0.5))) {
				hideAt = k;
			}
		}
		return new int[]{run, hideAt};
	}

	/** No line of sight from any of these mobs' eyes to the spot (head height). */
	private boolean hiddenFrom(List<LivingEntity> from, Vec3 spot) {
		if (mc == null || mc.level == null) return false;
		for (LivingEntity e : from) {
			HitResult h = mc.level.clip(new ClipContext(e.getEyePosition(), spot, ClipContext.Block.COLLIDER,
					ClipContext.Fluid.NONE, e));
			if (h.getType() == HitResult.Type.MISS) return false;
		}
		return true;
	}

	/** Never walk into lava/fire or off a drop deeper than 3 blocks. */
	static boolean stepSafe(WorldModel w, int x, int y, int z) {
		if (w.isLava(x, y, z) || w.isLava(x, y + 1, z)) return false;
		for (int d = 1; d <= 4; d++) {
			if (w.isLava(x, y - d, z)) return false;
			if (w.isStandable(x, y - d, z) || w.isWater(x, y - d, z)) return true;
			if (!w.isPassable(x, y - d, z)) return true;
		}
		return false;
	}

	/** moveWorld with a cliff/lava guard; tries sidestepping if the direct way is unsafe. */
	static void safeMove(WorldModel w, Motor motor, LocalPlayer p, double vx, double vz) {
		double len = Math.sqrt(vx * vx + vz * vz);
		if (len < 1.0E-4) return;
		vx /= len;
		vz /= len;
		int y = Mth.floor(p.getY() + 0.2);
		double[][] tries = {{vx, vz}, {vx - vz * 0.8, vz + vx * 0.8}, {vx + vz * 0.8, vz - vx * 0.8}, {-vz, vx}, {vz, -vx}};
		for (double[] t : tries) {
			int x = Mth.floor(p.getX() + t[0] * 0.9);
			int z = Mth.floor(p.getZ() + t[1] * 0.9);
			if (stepSafe(w, x, y, z)) {
				motor.moveWorld(p, t[0], t[1]);
				if (p.horizontalCollision && p.onGround()) motor.jump = true;
				return;
			}
		}
	}

	static double eyeToBox(LocalPlayer p, AABB b) {
		Vec3 e = p.getEyePosition();
		double cx = Mth.clamp(e.x, b.minX, b.maxX);
		double cy = Mth.clamp(e.y, b.minY, b.maxY);
		double cz = Mth.clamp(e.z, b.minZ, b.maxZ);
		double dx = e.x - cx, dy = e.y - cy, dz = e.z - cz;
		return Math.sqrt(dx * dx + dy * dy + dz * dz);
	}
}
