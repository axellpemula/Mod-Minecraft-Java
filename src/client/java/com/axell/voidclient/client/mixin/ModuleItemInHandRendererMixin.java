/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/mixin/FirstPersonHandsAndItemsRendererMixin.java
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.VoidCore;
import com.axell.voidclient.client.meteor.events.render.ArmRenderEvent;
import com.axell.voidclient.client.meteor.events.render.HeldItemRendererEvent;
import com.axell.voidclient.client.meteor.systems.modules.Modules;
import com.axell.voidclient.client.meteor.systems.modules.render.HandView;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Objects;

/**
 * Hand View hooks. Meteor 26.3 splits this class into FirstPersonHandsAndItems(+Renderer); every version we
 * target (1.21.10 - 26.1.2) still has the single ItemInHandRenderer, so the hooks follow Meteor's 1.21.11 branch.
 */
@Mixin(ItemInHandRenderer.class)
public abstract class ModuleItemInHandRendererMixin {
	@Shadow
	private ItemStack mainHandItem;

	@Shadow
	private ItemStack offHandItem;

	@Shadow
	private float mainHandHeight;

	@Shadow
	private float offHandHeight;

	@Shadow
	protected abstract boolean shouldInstantlyReplaceVisibleItem(ItemStack from, ItemStack to);

	@ModifyExpressionValue(method = "renderHandsWithItems", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;getAttackAnim(F)F"))
	private float void$swingProgress(float attackValue) {
		if (Modules.get() == null) return attackValue;
		HandView module = Modules.get().get(HandView.class);
		if (!module.isActive()) return attackValue;

		LocalPlayer player = Minecraft.getInstance().player;
		InteractionHand hand = Objects.requireNonNullElse(player.swingingArm, InteractionHand.MAIN_HAND);
		if (module.swordSlash() && hand == InteractionHand.MAIN_HAND && mainHandItem.is(ItemTags.SWORDS)) return 0f;
		if (hand == InteractionHand.OFF_HAND && !offHandItem.isEmpty()) return attackValue + module.offSwing.get().floatValue();
		if (hand == InteractionHand.MAIN_HAND && !mainHandItem.isEmpty()) return attackValue + module.mainSwing.get().floatValue();
		return attackValue;
	}

	@ModifyReturnValue(method = "shouldInstantlyReplaceVisibleItem", at = @At("RETURN"))
	private boolean void$skipSwapAnimation(boolean original) {
		return original || (Modules.get() != null && Modules.get().get(HandView.class).skipSwapping());
	}

	@ModifyArg(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/Mth;clamp(FFF)F", ordinal = 2), index = 0)
	private float void$equipProgressMainHand(float value) {
		if (Modules.get() == null) return value;
		HandView handView = Modules.get().get(HandView.class);
		if (!handView.isActive()) return value;
		LocalPlayer player = Minecraft.getInstance().player;
		if (handView.swordSlash() && player.getMainHandItem().is(ItemTags.SWORDS)) return value;

		//? if >=1.21.11 {
		float f = player.getItemSwapScale(1f);
		//?} else {
		/*float f = player.getAttackStrengthScale(1f);
		*///?}
		float modified = handView.oldAnimations() ? 1 : f * f * f;
		return (shouldInstantlyReplaceVisibleItem(mainHandItem, player.getMainHandItem()) ? modified : 0) - mainHandHeight;
	}

	@ModifyArg(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/Mth;clamp(FFF)F", ordinal = 3), index = 0)
	private float void$equipProgressOffHand(float value) {
		if (Modules.get() == null || !Modules.get().isActive(HandView.class)) return value;
		LocalPlayer player = Minecraft.getInstance().player;
		return (shouldInstantlyReplaceVisibleItem(offHandItem, player.getOffhandItem()) ? 1 : 0) - offHandHeight;
	}

	@Inject(method = "renderArmWithItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;renderItem(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;I)V", shift = At.Shift.BEFORE))
	private void void$onRenderItem(AbstractClientPlayer player, float partialTicks, float xRot, InteractionHand hand, float attack, ItemStack itemStack, float inverseArmHeight, PoseStack poseStack, SubmitNodeCollector submitNodeCollector, int lightCoords, CallbackInfo ci) {
		if (Modules.get() != null) VoidCore.EVENT_BUS.post(HeldItemRendererEvent.get(hand, poseStack));
	}

	@Inject(method = "renderArmWithItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;renderPlayerArm(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;IFFLnet/minecraft/world/entity/HumanoidArm;)V"))
	private void void$onRenderArm(AbstractClientPlayer player, float partialTicks, float xRot, InteractionHand hand, float attack, ItemStack itemStack, float inverseArmHeight, PoseStack poseStack, SubmitNodeCollector submitNodeCollector, int lightCoords, CallbackInfo ci) {
		if (Modules.get() != null) VoidCore.EVENT_BUS.post(ArmRenderEvent.get(hand, poseStack));
	}

	@Inject(method = "applyEatTransform", at = @At(value = "INVOKE", target = "Ljava/lang/Math;pow(DD)D", shift = At.Shift.BEFORE), cancellable = true)
	private void void$foodAnimation(PoseStack poseStack, float partialTicks, HumanoidArm arm, ItemStack itemStack, Player player, CallbackInfo ci) {
		if (Modules.get() != null && Modules.get().get(HandView.class).disableFoodAnimation()) ci.cancel();
	}
}
