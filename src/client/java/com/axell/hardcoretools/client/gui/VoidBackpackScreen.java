package com.axell.hardcoretools.client.gui;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.IntConsumer;

import com.axell.hardcoretools.HardcoreToolsMod;
import com.axell.hardcoretools.client.ClientStateSnapshot;
import com.axell.hardcoretools.client.HardcoreToolsClient;
import com.axell.hardcoretools.feature.VoidBackpackFeature;
import com.axell.hardcoretools.network.HardcoreNetworking;
import com.google.gson.JsonObject;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;

/**
 * Dimensional 5-Page (270-Slot) Void Backpack Screen with Live Cross-Page Search,
 * Category Filter, 1-Click Sort, Deposit Matching/All, and Quick-Stack to Nearby Chests.
 */
public class VoidBackpackScreen extends Screen {
	private static final Identifier BACKPACK_ICON =
			Identifier.of(HardcoreToolsMod.MOD_ID, "textures/gui/icons/backpack.png");

	private static final String[] CAT_EN = { "All", "Gear", "Ores", "Blocks", "Food" };
	private static final String[] CAT_ID = { "Semua", "Gear", "Tambang", "Blok", "Pangan" };

	private static boolean langIndonesian = false;

	private record ClickZone(int x, int y, int w, int h, IntConsumer onButton) {
		boolean contains(double mx, double my) {
			return mx >= x && mx < x + w && my >= y && my < y + h;
		}
	}

	private record FilteredSlot(int bpSlot, ItemStack stack) {
	}

	private int panelX, panelY, panelW, panelH;
	private final int headerH = 30;
	private int leftW;

	private TextFieldWidget searchInput;
	private String searchQuery = "";
	private final List<ClickZone> clickZones = new ArrayList<>();
	private ItemStack hoveredTooltipStack = ItemStack.EMPTY;

	public VoidBackpackScreen() {
		super(Text.literal("Void Backpack"));
	}

	@Override
	public boolean shouldPause() {
		return false;
	}

	@Override
	public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
		if (this.client != null && this.client.world != null) {
			try {
				this.applyBlur(context);
			} catch (Exception ignored) {
			}
		}
		int topTint = CrimsonTheme.withAlpha(CrimsonTheme.BG_WINDOW, 136);
		int botTint = CrimsonTheme.withAlpha(CrimsonTheme.BG_HEADER_TOP, 172);
		context.fillGradient(0, 0, this.width, this.height, topTint, botTint);
	}

	@Override
	protected void init() {
		CrimsonTheme.applyTheme(ClientStateSnapshot.INSTANCE.uiTheme);
		this.panelW = Math.max(376, Math.min(424, this.width - 12));
		this.panelH = Math.max(216, Math.min(238, this.height - 12));
		this.panelX = (this.width - this.panelW) / 2;
		this.panelY = (this.height - this.panelH) / 2;
		this.leftW = this.panelW / 2 + 2;

		int sx = this.panelX + 20;
		int sy = this.panelY + this.headerH + 23;
		int sw = Math.max(70, this.leftW - 32);

		this.searchInput = new TextFieldWidget(this.textRenderer, sx, sy, sw, 11, Text.literal("Search"));
		this.searchInput.setMaxLength(64);
		this.searchInput.setDrawsBackground(false);
		this.searchInput.setEditableColor(0xFFFFFFFF);
		this.searchInput.setPlaceholder(Text.literal(langIndonesian ? "Cari..." : "Search...")
				.formatted(Formatting.DARK_GRAY));
		this.searchInput.setText(this.searchQuery);
		this.searchInput.setChangedListener(val -> this.searchQuery = val == null ? "" : val);
		this.addSelectableChild(this.searchInput);
	}

	@Override
	public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
		this.renderBackground(ctx, mouseX, mouseY, delta);
		this.clickZones.clear();
		this.hoveredTooltipStack = ItemStack.EMPTY;

		ClientStateSnapshot s = ClientStateSnapshot.INSTANCE;
		if (CrimsonTheme.getActiveThemeIndex() != s.uiTheme) {
			CrimsonTheme.applyTheme(s.uiTheme);
		}

		try {
			CrimsonTheme.drawPanel(ctx, panelX, panelY, panelW, panelH);

			// Header Bar
			CrimsonTheme.drawRoundedGradient(ctx, panelX + 1, panelY + 1, panelW - 2, headerH - 1, 7.0F,
					CrimsonTheme.BG_HEADER_TOP, CrimsonTheme.BG_HEADER_BOT);
			ctx.fillGradient(panelX + 2, panelY + headerH, panelX + panelW - 2, panelY + headerH + 1,
					CrimsonTheme.withAlpha(CrimsonTheme.BORDER_OUTER, 200),
					CrimsonTheme.withAlpha(CrimsonTheme.BORDER_SUBTLE, 140));

			CrimsonTheme.drawCircle(ctx, panelX + 18, panelY + 15, 10.5F, 0x34A855F7);
			ctx.drawTexture(RenderPipelines.GUI_TEXTURED, BACKPACK_ICON, panelX + 8, panelY + 5,
					0.0F, 0.0F, 20, 20, 64, 64, 64, 64);

			String title = "VOID BACKPACK";
			String sub = s.backpackUsed + " / " + VoidBackpackFeature.TOTAL_SLOTS
					+ (langIndonesian ? " · 5 Hal" : " · 5 Pages");
			ctx.drawTextWithShadow(this.textRenderer, title, panelX + 33, panelY + 6, CrimsonTheme.TEXT_PRIMARY);
			ctx.drawTextWithShadow(this.textRenderer, sub, panelX + 33, panelY + 17, CrimsonTheme.TEXT_MUTED);

			// Header Right Controls: [Dashboard] [EN/ID] [✕]
			int closeX = panelX + panelW - 23;
			int btnY = panelY + 6;
			CrimsonTheme.drawSubtleButton(ctx, this.textRenderer, closeX, btnY, 17, 17, "✕", false,
					inRect(mouseX, mouseY, closeX, btnY, 17, 17));
			addLeftClick(closeX, btnY, 17, 17, this::close);

			int langW = 26;
			int langX = closeX - 4 - langW;
			CrimsonTheme.drawSubtleButton(ctx, this.textRenderer, langX, btnY, langW, 17,
					langIndonesian ? "ID" : "EN", langIndonesian, inRect(mouseX, mouseY, langX, btnY, langW, 17));
			addLeftClick(langX, btnY, langW, 17, () -> {
				langIndonesian = !langIndonesian;
				if (this.searchInput != null) {
					this.searchInput.setPlaceholder(Text.literal(langIndonesian ? "Cari..." : "Search...")
							.formatted(Formatting.DARK_GRAY));
				}
			});

			String dashLbl = langIndonesian ? "Menu" : "Dashboard";
			int dashW = this.textRenderer.getWidth(dashLbl) + 12;
			int dashX = langX - 4 - dashW;
			CrimsonTheme.drawSubtleButton(ctx, this.textRenderer, dashX, btnY, dashW, 17, dashLbl, false,
					inRect(mouseX, mouseY, dashX, btnY, dashW, 17));
			addLeftClick(dashX, btnY, dashW, 17, () -> {
				if (this.client != null) {
					this.client.setScreen(new HardcoreDashboardScreen());
				}
			});

			// Vertical divider
			int divX = panelX + leftW;
			ctx.fill(divX, panelY + headerH + 2, divX + 1, panelY + panelH - 3,
					CrimsonTheme.withAlpha(CrimsonTheme.BORDER_SUBTLE, 175));

			renderLeftBackpackPane(ctx, s, mouseX, mouseY, delta);
			renderRightPlayerPane(ctx, s, mouseX, mouseY);

			if (!this.hoveredTooltipStack.isEmpty()) {
				ctx.drawItemTooltip(this.textRenderer, this.hoveredTooltipStack, mouseX, mouseY);
			}
			renderToastBanner(ctx, s);
		} catch (Throwable t) {
			HardcoreToolsMod.LOGGER.error("Error rendering VoidBackpackScreen", t);
		}
	}

	private void renderLeftBackpackPane(DrawContext ctx, ClientStateSnapshot s, int mx, int my, float delta) {
		int lx = panelX + 7;
		int lw = leftW - 13;
		int curY = panelY + headerH + 4;

		boolean filterActive = !this.searchQuery.trim().isEmpty() || s.backpackCategoryFilter != 0;

		// 1. Page Tabs (Pages 1..5)
		int pageIdx = MathHelper.clamp(s.backpackActivePage, 0, VoidBackpackFeature.PAGES - 1);
		int tabGap = 2;
		int tabW = (lw - tabGap * (VoidBackpackFeature.PAGES - 1)) / VoidBackpackFeature.PAGES;
		for (int p = 0; p < VoidBackpackFeature.PAGES; p++) {
			final int pNum = p;
			int tx = lx + p * (tabW + tabGap);
			int w = (p == VoidBackpackFeature.PAGES - 1) ? (lx + lw - tx) : tabW;
			int pUsed = countPageUsed(s.backpackItems, p);
			boolean active = !filterActive && (pageIdx == p);
			boolean hov = inRect(mx, my, tx, curY, w, 14);
			String lbl = (langIndonesian ? "Hal " : "P") + (p + 1) + (pUsed > 0 ? ("·" + pUsed) : "");
			CrimsonTheme.drawSubtleButton(ctx, this.textRenderer, tx, curY, w, 14, lbl, active, hov);
			addLeftClick(tx, curY, w, 14, () -> {
				s.backpackActivePage = pNum;
				s.backpackCategoryFilter = 0;
				if (this.searchInput != null && !this.searchQuery.isEmpty()) {
					this.searchQuery = "";
					this.searchInput.setText("");
				}
			});
		}
		curY += 16;

		// 2. Category Chips Row
		int cGap = 2;
		int cW = (lw - cGap * (CAT_EN.length - 1)) / CAT_EN.length;
		for (int c = 0; c < CAT_EN.length; c++) {
			final int catVal = c;
			int cx = lx + c * (cW + cGap);
			int w = (c == CAT_EN.length - 1) ? (lx + lw - cx) : cW;
			boolean active = (s.backpackCategoryFilter == c);
			boolean hov = inRect(mx, my, cx, curY, w, 12);
			int bg = active ? 0xCC7E22CE : (hov ? CrimsonTheme.BG_CARD_HOVER : CrimsonTheme.withAlpha(CrimsonTheme.BG_INPUT, 180));
			CrimsonTheme.drawRoundedRect(ctx, cx, curY, w, 12, 3.0F, bg);
			String cLbl = langIndonesian ? CAT_ID[c] : CAT_EN[c];
			ctx.getMatrices().pushMatrix();
			float sc = 0.72F;
			float tw = this.textRenderer.getWidth(cLbl) * sc;
			ctx.getMatrices().translate(cx + (w - tw) * 0.5F, curY + 2.8F);
			ctx.getMatrices().scale(sc, sc);
			ctx.drawTextWithShadow(this.textRenderer, cLbl, 0, 0, active ? 0xFFFFFFFF : CrimsonTheme.TEXT_SECONDARY);
			ctx.getMatrices().popMatrix();
			addLeftClick(cx, curY, w, 12, () -> s.backpackCategoryFilter = catVal);
		}
		curY += 14;

		// 3. Compact Search Bar
		CrimsonTheme.drawRoundedRect(ctx, lx, curY, lw, 15, 4.0F, CrimsonTheme.BG_INPUT);
		CrimsonTheme.drawRoundedOutline(ctx, lx, curY, lw, 15, 4.0F, 0.5F,
				(searchInput != null && searchInput.isFocused()) ? 0xFFC084FC : CrimsonTheme.BORDER_SUBTLE);
		ctx.drawTextWithShadow(this.textRenderer, "⌕", lx + 4, curY + 3, CrimsonTheme.TEXT_MUTED);
		if (this.searchInput != null) {
			this.searchInput.setX(lx + 14);
			this.searchInput.setY(curY + 3);
			this.searchInput.setWidth(Math.max(50, lw - 18));
			this.searchInput.render(ctx, mx, my, delta);
		}
		curY += 18;

		// 4. 9 x 6 Dimensional Grid (54 visible cells)
		int slotSize = 18;
		int slotStep = 19;
		int gridW = 9 * slotStep - 1;
		int gridX = lx + Math.max(0, (lw - gridW) / 2);

		List<FilteredSlot> filtered = filterActive ? buildFilteredSlots(s) : null;

		for (int row = 0; row < 6; row++) {
			for (int col = 0; col < 9; col++) {
				int cell = row * 9 + col;
				int sx = gridX + col * slotStep;
				int sy = curY + row * slotStep;

				int realBpSlot = -1;
				ItemStack stack = ItemStack.EMPTY;
				if (filterActive) {
					if (cell < filtered.size()) {
						realBpSlot = filtered.get(cell).bpSlot();
						stack = filtered.get(cell).stack();
					}
				} else {
					realBpSlot = pageIdx * VoidBackpackFeature.SLOTS_PER_PAGE + cell;
					if (realBpSlot < s.backpackItems.size()) {
						stack = s.backpackItems.get(realBpSlot);
					}
				}

				boolean hov = inRect(mx, my, sx, sy, slotSize, slotSize);
				drawSlotCell(ctx, sx, sy, slotSize, stack, hov, 0xFFA855F7);

				if (hov && !stack.isEmpty()) {
					this.hoveredTooltipStack = stack;
				}

				if (realBpSlot >= 0 && !stack.isEmpty()) {
					final int targetBpSlot = realBpSlot;
					clickZones.add(new ClickZone(sx, sy, slotSize, slotSize, btn -> {
						JsonObject o = new JsonObject();
						o.addProperty("slot", targetBpSlot);
						o.addProperty("half", btn == 1);
						sendAction("backpack_withdraw", o);
					}));
				}
			}
		}

		// Subtle bottom hint
		int hintY = curY + 6 * slotStep + 2;
		if (hintY + 8 <= panelY + panelH - 2) {
			String hint = langIndonesian
					? "Kiri: Ambil · Kanan: ½"
					: "L-Click: Take · R-Click: ½";
			ctx.getMatrices().pushMatrix();
			float sc = 0.72F;
			float hw = this.textRenderer.getWidth(hint) * sc;
			ctx.getMatrices().translate(lx + (lw - hw) * 0.5F, hintY);
			ctx.getMatrices().scale(sc, sc);
			ctx.drawTextWithShadow(this.textRenderer, hint, 0, 0, CrimsonTheme.TEXT_MUTED);
			ctx.getMatrices().popMatrix();
		}
	}

	private void renderRightPlayerPane(DrawContext ctx, ClientStateSnapshot s, int mx, int my) {
		int rx = panelX + leftW + 6;
		int rw = panelW - leftW - 13;
		int curY = panelY + headerH + 4;

		int half = (rw - 4) / 2;

		// Row 1: [Sort BP] [Sort Bag]
		String sortBp = langIndonesian ? "⇅ Rapi BP" : "⇅ Sort BP";
		String sortBag = langIndonesian ? "⇅ Rapi Tas" : "⇅ Sort Bag";
		CrimsonTheme.drawSubtleButton(ctx, this.textRenderer, rx, curY, half, 16, sortBp, false,
				inRect(mx, my, rx, curY, half, 16));
		CrimsonTheme.drawSubtleButton(ctx, this.textRenderer, rx + half + 4, curY, rw - half - 4, 16, sortBag, false,
				inRect(mx, my, rx + half + 4, curY, rw - half - 4, 16));
		addLeftClick(rx, curY, half, 16, () -> sendAction("backpack_sort", new JsonObject()));
		addLeftClick(rx + half + 4, curY, rw - half - 4, 16, () -> sendAction("backpack_sort_bag", new JsonObject()));
		curY += 18;

		// Row 2: [Match] [Deposit Bag]
		String depMatch = langIndonesian ? "⬆ Cocok" : "⬆ Match";
		String depAll = langIndonesian ? "⬆ Simpan Tas" : "⬆ Deposit Bag";
		CrimsonTheme.drawButton(ctx, this.textRenderer, rx, curY, half, 16, depMatch, 0xFF6D28D9,
				inRect(mx, my, rx, curY, half, 16));
		CrimsonTheme.drawButton(ctx, this.textRenderer, rx + half + 4, curY, rw - half - 4, 16, depAll, 0xFF4338CA,
				inRect(mx, my, rx + half + 4, curY, rw - half - 4, 16));
		addLeftClick(rx, curY, half, 16, () -> {
			JsonObject o = new JsonObject();
			o.addProperty("page", s.backpackActivePage);
			sendAction("backpack_deposit_matching", o);
		});
		addLeftClick(rx + half + 4, curY, rw - half - 4, 16, () -> {
			JsonObject o = new JsonObject();
			o.addProperty("page", s.backpackActivePage);
			sendAction("backpack_deposit_bag", o);
		});
		curY += 18;

		// Row 3: [Quick-Stack] [Overflow: ON]
		int qsW = Math.round(rw * 0.54F);
		int ovW = rw - qsW - 4;
		String qsLbl = "📦 Quick-Stack";
		String ovLbl = "Overflow: " + (s.backpackAutoOverflow ? "ON" : "OFF");

		CrimsonTheme.drawButton(ctx, this.textRenderer, rx, curY, qsW, 16, qsLbl, 0xFF0F766E,
				inRect(mx, my, rx, curY, qsW, 16));
		CrimsonTheme.drawSubtleButton(ctx, this.textRenderer, rx + qsW + 4, curY, ovW, 16, ovLbl, s.backpackAutoOverflow,
				inRect(mx, my, rx + qsW + 4, curY, ovW, 16));

		addLeftClick(rx, curY, qsW, 16, () -> {
			JsonObject o = new JsonObject();
			o.addProperty("includeBackpack", true);
			sendAction("backpack_quick_stack", o);
		});
		addLeftClick(rx + qsW + 4, curY, ovW, 16,
				() -> sendAction("backpack_toggle_overflow", new JsonObject()));
		curY += 18;

		// Row 4: [Refill: ON] [Junk: OFF]
		String refLbl = (langIndonesian ? "Isi Ulang: " : "Refill: ") + (s.backpackAutoRefill ? "ON" : "OFF");
		String jnkLbl = (langIndonesian ? "Filter Batu: " : "Junk Filter: ") + (s.backpackFilterJunk ? "ON" : "OFF");
		CrimsonTheme.drawSubtleButton(ctx, this.textRenderer, rx, curY, half, 15, refLbl, s.backpackAutoRefill,
				inRect(mx, my, rx, curY, half, 15));
		CrimsonTheme.drawSubtleButton(ctx, this.textRenderer, rx + half + 4, curY, rw - half - 4, 15, jnkLbl, s.backpackFilterJunk,
				inRect(mx, my, rx + half + 4, curY, rw - half - 4, 15));
		addLeftClick(rx, curY, half, 15, () -> sendAction("backpack_toggle_refill", new JsonObject()));
		addLeftClick(rx + half + 4, curY, rw - half - 4, 15, () -> sendAction("backpack_toggle_junk", new JsonObject()));
		curY += 18;

		// Section Title: Player Inventory
		String bagHeader = langIndonesian ? "TAS PEMAIN" : "PLAYER BAG";
		ctx.getMatrices().pushMatrix();
		ctx.getMatrices().translate(rx + 2, curY);
		ctx.getMatrices().scale(0.74F, 0.74F);
		ctx.drawTextWithShadow(this.textRenderer, bagHeader, 0, 0, CrimsonTheme.TEXT_SECONDARY);
		ctx.getMatrices().popMatrix();
		curY += 9;

		PlayerInventory inv = (this.client != null && this.client.player != null)
				? this.client.player.getInventory() : null;

		int slotSize = 18;
		int slotStep = 19;
		int gridW = 9 * slotStep - 1;
		int gridX = rx + Math.max(0, (rw - gridW) / 2);

		// Main Bag Slots 9..35 (3 rows x 9 cols)
		for (int row = 0; row < 3; row++) {
			for (int col = 0; col < 9; col++) {
				int invSlot = 9 + row * 9 + col;
				int sx = gridX + col * slotStep;
				int sy = curY + row * slotStep;
				ItemStack stack = inv != null ? inv.getStack(invSlot) : ItemStack.EMPTY;
				boolean hov = inRect(mx, my, sx, sy, slotSize, slotSize);
				drawSlotCell(ctx, sx, sy, slotSize, stack, hov, 0xFF38BDF8);

				if (hov && !stack.isEmpty()) {
					this.hoveredTooltipStack = stack;
				}
				if (!stack.isEmpty()) {
					final int slotIdx = invSlot;
					clickZones.add(new ClickZone(sx, sy, slotSize, slotSize, btn -> {
						JsonObject o = new JsonObject();
						o.addProperty("slot", slotIdx);
						o.addProperty("page", s.backpackActivePage);
						o.addProperty("half", btn == 1);
						sendAction("backpack_deposit_slot", o);
					}));
				}
			}
		}

		// Hotbar Slots 0..8 (1 row x 9 cols)
		int hotbarY = curY + 3 * slotStep + 4;
		for (int col = 0; col < 9; col++) {
			int invSlot = col;
			int sx = gridX + col * slotStep;
			ItemStack stack = inv != null ? inv.getStack(invSlot) : ItemStack.EMPTY;
			boolean hov = inRect(mx, my, sx, hotbarY, slotSize, slotSize);
			drawSlotCell(ctx, sx, hotbarY, slotSize, stack, hov, CrimsonTheme.GOLD);

			if (hov && !stack.isEmpty()) {
				this.hoveredTooltipStack = stack;
			}
			if (!stack.isEmpty()) {
				final int slotIdx = invSlot;
				clickZones.add(new ClickZone(sx, hotbarY, slotSize, slotSize, btn -> {
					JsonObject o = new JsonObject();
					o.addProperty("slot", slotIdx);
					o.addProperty("page", s.backpackActivePage);
					o.addProperty("half", btn == 1);
					sendAction("backpack_deposit_slot", o);
				}));
			}
		}
	}

	private void drawSlotCell(DrawContext ctx, int x, int y, int size, ItemStack stack, boolean hov, int accent) {
		int bg = hov ? CrimsonTheme.withAlpha(accent, 56) : CrimsonTheme.withAlpha(CrimsonTheme.BG_INPUT, 215);
		int border = hov ? accent : (!stack.isEmpty() ? CrimsonTheme.withAlpha(accent, 110) : CrimsonTheme.BORDER_SUBTLE);
		CrimsonTheme.drawRoundedRect(ctx, x, y, size, size, 3.5F, bg);
		CrimsonTheme.drawRoundedOutline(ctx, x, y, size, size, 3.5F, 0.5F, border);
		if (stack != null && !stack.isEmpty()) {
			ctx.drawItem(stack, x + 1, y + 1);
			ctx.drawStackOverlay(this.textRenderer, stack, x + 1, y + 1);
		}
	}

	private static int countPageUsed(List<ItemStack> items, int page) {
		int start = page * VoidBackpackFeature.SLOTS_PER_PAGE;
		int end = Math.min(items.size(), start + VoidBackpackFeature.SLOTS_PER_PAGE);
		int used = 0;
		for (int i = start; i < end; i++) {
			ItemStack s = items.get(i);
			if (s != null && !s.isEmpty()) used++;
		}
		return used;
	}

	private List<FilteredSlot> buildFilteredSlots(ClientStateSnapshot s) {
		String q = this.searchQuery == null ? "" : this.searchQuery.trim().toLowerCase(Locale.ROOT);
		int cat = s.backpackCategoryFilter;
		List<FilteredSlot> out = new ArrayList<>();
		for (int i = 0; i < s.backpackItems.size(); i++) {
			ItemStack st = s.backpackItems.get(i);
			if (st == null || st.isEmpty()) continue;
			if (cat > 0) {
				int grp = VoidBackpackFeature.classifySortGroup(st);
				boolean matchCat = switch (cat) {
					case 1 -> grp == 0; // Gear
					case 2 -> grp == 1; // Ores
					case 3 -> grp == 2; // Blocks
					case 4 -> grp >= 3; // Food & Misc
					default -> true;
				};
				if (!matchCat) continue;
			}
			if (!q.isEmpty()) {
				String name = st.getName().getString().toLowerCase(Locale.ROOT);
				String reg = Registries.ITEM.getId(st.getItem()).toString().toLowerCase(Locale.ROOT);
				if (!name.contains(q) && !reg.contains(q)) continue;
			}
			out.add(new FilteredSlot(i, st));
		}
		return out;
	}

	private void renderToastBanner(DrawContext ctx, ClientStateSnapshot s) {
		long rem = s.toastExpireMs - System.currentTimeMillis();
		if (rem <= 0L || s.toastText == null || s.toastText.isEmpty()) {
			return;
		}
		float alpha = Math.min(1.0F, rem / 320.0F);
		int a = Math.round(alpha * 235.0F);
		int tw = this.textRenderer.getWidth(s.toastText) + 22;
		int tx = (this.width - tw) / 2;
		int ty = Math.max(4, panelY - 21);
		int border = s.toastOk ? CrimsonTheme.withAlpha(0xFF23D17B, a) : CrimsonTheme.withAlpha(0xFFFF4264, a);
		CrimsonTheme.drawRoundedRect(ctx, tx, ty, tw, 17, 5.0F, CrimsonTheme.withAlpha(0xFF09131D, a));
		CrimsonTheme.drawRoundedOutline(ctx, tx, ty, tw, 17, 5.0F, 0.6F, border);
		ctx.drawTextWithShadow(this.textRenderer, s.toastText, tx + 11, ty + 4,
				CrimsonTheme.withAlpha(s.toastOk ? 0xFFE6FFF4 : 0xFFFFE6EA, a));
	}

	private void addLeftClick(int x, int y, int w, int h, Runnable action) {
		clickZones.add(new ClickZone(x, y, w, h, btn -> {
			if (btn == 0) action.run();
		}));
	}

	@Override
	public boolean mouseClicked(Click click, boolean doubled) {
		double mx = click.x();
		double my = click.y();
		int btn = click.button();

		if (this.searchInput != null) {
			boolean insideSearch = inRect(mx, my, this.searchInput.getX() - 12, this.searchInput.getY() - 3,
					this.searchInput.getWidth() + 16, 15);
			this.searchInput.setFocused(insideSearch);
			if (insideSearch && this.searchInput.mouseClicked(click, doubled)) {
				return true;
			}
		}

		if (btn == 0 || btn == 1) {
			for (int i = clickZones.size() - 1; i >= 0; i--) {
				ClickZone cz = clickZones.get(i);
				if (cz.contains(mx, my)) {
					MinecraftClient.getInstance().getSoundManager().play(
							PositionedSoundInstance.ui(SoundEvents.UI_BUTTON_CLICK, btn == 1 ? 0.88F : 1.0F));
					cz.onButton().accept(btn);
					return true;
				}
			}
		}
		return super.mouseClicked(click, doubled);
	}

	@Override
	public boolean keyPressed(KeyInput input) {
		if (this.searchInput != null && this.searchInput.isFocused()) {
			if (input.key() == 256) {
				this.searchInput.setFocused(false);
				return true;
			}
			if (this.searchInput.keyPressed(input)) {
				return true;
			}
			if (this.client != null && this.client.options.inventoryKey.matchesKey(input)) {
				return true;
			}
			if (HardcoreToolsClient.voidBackpackKey != null && HardcoreToolsClient.voidBackpackKey.matchesKey(input)) {
				return true;
			}
		} else {
			if (HardcoreToolsClient.voidBackpackKey != null && HardcoreToolsClient.voidBackpackKey.matchesKey(input)) {
				this.close();
				return true;
			}
			if (this.client != null && this.client.options.inventoryKey.matchesKey(input)) {
				this.close();
				return true;
			}
		}
		return super.keyPressed(input);
	}

	@Override
	public boolean charTyped(CharInput input) {
		if (this.searchInput != null && this.searchInput.isFocused()) {
			if (this.searchInput.charTyped(input)) {
				return true;
			}
		}
		return super.charTyped(input);
	}

	private static boolean inRect(double mx, double my, int x, int y, int w, int h) {
		return mx >= x && mx < x + w && my >= y && my < y + h;
	}

	private static void sendAction(String action, JsonObject obj) {
		if (ClientPlayNetworking.canSend(HardcoreNetworking.ActionC2SPayload.ID)) {
			ClientPlayNetworking.send(new HardcoreNetworking.ActionC2SPayload(action, obj.toString()));
		}
	}
}
