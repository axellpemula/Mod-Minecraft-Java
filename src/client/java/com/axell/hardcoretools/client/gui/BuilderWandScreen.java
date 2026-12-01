package com.axell.hardcoretools.client.gui;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.axell.hardcoretools.HardcoreToolsMod;
import com.axell.hardcoretools.builder.HouseBuilderCatalog;
import com.axell.hardcoretools.builder.HouseBuilderCatalog.StructureEntry;
import com.axell.hardcoretools.client.ClientStateSnapshot;
import com.axell.hardcoretools.client.render.BuilderPreviewWorldRenderer;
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
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;

/**
 * Dedicated Architectural Studio & 3D World Inspect Screen for the House Builder Wand.
 */
public class BuilderWandScreen extends Screen {
	private static final Identifier BUILDER_ICON =
			Identifier.of(HardcoreToolsMod.MOD_ID, "textures/gui/icons/builder.png");

	private static final String[] CATEGORY_IDS = { "single", "mega", "plot", "general", "nature", "custom" };
	private static final String[] CATEGORY_LABELS_EN = { "Houses", "Mega", "Plots", "Decor", "Nature", "Custom" };
	private static final String[] CATEGORY_LABELS_ID = { "Rumah", "Mega", "Plot", "Dekor", "Alam", "Kustom" };

	private static final String[][] SUBFILTERS = {
			{ "all", "medieval", "modern", "japanese", "fantasy", "nordic", "desert", "tropical", "steampunk" },
			{ "all", "medieval", "modern", "japanese", "fantasy", "nordic", "desert", "tropical", "steampunk" },
			{ "all", "modern", "medieval", "fantasy", "asian", "rustic", "special" },
			{ "all", "fountain", "tower", "statue", "garden", "market", "bridge", "windmill", "ruin" },
			{ "all" },
			{ "all" }
	};

	private static boolean langIndonesian = false;

	private record ClickZone(int x, int y, int w, int h, Runnable action) {
		boolean contains(double mx, double my) {
			return mx >= x && mx < x + w && my >= y && my < y + h;
		}
	}

	private record MiniVoxel(float x, float y, float z, int topCol, int leftCol, int rightCol) {
	}

	private record ProjectedVoxel(float depth, int sx, int sy, int szPx, int topCol, int sideCol) {
	}

	// Cached isometric mini-model for the selected structure
	private static String cachedMiniId = "";
	private static List<MiniVoxel> cachedMiniVoxels = List.of();
	private static float cachedMiniSpan = 16.0F;

	private int panelX, panelY, panelW, panelH;
	private final int headerH = 32;
	private int catalogW;

	private double listScroll = 0.0;
	private double targetListScroll = 0.0;
	private double maxListScroll = 0.0;

	private double matScroll = 0.0;
	private double targetMatScroll = 0.0;
	private double maxMatScroll = 0.0;

	private long lastFrameNs = System.nanoTime();
	private float turntableYaw = 0.62F;
	private boolean draggingTurntable = false;
	private int turntableBoxX, turntableBoxY, turntableBoxW, turntableBoxH;

	private TextFieldWidget searchInput;
	private String searchQuery = "";
	private final List<ClickZone> clickZones = new ArrayList<>();
	private ItemStack hoveredTooltipStack = ItemStack.EMPTY;

	public BuilderWandScreen() {
		super(Text.literal("House Builder Studio"));
	}

	@Override
	public boolean shouldPause() {
		return false;
	}

	@Override
	public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
		// Keep 3D world 100% crisp and unblurred during World Inspect mode!
		if (ClientStateSnapshot.INSTANCE.builderInspectMode) {
			return;
		}
		if (this.client != null && this.client.world != null) {
			try {
				this.applyBlur(context);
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
		this.panelW = Math.max(376, Math.min(604, this.width - 18));
		this.panelH = Math.max(228, Math.min(344, this.height - 16));
		this.panelX = (this.width - this.panelW) / 2;
		this.panelY = (this.height - this.panelH) / 2;
		this.catalogW = Math.max(204, Math.round(this.panelW * 0.54F));

		int searchX = this.panelX + 22;
		int searchY = this.panelY + this.headerH + 44;
		int searchW = Math.max(80, this.catalogW - 64);

		this.searchInput = new TextFieldWidget(this.textRenderer, searchX, searchY, searchW, 12, Text.literal("Search"));
		this.searchInput.setMaxLength(80);
		this.searchInput.setDrawsBackground(false);
		this.searchInput.setEditableColor(0xFFFFFFFF);
		this.searchInput.setPlaceholder(Text.literal(langIndonesian ? "Cari struktur..." : "Search structures...")
				.formatted(Formatting.DARK_GRAY));
		this.searchInput.setText(this.searchQuery);
		this.searchInput.setChangedListener(val -> {
			this.searchQuery = val == null ? "" : val;
			this.listScroll = 0.0;
			this.targetListScroll = 0.0;
		});
		this.addSelectableChild(this.searchInput);
		updateSearchVisibility();
	}

	private void updateSearchVisibility() {
		if (this.searchInput != null) {
			boolean vis = !ClientStateSnapshot.INSTANCE.builderInspectMode;
			this.searchInput.setVisible(vis);
			if (!vis) {
				this.searchInput.setFocused(false);
			}
		}
	}

	@Override
	public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
		this.renderBackground(ctx, mouseX, mouseY, delta);
		this.clickZones.clear();
		this.hoveredTooltipStack = ItemStack.EMPTY;

		long nowNs = System.nanoTime();
		float dt = Math.min(0.05F, Math.max(0.0F, (nowNs - this.lastFrameNs) / 1_000_000_000.0F));
		this.lastFrameNs = nowNs;

		if (!this.draggingTurntable) {
			this.turntableYaw = (this.turntableYaw + dt * 0.45F) % MathHelper.TAU;
		}

		double lerp = 1.0 - Math.exp(-dt * 22.0);
		this.targetListScroll = Math.max(0.0, Math.min(this.maxListScroll, this.targetListScroll));
		this.targetMatScroll = Math.max(0.0, Math.min(this.maxMatScroll, this.targetMatScroll));
		this.listScroll += (this.targetListScroll - this.listScroll) * lerp;
		this.matScroll += (this.targetMatScroll - this.matScroll) * lerp;

		ClientStateSnapshot s = ClientStateSnapshot.INSTANCE;
		if (CrimsonTheme.getActiveThemeIndex() != s.uiTheme) {
			CrimsonTheme.applyTheme(s.uiTheme);
		}
		updateSearchVisibility();

		try {
			if (s.builderInspectMode) {
				renderInspectBarMode(ctx, s, mouseX, mouseY);
				renderToastBanner(ctx, s);
				return;
			}

			renderFullStudioMode(ctx, s, mouseX, mouseY, delta);

			if (!this.hoveredTooltipStack.isEmpty()) {
				ctx.drawItemTooltip(this.textRenderer, this.hoveredTooltipStack, mouseX, mouseY);
			}
			renderToastBanner(ctx, s);
		} catch (Throwable t) {
			HardcoreToolsMod.LOGGER.error("Error rendering BuilderWandScreen", t);
		}
	}

	// ==================== MODE 1: FULL STUDIO ====================

	private void renderFullStudioMode(DrawContext ctx, ClientStateSnapshot s, int mx, int my, float delta) {
		CrimsonTheme.drawPanel(ctx, panelX, panelY, panelW, panelH);

		// Header Bar
		CrimsonTheme.drawRoundedGradient(ctx, panelX + 1, panelY + 1, panelW - 2, headerH - 1, 7.0F,
				CrimsonTheme.BG_HEADER_TOP, CrimsonTheme.BG_HEADER_BOT);
		ctx.fillGradient(panelX + 2, panelY + headerH, panelX + panelW - 2, panelY + headerH + 1,
				CrimsonTheme.withAlpha(CrimsonTheme.BORDER_OUTER, 200),
				CrimsonTheme.withAlpha(CrimsonTheme.BORDER_SUBTLE, 140));

		CrimsonTheme.drawCircle(ctx, panelX + 19, panelY + 16, 11.0F, 0x3023D17B);
		ctx.drawTexture(RenderPipelines.GUI_TEXTURED, BUILDER_ICON, panelX + 9, panelY + 6,
				0.0F, 0.0F, 20, 20, 64, 64, 64, 64);

		String title = langIndonesian ? "STUDIO HOUSE BUILDER" : "HOUSE BUILDER STUDIO";
		String sub = HouseBuilderCatalog.size() + (langIndonesian
				? " Struktur · Mode Pratinjau 3D"
				: " Structures · 3D Blueprint Studio");
		ctx.drawTextWithShadow(this.textRenderer, title, panelX + 34, panelY + 7, CrimsonTheme.TEXT_PRIMARY);
		ctx.drawTextWithShadow(this.textRenderer, sub, panelX + 34, panelY + 18, CrimsonTheme.TEXT_MUTED);

		// Close button
		int closeX = panelX + panelW - 24;
		int closeY = panelY + 7;
		CrimsonTheme.drawSubtleButton(ctx, this.textRenderer, closeX, closeY, 18, 18, "✕", false,
				inRect(mx, my, closeX, closeY, 18, 18));
		clickZones.add(new ClickZone(closeX, closeY, 18, 18, this::close));

		// Language Pill (EN / ID)
		int langW = 28;
		int langX = closeX - 5 - langW;
		String langLbl = langIndonesian ? "ID" : "EN";
		CrimsonTheme.drawSubtleButton(ctx, this.textRenderer, langX, closeY, langW, 18, langLbl, langIndonesian,
				inRect(mx, my, langX, closeY, langW, 18));
		clickZones.add(new ClickZone(langX, closeY, langW, 18, () -> {
			langIndonesian = !langIndonesian;
			if (this.searchInput != null) {
				this.searchInput.setPlaceholder(Text.literal(langIndonesian ? "Cari struktur..." : "Search structures...")
						.formatted(Formatting.DARK_GRAY));
			}
		}));

		// 3D World Inspect Mode button
		String inspectLbl = langIndonesian ? "Inspeksi 3D" : "3D World View";
		int inspectW = this.textRenderer.getWidth(inspectLbl) + 14;
		int inspectX = langX - 5 - inspectW;
		CrimsonTheme.drawButton(ctx, this.textRenderer, inspectX, closeY, inspectW, 18, inspectLbl,
				0xFF1F7EA8, inRect(mx, my, inspectX, closeY, inspectW, 18));
		clickZones.add(new ClickZone(inspectX, closeY, inspectW, 18, () -> {
			if (!s.builderPreviewActive && !s.builderBuildingActive) {
				sendAction("builder_snap_here", new JsonObject());
			}
			s.builderInspectMode = true;
			updateSearchVisibility();
		}));

		// Blueprint Scanner Shortcut Button
		String scanLbl = langIndonesian ? "📐 Scanner" : "📐 Scanner";
		int scanW = this.textRenderer.getWidth(scanLbl) + 12;
		int scanX = inspectX - 5 - scanW;
		if (scanX > panelX + 185) {
			CrimsonTheme.drawSubtleButton(ctx, this.textRenderer, scanX, closeY, scanW, 18, scanLbl, false,
					inRect(mx, my, scanX, closeY, scanW, 18));
			clickZones.add(new ClickZone(scanX, closeY, scanW, 18, () -> {
				if (this.client != null) {
					this.client.setScreen(new BlueprintScannerScreen());
				}
			}));
		}

		// Vertical divider between Catalog (left) & Inspector (right)
		int divX = panelX + catalogW;
		ctx.fill(divX, panelY + headerH + 1, divX + 1, panelY + panelH - 2,
				CrimsonTheme.withAlpha(CrimsonTheme.BORDER_SUBTLE, 175));

		renderLeftCatalog(ctx, s, mx, my, delta);
		renderRightInspector(ctx, s, mx, my);
	}

	private void renderLeftCatalog(DrawContext ctx, ClientStateSnapshot s, int mx, int my, float delta) {
		int cx = panelX + 8;
		int cw = catalogW - 14;
		int topY = panelY + headerH + 5;

		// 1. Category Tabs (5 tabs)
		int catIdx = MathHelper.clamp(s.builderCategoryIdx, 0, CATEGORY_IDS.length - 1);
		int gap = 3;
		int tabW = (cw - gap * (CATEGORY_IDS.length - 1)) / CATEGORY_IDS.length;
		for (int i = 0; i < CATEGORY_IDS.length; i++) {
			final int idx = i;
			int tx = cx + i * (tabW + gap);
			int w = (i == CATEGORY_IDS.length - 1) ? (cx + cw - tx) : tabW;
			boolean active = (catIdx == i);
			boolean hov = inRect(mx, my, tx, topY, w, 16);
			String lbl = langIndonesian ? CATEGORY_LABELS_ID[i] : CATEGORY_LABELS_EN[i];
			CrimsonTheme.drawSubtleButton(ctx, this.textRenderer, tx, topY, w, 16, lbl, active, hov);
			clickZones.add(new ClickZone(tx, topY, w, 16, () -> {
				s.builderCategoryIdx = idx;
				s.builderSubFilter = "all";
				this.listScroll = 0.0;
				this.targetListScroll = 0.0;
			}));
		}

		// 2. Theme / SubGroup Filter Chips Row
		int subY = topY + 19;
		String[] subs = SUBFILTERS[catIdx];
		if (subs.length > 1) {
			int chipGap = 2;
			int chipW = (cw - chipGap * (subs.length - 1)) / subs.length;
			for (int i = 0; i < subs.length; i++) {
				final String subId = subs[i];
				int sx = cx + i * (chipW + chipGap);
				int w = (i == subs.length - 1) ? (cx + cw - sx) : chipW;
				boolean active = subId.equalsIgnoreCase(s.builderSubFilter);
				boolean hov = inRect(mx, my, sx, subY, w, 14);
				int bg = active ? CrimsonTheme.withAlpha(CrimsonTheme.CRIMSON_DARK, 220)
						: (hov ? CrimsonTheme.BG_CARD_HOVER : CrimsonTheme.withAlpha(CrimsonTheme.BG_INPUT, 180));
				CrimsonTheme.drawRoundedRect(ctx, sx, subY, w, 14, 3.5F, bg);
				if (active) {
					CrimsonTheme.drawRoundedOutline(ctx, sx, subY, w, 14, 3.5F, 0.55F, CrimsonTheme.CRIMSON_BRIGHT);
				}
				String shortLbl = shortSubLabel(subId, w);
				ctx.getMatrices().pushMatrix();
				float sc = 0.78F;
				float tw = this.textRenderer.getWidth(shortLbl) * sc;
				ctx.getMatrices().translate(sx + (w - tw) * 0.5F, subY + 3.5F);
				ctx.getMatrices().scale(sc, sc);
				ctx.drawTextWithShadow(this.textRenderer, shortLbl, 0, 0,
						active ? 0xFFFFFFFF : CrimsonTheme.TEXT_SECONDARY);
				ctx.getMatrices().popMatrix();

				clickZones.add(new ClickZone(sx, subY, w, 14, () -> {
					s.builderSubFilter = subId;
					this.listScroll = 0.0;
					this.targetListScroll = 0.0;
				}));
			}
		} else if (catIdx == 5) {
			int btnW = 78;
			int barW = cw - btnW - 4;
			CrimsonTheme.drawRoundedRect(ctx, cx, subY, barW, 14, 3.5F, CrimsonTheme.withAlpha(CrimsonTheme.BG_INPUT, 150));
			String custDesc = langIndonesian ? "Blueprint Kustom Lintas-Dunia" : "Cross-World Custom Blueprints";
			ctx.drawTextWithShadow(this.textRenderer, trimToWidth(custDesc, barW - 10), cx + 6, subY + 3, 0xFF8CD8FF);

			String openSc = s.builderHasScanner
					? (langIndonesian ? "📐 Scanner" : "📐 Open Scanner")
					: (langIndonesian ? "📐 Ambil" : "📐 Get Scanner");
			CrimsonTheme.drawButton(ctx, this.textRenderer, cx + barW + 4, subY, btnW, 14, openSc, 0xFF0E7490,
					inRect(mx, my, cx + barW + 4, subY, btnW, 14));
			clickZones.add(new ClickZone(cx + barW + 4, subY, btnW, 14, () -> {
				if (!s.builderHasScanner) {
					sendAction("builder_claim_scanner", new JsonObject());
				}
				if (this.client != null) {
					this.client.setScreen(new BlueprintScannerScreen());
				}
			}));
		} else {
			CrimsonTheme.drawRoundedRect(ctx, cx, subY, cw, 14, 3.5F, CrimsonTheme.withAlpha(CrimsonTheme.BG_INPUT, 150));
			String natDesc = langIndonesian ? "Pohon Raksasa, Sakura, Bambu & Taman Alam" : "Giant Trees, Cherry Blossoms, Bamboo & Gardens";
			ctx.drawTextWithShadow(this.textRenderer, trimToWidth(natDesc, cw - 12), cx + 6, subY + 3, CrimsonTheme.TEXT_MUTED);
		}

		// 3. Search Bar Frame
		int searchBoxY = topY + 36;
		List<StructureEntry> filtered = filterCatalog(catIdx, s.builderSubFilter, this.searchQuery);
		CrimsonTheme.drawRoundedRect(ctx, cx, searchBoxY, cw, 18, 4.5F, CrimsonTheme.BG_INPUT);
		CrimsonTheme.drawRoundedOutline(ctx, cx, searchBoxY, cw, 18, 4.5F, 0.55F,
				(searchInput != null && searchInput.isFocused()) ? CrimsonTheme.CRIMSON_BRIGHT : CrimsonTheme.BORDER_SUBTLE);
		ctx.drawTextWithShadow(this.textRenderer, "⌕", cx + 5, searchBoxY + 5, CrimsonTheme.TEXT_MUTED);

		if (this.searchInput != null && this.searchInput.isVisible()) {
			this.searchInput.setX(cx + 15);
			this.searchInput.setY(searchBoxY + 5);
			this.searchInput.setWidth(Math.max(60, cw - 52));
			this.searchInput.render(ctx, mx, my, delta);
		}
		String countStr = String.valueOf(filtered.size());
		ctx.drawTextWithShadow(this.textRenderer, countStr,
				cx + cw - this.textRenderer.getWidth(countStr) - 6, searchBoxY + 5, CrimsonTheme.TEXT_SECONDARY);

		// 4. Scrollable Structure Cards List
		int listTop = searchBoxY + 22;
		int listBot = panelY + panelH - 6;
		int listH = Math.max(40, listBot - listTop);

		int rowH = 26;
		int rowStep = 28;
		int totalH = filtered.size() * rowStep + 4;
		this.maxListScroll = Math.max(0.0, totalH - listH);

		if (cw > 2 && listBot > listTop) {
			ctx.enableScissor(cx - 1, listTop, cx + cw + 2, listBot);
		}
		int curY = listTop - (int) Math.round(this.listScroll);

		if (filtered.isEmpty()) {
			String empty = langIndonesian ? "Tidak ada struktur cocok." : "No matching structures.";
			ctx.drawTextWithShadow(this.textRenderer, empty,
					cx + (cw - this.textRenderer.getWidth(empty)) / 2, listTop + 22, CrimsonTheme.TEXT_MUTED);
		}

		for (StructureEntry e : filtered) {
			if (curY + rowH > listTop && curY < listBot) {
				boolean selected = e.id.equals(s.builderStructureId);
				boolean hov = my >= listTop && my < listBot && inRect(mx, my, cx, curY, cw - 5, rowH);
				int accent = themeAccentColor(e.subGroup, e.category);

				int cardBg = selected ? CrimsonTheme.withAlpha(accent, 52)
						: (hov ? CrimsonTheme.BG_CARD_HOVER : CrimsonTheme.BG_CARD);
				CrimsonTheme.drawRoundedRect(ctx, cx, curY, cw - 5, rowH, 4.5F, cardBg);
				CrimsonTheme.drawRoundedOutline(ctx, cx, curY, cw - 5, rowH, 4.5F, 0.55F,
						selected ? accent : CrimsonTheme.BORDER_SUBTLE);
				// Left theme accent bar
				CrimsonTheme.drawRoundedRect(ctx, cx + 2, curY + 4, 2.5F, rowH - 8, 1.2F, accent);

				String dispName = e.displayName(langIndonesian);
				String rawSub = e.displaySubGroup(langIndonesian);
				String badge = !rawSub.isBlank() ? rawSub : capitalize(!e.subGroup.isEmpty() ? e.subGroup : e.category);
				int badgeW = Math.round(this.textRenderer.getWidth(badge) * 0.78F) + 8;

				ctx.drawTextWithShadow(this.textRenderer, trimToWidth(dispName, cw - badgeW - 18),
						cx + 9, curY + 4, selected ? 0xFFFFFFFF : CrimsonTheme.TEXT_PRIMARY);

				String meta = e.sizeX + "x" + e.sizeY + "x" + e.sizeZ + " · " + formatCount(e.solidBlockCount)
						+ (langIndonesian ? " blok" : " blocks");
				ctx.getMatrices().pushMatrix();
				ctx.getMatrices().translate(cx + 9, curY + 15.5F);
				ctx.getMatrices().scale(0.78F, 0.78F);
				ctx.drawTextWithShadow(this.textRenderer, meta, 0, 0, CrimsonTheme.TEXT_MUTED);
				ctx.getMatrices().popMatrix();

				// Right theme badge
				int bx = cx + cw - 5 - badgeW - 4;
				int by = curY + 6;
				CrimsonTheme.drawRoundedRect(ctx, bx, by, badgeW, 13, 3.5F, CrimsonTheme.withAlpha(accent, 42));
				ctx.getMatrices().pushMatrix();
				ctx.getMatrices().translate(bx + 4, by + 3.0F);
				ctx.getMatrices().scale(0.78F, 0.78F);
				ctx.drawTextWithShadow(this.textRenderer, badge, 0, 0, accent);
				ctx.getMatrices().popMatrix();

				final String targetId = e.id;
				addClippedClick(cx, curY, cw - 5, rowH, listTop, listBot, () -> {
					s.builderStructureId = targetId;
					this.matScroll = 0.0;
					this.targetMatScroll = 0.0;
					JsonObject obj = new JsonObject();
					obj.addProperty("id", targetId);
					sendAction("builder_select_structure", obj);
				});
			}
			curY += rowStep;
		}
		if (cw > 2 && listBot > listTop) {
			ctx.disableScissor();
		}

		if (this.maxListScroll > 1.0) {
			drawScrollbar(ctx, cx + cw - 2, listTop, listH, totalH, this.listScroll, this.maxListScroll);
		}
	}

	private void renderRightInspector(DrawContext ctx, ClientStateSnapshot s, int mx, int my) {
		int rx = panelX + catalogW + 7;
		int rw = panelW - catalogW - 14;
		int curY = panelY + headerH + 5;

		StructureEntry entry = HouseBuilderCatalog.getById(s.builderStructureId);
		if (entry == null) {
			List<StructureEntry> all = HouseBuilderCatalog.getAll();
			if (all.isEmpty()) return;
			entry = all.get(0);
		}

		// 1. Live Rotating Isometric 3D Miniature Viewport (adaptive height for all GUI scales)
		int viewH = (panelH < 292) ? 46 : 62;
		this.turntableBoxX = rx;
		this.turntableBoxY = curY;
		this.turntableBoxW = rw;
		this.turntableBoxH = viewH;

		CrimsonTheme.drawRoundedGradient(ctx, rx, curY, rw, viewH, 5.5F, 0xEE081018, 0xEE0E1A26);
		CrimsonTheme.drawRoundedOutline(ctx, rx, curY, rw, viewH, 5.5F, 0.6F, 0x7738E8B0);

		renderIsometricMiniature(ctx, entry, rx, curY, rw, viewH);

		// Overlay Title & Size Pill on Turntable
		int rot = s.builderPreviewActive ? s.builderPreviewRot : s.builderRotation;
		int rotSx = HouseBuilderCatalog.rotatedSizeX(entry, rot);
		int rotSz = HouseBuilderCatalog.rotatedSizeZ(entry, rot);

		String nameTitle = trimToWidth(entry.displayName(langIndonesian), rw - 52);
		ctx.drawTextWithShadow(this.textRenderer, nameTitle, rx + 6, curY + 5, 0xFFF4FAFF);
		String dimLabel = rotSx + "x" + entry.sizeY + "x" + rotSz + " · " + formatCount(entry.solidBlockCount) + " blk";
		ctx.getMatrices().pushMatrix();
		ctx.getMatrices().translate(rx + 6, curY + 15.5F);
		ctx.getMatrices().scale(0.76F, 0.76F);
		ctx.drawTextWithShadow(this.textRenderer, dimLabel, 0, 0, 0xFF8CD8FF);
		ctx.getMatrices().popMatrix();

		// Rotate +90° corner chip inside viewport
		String rotChip = "↻ " + rot + "°";
		int rotW = this.textRenderer.getWidth(rotChip) + 10;
		int rotX = rx + rw - rotW - 4;
		int rotY = curY + 4;
		boolean rotHov = inRect(mx, my, rotX, rotY, rotW, 15);
		CrimsonTheme.drawRoundedRect(ctx, rotX, rotY, rotW, 15, 4.0F, rotHov ? 0xDD1E3A52 : 0xAA0C1B28);
		CrimsonTheme.drawRoundedOutline(ctx, rotX, rotY, rotW, 15, 4.0F, 0.5F, 0xAA58A6FF);
		ctx.drawTextWithShadow(this.textRenderer, rotChip, rotX + 5, rotY + 4, 0xFFE6F4FF);
		clickZones.add(new ClickZone(rotX, rotY, rotW, 15, () -> {
			JsonObject o = new JsonObject();
			o.addProperty("delta", 90);
			sendAction("builder_rotate", o);
		}));

		String dragHint = langIndonesian ? "Seret untuk putar 3D" : "Drag to spin 3D model";
		ctx.getMatrices().pushMatrix();
		float dhw = this.textRenderer.getWidth(dragHint) * 0.72F;
		ctx.getMatrices().translate(rx + rw - dhw - 5, curY + viewH - 10.0F);
		ctx.getMatrices().scale(0.72F, 0.72F);
		ctx.drawTextWithShadow(this.textRenderer, dragHint, 0, 0, 0x9994B4CC);
		ctx.getMatrices().popMatrix();

		curY += viewH + 5;

		// 2. Block Source Toggle: Free & Infinite vs Survival Inventory
		int halfW = (rw - 4) / 2;
		PlayerInventory inv = this.client != null && this.client.player != null
				? this.client.player.getInventory() : null;
		int bagPct = inv != null ? BuilderPreviewWorldRenderer.computeBagPercent(inv, entry) : 0;

		String freeLbl = langIndonesian ? "✦ Gratis" : "✦ Free Mode";
		String bagPrefix = s.builderPullContainers
				? (langIndonesian ? "Tas+BP (" : "Bag+BP (")
				: (langIndonesian ? "Tas (" : "Bag (");
		String bagLbl = bagPrefix + bagPct + "%)";

		boolean isInv = s.builderConsumeInventory;
		boolean freeHov = inRect(mx, my, rx, curY, halfW, 17);
		boolean bagHov = inRect(mx, my, rx + halfW + 4, curY, rw - halfW - 4, 17);

		CrimsonTheme.drawButton(ctx, this.textRenderer, rx, curY, halfW, 17, freeLbl,
				!isInv ? 0xFF1F9D68 : 0xFF222A35, freeHov);
		CrimsonTheme.drawButton(ctx, this.textRenderer, rx + halfW + 4, curY, rw - halfW - 4, 17, bagLbl,
				isInv ? 0xFFD9822B : 0xFF222A35, bagHov);

		clickZones.add(new ClickZone(rx, curY, halfW, 17, () -> {
			if (s.builderConsumeInventory) {
				JsonObject o = new JsonObject();
				o.addProperty("inventory", false);
				sendAction("builder_set_source", o);
			}
		}));
		clickZones.add(new ClickZone(rx + halfW + 4, curY, rw - halfW - 4, 17, () -> {
			if (!s.builderConsumeInventory) {
				JsonObject o = new JsonObject();
				o.addProperty("inventory", true);
				sendAction("builder_set_source", o);
			}
		}));
		curY += 20;

		// 3. Speed Selector Row (1..5 + Instant)
		CrimsonTheme.drawRoundedRect(ctx, rx, curY, rw, 16, 4.0F, CrimsonTheme.withAlpha(CrimsonTheme.BG_INPUT, 190));
		String spdLabel = langIndonesian ? "Kecepatan:" : "Speed:";
		ctx.getMatrices().pushMatrix();
		ctx.getMatrices().translate(rx + 5, curY + 4.5F);
		ctx.getMatrices().scale(0.78F, 0.78F);
		ctx.drawTextWithShadow(this.textRenderer, spdLabel, 0, 0, CrimsonTheme.TEXT_SECONDARY);
		ctx.getMatrices().popMatrix();

		int spdStart = rx + 48;
		int spdTotalW = rw - 51;
		String[] spdNames = { "1", "2", "3", "4", "5", langIndonesian ? "Instan" : "Instant" };
		int unitW = (spdTotalW - 14) / 6;
		int sxCursor = spdStart;
		for (int i = 0; i < 6; i++) {
			final int spdVal = i + 1;
			int bw = (i == 5) ? (rx + rw - 3 - sxCursor) : Math.max(13, unitW - 2);
			boolean sel = (s.builderSpeed == spdVal);
			boolean hov = inRect(mx, my, sxCursor, curY + 2, bw, 12);
			int bg = sel ? (spdVal == 6 ? 0xFFD97706 : CrimsonTheme.CRIMSON)
					: (hov ? CrimsonTheme.BG_CARD_HOVER : 0x66161C26);
			CrimsonTheme.drawRoundedRect(ctx, sxCursor, curY + 2, bw, 12, 3.0F, bg);
			ctx.getMatrices().pushMatrix();
			float sc = 0.75F;
			float tw = this.textRenderer.getWidth(spdNames[i]) * sc;
			ctx.getMatrices().translate(sxCursor + (bw - tw) * 0.5F, curY + 4.8F);
			ctx.getMatrices().scale(sc, sc);
			ctx.drawTextWithShadow(this.textRenderer, spdNames[i], 0, 0, sel ? 0xFFFFFFFF : CrimsonTheme.TEXT_SECONDARY);
			ctx.getMatrices().popMatrix();

			clickZones.add(new ClickZone(sxCursor, curY + 2, bw, 12, () -> {
				JsonObject o = new JsonObject();
				o.addProperty("value", spdVal);
				sendAction("builder_set_speed", o);
			}));
			sxCursor += bw + 2;
		}
		curY += 19;

		// 4. v2 Terrain & Container Synergy + Particles & Clear Air Compact Toggles
		String fndLbl = (langIndonesian ? "Fondasi: " : "Foundation: ") + (s.builderAutoFoundation ? "ON" : "OFF");
		String pullLbl = (langIndonesian ? "BP+Peti: " : "BP+Chests: ") + (s.builderPullContainers ? "ON" : "OFF");
		CrimsonTheme.drawSubtleButton(ctx, this.textRenderer, rx, curY, halfW, 14, fndLbl, s.builderAutoFoundation,
				inRect(mx, my, rx, curY, halfW, 14));
		CrimsonTheme.drawSubtleButton(ctx, this.textRenderer, rx + halfW + 4, curY, rw - halfW - 4, 14, pullLbl, s.builderPullContainers,
				inRect(mx, my, rx + halfW + 4, curY, rw - halfW - 4, 14));
		clickZones.add(new ClickZone(rx, curY, halfW, 14, () -> sendAction("builder_toggle_foundation", new JsonObject())));
		clickZones.add(new ClickZone(rx + halfW + 4, curY, rw - halfW - 4, 14, () -> sendAction("builder_toggle_pull_containers", new JsonObject())));
		curY += 16;

		String partLbl = (langIndonesian ? "Partikel: " : "Particles: ") + (s.builderParticles ? "ON" : "OFF");
		String airLbl = (langIndonesian ? "Bersih Ruang: " : "Clear Air: ") + (s.builderClearAir ? "ON" : "OFF");
		CrimsonTheme.drawSubtleButton(ctx, this.textRenderer, rx, curY, halfW, 14, partLbl, s.builderParticles,
				inRect(mx, my, rx, curY, halfW, 14));
		CrimsonTheme.drawSubtleButton(ctx, this.textRenderer, rx + halfW + 4, curY, rw - halfW - 4, 14, airLbl, s.builderClearAir,
				inRect(mx, my, rx + halfW + 4, curY, rw - halfW - 4, 14));
		clickZones.add(new ClickZone(rx, curY, halfW, 14, () -> sendAction("builder_toggle_particles", new JsonObject())));
		clickZones.add(new ClickZone(rx + halfW + 4, curY, rw - halfW - 4, 14, () -> sendAction("builder_toggle_clear_air", new JsonObject())));
		curY += 16;

		// Reserve Sticky Bottom Action Area (46px)
		int actionTop = panelY + panelH - 48;

		// 5. Scrollable Material Requirements List (fills remaining vertical space cleanly!)
		int matTop = curY;
		int matBot = Math.max(matTop + 22, actionTop - 4);
		int matH = matBot - matTop;

		CrimsonTheme.drawRoundedRect(ctx, rx, matTop, rw, matH, 4.5F, CrimsonTheme.withAlpha(CrimsonTheme.BG_CARD, 210));
		CrimsonTheme.drawRoundedOutline(ctx, rx, matTop, rw, matH, 4.5F, 0.5F, CrimsonTheme.BORDER_SUBTLE);

		Map<Item, Integer> reqMap = entry.getRequiredMaterials();
		List<Map.Entry<Item, Integer>> mats = new ArrayList<>(reqMap.entrySet());
		mats.sort(Comparator.<Map.Entry<Item, Integer>>comparingInt(Map.Entry::getValue).reversed());

		int mRowH = 18;
		int mTotalH = mats.size() * mRowH + 4;
		this.maxMatScroll = Math.max(0.0, mTotalH - matH);

		if (rw > 4 && matBot - 1 > matTop + 1) {
			ctx.enableScissor(rx + 1, matTop + 1, rx + rw - 1, matBot - 1);
			int myCursor = matTop + 2 - (int) Math.round(this.matScroll);
			for (Map.Entry<Item, Integer> me : mats) {
				if (myCursor + mRowH > matTop && myCursor < matBot) {
					Item item = me.getKey();
					int need = me.getValue();
					int have = BuilderPreviewWorldRenderer.countItemAvailableClient(inv, item);
					ItemStack stack = new ItemStack(item);

					ctx.drawItem(stack, rx + 4, myCursor + 1);

					if (my >= matTop && my < matBot && inRect(mx, my, rx + 2, myCursor, rw - 6, mRowH)) {
						this.hoveredTooltipStack = stack;
					}

					String countBadge = isInv ? (formatCount(have) + " of " + formatCount(need)) : ("x" + formatCount(need));
					int countCol = !isInv ? CrimsonTheme.TEXT_SECONDARY
							: (have >= need ? 0xFF23D17B : (have > 0 ? 0xFFFFB838 : 0xFFFF5C77));
					int countW = Math.round(this.textRenderer.getWidth(countBadge) * 0.78F);

					String itemName = trimToWidth(stack.getName().getString(), rw - countW - 30);
					ctx.getMatrices().pushMatrix();
					ctx.getMatrices().translate(rx + 22, myCursor + 5.0F);
					ctx.getMatrices().scale(0.78F, 0.78F);
					ctx.drawTextWithShadow(this.textRenderer, itemName, 0, 0, CrimsonTheme.TEXT_PRIMARY);
					ctx.getMatrices().popMatrix();

					ctx.getMatrices().pushMatrix();
					ctx.getMatrices().translate(rx + rw - countW - 6, myCursor + 5.0F);
					ctx.getMatrices().scale(0.78F, 0.78F);
					ctx.drawTextWithShadow(this.textRenderer, countBadge, 0, 0, countCol);
					ctx.getMatrices().popMatrix();
				}
				myCursor += mRowH;
			}
			ctx.disableScissor();
		}

		if (this.maxMatScroll > 1.0) {
			drawScrollbar(ctx, rx + rw - 3, matTop + 2, matH - 4, mTotalH, this.matScroll, this.maxMatScroll);
		}

		// 6. Bottom Sticky Action Buttons (2 clean rows)
		int thirdW = (rw - 6) / 3;
		String snapLbl = langIndonesian ? "📍 Pasang Disini" : "📍 Snap Here";
		String undoLbl = (langIndonesian ? "↩ Undo" : "↩ Undo") + (s.builderUndoCount > 0 ? " (" + s.builderUndoCount + ")" : "");
		String wandLbl = s.builderHasWand
				? (langIndonesian ? "🧹 Hapus Ghost" : "🧹 Clear Ghost")
				: (langIndonesian ? "🪄 Ambil Wand" : "🪄 Get Wand");

		CrimsonTheme.drawSubtleButton(ctx, this.textRenderer, rx, actionTop, thirdW, 18, snapLbl,
				s.builderPreviewActive, inRect(mx, my, rx, actionTop, thirdW, 18));
		clickZones.add(new ClickZone(rx, actionTop, thirdW, 18,
				() -> sendAction("builder_snap_here", new JsonObject())));

		int b2x = rx + thirdW + 3;
		CrimsonTheme.drawSubtleButton(ctx, this.textRenderer, b2x, actionTop, thirdW, 18, wandLbl,
				!s.builderHasWand, inRect(mx, my, b2x, actionTop, thirdW, 18));
		clickZones.add(new ClickZone(b2x, actionTop, thirdW, 18, () -> {
			if (s.builderHasWand) {
				sendAction("builder_clear_preview", new JsonObject());
			} else {
				sendAction("builder_claim_wand", new JsonObject());
			}
		}));

		int b3x = b2x + thirdW + 3;
		int b3w = rx + rw - b3x;
		CrimsonTheme.drawSubtleButton(ctx, this.textRenderer, b3x, actionTop, b3w, 18, undoLbl,
				s.builderUndoCount > 0, inRect(mx, my, b3x, actionTop, b3w, 18));
		clickZones.add(new ClickZone(b3x, actionTop, b3w, 18, () -> {
			if (s.builderUndoCount > 0) {
				sendAction("builder_undo", new JsonObject());
			}
		}));

		// Primary CTA button (Row 2)
		int ctaY = actionTop + 21;
		if (s.builderBuildingActive) {
			String stopLbl = (langIndonesian ? "⏹ Hentikan Pembangunan (" : "⏹ Cancel Active Build (")
					+ Math.min(s.builderBuildingLayer + 1, s.builderBuildingTotalLayers)
					+ " of " + s.builderBuildingTotalLayers + ")";
			CrimsonTheme.drawButton(ctx, this.textRenderer, rx, ctaY, rw, 21, stopLbl,
					0xFFD92D4B, inRect(mx, my, rx, ctaY, rw, 21));
			clickZones.add(new ClickZone(rx, ctaY, rw, 21,
					() -> sendAction("builder_cancel_build", new JsonObject())));
		} else if (!s.builderPreviewActive) {
			String prevCta = langIndonesian
					? "📍 PASANG PRATINJAU 3D DI DUNIA"
					: "📍 PLACE 3D PREVIEW IN WORLD";
			CrimsonTheme.drawButton(ctx, this.textRenderer, rx, ctaY, rw, 21, prevCta,
					0xFF1F7EA8, inRect(mx, my, rx, ctaY, rw, 21));
			clickZones.add(new ClickZone(rx, ctaY, rw, 21, () -> {
				sendAction("builder_snap_here", new JsonObject());
				s.builderInspectMode = true;
				updateSearchVisibility();
			}));
		} else {
			String buildCta = (langIndonesian ? "⚒ BANGUN SEKARANG (" : "⚒ BUILD STRUCTURE (")
					+ s.builderPreviewX + ", " + s.builderPreviewY + ", " + s.builderPreviewZ + ")";
			CrimsonTheme.drawButton(ctx, this.textRenderer, rx, ctaY, rw, 21, trimToWidth(buildCta, rw - 10),
					0xFF19A96B, inRect(mx, my, rx, ctaY, rw, 21));
			clickZones.add(new ClickZone(rx, ctaY, rw, 21, () -> {
				sendAction("builder_confirm_build", new JsonObject());
				this.close();
			}));
		}
	}

	// ==================== MODE 2: COMPACT 3D WORLD INSPECT BAR ====================

	private void renderInspectBarMode(DrawContext ctx, ClientStateSnapshot s, int mx, int my) {
		int barW = Math.min(548, this.width - 16);
		int barH = 54;
		int barX = (this.width - barW) / 2;
		int barY = this.height - barH - 8;

		CrimsonTheme.drawRoundedGradient(ctx, barX, barY, barW, barH, 7.0F, 0xE608111B, 0xEE0D1926);
		CrimsonTheme.drawRoundedOutline(ctx, barX, barY, barW, barH, 7.0F, 0.7F, 0xBB38E8B0);

		StructureEntry entry = HouseBuilderCatalog.getById(s.builderStructureId);
		String dispName = entry != null ? entry.displayName(langIndonesian) : s.builderStructureId;
		int rot = s.builderPreviewActive ? s.builderPreviewRot : s.builderRotation;
		int rx = entry != null ? HouseBuilderCatalog.rotatedSizeX(entry, rot) : 0;
		int ry = entry != null ? entry.sizeY : 0;
		int rz = entry != null ? HouseBuilderCatalog.rotatedSizeZ(entry, rot) : 0;

		String anchorText = s.builderPreviewActive
				? ("(" + s.builderPreviewX + ", " + s.builderPreviewY + ", " + s.builderPreviewZ + ") · " + rot + "°")
				: (langIndonesian ? "Belum dipasang" : "No anchor yet");
		String infoLine = "✦ " + dispName + " · " + rx + "x" + ry + "x" + rz + " · " + anchorText;
		ctx.drawTextWithShadow(this.textRenderer, trimToWidth(infoLine, barW - 185), barX + 10, barY + 7, 0xFFF2FAFF);

		// Top-right controls on Inspect Bar: Mode Toggle + Studio + Close
		int closeX = barX + barW - 24;
		int topBtnY = barY + 5;
		CrimsonTheme.drawSubtleButton(ctx, this.textRenderer, closeX, topBtnY, 18, 16, "✕", false,
				inRect(mx, my, closeX, topBtnY, 18, 16));
		clickZones.add(new ClickZone(closeX, topBtnY, 18, 16, this::close));

		String studioLbl = langIndonesian ? "⬅ Katalog" : "⬅ Catalog";
		int studioW = this.textRenderer.getWidth(studioLbl) + 12;
		int studioX = closeX - 4 - studioW;
		CrimsonTheme.drawSubtleButton(ctx, this.textRenderer, studioX, topBtnY, studioW, 16, studioLbl, true,
				inRect(mx, my, studioX, topBtnY, studioW, 16));
		clickZones.add(new ClickZone(studioX, topBtnY, studioW, 16, () -> {
			s.builderInspectMode = false;
			updateSearchVisibility();
		}));

		String srcLbl = s.builderConsumeInventory ? "🎒 Bag" : "✦ Free";
		int srcW = this.textRenderer.getWidth(srcLbl) + 12;
		int srcX = studioX - 4 - srcW;
		CrimsonTheme.drawSubtleButton(ctx, this.textRenderer, srcX, topBtnY, srcW, 16, srcLbl,
				!s.builderConsumeInventory, inRect(mx, my, srcX, topBtnY, srcW, 16));
		clickZones.add(new ClickZone(srcX, topBtnY, srcW, 16,
				() -> sendAction("builder_toggle_source", new JsonObject())));

		// Row 2: Snap, Rotate, Nudge X/Y/Z, Clear, Undo, BUILD!
		int rowY = barY + 27;
		int xCur = barX + 8;

		xCur = addInspectBtn(ctx, xCur, rowY, langIndonesian ? "📍 Pasang" : "📍 Snap", mx, my,
				() -> sendAction("builder_snap_here", new JsonObject()));
		xCur = addInspectBtn(ctx, xCur, rowY, "↻ 90°", mx, my, () -> {
			JsonObject o = new JsonObject();
			o.addProperty("delta", 90);
			sendAction("builder_rotate", o);
		});
		xCur = addInspectBtn(ctx, xCur, rowY, "X-", mx, my, () -> sendNudge(-1, 0, 0));
		xCur = addInspectBtn(ctx, xCur, rowY, "X+", mx, my, () -> sendNudge(1, 0, 0));
		xCur = addInspectBtn(ctx, xCur, rowY, "Y-", mx, my, () -> sendNudge(0, -1, 0));
		xCur = addInspectBtn(ctx, xCur, rowY, "Y+", mx, my, () -> sendNudge(0, 1, 0));
		xCur = addInspectBtn(ctx, xCur, rowY, "Z-", mx, my, () -> sendNudge(0, 0, -1));
		xCur = addInspectBtn(ctx, xCur, rowY, "Z+", mx, my, () -> sendNudge(0, 0, 1));

		if (s.builderUndoCount > 0) {
			xCur = addInspectBtn(ctx, xCur, rowY, "↩ Undo", mx, my,
					() -> sendAction("builder_undo", new JsonObject()));
		} else {
			xCur = addInspectBtn(ctx, xCur, rowY, "🧹", mx, my,
					() -> sendAction("builder_clear_preview", new JsonObject()));
		}

		int remW = Math.max(68, (barX + barW - 8) - xCur);
		if (s.builderBuildingActive) {
			String stop = langIndonesian ? "⏹ Hentikan" : "⏹ Cancel Build";
			CrimsonTheme.drawButton(ctx, this.textRenderer, xCur, rowY, remW, 20, stop,
					0xFFD92D4B, inRect(mx, my, xCur, rowY, remW, 20));
			clickZones.add(new ClickZone(xCur, rowY, remW, 20,
					() -> sendAction("builder_cancel_build", new JsonObject())));
		} else {
			String build = langIndonesian ? "⚒ BANGUN!" : "⚒ BUILD NOW";
			CrimsonTheme.drawButton(ctx, this.textRenderer, xCur, rowY, remW, 20, build,
					0xFF19A96B, inRect(mx, my, xCur, rowY, remW, 20));
			clickZones.add(new ClickZone(xCur, rowY, remW, 20, () -> {
				if (!s.builderPreviewActive) {
					sendAction("builder_snap_here", new JsonObject());
				} else {
					sendAction("builder_confirm_build", new JsonObject());
					this.close();
				}
			}));
		}
	}

	private int addInspectBtn(DrawContext ctx, int x, int y, String label, int mx, int my, Runnable onClick) {
		int w = Math.max(20, this.textRenderer.getWidth(label) + 9);
		CrimsonTheme.drawSubtleButton(ctx, this.textRenderer, x, y, w, 20, label, false, inRect(mx, my, x, y, w, 20));
		clickZones.add(new ClickZone(x, y, w, 20, onClick));
		return x + w + 3;
	}

	// ==================== LIVE ISOMETRIC 3D VOXEL TURNTABLE ====================

	private void renderIsometricMiniature(DrawContext ctx, StructureEntry entry, int vx, int vy, int vw, int vh) {
		if (vw <= 4 || vh <= 4) {
			return;
		}
		ensureMiniModel(entry);
		List<MiniVoxel> voxels = cachedMiniVoxels;
		if (voxels.isEmpty()) {
			return;
		}

		ctx.enableScissor(vx + 1, vy + 1, vx + vw - 1, vy + vh - 1);

		// Subtle blueprint floor ellipse glow
		CrimsonTheme.drawCircle(ctx, vx + vw * 0.52F, vy + vh * 0.72F, Math.min(vw, vh) * 0.30F, 0x1A38E8B0);

		float cos = MathHelper.cos(this.turntableYaw);
		float sin = MathHelper.sin(this.turntableYaw);
		float scale = Math.min((vw * 0.56F) / cachedMiniSpan, (vh * 0.68F) / cachedMiniSpan);
		int pxSize = Math.max(2, Math.round(scale * 0.92F));

		float centerX = vx + vw * 0.52F;
		float centerY = vy + vh * 0.62F;

		List<ProjectedVoxel> projected = new ArrayList<>(voxels.size());
		for (MiniVoxel mv : voxels) {
			float rx = mv.x * cos - mv.z * sin;
			float rz = mv.x * sin + mv.z * cos;
			float isoX = (rx - rz) * 0.866F * scale;
			float isoY = ((rx + rz) * 0.44F - mv.y * 0.90F) * scale;
			float depth = (rx + rz) + mv.y * 0.65F;
			projected.add(new ProjectedVoxel(
					depth,
					Math.round(centerX + isoX) - pxSize / 2,
					Math.round(centerY + isoY) - pxSize / 2,
					pxSize,
					mv.topCol,
					(rx + rz >= 0) ? mv.rightCol : mv.leftCol
			));
		}

		projected.sort((a, b) -> Float.compare(a.depth, b.depth));
		for (ProjectedVoxel pv : projected) {
			int s = pv.szPx;
			int half = Math.max(1, s / 2);
			ctx.fill(pv.sx, pv.sy + half, pv.sx + s, pv.sy + s + 1, pv.sideCol);
			ctx.fill(pv.sx, pv.sy, pv.sx + s, pv.sy + half, pv.topCol);
		}

		ctx.disableScissor();
	}

	private static void ensureMiniModel(StructureEntry entry) {
		if (entry.id.equals(cachedMiniId)) {
			return;
		}

		int maxGrid = 18;
		int maxDim = Math.max(1, Math.max(entry.sizeX, Math.max(entry.sizeY, entry.sizeZ)));
		int step = Math.max(1, (maxDim + maxGrid - 1) / maxGrid);
		int gx = Math.max(1, (entry.sizeX + step - 1) / step);
		int gy = Math.max(1, (entry.sizeY + step - 1) / step);
		int gz = Math.max(1, (entry.sizeZ + step - 1) / step);

		int[][][] grid = new int[gx][gy][gz];
		int count = entry.cuboidCount();
		for (int i = 0; i < count; i++) {
			int sid = entry.stateIdAt(i);
			if (sid <= 0) continue;
			int col = HouseBuilderCatalog.getPreviewColor(sid);
			if (col == 0) continue;
			int x0 = entry.x0(i) / step, x1 = Math.min(gx - 1, entry.x1(i) / step);
			int y0 = entry.y0(i) / step, y1 = Math.min(gy - 1, entry.y1(i) / step);
			int z0 = entry.z0(i) / step, z1 = Math.min(gz - 1, entry.z1(i) / step);
			for (int x = x0; x <= x1; x++) {
				for (int y = y0; y <= y1; y++) {
					for (int z = z0; z <= z1; z++) {
						grid[x][y][z] = col;
					}
				}
			}
		}

		float midX = (gx - 1) * 0.5F;
		float midY = (gy - 1) * 0.35F;
		float midZ = (gz - 1) * 0.5F;
		List<MiniVoxel> surface = new ArrayList<>(512);

		for (int x = 0; x < gx; x++) {
			for (int y = 0; y < gy; y++) {
				for (int z = 0; z < gz; z++) {
					int c = grid[x][y][z];
					if (c == 0) continue;
					// Keep only exposed surface voxels for ultra-fast rendering!
					boolean exposed = (x == 0 || x == gx - 1 || y == 0 || y == gy - 1 || z == 0 || z == gz - 1)
							|| grid[x - 1][y][z] == 0 || grid[x + 1][y][z] == 0
							|| grid[x][y - 1][z] == 0 || grid[x][y + 1][z] == 0
							|| grid[x][y][z - 1] == 0 || grid[x][y][z + 1] == 0;
					if (exposed) {
						surface.add(new MiniVoxel(
								x - midX, y - midY, z - midZ,
								tintOpaque(c, 1.08F),
								tintOpaque(c, 0.78F),
								tintOpaque(c, 0.64F)
						));
					}
				}
			}
		}

		cachedMiniSpan = Math.max(8.0F, Math.max(gx, Math.max(gy, gz)) * 1.35F);
		cachedMiniVoxels = surface;
		cachedMiniId = entry.id;
	}

	private static int tintOpaque(int argb, float mult) {
		int r = MathHelper.clamp(Math.round(((argb >>> 16) & 0xFF) * mult), 0, 255);
		int g = MathHelper.clamp(Math.round(((argb >>> 8) & 0xFF) * mult), 0, 255);
		int b = MathHelper.clamp(Math.round((argb & 0xFF) * mult), 0, 255);
		return 0xFF000000 | (r << 16) | (g << 8) | b;
	}

	// ==================== TOAST NOTIFICATION ====================

	private static void drawScrollbar(DrawContext ctx, int x, int y, int trackH, int contentH, double scroll, double maxScroll) {
		if (trackH <= 8 || contentH <= trackH) return;
		CrimsonTheme.drawRoundedRect(ctx, x, y, 2.5F, trackH, 1.25F, CrimsonTheme.withAlpha(CrimsonTheme.BORDER_SUBTLE, 110));
		int thumbH = Math.max(14, (int) ((trackH / (double) contentH) * trackH));
		int thumbY = y + (int) ((scroll / Math.max(1.0, maxScroll)) * (trackH - thumbH));
		CrimsonTheme.drawRoundedRect(ctx, x, thumbY, 2.5F, thumbH, 1.25F, CrimsonTheme.CRIMSON_BRIGHT);
	}

	private void renderToastBanner(DrawContext ctx, ClientStateSnapshot s) {
		long now = System.currentTimeMillis();
		if (s.toastText == null || s.toastText.isEmpty() || now >= s.toastExpireMs) {
			return;
		}
		long left = s.toastExpireMs - now;
		float alpha = left < 450L ? (left / 450.0F) : 1.0F;
		int a = MathHelper.clamp(Math.round(alpha * 238.0F), 0, 238);
		int tw = this.textRenderer.getWidth(s.toastText) + 22;
		int tx = (this.width - tw) / 2;
		int ty = s.builderInspectMode ? 12 : Math.max(4, panelY - 22);
		int border = s.toastOk ? CrimsonTheme.withAlpha(0xFF23D17B, a) : CrimsonTheme.withAlpha(0xFFFF4264, a);
		CrimsonTheme.drawRoundedRect(ctx, tx, ty, tw, 18, 5.0F, CrimsonTheme.withAlpha(0xFF09131D, a));
		CrimsonTheme.drawRoundedOutline(ctx, tx, ty, tw, 18, 5.0F, 0.6F, border);
		ctx.drawTextWithShadow(this.textRenderer, s.toastText, tx + 11, ty + 5,
				CrimsonTheme.withAlpha(s.toastOk ? 0xFFE6FFF4 : 0xFFFFE6EA, a));
	}

	// ==================== INPUT EVENTS ====================

	@Override
	public boolean mouseClicked(Click click, boolean doubled) {
		double mx = click.x();
		double my = click.y();

		if (this.searchInput != null && this.searchInput.isVisible()) {
			boolean insideSearch = inRect(mx, my, this.searchInput.getX() - 12, this.searchInput.getY() - 5,
					this.searchInput.getWidth() + 20, 18);
			this.searchInput.setFocused(insideSearch);
			if (insideSearch && this.searchInput.mouseClicked(click, doubled)) {
				return true;
			}
		}

		if (click.button() == 0) {
			for (int i = clickZones.size() - 1; i >= 0; i--) {
				ClickZone cz = clickZones.get(i);
				if (cz.contains(mx, my)) {
					playClickSound();
					cz.action().run();
					return true;
				}
			}
			if (!ClientStateSnapshot.INSTANCE.builderInspectMode
					&& inRect(mx, my, turntableBoxX, turntableBoxY, turntableBoxW, turntableBoxH)) {
				this.draggingTurntable = true;
				return true;
			}
		}
		return super.mouseClicked(click, doubled);
	}

	@Override
	public boolean mouseDragged(Click click, double deltaX, double deltaY) {
		if (click.button() == 0 && this.draggingTurntable) {
			this.turntableYaw = (this.turntableYaw + (float) deltaX * 0.025F) % MathHelper.TAU;
			return true;
		}
		return super.mouseDragged(click, deltaX, deltaY);
	}

	@Override
	public boolean mouseReleased(Click click) {
		if (click.button() == 0 && this.draggingTurntable) {
			this.draggingTurntable = false;
			return true;
		}
		return super.mouseReleased(click);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
		if (ClientStateSnapshot.INSTANCE.builderInspectMode) {
			return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
		}
		double step = verticalAmount * 24.0;
		if (inRect(mouseX, mouseY, panelX, panelY + headerH, catalogW, panelH - headerH)) {
			this.targetListScroll = Math.max(0.0, Math.min(this.maxListScroll, this.targetListScroll - step));
			return true;
		}
		if (inRect(mouseX, mouseY, panelX + catalogW, panelY + headerH, panelW - catalogW, panelH - headerH)) {
			this.targetMatScroll = Math.max(0.0, Math.min(this.maxMatScroll, this.targetMatScroll - step));
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
	}

	@Override
	public boolean keyPressed(KeyInput input) {
		if (this.searchInput != null && this.searchInput.isVisible() && this.searchInput.isFocused()) {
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
		}
		return super.keyPressed(input);
	}

	@Override
	public boolean charTyped(CharInput input) {
		if (this.searchInput != null && this.searchInput.isVisible() && this.searchInput.isFocused()) {
			if (this.searchInput.charTyped(input)) {
				return true;
			}
		}
		return super.charTyped(input);
	}

	// ==================== CATALOG HELPERS ====================

	private static List<StructureEntry> filterCatalog(int catIdx, String subFilter, String query) {
		String catId = CATEGORY_IDS[MathHelper.clamp(catIdx, 0, CATEGORY_IDS.length - 1)];
		String sub = subFilter == null ? "all" : subFilter.toLowerCase(Locale.ROOT);
		String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);

		List<StructureEntry> out = new ArrayList<>();
		for (StructureEntry e : HouseBuilderCatalog.getAll()) {
			if (!catId.equals(e.category)) continue;
			if (!"all".equals(sub)) {
				if (!sub.equalsIgnoreCase(e.subGroup)) continue;
			}
			if (!q.isEmpty()) {
				boolean hit = e.nameEn.toLowerCase(Locale.ROOT).contains(q)
						|| e.nameId.toLowerCase(Locale.ROOT).contains(q)
						|| e.id.toLowerCase(Locale.ROOT).contains(q)
						|| e.subGroup.toLowerCase(Locale.ROOT).contains(q)
						|| e.subGroupEn.toLowerCase(Locale.ROOT).contains(q)
						|| e.subGroupId.toLowerCase(Locale.ROOT).contains(q);
				if (!hit) continue;
			}
			out.add(e);
		}
		return out;
	}

	private static String shortSubLabel(String sub, int maxPx) {
		return switch (sub) {
			case "all" -> "All";
			case "medieval" -> maxPx < 42 ? "Med" : "Medieval";
			case "modern" -> maxPx < 42 ? "Mod" : "Modern";
			case "japanese" -> maxPx < 42 ? "Jpn" : "Japan";
			case "fantasy" -> maxPx < 42 ? "Fan" : "Fantasy";
			case "nordic" -> maxPx < 42 ? "Nor" : "Nordic";
			case "desert" -> maxPx < 42 ? "Des" : "Desert";
			case "tropical" -> maxPx < 42 ? "Trp" : "Tropic";
			case "steampunk" -> maxPx < 46 ? "Stm" : "Steam";
			case "fountain" -> maxPx < 44 ? "Ftn" : "Fountain";
			case "windmill" -> maxPx < 44 ? "Mill" : "Windmill";
			default -> capitalize(sub);
		};
	}

	private static int themeAccentColor(String theme, String category) {
		return switch (theme) {
			case "medieval", "rustic" -> 0xFFD99B4E;
			case "modern" -> 0xFF38C9FF;
			case "japanese", "asian" -> 0xFFFF7EB6;
			case "fantasy", "special" -> 0xFFC86BFF;
			case "nordic" -> 0xFF7DD3FC;
			case "desert" -> 0xFFF5C451;
			case "tropical" -> 0xFF23D17B;
			case "steampunk" -> 0xFFE07A38;
			default -> switch (category) {
				case "nature" -> 0xFF38D98A;
				case "general" -> 0xFF58A6FF;
				case "custom" -> 0xFF2AE4FF;
				default -> 0xFF38E8B0;
			};
		};
	}

	private static String capitalize(String s) {
		if (s == null || s.isEmpty()) return "";
		return Character.toUpperCase(s.charAt(0)) + s.substring(1);
	}

	private static String formatCount(int n) {
		return String.format(Locale.US, "%,d", n);
	}

	private String trimToWidth(String text, int maxW) {
		if (maxW <= 8 || this.textRenderer.getWidth(text) <= maxW) {
			return text;
		}
		return this.textRenderer.trimToWidth(text, maxW - 6) + "..";
	}

	private void addClippedClick(int x, int y, int w, int h, int clipTop, int clipBot, Runnable action) {
		if (y + h <= clipTop || y >= clipBot) return;
		int cy1 = Math.max(clipTop, y);
		int cy2 = Math.min(clipBot, y + h);
		if (cy2 > cy1) {
			clickZones.add(new ClickZone(x, cy1, w, cy2 - cy1, action));
		}
	}

	private static boolean inRect(double mx, double my, int x, int y, int w, int h) {
		return mx >= x && mx < x + w && my >= y && my < y + h;
	}

	private static void sendNudge(int dx, int dy, int dz) {
		JsonObject o = new JsonObject();
		o.addProperty("dx", dx);
		o.addProperty("dy", dy);
		o.addProperty("dz", dz);
		sendAction("builder_nudge", o);
	}

	private static void sendAction(String action, JsonObject obj) {
		if (ClientPlayNetworking.canSend(HardcoreNetworking.ActionC2SPayload.ID)) {
			ClientPlayNetworking.send(new HardcoreNetworking.ActionC2SPayload(action, obj.toString()));
		}
	}

	private static void playClickSound() {
		MinecraftClient.getInstance().getSoundManager().play(
				PositionedSoundInstance.ui(SoundEvents.UI_BUTTON_CLICK, 1.0F));
	}
}
