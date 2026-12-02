package com.axell.hardcoretools.client.gui;

import com.axell.hardcoretools.HardcoreToolsMod;
import com.axell.hardcoretools.client.ClientStateSnapshot;
import com.axell.hardcoretools.feature.MerchantFeature;
import com.axell.hardcoretools.network.HardcoreNetworking;
import com.google.gson.JsonObject;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.screen.ingame.MerchantScreen;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Identifier;

/**
 * Renders the Void Sovereign "Merchant Decree" quick-control dock alongside
 * vanilla {@link MerchantScreen} for 1-click live Reroll, Restock, 1-Emerald
 * Discount, Master Lv.5 promotion, Enchanted Book Sniping, and Job switching.
 */
public final class MerchantTradeOverlay {
	private static final Identifier MERCHANT_ICON =
			Identifier.of(HardcoreToolsMod.MOD_ID, "textures/gui/icons/merchant.png");

	private static final int VANILLA_MERCHANT_W = 276;
	private static final int PANEL_W = 92;
	private static final int PANEL_H = 166;

	public record BookPreset(String id, String shortLabel) {
	}

	public static final BookPreset[] BOOK_PRESETS = {
			new BookPreset("minecraft:mending", "Mending"),
			new BookPreset("minecraft:unbreaking", "Unbreak III"),
			new BookPreset("minecraft:efficiency", "Effic. V"),
			new BookPreset("minecraft:protection", "Protect IV"),
			new BookPreset("minecraft:sharpness", "Sharp V"),
			new BookPreset("minecraft:fortune", "Fortune III"),
			new BookPreset("minecraft:silk_touch", "Silk Touch"),
			new BookPreset("minecraft:looting", "Looting III"),
			new BookPreset("minecraft:power", "Power V"),
			new BookPreset("minecraft:feather_falling", "Feather IV")
	};

	private MerchantTradeOverlay() {
	}

	public static boolean isTargetScreen(HandledScreen<?> screen) {
		return ClientStateSnapshot.INSTANCE.serverModSynced && (screen instanceof MerchantScreen);
	}

	private static int panelX(HandledScreen<?> screen, int leftPos) {
		int rightSide = leftPos + VANILLA_MERCHANT_W + 4;
		if (rightSide + PANEL_W + 2 <= screen.width) {
			return rightSide;
		}
		if (leftPos - PANEL_W - 4 >= 2) {
			return leftPos - PANEL_W - 4;
		}
		return Math.max(2, screen.width - PANEL_W - 2);
	}

	private static int panelY(int topPos) {
		return topPos;
	}

	public static boolean isPointOnMerchantUi(HandledScreen<?> screen, double mx, double my, int leftPos, int topPos) {
		if (!isTargetScreen(screen)) {
			return false;
		}
		int px = panelX(screen, leftPos);
		int py = panelY(topPos);
		return inRect(mx, my, px, py, PANEL_W, PANEL_H);
	}

	public static void renderAfterSlots(
			HandledScreen<?> screen,
			DrawContext ctx,
			TextRenderer tr,
			int leftPos,
			int topPos,
			int mouseX,
			int mouseY
	) {
		if (!isTargetScreen(screen)) {
			return;
		}
		ClientStateSnapshot s = ClientStateSnapshot.INSTANCE;
		if (CrimsonTheme.getActiveThemeIndex() != s.uiTheme) {
			CrimsonTheme.applyTheme(s.uiTheme);
		}

		int px = panelX(screen, leftPos);
		int py = panelY(topPos);
		int ix = px + 5;
		int iw = PANEL_W - 10;

		CrimsonTheme.drawRoundedRect(ctx, px, py, PANEL_W, PANEL_H, 6.0F, CrimsonTheme.withAlpha(CrimsonTheme.BG_WINDOW, 236));
		CrimsonTheme.drawRoundedOutline(ctx, px, py, PANEL_W, PANEL_H, 6.0F, 0.7F, CrimsonTheme.withAlpha(CrimsonTheme.EMERALD, 175));

		// Header
		ctx.drawTexture(RenderPipelines.GUI_TEXTURED, MERCHANT_ICON, px + 6, py + 4, 0.0F, 0.0F, 12, 12, 64, 64, 64, 64);
		ctx.getMatrices().pushMatrix();
		ctx.getMatrices().translate(px + 21, py + 6.5F);
		ctx.getMatrices().scale(0.80F, 0.80F);
		ctx.drawTextWithShadow(tr, "DECREE", 0, 0, CrimsonTheme.EMERALD);
		ctx.getMatrices().popMatrix();

		// 4 Quick Action Buttons
		drawCompactBtn(ctx, tr, ix, py + 20, iw, 15, "🎲 Reroll", 0xFF6D28D9, inRect(mouseX, mouseY, ix, py + 20, iw, 15));
		drawCompactBtn(ctx, tr, ix, py + 37, iw, 15, "🔄 Restock", 0xFF0F766E, inRect(mouseX, mouseY, ix, py + 37, iw, 15));
		drawCompactBtn(ctx, tr, ix, py + 54, iw, 15, "💎 1-Emerald", 0xFF059669, inRect(mouseX, mouseY, ix, py + 54, iw, 15));
		drawCompactBtn(ctx, tr, ix, py + 71, iw, 15, "⬆ Master Lv.5", 0xFFB45309, inRect(mouseX, mouseY, ix, py + 71, iw, 15));

		// Book Sniper Selector + Button
		int bookIdx = Math.floorMod(s.merchantBookIdx, BOOK_PRESETS.length);
		drawCyclerRow(ctx, tr, ix, py + 90, iw, 14, BOOK_PRESETS[bookIdx].shortLabel(), mouseX, mouseY);
		drawCompactBtn(ctx, tr, ix, py + 106, iw, 15, "🎯 Snipe Book", 0xFF2563EB, inRect(mouseX, mouseY, ix, py + 106, iw, 15));

		// Profession Selector + Button
		int profIdx = Math.floorMod(s.merchantProfIdx, MerchantFeature.PROFESSIONS.length);
		String profLabel = MerchantFeature.formatProfessionName(MerchantFeature.PROFESSIONS[profIdx]);
		drawCyclerRow(ctx, tr, ix, py + 125, iw, 14, profLabel, mouseX, mouseY);
		drawCompactBtn(ctx, tr, ix, py + 141, iw, 15, "⚒ Apply Job", 0xFF475569, inRect(mouseX, mouseY, ix, py + 141, iw, 15));
	}

	public static boolean handleMouseClicked(
			HandledScreen<?> screen,
			Click click,
			int leftPos,
			int topPos
	) {
		if (!isTargetScreen(screen) || click.button() != 0) {
			return false;
		}
		double mx = click.x();
		double my = click.y();
		int px = panelX(screen, leftPos);
		int py = panelY(topPos);
		if (!inRect(mx, my, px, py, PANEL_W, PANEL_H)) {
			return false;
		}

		ClientStateSnapshot s = ClientStateSnapshot.INSTANCE;
		int ix = px + 5;
		int iw = PANEL_W - 10;

		if (inRect(mx, my, ix, py + 20, iw, 15)) {
			playClick(1.15F);
			sendAction("merchant_reroll", new JsonObject());
			return true;
		}
		if (inRect(mx, my, ix, py + 37, iw, 15)) {
			playClick(1.15F);
			sendAction("merchant_restock", new JsonObject());
			return true;
		}
		if (inRect(mx, my, ix, py + 54, iw, 15)) {
			playClick(1.22F);
			sendAction("merchant_discount", new JsonObject());
			return true;
		}
		if (inRect(mx, my, ix, py + 71, iw, 15)) {
			playClick(1.20F);
			sendAction("merchant_max_level", new JsonObject());
			return true;
		}

		// Book Sniper cycler
		if (inRect(mx, my, ix, py + 90, 14, 14)) {
			playClick(1.05F);
			s.merchantBookIdx = Math.floorMod(s.merchantBookIdx - 1, BOOK_PRESETS.length);
			return true;
		}
		if (inRect(mx, my, ix + iw - 14, py + 90, 14, 14) || inRect(mx, my, ix + 14, py + 90, iw - 28, 14)) {
			playClick(1.08F);
			s.merchantBookIdx = Math.floorMod(s.merchantBookIdx + 1, BOOK_PRESETS.length);
			return true;
		}
		if (inRect(mx, my, ix, py + 106, iw, 15)) {
			playClick(1.26F);
			int bookIdx = Math.floorMod(s.merchantBookIdx, BOOK_PRESETS.length);
			JsonObject o = new JsonObject();
			o.addProperty("enchantId", BOOK_PRESETS[bookIdx].id());
			sendAction("merchant_snipe_book", o);
			return true;
		}

		// Profession cycler
		if (inRect(mx, my, ix, py + 125, 14, 14)) {
			playClick(1.05F);
			s.merchantProfIdx = Math.floorMod(s.merchantProfIdx - 1, MerchantFeature.PROFESSIONS.length);
			return true;
		}
		if (inRect(mx, my, ix + iw - 14, py + 125, 14, 14) || inRect(mx, my, ix + 14, py + 125, iw - 28, 14)) {
			playClick(1.08F);
			s.merchantProfIdx = Math.floorMod(s.merchantProfIdx + 1, MerchantFeature.PROFESSIONS.length);
			return true;
		}
		if (inRect(mx, my, ix, py + 141, iw, 15)) {
			playClick(1.18F);
			int profIdx = Math.floorMod(s.merchantProfIdx, MerchantFeature.PROFESSIONS.length);
			JsonObject o = new JsonObject();
			o.addProperty("profession", MerchantFeature.PROFESSIONS[profIdx]);
			sendAction("merchant_set_profession", o);
			return true;
		}

		return true;
	}

	private static void drawCompactBtn(DrawContext ctx, TextRenderer tr, int x, int y, int w, int h, String label, int color, boolean hov) {
		int fill = hov ? CrimsonTheme.brighten(color, 26) : CrimsonTheme.withAlpha(color, 215);
		CrimsonTheme.drawRoundedRect(ctx, x, y, w, h, 3.5F, fill);
		CrimsonTheme.drawRoundedOutline(ctx, x, y, w, h, 3.5F, 0.55F,
				hov ? 0xFFFFFFFF : CrimsonTheme.withAlpha(CrimsonTheme.brighten(color, 38), 175));
		ctx.getMatrices().pushMatrix();
		float sc = 0.74F;
		float tw = tr.getWidth(label) * sc;
		ctx.getMatrices().translate(x + (w - tw) * 0.5F, y + (h - 8 * sc) * 0.5F + 0.5F);
		ctx.getMatrices().scale(sc, sc);
		ctx.drawTextWithShadow(tr, label, 0, 0, 0xFFFFFFFF);
		ctx.getMatrices().popMatrix();
	}

	private static void drawCyclerRow(DrawContext ctx, TextRenderer tr, int x, int y, int w, int h, String text, int mx, int my) {
		CrimsonTheme.drawRoundedRect(ctx, x, y, w, h, 3.0F, CrimsonTheme.BG_INPUT);
		CrimsonTheme.drawRoundedOutline(ctx, x, y, w, h, 3.0F, 0.5F, CrimsonTheme.BORDER_SUBTLE);

		boolean hovL = inRect(mx, my, x, y, 14, h);
		boolean hovR = inRect(mx, my, x + w - 14, y, 14, h);
		ctx.getMatrices().pushMatrix();
		float sc = 0.72F;
		ctx.getMatrices().translate(x + 4.0F, y + 3.5F);
		ctx.getMatrices().scale(sc, sc);
		ctx.drawTextWithShadow(tr, "◀", 0, 0, hovL ? 0xFFFFFFFF : CrimsonTheme.TEXT_SECONDARY);
		ctx.getMatrices().popMatrix();

		ctx.getMatrices().pushMatrix();
		ctx.getMatrices().translate(x + w - 9.5F, y + 3.5F);
		ctx.getMatrices().scale(sc, sc);
		ctx.drawTextWithShadow(tr, "▶", 0, 0, hovR ? 0xFFFFFFFF : CrimsonTheme.TEXT_SECONDARY);
		ctx.getMatrices().popMatrix();

		ctx.getMatrices().pushMatrix();
		float tw = tr.getWidth(text) * sc;
		ctx.getMatrices().translate(x + (w - tw) * 0.5F, y + 3.5F);
		ctx.getMatrices().scale(sc, sc);
		ctx.drawTextWithShadow(tr, text, 0, 0, CrimsonTheme.TEXT_PRIMARY);
		ctx.getMatrices().popMatrix();
	}

	private static void playClick(float pitch) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc != null) {
			mc.getSoundManager().play(PositionedSoundInstance.ui(SoundEvents.UI_BUTTON_CLICK, pitch));
		}
	}

	private static void sendAction(String action, JsonObject obj) {
		if (ClientPlayNetworking.canSend(HardcoreNetworking.ActionC2SPayload.ID)) {
			ClientPlayNetworking.send(new HardcoreNetworking.ActionC2SPayload(action, obj.toString()));
		}
	}

	private static boolean inRect(double mx, double my, int x, int y, int w, int h) {
		return mx >= x && mx < x + w && my >= y && my < y + h;
	}
}
