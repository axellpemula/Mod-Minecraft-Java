/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/mixin/BrewingStandScreenMixin.java
 * AutoBrewer / AutoSmelter (Meteor: BrewingStandScreenMixin + AbstractFurnaceScreenMixin containerTick overrides).
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.systems.modules.world.WorldHooks;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractContainerScreen.class)
public abstract class ModuleWorldContainerScreenMixin {
	@Inject(method = "tick", at = @At("TAIL"))
	private void void$onContainerTick(CallbackInfo ci) {
		WorldHooks.containerTick((AbstractContainerScreen<?>) (Object) this);
	}

	@Inject(method = "onClose", at = @At("HEAD"))
	private void void$onContainerClose(CallbackInfo ci) {
		WorldHooks.containerClose((AbstractContainerScreen<?>) (Object) this);
	}
}
