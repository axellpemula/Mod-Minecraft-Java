/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/systems/accounts/Account.java
 * Void: accessors are AccountMinecraftAccessor / ISkinManager (no access widener); the IO pool comes from ClientCompat.
 */

package com.axell.voidclient.client.meteor.systems.accounts;

import com.mojang.authlib.minecraft.UserApiService;
import com.mojang.authlib.yggdrasil.ServicesKeyType;
import com.mojang.authlib.yggdrasil.YggdrasilAuthenticationService;
import com.axell.voidclient.client.compat.ClientCompat;
import com.axell.voidclient.client.meteor.mixininterface.ISkinManager;
import com.axell.voidclient.client.mixin.AccountMinecraftAccessor;
import com.axell.voidclient.client.meteor.utils.misc.ISerializable;
import com.axell.voidclient.client.meteor.utils.misc.NbtException;
import net.minecraft.client.User;
import net.minecraft.client.gui.screens.social.PlayerSocialManager;
import net.minecraft.client.multiplayer.ProfileKeyPairManager;
import net.minecraft.client.multiplayer.chat.report.ReportEnvironment;
import net.minecraft.client.multiplayer.chat.report.ReportingContext;
import net.minecraft.client.renderer.texture.SkinTextureDownloader;
import net.minecraft.client.resources.SkinManager;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.Services;
import net.minecraft.util.SignatureValidator;

import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;

import static com.axell.voidclient.client.meteor.VoidCore.mc;

public abstract class Account<T extends Account<?>> implements ISerializable<T> {
    protected AccountType type;
    protected String name;

    protected final AccountCache cache;

    protected Account(AccountType type, String name) {
        this.type = type;
        this.name = name;
        this.cache = new AccountCache();
    }

    public abstract boolean fetchInfo();

    public boolean login() {
        YggdrasilAuthenticationService authenticationService = new YggdrasilAuthenticationService(mc.getProxy());
        applyLoginEnvironment(authenticationService);

        return true;
    }

    public String getUsername() {
        if (cache.username.isEmpty()) return name;
        return cache.username;
    }

    public AccountType getType() {
        return type;
    }

    public AccountCache getCache() {
        return cache;
    }

    public static void setSession(User session) {
        AccountMinecraftAccessor mca = (AccountMinecraftAccessor) mc;
        mca.void$setUser(session);

        YggdrasilAuthenticationService yggdrasilAuthenticationService = new YggdrasilAuthenticationService(mc.getProxy());

        UserApiService apiService = yggdrasilAuthenticationService.createUserApiService(session.getAccessToken());
        mca.void$setUserApiService(apiService);
        mca.void$setPlayerSocialManager(new PlayerSocialManager(mc, apiService));
        mca.void$setProfileKeyPairManager(ProfileKeyPairManager.create(apiService, session, mc.gameDirectory.toPath()));
        mca.void$setReportingContext(ReportingContext.create(ReportEnvironment.local(), apiService));
        mca.void$setProfileFuture(CompletableFuture.supplyAsync(() -> mca.void$getServices().sessionService().fetchProfile(mc.getUser().getProfileId(), true), ClientCompat.ioPool()));
    }

    public static void applyLoginEnvironment(YggdrasilAuthenticationService authService) {
        AccountMinecraftAccessor mca = (AccountMinecraftAccessor) mc;
        SignatureValidator.from(authService.getServicesKeySet(), ServicesKeyType.PROFILE_KEY);
        Path skinCachePath = ((ISkinManager) mc.getSkinManager()).void$getSkinCacheRoot();
        mca.void$setServices(Services.create(authService, mc.gameDirectory));
        if (skinCachePath != null) {
            mca.void$setSkinManager(new SkinManager(skinCachePath, mca.void$getServices(), new SkinTextureDownloader(mc.getProxy(), mc.getTextureManager(), mc), mc));
        }
    }

    @Override
    public CompoundTag toTag() {
        CompoundTag tag = new CompoundTag();

        tag.putString("type", type.name());
        tag.putString("name", name);
        tag.put("cache", cache.toTag());

        return tag;
    }

    @SuppressWarnings("unchecked")
    @Override
    public T fromTag(CompoundTag tag) {
        if (tag.getString("name").isEmpty() || tag.getCompound("cache").isEmpty()) throw new NbtException();

        name = tag.getString("name").get();
        cache.fromTag(tag.getCompound("cache").get());

        return (T) this;
    }
}
