package com.axell.hardcoretools.mixin;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.axell.hardcoretools.feature.AdaptationFeature;
import com.axell.hardcoretools.feature.ReturnByDeathFeature;

import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.explosion.ExplosionImpl;

/**
 * 1. Captures every block targeted by a server explosion right before destruction runs for Return by Death.
 * 2. Strips explosion blast velocity & client knockback packets for players Adapted to explosions/attacker!
 */
@Mixin(ExplosionImpl.class)
public abstract class ExplosionMixin {
	@Shadow
	@Final
	private ServerWorld world;

	@Shadow
	@Final
	private DamageSource damageSource;

	@Shadow
	@Final
	private Map<PlayerEntity, Vec3d> knockbackByPlayer;

	@Unique
	private Map<ServerPlayerEntity, Vec3d> hardcoreTools$savedAdaptedVelocities;

	@Inject(method = "destroyBlocks", at = @At("HEAD"))
	private void hardcoreTools$captureExplodedBlocks(List<BlockPos> positions, CallbackInfo ci) {
		if (positions == null || positions.isEmpty() || this.world == null) {
			return;
		}
		ReturnByDeathFeature.recordExplosionBlocks(this.world, new ArrayList<>(positions));
	}

	@Inject(method = "damageEntities", at = @At("HEAD"))
	private void hardcoreTools$snapshotExplosionProtectedPlayers(CallbackInfo ci) {
		if (this.world == null) {
			return;
		}
		Map<ServerPlayerEntity, Vec3d> saved = null;
		for (ServerPlayerEntity player : this.world.getPlayers()) {
			if (AdaptationFeature.shouldSuppressExplosionKnockback(player, this.damageSource)) {
				if (saved == null) {
					saved = new HashMap<>();
				}
				saved.put(player, player.getVelocity());
			}
		}
		this.hardcoreTools$savedAdaptedVelocities = saved;
	}

	@Inject(method = "damageEntities", at = @At("TAIL"))
	private void hardcoreTools$clearAdaptedExplosionKnockback(CallbackInfo ci) {
		Map<ServerPlayerEntity, Vec3d> saved = this.hardcoreTools$savedAdaptedVelocities;
		this.hardcoreTools$savedAdaptedVelocities = null;
		if (saved == null || saved.isEmpty()) {
			return;
		}
		for (Map.Entry<ServerPlayerEntity, Vec3d> entry : saved.entrySet()) {
			ServerPlayerEntity player = entry.getKey();
			player.setVelocity(entry.getValue());
			if (this.knockbackByPlayer != null) {
				this.knockbackByPlayer.remove(player);
			}
		}
	}
}
