/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/utils/render/PlayerHeadUtils.java
 * Void: the skin is registered as a vanilla DynamicTexture and the face is drawn with GuiGraphics#blit (Meteor
 * uploads an 8x8 head into its own texture class); no Steve texture, callers draw their own placeholder.
 */

package com.axell.voidclient.client.meteor.utils.render;

import com.axell.voidclient.client.meteor.VoidCore;
import com.axell.voidclient.client.meteor.systems.accounts.TexturesJson;
import com.axell.voidclient.client.meteor.systems.accounts.UuidToProfileResponse;
import com.axell.voidclient.client.meteor.utils.network.Http;
import com.google.gson.Gson;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

import java.io.InputStream;
import java.util.Base64;
import java.util.Locale;
import java.util.UUID;

import static com.axell.voidclient.client.meteor.VoidCore.mc;

public class PlayerHeadUtils {
    private PlayerHeadUtils() {
    }

    /** A downloaded skin: texture id plus its height (legacy skins are 64x32). */
    public record Skin(Identifier texture, int height) {
    }

    /** Downloads the skin of {@code id} (blocking, call off-thread); returns the image or null. */
    public static NativeImage fetchSkin(UUID id) {
        if (id == null) return null;

        String url = getSkinUrl(id);
        if (url == null) return null;

        try (InputStream in = Http.get(url).sendInputStream()) {
            if (in == null) return null;
            return NativeImage.read(in);
        } catch (Exception e) {
            VoidCore.LOG.error("Could not fetch player head for {}.", id, e);
            return null;
        }
    }

    /** Registers a skin image as a texture; must run on the render thread. */
    public static Skin register(UUID id, NativeImage image) {
        Identifier texture = Identifier.fromNamespaceAndPath(VoidCore.MOD_ID, "account_heads/" + id.toString().toLowerCase(Locale.ROOT));
        int height = image.getHeight();
        mc.getTextureManager().register(texture, new DynamicTexture(() -> "Void account head " + id, image));
        return new Skin(texture, height);
    }

    /** Face plus hat layer of a skin at {@code x, y}. */
    public static void drawHead(GuiGraphics graphics, Skin skin, int x, int y, int size) {
        graphics.blit(RenderPipelines.GUI_TEXTURED, skin.texture(), x, y, 8, 8, size, size, 8, 8, 64, skin.height(), 0xFFFFFFFF);
        graphics.blit(RenderPipelines.GUI_TEXTURED, skin.texture(), x, y, 40, 8, size, size, 8, 8, 64, skin.height(), 0xFFFFFFFF);
    }

    public static String getSkinUrl(UUID id) {
        UuidToProfileResponse res2 = Http.get("https://sessionserver.mojang.com/session/minecraft/profile/" + id)
            .exceptionHandler(e -> VoidCore.LOG.error("Could not contact mojang session servers.", e))
            .sendJson(UuidToProfileResponse.class);
        if (res2 == null || res2.properties == null) return null;

        String base64Textures = res2.getPropertyValue("textures");
        if (base64Textures == null) return null;

        TexturesJson textures = new Gson().fromJson(new String(Base64.getDecoder().decode(base64Textures)), TexturesJson.class);
        if (textures == null || textures.textures == null || textures.textures.SKIN == null) return null;

        return textures.textures.SKIN.url;
    }
}
