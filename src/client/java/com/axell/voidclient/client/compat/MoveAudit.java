/*
 * Void Client - Copyright (C) 2026 xVoid Axell. GPL-3.0-or-later.
 */

package com.axell.voidclient.client.compat;

import com.axell.voidclient.autopilot.AutoPilotOre;
import com.axell.voidclient.client.ClientStateSnapshot;
import com.axell.voidclient.client.autopilot.AutoPilotController;
import com.axell.voidclient.compat.McCompat;
import com.axell.voidclient.network.VoidNetworking;
import com.axell.voidclient.state.PlayerProfile;
import com.axell.voidclient.state.VoidStateManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/**
 * Auto Pilot movement audit (part of WorldAudit, after the combat audit). Courses are built out of blocks in the CI
 * world, each with one diamond ore at the end; Auto Pilot is switched on and has to walk there and mine it. Per course
 * it prints the time, the distance walked against the straight line, and how the camera moved: total rotation, wobble
 * (the turn direction flipping back and forth) and jerk (change of turn speed per tick) — the numbers used to compare
 * movement / camera AI versions.
 *
 * <p>The "plan" courses that follow have several ores: they measure target choice and route order (time, distance,
 * blocks dug / placed and the order the ores were taken in).
 */
final class MoveAudit {
	private static final int COURSE_TICKS = 20 * 60;
	private static final int SETTLE_TICKS = 20;
	/** Area every course is built in (relative to the origin), cleared before each course. */
	private static final int MIN_X = -6, MAX_X = 26, MIN_Z = -12, MAX_Z = 16;

	private record Course(String group, String name, int[][] ores, int need, float startYaw, BiConsumer<ServerLevel, BlockPos> build) {
		Course(String name, int oreX, int oreZ, float startYaw, BiConsumer<ServerLevel, BlockPos> build) {
			this("move", name, new int[][]{{oreX, 0, oreZ}}, 1, startYaw, build);
		}
	}

	private static final List<Course> COURSES = List.of(
			// open ground, ore diagonally ahead, we start looking the other way
			new Course("open", 14, 9, 147.0F, (level, o) -> {
			}),
			// a 1-high wall (jump), a 3-high obsidian wall with a door (detour), a 1-deep ditch (down + up)
			new Course("obstacles", 20, 0, 90.0F, (level, o) -> {
				for (int z = -8; z <= 8; z++) {
					set(level, o, 5, 0, z, Blocks.STONE.defaultBlockState());
					if (z != 5 && z != 6) {
						for (int y = 0; y < 3; y++) set(level, o, 10, y, z, Blocks.OBSIDIAN.defaultBlockState());
					}
					set(level, o, 14, -1, z, Blocks.AIR.defaultBlockState());
					set(level, o, 15, -1, z, Blocks.AIR.defaultBlockState());
				}
			}),
			// an obsidian corridor with two turns
			new Course("corridor", 16, 8, 90.0F, (level, o) -> {
				for (int x = 0; x <= 17; x++) {
					for (int z = -2; z <= 11; z++) {
						boolean open = (x <= 9 && z >= 0 && z <= 1) || (x >= 8 && x <= 9 && z >= 0 && z <= 9)
								|| (x >= 8 && x <= 15 && z >= 8 && z <= 9);
						if (open) continue;
						for (int y = 0; y < 3; y++) set(level, o, x, y, z, Blocks.OBSIDIAN.defaultBlockState());
					}
				}
			}),
			// tour order: ores on both sides of the start in a line. Greedy "nearest next" zig-zags (≈58 blocks),
			// one side first then the other is ≈30
			new Course("plan", "field", new int[][]{{2, 0, 3}, {-2, 0, -4}, {2, 0, 7}, {-2, 0, -9}, {2, 0, 12}}, 5, 90.0F,
					(level, o) -> {
					}),
			// target choice (4 wanted): one ore 6 blocks ahead inside deepslate (dig ~4 blocks) or a 4-ore vein
			// 10 blocks away in the open
			new Course("plan", "vein", new int[][]{{6, 0, 0}, {0, 0, -10}, {1, 0, -10}, {0, 1, -10}, {1, 1, -10}}, 4, 270.0F,
					(level, o) -> {
						for (int x = 2; x <= 10; x++) {
							for (int z = -3; z <= 3; z++) {
								for (int y = 0; y <= 3; y++) set(level, o, x, y, z, Blocks.DEEPSLATE.defaultBlockState());
							}
						}
					}),
			// ores up a cliff face (2 and 3 blocks above the floor): reach them from the ground instead of digging in
			new Course("plan", "wall", new int[][]{{6, 2, -2}, {6, 3, 0}, {6, 2, 2}}, 3, 270.0F, (level, o) -> {
				for (int x = 6; x <= 8; x++) {
					for (int z = -5; z <= 5; z++) {
						for (int y = 0; y <= 5; y++) set(level, o, x, y, z, Blocks.STONE.defaultBlockState());
					}
				}
			}),
			// safety: start inside a stone-ringed lava pool — getting out fast is the whole point (hp shows the delay)
			new Course("safety", "lava", new int[][]{{8, 0, 0}}, 1, 90.0F, (level, o) -> {
				for (int x = -2; x <= 2; x++) {
					for (int z = -2; z <= 2; z++) {
						boolean ring = Math.abs(x) == 2 || Math.abs(z) == 2;
						set(level, o, x, 0, z, ring ? Blocks.STONE.defaultBlockState() : Blocks.LAVA.defaultBlockState());
					}
				}
			}),
			// safety: submerged in an obsidian-ringed pool with four seconds of air — the ring has no path out
			// (iron pickaxe cannot dig it and the floor is off-limits under water), so only swimming up works
			new Course("safety", "drown", new int[][]{{8, 0, 0}}, 1, 90.0F, (level, o) -> {
				for (int x = -3; x <= 3; x++) {
					for (int z = -3; z <= 3; z++) {
						boolean ring = Math.abs(x) == 3 || Math.abs(z) == 3;
						for (int y = 0; y <= 2; y++) {
							if (ring) set(level, o, x, y, z, Blocks.OBSIDIAN.defaultBlockState());
							else set(level, o, x, y, z, Blocks.WATER.defaultBlockState());
						}
					}
				}
			}));
	private static final int MIN_Y = -2, MAX_Y = 5;

	private static BlockPos origin;
	private static int index;
	private static int ticks;
	private static boolean settling;
	private static boolean measuring;
	private static int halts;
	private static int replansAtStart, stallsAtStart;
	// camera / path metrics (client thread)
	private static float lastYaw, lastPitch, lastDYaw;
	private static double lastX, lastZ;
	private static double yawTravel, pitchTravel, walked, jerkMax, jerkSq;
	private static int wobbles, samples;
	private static double totalTime;
	private static int totalWobbles, mined;
	private static double planTime;
	private static int planMined, planCourses, planDug;
	private static double safetyTime, safetyHpLost;
	private static int safetyEscaped, safetyCourses;
	private static float hpMin;
	private static boolean dangerSeen;
	// plan course bookkeeping: solid cells after the build, ores already gone (in order)
	private static final Set<Long> builtSolid = new HashSet<>();
	private static final List<Integer> order = new ArrayList<>();

	private MoveAudit() {
	}

	static BooleanSupplier start(Minecraft mc) {
		String math = AutoPilotController.moveMathSelfTest();
		if (math != null) WorldAudit.fail("move math self test: " + math);
		else System.out.println("VOID-AUDIT move math self test ok");
		String hazard = AutoPilotController.hazardPathSelfTest(mc);
		System.out.println("VOID-AUDIT move hazard path test " + hazard);
		if (hazard != null && hazard.startsWith("FAIL")) WorldAudit.fail("hazard path test: " + hazard);
		index = 0;
		settling = true;
		ticks = 0;
		measuring = false;
		totalTime = 0.0;
		totalWobbles = 0;
		mined = 0;
		planTime = 0.0;
		planMined = planCourses = planDug = 0;
		safetyTime = safetyHpLost = 0.0;
		safetyEscaped = safetyCourses = 0;
		hpMin = 20.0F;
		dangerSeen = false;
		onServer(mc, (server, p) -> {
			BlockPos o = p.blockPosition();
			ServerLevel level = McCompat.world(p);
			for (int i = 0; i < 6 && level.getBlockState(o.below()).isAir(); i++) o = o.below(); // mid-jump
			origin = o;
			PlayerProfile profile = VoidStateManager.getProfile(p);
			profile.autoPilot = false;
			profile.apFight = true;
			profile.apEat = false;
			profile.apTorch = false;
			profile.apTrash = false;
			profile.apCraft = false;
			profile.apBackpack = false;
			profile.apOreMask = AutoPilotOre.DEFAULT_MASK;
			profile.apPriorityMask = AutoPilotOre.DEFAULT_PRIORITY;
			profile.apRadius = 32;
			profile.apMinY = -64;
			profile.apMaxY = 64;
			profile.apTarget = 0;
			VoidNetworking.sendSyncState(p, "", true);
			return "origin " + origin.toShortString();
		});
		return () -> tick(mc);
	}

	private static boolean tick(Minecraft mc) {
		if (index >= COURSES.size()) return finish(mc);
		Course c = COURSES.get(index);
		ticks++;
		if (settling) {
			if (mc.screen != null) {
				System.out.println("VOID-AUDIT move closing leftover screen " + mc.screen.getClass().getSimpleName());
				mc.setScreen(null);
			}
			if (ticks == 1) build(mc, c);
			if (ticks == SETTLE_TICKS - 3 && !c.group().equals("safety")) {
				// switch on only now: the scanner starts fresh on the finished course
				onServer(mc, (server, p) -> {
					VoidStateManager.getProfile(p).autoPilot = true;
					VoidNetworking.sendSyncState(p, "", true);
					return c.name() + " auto pilot on";
				});
			}
			if (ticks < SETTLE_TICKS) return false;
			settling = false;
			ticks = 0;
			beginMeasure(mc, c);
			return false;
		}
		sample(mc);
		if (ticks % 20 == 0) ScreenTour.progress("move " + c.name() + " " + ticks / 20 + "s");
		if (ticks % 40 == 0 && mc.player != null) {
			System.out.println(String.format(Locale.ROOT, "VOID-AUDIT move %s t=%ds at=(%.1f, %.1f, %.1f) status: %s",
					c.name(), ticks / 20, mc.player.getX() - origin.getX(), mc.player.getY() - origin.getY(),
					mc.player.getZ() - origin.getZ(), AutoPilotController.statusText())
					+ (mc.screen == null ? "" : " screen=" + mc.screen.getClass().getSimpleName()));
		}
		if (c.group().equals("safety")) {
			LocalPlayer pl = mc.player;
			if (pl != null) {
				boolean danger = pl.isInLava() || pl.isEyeInFluid(FluidTags.WATER);
				if (danger) dangerSeen = true;
				if (ticks % 5 == 0 && ticks <= 35) {
					System.out.println(String.format(Locale.ROOT,
							"VOID-AUDIT safety %s t=%d y=%.2f inWater=%b eyeWater=%b air=%d danger=%b seen=%b status=%s",
							c.name(), ticks, pl.getY(), pl.isInWater(), pl.isEyeInFluid(FluidTags.WATER),
							pl.getAirSupply(), danger, dangerSeen, AutoPilotController.statusText()));
				}
				if (pl.getHealth() <= 0.0F) {
					end(mc, c, "DIED");
					return false;
				}
				if (dangerSeen && !danger) {
					end(mc, c, "ESCAPED");
					return false;
				}
				if (!ClientStateSnapshot.INSTANCE.autoPilot) { // the bot gave up before getting out
					halts++;
					end(mc, c, "STUCK");
					return false;
				}
			}
			if (ticks >= COURSE_TICKS) {
				end(mc, c, "TIMEOUT");
				return false;
			}
			return false;
		}
		String state = serverCall(mc, (server, p) -> {
			ServerLevel level = McCompat.world(p);
			for (Entity e : level.getEntities(p, p.getBoundingBox().inflate(64.0D), e -> e instanceof Enemy)) {
				e.discard(); // natural spawns: this audit is about walking, not fighting
			}
			PlayerProfile profile = VoidStateManager.getProfile(p);
			for (int i = 0; i < c.ores().length; i++) {
				int[] o = c.ores()[i];
				if (!order.contains(i) && !level.getBlockState(origin.offset(o[0], o[1], o[2])).is(Blocks.DIAMOND_ORE)) order.add(i);
			}
			if (order.size() >= c.need()) return "mined";
			return profile.autoPilot ? "walking" : "halted";
		});
		if (state.equals("halted")) {
			onServer(mc, (server, p) -> {
				VoidStateManager.getProfile(p).autoPilot = true;
				VoidNetworking.sendSyncState(p, "", true);
				return c.name() + " auto pilot back on";
			});
			halts++;
			System.out.println("VOID-AUDIT move " + c.name() + " auto pilot stopped itself, status: " + AutoPilotController.statusText());
		} else if (state.equals("mined")) {
			end(mc, c, "MINED");
		} else if (ticks >= COURSE_TICKS) {
			end(mc, c, "TIMEOUT");
		}
		return false;
	}

	private static void build(Minecraft mc, Course c) {
		onServer(mc, (server, p) -> {
			ServerLevel level = McCompat.world(p);
			BlockPos o = origin;
			for (int x = MIN_X; x <= MAX_X; x++) {
				for (int z = MIN_Z; z <= MAX_Z; z++) {
					set(level, o, x, -2, z, Blocks.DIRT.defaultBlockState());
					set(level, o, x, -1, z, Blocks.GRASS_BLOCK.defaultBlockState());
					for (int y = 0; y <= MAX_Y; y++) set(level, o, x, y, z, Blocks.AIR.defaultBlockState());
				}
			}
			AABB area = new AABB(o.getX() + MIN_X, o.getY() - 3, o.getZ() + MIN_Z, o.getX() + MAX_X + 1, o.getY() + 6, o.getZ() + MAX_Z + 1);
			for (Entity e : level.getEntities((Entity) null, area, e -> e instanceof ItemEntity || e instanceof Enemy)) e.discard();
			c.build().accept(level, o);
			for (int[] ore : c.ores()) set(level, o, ore[0], ore[1], ore[2], Blocks.DIAMOND_ORE.defaultBlockState());
			order.clear();
			builtSolid.clear();
			for (int x = MIN_X; x <= MAX_X; x++) {
				for (int z = MIN_Z; z <= MAX_Z; z++) {
					for (int y = MIN_Y; y <= MAX_Y; y++) {
						BlockPos b = o.offset(x, y, z);
						if (!level.getBlockState(b).isAir() && !level.getBlockState(b).is(Blocks.DIAMOND_ORE)) builtSolid.add(b.asLong());
					}
				}
			}
			PlayerProfile profile = VoidStateManager.getProfile(p);
			profile.apTarget = c.group().equals("plan") && c.need() < c.ores().length ? c.need() : 0;
			VoidNetworking.sendSyncState(p, "", true);
			p.getInventory().clearContent();
			p.getInventory().setItem(0, new ItemStack(Items.IRON_PICKAXE));
			p.setHealth(p.getMaxHealth());
			p.setRemainingFireTicks(0);
			p.getFoodData().setFoodLevel(20);
			p.fallDistance = 0.0;
			// safety courses wait on safe ground; beginMeasure drops them into the danger
			double sx = c.group().equals("safety") ? o.getX() + 10.5 : o.getX() + 0.5;
			p.teleportTo(level, sx, o.getY(), o.getZ() + 0.5, Set.of(), c.startYaw(), 0.0F, false);
			return c.name() + " built";
		});
	}

	private static void set(ServerLevel level, BlockPos o, int x, int y, int z, BlockState state) {
		level.setBlock(o.offset(x, y, z), state, 2);
	}

	private static void beginMeasure(Minecraft mc, Course c) {
		halts = 0;
		replansAtStart = AutoPilotController.routeRestarts;
		stallsAtStart = AutoPilotController.stallEvents;
		yawTravel = pitchTravel = walked = jerkMax = jerkSq = 0.0;
		wobbles = 0;
		samples = 0;
		measuring = true;
		LocalPlayer p = mc.player;
		if (p != null) {
			lastYaw = p.getYRot();
			lastPitch = p.getXRot();
			lastX = p.getX();
			lastZ = p.getZ();
		}
		lastDYaw = 0.0F;
		hpMin = p != null ? p.getHealth() : 20.0F;
		dangerSeen = false;
		if (c.group().equals("safety")) {
			onServer(mc, (server, sp) -> {
				ServerLevel level = McCompat.world(sp);
				// drop into the danger the moment the clock starts
				sp.teleportTo(level, origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5, Set.of(), c.startYaw(), 0.0F, false);
				sp.setRemainingFireTicks(0);
				sp.setHealth(sp.getMaxHealth());
				sp.setAirSupply(80); // four seconds of air for the drowning course
				VoidStateManager.getProfile(sp).autoPilot = true;
				VoidNetworking.sendSyncState(sp, "", true);
				return c.name() + " in danger";
			});
		}
	}

	private static void sample(Minecraft mc) {
		LocalPlayer p = mc.player;
		if (!measuring || p == null) return;
		float dYaw = Mth.wrapDegrees(p.getYRot() - lastYaw);
		float dPitch = p.getXRot() - lastPitch;
		yawTravel += Math.abs(dYaw);
		pitchTravel += Math.abs(dPitch);
		if (Math.abs(dYaw) > 0.3F && Math.abs(lastDYaw) > 0.3F && Math.signum(dYaw) != Math.signum(lastDYaw)) wobbles++;
		double jerk = Math.abs(dYaw - lastDYaw);
		jerkMax = Math.max(jerkMax, jerk);
		jerkSq += jerk * jerk;
		samples++;
		hpMin = Math.min(hpMin, p.getHealth());
		double mx = p.getX() - lastX, mz = p.getZ() - lastZ;
		double step = Math.sqrt(mx * mx + mz * mz);
		if (step < 2.0) walked += step; // (a teleport is not walking)
		lastYaw = p.getYRot();
		lastPitch = p.getXRot();
		lastDYaw = dYaw;
		lastX = p.getX();
		lastZ = p.getZ();
	}

	private static void end(Minecraft mc, Course c, String result) {
		measuring = false;
		double time = ticks / 20.0;
		if (c.group().equals("plan")) {
			endPlan(mc, c, result, time);
			return;
		}
		if (c.group().equals("safety")) {
			endSafety(mc, c, result, time);
			return;
		}
		double straight = Math.sqrt(c.ores()[0][0] * c.ores()[0][0] + c.ores()[0][2] * c.ores()[0][2]);
		if (result.equals("MINED")) mined++;
		totalTime += time;
		totalWobbles += wobbles;
		System.out.println(String.format(Locale.ROOT,
				"VOID-AUDIT move %s result=%s time=%.1fs walked=%.1fm straight=%.1fm yawTravel=%.0f pitchTravel=%.0f wobbles=%d jerkMax=%.1f jerkRms=%.2f replans=%d stalls=%d halts=%d",
				c.name(), result, time, walked, straight, yawTravel, pitchTravel, wobbles, jerkMax,
				Math.sqrt(jerkSq / Math.max(1, samples)), AutoPilotController.routeRestarts - replansAtStart,
				AutoPilotController.stallEvents - stallsAtStart, halts));
		onServer(mc, (server, p) -> {
			VoidStateManager.getProfile(p).autoPilot = false;
			VoidNetworking.sendSyncState(p, "", true);
			return c.name() + " auto pilot off";
		});
		next();
	}

	private static void next() {
		index++;
		settling = true;
		ticks = 0;
	}

	private static void endSafety(Minecraft mc, Course c, String result, double time) {
		onServer(mc, (server, p) -> {
			VoidStateManager.getProfile(p).autoPilot = false;
			VoidNetworking.sendSyncState(p, "", true);
			return c.name() + " auto pilot off";
		});
		safetyCourses++;
		if (result.equals("ESCAPED")) safetyEscaped++;
		safetyTime += time;
		double hpLost = mc.player != null ? Math.max(0.0, mc.player.getMaxHealth() - hpMin) : 0.0;
		safetyHpLost += hpLost;
		System.out.println(String.format(Locale.ROOT,
				"VOID-AUDIT safety %s result=%s time=%.1fs hpLost=%.1f walked=%.1fm yawTravel=%.0f wobbles=%d replans=%d stalls=%d halts=%d",
				c.name(), result, time, hpLost, walked, yawTravel, wobbles,
				AutoPilotController.routeRestarts - replansAtStart, AutoPilotController.stallEvents - stallsAtStart, halts));
		next();
	}

	private static void endPlan(Minecraft mc, Course c, String result, double time) {
		int[] dugPlaced = new int[2];
		onServer(mc, (server, p) -> {
			ServerLevel level = McCompat.world(p);
			for (int x = MIN_X; x <= MAX_X; x++) {
				for (int z = MIN_Z; z <= MAX_Z; z++) {
					for (int y = MIN_Y; y <= MAX_Y; y++) {
						BlockPos b = origin.offset(x, y, z);
						boolean solid = !level.getBlockState(b).isAir();
						boolean was = builtSolid.contains(b.asLong());
						if (was && !solid) dugPlaced[0]++;
						else if (!was && solid && !level.getBlockState(b).is(Blocks.DIAMOND_ORE)) dugPlaced[1]++;
					}
				}
			}
			VoidStateManager.getProfile(p).autoPilot = false;
			VoidStateManager.getProfile(p).apTarget = 0;
			VoidNetworking.sendSyncState(p, "", true);
			return c.name() + " auto pilot off";
		});
		planCourses++;
		if (result.equals("MINED")) planMined++;
		planTime += time;
		planDug += dugPlaced[0];
		StringBuilder ord = new StringBuilder();
		for (int i : order) ord.append(ord.length() == 0 ? "" : ",").append(i);
		System.out.println(String.format(Locale.ROOT,
				"VOID-AUDIT plan %s result=%s time=%.1fs ores=%d/%d walked=%.1fm dug=%d placed=%d order=%s yawTravel=%.0f wobbles=%d replans=%d stalls=%d halts=%d",
				c.name(), result, time, order.size(), c.need(), walked, dugPlaced[0], dugPlaced[1], ord.length() == 0 ? "-" : ord,
				yawTravel, wobbles, AutoPilotController.routeRestarts - replansAtStart,
				AutoPilotController.stallEvents - stallsAtStart, halts));
		next();
	}

	private static boolean finish(Minecraft mc) {
		onServer(mc, (server, p) -> {
			VoidStateManager.getProfile(p).autoPilot = false;
			VoidNetworking.sendSyncState(p, "", true);
			return "auto pilot off";
		});
		System.out.println(String.format(Locale.ROOT, "VOID-AUDIT move total mined=%d/%d time=%.1fs wobbles=%d",
				mined, COURSES.size() - planCourses - safetyCourses, totalTime, totalWobbles));
		System.out.println(String.format(Locale.ROOT, "VOID-AUDIT plan total done=%d/%d time=%.1fs dug=%d",
				planMined, planCourses, planTime, planDug));
		System.out.println(String.format(Locale.ROOT, "VOID-AUDIT safety total done=%d/%d escaped=%d time=%.1fs hpLost=%.1f",
				safetyCourses, countGroup("safety"), safetyEscaped, safetyTime, safetyHpLost));
		return true;
	}

	private static int countGroup(String group) {
		int n = 0;
		for (Course c : COURSES) {
			if (c.group().equals(group)) n++;
		}
		return n;
	}

	private interface ServerAction {
		String run(MinecraftServer server, ServerPlayer player);
	}

	private static void onServer(Minecraft mc, ServerAction action) {
		System.out.println("VOID-AUDIT move " + serverCall(mc, action));
	}

	private static String serverCall(Minecraft mc, ServerAction action) {
		MinecraftServer server = mc.getSingleplayerServer();
		if (server == null || mc.player == null) return "no integrated server";
		UUID id = mc.player.getUUID();
		Supplier<String> task = () -> {
			ServerPlayer p = server.getPlayerList().getPlayer(id);
			return p == null ? "no server player" : action.run(server, p);
		};
		return server.submit(task).join();
	}
}
