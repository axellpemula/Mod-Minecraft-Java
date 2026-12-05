package com.axell.voidclient.client.autopilot;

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
import com.axell.voidclient.client.gui.CrimsonTheme;
import com.axell.voidclient.client.gui.VoidBackpackScreen;
import com.axell.voidclient.compat.McCompat;
import com.axell.voidclient.network.VoidNetworking;
import com.google.gson.JsonObject;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.PlayerInput;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec2f;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.LightType;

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

	private static Phase phase = Phase.SEARCH;
	private static int phaseTicks;
	private static boolean wasInCombat;

	// mining
	private static OreScanner.OreHit target;
	private static boolean exploring;
	private static float exploreYaw = Float.NaN;
	private static int exploreFails;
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

	public static boolean isControlling() {
		return running && !paused;
	}

	public static boolean isLookLocked() {
		return isControlling();
	}

	public static boolean isEating() {
		return isControlling() && eating;
	}

	public static PlayerInput playerInput() {
		return motor.toPlayerInput();
	}

	public static Vec2f movementVector() {
		return motor.movementVector();
	}

	static LivingEntity combatTarget() {
		return combat.target();
	}

	public static void reset() {
		MinecraftClient client = MinecraftClient.getInstance();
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

	private static void start(MinecraftClient client) {
		running = true;
		paused = false;
		phase = Phase.SEARCH;
		phaseTicks = 0;
		target = null;
		exploring = false;
		exploreYaw = Float.NaN;
		exploreFails = 0;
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
			client.player.sendMessage(Text.literal("⛏ Auto Pilot ").formatted(Formatting.LIGHT_PURPLE)
					.append(Text.literal("engaged").formatted(Formatting.GREEN)), true);
		}
	}

	private static void stop(MinecraftClient client) {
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
		if (client.interactionManager != null && client.interactionManager.isBreakingBlock()) {
			client.interactionManager.cancelBlockBreaking();
		}
		if (client.player != null && client.player.isSprinting()) {
			client.player.setSprinting(false);
		}
		status = "";
	}

	/** Bot decides to stop by itself (target reached, died, no pickaxe...). */
	private static void halt(MinecraftClient client, String reason) {
		localHalt = true;
		JsonObject o = new JsonObject();
		o.addProperty("reason", reason);
		sendAction("ap_stop", o);
		if (client.player != null) {
			client.player.sendMessage(Text.literal("⛏ Auto Pilot: ").formatted(Formatting.LIGHT_PURPLE)
					.append(Text.literal(reason).formatted(Formatting.WHITE)), true);
		}
		stop(client);
	}

	// =================================================================== main tick

	public static void onClientTick(MinecraftClient client) {
		ClientStateSnapshot s = ClientStateSnapshot.INSTANCE;
		if (!s.autoPilot) localHalt = false;
		boolean want = s.autoPilot && !localHalt && client.player != null && client.world != null;
		if (!want) {
			if (running) stop(client);
			return;
		}
		if (!running) start(client);

		ClientPlayerEntity p = client.player;
		tick++;
		motor.clearKeys();

		if (p.isDead() || p.getHealth() <= 0.0F) {
			halt(client, "stopped (you died)");
			return;
		}

		// adopt a menu we asked the server to open (crafting table, furnace, Void Backpack)
		BotCursor.tick(client);
		if (expectScreenClass != null) {
			if (client.currentScreen != null && expectScreenClass.isInstance(client.currentScreen)) {
				ownScreen(client.currentScreen);
				expectScreenClass = null;
			} else if (tick > expectScreenUntil) {
				expectScreenClass = null;
			}
		}

		String pause = null;
		if (p.isSpectator()) pause = "spectator";
		else if (ReturnByDeathClientController.isActive() || TimeStopCinematicController.isInputLocked()) pause = "cinematic";
		else if (client.currentScreen != null && client.currentScreen != botScreen) pause = "menu open";
		if (pause != null) {
			if (!paused) {
				breakTarget = null;
				stopEating(client);
				Hands.releaseAll(client);
				motor.resetAim();
				if (client.interactionManager != null && client.interactionManager.isBreakingBlock()) {
					client.interactionManager.cancelBlockBreaking();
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

		if (model == null || model.world != client.world || model.player != p) {
			model = new WorldModel(client.world, p);
		}
		if (tick % 40 == 0) model.invalidateToolCache();
		phaseTicks++;

		if (s.apOreMask == 0) {
			halt(client, "no ore selected");
			return;
		}
		scanner.tick(client.world, p.getBlockPos(), s.apRadius, s.apOreMask, s.apMinY, s.apMaxY);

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
		if (botScreen != null && client.currentScreen == botScreen) {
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

	private static void finishTick(MinecraftClient client, ClientPlayerEntity p) {
		motor.applyRotation(p);
		boolean canSprint = p.getHungerManager().getFoodLevel() > 6 || p.getAbilities().allowFlying;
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

	private static BlockPos feet(ClientPlayerEntity p) {
		return BlockPos.ofFloored(p.getX(), p.getY() + 0.25, p.getZ());
	}

	private static void tickMining(MinecraftClient client, ClientPlayerEntity p, ClientStateSnapshot s) {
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

	private static void doSearch(MinecraftClient client, ClientPlayerEntity p, ClientStateSnapshot s) {
		breakTarget = null;
		fetchingDrops = false;
		OreScanner.OreHit hit = pickTarget(client, p, s);
		if (hit != null) {
			target = hit;
			exploring = false;
			exploreFails = 0;
			beginPlan(p, hit.pos(), s);
			return;
		}
		if (!scanner.hasFullPass()) {
			status = "Scanning for ores…";
			if (Float.isNaN(scanYaw)) scanYaw = p.getYaw();
			// calm look-around (left/right sweep) while "thinking", never a full spin
			motor.look(scanYaw + MathHelper.sin(phaseTicks * 0.045F) * 35.0F, 12.0F, 5.0F);
			return;
		}
		// nothing in range → strip-mine forward to discover new chunks
		target = null;
		if (Float.isNaN(exploreYaw)) {
			exploreYaw = Math.round(p.getYaw() / 90.0F) * 90.0F;
		}
		double rad = Math.toRadians(exploreYaw);
		BlockPos f = feet(p);
		int gy = MathHelper.clamp(f.getY(), s.apMinY + 1, Math.max(s.apMinY + 1, s.apMaxY - 1));
		exploreGoalPos = new BlockPos(
				MathHelper.floor(f.getX() + 0.5 - Math.sin(rad) * 20.0),
				gy,
				MathHelper.floor(f.getZ() + 0.5 + Math.cos(rad) * 20.0));
		exploring = true;
		beginPlan(p, exploreGoalPos, s);
	}

	private static OreScanner.OreHit pickTarget(MinecraftClient client, ClientPlayerEntity p, ClientStateSnapshot s) {
		PlayerInventory inv = p.getInventory();
		BlockPos f = feet(p);
		OreScanner.OreHit best = null;
		double bestScore = Double.MAX_VALUE;
		String missing = "";
		for (List<OreScanner.OreHit> list : scanner.chunks()) {
			for (OreScanner.OreHit h : list) {
				BlockPos pos = h.pos();
				Long until = blacklist.get(pos.asLong());
				if (until != null && until > tick) continue;
				if (Math.abs(pos.getX() - f.getX()) > s.apRadius || Math.abs(pos.getZ() - f.getZ()) > s.apRadius) continue;
				BlockState st = client.world.getBlockState(pos);
				AutoPilotOre ore = AutoPilotOre.byBlock(st.getBlock());
				if (ore == null || !ore.in(s.apOreMask)) continue;
				if (!InventoryBrain.canHarvest(inv, st)) {
					missing = ore.label;
					continue;
				}
				if (lavaTouching(pos)) continue;
				double dx = pos.getX() - f.getX(), dz = pos.getZ() - f.getZ();
				double dy = pos.getY() - f.getY();
				double score = Math.sqrt(dx * dx + dz * dz) + Math.abs(dy) * (dy > 0 ? 2.0 : 1.4);
				if (ore.in(s.apPriorityMask)) score /= 3.0;
				if (score < bestScore) {
					bestScore = score;
					best = h;
				}
			}
		}
		missingTool = missing;
		return best;
	}

	private static String targetLabel() {
		return target == null ? "ore" : target.ore().label;
	}

	private static boolean lavaTouching(BlockPos pos) {
		for (Direction d : Direction.values()) {
			if (WorldModel.isLavaLike(model.state(pos.offset(d)))) return true;
		}
		return false;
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

	private static void beginPlan(ClientPlayerEntity p, BlockPos goal, ClientStateSnapshot s) {
		BlockPos f = feet(p);
		if (!exploring && PathFinder.isGoalFor(goal, f)) {
			setPhase(Phase.MINE);
			return;
		}
		finder = new PathFinder(model, f, goal, s.apRadius + 24, 30000, avoidSet())
				.withBridgeBlocks(p.getAbilities().creativeMode ? 0 : BlockSkills.countBlocks(p.getInventory()));
		setPhase(Phase.PLAN);
	}

	private static void doPlan(MinecraftClient client, ClientPlayerEntity p, ClientStateSnapshot s) {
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
		if (goal != null) motor.lookAt(p, Vec3d.ofCenter(goal), 6.0F);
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
				exploreYaw += 90.0F;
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
		resetStall();
		setPhase(Phase.TRAVEL);
	}

	private static void resetStall() {
		bestProgress = Double.MAX_VALUE;
		stallTicks = 0;
		replansThisStep = 0;
	}

	private static void doTravel(MinecraftClient client, ClientPlayerEntity p, ClientStateSnapshot s) {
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
			if (!exploring && target != null && PathFinder.isGoalFor(target.pos(), f)) {
				setPhase(Phase.MINE);
			} else if (exploring && exploreGoalPos != null && f.getManhattanDistance(exploreGoalPos) <= 2) {
				exploring = false;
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
			AutoPilotOre still = AutoPilotOre.byBlock(client.world.getBlockState(target.pos()).getBlock());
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

		boolean straightNext = stepIdx + 1 < path.size()
				&& path.get(stepIdx + 1).dx() == st.dx() && path.get(stepIdx + 1).dz() == st.dz();
		if (f.getX() == st.to().getX() && f.getZ() == st.to().getZ() && Math.abs(p.getY() - st.to().getY()) < 0.6
				&& (hdist < 0.42 || (straightNext && hdist < 0.8))
				&& (p.isOnGround() || p.isTouchingWater())) {
			stepIdx++;
			resetStall();
			breakTarget = null;
			doTravel(client, p, s);
			return;
		}
		if (f.getManhattanDistance(st.from()) > 3 && f.getManhattanDistance(st.to()) > 3) {
			restartRoute(); // knocked off the path (mob hit, water...)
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
			BlockPos floor = st.to().down();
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
					if (motor.yawError(p) < 30.0F && p.isSneaking() && p.isOnGround()) {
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

		// 4. walk
		float pitch = switch (st.type()) {
			case ASCEND -> -5.0F;
			case DESCEND, FALL -> 32.0F;
			default -> 14.0F;
		};
		// right on top of the step point the angle to it is noise → follow the path direction instead
		boolean vertical = st.dx() == 0 && st.dz() == 0;
		if (vertical) {
			// pillar / dig-down column: just side-step to its middle, camera stays calm
			if (hdist > 0.12) motor.moveWorld(p, dx, dz);
		} else {
			float yaw = hdist < 0.6 ? Motor.yawTo(st.dx(), st.dz()) : Motor.yawTo(dx, dz);
			motor.look(yaw, pitch, 20.0F);
			if (motor.yawError(p) < 45.0F && hdist > 0.12) motor.forward = true;
		}
		if (st.type() == PathFinder.MoveType.ASCEND && p.isOnGround() && hdist < 1.5 && p.getY() < st.to().getY() - 0.4) {
			motor.jump = true;
		}
		if (p.isTouchingWater()) motor.jump = true;
		if (p.horizontalCollision && p.isOnGround() && st.type() == PathFinder.MoveType.WALK && stallTicks > 8) {
			motor.jump = true;
		}
		motor.sprint = st.type() == PathFinder.MoveType.WALK && clearRunAhead(3);
		status = fetchingDrops ? "Collecting drops below" : exploring || target == null ? "Exploring" : ("Heading to " + targetLabel() + " · " + (int) Math.sqrt(p.squaredDistanceTo(Vec3d.ofCenter(target.pos()))) + "m");

		double progress = hdist + Math.abs(p.getY() - st.to().getY());
		if (progress < bestProgress - 0.04) {
			bestProgress = progress;
			stallTicks = 0;
		} else if (++stallTicks == 30) {
			motor.jump = true;
		} else if (stallTicks > 70) {
			if (f.equals(stallFeet)) {
				stallStrikes++;
			} else {
				stallFeet = f;
				stallStrikes = 1;
			}
			// already re-planned once here and still can't get up there → build our way up
			if (stallStrikes >= 2 && st.to().getY() > f.getY() && p.isOnGround() && !p.isTouchingWater()
					&& !p.getAbilities().creativeMode && BlockSkills.countBlocks(p.getInventory()) >= 1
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
			case WALK, BRIDGE -> new BlockPos[]{to.up(), to};
			case PILLAR -> new BlockPos[]{from.up(2)};
			case DIG_DOWN -> new BlockPos[]{to};
			case ASCEND -> new BlockPos[]{from.up(2), to.up(), to};
			case DESCEND -> new BlockPos[]{to.up(2), to.up(), to};
			case FALL -> new BlockPos[]{new BlockPos(to.getX(), from.getY() + 1, to.getZ()), new BlockPos(to.getX(), from.getY(), to.getZ())};
		};
		for (BlockPos c : cells) {
			if (!model.isPassable(c.getX(), c.getY(), c.getZ())) return c;
		}
		return null;
	}

	private static void beginBreak(MinecraftClient client, ClientPlayerEntity p, BlockPos pos) {
		BlockState st = client.world.getBlockState(pos);
		PlayerInventory inv = p.getInventory();
		int tool = InventoryBrain.bestToolFor(inv, st);
		if (tool >= 0 && tool != McCompat.selectedSlot(inv)) {
			int sel = McCompat.selectedSlot(inv);
			ItemStack held = inv.getStack(sel);
			boolean heldIsTool = !held.isEmpty() && (held.isDamageable());
			InventoryBrain.selectSlot(client, tool, heldIsTool ? sel : InventoryBrain.spareHotbarSlot(inv, -1));
		}
		Vec3d eye = p.getEyePos();
		Vec3d c = Vec3d.ofCenter(pos);
		Direction side = Direction.getFacing(eye.x - c.x, eye.y - c.y, eye.z - c.z);
		Vec3d face = c.add(side.getOffsetX() * 0.45, side.getOffsetY() * 0.45, side.getOffsetZ() * 0.45);
		motor.lookAt(p, face, 16.0F);
		breakTarget = pos;
		// something else in front of the crosshair? a player would just mine through it
		if (motor.aimError(p) < 2.5F) {
			BlockHitResult hit = Hands.blockUnderCrosshair(p);
			if (hit != null && !hit.getBlockPos().equals(pos)) {
				BlockPos in = hit.getBlockPos();
				if (!in.equals(feet(p).down()) && model.isBreakable(in.getX(), in.getY(), in.getZ())
						&& !model.isDangerousToBreak(in.getX(), in.getY(), in.getZ())) {
					breakTarget = in;
				}
			}
		}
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

	private static void doMine(MinecraftClient client, ClientPlayerEntity p, ClientStateSnapshot s) {
		if (target == null) {
			setPhase(Phase.SEARCH);
			return;
		}
		BlockPos pos = target.pos();
		AutoPilotOre ore = AutoPilotOre.byBlock(client.world.getBlockState(pos).getBlock());
		if (ore == null) {
			breakTarget = null;
			int gone = 1 + scanner.sweepGone(client.world, pos, 6);
			mined += gone;
			scanner.forget(pos);
			if (s.apTarget > 0 && mined >= s.apTarget) {
				halt(client, "target reached ✓ (" + mined + " ores)");
				return;
			}
			setPhase(Phase.COLLECT);
			return;
		}
		if (!PathFinder.isGoalFor(pos, feet(p))) {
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

	private static void doCollect(MinecraftClient client, ClientPlayerEntity p) {
		breakTarget = null;
		status = "Collecting drops";
		if (phaseTicks > 50) {
			target = null;
			setPhase(Phase.SEARCH);
			return;
		}
		Box box = p.getBoundingBox().expand(5.0, 2.0, 5.0);
		ItemEntity nearest = null;
		double bestD = Double.MAX_VALUE;
		for (ItemEntity it : client.world.getEntitiesByClass(ItemEntity.class, box, e -> e.isAlive())) {
			double d = p.squaredDistanceTo(it);
			if (Math.abs(it.getY() - p.getY()) > 1.6) continue;
			if (d < bestD) {
				bestD = d;
				nearest = it;
			}
		}
		if (nearest == null) {
			if (phaseTicks > 8) {
				target = null;
				// mined something high up? the drops fell down — go and get them
				ItemEntity below = droppedBelow(client, p);
				if (below != null && !fetchingDrops) {
					fetchingDrops = true;
					exploring = true;
					exploreGoalPos = below.getBlockPos();
					restartRoute();
					return;
				}
				setPhase(Phase.SEARCH);
			}
			return;
		}
		double dx = nearest.getX() - p.getX(), dz = nearest.getZ() - p.getZ();
		if (dx * dx + dz * dz < 0.25) return; // basically on it, the pickup will happen
		motor.look(Motor.yawTo(dx, dz), 30.0F, 18.0F);
		if (motor.yawError(p) < 50.0F) CombatBrain.safeMove(model, motor, p, dx, dz);
	}

	/** Item lying up to 12 blocks below us (fell from a wall / ceiling ore we just mined). */
	private static ItemEntity droppedBelow(MinecraftClient client, ClientPlayerEntity p) {
		Box box = new Box(p.getX() - 6, p.getY() - 12, p.getZ() - 6, p.getX() + 6, p.getY() - 1.0, p.getZ() + 6);
		ItemEntity best = null;
		double bestD = Double.MAX_VALUE;
		for (ItemEntity it : client.world.getEntitiesByClass(ItemEntity.class, box, e -> e.isAlive() && e.isOnGround())) {
			if (!InventoryBrain.isLoot(it.getStack())) continue; // ore drops (raw iron, diamonds, coal…)
			double d = p.squaredDistanceTo(it);
			if (d < bestD) {
				bestD = d;
				best = it;
			}
		}
		return best;
	}

	// =================================================================== maintenance

	private static boolean maybeStartMaintenance(MinecraftClient client, ClientPlayerEntity p, ClientStateSnapshot s) {
		PlayerInventory inv = p.getInventory();

		// --- crafting: urgent when the pickaxe is gone, otherwise a periodic check (upgrade, torches)
		if (s.apCraft && !p.getAbilities().creativeMode && tick >= nextCraftTick && p.isOnGround()) {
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

		if (phase == Phase.MINE || breakTarget != null || !p.isOnGround()) return false;

		// --- put on better armour / move a shield into the off hand (real right click / F key)
		if (tick >= nextEquipTick && combat.isSafe(8.0) && !p.getAbilities().creativeMode) {
			nextEquipTick = tick + 20;
			if (InventoryBrain.armorUpgrade(inv) >= 0 || InventoryBrain.wantsShieldEquipped(inv)) {
				subTimer = 0;
				equipTries = 0;
				setPhase(Phase.EQUIP);
				return true;
			}
		}

		// --- eat (also tops the food bar up after damage: health only regenerates at 18+ food)
		int food = p.getHungerManager().getFoodLevel();
		boolean emergency = p.getHealth() <= s.apFleeHp + 2;
		boolean hurt = p.getHealth() <= p.getMaxHealth() - 4.0F && food < 18;
		if (s.apEat && tick >= nextEatTick && combat.isSafe(10.0) && !p.getAbilities().creativeMode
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
		if (s.apTorch && tick >= nextTorchTick && !p.isTouchingWater()) {
			BlockPos f = feet(p);
			boolean dark = client.world.getLightLevel(LightType.BLOCK, f) <= 1
					&& client.world.getLightLevel(LightType.SKY, f) <= 3;
			boolean farFromLast = lastTorch == null || lastTorch.getSquaredDistance(f) >= 81;
			if (dark && farFromLast && model.state(f).isAir()
					&& model.state(f.down()).isSideSolidFullSquare(client.world, f.down(), Direction.UP)) {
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
			trashYaw = p.getYaw() + 180.0F;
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

	private static int countThrowable(PlayerInventory inv, ClientStateSnapshot s) {
		int n = 0;
		for (int i = 0; i < 36; i++) {
			if (InventoryBrain.isJunk(inv.getStack(i)) && !Workshop.isReserved(inv, i, s.apCraft)
					&& !BlockSkills.isBuildReserve(inv, i)) n++;
		}
		return n;
	}

	private static int countDepositable(PlayerInventory inv, ClientStateSnapshot s) {
		int n = 0;
		for (int i = 0; i < 36; i++) {
			if (InventoryBrain.isLoot(inv.getStack(i)) && !Workshop.isReserved(inv, i, s.apCraft)) n++;
		}
		return n;
	}

	private static void tickCraft(MinecraftClient client, ClientPlayerEntity p, ClientStateSnapshot s) {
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
		closeBotScreen(MinecraftClient.getInstance());
		eating = false;
		restartRoute();
	}

	private static void tickEat(MinecraftClient client, ClientPlayerEntity p, ClientStateSnapshot s) {
		breakTarget = null;
		status = "Eating";
		motor.look(p.getYaw(), 28.0F, 8.0F);
		if (phaseTicks >= 3) {
			eating = true; // finishTick holds the real right-click key while this is set
		}
		boolean ate = p.getHungerManager().getFoodLevel() > foodAtStart;
		if (phaseTicks > 90 || (phaseTicks > 12 && !p.isUsingItem() && (ate || phaseTicks > 25))) {
			stopEating(client);
			nextEatTick = tick + (ate ? 30 : 400);
			finishMaintenance();
		}
	}

	/** Wears a better armour piece (right click with it) or puts the shield in the off hand (F). */
	private static void tickEquip(MinecraftClient client, ClientPlayerEntity p) {
		breakTarget = null;
		PlayerInventory inv = p.getInventory();
		int armor = InventoryBrain.armorUpgrade(inv);
		boolean shield = armor < 0 && InventoryBrain.wantsShieldEquipped(inv);
		if ((armor < 0 && !shield) || phaseTicks > 200 || equipTries > 6) {
			if (armor >= 0 || shield) nextEquipTick = tick + 1200; // e.g. a cursed piece won't come off
			finishMaintenance();
			return;
		}
		int idx = armor >= 0 ? armor : InventoryBrain.findShield(inv);
		status = armor >= 0 ? "Putting on armour" : "Equipping shield";
		motor.look(p.getYaw(), 62.0F, 10.0F); // eyes on the floor: the click must not open anything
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
			if (b != null && BlockSkills.isInteractive(client.world.getBlockState(b.getBlockPos()))) {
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

	private static void stopEating(MinecraftClient client) {
		if (eating && client.options != null) {
			client.options.useKey.setPressed(false);
		}
		eating = false;
	}

	private static void tickTorch(MinecraftClient client, ClientPlayerEntity p) {
		breakTarget = null;
		status = "Placing torch";
		BlockPos f = feet(p);
		BlockPos floor = f.down();
		motor.lookAt(p, new Vec3d(f.getX() + 0.5, f.getY() + 0.02, f.getZ() + 0.5), 14.0F);
		ItemStack held = p.getMainHandStack();
		if (!client.world.getBlockState(f).isAir()) {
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

	private static void tickTrash(MinecraftClient client, ClientPlayerEntity p) {
		breakTarget = null;
		status = "Trashing junk";
		PlayerInventory inv = p.getInventory();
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
				if (client.currentScreen != botScreen || botScreen == null) {
					nextTrashTick = tick + 200;
					finishMaintenance();
					return;
				}
				if (--subTimer > 0) return;
				ClientStateSnapshot s = ClientStateSnapshot.INSTANCE;
				for (int i = 35; i >= 0; i--) {
					if (InventoryBrain.isJunk(inv.getStack(i)) && i != McCompat.selectedSlot(inv)
							&& !Workshop.isReserved(inv, i, s.apCraft) && !BlockSkills.isBuildReserve(inv, i)) {
						int slot = BotCursor.slotOf(p.playerScreenHandler, inv, i);
						if (slot >= 0) BotCursor.click(slot, 1, SlotActionType.THROW); // Ctrl+Q on the hovered stack
					}
				}
				subStep = 2;
			}
			case 2 -> {
				if (client.currentScreen != botScreen) {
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

	private static void tickBackpack(MinecraftClient client, ClientPlayerEntity p) {
		breakTarget = null;
		status = "Stashing loot → Backpack";
		PlayerInventory inv = p.getInventory();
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
					if (!sentSlots.contains(i) && InventoryBrain.isLoot(inv.getStack(i))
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

	static void closeBotScreen(MinecraftClient client) {
		BotCursor.clearQueue();
		if (client != null && botScreen != null && client.currentScreen == botScreen) {
			if (botScreen instanceof HandledScreen<?> && client.player != null) {
				client.player.closeHandledScreen();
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
		if (screen instanceof HandledScreen<?>) BotCursor.attach(screen);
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

	static void breakBlock(MinecraftClient client, ClientPlayerEntity p, BlockPos pos) {
		beginBreak(client, p, pos);
	}

	private static void sendAction(String action, JsonObject obj) {
		if (ClientPlayNetworking.canSend(VoidNetworking.ActionC2SPayload.ID)) {
			ClientPlayNetworking.send(new VoidNetworking.ActionC2SPayload(action, obj.toString()));
		}
	}

	// =================================================================== HUD

	public static void renderHud(DrawContext ctx) {
		if (!running) return;
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc == null || mc.player == null || mc.options.hudHidden || mc.currentScreen != null && mc.currentScreen != botScreen) {
			return;
		}
		ClientStateSnapshot s = ClientStateSnapshot.INSTANCE;
		TextRenderer tr = mc.textRenderer;
		String title = "⛏ AUTO PILOT";
		String line = status == null || status.isEmpty() ? "…" : status;
		String sub = "Mined " + mined + (s.apTarget > 0 ? "/" + s.apTarget : "") + " · Known " + scanner.knownCount()
				+ (missingTool.isEmpty() ? "" : " · Need better pickaxe");
		int w = Math.max(tr.getWidth(title) + 10 + tr.getWidth(line), tr.getWidth(sub)) + 16;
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
		ctx.drawTextWithShadow(tr, title, tx, y + 4, CrimsonTheme.CRIMSON_BRIGHT);
		int dx = tx + tr.getWidth(title) + 5;
		ctx.fill(dx, y + 6, dx + 4, y + 10, stateDot); // live state: green = working, gold = paused, red = combat
		ctx.drawTextWithShadow(tr, line, dx + 9, y + 4, CrimsonTheme.TEXT_PRIMARY);
		ctx.drawTextWithShadow(tr, sub, tx, y + 15, CrimsonTheme.TEXT_SECONDARY);
	}
}
