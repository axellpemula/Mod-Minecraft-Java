package com.axell.voidclient.client.autopilot;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.axell.voidclient.autopilot.AutoPilotOre;
import com.axell.voidclient.client.ClientStateSnapshot;
import com.axell.voidclient.client.ReturnByDeathClientController;
import com.axell.voidclient.client.TimeStopCinematicController;
import com.axell.voidclient.client.TimeStopClientController;
import com.axell.voidclient.client.VoidModClient;
import com.axell.voidclient.client.gui.CrimsonTheme;
import com.axell.voidclient.client.gui.VoidBackpackScreen;
import com.axell.voidclient.compat.McCompat;
import com.axell.voidclient.network.VoidNetworking;
import com.google.gson.JsonObject;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

/**
 * Auto Pilot: an AI that plays the local player like a real human miner.
 *
 * <p>It drives the actual inputs (movement keys, camera, attack/use, inventory clicks), so
 * everything you see — walking, digging staircases, opening the inventory, eating, fighting —
 * is the normal game reacting to "key presses". It knows where ores are (scanner) and
 * plans a route straight to them (A* that can dig), while staying safe from lava, water,
 * drops and mobs.
 */
public final class AutoPilotController {
	private enum Phase { SEARCH, PLAN, TRAVEL, MINE, COLLECT, EAT, TORCH, TRASH, BACKPACK, CRAFT, EQUIP }

	private static final int BLACKLIST_TICKS = 1200;
	private static final int AVOID_TICKS = 2400;

	private static boolean running;
	private static boolean paused;
	private static boolean localHalt;
	private static String status = "";
	private static long tick;

	private static final Motor motor = new Motor();
	private static final CombatBrain combat = new CombatBrain();
	private static final OreScanner scanner = new OreScanner();
	private static WorldModel model;
	private static final Workshop workshop = new Workshop();
	private static final BlockSkills blocks = new BlockSkills();
	private static float scanYaw = Float.NaN;
	private static boolean rescuePillar;
	/** Walking down to drops that fell off a high ledge (uses the explore route machinery). */
	private static boolean fetchingDrops;
	/** Ore positions we broke without sweeping the drops yet — chain-mining goes on, one sweep collects all. */
	private static final List<DropSpot> dropSpots = new ArrayList<>();
	private static int collectStuckTicks;
	private static BlockPos collectLastFeet;

	private record DropSpot(BlockPos pos, long born) {
	}

	private static Phase phase = Phase.SEARCH;
	private static int phaseTicks;
	private static boolean wasInCombat;
	// ---- Time Stop usage (stage 6): the AI clicks the real keybind when a fight turns critical
	/** Ticks left to wait for the last Time Stop tap to take effect (wind-up + cinematic). */
	private static int tsTapWait;
	/** What the last tap asked for: the feature state we expect to reach. */
	private static boolean tsTapActive;
	/** We turned Time Stop on and are responsible for clicking it back off. */
	private static boolean tsArmed;
	/** Ticks spent inside our own freeze window. */
	private static int tsHold;
	/** Cooldown after a finished / failed window so the keybind cannot be machine-gunned. */
	private static int tsCooldown;

	// mining
	private static OreScanner.OreHit target;
	private static boolean exploring;
	private static float exploreYaw = Float.NaN;
	private static int exploreFails;
	/** Goals the strip-mine already tried (and the direction that just failed): pick fresh ground next. */
	private static final Set<Long> exploreSeen = new HashSet<>();
	private static float lastExploreFailYaw = Float.NaN;
	private static PathFinder finder;
	private static List<PathFinder.Step> path = List.of();
	private static int stepIdx;
	private static int mined;
	private static String missingTool = "";
	private static int fullInventoryTicks;

	// breaking
	private static BlockPos breakTarget;
	private static BlockPos lastBreak;
	private static int breakTicksOnBlock;

	// stall detection
	private static double bestProgress = Double.MAX_VALUE;
	private static int stallTicks;
	private static int replansThisStep;
	/** Stalls in a row at the same spot (survives re-planning, unlike replansThisStep). */
	private static BlockPos stallFeet;
	private static int stallStrikes;

	private static final Map<Long, Long> blacklist = new HashMap<>();
	private static final Map<Long, Long> avoidCells = new HashMap<>();

	// maintenance sub-phases
	private static int subStep;
	private static int subTimer;
	private static Screen botScreen;
	private static Class<?> expectScreenClass;
	private static long expectScreenUntil;
	private static long nextCraftTick;
	private static final Set<Integer> sentSlots = new HashSet<>();
	private static boolean eating;
	private static int foodAtStart;
	private static float trashYaw;
	private static long nextEatTick, nextTorchTick, nextTrashTick, nextBackpackTick;
	private static BlockPos lastTorch;
	private static long nextEquipTick;
	private static int equipTries;
	/** Combat wants the real right click held this tick (shield raised). */
	private static boolean combatShield;

	private AutoPilotController() {
	}

	// =================================================================== public hooks

	/** What the bot is doing right now (HUD line; also printed by the CI combat audit). */
	public static String statusText() {
		return status;
	}

	/** CI counters (MoveAudit): route re-plans and stall events since the game started. */
	public static int routeRestarts, stallEvents;

	/** CI: checks the path-following geometry (null = all fine). */
	public static String moveMathSelfTest() {
		return PathFollower.selfTest();
	}

	/** CI: checks the combat formulas (null = all fine). */
	public static String combatMathSelfTest() {
		return CombatMath.selfTest();
	}

	/** CI: reports how many cliff-edge steps the planner's route takes over a dug pit ("ok …" or "FAIL …"). */
	public static String hazardPathSelfTest(Minecraft mc) {
		if (mc == null || mc.level == null || mc.player == null) return "FAIL no level";
		return PathFinder.hazardSelfTest(mc.level, mc.player);
	}

	public static boolean isControlling() {
		return running && !paused;
	}

	public static boolean isLookLocked() {
		return isControlling();
	}

	public static boolean isEating() {
		return isControlling() && eating;
	}

	public static Input playerInput() {
		return motor.toPlayerInput();
	}

	public static Vec2 movementVector() {
		return motor.movementVector();
	}

	static LivingEntity combatTarget() {
		return combat.target();
	}

	public static void reset() {
		Minecraft client = Minecraft.getInstance();
		if (running && client != null) {
			stop(client);
		}
		running = false;
		paused = false;
		localHalt = false;
		model = null;
		scanner.reset();
	}

	// =================================================================== lifecycle

	private static void start(Minecraft client) {
		running = true;
		paused = false;
		phase = Phase.SEARCH;
		phaseTicks = 0;
		target = null;
		exploring = false;
		exploreYaw = Float.NaN;
		exploreFails = 0;
		exploreSeen.clear();
		lastExploreFailYaw = Float.NaN;
		dropSpots.clear();
		collectStuckTicks = 0;
		collectLastFeet = null;
		finder = null;
		path = List.of();
		mined = 0;
		missingTool = "";
		breakTarget = null;
		blacklist.clear();
		avoidCells.clear();
		combat.reset();
		scanner.reset();
		motor.clearKeys();
		motor.resetAim();
		blocks.reset();
		scanYaw = Float.NaN;
		rescuePillar = false;
		fetchingDrops = false;
		stallFeet = null;
		stallStrikes = 0;
		eating = false;
		botScreen = null;
		expectScreenClass = null;
		nextCraftTick = 0;
		nextEquipTick = 0;
		equipTries = 0;
		combatShield = false;
		workshop.reset();
		fullInventoryTicks = 0;
		status = "Starting";
		if (client.player != null) {
			McCompat.message(client.player, Component.literal("⛏ Auto Pilot ").withStyle(ChatFormatting.LIGHT_PURPLE)
					.append(Component.literal("engaged").withStyle(ChatFormatting.GREEN)), true);
		}
	}

	private static void stop(Minecraft client) {
		running = false;
		paused = false;
		motor.clearKeys();
		motor.resetAim();
		breakTarget = null;
		blocks.reset();
		rescuePillar = false;
		stopEating(client);
		Hands.releaseAll(client);
		closeBotScreen(client);
		if (client.gameMode != null && client.gameMode.isDestroying()) {
			client.gameMode.stopDestroyBlock();
		}
		if (client.player != null && client.player.isSprinting()) {
			client.player.setSprinting(false);
		}
		status = "";
	}

	/** Bot decides to stop by itself (target reached, died, no pickaxe...). */
	private static void halt(Minecraft client, String reason) {
		localHalt = true;
		JsonObject o = new JsonObject();
		o.addProperty("reason", reason);
		sendAction("ap_stop", o);
		if (client.player != null) {
			McCompat.message(client.player, Component.literal("⛏ Auto Pilot: ").withStyle(ChatFormatting.LIGHT_PURPLE)
					.append(Component.literal(reason).withStyle(ChatFormatting.WHITE)), true);
		}
		stop(client);
	}

	// =================================================================== main tick

	public static void onClientTick(Minecraft client) {
		ClientStateSnapshot s = ClientStateSnapshot.INSTANCE;
		if (!s.autoPilot) localHalt = false;
		boolean want = s.autoPilot && !localHalt && client.player != null && client.level != null;
		if (!want) {
			if (running) stop(client);
			return;
		}
		if (!running) start(client);

		LocalPlayer p = client.player;
		tick++;
		motor.clearKeys();

		if (p.isDeadOrDying() || p.getHealth() <= 0.0F) {
			halt(client, "stopped (you died)");
			return;
		}

		// adopt a menu we asked the server to open (crafting table, furnace, Void Backpack)
		BotCursor.tick(client);
		if (expectScreenClass != null) {
			if (client.screen != null && expectScreenClass.isInstance(client.screen)) {
				ownScreen(client.screen);
				expectScreenClass = null;
			} else if (tick > expectScreenUntil) {
				expectScreenClass = null;
			}
		}

		String pause = null;
		if (p.isSpectator()) pause = "spectator";
		else if (ReturnByDeathClientController.isActive() || TimeStopCinematicController.isInputLocked()) pause = "cinematic";
		else if (client.screen != null && client.screen != botScreen) pause = "menu open";
		if (pause != null) {
			if (!paused) {
				breakTarget = null;
				stopEating(client);
				Hands.releaseAll(client);
				motor.resetAim();
				if (client.gameMode != null && client.gameMode.isDestroying()) {
					client.gameMode.stopDestroyBlock();
				}
			}
			if (!paused && phase == Phase.CRAFT) workshop.interrupt();
			paused = true;
			status = "Paused · " + pause;
			return;
		}
		if (paused) {
			paused = false;
			if (phase == Phase.TRASH || phase == Phase.BACKPACK || phase == Phase.CRAFT) {
				workshop.interrupt();
				finishMaintenance();
			}
		}

		if (model == null || model.world != client.level || model.player != p) {
			model = new WorldModel(client.level, p);
		}
		if (tick % 40 == 0) model.invalidateToolCache();
		phaseTicks++;

		if (s.apOreMask == 0) {
			halt(client, "no ore selected");
			return;
		}
		scanner.tick(client.level, p.blockPosition(), s.apRadius, s.apOreMask, s.apMinY, s.apMaxY);

		// ---- 0. falling to our death? water bucket save (always on)
		if (blocks.tickMlg(client, p, motor)) {
			if (botScreen != null) {
				workshop.interrupt();
				closeBotScreen(client);
				finishMaintenance();
			}
			stopEating(client);
			breakTarget = null;
			status = blocks.status();
			finishTick(client, p);
			return;
		}

		// ---- 0.5 survival: drowning, on fire, swimming in lava — get out first, everything else waits
		if (escapeDanger(p)) {
			if (botScreen != null) {
				workshop.interrupt();
				closeBotScreen(client);
				finishMaintenance();
			}
			stopEating(client);
			breakTarget = null;
			finishTick(client, p);
			return;
		}

		// ---- 0.6 leverage what the player already enabled: Time Stop when the fight turns critical
		tickTimeStop(client, p, s);

		// ---- 1. survival first: fight / flee (may pillar up / wall off with blocks)
		combat.autoCrit = s.autoCritEnabled;
		if (combat.tick(client, model, motor, blocks, s.apFight, s.apFleeHp)) {
			if (blocks.pillaring() && !blocks.pillarForCombat()) {
				blocks.cancelPillar(); // a route climb gets interrupted by the fight
				rescuePillar = false;
			}
			if (botScreen != null || phase == Phase.CRAFT) {
				workshop.interrupt();
				closeBotScreen(client);
				finishMaintenance();
			}
			stopEating(client);
			breakTarget = null;
			status = combat.status();
			combatShield = combat.wantsShield();
			wasInCombat = true;
			finishTick(client, p);
			return;
		}
		if (wasInCombat) {
			wasInCombat = false;
			if (phase == Phase.EAT) phase = Phase.SEARCH;
			restartRoute();
		}

		// ---- 2. maintenance in progress
		if (botScreen != null && client.screen == botScreen) {
			BotCursor.tickDriver(client);
		}
		switch (phase) {
			case CRAFT -> tickCraft(client, p, s);
			case EAT -> tickEat(client, p, s);
			case EQUIP -> tickEquip(client, p);
			case TORCH -> tickTorch(client, p);
			case TRASH -> tickTrash(client, p);
			case BACKPACK -> tickBackpack(client, p);
			default -> {
				if (!maybeStartMaintenance(client, p, s)) {
					tickMining(client, p, s);
				}
			}
		}
		finishTick(client, p);
	}

	private static void finishTick(Minecraft client, LocalPlayer p) {
		motor.applyRotation(p);
		boolean canSprint = p.getFoodData().getFoodLevel() > 6 || p.getAbilities().mayfly;
		if (motor.sprint && motor.forward && canSprint) {
			if (!p.isSprinting()) p.setSprinting(true);
		} else if (p.isSprinting() && !motor.forward) {
			p.setSprinting(false);
		}
		// press the real keys: WASD / jump, left click held while the crosshair is on the block
		// being mined, right click held while eating
		if (breakTarget != null) Hands.wantBreak(breakTarget);
		Hands.wantHoldUse(eating || combatShield);
		combatShield = false;
		Hands.commit(client, motor);
	}

	// =================================================================== mining loop

	private static BlockPos feet(LocalPlayer p) {
		return BlockPos.containing(p.getX(), p.getY() + 0.25, p.getZ());
	}

	private static void tickMining(Minecraft client, LocalPlayer p, ClientStateSnapshot s) {
		switch (phase) {
			case SEARCH -> doSearch(client, p, s);
			case PLAN -> doPlan(client, p, s);
			case TRAVEL -> doTravel(client, p, s);
			case MINE -> doMine(client, p, s);
			case COLLECT -> doCollect(client, p);
			default -> phase = Phase.SEARCH;
		}
	}

	private static void setPhase(Phase next) {
		if (next != phase) scanYaw = Float.NaN;
		phase = next;
		phaseTicks = 0;
	}

	private static void restartRoute() {
		routeRestarts++;
		breakTarget = null;
		finder = null;
		path = List.of();
		if (target != null || exploring) {
			BlockPos goal = exploring ? exploreGoalPos : target.pos();
			pendingPlanGoal = goal;
			setPhase(Phase.PLAN);
		} else {
			setPhase(Phase.SEARCH);
		}
	}

	private static BlockPos exploreGoalPos;
	private static BlockPos pendingPlanGoal;

	private static void doSearch(Minecraft client, LocalPlayer p, ClientStateSnapshot s) {
		breakTarget = null;
		fetchingDrops = false;
		// pick only from a complete scan: choosing from half a map is how the bot ends up walking to the
		// buried single ore while a whole open vein sits one chunk over
		OreScanner.OreHit hit = scanner.hasFullPass() ? pickTarget(client, p, s) : null;
		if (hit == null) missingTool = "";
		if (hit != null) {
			target = hit;
			exploring = false;
			exploreFails = 0;
			beginPlan(p, hit.pos(), s);
			return;
		}
		if (!scanner.hasFullPass()) {
			status = "Scanning for ores…";
			if (Float.isNaN(scanYaw)) scanYaw = p.getYRot();
			// calm look-around (left/right sweep) while "thinking", never a full spin
			motor.look(scanYaw + Mth.sin(phaseTicks * 0.045F) * 35.0F, 12.0F, 5.0F);
			return;
		}
		// nothing in range → strip-mine forward to discover new chunks
		target = null;
		BlockPos f = feet(p);
		if (Float.isNaN(exploreYaw)) exploreYaw = chooseExploreYaw(p, f, s);
		exploreGoalPos = exploreGoal(f, exploreYaw, s);
		exploring = true;
		beginPlan(p, exploreGoalPos, s);
	}

	/** Where a strip-mine in {@code yaw} ends up: 20 blocks forward, at the wanted mining level. */
	private static BlockPos exploreGoal(BlockPos f, float yaw, ClientStateSnapshot s) {
		double rad = Math.toRadians(yaw);
		int gy = Mth.clamp(f.getY(), s.apMinY + 1, Math.max(s.apMinY + 1, s.apMaxY - 1));
		return new BlockPos(
				Mth.floor(f.getX() + 0.5 - Math.sin(rad) * 20.0),
				gy,
				Mth.floor(f.getZ() + 0.5 + Math.cos(rad) * 20.0));
	}

	/**
	 * Direction for the next strip: the one whose goal lies furthest from every goal we already tried, so the bot
	 * pushes into fresh ground instead of re-mining the same corridor. The direction that just failed is skipped,
	 * and with no history (or on a tie) the current facing wins.
	 */
	private static float chooseExploreYaw(LocalPlayer p, BlockPos f, ClientStateSnapshot s) {
		float base = Math.round(p.getYRot() / 90.0F) * 90.0F;
		float bestYaw = base;
		double bestScore = Double.NEGATIVE_INFINITY;
		for (int k = 0; k < 4; k++) {
			float yaw = base + k * 90.0F;
			if (!Float.isNaN(lastExploreFailYaw) && Mth.wrapDegrees(yaw - lastExploreFailYaw) == 0.0F) continue;
			double score;
			if (exploreSeen.isEmpty()) {
				score = -k; // no history: keep the current facing first
			} else {
				score = Double.MAX_VALUE;
				BlockPos g = exploreGoal(f, yaw, s);
				for (long seen : exploreSeen) {
					BlockPos v = BlockPos.of(seen);
					double dx = v.getX() - g.getX(), dz = v.getZ() - g.getZ();
					score = Math.min(score, Math.sqrt(dx * dx + dz * dz));
				}
				score -= k * 0.01; // on equal ground prefer the nearest turn
			}
			if (score > bestScore) {
				bestScore = score;
				bestYaw = yaw;
			}
		}
		return bestYaw;
	}

	/** Remember an explore goal so later choices avoid that patch of ground. */
	private static void rememberExploreGoal() {
		if (exploreGoalPos == null) return;
		if (exploreSeen.size() >= 512) exploreSeen.clear();
		exploreSeen.add(exploreGoalPos.asLong());
	}

	private static OreScanner.OreHit pickTarget(Minecraft client, LocalPlayer p, ClientStateSnapshot s) {
		Inventory inv = p.getInventory();
		BlockPos f = feet(p);
		List<OreScanner.OreHit> candidates = new ArrayList<>();
		List<AutoPilotOre> ores = new ArrayList<>();
		List<Double> costs = new ArrayList<>();
		String missing = "";
		for (List<OreScanner.OreHit> list : scanner.chunks()) {
			for (OreScanner.OreHit h : list) {
				BlockPos pos = h.pos();
				Long until = blacklist.get(pos.asLong());
				if (until != null && until > tick) continue;
				if (Math.abs(pos.getX() - f.getX()) > s.apRadius || Math.abs(pos.getZ() - f.getZ()) > s.apRadius) continue;
				BlockState st = client.level.getBlockState(pos);
				AutoPilotOre ore = AutoPilotOre.byBlock(st.getBlock());
				if (ore == null || !ore.in(s.apOreMask)) continue;
				if (!InventoryBrain.canHarvest(inv, st)) {
					missing = ore.label;
					continue;
				}
				if (lavaTouching(pos)) continue;
				candidates.add(h);
				ores.add(ore);
				costs.add(approachCost(f, pos));
			}
		}
		missingTool = missing;
		OreScanner.OreHit best = null;
		double bestScore = Double.MAX_VALUE;
		for (int i = 0; i < candidates.size(); i++) {
			double score = costs.get(i);
			// finish a vein (or a run of ores along one side) before moving on: every known ore within
			// 6 blocks is worth a 3-block detour, which keeps the bot from zig-zaging between two clusters
			BlockPos c = candidates.get(i).pos();
			int neighbours = 0;
			for (int j = 0; j < candidates.size(); j++) {
				if (i == j) continue;
				BlockPos q = candidates.get(j).pos();
				double dx = q.getX() - c.getX(), dy = q.getY() - c.getY(), dz = q.getZ() - c.getZ();
				if (dx * dx + dy * dy + dz * dz <= 36.0) neighbours++;
			}
			score -= neighbours * 3.0;
			if (ores.get(i).in(s.apPriorityMask)) score /= 3.0;
			if (score < bestScore) {
				bestScore = score;
				best = candidates.get(i);
			}
		}
		return best;
	}

	/**
	 * Rough cost of getting from the feet to an ore, measured in "walked blocks": horizontal distance, a climb
	 * factor for every level of height difference, and the digging needed along the straight line to it (a block
	 * in the way costs about its break time / 6). A fully open line of sight gets a small discount — the approach
	 * itself is easy. This is what makes the bot walk around a thin wall or take the open vein over a buried one.
	 */
	private static double approachCost(BlockPos f, BlockPos pos) {
		double dx = pos.getX() - f.getX(), dz = pos.getZ() - f.getZ();
		double dy = pos.getY() - f.getY();
		double d = Math.sqrt(dx * dx + dz * dz);
		double sx = f.getX() + 0.5, sy = f.getY() + 0.5, sz = f.getZ() + 0.5;
		double lx = pos.getX() + 0.5 - sx, ly = pos.getY() + 0.5 - sy, lz = pos.getZ() + 0.5 - sz;
		double len = Math.sqrt(lx * lx + ly * ly + lz * lz);
		int steps = (int) Math.min(48, Math.ceil(len));
		double digTicks = 0;
		int hard = 0;
		for (int i = 1; i < steps; i++) {
			double t = i / (double) steps;
			int x = Mth.floor(sx + lx * t), y = Mth.floor(sy + ly * t), z = Mth.floor(sz + lz * t);
			if (x == pos.getX() && y == pos.getY() && z == pos.getZ()) continue;
			if (x == f.getX() && y == f.getY() && z == f.getZ()) continue;
			if (model.isPassable(x, y, z)) continue;
			if (model.isBreakable(x, y, z) && !model.isDangerousToBreak(x, y, z)) digTicks += model.breakTicks(x, y, z);
			else hard++; // rock we will not dig through: pushes the target down the list
		}
		double cost = d * (digTicks == 0 && hard == 0 ? 0.9 : 1.0);
		cost += Math.abs(dy) * (dy > 0 ? 1.8 : 1.3);
		cost += digTicks / 6.0;
		cost += hard * 4.0;
		return cost;
	}

	private static String targetLabel() {
		return target == null ? "ore" : target.ore().label;
	}

	private static boolean lavaTouching(BlockPos pos) {
		for (Direction d : Direction.values()) {
			if (WorldModel.isLavaLike(model.state(pos.relative(d)))) return true;
		}
		return false;
	}

	/**
	 * Emergency: swimming in lava, burning, or drowning. A player drops everything to get out — so does the bot.
	 * Returns true while it is handling the danger; the normal phases (fighting, planning, mining) wait.
	 */
	private static boolean escapeDanger(LocalPlayer p) {
		boolean inLava = p.isInLava();
		boolean drowning = p.getAirSupply() < 100 && p.isInWater();
		if (!inLava && !p.isOnFire() && !drowning) return false;
		if (drowning) {
			// in water the jump key swims; eyes up so the air refills the moment we break the surface
			motor.clearKeys();
			motor.jump = true;
			motor.look(p.getYRot(), -80.0F, 24.0F);
			status = "Drowning · surfacing";
			return true;
		}
		BlockPos f = feet(p);
		BlockPos safe = findSafeCell(model, f);
		if (safe == null || safe.equals(f)) return false; // nowhere better (or already safe): usual behaviour
		double dx = safe.getX() + 0.5 - p.getX(), dz = safe.getZ() + 0.5 - p.getZ();
		motor.clearKeys();
		motor.look(Motor.yawTo(dx, dz), 10.0F, 24.0F);
		motor.applyRotation(p); // face the target right now: the movement keys are camera-relative
		if (dx * dx + dz * dz > 0.09) motor.moveWorld(p, dx, dz);
		motor.jump = true; // held every tick: swim up out of the lava and hop the ledge (no onGround gate —
		// in lava you are rarely "on ground", and gating on it is exactly what stranded the bot before)
		status = inLava ? "Escaping lava" : "Escaping fire";
		return true;
	}

	/**
	 * Use the player's Time Stop feature the way a player would: at critical HP during a fight, click the real
	 * keybind (the same path as pressing V), spend the frozen window finishing the kills, then click it back to
	 * normal once enough damage is stacked to kill what is left — or after a hard 15 s cap. Runs only when the
	 * feature is ON in Protection; with it off nothing happens. The cinematic wind-ups pause this controller
	 * (input lock), so the taps simply wait those out.
	 */
	private static void tickTimeStop(Minecraft client, LocalPlayer p, ClientStateSnapshot s) {
		if (tsCooldown > 0) tsCooldown--;
		if (tsTapWait > 0) {
			tsTapWait--;
			if (s.timeStopActive == tsTapActive) {
				tsTapWait = 0;
				if (tsTapActive) {
					tsArmed = true;
					tsHold = 0;
				} else {
					tsArmed = false;
					tsHold = 0;
					tsCooldown = 200; // 10 s before the next critical moment may trigger it again
				}
			} else if (tsTapWait == 0 && !tsTapActive) {
				tsCooldown = 150; // the resume press was ignored (cinematic lock): back off and retry later
			}
		}

		boolean frozen = s.timeStopActive;

		// click it ON: we are losing a fight (HP at/below the flee threshold) and the feature is enabled
		if (!frozen && !tsArmed && tsTapWait == 0 && tsCooldown == 0
				&& s.timeStopEnabled && s.apFight && wasInCombat
				&& p.getHealth() <= s.apFleeHp) {
			Hands.tapFeature(VoidModClient.timeStopKey);
			tsTapActive = true;
			tsTapWait = 80;
			return;
		}

		// click it OFF: enough stacked damage to kill what is left, the fight is over, or we held it too long
		if (frozen && tsArmed && tsTapWait == 0) {
			double left = combat.relevantHealth();
			float stacked = TimeStopClientController.getStackedDamage();
			boolean enough = left <= 0.0 || stacked >= left * 1.05;
			boolean fightOver = !wasInCombat;
			boolean tooLong = tsHold > 300; // 15 s hard cap
			boolean switchedOff = !s.timeStopEnabled;
			if (enough || fightOver || tooLong || switchedOff) {
				Hands.tapFeature(VoidModClient.timeStopKey);
				tsTapActive = false;
				tsTapWait = 80;
			}
		}
		if (frozen && tsArmed) tsHold++;
	}

	/**
	 * The nearest cell where the bot can stand with head room and dry feet, searched outward from {@code from}.
	 * Floors only — {@code isStandable} already rejects lava, fire and other hurtful blocks as the floor, and
	 * {@code isPassable} rejects them at feet/head height.
	 */
	private static BlockPos findSafeCell(WorldModel w, BlockPos from) {
		if (w.isStandable(from.getX(), from.getY() - 1, from.getZ())
				&& w.isPassable(from.getX(), from.getY(), from.getZ())
				&& w.isPassable(from.getX(), from.getY() + 1, from.getZ())) {
			return from; // already on safe ground (burning, maybe): nothing to walk to
		}
		BlockPos best = null;
		double bestD = Double.MAX_VALUE;
		for (int dy = -2; dy <= 4; dy++) {
			for (int dx = -10; dx <= 10; dx++) {
				for (int dz = -10; dz <= 10; dz++) {
					if (dx == 0 && dz == 0 && dy == 0) continue;
					int x = from.getX() + dx, y = from.getY() + dy, z = from.getZ() + dz;
					if (!w.inWorld(y - 1) || !w.inWorld(y + 1)) continue;
					if (!w.isStandable(x, y - 1, z)) continue; // a floor to stand on
					if (!w.isPassable(x, y, z) || !w.isPassable(x, y + 1, z)) continue; // feet + head room
					double d = Math.sqrt(dx * dx + dz * dz) + Math.abs(dy) * 2.0;
					if (d < bestD) {
						bestD = d;
						best = new BlockPos(x, y, z);
					}
				}
			}
		}
		return best;
	}

	private static Set<Long> avoidSet() {
		Set<Long> out = new HashSet<>();
		Iterator<Map.Entry<Long, Long>> it = avoidCells.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<Long, Long> e = it.next();
			if (e.getValue() <= tick) it.remove();
			else out.add(e.getKey());
		}
		return out;
	}

	private static void beginPlan(LocalPlayer p, BlockPos goal, ClientStateSnapshot s) {
		BlockPos f = feet(p);
		if (!exploring && PathFinder.isGoalFor(model, goal, f)) {
			setPhase(Phase.MINE);
			return;
		}
		finder = new PathFinder(model, f, goal, s.apRadius + 24, 30000, avoidSet())
				.withBridgeBlocks(p.getAbilities().instabuild ? 0 : BlockSkills.countBlocks(p.getInventory()));
		setPhase(Phase.PLAN);
	}

	private static void doPlan(Minecraft client, LocalPlayer p, ClientStateSnapshot s) {
		breakTarget = null;
		if (finder == null) {
			BlockPos goal = pendingPlanGoal != null ? pendingPlanGoal : (target != null ? target.pos() : null);
			pendingPlanGoal = null;
			if (goal == null) {
				setPhase(Phase.SEARCH);
				return;
			}
			beginPlan(p, goal, s);
			if (phase != Phase.PLAN) return;
		}
		BlockPos goal = exploring ? exploreGoalPos : (target != null ? target.pos() : null);
		if (goal != null) motor.lookAt(p, Vec3.atCenterOf(goal), 6.0F);
		status = exploring ? "Exploring · planning" : ("Planning route → " + targetLabel());
		// ~3 ms of planning per tick: long searches take a few more ticks instead of dropping frames
		if (!finder.step(8000, 3_000_000L)) return;

		path = finder.buildPath(true);
		boolean complete = finder.foundGoal();
		finder = null;
		if (path.isEmpty()) {
			if (fetchingDrops) { // can't reach the drops, forget them
				fetchingDrops = false;
				exploring = false;
				setPhase(Phase.SEARCH);
				return;
			}
			if (exploring) {
				exploreFails++;
				rememberExploreGoal();
				lastExploreFailYaw = exploreYaw;
				exploreYaw = Float.NaN; // next search picks a direction we have not tried yet
				if (exploreFails >= 4) {
					halt(client, "no reachable ores nearby");
					return;
				}
			} else if (target != null) {
				blacklist.put(target.pos().asLong(), tick + BLACKLIST_TICKS);
				target = null;
			}
			setPhase(Phase.SEARCH);
			return;
		}
		if (!complete && !exploring && target != null) {
			status = "Partial route → " + targetLabel();
		}
		stepIdx = 0;
		lastAimIdx = -1;
		resetStall();
		setPhase(Phase.TRAVEL);
	}

	private static void resetStall() {
		bestProgress = Double.MAX_VALUE;
		stallTicks = 0;
		replansThisStep = 0;
	}

	private static void doTravel(Minecraft client, LocalPlayer p, ClientStateSnapshot s) {
		BlockPos f = feet(p);
		// stuck at a wall / pit edge we couldn't climb: tower up one block, then plan again
		if (rescuePillar) {
			breakTarget = null;
			int r = blocks.tickPillar(client, model, p, motor);
			status = "Stuck · building up";
			if (r != BlockSkills.RUN) {
				rescuePillar = false;
				if (r == BlockSkills.DONE) stallFeet = null; // we're somewhere new now
				restartRoute();
			}
			return;
		}
		if (stepIdx >= path.size()) {
			breakTarget = null;
			if (!exploring && target != null && PathFinder.isGoalFor(model, target.pos(), f)) {
				setPhase(Phase.MINE);
			} else if (exploring && exploreGoalPos != null && f.distManhattan(exploreGoalPos) <= 2) {
				exploring = false;
				rememberExploreGoal();
				exploreYaw = Float.NaN;
				if (fetchingDrops) {
					fetchingDrops = false;
					setPhase(Phase.COLLECT);
					return;
				}
				scanner.restartPass();
				setPhase(Phase.SEARCH);
			} else {
				restartRoute();
			}
			return;
		}
		if (!exploring && target != null && tick % 20 == 0) {
			AutoPilotOre still = AutoPilotOre.byBlock(client.level.getBlockState(target.pos()).getBlock());
			if (still == null) {
				scanner.forget(target.pos());
				target = null;
				setPhase(Phase.SEARCH);
				return;
			}
		}
		// while strip-mining, jump to a real ore as soon as one shows up
		if (exploring && !fetchingDrops && tick % 40 == 0) {
			OreScanner.OreHit hit = pickTarget(client, p, s);
			if (hit != null) {
				exploring = false;
				target = hit;
				beginPlan(p, hit.pos(), s);
				return;
			}
		}

		PathFinder.Step st = path.get(stepIdx);
		double tx = st.to().getX() + 0.5, tz = st.to().getZ() + 0.5;
		double dx = tx - p.getX(), dz = tz - p.getZ();
		double hdist = Math.sqrt(dx * dx + dz * dz);

		// step reached: feet in its cell (near the middle when a special move follows). Along a run of plain WALK
		// steps any later cell counts too — the smoothed line cuts corners and may never enter the corner cells.
		int reached = -1;
		if (p.onGround() || p.isInWater()) {
			for (int k = stepIdx; k < Math.min(path.size(), stepIdx + PathFollower.MAX_CHAIN); k++) {
				PathFinder.Step sk = path.get(k);
				if (k > stepIdx && (sk.type() != PathFinder.MoveType.WALK || path.get(k - 1).type() != PathFinder.MoveType.WALK)) break;
				if (f.getX() != sk.to().getX() || f.getZ() != sk.to().getZ() || Math.abs(p.getY() - sk.to().getY()) >= 0.6) continue;
				boolean nextWalk = k + 1 < path.size() && path.get(k + 1).type() == PathFinder.MoveType.WALK;
				boolean straightNext = k + 1 < path.size() && path.get(k + 1).dx() == sk.dx() && path.get(k + 1).dz() == sk.dz();
				double kx = sk.to().getX() + 0.5 - p.getX(), kz = sk.to().getZ() + 0.5 - p.getZ();
				double kd = Math.sqrt(kx * kx + kz * kz);
				if ((sk.type() == PathFinder.MoveType.WALK && nextWalk) || kd < 0.42 || (straightNext && kd < 0.8)) reached = k;
			}
		}
		if (reached >= 0) {
			stepIdx = reached + 1;
			resetStall();
			breakTarget = null;
			doTravel(client, p, s);
			return;
		}
		// knocked off the path (mob hit, water...)? measured to the nearest cell of the stretch ahead, because the
		// smoothed line legitimately leaves the cells when it cuts a corner
		int offPath = f.distManhattan(st.from());
		for (int k = stepIdx; k < Math.min(path.size(), stepIdx + PathFollower.MAX_CHAIN) && offPath > 3; k++) {
			offPath = Math.min(offPath, f.distManhattan(path.get(k).to()));
		}
		if (offPath > 3) {
			restartRoute();
			return;
		}

		// 1. dig what is in the way (top first so gravel can't bury us)
		BlockPos dig = nextCellToClear(st);
		if (dig != null) {
			if (!model.isBreakable(dig.getX(), dig.getY(), dig.getZ())
					|| model.isDangerousToBreak(dig.getX(), dig.getY(), dig.getZ())) {
				avoidCells.put(st.to().asLong(), tick + AVOID_TICKS);
				restartRoute();
				return;
			}
			beginBreak(client, p, dig);
			status = exploring ? "Strip mining" : ("Digging → " + targetLabel());
			if (!trackBreakProgress(dig)) {
				avoidCells.put(st.to().asLong(), tick + AVOID_TICKS);
				restartRoute();
			}
			return;
		}
		breakTarget = null;

		// 2. bridge: sneak to the edge and place a floor block over the gap / lava
		if (st.type() == PathFinder.MoveType.BRIDGE) {
			BlockPos floor = st.to().below();
			if (!model.isStandable(floor.getX(), floor.getY(), floor.getZ())) {
				motor.sneak = true;
				int r = blocks.place(client, p, motor, floor, 14.0F, 90);
				if (r == BlockSkills.FAIL) {
					avoidCells.put(st.to().asLong(), tick + AVOID_TICKS);
					restartRoute();
					return;
				}
				if (!blocks.hadSpot()) {
					// creep forward (sneaking can't fall off) until the edge face is visible
					motor.look(Motor.yawTo(st.dx(), st.dz()), 62.0F, 12.0F);
					if (motor.yawError(p) < 30.0F && p.isShiftKeyDown() && p.onGround()) {
						motor.forward = true;
					}
				}
				resetStall();
				status = "Bridging";
				return;
			}
		}

		// 2b. pillar: centre on the column, jump and place a block under our feet
		if (st.type() == PathFinder.MoveType.PILLAR) {
			BlockPos under = st.from();
			if (!model.isStandable(under.getX(), under.getY(), under.getZ())) {
				if (!blocks.pillaring()) {
					double cx = under.getX() + 0.5 - p.getX(), cz = under.getZ() + 0.5 - p.getZ();
					if (!f.equals(under) || cx * cx + cz * cz > 0.09) {
						motor.sneak = true; // careful steps to the middle of the column
						motor.moveWorld(p, cx, cz);
						resetStall();
						status = "Climbing up (block)";
						return;
					}
					blocks.startPillar(1, false);
				}
				int r = blocks.tickPillar(client, model, p, motor);
				if (r == BlockSkills.FAIL) {
					avoidCells.put(st.to().asLong(), tick + AVOID_TICKS);
					restartRoute();
					return;
				}
				resetStall();
				status = "Climbing up (block)";
				return;
			}
		}

		// 3. never step into fresh lava or off a cliff
		if (!CombatBrain.stepSafe(model, st.to().getX(), st.to().getY(), st.to().getZ())) {
			avoidCells.put(st.to().asLong(), tick + AVOID_TICKS);
			restartRoute();
			return;
		}

		// 4. walk: pure pursuit along the smoothed route, eyes on the ground a few blocks ahead
		PathFollower.Plan plan = PathFollower.plan(model, path, stepIdx, p.position(), p.onGround(), lastAimIdx,
				step -> nextCellToClear(step) != null);
		boolean vertical = st.dx() == 0 && st.dz() == 0;
		if (vertical) {
			// pillar / dig-down column: just side-step to its middle, camera stays calm
			if (hdist > 0.12) motor.moveWorld(p, dx, dz);
		} else {
			double ax = plan.aim().x - p.getX(), az = plan.aim().z - p.getZ();
			double ad = Math.sqrt(ax * ax + az * az);
			// right on top of the aim point the angle to it is noise → follow the path direction instead
			float yaw = ad < 0.6 ? Motor.yawTo(st.dx(), st.dz()) : Motor.yawTo(ax, az);
			Vec3 eye = p.getEyePosition();
			Vec3 g = plan.gaze();
			double gx = g.x - eye.x, gz = g.z - eye.z;
			float pitch = gx * gx + gz * gz < 1.0
					? (st.type() == PathFinder.MoveType.ASCEND ? -5.0F : st.type() == PathFinder.MoveType.WALK ? 14.0F : 32.0F)
					: Mth.clamp(Motor.pitchTo(gx, g.y - eye.y, gz), -25.0F, 45.0F);
			motor.look(yaw, pitch, 20.0F);
			// keys follow the world direction, so we keep walking while the camera is still turning (no stop at
			// every corner); only a near about-turn waits for the camera
			if (hdist > 0.12 && motor.yawError(p) < 100.0F) {
				if (ad < 0.6) motor.moveWorld(p, dx, dz);
				else motor.moveWorld(p, ax, az);
			}
		}
		if (st.type() == PathFinder.MoveType.ASCEND && p.onGround() && hdist < 1.5 && p.getY() < st.to().getY() - 0.4) {
			motor.jump = true;
		}
		if (p.isInWater()) motor.jump = true;
		if (p.horizontalCollision && p.onGround() && st.type() == PathFinder.MoveType.WALK && stallTicks > 8) {
			motor.jump = true;
		}
		motor.sprint = st.type() == PathFinder.MoveType.WALK && motor.forward && motor.yawError(p) < 25.0F
				&& (plan.chainLen() >= 4.0 || clearRunAhead(3));
		status = fetchingDrops ? "Collecting drops below" : exploring || target == null ? "Exploring" : ("Heading to " + targetLabel() + " · " + (int) Math.sqrt(p.distanceToSqr(Vec3.atCenterOf(target.pos()))) + "m");

		// progress toward where we actually walk (the pursuit point), not the middle of a corner cell we skip
		double progress;
		if (!vertical && st.type() == PathFinder.MoveType.WALK) {
			double px = plan.aim().x - p.getX(), pz = plan.aim().z - p.getZ();
			progress = Math.sqrt(px * px + pz * pz);
			// a new aim further along the route is progress; flipping back and forth is not
			if (plan.aimIdx() > lastAimIdx) bestProgress = progress + 0.05;
		} else {
			progress = hdist + Math.abs(p.getY() - st.to().getY());
		}
		lastAimIdx = Math.max(lastAimIdx, plan.aimIdx());
		if (progress < bestProgress - 0.04) {
			bestProgress = progress;
			stallTicks = 0;
		} else if (++stallTicks == 30) {
			stallEvents++;
			motor.jump = true;
		} else if (stallTicks > 70) {
			if (f.equals(stallFeet)) {
				stallStrikes++;
			} else {
				stallFeet = f;
				stallStrikes = 1;
			}
			// already re-planned once here and still can't get up there → build our way up
			if (stallStrikes >= 2 && st.to().getY() > f.getY() && p.onGround() && !p.isInWater()
					&& !p.getAbilities().instabuild && BlockSkills.countBlocks(p.getInventory()) >= 1
					&& model.isPassable(f.getX(), f.getY() + 2, f.getZ())) {
				stallTicks = 0;
				rescuePillar = true;
				blocks.startPillar(1, false);
				return;
			}
			if (++replansThisStep >= 2 || stallStrikes >= 3) avoidCells.put(st.to().asLong(), tick + AVOID_TICKS);
			stallTicks = 0;
			restartRoute();
		}
	}

	private static boolean clearRunAhead(int n) {
		for (int i = stepIdx; i < Math.min(path.size(), stepIdx + n); i++) {
			PathFinder.Step st = path.get(i);
			if (st.type() != PathFinder.MoveType.WALK || nextCellToClear(st) != null) return false;
			if (i > stepIdx && (st.dx() != path.get(stepIdx).dx() || st.dz() != path.get(stepIdx).dz())) return false;
		}
		return stepIdx + n <= path.size();
	}

	private static BlockPos nextCellToClear(PathFinder.Step st) {
		BlockPos from = st.from(), to = st.to();
		BlockPos[] cells = switch (st.type()) {
			case WALK, BRIDGE -> new BlockPos[]{to.above(), to};
			case PILLAR -> new BlockPos[]{from.above(2)};
			case DIG_DOWN -> new BlockPos[]{to};
			case ASCEND -> new BlockPos[]{from.above(2), to.above(), to};
			case DESCEND -> new BlockPos[]{to.above(2), to.above(), to};
			case FALL -> new BlockPos[]{new BlockPos(to.getX(), from.getY() + 1, to.getZ()), new BlockPos(to.getX(), from.getY(), to.getZ())};
		};
		for (BlockPos c : cells) {
			if (!model.isPassable(c.getX(), c.getY(), c.getZ())) return c;
		}
		return null;
	}

	private static void beginBreak(Minecraft client, LocalPlayer p, BlockPos pos) {
		BlockState st = client.level.getBlockState(pos);
		Inventory inv = p.getInventory();
		int tool = InventoryBrain.bestToolFor(inv, st);
		if (tool >= 0 && tool != McCompat.selectedSlot(inv)) {
			int sel = McCompat.selectedSlot(inv);
			ItemStack held = inv.getItem(sel);
			boolean heldIsTool = !held.isEmpty() && (held.isDamageableItem());
			InventoryBrain.selectSlot(client, tool, heldIsTool ? sel : InventoryBrain.spareHotbarSlot(inv, -1));
		}
		Vec3 face = visibleFacePoint(client, p, pos);
		motor.lookAt(p, face, 16.0F);
		breakTarget = pos;
		// something else in front of the crosshair? a player would just mine through it
		if (motor.aimError(p) < 2.5F) {
			BlockHitResult hit = Hands.blockUnderCrosshair(p);
			if (hit != null && !hit.getBlockPos().equals(pos)) {
				BlockPos in = hit.getBlockPos();
				if (!in.equals(feet(p).below()) && model.isBreakable(in.getX(), in.getY(), in.getZ())
						&& !model.isDangerousToBreak(in.getX(), in.getY(), in.getZ())) {
					breakTarget = in;
				}
			}
		}
	}

	/** Furthest path index aimed at on the current path (string-pulling hysteresis / progress). */
	private static int lastAimIdx = -1;
	private static BlockPos faceCachePos;
	private static Vec3 faceCacheEye, faceCachePoint;

	/**
	 * A point on a face of the block that the eye can really see: the face must be open (air next to it) and the ray
	 * from the eye must hit this block first. "The face nearest to the eye" is not enough — an ore at foot height
	 * below a ledge has its top face nearest, but covered, and the crosshair would sit on the ledge forever. Among
	 * the visible points the one closest to where we already look wins (smallest camera move).
	 */
	private static Vec3 visibleFacePoint(Minecraft client, LocalPlayer p, BlockPos pos) {
		Vec3 eye = p.getEyePosition();
		if (pos.equals(faceCachePos) && faceCacheEye != null && faceCacheEye.distanceToSqr(eye) < 0.01) return faceCachePoint;
		Vec3 c = Vec3.atCenterOf(pos);
		Vec3 look = p.getViewVector(1.0F);
		double reach = p.blockInteractionRange() - 0.1;
		Vec3 best = null;
		double bestScore = Double.MAX_VALUE;
		for (Direction d : Direction.values()) {
			BlockPos n = pos.relative(d);
			if (!model.isPassable(n.getX(), n.getY(), n.getZ())) continue;
			// the face looks away from us (its normal points away from the eye): can't be seen
			if ((eye.x - c.x) * d.getStepX() + (eye.y - c.y) * d.getStepY() + (eye.z - c.z) * d.getStepZ() <= 0.5) continue;
			// face centre and four points inside the face (a face can be half covered)
			Direction u = d.getAxis() == Direction.Axis.Y ? Direction.EAST : Direction.UP;
			Direction v = d.getAxis() == Direction.Axis.Z ? Direction.EAST : Direction.SOUTH;
			for (int i = 0; i < 5; i++) {
				double ou = i == 1 ? 0.3 : i == 2 ? -0.3 : 0.0, ov = i == 3 ? 0.3 : i == 4 ? -0.3 : 0.0;
				Vec3 pt = c.add(d.getStepX() * 0.49 + u.getStepX() * ou + v.getStepX() * ov,
						d.getStepY() * 0.49 + u.getStepY() * ou + v.getStepY() * ov,
						d.getStepZ() * 0.49 + u.getStepZ() * ou + v.getStepZ() * ov);
				double dist = Math.sqrt(eye.distanceToSqr(pt));
				if (dist > reach) continue;
				BlockHitResult r = client.level.clip(new ClipContext(eye, pt.add(d.getStepX() * -0.06, d.getStepY() * -0.06, d.getStepZ() * -0.06),
						ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, p));
				if (r.getType() != HitResult.Type.BLOCK || !r.getBlockPos().equals(pos)) continue;
				Vec3 dir = pt.subtract(eye).scale(1.0 / Math.max(1.0E-6, dist));
				double score = 1.0 - dir.dot(look) + (i == 0 ? 0.0 : 0.02); // camera move, centres slightly preferred
				if (score < bestScore) {
					bestScore = score;
					best = pt;
				}
			}
		}
		if (best == null) { // nothing visible (yet): the old guess, the crosshair code mines through what's in front
			Direction side = Direction.getApproximateNearest(eye.x - c.x, eye.y - c.y, eye.z - c.z);
			best = c.add(side.getStepX() * 0.45, side.getStepY() * 0.45, side.getStepZ() * 0.45);
		}
		faceCachePos = pos;
		faceCacheEye = eye;
		faceCachePoint = best;
		return best;
	}

	/** @return false when a block refuses to break for far too long. */
	private static boolean trackBreakProgress(BlockPos pos) {
		if (pos.equals(lastBreak)) {
			breakTicksOnBlock++;
		} else {
			lastBreak = pos;
			breakTicksOnBlock = 0;
		}
		int expected = model.breakTicks(pos.getX(), pos.getY(), pos.getZ());
		return breakTicksOnBlock <= Math.min(600, expected * 2 + 80);
	}

	private static void doMine(Minecraft client, LocalPlayer p, ClientStateSnapshot s) {
		if (target == null) {
			setPhase(Phase.SEARCH);
			return;
		}
		BlockPos pos = target.pos();
		AutoPilotOre ore = AutoPilotOre.byBlock(client.level.getBlockState(pos).getBlock());
		if (ore == null) {
			breakTarget = null;
			int gone = 1 + scanner.sweepGone(client.level, pos, 6);
			mined += gone;
			scanner.forget(pos);
			if (s.apTarget > 0 && mined >= s.apTarget) {
				halt(client, "target reached ✓ (" + mined + " ores)");
				return;
			}
			rememberDropSpot(pos);
			// another ore is already within mining range: keep going. The drops stay inside the collect box
			// behind us and one sweep picks everything up when the cluster is finished.
			if (scanner.hasFullPass()) {
				OreScanner.OreHit next = pickTarget(client, p, s);
				if (next != null && PathFinder.isGoalFor(model, next.pos(), feet(p))) {
					target = next;
					exploring = false;
					beginPlan(p, next.pos(), s);
					return;
				}
			}
			setPhase(Phase.COLLECT);
			return;
		}
		if (!PathFinder.isGoalFor(model, pos, feet(p))) {
			if (phaseTicks > 15) {
				breakTarget = null;
				restartRoute();
			}
			return;
		}
		if (lavaTouching(pos)) {
			blacklist.put(pos.asLong(), tick + BLACKLIST_TICKS);
			target = null;
			setPhase(Phase.SEARCH);
			return;
		}
		beginBreak(client, p, pos);
		status = "Mining " + ore.label;
		if (phaseTicks > 600) {
			blacklist.put(pos.asLong(), tick + BLACKLIST_TICKS);
			target = null;
			breakTarget = null;
			setPhase(Phase.SEARCH);
		}
	}

	private static void doCollect(Minecraft client, LocalPlayer p) {
		breakTarget = null;
		status = "Collecting drops";
		if (phaseTicks == 0) {
			collectLastFeet = null;
			collectStuckTicks = 0;
		}
		if (phaseTicks > 50) {
			target = null;
			setPhase(Phase.SEARCH);
			return;
		}
		AABB box = p.getBoundingBox().inflate(5.0, 2.0, 5.0);
		ItemEntity nearest = null;
		double bestD = Double.MAX_VALUE;
		for (ItemEntity it : client.level.getEntitiesOfClass(ItemEntity.class, box, e -> e.isAlive())) {
			if (WorldModel.isLavaLike(client.level.getBlockState(it.blockPosition()))) continue; // no diving into lava for loot
			double d = p.distanceToSqr(it);
			if (Math.abs(it.getY() - p.getY()) > 1.6) continue;
			if (d < bestD) {
				bestD = d;
				nearest = it;
			}
		}
		if (nearest == null) {
			if (phaseTicks > 8) {
				target = null;
				// whatever lay inside the sweep box is gone (picked up or despawned)
				BlockPos fp = feet(p);
				dropSpots.removeIf(sp -> tick - sp.born() > 600 || sp.pos().distSqr(fp) <= 20);
				// mined something high up (drops fell) or left loot behind on an earlier sweep — go and get it
				BlockPos goal = pendingDropGoal(client, p);
				if (goal != null && !fetchingDrops) {
					fetchingDrops = true;
					exploring = true;
					exploreGoalPos = goal;
					restartRoute();
					return;
				}
				setPhase(Phase.SEARCH);
			}
			return;
		}
		double dx = nearest.getX() - p.getX(), dz = nearest.getZ() - p.getZ();
		if (dx * dx + dz * dz < 0.25) return; // basically on it, the pickup will happen
		// greedy walk; no progress for a second while still far away → plan a real route instead of bumping
		BlockPos f = feet(p);
		if (f.equals(collectLastFeet)) {
			if (++collectStuckTicks >= 20 && bestD > 2.5) {
				fetchingDrops = true;
				exploring = true;
				exploreGoalPos = nearest.blockPosition();
				restartRoute();
				return;
			}
		} else {
			collectLastFeet = f;
			collectStuckTicks = 0;
		}
		motor.look(Motor.yawTo(dx, dz), 30.0F, 18.0F);
		if (motor.yawError(p) < 50.0F) CombatBrain.safeMove(model, motor, p, dx, dz);
	}

	/** Remember where loot is still lying so a later sweep can come back for it. */
	private static void rememberDropSpot(BlockPos pos) {
		for (DropSpot sp : dropSpots) {
			if (sp.pos().equals(pos)) return;
		}
		dropSpots.add(new DropSpot(pos, tick));
		if (dropSpots.size() > 8) dropSpots.remove(0);
	}

	/** A drop site we have not swept yet: below us, or further out — never in lava. */
	private static BlockPos pendingDropGoal(Minecraft client, LocalPlayer p) {
		ItemEntity below = droppedBelow(client, p);
		if (below != null) return below.blockPosition();
		BlockPos fp = feet(p);
		BlockPos best = null;
		double bestD = Double.MAX_VALUE;
		for (DropSpot sp : dropSpots) {
			if (WorldModel.isLavaLike(client.level.getBlockState(sp.pos()))) continue;
			double d = sp.pos().distSqr(fp);
			if (d > 20 && d < bestD) { // closer than that is handled by the normal sweep box
				bestD = d;
				best = sp.pos();
			}
		}
		return best;
	}

	/** Item lying up to 12 blocks below us (fell from a wall / ceiling ore we just mined). */
	private static ItemEntity droppedBelow(Minecraft client, LocalPlayer p) {
		AABB box = new AABB(p.getX() - 6, p.getY() - 12, p.getZ() - 6, p.getX() + 6, p.getY() - 1.0, p.getZ() + 6);
		ItemEntity best = null;
		double bestD = Double.MAX_VALUE;
		for (ItemEntity it : client.level.getEntitiesOfClass(ItemEntity.class, box, e -> e.isAlive() && e.onGround())) {
			if (!InventoryBrain.isLoot(it.getItem())) continue; // ore drops (raw iron, diamonds, coal…)
			double d = p.distanceToSqr(it);
			if (d < bestD) {
				bestD = d;
				best = it;
			}
		}
		return best;
	}

	// =================================================================== maintenance

	private static boolean maybeStartMaintenance(Minecraft client, LocalPlayer p, ClientStateSnapshot s) {
		Inventory inv = p.getInventory();

		// --- crafting: urgent when the pickaxe is gone, otherwise a periodic check (upgrade, torches)
		if (s.apCraft && !p.getAbilities().instabuild && tick >= nextCraftTick && p.onGround()) {
			boolean urgent = !InventoryBrain.hasPickaxe(inv);
			boolean idleMoment = phase != Phase.MINE && breakTarget == null && tick % 40 == 0;
			if ((urgent || idleMoment) && combat.isSafe(10.0)) {
				if (workshop.wantsWork(client, p, s)) {
					breakTarget = null;
					workshop.begin();
					setPhase(Phase.CRAFT);
					return true;
				}
				if (urgent) {
					halt(client, "no pickaxe · " + workshop.failReason());
					return true;
				}
				nextCraftTick = tick + 40;
			}
		}

		if (phase == Phase.MINE || breakTarget != null || !p.onGround()) return false;

		// --- put on better armour / move a shield into the off hand (real right click / F key)
		if (tick >= nextEquipTick && combat.isSafe(8.0) && !p.getAbilities().instabuild) {
			nextEquipTick = tick + 20;
			if (InventoryBrain.armorUpgrade(inv) >= 0 || InventoryBrain.wantsShieldEquipped(inv)) {
				subTimer = 0;
				equipTries = 0;
				setPhase(Phase.EQUIP);
				return true;
			}
		}

		// --- eat (also tops the food bar up after damage: health only regenerates at 18+ food)
		int food = p.getFoodData().getFoodLevel();
		boolean emergency = p.getHealth() <= s.apFleeHp + 2;
		boolean hurt = p.getHealth() <= p.getMaxHealth() - 4.0F && food < 18;
		if (s.apEat && tick >= nextEatTick && combat.isSafe(10.0) && !p.getAbilities().instabuild
				&& (food <= 14 || hurt || (emergency && food < 20))) {
			int idx = InventoryBrain.bestFood(inv, emergency);
			if (idx >= 0) {
				InventoryBrain.selectSlot(client, idx, InventoryBrain.spareHotbarSlot(inv, -1));
				foodAtStart = food;
				eating = false;
				setPhase(Phase.EAT);
				return true;
			}
			nextEatTick = tick + 600;
		}

		// --- torches in dark caves
		if (s.apTorch && tick >= nextTorchTick && !p.isInWater()) {
			BlockPos f = feet(p);
			boolean dark = client.level.getBrightness(LightLayer.BLOCK, f) <= 1
					&& client.level.getBrightness(LightLayer.SKY, f) <= 3;
			boolean farFromLast = lastTorch == null || lastTorch.distSqr(f) >= 81;
			if (dark && farFromLast && model.state(f).isAir()
					&& model.state(f.below()).isFaceSturdy(client.level, f.below(), Direction.UP)) {
				int idx = InventoryBrain.findTorch(inv);
				if (idx >= 0) {
					InventoryBrain.selectSlot(client, idx, InventoryBrain.spareHotbarSlot(inv, -1));
					subTimer = 0;
					setPhase(Phase.TORCH);
					return true;
				}
				nextTorchTick = tick + 600;
			} else {
				nextTorchTick = tick + 10;
			}
		}

		int empty = InventoryBrain.emptyMainSlots(inv);
		// --- trash junk
		if (s.apTrash && tick >= nextTrashTick && empty <= 4 && combat.isSafe(12.0)
				&& countThrowable(inv, s) > 0) {
			subStep = 0;
			trashYaw = p.getYRot() + 180.0F;
			setPhase(Phase.TRASH);
			return true;
		}
		// --- stash loot in the Void Backpack
		int loot = countDepositable(inv, s);
		if (s.apBackpack && tick >= nextBackpackTick && combat.isSafe(12.0)
				&& (loot >= 8 || (empty <= 2 && loot > 0))) {
			subStep = 0;
			sentSlots.clear();
			botScreen = null;
			setPhase(Phase.BACKPACK);
			return true;
		}
		// --- truly full
		if (empty == 0) {
			if (++fullInventoryTicks > 600) {
				halt(client, "inventory full");
				return true;
			}
		} else {
			fullInventoryTicks = 0;
		}
		return false;
	}

	private static int countThrowable(Inventory inv, ClientStateSnapshot s) {
		int n = 0;
		for (int i = 0; i < 36; i++) {
			if (InventoryBrain.isJunk(inv.getItem(i)) && !Workshop.isReserved(inv, i, s.apCraft)
					&& !BlockSkills.isBuildReserve(inv, i)) n++;
		}
		return n;
	}

	private static int countDepositable(Inventory inv, ClientStateSnapshot s) {
		int n = 0;
		for (int i = 0; i < 36; i++) {
			if (InventoryBrain.isLoot(inv.getItem(i)) && !Workshop.isReserved(inv, i, s.apCraft)) n++;
		}
		return n;
	}

	private static void tickCraft(Minecraft client, LocalPlayer p, ClientStateSnapshot s) {
		breakTarget = null;
		Workshop.Result r = workshop.tick(client, p, s);
		status = workshop.status();
		if (r == Workshop.Result.RUNNING) return;
		closeBotScreen(client);
		if (model != null) model.invalidateToolCache();
		if (r == Workshop.Result.FAILED) {
			nextCraftTick = tick + 1200;
			if (!InventoryBrain.hasPickaxe(p.getInventory())) {
				halt(client, "no pickaxe · " + workshop.failReason());
				return;
			}
		} else {
			nextCraftTick = tick + 60;
		}
		finishMaintenance();
	}

	private static void finishMaintenance() {
		subStep = 0;
		subTimer = 0;
		closeBotScreen(Minecraft.getInstance());
		eating = false;
		restartRoute();
	}

	private static void tickEat(Minecraft client, LocalPlayer p, ClientStateSnapshot s) {
		breakTarget = null;
		status = "Eating";
		motor.look(p.getYRot(), 28.0F, 8.0F);
		if (phaseTicks >= 3) {
			eating = true; // finishTick holds the real right-click key while this is set
		}
		boolean ate = p.getFoodData().getFoodLevel() > foodAtStart;
		if (phaseTicks > 90 || (phaseTicks > 12 && !p.isUsingItem() && (ate || phaseTicks > 25))) {
			stopEating(client);
			nextEatTick = tick + (ate ? 30 : 400);
			finishMaintenance();
		}
	}

	/** Wears a better armour piece (right click with it) or puts the shield in the off hand (F). */
	private static void tickEquip(Minecraft client, LocalPlayer p) {
		breakTarget = null;
		Inventory inv = p.getInventory();
		int armor = InventoryBrain.armorUpgrade(inv);
		boolean shield = armor < 0 && InventoryBrain.wantsShieldEquipped(inv);
		if ((armor < 0 && !shield) || phaseTicks > 200 || equipTries > 6) {
			if (armor >= 0 || shield) nextEquipTick = tick + 1200; // e.g. a cursed piece won't come off
			finishMaintenance();
			return;
		}
		int idx = armor >= 0 ? armor : InventoryBrain.findShield(inv);
		status = armor >= 0 ? "Putting on armour" : "Equipping shield";
		motor.look(p.getYRot(), 62.0F, 10.0F); // eyes on the floor: the click must not open anything
		if (subTimer > 0) {
			subTimer--;
			return;
		}
		if (idx >= 9 || McCompat.selectedSlot(inv) != idx) {
			InventoryBrain.selectSlot(client, idx, InventoryBrain.spareHotbarSlot(inv, -1));
			subTimer = 3;
			return;
		}
		if (armor >= 0) {
			BlockHitResult b = Hands.blockUnderCrosshair(p);
			if (b != null && BlockSkills.isInteractive(client.level.getBlockState(b.getBlockPos()))) {
				nextEquipTick = tick + 100; // standing on a chest / table: try again elsewhere
				finishMaintenance();
				return;
			}
			if (motor.aimError(p) > 8.0F) return;
			Hands.tapUse(client);
		} else {
			Hands.tapSwapHands(client);
		}
		equipTries++;
		subTimer = 6;
	}

	private static void stopEating(Minecraft client) {
		if (eating && client.options != null) {
			client.options.keyUse.setDown(false);
		}
		eating = false;
	}

	private static void tickTorch(Minecraft client, LocalPlayer p) {
		breakTarget = null;
		status = "Placing torch";
		BlockPos f = feet(p);
		BlockPos floor = f.below();
		motor.lookAt(p, new Vec3(f.getX() + 0.5, f.getY() + 0.02, f.getZ() + 0.5), 14.0F);
		ItemStack held = p.getMainHandItem();
		if (!client.level.getBlockState(f).isAir()) {
			lastTorch = f; // placed ✓
			nextTorchTick = tick + 60;
			finishMaintenance();
			return;
		}
		if (subTimer > 0) {
			subTimer--;
		} else if (InventoryBrain.isTorch(held) && motor.aimError(p) < 6.0F && Hands.lookingAt(p, floor, Direction.UP)) {
			Hands.tapUse(client); // right click on the floor
			subTimer = 5;
		}
		if (phaseTicks > 40) {
			nextTorchTick = tick + 200;
			finishMaintenance();
		}
	}

	private static void tickTrash(Minecraft client, LocalPlayer p) {
		breakTarget = null;
		status = "Trashing junk";
		Inventory inv = p.getInventory();
		if (phaseTicks > 260) {
			closeBotScreen(client);
			nextTrashTick = tick + 200;
			finishMaintenance();
			return;
		}
		switch (subStep) {
			case 0 -> { // turn around so the junk lands behind us, not on the path
				motor.look(trashYaw, -8.0F, 20.0F);
				if (motor.aimError(p) < 10.0F || phaseTicks > 18) {
					Hands.tapInventory(client); // press E
					expectScreen(InventoryScreen.class, 20);
					subStep = 1;
					subTimer = 10;
				}
			}
			case 1 -> {
				if (botScreen == null && expectScreenClass != null) return; // waiting for E to open it
				if (client.screen != botScreen || botScreen == null) {
					nextTrashTick = tick + 200;
					finishMaintenance();
					return;
				}
				if (--subTimer > 0) return;
				ClientStateSnapshot s = ClientStateSnapshot.INSTANCE;
				for (int i = 35; i >= 0; i--) {
					if (InventoryBrain.isJunk(inv.getItem(i)) && i != McCompat.selectedSlot(inv)
							&& !Workshop.isReserved(inv, i, s.apCraft) && !BlockSkills.isBuildReserve(inv, i)) {
						int slot = BotCursor.slotOf(p.inventoryMenu, inv, i);
						if (slot >= 0) BotCursor.click(slot, 1, ClickType.THROW); // Ctrl+Q on the hovered stack
					}
				}
				subStep = 2;
			}
			case 2 -> {
				if (client.screen != botScreen) {
					nextTrashTick = tick + 200;
					finishMaintenance();
					return;
				}
				if (!BotCursor.idle()) return;
				subStep = 3;
				subTimer = 8;
			}
			default -> {
				if (--subTimer > 0) return;
				closeBotScreen(client);
				nextTrashTick = tick + 200;
				finishMaintenance();
			}
		}
	}

	private static void tickBackpack(Minecraft client, LocalPlayer p) {
		breakTarget = null;
		status = "Stashing loot → Backpack";
		Inventory inv = p.getInventory();
		if (phaseTicks > 400) {
			closeBotScreen(client);
			nextBackpackTick = tick + 900;
			finishMaintenance();
			return;
		}
		switch (subStep) {
			case 0 -> {
				sendAction("backpack_open", new JsonObject());
				expectScreen(VoidBackpackScreen.class, 60);
				subStep = 1;
				subTimer = 40;
			}
			case 1 -> {
				if (botScreen != null || --subTimer <= 0) {
					subStep = 2;
					subTimer = 10;
				}
			}
			case 2 -> {
				if (--subTimer > 0) return;
				int idx = -1;
				for (int i = 0; i < 36; i++) {
					if (!sentSlots.contains(i) && InventoryBrain.isLoot(inv.getItem(i))
							&& !Workshop.isReserved(inv, i, ClientStateSnapshot.INSTANCE.apCraft)) {
						idx = i;
						break;
					}
				}
				if (idx >= 0) {
					JsonObject o = new JsonObject();
					o.addProperty("slot", idx);
					o.addProperty("page", 0);
					o.addProperty("half", false);
					sendAction("backpack_deposit_slot", o);
					sentSlots.add(idx);
					subTimer = 4;
				} else {
					subStep = 3;
					subTimer = 12;
				}
			}
			default -> {
				if (--subTimer > 0) return;
				closeBotScreen(client);
				nextBackpackTick = tick + 900;
				finishMaintenance();
			}
		}
	}

	static void closeBotScreen(Minecraft client) {
		BotCursor.clearQueue();
		if (client != null && botScreen != null && client.screen == botScreen) {
			if (botScreen instanceof AbstractContainerScreen<?> && client.player != null) {
				client.player.closeContainer();
			} else {
				client.setScreen(null);
			}
		}
		botScreen = null;
		BotCursor.detach();
	}

	// ---- small API for Workshop
	static Screen botScreen() {
		return botScreen;
	}

	static void ownScreen(Screen screen) {
		botScreen = screen;
		if (screen instanceof AbstractContainerScreen<?>) BotCursor.attach(screen);
	}

	static void expectScreen(Class<?> screenClass, int ticks) {
		expectScreenClass = screenClass;
		expectScreenUntil = tick + ticks;
	}

	static Motor motor() {
		return motor;
	}

	static WorldModel model() {
		return model;
	}

	static void breakBlock(Minecraft client, LocalPlayer p, BlockPos pos) {
		beginBreak(client, p, pos);
	}

	private static void sendAction(String action, JsonObject obj) {
		if (ClientPlayNetworking.canSend(VoidNetworking.ActionC2SPayload.ID)) {
			ClientPlayNetworking.send(new VoidNetworking.ActionC2SPayload(action, obj.toString()));
		}
	}

	// =================================================================== HUD

	public static void renderHud(GuiGraphics ctx) {
		if (!running) return;
		Minecraft mc = Minecraft.getInstance();
		if (mc == null || mc.player == null || mc.options.hideGui || mc.screen != null && mc.screen != botScreen) {
			return;
		}
		ClientStateSnapshot s = ClientStateSnapshot.INSTANCE;
		Font tr = mc.font;
		String title = "⛏ AUTO PILOT";
		String line = status == null || status.isEmpty() ? "…" : status;
		String sub = "Mined " + mined + (s.apTarget > 0 ? "/" + s.apTarget : "") + " · Known " + scanner.knownCount()
				+ (missingTool.isEmpty() ? "" : " · Need better pickaxe");
		int w = Math.max(tr.width(title) + 10 + tr.width(line), tr.width(sub)) + 16;
		int x = 6, y = 6;
		// colours follow the dashboard theme (Crimson / Amethyst / Emerald / Gold / Sapphire)
		boolean alert = combat.mode() != CombatBrain.Mode.NONE;
		int accent = CrimsonTheme.CRIMSON;
		int stateDot = alert ? 0xFFFF4D6A : paused ? CrimsonTheme.GOLD : CrimsonTheme.EMERALD;
		CrimsonTheme.drawRoundedRect(ctx, x, y, w + 6, 26, 5.0F, CrimsonTheme.withAlpha(CrimsonTheme.BG_HEADER_BOT, 0xE0));
		CrimsonTheme.drawRoundedOutline(ctx, x, y, w + 6, 26, 5.0F, 0.6F,
				CrimsonTheme.withAlpha(alert ? stateDot : CrimsonTheme.BORDER_OUTER, 0xCC));
		ctx.fill(x + 3, y + 5, x + 5, y + 21, CrimsonTheme.withAlpha(accent, 0xE6)); // accent strip
		int tx = x + 10;
		ctx.drawString(tr, title, tx, y + 4, CrimsonTheme.CRIMSON_BRIGHT);
		int dx = tx + tr.width(title) + 5;
		ctx.fill(dx, y + 6, dx + 4, y + 10, stateDot); // live state: green = working, gold = paused, red = combat
		ctx.drawString(tr, line, dx + 9, y + 4, CrimsonTheme.TEXT_PRIMARY);
		ctx.drawString(tr, sub, tx, y + 15, CrimsonTheme.TEXT_SECONDARY);
	}
}
