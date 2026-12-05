package com.axell.voidclient.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.gui.screen.ingame.HandledScreen;

/** Exposes the GUI panel origin so the Auto Pilot cursor can find slot positions on screen. */
@Mixin(HandledScreen.class)
public interface HandledScreenAccessor {
	@Accessor("x")
	int void$getPanelX();

	@Accessor("y")
	int void$getPanelY();
}
