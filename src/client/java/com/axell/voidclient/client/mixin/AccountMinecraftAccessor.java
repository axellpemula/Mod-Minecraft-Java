/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/mixin/MinecraftAccessor.java
 * Void: only the session fields the account manager swaps (Account#setSession / #applyLoginEnvironment).
 */

package com.axell.voidclient.client.mixin;

import com.mojang.authlib.minecraft.UserApiService;
import com.mojang.authlib.yggdrasil.ProfileResult;
import net.minecraft.client.Minecraft;
import net.minecraft.client.User;
import net.minecraft.client.gui.screens.social.PlayerSocialManager;
import net.minecraft.client.multiplayer.ProfileKeyPairManager;
import net.minecraft.client.multiplayer.chat.report.ReportingContext;
import net.minecraft.client.resources.SkinManager;
import net.minecraft.server.Services;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.concurrent.CompletableFuture;

@Mixin(Minecraft.class)
public interface AccountMinecraftAccessor {
    @Mutable
    @Accessor("user")
    void void$setUser(User session);

    @Mutable
    @Accessor("profileKeyPairManager")
    void void$setProfileKeyPairManager(ProfileKeyPairManager keys);

    @Mutable
    @Accessor("userApiService")
    void void$setUserApiService(UserApiService apiService);

    @Mutable
    @Accessor("skinManager")
    void void$setSkinManager(SkinManager skinManager);

    @Mutable
    @Accessor("playerSocialManager")
    void void$setPlayerSocialManager(PlayerSocialManager socialManager);

    @Mutable
    @Accessor("reportingContext")
    void void$setReportingContext(ReportingContext reportingContext);

    @Mutable
    @Accessor("profileFuture")
    void void$setProfileFuture(CompletableFuture<ProfileResult> future);

    @Mutable
    @Accessor("services")
    void void$setServices(Services services);

    @Accessor("services")
    Services void$getServices();
}
