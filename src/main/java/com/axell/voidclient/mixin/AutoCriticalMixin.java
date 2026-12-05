package com.axell.voidclient.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.axell.voidclient.compat.McCompat;
import com.axell.voidclient.state.VoidStateManager;

import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundEvents;

/**
 * Auto Critical (Aim &amp; FOV tab): every melee hit on a living target is a critical hit.
 *
 * <ul>
 *   <li>Charged hits (cooldown &gt; 90%): vanilla's own crit check simply says "yes", so vanilla
 *       applies the ×1.5 damage, the crit sound and the crit particles itself.</li>
 *   <li>Uncharged hits (spam clicks): vanilla never crits those, so the damage is raised ×1.5
 *       here and the same crit sound + particles are sent.</li>
 * </ul>
 * Runs on the server (singleplayer / LAN host) and only for players who turned it on.
 */
@Mixin(PlayerEntity.class)
public abstract class AutoCriticalMixin {
	@Unique
	private boolean void$critOn;
	@Unique
	private float void$critCharge;
	@Unique
	private Entity void$critTarget;

	@Inject(method = "attack(Lnet/minecraft/entity/Entity;)V", at = @At("HEAD"))
	private void void$autoCritBegin(Entity target, CallbackInfo ci) {
		PlayerEntity self = (PlayerEntity) (Object) this;
		void$critOn = self instanceof ServerPlayerEntity sp && target instanceof LivingEntity
				&& VoidStateManager.getProfile(sp).autoCritEnabled;
		void$critCharge = self.getAttackCooldownProgress(0.5F);
		void$critTarget = target;
	}

	@Inject(method = "attack(Lnet/minecraft/entity/Entity;)V", at = @At("RETURN"))
	private void void$autoCritEnd(Entity target, CallbackInfo ci) {
		void$critOn = false;
		void$critTarget = null;
	}

	@Inject(method = "isCriticalHit(Lnet/minecraft/entity/Entity;)Z", at = @At("HEAD"), cancellable = true)
	private void void$autoCritAlways(Entity target, CallbackInfoReturnable<Boolean> cir) {
		if (void$critOn && target instanceof LivingEntity) {
			cir.setReturnValue(true);
		}
	}

	@ModifyArg(
			method = "attack(Lnet/minecraft/entity/Entity;)V",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/entity/Entity;sidedDamage(Lnet/minecraft/entity/damage/DamageSource;F)Z"
			),
			index = 1
	)
	private float void$autoCritWeakHit(float amount) {
		// charged hits already got vanilla's crit through isCriticalHit above
		if (!void$critOn || void$critCharge > 0.9F || void$critTarget == null) return amount;
		PlayerEntity self = (PlayerEntity) (Object) this;
		self.addCritParticles(void$critTarget);
		McCompat.world(self).playSound(null, self.getX(), self.getY(), self.getZ(),
				SoundEvents.ENTITY_PLAYER_ATTACK_CRIT, self.getSoundCategory(), 1.0F, 1.0F);
		return amount * 1.5F;
	}
}
