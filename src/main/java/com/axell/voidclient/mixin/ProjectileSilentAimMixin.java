package com.axell.voidclient.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.axell.voidclient.compat.McCompat;
import com.axell.voidclient.feature.CombatAimFeature;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;

@Mixin(Projectile.class)
public abstract class ProjectileSilentAimMixin {
	@Inject(method = "shoot(DDDFF)V", at = @At("TAIL"))
	private void void$steerSilentAimProjectile(double x, double y, double z, float power, float uncertainty, CallbackInfo ci) {
		Projectile self = (Projectile) (Object) this;
		if (McCompat.isClient(McCompat.world(self))) {
			return;
		}
		if (!(self.getOwner() instanceof ServerPlayer shooter)) {
			return;
		}
		Vec3 steered = CombatAimFeature.computeSilentProjectileVelocity(shooter, self, power);
		if (steered != null) {
			self.setDeltaMovement(steered);
			double horiz = steered.horizontalDistance();
			self.setYRot((float) (Mth.atan2(steered.x, steered.z) * (180.0 / Math.PI)));
			self.setXRot((float) (Mth.atan2(steered.y, horiz) * (180.0 / Math.PI)));
			self.yRotO = self.getYRot();
			self.xRotO = self.getXRot();
			McCompat.markNeedsSync(self);
		}
	}
}
