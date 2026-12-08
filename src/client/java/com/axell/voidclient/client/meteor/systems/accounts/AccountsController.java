/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/gui/screens/accounts/AccountsScreen.java
 * Void: the add / login / remove / Microsoft-login logic of Meteor's AccountsScreen, WAccount and
 * AddMicrosoftAccountScreen without their widgets; the dashboard Accounts page (ModuleListView) draws the UI and
 * reads the status fields. Account list changes happen on the render thread, network work on MeteorExecutor.
 */

package com.axell.voidclient.client.meteor.systems.accounts;

import com.axell.voidclient.client.meteor.VoidCore;
import com.axell.voidclient.client.meteor.systems.accounts.types.MicrosoftAccount;
import com.axell.voidclient.client.meteor.utils.network.MeteorExecutor;

import java.util.concurrent.atomic.AtomicInteger;

import static com.axell.voidclient.client.meteor.VoidCore.mc;

public final class AccountsController {
    /** Last result line shown on the Accounts page. */
    public static volatile String status = "";
    public static volatile boolean statusError;
    /** Device-code link while a Microsoft login waits for the browser, otherwise null. */
    public static volatile String microsoftUrl;
    public static volatile boolean microsoftPending;

    private static final AtomicInteger RUNNING = new AtomicInteger();

    private AccountsController() {
    }

    public static boolean busy() {
        return RUNNING.get() > 0;
    }

    private static void status(String text, boolean error) {
        status = text;
        statusError = error;
    }

    /** Meteor: AccountsScreen#addAccount. Fetches the account info, adds it and logs in. */
    public static void add(Account<?> account) {
        if (Accounts.get().exists(account)) {
            status("That account is already in the list", true);
            return;
        }

        RUNNING.incrementAndGet();
        status("Adding " + account.getType() + " account...", false);

        MeteorExecutor.execute(() -> {
            try {
                if (!account.fetchInfo()) {
                    status("Could not add the " + account.getType() + " account (check the name / token)", true);
                    return;
                }

                boolean loggedIn = account.login();
                mc.execute(() -> {
                    if (!Accounts.get().exists(account)) Accounts.get().add(account);
                    if (loggedIn && account.getType() != AccountType.Cracked) account.getCache().loadHead();
                    Accounts.get().save();
                });

                if (loggedIn) status("Logged in as " + account.getUsername(), false);
                else status("Added " + account.getUsername() + ", but the login failed", true);
            } catch (Throwable t) {
                VoidCore.LOG.error("Could not add {} account", account.getType(), t);
                status("Error: " + t.getClass().getSimpleName(), true);
            } finally {
                RUNNING.decrementAndGet();
            }
        });
    }

    /** Meteor: WAccount login button. */
    public static void login(Account<?> account) {
        if (busy()) return;

        RUNNING.incrementAndGet();
        status("Logging in as " + account.getUsername() + "...", false);

        MeteorExecutor.execute(() -> {
            try {
                if (account.fetchInfo() && account.login()) {
                    status("Logged in as " + account.getUsername(), false);
                    mc.execute(() -> Accounts.get().save());
                } else {
                    status("Login failed for " + account.getUsername(), true);
                }
            } catch (Throwable t) {
                VoidCore.LOG.error("Could not log into {}", account.getUsername(), t);
                status("Error: " + t.getClass().getSimpleName(), true);
            } finally {
                RUNNING.decrementAndGet();
            }
        });
    }

    /** Meteor: WAccount remove button. */
    public static void remove(Account<?> account) {
        Accounts.get().remove(account);
        status("Removed " + account.getUsername(), false);
    }

    /** Meteor: AddMicrosoftAccountScreen. Opens the device-code page in the browser and adds the account afterwards. */
    public static void startMicrosoft() {
        if (microsoftPending) return;

        microsoftPending = true;
        microsoftUrl = null;
        status("Starting the Microsoft login...", false);

        MeteorExecutor.execute(() -> {
            try {
                String url = MicrosoftLogin.getRefreshToken(refreshToken -> {
                    microsoftPending = false;
                    microsoftUrl = null;

                    if (refreshToken != null) add(new MicrosoftAccount(refreshToken));
                    else status("Microsoft login failed", true);
                });

                if (microsoftPending) {
                    microsoftUrl = url;
                    status("Pick the account in your browser (the link opens automatically)", false);
                }
            } catch (RuntimeException e) {
                VoidCore.LOG.error("Could not start the Microsoft login", e);
                microsoftPending = false;
                microsoftUrl = null;
                status("Could not start the Microsoft login", true);
            }
        });
    }

    public static void cancelMicrosoft() {
        MicrosoftLogin.cancelLogin();
        microsoftPending = false;
        microsoftUrl = null;
        status("Microsoft login cancelled", false);
    }
}
