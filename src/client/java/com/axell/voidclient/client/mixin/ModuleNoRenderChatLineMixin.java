/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/mixin/ChatHudLineConsumerMixin.java
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.systems.modules.ModuleHooks;
import com.axell.voidclient.client.meteor.systems.modules.render.NoRender;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.GuiMessage;
import net.minecraft.client.GuiMessageTag;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

// NoRender: message signature indicator. Void: hooks the chat line's tag accessor instead of the chat render lambda,
// whose name and shape change on every version (the tag is only read for drawing and hovering the indicator).
@Mixin(GuiMessage.Line.class)
public abstract class ModuleNoRenderChatLineMixin {
	@ModifyReturnValue(method = "tag", at = @At("RETURN"))
	private GuiMessageTag void$noSignatureIndicator(GuiMessageTag original) {
		return original != null && ModuleHooks.noRender(NoRender::noMessageSignatureIndicator) ? null : original;
	}
}
