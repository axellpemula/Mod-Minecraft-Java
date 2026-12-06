package com.axell.voidclient.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.axell.voidclient.client.autopilot.BotCursor;
import com.axell.voidclient.client.gui.InventoryHeadSubSlotOverlay;
import com.axell.voidclient.client.gui.MerchantTradeOverlay;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;

@Mixin(AbstractContainerScreen.class)
public abstract class HandledScreenMixin extends Screen {
	@Shadow
	protected int leftPos;

	@Shadow
	protected int topPos;

	@Shadow
	protected Slot hoveredSlot;

	@Shadow
	protected abstract Slot getHoveredSlot(double mouseX, double mouseY);

	protected HandledScreenMixin(Component title) {
		super(title);
	}

	// ---- Auto Pilot: the menu sees the bot's cursor instead of the real mouse (hover, tooltip, carried stack)
	@ModifyVariable(method = "renderContents", at = @At("HEAD"), argsOnly = true, ordinal = 0, require = 0)
	private int void$botMouseXMain(int value) {
		return BotCursor.owns(this) ? BotCursor.mouseX() : value;
	}

	@ModifyVariable(method = "renderContents", at = @At("HEAD"), argsOnly = true, ordinal = 1, require = 0)
	private int void$botMouseYMain(int value) {
		return BotCursor.owns(this) ? BotCursor.mouseY() : value;
	}

	@ModifyVariable(method = "renderCarriedItem", at = @At("HEAD"), argsOnly = true, ordinal = 0, require = 0)
	private int void$botMouseXStack(int value) {
		return BotCursor.owns(this) ? BotCursor.mouseX() : value;
	}

	@ModifyVariable(method = "renderCarriedItem", at = @At("HEAD"), argsOnly = true, ordinal = 1, require = 0)
	private int void$botMouseYStack(int value) {
		return BotCursor.owns(this) ? BotCursor.mouseY() : value;
	}

	@ModifyVariable(method = "renderTooltip", at = @At("HEAD"), argsOnly = true, ordinal = 0, require = 0)
	private int void$botMouseXTip(int value) {
		return BotCursor.owns(this) ? BotCursor.mouseX() : value;
	}

	@ModifyVariable(method = "renderTooltip", at = @At("HEAD"), argsOnly = true, ordinal = 1, require = 0)
	private int void$botMouseYTip(int value) {
		return BotCursor.owns(this) ? BotCursor.mouseY() : value;
	}

	/** While the bot works the menu, only Esc gets through (to interrupt it). */
	@Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true, require = 0)
	private void void$botBlockKeys(KeyEvent input, CallbackInfoReturnable<Boolean> cir) {
		if (BotCursor.owns(this) && input.key() != 256) {
			cir.setReturnValue(true);
		}
	}

	@Inject(method = "renderContents", at = @At("TAIL"))
	private void void$renderHeadSubSlot(GuiGraphics context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
		AbstractContainerScreen<?> self = (AbstractContainerScreen<?>) (Object) this;
		InventoryHeadSubSlotOverlay.renderAfterSlots(
				self,
				context,
				this.font,
				this.leftPos,
				this.topPos,
				mouseX,
				mouseY
		);
		MerchantTradeOverlay.renderAfterSlots(
				self,
				context,
				this.font,
				this.leftPos,
				this.topPos,
				mouseX,
				mouseY
		);
	}

	@Inject(method = "renderTooltip", at = @At("TAIL"))
	private void void$renderHeadSubSlotTooltip(GuiGraphics context, int mouseX, int mouseY, CallbackInfo ci) {
		InventoryHeadSubSlotOverlay.renderTooltips(
				(AbstractContainerScreen<?>) (Object) this,
				context,
				this.font,
				this.leftPos,
				this.topPos,
				mouseX,
				mouseY
		);
	}

	@Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
	private void void$onHeadSubSlotMouseClick(MouseButtonEvent click, boolean doubled, CallbackInfoReturnable<Boolean> cir) {
		if (BotCursor.owns(this)) {
			cir.setReturnValue(true);
			return;
		}
		AbstractContainerScreen<?> self = (AbstractContainerScreen<?>) (Object) this;
		if (MerchantTradeOverlay.handleMouseClicked(self, click, this.leftPos, this.topPos)) {
			cir.setReturnValue(true);
			return;
		}
		Slot hovered = this.getHoveredSlot(click.x(), click.y());
		if (InventoryHeadSubSlotOverlay.handleMouseClicked(
				self,
				click,
				this.leftPos,
				this.topPos,
				hovered != null ? hovered : this.hoveredSlot
		)) {
			cir.setReturnValue(true);
		}
	}

	@Inject(method = "hasClickedOutside", at = @At("HEAD"), cancellable = true)
	private void void$preventOutsideDropOnSubSlot(
			double mouseX,
			double mouseY,
			int left,
			int top,
			CallbackInfoReturnable<Boolean> cir
	) {
		AbstractContainerScreen<?> self = (AbstractContainerScreen<?>) (Object) this;
		if (InventoryHeadSubSlotOverlay.isPointOnSubSlotUi(self, mouseX, mouseY, left, top)
				|| MerchantTradeOverlay.isPointOnMerchantUi(self, mouseX, mouseY, left, top)) {
			cir.setReturnValue(false);
		}
	}
}
