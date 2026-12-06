package com.axell.voidclient.client.gui;

import java.util.ArrayList;
import java.util.List;

import com.axell.voidclient.VoidMod;
import com.axell.voidclient.client.ClientStateSnapshot;
import com.axell.voidclient.feature.AdaptationFeature;
import com.axell.voidclient.item.VoidItems;
import com.axell.voidclient.network.VoidNetworking;
import com.google.gson.JsonObject;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Renders and handles the dedicated Pop-out Head Sub-Slot next to the Helmet slot
 * inside {@link InventoryScreen} for equipping {@code Wheel of Adaptation} without
 * sacrificing the vanilla Helmet armor slot.
 */
public final class InventoryHeadSubSlotOverlay {
	private static final Identifier WHEEL_ICON_TEX = Identifier.fromNamespaceAndPath(VoidMod.MOD_ID, "textures/gui/icons/adaptation.png");
	private static final int HELMET_SLOT_INDEX = 5;

	private InventoryHeadSubSlotOverlay() {
	}

	public static boolean isTargetScreen(AbstractContainerScreen<?> screen) {
		return screen instanceof InventoryScreen;
	}

	private static int badgeX(int leftPos) {
		return leftPos + 1;
	}

	private static int badgeY(int topPos) {
		return topPos + 9;
	}

	private static int subBoxX(int leftPos) {
		return Math.max(2, leftPos - 25);
	}

	private static int subBoxY(int topPos) {
		return topPos + 5;
	}

	public static boolean isPointOnSubSlotUi(AbstractContainerScreen<?> screen, double mx, double my, int leftPos, int topPos) {
		if (!isTargetScreen(screen)) return false;
		if (inRect(mx, my, badgeX(leftPos), badgeY(topPos), 6, 14)) {
			return true;
		}
		if (ClientStateSnapshot.INSTANCE.headSubSlotOpen) {
			return inRect(mx, my, subBoxX(leftPos), subBoxY(topPos), 22, 22);
		}
		return false;
	}

	public static void renderAfterSlots(
			AbstractContainerScreen<?> screen,
			GuiGraphics ctx,
			Font textRenderer,
			int leftPos,
			int topPos,
			int mouseX,
			int mouseY
	) {
		if (!isTargetScreen(screen)) return;

		ClientStateSnapshot s = ClientStateSnapshot.INSTANCE;
		boolean equipped = s.wheelEquipped;
		boolean open = s.headSubSlotOpen;

		// 1. Sleek Golden Dharma Toggle Tab along the left edge of the Helmet Slot (x+1..x+7, y+9..y+23)
		int bx = badgeX(leftPos);
		int by = badgeY(topPos);
		boolean badgeHover = inRect(mouseX, mouseY, bx, by, 6, 14);
		int badgeBg = badgeHover ? 0xF02B2214 : (equipped ? 0xE6221A0E : 0xD816171D);
		int badgeBorder = (equipped || badgeHover || open) ? 0xFFFFC94A : 0xFF6B5B3E;

		CrimsonTheme.drawRoundedRect(ctx, bx, by, 6, 14, 2.0F, badgeBg);
		CrimsonTheme.drawRoundedOutline(ctx, bx, by, 6, 14, 2.0F, 0.6F, badgeBorder);

		// Tiny indicator chevron / golden dot inside the 6x14 tab
		int dotCol = equipped ? 0xFFFFDF75 : (badgeHover ? 0xFFFFC94A : 0xFFC7B287);
		if (equipped) {
			CrimsonTheme.drawCircle(ctx, bx + 3.0F, by + 7.0F, 1.6F, 0xFFFFDF75);
		} else {
			ctx.fill(bx + 2, by + 6, bx + 4, by + 8, dotCol);
		}

		if (!open) {
			return;
		}

		// 2. Pop-out Head Sub-Slot Card (22x22) to the left of the Helmet Slot + Golden Connector Bridge
		int sx = subBoxX(leftPos);
		int sy = subBoxY(topPos);
		boolean slotHover = inRect(mouseX, mouseY, sx + 2, sy + 2, 18, 18);

		// Golden bridge linking Pop-out Sub-Slot to the Helmet Slot
		if (sx + 22 <= leftPos + 2) {
			ctx.fill(sx + 22, topPos + 14, leftPos + 2, topPos + 17, 0xCC241C10);
			ctx.fill(sx + 22, topPos + 15, leftPos + 2, topPos + 16, equipped ? 0xFFFFC94A : 0xFF8C7242);
		}

		int cardBg = equipped ? 0xF21C160E : 0xEE14151B;
		int cardBorder = slotHover ? 0xFFFFE28A : (equipped ? 0xFFFFC247 : 0xFF7D6840);
		CrimsonTheme.drawRoundedRect(ctx, sx, sy, 22, 22, 4.0F, cardBg);
		CrimsonTheme.drawRoundedOutline(ctx, sx, sy, 22, 22, 4.0F, 0.75F, cardBorder);

		// Inner 18x18 Vanilla-proportioned Slot Well
		int wellX = sx + 2;
		int wellY = sy + 2;
		ctx.fill(wellX, wellY, wellX + 18, wellY + 18, equipped ? 0xAA2E2312 : 0xAA0C0D12);
		CrimsonTheme.drawRoundedOutline(ctx, wellX, wellY, 18, 18, 2.0F, 0.5F,
				equipped ? 0x88FFB838 : 0x555E523B);

		if (equipped) {
			ItemStack displayStack = new ItemStack(VoidItems.WHEEL_OF_ADAPTATION);
			ctx.renderItem(displayStack, wellX + 1, wellY + 1);
		} else {
			// Subtle golden Dharma Wheel silhouette watermark when empty
			ctx.blit(
					RenderPipelines.GUI_TEXTURED,
					WHEEL_ICON_TEX,
					wellX + 2,
					wellY + 2,
					0.0F,
					0.0F,
					14,
					14,
					64,
					64,
					64,
					64,
					0x52FFCA58
			);
		}

		if (slotHover) {
			ctx.fill(wellX + 1, wellY + 1, wellX + 17, wellY + 17, 0x44FFF2C2);
		}
	}

	public static void renderTooltips(
			AbstractContainerScreen<?> screen,
			GuiGraphics ctx,
			Font textRenderer,
			int leftPos,
			int topPos,
			int mouseX,
			int mouseY
	) {
		if (!isTargetScreen(screen)) return;
		AbstractContainerMenu handler = screen.getMenu();
		if (handler != null && !handler.getCarried().isEmpty()) {
			return;
		}

		ClientStateSnapshot s = ClientStateSnapshot.INSTANCE;
		if (inRect(mouseX, mouseY, badgeX(leftPos), badgeY(topPos), 6, 14)) {
			List<Component> tip = new ArrayList<>();
			tip.add(Component.translatable("vc.java.wheel.subslot.title").withStyle(ChatFormatting.GOLD));
			tip.add(Component.translatable(s.headSubSlotOpen ? "vc.java.wheel.subslot.collapse" : "vc.java.wheel.subslot.expand")
					.withStyle(ChatFormatting.GRAY));
			ctx.setComponentTooltipForNextFrame(textRenderer, tip, mouseX, mouseY);
			return;
		}

		if (s.headSubSlotOpen && inRect(mouseX, mouseY, subBoxX(leftPos), subBoxY(topPos), 22, 22)) {
			List<Component> tip = new ArrayList<>();
			tip.add(Component.translatable("item.void_client.wheel_of_adaptation").withStyle(ChatFormatting.GOLD));
			if (s.wheelEquipped) {
				String modeName = switch (s.adaptationMode) {
					case AdaptationFeature.MODE_DEFENSE -> "Defense";
					case AdaptationFeature.MODE_ATTACK -> "Attack";
					default -> "Balance";
				};
				long adaptedCnt = s.adaptations.stream().filter(a -> a.adapted).count();
				tip.add(Component.literal("Status: ").withStyle(ChatFormatting.GRAY)
						.append(Component.literal("Equipped (Head Sub-Slot)").withStyle(ChatFormatting.GREEN)));
				tip.add(Component.literal("Mode: ").withStyle(ChatFormatting.GRAY)
						.append(Component.literal(modeName).withStyle(ChatFormatting.YELLOW))
						.append(Component.literal(" • Adapted: " + adaptedCnt + "/" + s.adaptationMaxSlots).withStyle(ChatFormatting.AQUA)));
				tip.add(Component.translatable("vc.java.wheel.subslot.unequip_hint").withStyle(ChatFormatting.DARK_GRAY));
			} else {
				tip.add(Component.translatable("vc.java.wheel.subslot.empty_desc").withStyle(ChatFormatting.GRAY));
				tip.add(Component.translatable("vc.java.wheel.subslot.equip_hint").withStyle(ChatFormatting.DARK_GRAY));
			}
			ctx.setComponentTooltipForNextFrame(textRenderer, tip, mouseX, mouseY);
		}
	}

	public static boolean handleMouseClicked(
			AbstractContainerScreen<?> screen,
			MouseButtonEvent click,
			int leftPos,
			int topPos,
			Slot hoveredSlot
	) {
		if (!isTargetScreen(screen)) return false;
		double mx = click.x();
		double my = click.y();
		int button = click.button();
		boolean shift = click.hasShiftDown();

		ClientStateSnapshot s = ClientStateSnapshot.INSTANCE;
		AbstractContainerMenu handler = screen.getMenu();
		ItemStack cursor = (handler != null) ? handler.getCarried() : ItemStack.EMPTY;

		// 1. Click on the Golden Dharma Toggle Tab beside Helmet Slot
		if (inRect(mx, my, badgeX(leftPos), badgeY(topPos), 6, 14)) {
			s.headSubSlotOpen = !s.headSubSlotOpen;
			playUiClick(s.headSubSlotOpen ? 1.18F : 0.92F);
			return true;
		}

		// 2. Click inside the Pop-out Head Sub-Slot
		if (s.headSubSlotOpen && inRect(mx, my, subBoxX(leftPos), subBoxY(topPos), 22, 22)) {
			if (button == 0 || button == 1) {
				sendSlotClickAction(button, shift);
				playUiClick(1.08F);
			}
			return true;
		}

		// 3. Direct click on the Helmet Slot (index 5 at x+8, y+8):
		//    - Holding Wheel of Adaptation on cursor -> open Head Sub-Slot AND equip directly!
		//    - Empty cursor & (empty Helmet slot OR Right-Click) -> toggle Pop-out Head Sub-Slot!
		if (hoveredSlot != null && hoveredSlot.index == HELMET_SLOT_INDEX) {
			if (cursor.is(VoidItems.WHEEL_OF_ADAPTATION)) {
				s.headSubSlotOpen = true;
				if (!s.wheelEquipped) {
					sendSlotClickAction(button, false);
				}
				playUiClick(1.18F);
				return true;
			}
			if (cursor.isEmpty() && (!hoveredSlot.hasItem() || button == 1)) {
				s.headSubSlotOpen = !s.headSubSlotOpen;
				playUiClick(s.headSubSlotOpen ? 1.15F : 0.92F);
				return true;
			}
		}

		// 4. Shift-Clicking a Wheel of Adaptation anywhere in Inventory -> snap into Head Sub-Slot & open!
		if (shift && (button == 0 || button == 1) && hoveredSlot != null && hoveredSlot.hasItem()) {
			if (hoveredSlot.getItem().is(VoidItems.WHEEL_OF_ADAPTATION) && !s.wheelEquipped) {
				s.headSubSlotOpen = true;
				if (ClientPlayNetworking.canSend(VoidNetworking.ActionC2SPayload.ID)) {
					JsonObject obj = new JsonObject();
					obj.addProperty("slot", hoveredSlot.index);
					ClientPlayNetworking.send(new VoidNetworking.ActionC2SPayload("wheel_shift_equip", obj.toString()));
				}
				playUiClick(1.22F);
				return true;
			}
		}

		return false;
	}

	private static void sendSlotClickAction(int button, boolean shift) {
		if (ClientPlayNetworking.canSend(VoidNetworking.ActionC2SPayload.ID)) {
			JsonObject obj = new JsonObject();
			obj.addProperty("button", button);
			obj.addProperty("shift", shift);
			ClientPlayNetworking.send(new VoidNetworking.ActionC2SPayload("wheel_slot_click", obj.toString()));
		}
	}

	private static void playUiClick(float pitch) {
		Minecraft mc = Minecraft.getInstance();
		if (mc != null) {
			mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, pitch));
		}
	}

	private static boolean inRect(double mx, double my, int x, int y, int w, int h) {
		return mx >= x && mx < x + w && my >= y && my < y + h;
	}
}
