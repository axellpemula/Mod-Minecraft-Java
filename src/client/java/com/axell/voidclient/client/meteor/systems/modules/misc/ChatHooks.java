/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/mixin/ChatComponentMixin.java
 * Also from ChatHudInteractableMixin.java, ChatHudUnfocusedMixin.java, ChatHudLineConsumerMixin.java, ChatScreenMixin.java,
 * StringUtilMixin.java, GuiMixin.java and ClientPacketListenerMixin.java of the same revision.
 * Static helpers for the Better Chat mixins (code called from mixins lives outside the mixin package).
 */

package com.axell.voidclient.client.meteor.systems.modules.misc;

import com.axell.voidclient.client.meteor.VoidCore;
import com.axell.voidclient.client.meteor.pathing.BaritoneUtils;
import com.axell.voidclient.client.meteor.events.game.ReceiveMessageEvent;
import com.axell.voidclient.client.meteor.events.game.SendMessageEvent;
import com.axell.voidclient.client.meteor.systems.modules.ModuleHooks;
import net.minecraft.client.GuiMessage;
import net.minecraft.client.GuiMessageTag;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

public final class ChatHooks {
    /** Vanilla chat history size (ChatComponent.MAX_CHAT_HISTORY). */
    private static final int MAX_CHAT_HISTORY = 100;

    private ChatHooks() {}

    private static @Nullable BetterChat betterChat() {
        return ModuleHooks.get(BetterChat.class);
    }

    // Receive / send

    public static ReceiveMessageEvent postReceive(Component message, @Nullable GuiMessageTag tag, int id) {
        return VoidCore.EVENT_BUS.post(ReceiveMessageEvent.get(message, tag, id));
    }

    /** Runs the send filters; returns the message to send, or null when it was cancelled. */
    public static @Nullable String onSendChat(String message) {
        if (VoidCore.EVENT_BUS == null) return message;
        // Baritone commands ("#goto ...") must reach Baritone unchanged (Meteor: ClientPacketListenerMixin#onSendChatMessage)
        if (BaritoneUtils.IS_AVAILABLE && !BaritoneUtils.getPrefix().isEmpty()
            && message.startsWith(BaritoneUtils.getPrefix())) return message;
        SendMessageEvent event = VoidCore.EVENT_BUS.post(SendMessageEvent.get(message));
        return event.isCancelled() ? null : event.message;
    }

    // Longer chat and the anti spam line counts

    public static int maxChatLines(int size) {
        BetterChat betterChat = betterChat();
        if (betterChat == null || !betterChat.isLongerChat()) return size;
        return size + betterChat.getExtraChatLines();
    }

    public static void onMessageLinesBroken(int lineCount) {
        BetterChat betterChat = betterChat();
        if (betterChat != null) betterChat.lines.add(0, lineCount); // baritone can add messages before the modules exist
    }

    public static void onMessageRemoved() {
        BetterChat betterChat = betterChat();
        if (betterChat == null) return;

        int extra = betterChat.isLongerChat() ? betterChat.getExtraChatLines() : 0;
        while (betterChat.lines.size() > MAX_CHAT_HISTORY + extra) {
            betterChat.lines.removeInt(betterChat.lines.size() - 1);
        }
    }

    public static void removeLine(int index) {
        BetterChat betterChat = betterChat();
        if (betterChat != null) betterChat.removeLine(index);
    }

    public static void clearLines() {
        BetterChat betterChat = betterChat();
        if (betterChat != null) betterChat.lines.clear();
    }

    public static boolean keepHistory() {
        BetterChat betterChat = betterChat();
        return betterChat != null && betterChat.keepHistory();
    }

    public static boolean infiniteChatBox() {
        BetterChat betterChat = betterChat();
        return betterChat != null && betterChat.isInfiniteChatBox();
    }

    // Player heads

    public static int modifyChatWidth(int width) {
        BetterChat betterChat = betterChat();
        return betterChat == null ? width : betterChat.modifyChatWidth(width);
    }

    public static void setLine(GuiMessage.Line line) {
        BetterChat betterChat = betterChat();
        if (betterChat != null) betterChat.line = line;
    }

    public static void beforeDrawMessage(GuiGraphics graphics, int y, int color) {
        BetterChat betterChat = betterChat();
        if (betterChat != null) betterChat.beforeDrawMessage(graphics, y, color);
    }

    public static void afterDrawMessage() {
        BetterChat betterChat = betterChat();
        if (betterChat != null) betterChat.afterDrawMessage();
    }

    /** 1.21.10 draws the chat text itself: draws the head for one line (y = line bottom, alpha = line fade). */
    public static void drawHead1_21_10(GuiGraphics graphics, GuiMessage.Line line, int lineBottom, float alpha) {
        BetterChat betterChat = betterChat();
        if (betterChat == null || graphics == null) return;

        Minecraft mc = Minecraft.getInstance();
        double spacing = mc.options.chatLineSpacing().get();
        float opacity = mc.options.chatOpacity().get().floatValue() * 0.9F + 0.1F;
        int textY = lineBottom + (int) Math.round(-8.0 * (spacing + 1.0) + 4.0 * spacing);
        betterChat.line = line;
        betterChat.beforeDrawMessage(graphics, textY, white(alpha * opacity));
        betterChat.afterDrawMessage();
    }

    /** White with the given opacity (0..1), the colour the chat text is drawn with. */
    public static int white(float opacity) {
        int a = Math.round(Math.max(0f, Math.min(1f, opacity)) * 255f);
        return (a << 24) | 0xFFFFFF;
    }

    /** 1.21.10 click detection: undo the player head text offset. */
    public static int unshiftClickX(int x) {
        return x - (modifyChatWidth(0));
    }
}
