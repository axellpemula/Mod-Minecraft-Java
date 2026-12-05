package com.axell.voidclient.client.mixin;

import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ClientLevel.ClientLevelData.class)
public interface ClientWorldPropertiesAccessor {
	@Mutable
	@Accessor("hardcore")
	void void$setHardcore(boolean hardcore);
}
