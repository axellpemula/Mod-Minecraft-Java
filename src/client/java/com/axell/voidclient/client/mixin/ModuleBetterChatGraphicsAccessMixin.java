/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/mixin/ChatHudInteractableMixin.java
 * Also from ChatHudUnfocusedMixin.java of the same revision (both merged into one mixin with two targets).
 * Better Chat player heads on 1.21.11+ (registered in VoidMixinPlugin; 1.21.10 draws chat in ChatComponent#render).
 */

package com.axell.voidclient.client.mixin;

//? if >=1.21.11 {
import com.axell.voidclient.client.meteor.systems.modules.misc.ChatHooks;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// One mixin per target: Mixin rejects a remappable @Shadow on a multi-target mixin (the field remaps to a different
// name in each class). The background variant is ModuleBetterChatBackgroundGraphicsAccessMixin.
@Mixin(targets = "net.minecraft.client.gui.components.ChatComponent$DrawingFocusedGraphicsAccess")
public abstract class ModuleBetterChatGraphicsAccessMixin {
    @Shadow
    @Final
    private GuiGraphics graphics;

    // Player heads: drawn before the text of the line
    @Inject(method = "handleMessage", at = @At("HEAD"))
    private void void$beforeDrawMessage(int textTop, float opacity, FormattedCharSequence message, CallbackInfoReturnable<Boolean> cir) {
        ChatHooks.beforeDrawMessage(graphics, textTop, ChatHooks.white(opacity));
    }

    // Offset the text to make room for the head
    @ModifyArg(method = "handleMessage", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/ActiveTextCollector;accept(Lnet/minecraft/client/gui/TextAlignment;IILnet/minecraft/client/gui/ActiveTextCollector$Parameters;Lnet/minecraft/util/FormattedCharSequence;)V"), index = 1)
    private int void$modifyX(int x) {
        return ChatHooks.modifyChatWidth(x);
    }

    @Inject(method = "handleMessage", at = @At("TAIL"))
    private void void$afterDrawMessage(int textTop, float opacity, FormattedCharSequence message, CallbackInfoReturnable<Boolean> cir) {
        ChatHooks.afterDrawMessage();
    }
}
//?}
