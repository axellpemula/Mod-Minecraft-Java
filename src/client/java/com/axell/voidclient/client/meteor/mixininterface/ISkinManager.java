/*
 * Void Client - Copyright (C) 2026 xVoid Axell. GPL-3.0-or-later.
 */

package com.axell.voidclient.client.meteor.mixininterface;

import java.nio.file.Path;

/**
 * Skin cache folder of a SkinManager (AccountSkinManagerMixin). Meteor reads it through an access widener on
 * SkinManager.TextureCache; Void has no access widener, so the constructor argument is remembered instead.
 */
public interface ISkinManager {
    Path void$getSkinCacheRoot();
}
