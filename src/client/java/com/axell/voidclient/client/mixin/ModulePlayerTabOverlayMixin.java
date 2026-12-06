/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/mixin/PlayerTabOverlayMixin.java
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.systems.modules.Modules;
import com.axell.voidclient.client.meteor.systems.modules.render.BetterTab;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Better Tab hooks. */
@Mixin(PlayerTabOverlay.class)
public abstract class ModulePlayerTabOverlayMixin {
	@Unique
	private static BetterTab void$betterTab() {
		if (Modules.get() == null) return null;
		BetterTab module = Modules.get().get(BetterTab.class);
		return module != null && module.isActive() ? module : null;
	}

	@ModifyConstant(method = "getPlayerInfos", constant = @Constant(longValue = 80L))
	private long void$tabSize(long count) {
		BetterTab module = void$betterTab();
		return module != null ? module.tabSize.get() : count;
	}

	@Inject(method = "getNameForDisplay", at = @At("HEAD"), cancellable = true)
	private void void$playerName(PlayerInfo info, CallbackInfoReturnable<Component> cir) {
		BetterTab module = void$betterTab();
		if (module != null) cir.setReturnValue(module.getPlayerName(info));
	}

	// Room for the latency text
	//? if >=26.1 {
	/*@ModifyArg(method = "extractRenderState", at = @At(value = "INVOKE", target = "Ljava/lang/Math;min(II)I"), index = 0)
	*///?} else {
	@ModifyArg(method = "render", at = @At(value = "INVOKE", target = "Ljava/lang/Math;min(II)I"), index = 0)
	//?}
	private int void$width(int width) {
		BetterTab module = void$betterTab();
		return module != null && module.accurateLatency.get() ? width + 30 : width;
	}

	// Rows per column: Meteor rewrites the rows / cols locals before Math.min; the vanilla loop only adds columns
	// while rows > MAX_ROWS_PER_COL (20), so swapping that constant gives the same layout without local names.
	//? if >=26.1 {
	/*@ModifyConstant(method = "extractRenderState", constant = @Constant(intValue = 20))
	*///?} else {
	@ModifyConstant(method = "render", constant = @Constant(intValue = 20))
	//?}
	private int void$columnHeight(int rows) {
		BetterTab module = void$betterTab();
		return module != null ? module.tabHeight.get() : rows;
	}

	//? if >=26.1 {
	/*@Inject(method = "extractPingIcon", at = @At("HEAD"), cancellable = true)
	*///?} else {
	@Inject(method = "renderPingIcon", at = @At("HEAD"), cancellable = true)
	//?}
	private void void$latency(GuiGraphics graphics, int slotWidth, int xo, int yo, PlayerInfo info, CallbackInfo ci) {
		BetterTab module = void$betterTab();
		if (module == null || !module.accurateLatency.get()) return;

		Font font = Minecraft.getInstance().font;
		int latency = Mth.clamp(info.getLatency(), 0, 9999);
		int color = latency < 150 ? 0xFF00E970 : latency < 300 ? 0xFFE7D020 : 0xFFD74238;
		String text = latency + "ms";
		graphics.drawString(font, text, xo + slotWidth - font.width(text), yo, color);
		ci.cancel();
	}
}
