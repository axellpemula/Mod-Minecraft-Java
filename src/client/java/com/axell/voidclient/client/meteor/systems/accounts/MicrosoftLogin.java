/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/systems/accounts/MicrosoftLogin.java
 * Void: the browser is opened through ClientCompat (Util moved in 1.21.11).
 */

package com.axell.voidclient.client.meteor.systems.accounts;

import com.axell.voidclient.client.meteor.VoidCore;
import com.axell.voidclient.client.meteor.utils.network.MeteorExecutor;
import com.axell.voidclient.client.compat.ClientCompat;
import net.raphimc.minecraftauth.MinecraftAuth;
import net.raphimc.minecraftauth.java.JavaAuthManager;
import net.raphimc.minecraftauth.java.model.MinecraftProfile;
import net.raphimc.minecraftauth.java.model.MinecraftToken;
import net.raphimc.minecraftauth.msa.data.MsaConstants;
import net.raphimc.minecraftauth.msa.model.MsaApplicationConfig;
import net.raphimc.minecraftauth.msa.model.MsaDeviceCode;
import net.raphimc.minecraftauth.msa.model.MsaToken;
import net.raphimc.minecraftauth.msa.service.impl.DeviceCodeMsaAuthService;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

public class MicrosoftLogin {
    private static final MsaApplicationConfig APPLICATION_CONFIG = new MsaApplicationConfig(
        MsaConstants.JAVA_TITLE_ID,
        MsaConstants.SCOPE_TITLE_AUTH
    );

    private static final AtomicReference<Future<?>> loginTask = new AtomicReference<>();
    private static final AtomicBoolean cancelled = new AtomicBoolean();

    private MicrosoftLogin() {
    }

    public record LoginData(String mcToken, String newRefreshToken, String uuid, String username) {
    }

    public static String getRefreshToken(Consumer<String> callback) {
        cancelLogin();
        cancelled.set(false);

        CompletableFuture<String> urlFuture = new CompletableFuture<>();

        loginTask.set(MeteorExecutor.executor.submit(() -> {
            try {
                JavaAuthManager authManager = JavaAuthManager.create(MinecraftAuth.createHttpClient())
                    .msaApplicationConfig(APPLICATION_CONFIG)
                    .login(DeviceCodeMsaAuthService::new, (Consumer<MsaDeviceCode>) deviceCode -> {
                        String urlString = deviceCode.getDirectVerificationUri();
                        urlFuture.complete(urlString);
                        ClientCompat.openUri(urlString);
                    });

                MsaToken msaToken = authManager.getMsaToken().getUpToDate();

                if (!cancelled.get()) {
                    callback.accept(msaToken.getRefreshToken());
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                if (!urlFuture.isDone()) urlFuture.completeExceptionally(e);
                if (cancelled.get()) return;
                VoidCore.LOG.error("Error logging into Microsoft account", e);
                callback.accept(null);
            } catch (Exception e) {
                if (!urlFuture.isDone()) urlFuture.completeExceptionally(e);
                if (cancelled.get()) return;
                VoidCore.LOG.error("Error logging into Microsoft account", e);
                callback.accept(null);
            }
        }));

        try {
            return urlFuture.get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException("Interrupted while starting Microsoft login", e);
        } catch (ExecutionException e) {
            throw new RuntimeException("Failed to start Microsoft login", e.getCause());
        }
    }

    public static LoginData login(String refreshToken) {
        try {
            JavaAuthManager authManager = JavaAuthManager.create(MinecraftAuth.createHttpClient())
                .msaApplicationConfig(APPLICATION_CONFIG)
                .login(refreshToken);

            MsaToken msaToken = authManager.getMsaToken().getUpToDate();
            MinecraftToken minecraftToken = authManager.getMinecraftToken().getUpToDate();
            MinecraftProfile profile = authManager.getMinecraftProfile().getUpToDate();

            return new LoginData(
                minecraftToken.getToken(),
                msaToken.getRefreshToken(),
                profile.getId().toString(),
                profile.getName()
            );
        } catch (Exception e) {
            VoidCore.LOG.error("Error logging into Microsoft account", e);
            return null;
        }
    }

    public static void cancelLogin() {
        cancelled.set(true);

        Future<?> task = loginTask.getAndSet(null);

        if (task != null) {
            task.cancel(true);
        }
    }
}
