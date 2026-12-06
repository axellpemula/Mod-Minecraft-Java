package com.axell.voidclient.client.mixin;

import com.axell.voidclient.client.meteor.systems.modules.Modules;
import com.axell.voidclient.client.meteor.systems.modules.render.ItemHighlight;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Module system hooks in container screens. */
@Mixin(AbstractContainerScreen.class)
public abstract class ModuleContainerScreenMixin {
	// Item Highlight (1.21.11 added mouse x/y to renderSlot, 26.1 renamed it extractSlot)
	//? if >=26.1 {
	/*@Inject(method = "extractSlot", at = @At("HEAD"))
	*///?} else {
	@Inject(method = "renderSlot", at = @At("HEAD"))
	//?}
	private void void$itemHighlight(CallbackInfo ci, @Local(argsOnly = true) GuiGraphics graphics, @Local(argsOnly = true) Slot slot) {
		if (Modules.get() == null) return;
		int color = Modules.get().get(ItemHighlight.class).getColor(slot.getItem());
		if (color != -1) graphics.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, color);
	}
}
