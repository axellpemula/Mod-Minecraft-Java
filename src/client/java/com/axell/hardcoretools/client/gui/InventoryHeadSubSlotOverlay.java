package com.axell.hardcoretools.client.gui;

import java.util.ArrayList;
import java.util.List;

import com.axell.hardcoretools.HardcoreToolsMod;
import com.axell.hardcoretools.client.ClientStateSnapshot;
import com.axell.hardcoretools.feature.AdaptationFeature;
import com.axell.hardcoretools.item.HardcoreItems;
import com.axell.hardcoretools.network.HardcoreNetworking;
import com.google.gson.JsonObject;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;

/**
 * Renders and handles the dedicated Pop-out Head Sub-Slot next to the Helmet slot
 * inside {@link InventoryScreen} for equipping {@code Wheel of Adaptation} without
 * sacrificing the vanilla Helmet armor slot.
 */
public final class InventoryHeadSubSlotOverlay {
	private static final Identifier WHEEL_ICON_TEX = Identifier.of(HardcoreToolsMod.MOD_ID, "textures/gui/icons/adaptation.png");
	private static final int HELMET_SLOT_INDEX = 5;

	private InventoryHeadSubSlotOverlay() {
	}

	public static boolean isTargetScreen(HandledScreen<?> screen) {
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

	public static boolean isPointOnSubSlotUi(HandledScreen<?> screen, double mx, double my, int leftPos, int topPos) {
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
			HandledScreen<?> screen,
			DrawContext ctx,
			TextRenderer textRenderer,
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
			ItemStack displayStack = new ItemStack(HardcoreItems.WHEEL_OF_ADAPTATION);
			ctx.drawItem(displayStack, wellX + 1, wellY + 1);
		} else {
			// Subtle golden Dharma Wheel silhouette watermark when empty
			ctx.drawTexture(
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
			HandledScreen<?> screen,
			DrawContext ctx,
			TextRenderer textRenderer,
			int leftPos,
			int topPos,
			int mouseX,
			int mouseY
	) {
		if (!isTargetScreen(screen)) return;
		ScreenHandler handler = screen.getScreenHandler();
		if (handler != null && !handler.getCursorStack().isEmpty()) {
			return;
		}

		ClientStateSnapshot s = ClientStateSnapshot.INSTANCE;
		if (inRect(mouseX, mouseY, badgeX(leftPos), badgeY(topPos), 6, 14)) {
			List<Text> tip = new ArrayList<>();
			tip.add(Text.translatable("hc.java.wheel.subslot.title").formatted(Formatting.GOLD));
			tip.add(Text.translatable(s.headSubSlotOpen ? "hc.java.wheel.subslot.collapse" : "hc.java.wheel.subslot.expand")
					.formatted(Formatting.GRAY));
			ctx.drawTooltip(textRenderer, tip, mouseX, mouseY);
			return;
		}

		if (s.headSubSlotOpen && inRect(mouseX, mouseY, subBoxX(leftPos), subBoxY(topPos), 22, 22)) {
			List<Text> tip = new ArrayList<>();
			tip.add(Text.translatable("item.hardcore_tools.wheel_of_adaptation").formatted(Formatting.GOLD));
			if (s.wheelEquipped) {
				String modeName = switch (s.adaptationMode) {
					case AdaptationFeature.MODE_DEFENSE -> "Defense";
					case AdaptationFeature.MODE_ATTACK -> "Attack";
					default -> "Balance";
				};
				long adaptedCnt = s.adaptations.stream().filter(a -> a.adapted).count();
				tip.add(Text.literal("Status: ").formatted(Formatting.GRAY)
						.append(Text.literal("Equipped (Head Sub-Slot)").formatted(Formatting.GREEN)));
				tip.add(Text.literal("Mode: ").formatted(Formatting.GRAY)
						.append(Text.literal(modeName).formatted(Formatting.YELLOW))
						.append(Text.literal(" • Adapted: " + adaptedCnt + "/" + s.adaptationMaxSlots).formatted(Formatting.AQUA)));
				tip.add(Text.translatable("hc.java.wheel.subslot.unequip_hint").formatted(Formatting.DARK_GRAY));
			} else {
				tip.add(Text.translatable("hc.java.wheel.subslot.empty_desc").formatted(Formatting.GRAY));
				tip.add(Text.translatable("hc.java.wheel.subslot.equip_hint").formatted(Formatting.DARK_GRAY));
			}
			ctx.drawTooltip(textRenderer, tip, mouseX, mouseY);
		}
	}

	public static boolean handleMouseClicked(
			HandledScreen<?> screen,
			Click click,
			int leftPos,
			int topPos,
			Slot hoveredSlot
	) {
		if (!isTargetScreen(screen)) return false;
		double mx = click.x();
		double my = click.y();
		int button = click.button();
		boolean shift = click.hasShift();

		ClientStateSnapshot s = ClientStateSnapshot.INSTANCE;
		ScreenHandler handler = screen.getScreenHandler();
		ItemStack cursor = (handler != null) ? handler.getCursorStack() : ItemStack.EMPTY;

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
		if (hoveredSlot != null && hoveredSlot.id == HELMET_SLOT_INDEX) {
			if (cursor.isOf(HardcoreItems.WHEEL_OF_ADAPTATION)) {
				s.headSubSlotOpen = true;
				if (!s.wheelEquipped) {
					sendSlotClickAction(button, false);
				}
				playUiClick(1.18F);
				return true;
			}
			if (cursor.isEmpty() && (!hoveredSlot.hasStack() || button == 1)) {
				s.headSubSlotOpen = !s.headSubSlotOpen;
				playUiClick(s.headSubSlotOpen ? 1.15F : 0.92F);
				return true;
			}
		}

		// 4. Shift-Clicking a Wheel of Adaptation anywhere in Inventory -> snap into Head Sub-Slot & open!
		if (shift && (button == 0 || button == 1) && hoveredSlot != null && hoveredSlot.hasStack()) {
			if (hoveredSlot.getStack().isOf(HardcoreItems.WHEEL_OF_ADAPTATION) && !s.wheelEquipped) {
				s.headSubSlotOpen = true;
				if (ClientPlayNetworking.canSend(HardcoreNetworking.ActionC2SPayload.ID)) {
					JsonObject obj = new JsonObject();
					obj.addProperty("slot", hoveredSlot.id);
					ClientPlayNetworking.send(new HardcoreNetworking.ActionC2SPayload("wheel_shift_equip", obj.toString()));
				}
				playUiClick(1.22F);
				return true;
			}
		}

		return false;
	}

	private static void sendSlotClickAction(int button, boolean shift) {
		if (ClientPlayNetworking.canSend(HardcoreNetworking.ActionC2SPayload.ID)) {
			JsonObject obj = new JsonObject();
			obj.addProperty("button", button);
			obj.addProperty("shift", shift);
			ClientPlayNetworking.send(new HardcoreNetworking.ActionC2SPayload("wheel_slot_click", obj.toString()));
		}
	}

	private static void playUiClick(float pitch) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc != null) {
			mc.getSoundManager().play(PositionedSoundInstance.ui(SoundEvents.UI_BUTTON_CLICK, pitch));
		}
	}

	private static boolean inRect(double mx, double my, int x, int y, int w, int h) {
		return mx >= x && mx < x + w && my >= y && my < y + h;
	}
}
