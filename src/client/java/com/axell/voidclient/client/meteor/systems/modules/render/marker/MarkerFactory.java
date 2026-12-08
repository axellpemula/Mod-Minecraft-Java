/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/systems/modules/render/marker/MarkerFactory.java
 */

package com.axell.voidclient.client.meteor.systems.modules.render.marker;

import com.axell.voidclient.client.meteor.systems.modules.Modules;

import java.util.HashMap;
import java.util.Map;

public class MarkerFactory {
    private interface Factory {
        BaseMarker create();
    }

    private final Map<String, Factory> factories;
    private final String[] names;

    public MarkerFactory() {
        factories = new HashMap<>();
        factories.put(CuboidMarker.type, CuboidMarker::new);
        factories.put(Sphere2dMarker.type, Sphere2dMarker::new);

        names = new String[factories.size()];
        int i = 0;
        for (String key : factories.keySet()) names[i++] = key;
    }

    public String[] getNames() {
        return names;
    }

    public BaseMarker createMarker(String name) {
        if (factories.containsKey(name)) {
            BaseMarker marker = factories.get(name).create();
            marker.settings.registerColorSettings(Modules.get().get(Marker.class));

            return marker;
        }

        return null;
    }
}
