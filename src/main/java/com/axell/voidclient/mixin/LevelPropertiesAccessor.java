package com.axell.voidclient.mixin;

import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.storage.PrimaryLevelData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * LevelProperties#getLevelInfo() returns a *copy* built with
 * LevelInfo#withCopiedGameRules(), so mutating that copy never reaches the
 * real save data. This accessor exposes the genuine LevelInfo instance stored
 * on the LevelProperties so the hardcore flag can be flipped live in-game and
 * persisted into level.dat on the next autosave.
 */
@Mixin(PrimaryLevelData.class)
public interface LevelPropertiesAccessor {
	@Accessor("settings")
	LevelSettings void$getLevelInfo();

	@Mutable
	@Accessor("settings")
	void void$setLevelInfo(LevelSettings levelInfo);
}
