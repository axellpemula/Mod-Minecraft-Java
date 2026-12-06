/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/mixin/PlayerMixin.java
 * Only the Reach and SpeedMine hooks.
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.systems.modules.ModuleHooks;
import com.axell.voidclient.compat.McCompat;
import com.axell.voidclient.client.meteor.systems.modules.player.Reach;
import com.axell.voidclient.client.meteor.systems.modules.player.SpeedMine;
import com.axell.voidclient.client.meteor.utils.world.BlockUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Player.class)
public abstract class ModulePlayerMixin {
	@ModifyReturnValue(method = "blockInteractionRange", at = @At("RETURN"))
	private double void$blockReach(double original) {
		Reach reach = ModuleHooks.get(Reach.class);
		return reach == null ? original : Math.max(0, original + reach.blockReach());
	}

	@ModifyReturnValue(method = "getDestroySpeed", at = @At("RETURN"))
	private float void$speedMine(float breakSpeed, BlockState state) {
		if (!McCompat.isClient(((Player) (Object) this).level())) return breakSpeed;

		SpeedMine speedMine = ModuleHooks.get(SpeedMine.class);
		if (speedMine == null || !speedMine.isActive() || speedMine.mode.get() != SpeedMine.Mode.Normal || !speedMine.filter(state.getBlock()))
			return breakSpeed;

		float breakSpeedMod = (float) (breakSpeed * speedMine.modifier.get());

		if (Minecraft.getInstance().hitResult instanceof BlockHitResult bhr) {
			BlockPos pos = bhr.getBlockPos();
			if (speedMine.modifier.get() < 1 || (BlockUtils.canInstaBreak(pos, breakSpeed) == BlockUtils.canInstaBreak(pos, breakSpeedMod))) {
				return breakSpeedMod;
			} else {
				return 0.9f / BlockUtils.calcBlockBreakingDelta2(pos, 1);
			}
		}

		return breakSpeed;
	}

	@ModifyReturnValue(method = "entityInteractionRange", at = @At("RETURN"))
	private double void$entityReach(double original) {
		Reach reach = ModuleHooks.get(Reach.class);
		return reach == null ? original : Math.max(0, original + reach.entityReach());
	}
}
