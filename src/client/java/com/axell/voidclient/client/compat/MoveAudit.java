/*
 * Void Client - Copyright (C) 2026 xVoid Axell. GPL-3.0-or-later.
 */

package com.axell.voidclient.client.compat;

import com.axell.voidclient.autopilot.AutoPilotOre;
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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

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
 */
final class MoveAudit {
	private static final int COURSE_TICKS = 20 * 60;
	private static final int SETTLE_TICKS = 20;
	/** Area every course is built in (relative to the origin), cleared before each course. */
	private static final int MIN_X = -6, MAX_X = 26, MIN_Z = -12, MAX_Z = 16;

	private record Course(String name, int oreX, int oreZ, float startYaw, BiConsumer<ServerLevel, BlockPos> build) {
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
			}));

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

	private MoveAudit() {
	}

	static BooleanSupplier start(Minecraft mc) {
		String math = AutoPilotController.moveMathSelfTest();
		if (math != null) WorldAudit.fail("move math self test: " + math);
		else System.out.println("VOID-AUDIT move math self test ok");
		index = 0;
		settling = true;
		ticks = 0;
		measuring = false;
		totalTime = 0.0;
		totalWobbles = 0;
		mined = 0;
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
			if (ticks == SETTLE_TICKS - 3) {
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
			beginMeasure(mc);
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
		String state = serverCall(mc, (server, p) -> {
			ServerLevel level = McCompat.world(p);
			for (Entity e : level.getEntities(p, p.getBoundingBox().inflate(64.0D), e -> e instanceof Enemy)) {
				e.discard(); // natural spawns: this audit is about walking, not fighting
			}
			PlayerProfile profile = VoidStateManager.getProfile(p);
			if (!profile.autoPilot) {
				profile.autoPilot = true;
				VoidNetworking.sendSyncState(p, "", true);
				return "halted";
			}
			BlockState ore = level.getBlockState(origin.offset(c.oreX(), 0, c.oreZ()));
			return ore.is(Blocks.DIAMOND_ORE) ? "walking" : "mined";
		});
		if (state.equals("halted")) {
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
					for (int y = 0; y <= 5; y++) set(level, o, x, y, z, Blocks.AIR.defaultBlockState());
				}
			}
			AABB area = new AABB(o.getX() + MIN_X, o.getY() - 3, o.getZ() + MIN_Z, o.getX() + MAX_X + 1, o.getY() + 6, o.getZ() + MAX_Z + 1);
			for (Entity e : level.getEntities((Entity) null, area, e -> e instanceof ItemEntity || e instanceof Enemy)) e.discard();
			c.build().accept(level, o);
			set(level, o, c.oreX(), 0, c.oreZ(), Blocks.DIAMOND_ORE.defaultBlockState());
			p.getInventory().clearContent();
			p.getInventory().setItem(0, new ItemStack(Items.IRON_PICKAXE));
			p.setHealth(p.getMaxHealth());
			p.getFoodData().setFoodLevel(20);
			p.fallDistance = 0.0;
			p.teleportTo(level, o.getX() + 0.5, o.getY(), o.getZ() + 0.5, Set.of(), c.startYaw(), 0.0F, false);
			return c.name() + " built";
		});
	}

	private static void set(ServerLevel level, BlockPos o, int x, int y, int z, BlockState state) {
		level.setBlock(o.offset(x, y, z), state, 2);
	}

	private static void beginMeasure(Minecraft mc) {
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
		double straight = Math.sqrt(c.oreX() * c.oreX() + c.oreZ() * c.oreZ());
		double time = ticks / 20.0;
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
		index++;
		settling = true;
		ticks = 0;
	}

	private static boolean finish(Minecraft mc) {
		onServer(mc, (server, p) -> {
			VoidStateManager.getProfile(p).autoPilot = false;
			VoidNetworking.sendSyncState(p, "", true);
			return "auto pilot off";
		});
		System.out.println(String.format(Locale.ROOT, "VOID-AUDIT move total mined=%d/%d time=%.1fs wobbles=%d",
				mined, COURSES.size(), totalTime, totalWobbles));
		return true;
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
