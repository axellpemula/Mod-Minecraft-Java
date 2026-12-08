/*
 * Void Client - Copyright (C) 2026 xVoid Axell. GPL-3.0-or-later.
 */

package com.axell.voidclient.client.compat;

import com.axell.voidclient.client.autopilot.Hands;
import com.axell.voidclient.compat.McCompat;
import com.axell.voidclient.network.VoidNetworking;
import com.axell.voidclient.state.PlayerProfile;
import com.axell.voidclient.state.VoidStateManager;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/**
 * Auto Pilot combat audit (part of WorldAudit, in the CI world). Auto Pilot is switched on and fights scripted mob
 * encounters: a single melee mob, a crowd, an archer and a creeper. The player cannot die (a lethal hit is counted as
 * a knockout and healed), so every scenario runs to the end. Per scenario it prints the time to kill, the damage taken
 * and the swing accuracy (left clicks at mobs vs. hits that landed), the numbers used to compare combat AI versions.
 */
final class CombatAudit {
	private static final int SCENARIO_TICKS = 20 * 45;
	private static final int SETTLE_TICKS = 20;

	private record Spawn(EntityType<? extends Mob> type, double dx, double dz, boolean bow) {
	}

	private record Scenario(String name, List<Spawn> spawns) {
	}

	private static final List<Scenario> SCENARIOS = List.of(
			new Scenario("melee", List.of(new Spawn(EntityType.HUSK, 7, 0, false))),
			new Scenario("crowd", List.of(new Spawn(EntityType.HUSK, 7, 0, false), new Spawn(EntityType.HUSK, -5, 5, false),
					new Spawn(EntityType.HUSK, 0, -7, false))),
			new Scenario("archer", List.of(new Spawn(EntityType.SKELETON, 11, 3, true))),
			new Scenario("creeper", List.of(new Spawn(EntityType.CREEPER, 0, 7, false))));

	// written on the server thread, read through server.submit
	private static boolean registered;
	private static volatile boolean active;
	private static UUID playerId;
	private static float damageTaken;
	private static int hitsTaken;
	private static int blocked;
	private static int knockouts;
	private static int hitsLanded;
	private static int kills;
	private static int strays;

	private static int index;
	private static int ticks;
	private static boolean settling;
	private static int tapsAtStart;
	private static int halts;
	private static final List<UUID> mobs = new java.util.concurrent.CopyOnWriteArrayList<>();
	private static double totalDamage;
	private static int totalKnockouts;
	private static int totalTaps;
	private static int totalHits;

	private CombatAudit() {
	}

	static BooleanSupplier start(Minecraft mc) {
		if (!registered) {
			registered = true;
			ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, base, taken, wasBlocked) -> {
				if (!active || playerId == null) return;
				if (entity.getUUID().equals(playerId)) {
					damageTaken += taken;
					if (taken > 0.0F) hitsTaken++;
					if (wasBlocked) blocked++;
				} else if (source.getEntity() instanceof Player p && p.getUUID().equals(playerId) && taken > 0.0F) {
					hitsLanded++;
				}
			});
			ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
				if (active && mobs.contains(entity.getUUID())) kills++;
			});
			ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) -> {
				if (!active || playerId == null || !entity.getUUID().equals(playerId)) return true;
				knockouts++;
				entity.setHealth(entity.getMaxHealth());
				return false;
			});
		}
		String math = com.axell.voidclient.client.autopilot.AutoPilotController.combatMathSelfTest();
		if (math != null) WorldAudit.fail("combat math self test: " + math);
		else System.out.println("VOID-AUDIT combat math self test ok");
		index = 0;
		settling = true;
		ticks = 0;
		onServer(mc, (server, p) -> {
			server.setDifficulty(Difficulty.NORMAL, true);
			PlayerProfile profile = VoidStateManager.getProfile(p);
			profile.apFight = true;
			profile.apEat = false;
			profile.apTorch = false;
			profile.apTrash = false;
			profile.apCraft = false;
			profile.apBackpack = false;
			profile.aimSilentEnabled = true; // the user plays with Aim Silent on — audit that config
			profile.autoPilot = true;
			VoidNetworking.sendSyncState(p, "", true);
			playerId = p.getUUID();
			return "auto pilot on";
		});
		return () -> tick(mc);
	}

	/** One client tick; true when every scenario is done. */
	private static boolean tick(Minecraft mc) {
		if (index >= SCENARIOS.size()) return finish(mc);
		Scenario sc = SCENARIOS.get(index);
		ticks++;
		if (settling) {
			// a popup left over from the earlier audit steps (e.g. System Awakening, opened while the bot was
			// still off) would pause Auto Pilot for the whole scenario: close it before the fight starts
			if (mc.screen != null) {
				System.out.println("VOID-AUDIT combat closing leftover screen " + mc.screen.getClass().getSimpleName());
				mc.setScreen(null);
			}
			if (ticks < SETTLE_TICKS) return false;
			settling = false;
			ticks = 0;
			begin(mc, sc);
			return false;
		}
		if (ticks % 20 == 0) ScreenTour.progress("combat " + sc.name() + " " + ticks / 20 + "s");
		if (ticks % 40 == 0) {
			String where = serverCall(mc, (server, p) -> {
				StringBuilder b = new StringBuilder();
				ServerLevel level = McCompat.world(p);
				for (UUID id : mobs) {
					if (!(level.getEntity(id) instanceof Mob m) || !m.isAlive()) continue;
					b.append(String.format(java.util.Locale.ROOT, " %.1f%s", p.distanceTo(m), m.getTarget() == p ? "*" : ""));
				}
				return b.toString();
			});
			System.out.println("VOID-AUDIT combat " + sc.name() + " t=" + ticks / 20 + "s hp=" + (mc.player == null ? "?" : mc.player.getHealth())
					+ " status: " + com.axell.voidclient.client.autopilot.AutoPilotController.statusText()
					+ " mobs(dist,*=targets us):" + where + " strays=" + strays
					+ (mc.screen == null ? "" : " screen=" + mc.screen.getClass().getSimpleName()));
		}
		String state = serverCall(mc, (server, p) -> {
			PlayerProfile profile = VoidStateManager.getProfile(p);
			if (!profile.autoPilot) { // stopped itself (e.g. "no reachable ores"): count it and switch it back on
				profile.autoPilot = true;
				VoidNetworking.sendSyncState(p, "", true);
				return "halted";
			}
			int alive = 0;
			ServerLevel level = McCompat.world(p);
			// natural spawns (superflat = slimes everywhere) would turn the scenario into a different fight
			for (Entity e : level.getEntities(p, p.getBoundingBox().inflate(64.0D),
					e -> e instanceof net.minecraft.world.entity.monster.Enemy && !mobs.contains(e.getUUID()))) {
				e.discard();
				strays++;
			}
			for (UUID id : mobs) {
				Entity e = level.getEntity(id);
				if (e != null && e.isAlive()) alive++;
			}
			return alive == 0 ? "killed" : "alive";
		});
		if (state.equals("halted")) {
			halts++;
			System.out.println("VOID-AUDIT combat " + sc.name() + " auto pilot stopped itself, status: " + com.axell.voidclient.client.autopilot.AutoPilotController.statusText());
		} else if (state.equals("killed")) {
			int k = serverCall(mc, (server, p) -> String.valueOf(kills)).equals(String.valueOf(mobs.size())) ? 1 : 0;
			end(mc, sc, k == 1 ? "KILLED" : "EXPLODED");
		} else if (ticks >= SCENARIO_TICKS) {
			end(mc, sc, "TIMEOUT");
		}
		return false;
	}

	private static void begin(Minecraft mc, Scenario sc) {
		tapsAtStart = Hands.attackTaps();
		halts = 0;
		onServer(mc, (server, p) -> {
			ServerLevel level = McCompat.world(p);
			clearMobs(level, p);
			p.getInventory().clearContent();
			p.getInventory().setItem(0, new ItemStack(Items.IRON_SWORD));
			p.setHealth(p.getMaxHealth());
			p.getFoodData().setFoodLevel(20);
			p.removeAllEffects();
			mobs.clear();
			for (Spawn s : sc.spawns()) {
				Mob mob = s.type().create(level, EntitySpawnReason.COMMAND);
				if (mob == null) continue;
				mob.setPos(p.getX() + s.dx(), p.getY(), p.getZ() + s.dz());
				mob.setPersistenceRequired();
				// no burning in daylight, so the fight decides the result
				mob.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
				if (s.bow()) mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
				level.addFreshEntity(mob);
				mobs.add(mob.getUUID());
			}
			damageTaken = 0.0F;
			hitsTaken = 0;
			blocked = 0;
			knockouts = 0;
			hitsLanded = 0;
			kills = 0;
			active = true;
			return "combat " + sc.name() + " spawned " + mobs.size();
		});
	}

	private static void end(Minecraft mc, Scenario sc, String result) {
		int taps = Hands.attackTaps() - tapsAtStart;
		String line = serverCall(mc, (server, p) -> {
			active = false;
			clearMobs(McCompat.world(p), p);
			int acc = taps == 0 ? 0 : Math.round(100.0F * Math.min(hitsLanded, taps) / taps);
			totalDamage += damageTaken;
			totalKnockouts += knockouts;
			totalHits += hitsLanded;
			return String.format(java.util.Locale.ROOT,
					"%s result=%s time=%.1fs damageTaken=%.1f hitsTaken=%d blocked=%d knockouts=%d swings=%d hits=%d accuracy=%d%% halts=%d",
					sc.name(), result, ticks / 20.0, damageTaken, hitsTaken, blocked, knockouts, taps, hitsLanded, acc, halts);
		});
		totalTaps += taps;
		System.out.println("VOID-AUDIT combat " + line);
		index++;
		settling = true;
		ticks = 0;
	}

	private static boolean finish(Minecraft mc) {
		onServer(mc, (server, p) -> {
			VoidStateManager.getProfile(p).autoPilot = false;
			VoidNetworking.sendSyncState(p, "", true);
			p.setHealth(p.getMaxHealth());
			return "auto pilot off";
		});
		int acc = totalTaps == 0 ? 0 : Math.round(100.0F * Math.min(totalHits, totalTaps) / totalTaps);
		System.out.println(String.format(java.util.Locale.ROOT,
				"VOID-AUDIT combat total damageTaken=%.1f knockouts=%d swings=%d hits=%d accuracy=%d%%",
				totalDamage, totalKnockouts, totalTaps, totalHits, acc));
		return true;
	}

	private static void clearMobs(ServerLevel level, ServerPlayer p) {
		AABB box = p.getBoundingBox().inflate(48.0D);
		for (Entity e : level.getEntities(p, box, e -> e instanceof Mob || e instanceof net.minecraft.world.entity.projectile.Projectile)) {
			e.discard();
		}
	}

	private interface ServerAction {
		String run(MinecraftServer server, ServerPlayer player);
	}

	private static void onServer(Minecraft mc, ServerAction action) {
		System.out.println("VOID-AUDIT combat " + serverCall(mc, action));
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
