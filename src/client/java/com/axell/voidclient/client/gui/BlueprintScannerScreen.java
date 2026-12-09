package com.axell.voidclient.client.gui;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.axell.voidclient.VoidMod;
import com.axell.voidclient.builder.HouseBuilderCatalog.StructureEntry;
import com.axell.voidclient.builder.HouseBuilderCatalog;
import com.axell.voidclient.client.ClientStateSnapshot;
import com.axell.voidclient.client.compat.GuiCompat;
import com.axell.voidclient.item.VoidItems;
import com.axell.voidclient.network.VoidNetworking;
import com.google.gson.JsonObject;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;

/**
 * Dedicated Architectural Blueprint Scanner Screen for capturing Pos 1, Pos 2,
 * and Entrance Markers and saving persistent cross-world Custom Blueprints.
 */
public class BlueprintScannerScreen extends Screen {
	private static boolean langIndonesian = false;

	private record ClickZone(int x, int y, int w, int h, Runnable action) {
		boolean contains(double mx, double my) {
			return mx >= x && mx < x + w && my >= y && my < y + h;
		}
	}

	private int panelX, panelY, panelW, panelH;
	private final int headerH = 32;
	private int leftW;

	private EditBox nameInput;
	private String blueprintName = "";
	private double listScroll = 0.0;
	private double targetListScroll = 0.0;
	private double maxListScroll = 0.0;
	private long lastFrameNs = System.nanoTime();

	private final List<ClickZone> clickZones = new ArrayList<>();

	public BlueprintScannerScreen() {
		super(Component.literal("Blueprint Scanner"));
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void renderBackground(GuiGraphics context, int mouseX, int mouseY, float delta) {
		if (this.minecraft != null && this.minecraft.level != null) {
			try {
				this.renderBlurredBackground(context);
			} catch (Exception ignored) {
			}
		}
		int topTint = CrimsonTheme.withAlpha(CrimsonTheme.BG_WINDOW, 132);
		int botTint = CrimsonTheme.withAlpha(CrimsonTheme.BG_HEADER_TOP, 168);
		context.fillGradient(0, 0, this.width, this.height, topTint, botTint);
	}

	@Override
	protected void init() {
		CrimsonTheme.applyTheme(ClientStateSnapshot.INSTANCE.uiTheme);
		this.panelW = Math.max(372, Math.min(540, this.width - 18));
		this.panelH = Math.max(222, Math.min(286, this.height - 16));
		this.panelX = (this.width - this.panelW) / 2;
		this.panelY = (this.height - this.panelH) / 2;
		this.leftW = Math.round(this.panelW * 0.50F);

		int nx = this.panelX + 14;
		int ny = this.panelY + this.panelH - 52;
		int nw = Math.max(80, this.leftW - 28);

		this.nameInput = new EditBox(this.font, nx, ny, nw, 12, Component.literal("Blueprint Name"));
		this.nameInput.setMaxLength(42);
		this.nameInput.setBordered(false);
		this.nameInput.setTextColor(CrimsonTheme.TEXT_PRIMARY);
		this.nameInput.setHint(nameHint());
		this.nameInput.setValue(this.blueprintName);
		this.nameInput.setResponder(val -> this.blueprintName = val == null ? "" : val);
		this.addWidget(this.nameInput);
	}

	@Override
	public void render(GuiGraphics ctx, int mouseX, int mouseY, float delta) {
		this.renderBackground(ctx, mouseX, mouseY, delta);
		this.clickZones.clear();

		long nowNs = System.nanoTime();
		float dt = Math.min(0.05F, Math.max(0.0F, (nowNs - this.lastFrameNs) / 1_000_000_000.0F));
		this.lastFrameNs = nowNs;
		double lerp = 1.0 - Math.exp(-dt * 22.0);
		this.targetListScroll = Math.max(0.0, Math.min(this.maxListScroll, this.targetListScroll));
		this.listScroll += (this.targetListScroll - this.listScroll) * lerp;

		ClientStateSnapshot s = ClientStateSnapshot.INSTANCE;
		if (CrimsonTheme.getActiveThemeIndex() != s.uiTheme) {
			CrimsonTheme.applyTheme(s.uiTheme);
			applyInputTheme();
		}

		try {
			CrimsonTheme.drawPanel(ctx, panelX, panelY, panelW, panelH);

			// Header Bar
			CrimsonTheme.drawRoundedGradient(ctx, panelX + 1, panelY + 1, panelW - 2, headerH - 1, 7.0F,
					CrimsonTheme.BG_HEADER_TOP, CrimsonTheme.BG_HEADER_BOT);
			ctx.fillGradient(panelX + 2, panelY + headerH, panelX + panelW - 2, panelY + headerH + 1,
					CrimsonTheme.withAlpha(CrimsonTheme.BORDER_OUTER, 200),
					CrimsonTheme.withAlpha(CrimsonTheme.BORDER_SUBTLE, 140));

			CrimsonTheme.drawCircle(ctx, panelX + 18, panelY + 16, 10.5F, CrimsonTheme.withAlpha(CrimsonTheme.CRIMSON_BRIGHT, 40));
			ctx.renderItem(new ItemStack(VoidItems.BLUEPRINT_SCANNER), panelX + 10, panelY + 8);

			String title = "BLUEPRINT SCANNER";
			String sub = langIndonesian ? "Maks 64x64x64 · Lintas-Dunia" : "Max 64x64x64 · Cross-World";
			ctx.drawString(this.font, title, panelX + 33, panelY + 7, CrimsonTheme.TEXT_PRIMARY);
			ctx.drawString(this.font, sub, panelX + 33, panelY + 18, CrimsonTheme.TEXT_MUTED);

			// Header Right Buttons: [Builder] [EN/ID] [✕]
			int closeX = panelX + panelW - 24;
			int btnY = panelY + 7;
			CrimsonTheme.drawSubtleButton(ctx, this.font, closeX, btnY, 18, 18, "✕", false,
					inRect(mouseX, mouseY, closeX, btnY, 18, 18));
			clickZones.add(new ClickZone(closeX, btnY, 18, 18, this::onClose));

			int langW = 28;
			int langX = closeX - 4 - langW;
			CrimsonTheme.drawSubtleButton(ctx, this.font, langX, btnY, langW, 18,
					langIndonesian ? "ID" : "EN", langIndonesian, inRect(mouseX, mouseY, langX, btnY, langW, 18));
			clickZones.add(new ClickZone(langX, btnY, langW, 18, () -> {
				langIndonesian = !langIndonesian;
				if (this.nameInput != null) {
					this.nameInput.setHint(nameHint());
				}
			}));

			String studioLbl = "Builder";
			int studioW = this.font.width(studioLbl) + 14;
			int studioX = langX - 4 - studioW;
			CrimsonTheme.drawButton(ctx, this.font, studioX, btnY, studioW, 18, studioLbl, CrimsonTheme.CRIMSON,
					inRect(mouseX, mouseY, studioX, btnY, studioW, 18));
			clickZones.add(new ClickZone(studioX, btnY, studioW, 18, () -> {
				s.builderInspectMode = false;
				s.builderCategoryIdx = 5; // Custom category tab!
				if (this.minecraft != null) {
					this.minecraft.setScreen(new BuilderWandScreen());
				}
			}));

			// Vertical Divider
			int divX = panelX + leftW;
			ctx.fill(divX, panelY + headerH + 2, divX + 1, panelY + panelH - 3,
					CrimsonTheme.withAlpha(CrimsonTheme.BORDER_SUBTLE, 175));

			renderLeftCapturePane(ctx, s, mouseX, mouseY, delta);
			renderRightCustomLibrary(ctx, s, mouseX, mouseY);
			renderToastBanner(ctx, s);
		} catch (Throwable t) {
			VoidMod.LOGGER.error("Error rendering BlueprintScannerScreen", t);
		}
	}

	private void renderLeftCapturePane(GuiGraphics ctx, ClientStateSnapshot s, int mx, int my, float delta) {
		int lx = panelX + 8;
		int lw = leftW - 14;
		int curY = panelY + headerH + 6;

		CrimsonTheme.drawSectionHeader(ctx, this.font, lx, curY, lw,
				langIndonesian ? "SELEKSI" : "SELECTION");
		curY += 16;

		// Pos 1 Card (Cyan)
		String p1Val = s.builderScanHasPos1
				? (s.builderScanX1 + ", " + s.builderScanY1 + ", " + s.builderScanZ1)
				: (langIndonesian ? "Klik Kiri Blok" : "L-Click Block");
		curY = drawMarkerRow(ctx, lx, curY, lw, "Pos 1", p1Val, 0xFF2AE4FF, s.builderScanHasPos1,
				mx, my, () -> sendAction("scanner_set_pos1_here", new JsonObject()));

		// Pos 2 Card (Violet)
		String p2Val = s.builderScanHasPos2
				? (s.builderScanX2 + ", " + s.builderScanY2 + ", " + s.builderScanZ2)
				: (langIndonesian ? "Klik Kanan Blok" : "R-Click Block");
		curY = drawMarkerRow(ctx, lx, curY, lw, "Pos 2", p2Val, 0xFFC068FF, s.builderScanHasPos2,
				mx, my, () -> sendAction("scanner_set_pos2_here", new JsonObject()));

		// Entrance Card (Gold)
		String entVal = s.builderScanHasEntrance
				? (s.builderScanEx + ", " + s.builderScanEy + ", " + s.builderScanEz
				+ " · " + s.builderScanFacing.toUpperCase(Locale.ROOT))
				: (langIndonesian ? "Otomatis (Jongkok+Kanan)" : "Auto (Sneak+R-Click)");
		curY = drawMarkerRow(ctx, lx, curY, lw, langIndonesian ? "Pintu" : "Entrance", entVal, 0xFFFFCC40,
				s.builderScanHasEntrance, mx, my,
				() -> sendAction("scanner_set_entrance_here", new JsonObject()));

		// Volume Status + Clear Button Row
		int clrW = 54;
		int volW = lw - clrW - 4;
		boolean bothSet = s.builderScanHasPos1 && s.builderScanHasPos2;
		int sx = bothSet ? Math.abs(s.builderScanX2 - s.builderScanX1) + 1 : 0;
		int sy = bothSet ? Math.abs(s.builderScanY2 - s.builderScanY1) + 1 : 0;
		int sz = bothSet ? Math.abs(s.builderScanZ2 - s.builderScanZ1) + 1 : 0;
		boolean sizeOk = bothSet && sx <= 64 && sy <= 64 && sz <= 64;

		String volTxt = bothSet
				? ((langIndonesian ? "Ukuran: " : "Size: ") + sx + "x" + sy + "x" + sz + (sizeOk ? "" : " (>64!)"))
				: (langIndonesian ? "Pilih Pos 1 & 2" : "Set Pos 1 & 2");
		int volCol = !bothSet ? CrimsonTheme.TEXT_MUTED : (sizeOk ? 0xFF23D17B : 0xFFFF5C77);

		CrimsonTheme.drawRoundedRect(ctx, lx, curY, volW, 16, 4.0F, CrimsonTheme.withAlpha(CrimsonTheme.BG_CARD, 210));
		CrimsonTheme.drawRoundedOutline(ctx, lx, curY, volW, 16, 4.0F, 0.5F,
				bothSet ? CrimsonTheme.withAlpha(volCol, 150) : CrimsonTheme.BORDER_SUBTLE);
		ctx.drawString(this.font, trimToWidth(volTxt, volW - 10), lx + 6, curY + 4, volCol);

		String clrLbl = langIndonesian ? "Reset" : "Clear";
		CrimsonTheme.drawSubtleButton(ctx, this.font, lx + volW + 4, curY, clrW, 16, clrLbl, false,
				inRect(mx, my, lx + volW + 4, curY, clrW, 16));
		clickZones.add(new ClickZone(lx + volW + 4, curY, clrW, 16,
				() -> sendAction("scanner_clear", new JsonObject())));

		// Bottom Sticky Name Input + Save Button
		int saveY = panelY + panelH - 25;
		int inputBoxY = saveY - 22;

		CrimsonTheme.drawRoundedRect(ctx, lx, inputBoxY, lw, 18, 4.5F, CrimsonTheme.BG_INPUT);
		CrimsonTheme.drawRoundedOutline(ctx, lx, inputBoxY, lw, 18, 4.5F, 0.55F,
				(nameInput != null && nameInput.isFocused()) ? CrimsonTheme.CRIMSON_BRIGHT : CrimsonTheme.BORDER_SUBTLE);
		ctx.drawString(this.font, "✎", lx + 5, inputBoxY + 5, CrimsonTheme.TEXT_MUTED);
		if (this.nameInput != null) {
			this.nameInput.setX(lx + 16);
			this.nameInput.setY(inputBoxY + 5);
			this.nameInput.setWidth(Math.max(60, lw - 22));
			this.nameInput.render(ctx, mx, my, delta);
		}

		String saveLbl = langIndonesian ? "💾 Simpan" : "💾 Save Blueprint";
		int saveColor = sizeOk ? CrimsonTheme.EMERALD : 0xFF2A3342;
		CrimsonTheme.drawButton(ctx, this.font, lx, saveY, lw, 19, saveLbl, saveColor,
				inRect(mx, my, lx, saveY, lw, 19));
		clickZones.add(new ClickZone(lx, saveY, lw, 19, () -> {
			JsonObject o = new JsonObject();
			o.addProperty("name", this.blueprintName == null ? "" : this.blueprintName.trim());
			sendAction("scanner_save_blueprint", o);
		}));
	}

	private int drawMarkerRow(GuiGraphics ctx, int x, int y, int w, String badge, String val, int accent,
							  boolean set, int mx, int my, Runnable onHere) {
		int rowH = 22;
		CrimsonTheme.drawRoundedRect(ctx, x, y, w, rowH, 4.5F, CrimsonTheme.BG_CARD);
		CrimsonTheme.drawRoundedOutline(ctx, x, y, w, rowH, 4.5F, 0.5F,
				set ? CrimsonTheme.withAlpha(accent, 145) : CrimsonTheme.BORDER_SUBTLE);
		CrimsonTheme.drawRoundedRect(ctx, x + 2, y + 4, 2.5F, rowH - 8, 1.2F, accent);

		int hereW = 38;
		int textMaxW = w - hereW - 16;
		ctx.drawString(this.font, badge, x + 8, y + 3, accent);

		GuiCompat.push(ctx);
		GuiCompat.translate(ctx, x + 8, y + 13.0F);
		GuiCompat.scale(ctx, 0.76F, 0.76F);
		ctx.drawString(this.font, trimToWidth(val, Math.round(textMaxW / 0.76F)),
				0, 0, set ? CrimsonTheme.TEXT_PRIMARY : CrimsonTheme.TEXT_MUTED);
		GuiCompat.pop(ctx);

		int hx = x + w - hereW - 4;
		int hy = y + 3;
		String hereLbl = langIndonesian ? "Disini" : "Here";
		CrimsonTheme.drawSubtleButton(ctx, this.font, hx, hy, hereW, 16, hereLbl, false,
				inRect(mx, my, hx, hy, hereW, 16));
		clickZones.add(new ClickZone(hx, hy, hereW, 16, onHere));
		return y + rowH + 4;
	}

	private void renderRightCustomLibrary(GuiGraphics ctx, ClientStateSnapshot s, int mx, int my) {
		int rx = panelX + leftW + 7;
		int rw = panelW - leftW - 14;
		int topY = panelY + headerH + 6;

		List<StructureEntry> customs = HouseBuilderCatalog.getCustomEntries();
		CrimsonTheme.drawSectionHeader(ctx, this.font, rx, topY, rw,
				(langIndonesian ? "KUSTOM · " : "CUSTOM · ") + customs.size());

		int listTop = topY + 16;
		int listBot = panelY + panelH - 28;
		int listH = Math.max(36, listBot - listTop);

		int rowH = 28;
		int rowStep = 31;
		int totalH = customs.size() * rowStep + 4;
		this.maxListScroll = Math.max(0.0, totalH - listH);

		if (rw > 4 && listBot > listTop) {
			ctx.enableScissor(rx - 1, listTop, rx + rw + 1, listBot);
			int curY = listTop - (int) Math.round(this.listScroll);

			if (customs.isEmpty()) {
				String empty1 = langIndonesian ? "Belum ada blueprint." : "No custom blueprints.";
				ctx.drawString(this.font, empty1,
						rx + (rw - this.font.width(empty1)) / 2, listTop + 22, CrimsonTheme.TEXT_MUTED);
			}

			for (StructureEntry e : customs) {
				if (curY + rowH > listTop && curY < listBot) {
					boolean selected = e.id.equals(s.builderStructureId);
					CrimsonTheme.drawRoundedRect(ctx, rx, curY, rw, rowH, 4.5F,
							selected ? CrimsonTheme.withAlpha(CrimsonTheme.CRIMSON, 54) : CrimsonTheme.BG_CARD);
					CrimsonTheme.drawRoundedOutline(ctx, rx, curY, rw, rowH, 4.5F, 0.55F,
							selected ? CrimsonTheme.CRIMSON_BRIGHT : CrimsonTheme.BORDER_SUBTLE);

					int delW = 18;
					int useW = 42;
					int textW = rw - delW - useW - 18;

					ctx.drawString(this.font, trimToWidth(e.nameEn, textW),
							rx + 7, curY + 5, CrimsonTheme.TEXT_PRIMARY);
					String meta = e.sizeX + "x" + e.sizeY + "x" + e.sizeZ + " · " + e.solidBlockCount + " blk";
					GuiCompat.push(ctx);
					GuiCompat.translate(ctx, rx + 7, curY + 16.5F);
					GuiCompat.scale(ctx, 0.76F, 0.76F);
					ctx.drawString(this.font, meta, 0, 0, CrimsonTheme.TEXT_SECONDARY);
					GuiCompat.pop(ctx);

					int delX = rx + rw - delW - 4;
					int useX = delX - useW - 3;
					int by = curY + 5;

					String useLbl = langIndonesian ? "Pakai" : "Build";
					CrimsonTheme.drawButton(ctx, this.font, useX, by, useW, 18, useLbl, CrimsonTheme.EMERALD,
							my >= listTop && my < listBot && inRect(mx, my, useX, by, useW, 18));
					CrimsonTheme.drawSubtleButton(ctx, this.font, delX, by, delW, 18, "🗑", false,
							my >= listTop && my < listBot && inRect(mx, my, delX, by, delW, 18));

					final String targetId = e.id;
					addClippedClick(useX, by, useW, 18, listTop, listBot, () -> {
						s.builderStructureId = targetId;
						s.builderCategoryIdx = 5;
						s.builderInspectMode = false;
						JsonObject o = new JsonObject();
						o.addProperty("id", targetId);
						sendAction("builder_select_structure", o);
						if (this.minecraft != null) {
							this.minecraft.setScreen(new BuilderWandScreen());
						}
					});
					addClippedClick(delX, by, delW, 18, listTop, listBot, () -> {
						JsonObject o = new JsonObject();
						o.addProperty("id", targetId);
						sendAction("scanner_delete_blueprint", o);
					});
				}
				curY += rowStep;
			}
			ctx.disableScissor();
		}

		// Bottom Right: Claim Tools Row
		int botY = panelY + panelH - 25;
		int half = (rw - 4) / 2;
		String getScanLbl = "📐 +Scanner";
		String getWandLbl = s.builderHasWand ? "🪄 Builder" : "🪄 +Wand";

		CrimsonTheme.drawSubtleButton(ctx, this.font, rx, botY, half, 19, getScanLbl, !s.builderHasScanner,
				inRect(mx, my, rx, botY, half, 19));
		clickZones.add(new ClickZone(rx, botY, half, 19,
				() -> sendAction("builder_claim_scanner", new JsonObject())));

		CrimsonTheme.drawSubtleButton(ctx, this.font, rx + half + 4, botY, rw - half - 4, 19, getWandLbl,
				!s.builderHasWand, inRect(mx, my, rx + half + 4, botY, rw - half - 4, 19));
		clickZones.add(new ClickZone(rx + half + 4, botY, rw - half - 4, 19, () -> {
			if (!s.builderHasWand) {
				sendAction("builder_claim_wand", new JsonObject());
			} else if (this.minecraft != null) {
				s.builderInspectMode = false;
				this.minecraft.setScreen(new BuilderWandScreen());
			}
		}));
	}

	private void renderToastBanner(GuiGraphics ctx, ClientStateSnapshot s) {
		long rem = s.toastExpireMs - System.currentTimeMillis();
		if (rem <= 0L || s.toastText == null || s.toastText.isEmpty()) {
			return;
		}
		float alpha = Math.min(1.0F, rem / 320.0F);
		int a = Math.round(alpha * 235.0F);
		int tw = this.font.width(s.toastText) + 22;
		int tx = (this.width - tw) / 2;
		int ty = Math.max(4, panelY - 21);
		int border = s.toastOk ? CrimsonTheme.withAlpha(CrimsonTheme.EMERALD, a) : CrimsonTheme.withAlpha(CrimsonTheme.CRIMSON_BRIGHT, a);
		CrimsonTheme.drawRoundedRect(ctx, tx, ty, tw, 17, 5.0F, CrimsonTheme.withAlpha(CrimsonTheme.BG_WINDOW, a));
		CrimsonTheme.drawRoundedOutline(ctx, tx, ty, tw, 17, 5.0F, 0.6F, border);
		ctx.drawString(this.font, s.toastText, tx + 11, ty + 4,
				CrimsonTheme.withAlpha(CrimsonTheme.TEXT_PRIMARY, a));
	}

	private void addClippedClick(int x, int y, int w, int h, int clipTop, int clipBot, Runnable action) {
		if (y + h <= clipTop || y >= clipBot) return;
		int cy1 = Math.max(clipTop, y);
		int cy2 = Math.min(clipBot, y + h);
		if (cy2 > cy1) {
			clickZones.add(new ClickZone(x, cy1, w, cy2 - cy1, action));
		}
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent click, boolean doubled) {
		double mx = click.x();
		double my = click.y();

		if (this.nameInput != null) {
			boolean inside = inRect(mx, my, this.nameInput.getX() - 14, this.nameInput.getY() - 5,
					this.nameInput.getWidth() + 20, 18);
			this.nameInput.setFocused(inside);
			if (inside && this.nameInput.mouseClicked(click, doubled)) {
				return true;
			}
		}

		if (click.button() == 0) {
			for (int i = clickZones.size() - 1; i >= 0; i--) {
				ClickZone cz = clickZones.get(i);
				if (cz.contains(mx, my)) {
					Minecraft.getInstance().getSoundManager().play(
							SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
					cz.action().run();
					return true;
				}
			}
		}
		return super.mouseClicked(click, doubled);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
		if (inRect(mouseX, mouseY, panelX + leftW, panelY + headerH, panelW - leftW, panelH - headerH)) {
			this.targetListScroll = Math.max(0.0, Math.min(this.maxListScroll, this.targetListScroll - verticalAmount * 24.0));
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
	}

	@Override
	public boolean keyPressed(KeyEvent input) {
		if (this.nameInput != null && this.nameInput.isFocused()) {
			if (input.key() == 256) {
				this.nameInput.setFocused(false);
				return true;
			}
			if (this.nameInput.keyPressed(input)) {
				return true;
			}
			if (this.minecraft != null && this.minecraft.options.keyInventory.matches(input)) {
				return true;
			}
		}
		return super.keyPressed(input);
	}

	@Override
	public boolean charTyped(CharacterEvent input) {
		if (this.nameInput != null && this.nameInput.isFocused()) {
			if (this.nameInput.charTyped(input)) {
				return true;
			}
		}
		return super.charTyped(input);
	}

	private String trimToWidth(String text, int maxW) {
		if (maxW <= 8 || this.font.width(text) <= maxW) {
			return text;
		}
		return this.font.plainSubstrByWidth(text, maxW - 6) + "..";
	}

	/** EditBox placeholder hint styled to the active theme (same token as the dashboard). */
	private static Style hintStyle() {
		return Style.EMPTY.withColor(TextColor.fromRgb(CrimsonTheme.TEXT_MUTED & 0xFFFFFF));
	}

	private Component nameHint() {
		return Component.literal(langIndonesian ? "Nama blueprint..." : "Blueprint name...").withStyle(hintStyle());
	}

	/** Re-apply theme colors to inputs after a palette change (keeps typed text). */
	private void applyInputTheme() {
		if (this.nameInput != null) {
			this.nameInput.setTextColor(CrimsonTheme.TEXT_PRIMARY);
			this.nameInput.setHint(nameHint());
		}
	}

	private static boolean inRect(double mx, double my, int x, int y, int w, int h) {
		return mx >= x && mx < x + w && my >= y && my < y + h;
	}

	private static void sendAction(String action, JsonObject obj) {
		if (ClientPlayNetworking.canSend(VoidNetworking.ActionC2SPayload.ID)) {
			ClientPlayNetworking.send(new VoidNetworking.ActionC2SPayload(action, obj.toString()));
		}
	}
}
