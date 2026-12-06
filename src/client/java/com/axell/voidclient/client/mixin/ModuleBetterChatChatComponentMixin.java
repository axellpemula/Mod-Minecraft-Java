/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/mixin/ChatComponentMixin.java
 * Also from ChatHudLineConsumerMixin.java of the same revision (current chat line for the player heads).
 * Void: per-version targets (1.21.10 adds with List#add(int, E) and draws the chat text itself, 26.1 has a private
 * addMessage with a GuiMessageSource), the sender is copied from the GuiMessage so it survives a chat rescale, and the
 * start of an entry is tracked with a flag instead of the 26.1 only local variable name.
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.events.game.ReceiveMessageEvent;
import com.axell.voidclient.client.meteor.mixininterface.IChatHud;
import com.axell.voidclient.client.meteor.mixininterface.IChatListener;
import com.axell.voidclient.client.meteor.mixininterface.IGuiMessage;
import com.axell.voidclient.client.meteor.mixininterface.IGuiMessageVisible;
import com.axell.voidclient.client.meteor.systems.modules.misc.ChatHooks;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import net.minecraft.client.GuiMessage;
import net.minecraft.client.GuiMessageTag;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//? if >=1.21.11 {
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//?} else {
/*import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.injection.ModifyArg;
*///?}

import java.util.List;

@Mixin(ChatComponent.class)
public abstract class ModuleBetterChatChatComponentMixin implements IChatHud {
    @Shadow
    @Final
    private Minecraft minecraft;

    @Shadow
    @Final
    private List<GuiMessage.Line> trimmedMessages;
    @Shadow
    @Final
    private List<GuiMessage> allMessages;

    @Unique
    private int void$nextId;
    @Unique
    private boolean void$firstLine;

    @Override
    public void void$add(Component message, int id) {
        void$nextId = id;
        try {
            //? if >=26.1 {
            /*((ChatComponent) (Object) this).addClientSystemMessage(message);
            *///?} else {
            ((ChatComponent) (Object) this).addMessage(message);
            //?}
        } finally {
            void$nextId = 0;
        }
    }

    // Message ids (replace the previous message with the same id)

    //? if >=1.21.11 {
    @Inject(method = "addMessageToDisplayQueue", at = @At(value = "INVOKE", target = "Ljava/util/List;addFirst(Ljava/lang/Object;)V", shift = At.Shift.AFTER))
    //?} else {
    /*@Inject(method = "addMessageToDisplayQueue", at = @At(value = "INVOKE", target = "Ljava/util/List;add(ILjava/lang/Object;)V", shift = At.Shift.AFTER))
    *///?}
    private void void$setLineId(GuiMessage message, CallbackInfo ci) {
        ((IGuiMessage) (Object) trimmedMessages.getFirst()).void$setId(void$nextId);
    }

    //? if >=1.21.11 {
    @Inject(method = "addMessageToQueue", at = @At(value = "INVOKE", target = "Ljava/util/List;addFirst(Ljava/lang/Object;)V", shift = At.Shift.AFTER))
    //?} else {
    /*@Inject(method = "addMessageToQueue", at = @At(value = "INVOKE", target = "Ljava/util/List;add(ILjava/lang/Object;)V", shift = At.Shift.AFTER))
    *///?}
    private void void$setMessageId(GuiMessage message, CallbackInfo ci) {
        ((IGuiMessage) (Object) allMessages.getFirst()).void$setId(void$nextId);
    }

    // Sender of player messages (player heads)

    @Inject(method = "addMessageToDisplayQueue", at = @At("HEAD"))
    private void void$setMessageSender(GuiMessage message, CallbackInfo ci) {
        IGuiMessage voidMessage = (IGuiMessage) (Object) message;
        if (voidMessage.void$getSender() == null && (Object) minecraft.getChatListener() instanceof IChatListener listener) {
            voidMessage.void$setSender(listener.void$getSender());
        }
    }

    //? if >=26.1 {
    /*@ModifyExpressionValue(method = "addMessageToDisplayQueue", at = @At(value = "NEW", target = "(Lnet/minecraft/client/multiplayer/chat/GuiMessage;Lnet/minecraft/util/FormattedCharSequence;Z)Lnet/minecraft/client/multiplayer/chat/GuiMessage$Line;"))
    *///?} else {
    @ModifyExpressionValue(method = "addMessageToDisplayQueue", at = @At(value = "NEW", target = "(ILnet/minecraft/util/FormattedCharSequence;Lnet/minecraft/client/GuiMessageTag;Z)Lnet/minecraft/client/GuiMessage$Line;"))
    //?}
    private GuiMessage.Line void$modifyLine(GuiMessage.Line line, @Local(argsOnly = true) GuiMessage message) {
        IGuiMessageVisible voidLine = (IGuiMessageVisible) (Object) line;
        voidLine.void$setSender(((IGuiMessage) (Object) message).void$getSender());
        voidLine.void$setStartOfEntry(void$firstLine);
        void$firstLine = false;
        return line;
    }

    // Receive event, id replacement and message modification

    //? if >=26.1 {
    /*@Inject(method = "addMessage", at = @At("HEAD"), cancellable = true)
    *///?} else {
    @Inject(method = "addMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;Lnet/minecraft/client/GuiMessageTag;)V", at = @At("HEAD"), cancellable = true)
    //?}
    private void void$onAddMessage(CallbackInfo ci, @Local(argsOnly = true) LocalRef<Component> contents, @Local(argsOnly = true) LocalRef<GuiMessageTag> tag) {
        ReceiveMessageEvent event = ChatHooks.postReceive(contents.get(), tag.get(), void$nextId);

        if (event.isCancelled()) {
            ci.cancel();
            return;
        }

        int id = void$nextId;
        if (id != 0) {
            trimmedMessages.removeIf(msg -> ((IGuiMessage) (Object) msg).void$getId() == id);

            for (int i = allMessages.size() - 1; i > -1; i--) {
                if (((IGuiMessage) (Object) allMessages.get(i)).void$getId() == id) {
                    allMessages.remove(i);
                    ChatHooks.removeLine(i);
                }
            }
        }

        if (event.isModified()) {
            contents.set(event.getMessage());
            tag.set(event.getIndicator());
        }
    }

    // Longer chat: max lengths for messages and visible messages

    @ModifyExpressionValue(method = {"addMessageToQueue", "addMessageToDisplayQueue"}, at = @At(value = "CONSTANT", args = "intValue=100"))
    private int void$maxLength(int size) {
        return ChatHooks.maxChatLines(size);
    }

    // Player heads: wider chat background

    //? if >=26.1 {
    /*@ModifyExpressionValue(method = "extractRenderState(Lnet/minecraft/client/gui/components/ChatComponent$ChatGraphicsAccess;IILnet/minecraft/client/gui/components/ChatComponent$DisplayMode;)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/Mth;ceil(F)I"))
    *///?}
    //? if >=1.21.11 && <26.1 {
    @ModifyExpressionValue(method = "render(Lnet/minecraft/client/gui/components/ChatComponent$ChatGraphicsAccess;IIZ)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/Mth;ceil(F)I"))
    //?}
    //? if <1.21.11 {
    /*@ModifyExpressionValue(method = "render(Lnet/minecraft/client/gui/GuiGraphics;IIIZ)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/Mth;ceil(F)I"))
    *///?}
    private int void$modifyWidth(int width) {
        return ChatHooks.modifyChatWidth(width);
    }

    // Player heads: current line (1.21.11+ draws the text in ChatComponent$ChatGraphicsAccess, see ModuleBetterChatGraphicsAccessMixin)
    //? if >=26.1 {
    /*@Inject(method = "forEachLine", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/ChatComponent$LineConsumer;accept(Lnet/minecraft/client/multiplayer/chat/GuiMessage$Line;IF)V"))
    *///?}
    //? if >=1.21.11 && <26.1 {
    @Inject(method = "forEachLine", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/ChatComponent$LineConsumer;accept(Lnet/minecraft/client/GuiMessage$Line;IF)V"))
    //?}
    //? if >=1.21.11 {
    private void void$setLine(CallbackInfoReturnable<Integer> cir, @Local GuiMessage.Line line) {
        ChatHooks.setLine(line);
    }
    //?}

    //? if <1.21.11 {
    /*// Player heads on 1.21.10: render draws the text in a lambda, so the head is drawn from forEachLine during the text pass
    @Unique
    private GuiGraphics void$graphics;
    @Unique
    private boolean void$textPass;

    @Inject(method = "render(Lnet/minecraft/client/gui/GuiGraphics;IIIZ)V", at = @At("HEAD"))
    private void void$captureGraphics(GuiGraphics graphics, int tickCount, int mouseX, int mouseY, boolean focused, CallbackInfo ci) {
        void$graphics = graphics;
    }

    @Inject(method = "render(Lnet/minecraft/client/gui/GuiGraphics;IIIZ)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/ChatComponent;forEachLine(IIZILnet/minecraft/client/gui/components/ChatComponent$LineConsumer;)I", ordinal = 1))
    private void void$beginTextPass(CallbackInfo ci) {
        void$textPass = true;
    }

    @Inject(method = "render(Lnet/minecraft/client/gui/GuiGraphics;IIIZ)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/ChatComponent;forEachLine(IIZILnet/minecraft/client/gui/components/ChatComponent$LineConsumer;)I", ordinal = 1, shift = At.Shift.AFTER))
    private void void$endTextPass(CallbackInfo ci) {
        void$textPass = false;
        void$graphics = null;
    }

    @ModifyArg(method = "forEachLine", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/ChatComponent$LineConsumer;accept(IIILnet/minecraft/client/GuiMessage$Line;IF)V"), index = 0)
    private int void$drawHead(int x, int top, int bottom, GuiMessage.Line line, int index, float alpha) {
        if (!void$textPass) return x;
        ChatHooks.drawHead1_21_10(void$graphics, line, bottom, alpha);
        return ChatHooks.modifyChatWidth(x);
    }

    // Clicking / hovering chat text: undo the head offset
    @ModifyArg(method = "getClickedComponentStyleAt", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/StringSplitter;componentStyleAtWidth(Lnet/minecraft/util/FormattedCharSequence;I)Lnet/minecraft/network/chat/Style;"), index = 1)
    private int void$unshiftClick(int x) {
        return ChatHooks.unshiftClickX(x);
    }
    *///?}

    // Anti spam: line count of each message

    @Inject(method = "addMessageToDisplayQueue", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/ChatComponent;isChatFocused()Z"))
    private void void$onBreakChatMessageLines(GuiMessage message, CallbackInfo ci, @Local List<FormattedCharSequence> lines) {
        void$firstLine = true;
        ChatHooks.onMessageLinesBroken(lines.size());
    }

    //? if >=1.21.11 {
    @Inject(method = "addMessageToQueue", at = @At(value = "INVOKE", target = "Ljava/util/List;removeLast()Ljava/lang/Object;"))
    //?} else {
    /*@Inject(method = "addMessageToQueue", at = @At(value = "INVOKE", target = "Ljava/util/List;remove(I)Ljava/lang/Object;"))
    *///?}
    private void void$onRemoveMessage(GuiMessage message, CallbackInfo ci) {
        ChatHooks.onMessageRemoved();
    }

    @Inject(method = "clearMessages", at = @At("HEAD"))
    private void void$onClearMessages(boolean history, CallbackInfo ci) {
        ChatHooks.clearLines();
    }

    @Inject(method = "refreshTrimmedMessages", at = @At("HEAD"))
    private void void$onRefreshTrimmedMessages(CallbackInfo ci) {
        ChatHooks.clearLines();
    }
}
