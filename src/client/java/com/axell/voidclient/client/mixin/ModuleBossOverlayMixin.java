package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.VoidCore;
import com.axell.voidclient.client.meteor.events.render.RenderBossBarEvent;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.gui.components.BossHealthOverlay;
import net.minecraft.client.gui.components.LerpingBossEvent;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

import java.util.Iterator;

/** Boss Stack: RenderBossBarEvent (26.1 renamed render to extractRenderState). */
@Mixin(BossHealthOverlay.class)
public abstract class ModuleBossOverlayMixin {
	//? if >=26.1 {
	/*@ModifyExpressionValue(method = "extractRenderState", at = @At(value = "INVOKE", target = "Ljava/util/Collection;iterator()Ljava/util/Iterator;"))
	*///?} else {
	@ModifyExpressionValue(method = "render", at = @At(value = "INVOKE", target = "Ljava/util/Collection;iterator()Ljava/util/Iterator;"))
	//?}
	private Iterator<LerpingBossEvent> void$bossIterator(Iterator<LerpingBossEvent> original) {
		if (VoidCore.mc == null) return original;
		return VoidCore.EVENT_BUS.post(RenderBossBarEvent.BossIterator.get(original)).iterator;
	}

	//? if >=26.1 {
	/*@ModifyExpressionValue(method = "extractRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/LerpingBossEvent;getName()Lnet/minecraft/network/chat/Component;"))
	*///?} else {
	@ModifyExpressionValue(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/LerpingBossEvent;getName()Lnet/minecraft/network/chat/Component;"))
	//?}
	private Component void$bossName(Component original, @Local LerpingBossEvent event) {
		if (VoidCore.mc == null) return original;
		return VoidCore.EVENT_BUS.post(RenderBossBarEvent.BossText.get(event, original)).name;
	}

	// "j += 10 + font.lineHeight": the second inlined 9 is the gap between bars
	//? if >=26.1 {
	/*@ModifyConstant(method = "extractRenderState", constant = @Constant(intValue = 9, ordinal = 1))
	*///?} else {
	@ModifyConstant(method = "render", constant = @Constant(intValue = 9, ordinal = 1))
	//?}
	private int void$bossSpacing(int spacing) {
		if (VoidCore.mc == null) return spacing;
		return VoidCore.EVENT_BUS.post(RenderBossBarEvent.BossSpacing.get(spacing)).spacing;
	}
}
