/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/mixin/EntityMixin.java
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.systems.modules.ModuleHooks;
import com.axell.voidclient.client.meteor.systems.modules.render.NoRender;
import com.axell.voidclient.client.meteor.utils.Utils;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// NoRender: invisibility and glowing.
@Mixin(Entity.class)
public abstract class ModuleNoRenderEntityMixin {
	@Inject(method = "isInvisibleTo", at = @At("RETURN"), cancellable = true)
	private void void$noInvisibility(CallbackInfoReturnable<Boolean> cir) {
		if (cir.getReturnValueZ() && Utils.canUpdate() && ModuleHooks.noRender(NoRender::noInvisibility)) cir.setReturnValue(false);
	}

	@Inject(method = "isCurrentlyGlowing", at = @At("HEAD"), cancellable = true)
	private void void$noGlowing(CallbackInfoReturnable<Boolean> cir) {
		if (ModuleHooks.noRender(NoRender::noGlowing)) cir.setReturnValue(false);
	}
}
