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

import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.screen.slot.Slot;
import net.minecraft.text.Text;

@Mixin(HandledScreen.class)
public abstract class HandledScreenMixin extends Screen {
	@Shadow
	protected int x;

	@Shadow
	protected int y;

	@Shadow
	protected Slot focusedSlot;

	@Shadow
	protected abstract Slot getSlotAt(double mouseX, double mouseY);

	protected HandledScreenMixin(Text title) {
		super(title);
	}

	// ---- Auto Pilot: the menu sees the bot's cursor instead of the real mouse (hover, tooltip, carried stack)
	@ModifyVariable(method = "renderMain", at = @At("HEAD"), argsOnly = true, ordinal = 0, require = 0)
	private int void$botMouseXMain(int value) {
		return BotCursor.owns(this) ? BotCursor.mouseX() : value;
	}

	@ModifyVariable(method = "renderMain", at = @At("HEAD"), argsOnly = true, ordinal = 1, require = 0)
	private int void$botMouseYMain(int value) {
		return BotCursor.owns(this) ? BotCursor.mouseY() : value;
	}

	@ModifyVariable(method = "renderCursorStack", at = @At("HEAD"), argsOnly = true, ordinal = 0, require = 0)
	private int void$botMouseXStack(int value) {
		return BotCursor.owns(this) ? BotCursor.mouseX() : value;
	}

	@ModifyVariable(method = "renderCursorStack", at = @At("HEAD"), argsOnly = true, ordinal = 1, require = 0)
	private int void$botMouseYStack(int value) {
		return BotCursor.owns(this) ? BotCursor.mouseY() : value;
	}

	@ModifyVariable(method = "drawMouseoverTooltip", at = @At("HEAD"), argsOnly = true, ordinal = 0, require = 0)
	private int void$botMouseXTip(int value) {
		return BotCursor.owns(this) ? BotCursor.mouseX() : value;
	}

	@ModifyVariable(method = "drawMouseoverTooltip", at = @At("HEAD"), argsOnly = true, ordinal = 1, require = 0)
	private int void$botMouseYTip(int value) {
		return BotCursor.owns(this) ? BotCursor.mouseY() : value;
	}

	/** While the bot works the menu, only Esc gets through (to interrupt it). */
	@Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true, require = 0)
	private void void$botBlockKeys(KeyInput input, CallbackInfoReturnable<Boolean> cir) {
		if (BotCursor.owns(this) && input.key() != 256) {
			cir.setReturnValue(true);
		}
	}

	@Inject(method = "renderMain", at = @At("TAIL"))
	private void void$renderHeadSubSlot(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
		HandledScreen<?> self = (HandledScreen<?>) (Object) this;
		InventoryHeadSubSlotOverlay.renderAfterSlots(
				self,
				context,
				this.textRenderer,
				this.x,
				this.y,
				mouseX,
				mouseY
		);
		MerchantTradeOverlay.renderAfterSlots(
				self,
				context,
				this.textRenderer,
				this.x,
				this.y,
				mouseX,
				mouseY
		);
	}

	@Inject(method = "drawMouseoverTooltip", at = @At("TAIL"))
	private void void$renderHeadSubSlotTooltip(DrawContext context, int mouseX, int mouseY, CallbackInfo ci) {
		InventoryHeadSubSlotOverlay.renderTooltips(
				(HandledScreen<?>) (Object) this,
				context,
				this.textRenderer,
				this.x,
				this.y,
				mouseX,
				mouseY
		);
	}

	@Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
	private void void$onHeadSubSlotMouseClick(Click click, boolean doubled, CallbackInfoReturnable<Boolean> cir) {
		if (BotCursor.owns(this)) {
			cir.setReturnValue(true);
			return;
		}
		HandledScreen<?> self = (HandledScreen<?>) (Object) this;
		if (MerchantTradeOverlay.handleMouseClicked(self, click, this.x, this.y)) {
			cir.setReturnValue(true);
			return;
		}
		Slot hovered = this.getSlotAt(click.x(), click.y());
		if (InventoryHeadSubSlotOverlay.handleMouseClicked(
				self,
				click,
				this.x,
				this.y,
				hovered != null ? hovered : this.focusedSlot
		)) {
			cir.setReturnValue(true);
		}
	}

	@Inject(method = "isClickOutsideBounds", at = @At("HEAD"), cancellable = true)
	private void void$preventOutsideDropOnSubSlot(
			double mouseX,
			double mouseY,
			int left,
			int top,
			CallbackInfoReturnable<Boolean> cir
	) {
		HandledScreen<?> self = (HandledScreen<?>) (Object) this;
		if (InventoryHeadSubSlotOverlay.isPointOnSubSlotUi(self, mouseX, mouseY, left, top)
				|| MerchantTradeOverlay.isPointOnMerchantUi(self, mouseX, mouseY, left, top)) {
			cir.setReturnValue(false);
		}
	}
}
