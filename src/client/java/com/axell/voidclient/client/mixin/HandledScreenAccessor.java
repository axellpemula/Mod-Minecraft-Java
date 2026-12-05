package com.axell.voidclient.client.mixin;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Exposes the GUI panel origin so the Auto Pilot cursor can find slot positions on screen. */
@Mixin(AbstractContainerScreen.class)
public interface HandledScreenAccessor {
	@Accessor("leftPos")
	int void$getPanelX();

	@Accessor("topPos")
	int void$getPanelY();
}
