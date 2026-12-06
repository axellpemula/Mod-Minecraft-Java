package com.axell.voidclient.client.mixin;

import net.minecraft.world.level.block.state.BlockBehaviour;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** BlockBehaviour#hasCollision for Hole ESP (Meteor: mixin/BlockBehaviourAccessor). */
@Mixin(BlockBehaviour.class)
public interface BlockBehaviourAccessor {
	@Accessor("hasCollision")
	boolean void$hasCollision();
}
