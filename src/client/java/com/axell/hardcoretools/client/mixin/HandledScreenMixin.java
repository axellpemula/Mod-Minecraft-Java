package com.axell.hardcoretools.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.axell.hardcoretools.client.gui.InventoryHeadSubSlotOverlay;
import com.axell.hardcoretools.client.gui.MerchantTradeOverlay;

import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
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

	@Inject(method = "renderMain", at = @At("TAIL"))
	private void hardcoreTools$renderHeadSubSlot(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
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
	private void hardcoreTools$renderHeadSubSlotTooltip(DrawContext context, int mouseX, int mouseY, CallbackInfo ci) {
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
	private void hardcoreTools$onHeadSubSlotMouseClick(Click click, boolean doubled, CallbackInfoReturnable<Boolean> cir) {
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
	private void hardcoreTools$preventOutsideDropOnSubSlot(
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
