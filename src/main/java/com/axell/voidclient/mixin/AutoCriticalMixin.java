package com.axell.voidclient.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.axell.voidclient.compat.McCompat;
import com.axell.voidclient.state.VoidStateManager;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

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
@Mixin(Player.class)
public abstract class AutoCriticalMixin {
	@Unique
	private boolean void$critOn;
	@Unique
	private float void$critCharge;
	@Unique
	private Entity void$critTarget;

	@Inject(method = "attack(Lnet/minecraft/world/entity/Entity;)V", at = @At("HEAD"))
	private void void$autoCritBegin(Entity target, CallbackInfo ci) {
		Player self = (Player) (Object) this;
		void$critOn = self instanceof ServerPlayer sp && target instanceof LivingEntity
				&& VoidStateManager.getProfile(sp).autoCritEnabled;
		void$critCharge = self.getAttackStrengthScale(0.5F);
		void$critTarget = target;
	}

	@Inject(method = "attack(Lnet/minecraft/world/entity/Entity;)V", at = @At("RETURN"))
	private void void$autoCritEnd(Entity target, CallbackInfo ci) {
		void$critOn = false;
		void$critTarget = null;
	}

	//? if >=1.21.11 {
	@Inject(method = "canCriticalAttack(Lnet/minecraft/world/entity/Entity;)Z", at = @At("HEAD"), cancellable = true)
	private void void$autoCritAlways(Entity target, CallbackInfoReturnable<Boolean> cir) {
		if (void$critOn && target instanceof LivingEntity) {
			cir.setReturnValue(true);
		}
	}
	//?} else {
	/*// 1.21.10 has no canCriticalAttack: the crit check is the third boolean local of attack() ("bl3", after the
	// charged and sprint-knockback flags), which also requires a charged hit
	@ModifyVariable(method = "attack(Lnet/minecraft/world/entity/Entity;)V", at = @At("STORE"), ordinal = 2)
	private boolean void$autoCritAlways(boolean crit) {
		return crit || (void$critOn && void$critCharge > 0.9F && void$critTarget instanceof LivingEntity);
	}
	*///?}

	@ModifyArg(
			method = "attack(Lnet/minecraft/world/entity/Entity;)V",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/world/entity/Entity;hurtOrSimulate(Lnet/minecraft/world/damagesource/DamageSource;F)Z"
			),
			index = 1
	)
	private float void$autoCritWeakHit(float amount) {
		// charged hits already got vanilla's crit through isCriticalHit above
		if (!void$critOn || void$critCharge > 0.9F || void$critTarget == null) return amount;
		Player self = (Player) (Object) this;
		self.crit(void$critTarget);
		McCompat.world(self).playSound(null, self.getX(), self.getY(), self.getZ(),
				SoundEvents.PLAYER_ATTACK_CRIT, self.getSoundSource(), 1.0F, 1.0F);
		return amount * 1.5F;
	}
}
