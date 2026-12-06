/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/systems/accounts/types/MicrosoftAccount.java
 */

package com.axell.voidclient.client.meteor.systems.accounts.types;

import com.mojang.util.UndashedUuid;
import com.axell.voidclient.client.meteor.systems.accounts.Account;
import com.axell.voidclient.client.meteor.systems.accounts.AccountType;
import com.axell.voidclient.client.meteor.systems.accounts.MicrosoftLogin;
import net.minecraft.client.User;

import java.util.Optional;

public class MicrosoftAccount extends Account<MicrosoftAccount> {
    private String token;

    public MicrosoftAccount(String refreshToken) {
        super(AccountType.Microsoft, refreshToken);
    }

    @Override
    public boolean fetchInfo() {
        token = auth();
        return token != null;
    }

    @Override
    public boolean login() {
        if (token == null) return false;

        super.login();

        setSession(new User(cache.username, UndashedUuid.fromStringLenient(cache.uuid), token, Optional.empty(), Optional.empty()));
        return true;
    }

    private String auth() {
        MicrosoftLogin.LoginData data = MicrosoftLogin.login(name);
        if (data == null || data.newRefreshToken() == null) return null;

        name = data.newRefreshToken();
        cache.username = data.username();
        cache.uuid = data.uuid();

        return data.mcToken();
    }

    @Override
    public boolean equals(Object o) {
        if (!(o instanceof MicrosoftAccount account)) return false;
        return account.name.equals(this.name);
    }
}
