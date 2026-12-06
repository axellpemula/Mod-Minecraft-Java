/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/utils/misc/text/MeteorClickEvent.java
 */

package com.axell.voidclient.client.meteor.utils.misc.text;

import net.minecraft.network.chat.ClickEvent;

/**
 * This class does nothing except ensure that {@link ClickEvent}'s containing Meteor Client commands can only be executed if they come from the client.
 *
 * Meteor handles these in ScreenMixin#onDefaultHandleClickEvent; Void handles RunnableClickEvent in ModuleMiscScreenMixin.
 */
public class MeteorClickEvent implements ClickEvent {
    public final String value;

    public MeteorClickEvent(String value) {
        this.value = value;
    }

    @Override
    public Action action() {
        return Action.RUN_COMMAND;
    }
}
