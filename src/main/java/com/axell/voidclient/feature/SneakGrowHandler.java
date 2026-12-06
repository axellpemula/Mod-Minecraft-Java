package com.axell.voidclient.feature;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import com.axell.voidclient.compat.McCompat;
import com.axell.voidclient.state.PlayerProfile;
import com.axell.voidclient.state.VoidStateManager;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.CactusBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.SugarCaneBlock;
import net.minecraft.world.level.block.state.BlockState;

public final class SneakGrowHandler {
	private static final Map<UUID, Boolean> WAS_SNEAKING = new HashMap<>();

	private SneakGrowHandler() {
	}

	public static void register() {
		ServerTickEvents.END_SERVER_TICK.register(SneakGrowHandler::onServerTick);
	}

	private static void onServerTick(MinecraftServer server) {
		int tick = server.getTickCount();
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			if (!player.isAlive() || player.isSpectator()) continue;
			PlayerProfile profile = VoidStateManager.getProfile(player);
			if (!profile.sneakGrow) {
				WAS_SNEAKING.remove(player.getUUID());
				continue;
			}

			boolean sneaking = player.isShiftKeyDown();
			boolean prev = WAS_SNEAKING.getOrDefault(player.getUUID(), false);
			WAS_SNEAKING.put(player.getUUID(), sneaking);

			if (!sneaking) {
				continue;
			}

			int interval = Math.max(1, 21 - profile.sneakGrowSpeed);
			boolean justTapped = !prev;
			if (!justTapped && (tick % interval != 0)) {
				continue;
			}

			pulseSneakGrow(McCompat.world(player), player, profile);
		}
	}

	private static void pulseSneakGrow(ServerLevel world, ServerPlayer player, PlayerProfile profile) {
		BlockPos origin = player.blockPosition();
		int r = profile.sneakGrowRadius;
		int grownCount = 0;

		for (int dx = -r; dx <= r; dx++) {
			for (int dy = -2; dy <= 2; dy++) {
				for (int dz = -r; dz <= r; dz++) {
					if (grownCount >= 32) return;
					BlockPos pos = origin.offset(dx, dy, dz);
					BlockState state = world.getBlockState(pos);
					if (state.isAir()) continue;
					// Skip grass block turf spam so only real crops, saplings, bushes, canes & modded plants grow
					if (state.is(Blocks.GRASS_BLOCK) || state.is(Blocks.NETHERRACK) || state.is(Blocks.MOSS_BLOCK)) {
						continue;
					}

					if (growBlockAt(world, pos, state, profile.sneakGrowInstant)) {
						grownCount++;
						if (profile.sneakGrowParticles) {
							world.sendParticles(
									ParticleTypes.HAPPY_VILLAGER,
									pos.getX() + 0.5,
									pos.getY() + 0.5,
									pos.getZ() + 0.5,
									4,
									0.25,
									0.25,
									0.25,
									0.02
							);
						}
					}
				}
			}
		}
	}

	private static boolean growBlockAt(ServerLevel world, BlockPos pos, BlockState state, boolean instant) {
		Block block = state.getBlock();

		// 1. Standard Vanilla + Modded Fertilizable crops, saplings, fungi, berries, bamboo, cocoa, etc.
		if (block instanceof BonemealableBlock fertilizable) {
			if (!fertilizable.isValidBonemealTarget(world, pos, state)) {
				return false;
			}
			int passes = instant ? 6 : 1;
			boolean changed = false;
			for (int i = 0; i < passes; i++) {
				BlockState cur = world.getBlockState(pos);
				if (!(cur.getBlock() instanceof BonemealableBlock fert) || !fert.isValidBonemealTarget(world, pos, cur)) {
					break;
				}
				fert.performBonemeal(world, world.getRandom(), pos, cur);
				changed = true;
			}
			return changed;
		}

		// 2. Nether Wart
		if (block instanceof NetherWartBlock) {
			int age = state.getValue(NetherWartBlock.AGE);
			if (age < NetherWartBlock.MAX_AGE) {
				int next = instant ? NetherWartBlock.MAX_AGE : age + 1;
				world.setBlock(pos, state.setValue(NetherWartBlock.AGE, next), Block.UPDATE_CLIENTS);
				return true;
			}
			return false;
		}

		// 3. Sugar Cane & Cactus vertical column growth (up to 3 blocks high)
		if (block instanceof SugarCaneBlock || block instanceof CactusBlock) {
			BlockPos base = pos;
			while (world.getBlockState(base.below()).is(block)) {
				base = base.below();
			}
			int height = 1;
			BlockPos top = base;
			while (world.getBlockState(top.above()).is(block)) {
				top = top.above();
				height++;
			}
			if (height >= 3 || !world.getBlockState(top.above()).isAir()) {
				return false;
			}
			if (instant) {
				while (height < 3 && world.getBlockState(top.above()).isAir()) {
					top = top.above();
					world.setBlock(top, block.defaultBlockState(), Block.UPDATE_ALL);
					height++;
				}
			} else {
				world.setBlock(top.above(), block.defaultBlockState(), Block.UPDATE_ALL);
			}
			return true;
		}

		return false;
	}
}
