package com.axell.voidclient.client.mixin;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.multiplayer.prediction.PredictiveAction;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Sends the selected hotbar slot to the server right away (module system: InvUtils.swap). */
@Mixin(MultiPlayerGameMode.class)
public interface MultiPlayerGameModeAccessor {
	@Invoker("ensureHasSentCarriedItem")
	void void$syncSelected();

	/** InstantRebreak (Meteor opens it with its classtweaker). */
	@Invoker("startPrediction")
	void void$startPrediction(ClientLevel level, PredictiveAction predictiveAction);

	/** BreakIndicators: current mining progress (0..1). */
	@Accessor("destroyProgress")
	float void$getDestroyProgress();

	/** SpeedMine (damage mode). */
	@Accessor("destroyProgress")
	void void$setDestroyProgress(float progress);

	/** BreakIndicators: block being mined by the local player. */
	@Accessor("destroyBlockPos")
	BlockPos void$getDestroyBlockPos();
}
