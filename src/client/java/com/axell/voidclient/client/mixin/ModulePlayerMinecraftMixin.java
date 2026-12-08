/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/mixin/MinecraftMixin.java
 * Player-module hooks: FastUse, DoItemUseEvent (GhostHand), ItemUseCrosshairTargetEvent (AutoEat/AutoGap), Multitask, IMinecraft click helpers (AutoClicker).
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.VoidCore;
import com.axell.voidclient.client.meteor.events.entity.player.DoItemUseEvent;
import com.axell.voidclient.client.meteor.events.entity.player.ItemUseCrosshairTargetEvent;
import com.axell.voidclient.client.meteor.mixininterface.IMinecraft;
import com.axell.voidclient.client.meteor.systems.modules.ModuleHooks;
import com.axell.voidclient.client.meteor.systems.modules.player.FastUse;
import com.axell.voidclient.client.meteor.systems.modules.player.Multitask;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.HitResult;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public abstract class ModulePlayerMinecraftMixin implements IMinecraft {
	@Shadow
	private int rightClickDelay;

	@Shadow
	protected int missTime;

	@Shadow
	protected abstract boolean startAttack();

	@Shadow
	protected abstract void startUseItem();

	@Unique
	private boolean void$startUseItemCalled;

	@Unique
	private boolean void$rightClick;

	@Override
	public void void$rightClick() {
		void$rightClick = true;
	}

	@Override
	public void void$preTick(boolean pre) {
		if (pre) {
			void$startUseItemCalled = false;
			return;
		}
		if (void$rightClick && !void$startUseItemCalled && ((Minecraft) (Object) this).gameMode != null) startUseItem();
		void$rightClick = false;
	}

	@Override
	public int void$getMissTime() {
		return missTime;
	}

	@Override
	public void void$setMissTime(int missTime) {
		this.missTime = missTime;
	}

	@Override
	public boolean void$startAttack() {
		return startAttack();
	}

	@Inject(method = "startUseItem", at = @At("HEAD"))
	private void void$onStartUseItem(CallbackInfo ci) {
		void$startUseItemCalled = true;
	}

	// FastUse (the only ItemStack local in scope at this call is the held item of the current hand)
	@Inject(method = "startUseItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;isItemEnabled(Lnet/minecraft/world/flag/FeatureFlagSet;)Z"))
	private void void$fastUse(CallbackInfo ci, @Local ItemStack heldItem) {
		FastUse fastUse = ModuleHooks.get(FastUse.class);
		if (fastUse != null && fastUse.isActive()) rightClickDelay = fastUse.getItemUseCooldown(heldItem);
	}

	@Inject(method = "startUseItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/InteractionHand;values()[Lnet/minecraft/world/InteractionHand;"), cancellable = true)
	private void void$doItemUse(CallbackInfo ci) {
		if (VoidCore.mc == null) return;
		if (VoidCore.EVENT_BUS.post(DoItemUseEvent.get()).isCancelled()) ci.cancel();
	}

	// ordinal 1 = the "hitResult != null" read inside the hand loop (same on 1.21.10, 1.21.11 and 26.1)
	@ModifyExpressionValue(method = "startUseItem", at = @At(value = "FIELD", target = "Lnet/minecraft/client/Minecraft;hitResult:Lnet/minecraft/world/phys/HitResult;", ordinal = 1, opcode = Opcodes.GETFIELD))
	private HitResult void$itemUseCrosshairTarget(HitResult original) {
		if (VoidCore.mc == null) return original;
		return VoidCore.EVENT_BUS.post(ItemUseCrosshairTargetEvent.get(original)).target;
	}

	// Multitask

	@ModifyExpressionValue(method = "startUseItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/MultiPlayerGameMode;isDestroying()Z"))
	private boolean void$multitaskIsDestroying(boolean original) {
		return !ModuleHooks.isActive(Multitask.class) && original;
	}

	@ModifyExpressionValue(method = "continueAttack", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;isUsingItem()Z"))
	private boolean void$multitaskContinueAttack(boolean original) {
		return !ModuleHooks.isActive(Multitask.class) && original;
	}

	@ModifyExpressionValue(method = "handleKeybinds", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;isUsingItem()Z", ordinal = 0))
	private boolean void$multitaskKeybinds(boolean original) {
		return !void$attackingEntities() && original;
	}

	@Inject(method = "handleKeybinds", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;isUsingItem()Z", ordinal = 0, shift = At.Shift.BEFORE))
	private void void$multitaskStopUsing(CallbackInfo ci) {
		Minecraft mc = (Minecraft) (Object) this;
		if (void$attackingEntities() && mc.player.isUsingItem()) {
			// Meteor also checks HighwayBuilder's bow drawing here; HighwayBuilder is not ported yet
			if (!mc.options.keyUse.isDown()) mc.gameMode.releaseUsingItem(mc.player);
			//noinspection StatementWithEmptyBody
			while (mc.options.keyUse.consumeClick()) ;
		}
	}

	@Unique
	private static boolean void$attackingEntities() {
		Multitask multitask = ModuleHooks.get(Multitask.class);
		return multitask != null && multitask.attackingEntities();
	}
}
