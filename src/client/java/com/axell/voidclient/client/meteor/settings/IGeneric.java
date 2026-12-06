/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/settings/IGeneric.java
 */

package com.axell.voidclient.client.meteor.settings;

import com.axell.voidclient.client.meteor.utils.misc.ICopyable;
import com.axell.voidclient.client.meteor.utils.misc.ISerializable;

public interface IGeneric<T extends IGeneric<T>> extends ICopyable<T>, ISerializable<T> {
    /** Void: settings bound to this value, drawn inline by the dashboard (Meteor opens a WidgetScreen). */
    Settings createSettings(GenericSetting<T> setting);
}
