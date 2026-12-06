/*
 * Void Client - Copyright (C) 2026 xVoid Axell. GPL-3.0-or-later.
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.mixininterface.ISkinManager;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.resources.SkinManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.nio.file.Path;

/** Remembers the skin cache folder so the account manager can rebuild the SkinManager (Account#applyLoginEnvironment). */
@Mixin(SkinManager.class)
public abstract class AccountSkinManagerMixin implements ISkinManager {
    @Unique
    private Path void$skinCacheRoot;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void void$rememberRoot(CallbackInfo ci, @Local(argsOnly = true) Path root) {
        this.void$skinCacheRoot = root;
    }

    @Override
    public Path void$getSkinCacheRoot() {
        return void$skinCacheRoot;
    }
}
