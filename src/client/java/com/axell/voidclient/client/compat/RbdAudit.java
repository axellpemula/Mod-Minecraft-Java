/*
 * Void Client - Copyright (C) 2026 xVoid Axell. GPL-3.0-or-later.
 */

package com.axell.voidclient.client.compat;

import com.axell.voidclient.compat.McCompat;
import com.axell.voidclient.feature.ReturnByDeathFeature;
import com.axell.voidclient.state.PlayerProfile;
import com.axell.voidclient.state.VoidStateManager;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Return by Death item audit (part of WorldAudit, in the CI world). After the checkpoint the player moves items into
 * a chest and the ender chest, picks an item up from the ground and drops another one, then Return by Death is
 * triggered twice in a row. Every item type must exist exactly as often as before (inventory + ender chest + chest +
 * item entities on the ground): more is a dupe, fewer is a loss.
 */
final class RbdAudit {
	interface Queue {
		void add(String label, Runnable action, int waitTicks);
	}

	private static final Map<Item, Integer> EXPECTED = new LinkedHashMap<>();
	private static BlockPos chestPos;
	private static ItemEntity groundIron;

	private RbdAudit() {
	}

	static void queue(Minecraft mc, Queue q) {
		EXPECTED.put(Items.DIAMOND, 10);
		EXPECTED.put(Items.EMERALD, 5);
		EXPECTED.put(Items.GOLD_INGOT, 4);
		EXPECTED.put(Items.IRON_INGOT, 3);
		EXPECTED.put(Items.REDSTONE, 6);

		q.add("setup", () -> onServer(mc, (server, p) -> {
			PlayerProfile profile = VoidStateManager.getProfile(p);
			profile.returnByDeath = true;
			profile.returnByDeathSeconds = 3; // below the dashboard minimum: keeps the CI run short
			profile.returnByDeathCooldown = 0;
			profile.returnByDeathReadyTick = 0L;
			ReturnByDeathFeature.captureImmediateBaseline(p);

			ServerLevel level = McCompat.world(p);
			Inventory inv = p.getInventory();
			inv.clearContent();
			p.getEnderChestInventory().clearContent();
			inv.setItem(0, new ItemStack(Items.DIAMOND, 10));
			inv.setItem(1, new ItemStack(Items.EMERALD, 5));
			inv.setItem(2, new ItemStack(Items.REDSTONE, 6));
			chestPos = p.blockPosition().offset(2, 0, 0);
			level.setBlockAndUpdate(chestPos, Blocks.CHEST.defaultBlockState());
			if (level.getBlockEntity(chestPos) instanceof ChestBlockEntity chest) chest.setItem(0, new ItemStack(Items.GOLD_INGOT, 4));
			groundIron = new ItemEntity(level, p.getX() - 5, p.getY(), p.getZ(), new ItemStack(Items.IRON_INGOT, 3));
			groundIron.setNeverPickUp(); // only the scripted pickup below (no walking into it before the checkpoint)
			level.addFreshEntity(groundIron);
			return report("setup", server, p);
		}), 100);

		q.add("after checkpoint: chest, ender chest, pickup, drop", () -> onServer(mc, (server, p) -> {
			ServerLevel level = McCompat.world(p);
			Inventory inv = p.getInventory();
			if (level.getBlockEntity(chestPos) instanceof ChestBlockEntity chest) {
				p.openMenu(chest);
				chest.setItem(1, inv.getItem(0).copy());
				inv.setItem(0, ItemStack.EMPTY);
				p.closeContainer();
			}
			p.getEnderChestInventory().setItem(0, inv.getItem(1).copy());
			inv.setItem(1, ItemStack.EMPTY);
			if (groundIron.isAlive()) {
				groundIron.setNoPickUpDelay();
				groundIron.playerTouch(p);
			} else {
				WorldAudit.fail("rbd ground item gone before the pickup");
			}
			ItemStack dropped = inv.removeItem(2, 6);
			level.addFreshEntity(new ItemEntity(level, p.getX() + 30, p.getY() + 1, p.getZ(), dropped));
			return report("moved", server, p);
		}), 5);

		for (int round = 1; round <= 2; round++) {
			String r = "round " + round;
			q.add(r + " trigger", () -> onServer(mc, (server, p) -> {
				boolean started = ReturnByDeathFeature.tryTriggerReturnByDeath(p, p.damageSources().generic());
				if (!started) WorldAudit.fail("rbd " + r + " did not start");
				return "started=" + started;
			}), ReturnByDeathFeature.TOTAL_SEQUENCE_TICKS + 40);
			q.add(r + " check", () -> onServer(mc, (server, p) -> {
				if (ReturnByDeathFeature.isRewinding(p.getUUID())) WorldAudit.fail("rbd " + r + " still rewinding");
				Map<Item, Integer> counts = count(p);
				for (Map.Entry<Item, Integer> e : EXPECTED.entrySet()) {
					int got = counts.getOrDefault(e.getKey(), 0);
					if (got != e.getValue()) {
						WorldAudit.fail("rbd " + r + " " + e.getKey() + " count " + got + " (expected " + e.getValue() + ", "
								+ (got > e.getValue() ? "dupe" : "loss") + ")");
					}
				}
				return report(r, server, p);
			}), 60);
		}
		q.add("disable", () -> onServer(mc, (server, p) -> {
			VoidStateManager.getProfile(p).returnByDeath = false;
			return "off";
		}), 1);
	}

	private interface ServerAction {
		String run(MinecraftServer server, ServerPlayer player);
	}

	private static void onServer(Minecraft mc, ServerAction action) {
		MinecraftServer server = mc.getSingleplayerServer();
		if (server == null || mc.player == null) {
			WorldAudit.fail("rbd no integrated server");
			return;
		}
		Supplier<String> task = () -> {
			ServerPlayer p = server.getPlayerList().getPlayer(mc.player.getUUID());
			return p == null ? "no server player" : action.run(server, p);
		};
		System.out.println("VOID-AUDIT rbd " + server.submit(task).join());
	}

	private static String report(String what, MinecraftServer server, ServerPlayer p) {
		return what + " " + count(p);
	}

	/** Every tracked item: player inventory + ender chest + the chest + item entities around (no ghost drops). */
	private static Map<Item, Integer> count(ServerPlayer p) {
		Map<Item, Integer> counts = new LinkedHashMap<>();
		add(counts, p.getInventory());
		add(counts, p.getEnderChestInventory());
		ServerLevel level = McCompat.world(p);
		if (chestPos != null && level.getBlockEntity(chestPos) instanceof Container chest) add(counts, chest);
		for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(96.0D))) {
			if (item.getTags().contains(ReturnByDeathFeature.GHOST_DROP_TAG)) continue;
			ItemStack s = item.getItem();
			if (EXPECTED.containsKey(s.getItem())) counts.merge(s.getItem(), s.getCount(), Integer::sum);
		}
		return counts;
	}

	private static void add(Map<Item, Integer> counts, Container c) {
		for (int i = 0; i < c.getContainerSize(); i++) {
			ItemStack s = c.getItem(i);
			if (!s.isEmpty() && EXPECTED.containsKey(s.getItem())) counts.merge(s.getItem(), s.getCount(), Integer::sum);
		}
	}
}
