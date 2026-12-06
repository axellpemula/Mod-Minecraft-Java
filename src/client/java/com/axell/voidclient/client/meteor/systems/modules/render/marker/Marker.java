/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/systems/modules/render/marker/Marker.java
 */

package com.axell.voidclient.client.meteor.systems.modules.render.marker;

import com.axell.voidclient.client.meteor.events.render.Render3DEvent;
import com.axell.voidclient.client.meteor.events.world.TickEvent;
import com.axell.voidclient.client.meteor.systems.modules.Categories;
import com.axell.voidclient.client.meteor.systems.modules.Module;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.util.ArrayList;
import java.util.List;

public class Marker extends Module {
    private final MarkerFactory factory = new MarkerFactory();
    private final ArrayList<BaseMarker> markers = new ArrayList<>();

    public Marker() {
        super(Categories.Render, "marker", "Renders shapes. Useful for large scale projects");
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        for (BaseMarker marker : markers) {
            if (marker.isVisible()) marker.tick();
        }
    }

    @EventHandler
    private void onRender(Render3DEvent event) {
        for (BaseMarker marker : markers) {
            if (marker.isVisible()) marker.render(event);
        }
    }

    @Override
    public CompoundTag toTag() {
        CompoundTag tag = super.toTag();

        ListTag list = new ListTag();
        for (BaseMarker marker : markers) {
            CompoundTag mTag = new CompoundTag();
            mTag.putString("type", marker.getTypeName());
            mTag.put("marker", marker.toTag());

            list.add(mTag);
        }

        tag.put("markers", list);
        return tag;
    }

    @Override
    public Module fromTag(CompoundTag tag) {
        super.fromTag(tag);

        markers.clear();
        ListTag list = tag.getListOrEmpty("markers");

        for (Tag tagII : list) {
            CompoundTag tagI = (CompoundTag) tagII;

            String type = tagI.getStringOr("type", "");
            BaseMarker marker = factory.createMarker(type);

            if (marker != null) {
                CompoundTag markerTag = (CompoundTag) tagI.get("marker");
                if (markerTag != null) marker.fromTag(markerTag);

                markers.add(marker);
            }
        }

        return this;
    }

    // Void: the dashboard lists the markers itself (Meteor: getWidget / fillList with GUI widgets)

    public List<BaseMarker> getMarkers() {
        return markers;
    }

    public String[] getTypeNames() {
        return factory.getNames();
    }

    public void addMarker(String type) {
        BaseMarker marker = factory.createMarker(type);
        if (marker != null) markers.add(marker);
    }

    public void removeMarker(BaseMarker marker) {
        markers.remove(marker);
        marker.settings.unregisterColorSettings();
    }
}
