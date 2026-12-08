/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/e558115690/src/main/java/meteordevelopment/meteorclient/mixin/MinecraftMixin.java
 * and .../mixin/LocalPlayerMixin.java (OpenScreenEvent, SendMovementPacketsEvent), glow ESP hook.
 */

package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.systems.modules.world.HighwayBuilder;
import com.axell.voidclient.client.meteor.VoidCore;
import com.axell.voidclient.client.meteor.events.game.OpenScreenEvent;
import net.minecraft.client.Minecraft;
import com.axell.voidclient.client.meteor.systems.modules.Modules;
import com.axell.voidclient.client.meteor.systems.modules.render.ESP;
import com.axell.voidclient.client.meteor.systems.modules.render.Freecam;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public abstract class ModuleClientMixin {
	//? if >=26.1 {
	/*@Shadow
	protected abstract void pick(float partialTicks);

	@Shadow
	public abstract Entity getCameraEntity();

	// Freecam: pick the crosshair target from the freecam position (<26.1: GameRenderer#pick, see ModuleGameRendererMixin)
	@Inject(method = "pick", at = @At("HEAD"), cancellable = true)
	private void void$freecamPick(float partialTicks, CallbackInfo ci) {
		if (Modules.get() == null) return;
		Freecam freecam = Modules.get().get(Freecam.class);
		Entity cameraE = getCameraEntity();
		if (!freecam.isActive()) {
			// Highway Builder: pick with the camera rotation
			HighwayBuilder highwayBuilder = Modules.get().get(HighwayBuilder.class);
			if (highwayBuilder == null || !highwayBuilder.startPick(cameraE)) return;

			ci.cancel();
			try {
				pick(partialTicks);
			} finally {
				highwayBuilder.endPick(cameraE);
			}
			return;
		}
		if (!freecam.startPick(cameraE)) return;

		ci.cancel();
		try {
			pick(partialTicks);
		} finally {
			freecam.endPick(cameraE);
		}
	}

	*///?}
	@Inject(method = "setScreen", at = @At("HEAD"), cancellable = true)
	private void void$onSetScreen(Screen screen, CallbackInfo ci) {
		if (VoidCore.mc == null) return; // module system not initialised yet (title screen during startup)
		if (VoidCore.EVENT_BUS.post(OpenScreenEvent.get(screen)).isCancelled()) ci.cancel();
	}

	// Glow ESP (Meteor: MinecraftMixin#shouldEntityAppearGlowingModifyIsOutline)
	@Inject(method = "shouldEntityAppearGlowing", at = @At("RETURN"), cancellable = true)
	private void void$glowEsp(Entity entity, CallbackInfoReturnable<Boolean> cir) {
		if (cir.getReturnValueZ() || Modules.get() == null) return;
		ESP esp = Modules.get().get(ESP.class);
		if (esp == null || !esp.isGlow() || esp.shouldSkip(entity)) return;
		if (esp.getColor(entity) != null) cir.setReturnValue(true);
	}
}
