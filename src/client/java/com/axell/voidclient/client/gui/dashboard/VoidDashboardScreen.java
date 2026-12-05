package com.axell.voidclient.client.gui.dashboard;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.IntConsumer;

import com.axell.voidclient.VoidMod;
import com.axell.voidclient.client.ClientStateSnapshot;
import com.axell.voidclient.client.VoidModClient;
import com.axell.voidclient.network.VoidNetworking;
import com.axell.voidclient.client.gui.*;
import com.google.gson.JsonObject;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.item.ItemStack;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;

public class VoidDashboardScreen extends Screen {
	static final Identifier EMBLEM_TEX = Identifier.of(VoidMod.MOD_ID, "textures/gui/emblem.png");
	static final String MOD_VERSION = "v2.0.0";

	record TabDef(String key, String fallback, Identifier icon) {
	}

	static final List<TabDef> TABS = List.of(
			new TabDef("vc.java.tab.protection", "Protection", icon("immortal")),
			new TabDef("vc.java.tab.vein", "Vein & Tree", icon("veinminer")),
			new TabDef("vc.java.tab.sneak", "Sneak Grow", icon("sneakgrow")),
			new TabDef("vc.java.tab.ore", "Ore Plus+", icon("oreplus")),
			new TabDef("vc.java.tab.weapons", "Weapons", icon("weapons")),
			new TabDef("vc.java.tab.enchant", "Enchants", icon("enchant")),
			new TabDef("vc.java.tab.books", "Ench. Books", icon("book")),
			new TabDef("vc.java.tab.repair", "Repair", icon("repair")),
			new TabDef("vc.java.tab.upgrader", "Item Upgrader", icon("upgrader")),
			new TabDef("vc.java.tab.uncraft", "Uncraft", icon("uncraft")),
			new TabDef("vc.java.tab.effects", "Effects", icon("effects")),
			new TabDef("vc.java.tab.xp", "XP Manager", icon("xp")),
			new TabDef("vc.java.tab.teleport", "Teleport", icon("teleport")),
			new TabDef("vc.java.tab.waypoints", "Waypoints", icon("waypoint")),
			new TabDef("vc.java.tab.console", "Console", icon("command")),
			new TabDef("vc.java.tab.adaptation", "Adaptation", icon("adaptation")),
			new TabDef("vc.java.tab.system", "System Quest", icon("system_quest")),
			new TabDef("vc.java.tab.builder", "House Builder", icon("builder")),
			new TabDef("vc.java.tab.backpack", "Void Backpack", icon("backpack")),
			new TabDef("vc.java.tab.merchant", "Merchant", icon("merchant")),
			new TabDef("vc.java.tab.info", "Info", icon("info"))
	);

	record NamedEntry(String id, String label) {
	}

	record ClickZone(int x, int y, int w, int h, Runnable action) {
		boolean contains(double mx, double my) {
			return mx >= x && mx < x + w && my >= y && my < y + h;
		}
	}

	record SliderZone(String id, int x, int y, int w, int h, int min, int max, IntConsumer onPreview, IntConsumer onRelease) {
		boolean contains(double mx, double my) {
			return mx >= x && mx < x + w && my >= y && my < y + h;
		}

		int valueAt(double mx) {
			double clamped = Math.max(0.0, Math.min(1.0, (mx - x) / (double) Math.max(1, w)));
			return min + (int) Math.round(clamped * (max - min));
		}
	}

	int panelX, panelY, panelW, panelH;
	int sidebarW = 120;
	int dockW = 108;
	int headerH = 34;
	double sidebarScroll = 0.0;
	double targetSidebarScroll = 0.0;
	double contentScroll = 0.0;
	double targetContentScroll = 0.0;
	int maxContentScroll = 0;
	int maxSidebarScroll = 0;
	float animatedActiveTabRelY = -1.0F;
	long tabSwitchMs = 0L;
	long lastUiFrameNs = System.nanoTime();
	String hoveredCustomTip = "";

	final List<ClickZone> clickZones = new ArrayList<>();
	final List<SliderZone> sliderZones = new ArrayList<>();
	SliderZone activeSlider = null;
	int pendingSliderValue = 0;

	TextFieldWidget primaryInput;
	String searchQuery = "";
	ItemStack hoveredTooltipStack = ItemStack.EMPTY;

	// one view per sidebar entry, same order as TABS
	final UpgraderTab upgraderTab = new UpgraderTab(this);
	final DashboardTab[] tabViews = {
			new ProtectionTab(this),
			new VeinTreeTab(this),
			new SneakGrowTab(this),
			new OrePlusTab(this),
			new WeaponsTab(this),
			new EnchantTab(this),
			new EnchantBooksTab(this),
			new RepairTab(this),
			upgraderTab,
			new UncraftTab(this),
			new EffectsTab(this),
			new XpTab(this),
			new TeleportTab(this),
			new WaypointsTab(this),
			new ConsoleTab(this),
			new AdaptationTab(this),
			new SystemQuestTab(this),
			new HouseBuilderTab(this),
			new VoidBackpackTab(this),
			new MerchantTab(this),
			new InfoTab(this),
	};

	public VoidDashboardScreen() {
		super(Text.literal("Void Client"));
	}

	static Identifier icon(String name) {
		return Identifier.of(VoidMod.MOD_ID, "textures/gui/icons/" + name + ".png");
	}

	@Override
	protected void init() {
		CrimsonTheme.applyTheme(ClientStateSnapshot.INSTANCE.uiTheme);
		this.panelW = Math.max(348, Math.min(592, this.width - 20));
		this.panelH = Math.max(228, Math.min(340, this.height - 18));
		this.sidebarW = (this.panelW >= 510) ? 120 : 108;
		this.dockW = (this.panelW >= 460) ? ((this.panelW >= 540) ? 110 : 92) : 0;
		this.panelX = (this.width - this.panelW) / 2;
		this.panelY = (this.height - this.panelH) / 2;

		int centerW = panelW - sidebarW - dockW;
		int inputX = panelX + sidebarW + 26;
		int inputY = panelY + headerH + 12;
		int inputW = Math.max(80, centerW - 38);

		this.primaryInput = new TextFieldWidget(this.textRenderer, inputX, inputY, inputW, 12, Text.literal("Input"));
		this.primaryInput.setMaxLength(160);
		this.primaryInput.setDrawsBackground(false);
		this.primaryInput.setEditableColor(0xFFFFFFFF);
		this.addSelectableChild(this.primaryInput);
		configureInputForActiveTab();
	}

	void configureInputForActiveTab() {
		if (this.primaryInput == null) return;
		int tab = ClientStateSnapshot.INSTANCE.activeTab;
		int centerW = panelW - sidebarW - dockW;
		int inputX = panelX + sidebarW + 26;
		int inputY = panelY + headerH + 12;
		int inputW = Math.max(80, centerW - 38);
		this.primaryInput.setX(inputX);
		this.primaryInput.setY(inputY);
		this.primaryInput.setWidth(inputW);

		switch (tab) {
			case 4 -> {
				ClientStateSnapshot s = ClientStateSnapshot.INSTANCE;
				this.primaryInput.setVisible(true);
				if (s.weaponStudioSubMode == 1) {
					this.primaryInput.setChangedListener(val -> {
						if (val != null && !val.trim().isEmpty()) {
							try {
								double parsed = Double.parseDouble(val.trim());
								if (!Double.isNaN(parsed) && !Double.isInfinite(parsed) && parsed >= 0.0) {
									s.pendingBagDamage = Math.min(1_000_000.0, Math.round(parsed * 100.0) / 100.0);
								}
							} catch (NumberFormatException ignored) {
							}
						}
					});
					this.primaryInput.setPlaceholder(Text.literal("Exact damage...").formatted(Formatting.DARK_GRAY));
					this.primaryInput.setText(formatWeaponStat(s.pendingBagDamage));
				} else if (s.weaponStudioSubMode == 2) {
					this.primaryInput.setPlaceholder(Text.literal("Search mobs...").formatted(Formatting.DARK_GRAY));
					this.primaryInput.setText(this.searchQuery);
					this.primaryInput.setChangedListener(val -> {
						this.searchQuery = val;
					});
				} else {
					this.primaryInput.setPlaceholder(Text.literal("Search weapons...").formatted(Formatting.DARK_GRAY));
					this.primaryInput.setText(this.searchQuery);
					this.primaryInput.setChangedListener(val -> {
						this.searchQuery = val;
						this.contentScroll = 0;
						this.targetContentScroll = 0;
					});
				}
			}
			case 5, 6, 15, 20 -> {
				this.primaryInput.setVisible(true);
				this.primaryInput.setPlaceholder(Text.translatable("vc.java.search").formatted(Formatting.DARK_GRAY));
				this.primaryInput.setText(this.searchQuery);
				this.primaryInput.setChangedListener(val -> {
					this.searchQuery = val;
					this.contentScroll = 0;
					this.targetContentScroll = 0;
				});
			}
			case 8 -> {
				this.primaryInput.setVisible(true);
				this.primaryInput.setPlaceholder(Text.literal("Search target item...").formatted(Formatting.DARK_GRAY));
				this.primaryInput.setText(this.searchQuery);
				this.primaryInput.setChangedListener(val -> {
					this.searchQuery = val;
				});
			}
			case 11 -> {
				this.primaryInput.setVisible(true);
				this.primaryInput.setChangedListener(val -> {
				});
				this.primaryInput.setPlaceholder(Text.literal("Target XP level...").formatted(Formatting.DARK_GRAY));
				this.primaryInput.setText(String.valueOf(ClientStateSnapshot.INSTANCE.xpLevel));
			}
			case 12 -> {
				if (ClientStateSnapshot.INSTANCE.teleportSubTab == 3) {
					this.primaryInput.setVisible(true);
					this.primaryInput.setChangedListener(val -> {
					});
					this.primaryInput.setPlaceholder(Text.literal("X Y Z").formatted(Formatting.DARK_GRAY));
					ClientStateSnapshot s = ClientStateSnapshot.INSTANCE;
					this.primaryInput.setText(((int) s.posX) + " " + ((int) s.posY) + " " + ((int) s.posZ));
				} else {
					this.primaryInput.setVisible(true);
					this.primaryInput.setPlaceholder(Text.translatable("vc.java.search").formatted(Formatting.DARK_GRAY));
					this.primaryInput.setText(this.searchQuery);
					this.primaryInput.setChangedListener(val -> {
						this.searchQuery = val;
						this.contentScroll = 0;
						this.targetContentScroll = 0;
					});
				}
			}
			case 13 -> {
				this.primaryInput.setVisible(true);
				this.primaryInput.setChangedListener(val -> {
				});
				this.primaryInput.setPlaceholder(Text.literal("Waypoint name...").formatted(Formatting.DARK_GRAY));
				this.primaryInput.setText("");
			}
			case 14 -> {
				this.primaryInput.setVisible(true);
				this.primaryInput.setChangedListener(val -> {
				});
				this.primaryInput.setPlaceholder(Text.literal("Enter command...").formatted(Formatting.DARK_GRAY));
				this.primaryInput.setText("");
			}
			default -> {
				this.primaryInput.setVisible(false);
				this.primaryInput.setFocused(false);
			}
		}
	}

	@Override
	public boolean shouldPause() {
		return false;
	}

	@Override
	public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
		// Native 1.21.11 Frosted Gaussian Blur (called once per frame; 100% compatible with Sodium & Iris!)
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
	public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
		this.renderBackground(ctx, mouseX, mouseY, delta);
		this.clickZones.clear();
		this.sliderZones.clear();
		this.hoveredTooltipStack = ItemStack.EMPTY;
		this.hoveredCustomTip = "";

		long nowNs = System.nanoTime();
		float uiDt = Math.min(0.05F, Math.max(0.0F, (nowNs - this.lastUiFrameNs) / 1_000_000_000.0F));
		this.lastUiFrameNs = nowNs;

		// Smooth inertia scrolling (60-240 FPS)
		double scrollLerp = 1.0 - Math.exp(-uiDt * 22.0);
		this.targetSidebarScroll = Math.max(0.0, Math.min(this.maxSidebarScroll, this.targetSidebarScroll));
		this.targetContentScroll = Math.max(0.0, Math.min(this.maxContentScroll, this.targetContentScroll));
		this.sidebarScroll += (this.targetSidebarScroll - this.sidebarScroll) * scrollLerp;
		this.contentScroll += (this.targetContentScroll - this.contentScroll) * scrollLerp;

		ClientStateSnapshot s = ClientStateSnapshot.INSTANCE;
		if (CrimsonTheme.getActiveThemeIndex() != s.uiTheme) {
			CrimsonTheme.applyTheme(s.uiTheme);
		}

		if (s.upgraderModalOpen) {
			// Pure distraction-free full-screen Ritual Sanctuary (no background panel clutter or bag-grid spoilers!)
			upgraderTab.renderRitualGachaModal(ctx, s, mouseX, mouseY);
			if (!this.hoveredTooltipStack.isEmpty()) {
				ctx.drawItemTooltip(this.textRenderer, this.hoveredTooltipStack, mouseX, mouseY);
			}
			return;
		}

		CrimsonTheme.drawPanel(ctx, panelX, panelY, panelW, panelH);

		// 1. Modern Frosted Header Bar + 5-Theme Live Color Swatches + Status Pills
		CrimsonTheme.drawRoundedGradient(ctx, panelX + 1, panelY + 1, panelW - 2, headerH - 1, 7.0F,
				CrimsonTheme.BG_HEADER_TOP, CrimsonTheme.BG_HEADER_BOT);
		ctx.fillGradient(panelX + 2, panelY + headerH, panelX + panelW - 2, panelY + headerH + 1,
				CrimsonTheme.withAlpha(CrimsonTheme.BORDER_OUTER, 200),
				CrimsonTheme.withAlpha(CrimsonTheme.BORDER_SUBTLE, 140));

		// HD 64x64 Emblem & Spacious Title
		CrimsonTheme.drawCircle(ctx, panelX + 20, panelY + 17, 11.5F, CrimsonTheme.withAlpha(CrimsonTheme.CRIMSON_BRIGHT, 38));
		ctx.drawTexture(RenderPipelines.GUI_TEXTURED, EMBLEM_TEX, panelX + 10, panelY + 7, 0.0F, 0.0F, 20, 20, 64, 64, 64, 64);
		ctx.drawTextWithShadow(this.textRenderer, "VOID CLIENT", panelX + 35, panelY + 8, CrimsonTheme.TEXT_PRIMARY);
		String subLine = MOD_VERSION + " · " + CrimsonTheme.getActivePalette().name();
		ctx.drawTextWithShadow(this.textRenderer, subLine, panelX + 35, panelY + 19, CrimsonTheme.TEXT_MUTED);

		// Close Button (Rightmost)
		int closeX = panelX + panelW - 25;
		int closeY = panelY + 8;
		boolean closeHover = inRect(mouseX, mouseY, closeX, closeY, 18, 18);
		CrimsonTheme.drawSubtleButton(ctx, this.textRenderer, closeX, closeY, 18, 18, "✕", false, closeHover);
		clickZones.add(new ClickZone(closeX, closeY, 18, 18, this::close));

		// 5 Live Color Theme Swatches
		int swatchStep = 14;
		int swatchGroupW = CrimsonTheme.PALETTES.length * swatchStep + 6;
		int swatchStartX = closeX - 8 - swatchGroupW;
		int swatchCy = panelY + 17;
		CrimsonTheme.drawRoundedRect(ctx, swatchStartX - 3, panelY + 9, swatchGroupW, 16, 8.0F,
				CrimsonTheme.withAlpha(CrimsonTheme.BG_INPUT, 210));
		CrimsonTheme.drawRoundedOutline(ctx, swatchStartX - 3, panelY + 9, swatchGroupW, 16, 8.0F, 0.55F, CrimsonTheme.BORDER_SUBTLE);

		for (int ti = 0; ti < CrimsonTheme.PALETTES.length; ti++) {
			final int themeIdx = ti;
			CrimsonTheme.ThemePalette pal = CrimsonTheme.PALETTES[ti];
			float scx = swatchStartX + 7.0F + ti * swatchStep;
			boolean selTheme = (s.uiTheme == ti);
			boolean hovTheme = inRect(mouseX, mouseY, Math.round(scx - 6), swatchCy - 6, 12, 12);
			if (selTheme) {
				CrimsonTheme.drawCircle(ctx, scx, swatchCy, 5.8F, 0xFFFFFFFF);
			} else if (hovTheme) {
				CrimsonTheme.drawCircle(ctx, scx, swatchCy, 5.4F, CrimsonTheme.withAlpha(pal.swatchColor(), 135));
			}
			CrimsonTheme.drawCircle(ctx, scx, swatchCy, selTheme ? 4.2F : (hovTheme ? 4.3F : 3.7F), pal.swatchColor());
			if (hovTheme) {
				this.hoveredCustomTip = "Theme: " + pal.name();
			}
			clickZones.add(new ClickZone(Math.round(scx - 6), swatchCy - 6, 12, 12, () -> {
				s.uiTheme = themeIdx;
				CrimsonTheme.applyTheme(themeIdx);
				sendIntAction("set_ui_theme", themeIdx);
			}));
		}

		// Live Header Status Pills (Collision-Guarded against left title)
		int minChipLeft = panelX + 38 + Math.max(this.textRenderer.getWidth("VOID CLIENT"), this.textRenderer.getWidth(subLine)) + 10;
		int chipRight = swatchStartX - 8;
		int chipY = panelY + 11;

		String totemChip = "Totem: " + s.totemCount;
		int tw = this.textRenderer.getWidth(totemChip) + 10;
		if (chipRight - tw >= minChipLeft) {
			chipRight -= tw;
			CrimsonTheme.drawBadge(ctx, this.textRenderer, chipRight, chipY, totemChip,
					s.autoTotem ? 0x38FFB838 : CrimsonTheme.BG_INPUT,
					s.autoTotem ? CrimsonTheme.GOLD : CrimsonTheme.BORDER_SUBTLE,
					s.autoTotem ? CrimsonTheme.GOLD : CrimsonTheme.TEXT_SECONDARY);
		}

		if (s.timeStopActive || s.timeStopEnabled) {
			String tsChip = s.timeStopActive ? "⏸ TIME STOPPED" : "⏸ TIME STOP";
			int tsw = this.textRenderer.getWidth(tsChip) + 10;
			if (chipRight - (tsw + 4) >= minChipLeft) {
				chipRight -= (tsw + 4);
				CrimsonTheme.drawBadge(ctx, this.textRenderer, chipRight, chipY, tsChip,
						s.timeStopActive ? 0x447DD3FC : CrimsonTheme.BG_INPUT,
						s.timeStopActive ? 0xFF7DD3FC : CrimsonTheme.BORDER_SUBTLE,
						s.timeStopActive ? 0xFFE0F2FE : CrimsonTheme.TEXT_SECONDARY);
			}
		}

		if (s.wheelEquipped) {
			String wheelChip = "☼ WHEEL";
			int ww = this.textRenderer.getWidth(wheelChip) + 10;
			if (chipRight - (ww + 4) >= minChipLeft) {
				chipRight -= (ww + 4);
				CrimsonTheme.drawBadge(ctx, this.textRenderer, chipRight, chipY, wheelChip,
						0x38FFB838, CrimsonTheme.GOLD, CrimsonTheme.GOLD);
				clickZones.add(new ClickZone(chipRight, chipY, ww, 12, () -> {
					s.activeTab = 15;
					this.contentScroll = 0;
					this.targetContentScroll = 0;
					this.searchQuery = "";
					this.tabSwitchMs = System.currentTimeMillis();
					configureInputForActiveTab();
				}));
			}
		}

		if (s.returnByDeath) {
			String rbdChip = s.returnByDeathCooldownLeft > 0
					? ("⏪ " + s.returnByDeathCooldownLeft + "s")
					: ("⏪ RBD -" + s.returnByDeathSeconds + "s");
			int rw = this.textRenderer.getWidth(rbdChip) + 10;
			if (chipRight - (rw + 4) >= minChipLeft) {
				chipRight -= (rw + 4);
				CrimsonTheme.drawBadge(ctx, this.textRenderer, chipRight, chipY, rbdChip,
						0x38C86BFF, CrimsonTheme.AMETHYST, CrimsonTheme.AMETHYST);
			}
		}

		if (s.immortal) {
			String immChip = "IMMORTAL";
			int iw = this.textRenderer.getWidth(immChip) + 10;
			if (chipRight - (iw + 4) >= minChipLeft) {
				chipRight -= (iw + 4);
				CrimsonTheme.drawBadge(ctx, this.textRenderer, chipRight, chipY, immChip,
						0x3823D17B, CrimsonTheme.EMERALD, CrimsonTheme.EMERALD);
			}
		}

		if (s.fullbright) {
			String fbChip = "☀ FULLBRIGHT";
			int fw = this.textRenderer.getWidth(fbChip) + 10;
			if (chipRight - (fw + 4) >= minChipLeft) {
				chipRight -= (fw + 4);
				CrimsonTheme.drawBadge(ctx, this.textRenderer, chipRight, chipY, fbChip,
						0x38FFB838, CrimsonTheme.GOLD, CrimsonTheme.GOLD);
			}
		}

		// 2. Categorized Left Glass Sidebar with Smooth Sliding Selection Pill
		int sideX = panelX + 1;
		int sideY = panelY + headerH + 1;
		int sideH = panelH - headerH - 2;
		CrimsonTheme.drawRoundedRect(ctx, sideX + 1, sideY + 1, sidebarW - 1, sideH - 2, 6.0F, CrimsonTheme.BG_SIDEBAR);
		ctx.fill(sideX + sidebarW, sideY + 2, sideX + sidebarW + 1, sideY + sideH - 2, CrimsonTheme.BORDER_SUBTLE);

		// Compute sidebar layout height dynamically including category headers
		int catCount = 0;
		for (int i = 0; i < TABS.size(); i++) {
			if (sidebarCategoryTitle(i) != null) {
				catCount++;
			}
		}
		int totalSideH = TABS.size() * 22 + catCount * 12 + 10;
		this.maxSidebarScroll = Math.max(0, totalSideH - sideH);
		this.sidebarScroll = Math.max(0.0, Math.min(this.maxSidebarScroll, this.sidebarScroll));

		// Precompute relative Y of each tab so our sliding active pill glides smoothly!
		int[] tabRelYs = new int[TABS.size()];
		int cursorRelY = 5;
		for (int i = 0; i < TABS.size(); i++) {
			if (sidebarCategoryTitle(i) != null) {
				cursorRelY += 12;
			}
			tabRelYs[i] = cursorRelY;
			cursorRelY += 22;
		}
		float targetActiveRelY = tabRelYs[Math.max(0, Math.min(TABS.size() - 1, s.activeTab))];
		if (this.animatedActiveTabRelY < 0.0F) {
			this.animatedActiveTabRelY = targetActiveRelY;
		} else {
			this.animatedActiveTabRelY += (targetActiveRelY - this.animatedActiveTabRelY) * (1.0F - (float) Math.exp(-uiDt * 22.0F));
		}

		ctx.enableScissor(sideX, sideY, sideX + sidebarW, sideY + sideH);

		// Draw smooth sliding active pill behind active tab row
		int rowX = sideX + 5;
		int rowW = sidebarW - 10;
		int rowH = 20;
		float animScreenY = sideY + this.animatedActiveTabRelY - (float) this.sidebarScroll;
		CrimsonTheme.drawRoundedGradient(ctx, rowX, animScreenY, rowW, rowH, 5.0F,
				CrimsonTheme.withAlpha(CrimsonTheme.CRIMSON, 105),
				CrimsonTheme.withAlpha(CrimsonTheme.CRIMSON_DARK, 165));
		CrimsonTheme.drawRoundedOutline(ctx, rowX, animScreenY, rowW, rowH, 5.0F, 0.55F, CrimsonTheme.withAlpha(CrimsonTheme.CRIMSON_BRIGHT, 200));
		CrimsonTheme.drawRoundedRect(ctx, rowX + 1.8F, animScreenY + 4.5F, 1.3F, rowH - 9.0F, 0.65F, CrimsonTheme.CRIMSON_BRIGHT);

		for (int i = 0; i < TABS.size(); i++) {
			final int idx = i;
			String cat = sidebarCategoryTitle(i);
			int tabY = sideY + tabRelYs[i] - (int) Math.round(this.sidebarScroll);

			if (cat != null) {
				int catY = tabY - 10;
				ctx.getMatrices().pushMatrix();
				ctx.getMatrices().translate(rowX + 3.0F, catY + 1.0F);
				ctx.getMatrices().scale(0.72F, 0.72F);
				ctx.drawTextWithShadow(this.textRenderer, cat, 0, 0, CrimsonTheme.TEXT_MUTED);
				ctx.getMatrices().popMatrix();
			}

			TabDef tab = TABS.get(i);
			boolean active = (s.activeTab == i);
			boolean hovered = inRect(mouseX, mouseY, sideX, sideY, sidebarW, sideH) && inRect(mouseX, mouseY, rowX, tabY, rowW, rowH);

			if (!active && hovered) {
				CrimsonTheme.drawRoundedRect(ctx, rowX, tabY, rowW, rowH, 5.0F, CrimsonTheme.BG_CARD_HOVER);
				CrimsonTheme.drawRoundedOutline(ctx, rowX, tabY, rowW, rowH, 5.0F, 0.5F, CrimsonTheme.BORDER_HOVER);
			}

			// Render new 64x64 HD transparent icon cleanly at 15x15
			ctx.drawTexture(RenderPipelines.GUI_TEXTURED, tab.icon(), rowX + 6, tabY + 2, 0.0F, 0.0F, 15, 15, 64, 64, 64, 64);
			String label = Text.translatableWithFallback(tab.key(), tab.fallback()).getString();
			ctx.drawTextWithShadow(this.textRenderer, trimToWidth(label, rowW - 31), rowX + 25, tabY + 6,
					active ? CrimsonTheme.TEXT_PRIMARY : (hovered ? CrimsonTheme.TEXT_PRIMARY : CrimsonTheme.TEXT_SECONDARY));

			if (isTabFeatureActive(s, i)) {
				CrimsonTheme.drawCircle(ctx, rowX + rowW - 5.5F, tabY + 10.0F, 2.4F, CrimsonTheme.EMERALD);
			}

			if (tabY + rowH > sideY && tabY < sideY + sideH) {
				int clipY1 = Math.max(sideY, tabY);
				int clipY2 = Math.min(sideY + sideH, tabY + rowH);
				clickZones.add(new ClickZone(rowX, clipY1, rowW, clipY2 - clipY1, () -> {
					if (s.activeTab != idx) {
						s.activeTab = idx;
						this.contentScroll = 0;
						this.targetContentScroll = 0;
						this.searchQuery = "";
						this.tabSwitchMs = System.currentTimeMillis();
						configureInputForActiveTab();
					}
				}));
			}
		}
		ctx.disableScissor();

		// 3. Center Content Workspace (with Custom Rounded Frosted Search/Command Bar)
		int workX = panelX + sidebarW + 2;
		int centerSpanW = panelW - sidebarW - dockW - 4;
		int topInputPad = (this.primaryInput != null && this.primaryInput.isVisible()) ? 28 : 0;
		if (this.primaryInput != null && this.primaryInput.isVisible()) {
			int ibX = workX + 8;
			int ibY = panelY + headerH + 7;
			int ibW = centerSpanW - 18;
			int ibH = 18;
			boolean focused = this.primaryInput.isFocused();
			CrimsonTheme.drawRoundedRect(ctx, ibX, ibY, ibW, ibH, 5.0F, CrimsonTheme.BG_INPUT);
			CrimsonTheme.drawRoundedOutline(ctx, ibX, ibY, ibW, ibH, 5.0F, 0.55F,
					focused ? CrimsonTheme.CRIMSON_BRIGHT : CrimsonTheme.BORDER_SUBTLE);
			String glyph = (s.activeTab == 14) ? ">_" : ((s.activeTab == 4 && s.weaponStudioSubMode == 1) ? "⚔" : "⌕");
			ctx.drawTextWithShadow(this.textRenderer, glyph, ibX + 6, ibY + 5,
					focused ? CrimsonTheme.CRIMSON_BRIGHT : CrimsonTheme.TEXT_MUTED);
			this.primaryInput.render(ctx, mouseX, mouseY, delta);
		}

		int workY = panelY + headerH + 2 + topInputPad;
		int workW = centerSpanW;
		int workH = panelH - headerH - 4 - topInputPad;

		// Subtle 130ms slide-up entrance when switching tabs
		float tabSlideOffset = 0.0F;
		long sinceSwitch = System.currentTimeMillis() - this.tabSwitchMs;
		if (sinceSwitch >= 0L && sinceSwitch < 130L) {
			float t = 1.0F - (sinceSwitch / 130.0F);
			tabSlideOffset = t * t * 4.5F;
		}

		ctx.enableScissor(workX, workY, workX + workW, workY + workH);
		int startY = workY + 6 - (int) Math.round(this.contentScroll) + Math.round(tabSlideOffset);
		int endY = renderActiveTabContent(ctx, s, workX + 8, startY, workW - 18, workY, workY + workH, mouseX, mouseY);
		int totalWorkH = (endY - startY) + 12;
		this.maxContentScroll = Math.max(0, totalWorkH - workH);
		if (this.contentScroll > this.maxContentScroll) {
			this.contentScroll = this.maxContentScroll;
		}
		if (this.targetContentScroll > this.maxContentScroll) {
			this.targetContentScroll = this.maxContentScroll;
		}
		ctx.disableScissor();

		// Sleek Rounded Scrollbar Indicator
		if (this.maxContentScroll > 0) {
			int sbX = workX + workW - 6;
			CrimsonTheme.drawRoundedRect(ctx, sbX, workY + 4, 3.0F, workH - 8, 1.5F, CrimsonTheme.withAlpha(CrimsonTheme.BORDER_SUBTLE, 110));
			int trackH = workH - 8;
			int thumbH = Math.max(18, (int) ((workH / (double) totalWorkH) * trackH));
			int thumbY = workY + 4 + (int) ((this.contentScroll / Math.max(1, this.maxContentScroll)) * (trackH - thumbH));
			CrimsonTheme.drawRoundedRect(ctx, sbX, thumbY, 3.0F, thumbH, 1.5F, CrimsonTheme.CRIMSON_BRIGHT);
		}

		// 4. Right Interactive 3D Character Showcase Dock
		if (this.dockW > 0) {
			renderPlayerShowcaseDock(ctx, s, panelX + panelW - dockW - 1, panelY + headerH + 1, dockW, panelH - headerH - 2, mouseX, mouseY);
		}

		// 5. Rounded Toast Notification Banner
		if (System.currentTimeMillis() < s.toastExpireMs && !s.toastText.isEmpty()) {
			int tw2 = Math.min(workW - 12, this.textRenderer.getWidth(s.toastText) + 20);
			int tx = workX + workW - tw2 - 8;
			int ty = panelY + panelH - 23;
			int border = s.toastOk ? CrimsonTheme.EMERALD : CrimsonTheme.CRIMSON_BRIGHT;
			CrimsonTheme.drawRoundedRect(ctx, tx, ty, tw2, 17, 5.0F, CrimsonTheme.withAlpha(CrimsonTheme.BG_WINDOW, 246));
			CrimsonTheme.drawRoundedOutline(ctx, tx, ty, tw2, 17, 5.0F, 0.55F, CrimsonTheme.withAlpha(border, 200));
			CrimsonTheme.drawRoundedRect(ctx, tx + 2.0F, ty + 4.0F, 1.3F, 9.0F, 0.65F, border);
			ctx.drawTextWithShadow(this.textRenderer, trimToWidth(s.toastText, tw2 - 14), tx + 7, ty + 5, CrimsonTheme.TEXT_PRIMARY);
		}

		// 6. Held Item or Swatch Hover Tooltip
		if (!this.hoveredTooltipStack.isEmpty()) {
			ctx.drawItemTooltip(this.textRenderer, this.hoveredTooltipStack, mouseX, mouseY);
		} else if (!this.hoveredCustomTip.isEmpty()) {
			ctx.drawTooltip(this.textRenderer, Text.literal(this.hoveredCustomTip), mouseX, mouseY);
		}
	}

	static String sidebarCategoryTitle(int tabIdx) {
		return switch (tabIdx) {
			case 0 -> "SURVIVAL";
			case 1 -> "WORLD";
			case 4 -> "GEAR & MAGIC";
			case 12 -> "NAVIGATION";
			case 15 -> "DIVINE";
			case 17 -> "BUILDER & BAG";
			case 19 -> "VILLAGE";
			case 20 -> "INFO";
			default -> null;
		};
	}

	void renderPlayerShowcaseDock(DrawContext ctx, ClientStateSnapshot s, int dx, int dy, int dw, int dh, int mx, int my) {
		ctx.fill(dx, dy + 2, dx + 1, dy + dh - 2, CrimsonTheme.BORDER_SUBTLE);
		CrimsonTheme.drawRoundedRect(ctx, dx + 2, dy + 2, dw - 4, dh - 4, 6.0F, CrimsonTheme.BG_SIDEBAR);

		int padX = dx + 6;
		int innerW = dw - 12;
		int curY = dy + 7;

		// 1. World / GameMode Pill Badge at Top of 3D Dock
		String modeStr = switch (s.gameMode == null ? "survival" : s.gameMode) {
			case "hardcore" -> "HARDCORE";
			case "creative" -> "CREATIVE";
			case "spectator" -> "SPECTATOR";
			case "adventure" -> "ADVENTURE";
			default -> "SURVIVAL";
		};
		int modeCol = "hardcore".equals(s.gameMode) ? CrimsonTheme.CRIMSON_BRIGHT
				: ("creative".equals(s.gameMode) ? CrimsonTheme.GOLD : CrimsonTheme.EMERALD);
		int pillW = Math.min(innerW, this.textRenderer.getWidth(modeStr) + 10);
		CrimsonTheme.drawBadge(ctx, this.textRenderer, dx + (dw - pillW) / 2, curY, modeStr,
				CrimsonTheme.withAlpha(modeCol, 42), modeCol, modeCol);
		curY += 15;

		// 2. Interactive 3D Player Model Stage (Skin, Armor, Elytra & Held Items track mouse!)
		int quickBtnH = 18;
		int statsH = 56;
		int stageH = Math.max(76, dh - (curY - dy) - statsH - quickBtnH - 14);
		CrimsonTheme.drawRoundedGradient(ctx, padX, curY, innerW, stageH, 6.0F,
				CrimsonTheme.withAlpha(CrimsonTheme.BG_INPUT, 215),
				CrimsonTheme.withAlpha(CrimsonTheme.BG_CARD, 225));
		CrimsonTheme.drawRoundedOutline(ctx, padX, curY, innerW, stageH, 6.0F, 0.55F, CrimsonTheme.BORDER_SUBTLE);

		// Glowing Pedestal Aura Ring beneath player's feet
		float pedCx = padX + innerW * 0.5F;
		float pedCy = curY + stageH - 14.0F;
		CrimsonTheme.drawRoundedRect(ctx, pedCx - innerW * 0.34F, pedCy, innerW * 0.68F, 2.5F, 1.25F,
				CrimsonTheme.withAlpha(CrimsonTheme.CRIMSON_BRIGHT, 68));

		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.player != null) {
			int entityScale = Math.max(22, Math.min(34, (stageH - 18) / 2));
			// Clamp look target slightly so head turn stays natural even when mouse is far away
			float lookX = Math.max(padX - 90.0F, Math.min(padX + innerW + 90.0F, (float) mx));
			float lookY = Math.max(curY - 50.0F, Math.min(curY + stageH + 50.0F, (float) my));
			InventoryScreen.drawEntity(ctx, padX + 2, curY + 2, padX + innerW - 2, curY + stageH - 4,
					entityScale, 0.0625F, lookX, lookY, mc.player);

			String pName = trimToWidth(mc.player.getName().getString(), innerW - 4);
			ctx.drawTextWithShadow(this.textRenderer, pName,
					dx + (dw - this.textRenderer.getWidth(pName)) / 2, curY + stageH + 3, CrimsonTheme.TEXT_PRIMARY);
		}
		curY += stageH + 15;

		// 3. Live Health & XP Mini Vitals Card
		CrimsonTheme.drawRoundedRect(ctx, padX, curY, innerW, 36, 5.0F, CrimsonTheme.BG_CARD);
		CrimsonTheme.drawRoundedOutline(ctx, padX, curY, innerW, 36, 5.0F, 0.55F, CrimsonTheme.BORDER_SUBTLE);

		float maxHp = Math.max(1.0F, s.maxHealth);
		float hpRatio = Math.max(0.0F, Math.min(1.0F, s.health / maxHp));
		String hpTxt = String.format(Locale.ROOT, "❤ %.0f/%.0f", s.health, maxHp);
		ctx.getMatrices().pushMatrix();
		ctx.getMatrices().translate(padX + 5.0F, curY + 4.0F);
		ctx.getMatrices().scale(0.78F, 0.78F);
		ctx.drawTextWithShadow(this.textRenderer, hpTxt, 0, 0, 0xFFFF6B84);
		ctx.getMatrices().popMatrix();

		int barX = padX + 5;
		int barW = innerW - 10;
		CrimsonTheme.drawRoundedRect(ctx, barX, curY + 13, barW, 4.5F, 2.2F, CrimsonTheme.BG_INPUT);
		if (hpRatio > 0.02F) {
			CrimsonTheme.drawRoundedGradient(ctx, barX, curY + 13, Math.max(4.0F, barW * hpRatio), 4.5F, 2.2F,
					0xFFFF5277, 0xFFD91E48);
		}

		String xpCoord = "✦ Lv." + s.xpLevel + " · Y:" + (int) Math.round(s.posY);
		ctx.getMatrices().pushMatrix();
		ctx.getMatrices().translate(padX + 5.0F, curY + 23.0F);
		ctx.getMatrices().scale(0.76F, 0.76F);
		ctx.drawTextWithShadow(this.textRenderer, trimToWidth(xpCoord, (int) ((innerW - 8) / 0.76F)), 0, 0, CrimsonTheme.GOLD);
		ctx.getMatrices().popMatrix();

		// 4. Bottom Radial Quick-Wheel Button
		int btnY = dy + dh - quickBtnH - 5;
		boolean qHov = inRect(mx, my, padX, btnY, innerW, quickBtnH);
		String wheelKey = VoidModClient.getKeyLabel(VoidModClient.radialWheelKey, "R");
		String wheelBtnTxt = trimToWidth("Wheel [" + wheelKey + "]", innerW - 8);
		CrimsonTheme.drawSubtleButton(ctx, this.textRenderer, padX, btnY, innerW, quickBtnH, wheelBtnTxt, false, qHov);
		if (qHov) {
			this.hoveredCustomTip = "Open Quick Radial Wheel or press [" + wheelKey + "]";
		}
		clickZones.add(new ClickZone(padX, btnY, innerW, quickBtnH, () -> {
			if (this.client != null) {
				this.client.setScreen(new RadialWheelScreen());
			}
		}));
	}

	int renderActiveTabContent(DrawContext ctx, ClientStateSnapshot s, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		int tab = s.activeTab;
		if (tab < 0 || tab >= tabViews.length) return y;
		return tabViews[tab].render(ctx, s, x, y, w, clipTop, clipBot, mx, my);
	}

	static String formatWeaponStat(double val) {
		if (Math.abs(val - Math.rint(val)) < 1e-4) {
			return Long.toString(Math.round(val));
		}
		return String.format(Locale.US, "%.2f", val).replaceAll("0+$", "").replaceAll("\\.$", "");
	}

	static int withAlpha(int rgbOrArgb, int alpha) {
		int clamped = Math.max(0, Math.min(255, alpha));
		return (clamped << 24) | (rgbOrArgb & 0x00FFFFFF);
	}

	// ==================== REUSABLE COMPONENT HELPERS ====================
	int drawBackLocationCard(DrawContext ctx, ClientStateSnapshot s, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		if (!s.hasBackLocation) {
			return y;
		}
		boolean hov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, x, y, w, 24);
		CrimsonTheme.drawCard(ctx, x, y, w, 24, hov, CrimsonTheme.GOLD);
		String title = "↩ Return: " + s.backLabel;
		String coords = s.backDimension.replace("minecraft:", "") + " · " + (int) s.backX + ", " + (int) s.backY + ", " + (int) s.backZ;
		ctx.drawTextWithShadow(textRenderer, trimToWidth(title, w - 84), x + 8, y + 4, CrimsonTheme.GOLD);
		ctx.drawTextWithShadow(textRenderer, trimToWidth(coords, w - 84), x + 8, y + 14, CrimsonTheme.TEXT_SECONDARY);
		drawActionBtn(ctx, x + w - 74, y + 4, 68, 16, "↩ Back", 0xFF8C5319, clipTop, clipBot, mx, my,
				() -> sendAction("tp_back", new JsonObject()));
		return y + 28;
	}

	static ItemStack getClientStackAtSlot(int slot) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.player == null || slot < 0 || slot > 40) return ItemStack.EMPTY;
		return mc.player.getInventory().getStack(slot);
	}

	static void drawModernSlotBox(DrawContext ctx, int x, int y, int w, int h, boolean selected, boolean hovered, int selectedColor) {
		int bg = selected
				? CrimsonTheme.lerpColor(CrimsonTheme.BG_INPUT, selectedColor, 0.18F)
				: (hovered ? CrimsonTheme.BG_CARD_HOVER : CrimsonTheme.BG_INPUT);
		int border = selected ? CrimsonTheme.withAlpha(selectedColor, 210) : (hovered ? CrimsonTheme.CRIMSON_BRIGHT : CrimsonTheme.BORDER_SUBTLE);
		CrimsonTheme.drawRoundedRect(ctx, x, y, w, h, 4.0F, bg);
		CrimsonTheme.drawRoundedOutline(ctx, x, y, w, h, 4.0F, 0.55F, border);
	}

	int drawToggleCard(DrawContext ctx, int x, int y, int w, String title, boolean state,
							   int clipTop, int clipBot, int mx, int my, Runnable onClick) {
		int h = 20;
		boolean hov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, x, y, w, h);
		CrimsonTheme.drawCard(ctx, x, y, w, h, hov, state ? CrimsonTheme.CRIMSON : 0);
		int titleCol = state ? CrimsonTheme.TEXT_PRIMARY : (hov ? CrimsonTheme.TEXT_PRIMARY : CrimsonTheme.TEXT_SECONDARY);
		ctx.drawTextWithShadow(textRenderer, trimToWidth(title, w - 48), x + 8, y + 6, titleCol);
		CrimsonTheme.drawPillSwitch(ctx, x + w - 36, y + 3, state, hov);
		addClippedClick(x, y, w, h, clipTop, clipBot, onClick);
		return y + h + 3;
	}

	int drawSliderCard(DrawContext ctx, String id, int x, int y, int w, String label, String badge, int value, int min, int max,
							   int clipTop, int clipBot, int mx, int my, IntConsumer onPreview, IntConsumer onRelease) {
		int h = 28;
		boolean draggingThis = (activeSlider != null && activeSlider.id().equals(id));
		boolean hov = draggingThis || (inClip(mx, my, clipTop, clipBot) && inRect(mx, my, x, y, w, h));
		CrimsonTheme.drawCard(ctx, x, y, w, h, hov, CrimsonTheme.CRIMSON_DARK);
		CrimsonTheme.drawSlider(ctx, textRenderer, x + 8, y + 5, w - 16, label, badge, value, min, max, hov);
		if (y + h > clipTop && y < clipBot) {
			int cy1 = Math.max(clipTop, y);
			int cy2 = Math.min(clipBot, y + h);
			sliderZones.add(new SliderZone(id, x + 8, cy1, w - 16, cy2 - cy1, min, max, onPreview, onRelease));
		}
		return y + h + 4;
	}

	void drawActionBtn(DrawContext ctx, int x, int y, int w, int h, String label, int color,
							   int clipTop, int clipBot, int mx, int my, Runnable onClick) {
		boolean hov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, x, y, w, h);
		CrimsonTheme.drawButton(ctx, textRenderer, x, y, w, h, label, color, hov);
		addClippedClick(x, y, w, h, clipTop, clipBot, onClick);
	}

	void addClippedClick(int x, int y, int w, int h, int clipTop, int clipBot, Runnable action) {
		if (y + h <= clipTop || y >= clipBot) return;
		int cy1 = Math.max(clipTop, y);
		int cy2 = Math.min(clipBot, y + h);
		if (cy2 > cy1) {
			clickZones.add(new ClickZone(x, cy1, w, cy2 - cy1, action));
		}
	}

	// ==================== INPUT & SCROLL EVENTS ====================
	@Override
	public void close() {
		UpgraderTab.closeRitualModal(ClientStateSnapshot.INSTANCE);
		super.close();
	}

	@Override
	public boolean mouseClicked(Click click, boolean doubled) {
		double mouseX = click.x();
		double mouseY = click.y();
		int button = click.button();
		ClientStateSnapshot s = ClientStateSnapshot.INSTANCE;
		if (s.upgraderModalOpen) {
			if (this.primaryInput != null) {
				this.primaryInput.setFocused(false);
			}
			long now = System.currentTimeMillis();
			boolean spinning = now < s.upgraderSpinEndMs || !s.upgraderHasResult;
			if (button == 0) {
				for (int i = clickZones.size() - 1; i >= 0; i--) {
					ClickZone cz = clickZones.get(i);
					if (cz.contains(mouseX, mouseY)) {
						playClickSound(1.0F);
						cz.action().run();
						return true;
					}
				}
				if (!spinning && (now - s.upgraderRevealStartMs) >= 300L) {
					int stageW = Math.min(336, this.width - 20);
					int stageH = Math.min(244, this.height - 14);
					int stageX = (this.width - stageW) / 2;
					int stageY = (this.height - stageH) / 2;
					if (!inRect(mouseX, mouseY, stageX, stageY, stageW, stageH)) {
						playClickSound(0.95F);
						UpgraderTab.closeRitualModal(s);
					}
				}
			} else if (button == 1 && !spinning && (now - s.upgraderRevealStartMs) >= 300L) {
				playClickSound(0.95F);
				UpgraderTab.closeRitualModal(s);
			}
			return true;
		}

		if (this.primaryInput != null && this.primaryInput.isVisible()) {
			int ibX = panelX + sidebarW + 10;
			int ibY = panelY + headerH + 7;
			int ibW = (panelW - sidebarW - dockW - 4) - 18;
			if (this.primaryInput.mouseClicked(click, doubled)) {
				this.setFocused(this.primaryInput);
				return true;
			}
			if (inRect(mouseX, mouseY, ibX, ibY, ibW, 18)) {
				this.primaryInput.setFocused(true);
				this.setFocused(this.primaryInput);
				return true;
			}
			this.primaryInput.setFocused(false);
		}

		if (button == 0) {
			for (SliderZone sz : sliderZones) {
				if (sz.contains(mouseX, mouseY)) {
					this.activeSlider = sz;
					this.pendingSliderValue = sz.valueAt(mouseX);
					sz.onPreview().accept(this.pendingSliderValue);
					playClickSound(1.1F);
					return true;
				}
			}
			for (int i = clickZones.size() - 1; i >= 0; i--) {
				ClickZone cz = clickZones.get(i);
				if (cz.contains(mouseX, mouseY)) {
					playClickSound(1.0F);
					cz.action().run();
					return true;
				}
			}
		}
		return super.mouseClicked(click, doubled);
	}

	@Override
	public boolean mouseDragged(Click click, double deltaX, double deltaY) {
		if (ClientStateSnapshot.INSTANCE.upgraderModalOpen) {
			return true;
		}
		if (click.button() == 0 && this.activeSlider != null) {
			this.pendingSliderValue = this.activeSlider.valueAt(click.x());
			this.activeSlider.onPreview().accept(this.pendingSliderValue);
			return true;
		}
		return super.mouseDragged(click, deltaX, deltaY);
	}

	@Override
	public boolean mouseReleased(Click click) {
		if (click.button() == 0 && this.activeSlider != null) {
			SliderZone finished = this.activeSlider;
			this.activeSlider = null;
			finished.onRelease().accept(this.pendingSliderValue);
			return true;
		}
		return super.mouseReleased(click);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
		if (ClientStateSnapshot.INSTANCE.upgraderModalOpen) {
			return true;
		}
		double step = verticalAmount * 24.0;
		if (inRect(mouseX, mouseY, panelX, panelY + headerH, sidebarW, panelH - headerH)) {
			this.targetSidebarScroll = Math.max(0.0, Math.min(this.maxSidebarScroll, this.targetSidebarScroll - step));
			return true;
		}
		if (inRect(mouseX, mouseY, panelX + sidebarW, panelY + headerH, panelW - sidebarW - dockW, panelH - headerH)) {
			this.targetContentScroll = Math.max(0.0, Math.min(this.maxContentScroll, this.targetContentScroll - step));
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
	}

	@Override
	public boolean keyPressed(KeyInput input) {
		int keyCode = input.key();
		ClientStateSnapshot s = ClientStateSnapshot.INSTANCE;
		if (s.upgraderModalOpen) {
			if (keyCode == 256 || keyCode == 32 || keyCode == 257 || keyCode == 335) {
				long now = System.currentTimeMillis();
				boolean spinning = now < s.upgraderSpinEndMs || !s.upgraderHasResult;
				if (spinning) {
					if (now - s.upgraderSpinStartMs >= 350L) {
						UpgraderTab.skipRitualToReveal(s);
					}
				} else if (now - s.upgraderRevealStartMs >= 250L) {
					playClickSound(0.95F);
					UpgraderTab.closeRitualModal(s);
				}
				return true;
			}
			if (this.client != null && this.client.options.inventoryKey.matchesKey(input)) {
				return true;
			}
			return true;
		}

		if (this.primaryInput != null && this.primaryInput.isVisible() && this.primaryInput.isFocused()) {
			if (keyCode == 256) { // ESC
				this.primaryInput.setFocused(false);
				return true;
			}
			if ((keyCode == 257 || keyCode == 335) && s.activeTab == 4 && s.weaponStudioSubMode == 1 && s.selectedWeaponSlot >= 0) {
				playClickSound(1.0F);
				JsonObject o = new JsonObject();
				o.addProperty("slot", s.selectedWeaponSlot);
				o.addProperty("damage", s.pendingBagDamage);
				o.addProperty("speed", s.pendingBagSpeed);
				sendAction("apply_bag_weapon", o);
				return true;
			}
			if (this.primaryInput.keyPressed(input)) {
				return true;
			}
			// Prevent E (inventory key) from closing screen while typing
			if (this.client != null && this.client.options.inventoryKey.matchesKey(input)) {
				return true;
			}
		}
		return super.keyPressed(input);
	}

	@Override
	public boolean charTyped(CharInput input) {
		if (ClientStateSnapshot.INSTANCE.upgraderModalOpen) {
			return true;
		}
		if (this.primaryInput != null && this.primaryInput.isVisible() && this.primaryInput.isFocused()) {
			if (this.primaryInput.charTyped(input)) {
				return true;
			}
		}
		return super.charTyped(input);
	}

	// ==================== NETWORKING & UTILS ====================
	static void sendAction(String action, JsonObject obj) {
		if (ClientPlayNetworking.canSend(VoidNetworking.ActionC2SPayload.ID)) {
			ClientPlayNetworking.send(new VoidNetworking.ActionC2SPayload(action, obj.toString()));
		}
	}

	static void sendIntAction(String action, int value) {
		JsonObject o = new JsonObject();
		o.addProperty("value", value);
		sendAction(action, o);
	}

	static void sendRepair(String mode) {
		JsonObject o = new JsonObject();
		o.addProperty("mode", mode);
		sendAction("repair", o);
	}

	static void sendXp(String op, int amount) {
		JsonObject o = new JsonObject();
		o.addProperty("op", op);
		o.addProperty("amount", amount);
		sendAction("xp_action", o);
	}

	static void sendQuick(String cmd) {
		JsonObject o = new JsonObject();
		o.addProperty("cmd", cmd);
		sendAction("console_quick", o);
	}

	static boolean isTabFeatureActive(ClientStateSnapshot s, int tab) {
		return switch (tab) {
			case 0 -> s.immortal || s.autoTotem || s.fullbright || s.returnByDeath || s.timeStopEnabled || s.timeStopActive;
			case 1 -> s.veinMiner || s.treeCapitator || s.instantSmelt;
			case 2 -> s.sneakGrow;
			case 3 -> s.orePlusEnabled;
			case 4 -> s.aimbotEnabled || s.aimSilentEnabled
					|| (s.weaponStudioEnabled && (Math.abs(s.globalWeaponMultiplier - 1.0) > 1e-4
							|| s.weaponCatalog.stream().anyMatch(w -> w.overridden)))
					|| s.bagWeapons.stream().anyMatch(b -> b.customItem);
			case 5 -> s.bypassEnchantConflicts;
			case 15 -> s.wheelEquipped;
			case 16 -> s.systemMasterEnabled && s.systemAwakened && s.systemEnabled;
			case 17 -> s.builderPreviewActive || s.builderBuildingActive;
			default -> false;
		};
	}

	String trimToWidth(String text, int maxW) {
		if (maxW <= 8 || this.textRenderer.getWidth(text) <= maxW) {
			return text;
		}
		return this.textRenderer.trimToWidth(text, maxW - 6) + "..";
	}

	static String formatIdLabel(String raw) {
		String[] parts = raw.split("_");
		StringBuilder sb = new StringBuilder();
		for (String p : parts) {
			if (p.isEmpty()) continue;
			if (!sb.isEmpty()) sb.append(' ');
			sb.append(Character.toUpperCase(p.charAt(0))).append(p.substring(1));
		}
		return sb.toString();
	}

	static boolean inClip(double mx, double my, int clipTop, int clipBot) {
		return my >= clipTop && my < clipBot;
	}

	static boolean inRect(double mx, double my, int x, int y, int w, int h) {
		return mx >= x && mx < x + w && my >= y && my < y + h;
	}

	static void playClickSound(float pitch) {
		MinecraftClient.getInstance().getSoundManager().play(PositionedSoundInstance.ui(SoundEvents.UI_BUTTON_CLICK, pitch));
	}
}
