/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/mixin/LocalPlayerMixin.java
 */

package com.axell.voidclient.client.meteor.systems.modules.player;

import com.axell.voidclient.client.meteor.systems.modules.ModuleHooks;
import com.axell.voidclient.client.meteor.utils.entity.fakeplayer.FakePlayerEntity;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * Crosshair-pick logic of NoMiningTrace and LiquidInteract, shared by the 1.21.11+ LocalPlayer#pick hook
 * (ModulePlayerLocalPlayerMixin) and the 1.21.10 GameRenderer#pick hook (ModuleGameRendererMixin).
 * Logic follows Meteor's LocalPlayerMixin#onUpdateTargetedEntity / #modifyPick.
 */
public final class PickHooks {
	private PickHooks() {}

	public static HitResult noMiningTrace(HitResult original, HitResult blockHitResult) {
		if (original instanceof EntityHitResult ehr && blockHitResult != null && blockHitResult.getType() == HitResult.Type.BLOCK) {
			NoMiningTrace nmt = ModuleHooks.get(NoMiningTrace.class);
			if (nmt != null && nmt.canWork(ehr.getEntity())) return blockHitResult;
			if (ehr.getEntity() instanceof FakePlayerEntity fakePlayer && fakePlayer.noHit) return blockHitResult;
		}
		return original;
	}

	public static HitResult liquidInteract(Entity entity, double distance, float partialTicks, boolean fluids, Operation<HitResult> original) {
		HitResult result = original.call(entity, distance, partialTicks, fluids);
		if (fluids || result.getType() != HitResult.Type.MISS || !ModuleHooks.isActive(LiquidInteract.class)) return result;
		return original.call(entity, distance, partialTicks, true);
	}
}
