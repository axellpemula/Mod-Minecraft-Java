package com.axell.voidclient.mixin;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ServerExplosion;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.axell.voidclient.feature.AdaptationFeature;
import com.axell.voidclient.feature.ReturnByDeathFeature;

/**
 * 1. Captures every block targeted by a server explosion right before destruction runs for Return by Death.
 * 2. Strips explosion blast velocity & client knockback packets for players Adapted to explosions/attacker!
 */
@Mixin(ServerExplosion.class)
public abstract class ExplosionMixin {
	@Shadow
	@Final
	private ServerLevel level;

	@Shadow
	@Final
	private DamageSource damageSource;

	@Shadow
	@Final
	private Map<Player, Vec3> hitPlayers;

	@Unique
	private Map<ServerPlayer, Vec3> void$savedAdaptedVelocities;

	@Inject(method = "interactWithBlocks", at = @At("HEAD"))
	private void void$captureExplodedBlocks(List<BlockPos> positions, CallbackInfo ci) {
		if (positions == null || positions.isEmpty() || this.level == null) {
			return;
		}
		ReturnByDeathFeature.recordExplosionBlocks(this.level, new ArrayList<>(positions));
	}

	@Inject(method = "hurtEntities", at = @At("HEAD"))
	private void void$snapshotExplosionProtectedPlayers(CallbackInfo ci) {
		if (this.level == null) {
			return;
		}
		Map<ServerPlayer, Vec3> saved = null;
		for (ServerPlayer player : this.level.players()) {
			if (AdaptationFeature.shouldSuppressExplosionKnockback(player, this.damageSource)) {
				if (saved == null) {
					saved = new HashMap<>();
				}
				saved.put(player, player.getDeltaMovement());
			}
		}
		this.void$savedAdaptedVelocities = saved;
	}

	@Inject(method = "hurtEntities", at = @At("TAIL"))
	private void void$clearAdaptedExplosionKnockback(CallbackInfo ci) {
		Map<ServerPlayer, Vec3> saved = this.void$savedAdaptedVelocities;
		this.void$savedAdaptedVelocities = null;
		if (saved == null || saved.isEmpty()) {
			return;
		}
		for (Map.Entry<ServerPlayer, Vec3> entry : saved.entrySet()) {
			ServerPlayer player = entry.getKey();
			player.setDeltaMovement(entry.getValue());
			if (this.hitPlayers != null) {
				this.hitPlayers.remove(player);
			}
		}
	}
}
