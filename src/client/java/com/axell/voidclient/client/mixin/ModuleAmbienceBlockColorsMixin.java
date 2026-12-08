/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/mixin/BlockColorsMixin.java
 * Ambience (custom foliage color for the fixed-color spruce / birch leaves).
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.systems.modules.world.WorldHooks;
import net.minecraft.client.color.block.BlockColors;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

//? if >=26.1 {
/*import net.minecraft.client.color.block.BlockTintSource;

import java.util.List;
*///?} else {
import net.minecraft.client.color.block.BlockColor;
//?}

@Mixin(BlockColors.class)
public abstract class ModuleAmbienceBlockColorsMixin {
	//? if >=26.1 {
	/*@ModifyArg(method = "createDefault", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/color/block/BlockColors;register(Ljava/util/List;[Lnet/minecraft/world/level/block/Block;)V", ordinal = 3), index = 0)
	private static List<BlockTintSource> void$spruceLeaves(List<BlockTintSource> layers) {
		return List.of(ignored -> WorldHooks.foliageColor(-10380959));
	}

	@ModifyArg(method = "createDefault", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/color/block/BlockColors;register(Ljava/util/List;[Lnet/minecraft/world/level/block/Block;)V", ordinal = 4), index = 0)
	private static List<BlockTintSource> void$birchLeaves(List<BlockTintSource> layers) {
		return List.of(ignored -> WorldHooks.foliageColor(-8345771));
	}
	*///?} else {
	@ModifyArg(method = "createDefault", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/color/block/BlockColors;register(Lnet/minecraft/client/color/block/BlockColor;[Lnet/minecraft/world/level/block/Block;)V", ordinal = 3), index = 0)
	private static BlockColor void$spruceLeaves(BlockColor color) {
		return (state, level, pos, tintIndex) -> WorldHooks.foliageColor(-10380959);
	}

	@ModifyArg(method = "createDefault", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/color/block/BlockColors;register(Lnet/minecraft/client/color/block/BlockColor;[Lnet/minecraft/world/level/block/Block;)V", ordinal = 4), index = 0)
	private static BlockColor void$birchLeaves(BlockColor color) {
		return (state, level, pos, tintIndex) -> WorldHooks.foliageColor(-8345771);
	}
	//?}
}
