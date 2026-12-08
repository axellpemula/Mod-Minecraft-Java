/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/utils/notebot/decoder/SongDecoder.java
 */

package com.axell.voidclient.client.meteor.utils.notebot.decoder;

import com.axell.voidclient.client.meteor.systems.modules.Modules;
import com.axell.voidclient.client.meteor.systems.modules.misc.Notebot;
import com.axell.voidclient.client.meteor.utils.notebot.song.Song;

import java.io.File;

public abstract class SongDecoder {
    protected Notebot notebot = Modules.get().get(Notebot.class);

    /**
     * Parse file to a {@link Song} object
     *
     * @param file Song file
     * @return A {@link Song} object
     */
    public abstract Song parse(File file) throws Exception;
}
