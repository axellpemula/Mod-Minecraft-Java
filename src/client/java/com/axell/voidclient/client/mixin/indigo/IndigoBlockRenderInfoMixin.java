/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/mixin/indigo/AltModelBlockRendererImplMixin.java
 */

package com.axell.voidclient.client.mixin.indigo;

// Fabric Indigo on 1.21.x (Meteor's 1.21.11 BlockRenderInfoMixin). Applied through VoidMixinPlugin.
//? if <26.1 {
import com.axell.voidclient.client.meteor.systems.modules.ModuleHooks;
import com.axell.voidclient.client.meteor.systems.modules.render.Xray;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.fabricmc.fabric.impl.client.indigo.renderer.render.BlockRenderInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@SuppressWarnings("UnstableApiUsage")
@Mixin(value = BlockRenderInfo.class, remap = false)
public abstract class IndigoBlockRenderInfoMixin {
	@Shadow
	public BlockState blockState;

	@Shadow
	public BlockAndTintGetter blockView;

	@Shadow
	public BlockPos blockPos;

	@ModifyReturnValue(method = "shouldDrawSide", at = @At("RETURN"))
	private boolean void$xrayDrawSide(boolean original, Direction side) {
		Xray xray = ModuleHooks.activeXray();
		return xray != null ? xray.modifyDrawSide(blockState, blockView, blockPos, side, original) : original;
	}
}
//?}
