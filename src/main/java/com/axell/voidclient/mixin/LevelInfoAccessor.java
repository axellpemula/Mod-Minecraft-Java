package com.axell.voidclient.mixin;

import net.minecraft.world.level.LevelSettings;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

// 26.1 moved the hardcore flag into the LevelSettings.DifficultySettings record
//? if >=26.1 {
/*@Mixin(LevelSettings.DifficultySettings.class)
*///?} else {
@Mixin(LevelSettings.class)
//?}
public interface LevelInfoAccessor {
	@Mutable
	@Accessor("hardcore")
	void void$setHardcore(boolean hardcore);
}
