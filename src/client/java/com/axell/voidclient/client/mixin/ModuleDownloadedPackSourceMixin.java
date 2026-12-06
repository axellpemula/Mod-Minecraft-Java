/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/mixin/DownloadedPackSourceMixin.java
 * Server Spoof: resets the silent resource pack accept flag.
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.systems.modules.ModuleHooks;
import com.axell.voidclient.client.meteor.systems.modules.misc.ServerSpoof;
import net.minecraft.client.resources.server.DownloadedPackSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(DownloadedPackSource.class)
public abstract class ModuleDownloadedPackSourceMixin {
	@Inject(method = "onReloadSuccess", at = @At("TAIL"))
	private void void$removeInactivePacksTail(CallbackInfo ci) {
		ServerSpoof serverSpoof = ModuleHooks.get(ServerSpoof.class);
		if (serverSpoof != null) serverSpoof.silentAcceptResourcePack = false;
	}
}
