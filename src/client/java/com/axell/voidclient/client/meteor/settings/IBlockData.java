/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/settings/IBlockData.java
 */

package com.axell.voidclient.client.meteor.settings;

import com.axell.voidclient.client.meteor.utils.misc.IChangeable;
import com.axell.voidclient.client.meteor.utils.misc.ICopyable;
import com.axell.voidclient.client.meteor.utils.misc.ISerializable;
import net.minecraft.world.level.block.Block;

public interface IBlockData<T extends ICopyable<T> & ISerializable<T> & IChangeable & IBlockData<T>> {
    /** Void: settings bound to this block's value, drawn inline by the dashboard (Meteor opens a WidgetScreen). */
    Settings createSettings(Block block, BlockDataSetting<T> setting);
}
