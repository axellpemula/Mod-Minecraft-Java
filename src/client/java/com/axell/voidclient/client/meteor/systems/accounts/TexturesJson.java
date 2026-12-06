/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/systems/accounts/TexturesJson.java
 */

package com.axell.voidclient.client.meteor.systems.accounts;

public class TexturesJson {
    public Textures textures;

    public static class Textures {
        public Texture SKIN;
    }

    public static class Texture {
        public String url;
    }
}
