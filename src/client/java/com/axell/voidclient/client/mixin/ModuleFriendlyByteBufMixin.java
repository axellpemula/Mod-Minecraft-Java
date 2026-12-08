/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/mixin/FriendlyByteBufMixin.java
 * Anti Packet Kick: unlimited NBT size.
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.systems.modules.ModuleHooks;
import com.axell.voidclient.client.meteor.systems.modules.misc.AntiPacketKick;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.network.FriendlyByteBuf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(FriendlyByteBuf.class)
public abstract class ModuleFriendlyByteBufMixin {
	@ModifyArg(method = "readNbt(Lio/netty/buffer/ByteBuf;)Lnet/minecraft/nbt/CompoundTag;", at = @At(value = "INVOKE", target = "Lnet/minecraft/network/FriendlyByteBuf;readNbt(Lio/netty/buffer/ByteBuf;Lnet/minecraft/nbt/NbtAccounter;)Lnet/minecraft/nbt/Tag;"))
	private static NbtAccounter void$xlPackets(NbtAccounter sizeTracker) {
		return ModuleHooks.isActive(AntiPacketKick.class) ? NbtAccounter.unlimitedHeap() : sizeTracker;
	}
}
