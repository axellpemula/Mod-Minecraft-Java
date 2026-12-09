package com.axell.voidclient.client.gui.dashboard;

import com.axell.voidclient.client.meteor.systems.hud.Hud;
import com.axell.voidclient.client.meteor.systems.hud.HudElement;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.IntConsumer;

import com.axell.voidclient.VoidMod;
import com.axell.voidclient.client.ClientStateSnapshot;
import com.axell.voidclient.client.VoidModClient;
import com.axell.voidclient.client.compat.GuiCompat;
import com.axell.voidclient.client.gui.*;
import com.axell.voidclient.client.meteor.VoidCore;
import com.axell.voidclient.client.meteor.events.meteor.ModuleBindChangedEvent;
import com.axell.voidclient.client.meteor.settings.KeybindSetting;
import com.axell.voidclient.client.meteor.settings.Setting;
import com.axell.voidclient.client.meteor.settings.StringSetting;
import com.axell.voidclient.client.meteor.systems.modules.Module;
import com.axell.voidclient.client.meteor.systems.modules.Modules;
import com.axell.voidclient.client.meteor.utils.misc.Keybind;
import com.axell.voidclient.network.VoidNetworking;
import com.google.gson.JsonObject;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;

public class VoidDashboardScreen extends Screen {
	static final Identifier EMBLEM_TEX = Identifier.fromNamespaceAndPath(VoidMod.MOD_ID, "textures/gui/emblem.png");
	static final String MOD_VERSION = "v2.0.0";

	/** A Void page: sidebar category + label + card description (no icons; the dashboard is text only). */
	record TabDef(String key, String fallback, NavCategory cat, String desc) {
	}

	static final List<TabDef> TABS = List.of(
			new TabDef("vc.java.tab.protection", "Protection", NavCategory.COMBAT, "Totem, immortal & auto-respawn"),
			new TabDef("vc.java.tab.vein", "Vein & Tree", NavCategory.WORLD, "Mine veins & fell trees in one hit"),
			new TabDef("vc.java.tab.sneak", "Sneak Grow", NavCategory.WORLD, "Grow crops by sneaking nearby"),
			new TabDef("vc.java.tab.ore", "Ore Plus+", NavCategory.WORLD, "Extra drops from every mined ore"),
			new TabDef("vc.java.tab.weapons", "Weapons", NavCategory.COMBAT, "Weapon studio & aim assist"),
			new TabDef("vc.java.tab.enchant", "Enchants", NavCategory.PLAYER, "Bypass vanilla enchant conflicts"),
			new TabDef("vc.java.tab.books", "Ench. Books", NavCategory.PLAYER, "Craft any enchanted book"),
			new TabDef("vc.java.tab.repair", "Repair", NavCategory.PLAYER, "Mend gear without XP cost"),
			new TabDef("vc.java.tab.upgrader", "Item Upgrader", NavCategory.PLAYER, "Ritual upgrades with pity system"),
			new TabDef("vc.java.tab.uncraft", "Uncraft", NavCategory.PLAYER, "Break items back into materials"),
			new TabDef("vc.java.tab.effects", "Effects", NavCategory.PLAYER, "Infinite & custom potion effects"),
			new TabDef("vc.java.tab.xp", "XP Manager", NavCategory.PLAYER, "Set your XP level instantly"),
			new TabDef("vc.java.tab.teleport", "Teleport", NavCategory.MOVEMENT, "Warp to biomes, players & more"),
			new TabDef("vc.java.tab.waypoints", "Waypoints", NavCategory.RENDER, "Save & manage teleport points"),
			new TabDef("vc.java.tab.console", "Console", NavCategory.MISC, "Run client-side commands fast"),
			new TabDef("vc.java.tab.adaptation", "Adaptation", NavCategory.COMBAT, "Auto-adapt to incoming damage"),
			new TabDef("vc.java.tab.system", "System Quest", NavCategory.MISC, "Quests, holograms & shadow army"),
			new TabDef("vc.java.tab.builder", "House Builder", NavCategory.WORLD, "Auto-build houses from blueprints"),
			new TabDef("vc.java.tab.backpack", "Void Backpack", NavCategory.PLAYER, "270-slot portable storage"),
			new TabDef("vc.java.tab.merchant", "Merchant", NavCategory.WORLD, "Overpowered villager trades"),
			new TabDef("vc.java.tab.info", "Info", NavCategory.MISC, "Credits, keybinds & feature guide")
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

	EditBox primaryInput;
	String searchQuery = "";

	// sidebar search (all categories) and the category list / module settings
	EditBox navSearchInput;
	String navQuery = "";
	/** true = a Void page is open, false = the category list is shown. Kept while the game runs. */
	static boolean pageOpen = false;
	static Module expandedModule;
	/** HUD element whose settings are open on the HUD page. */
	static HudElement expandedHudElement;
	final ModuleListView listView = new ModuleListView(this);

	// keybind capture (module bind or KeybindSetting)
	Keybind bindingTarget;
	Module bindingModule;
	KeybindSetting bindingSetting;

	// inline text editing of a StringSetting
	EditBox stringInput;
	/** Setting edited through stringInput (StringSetting, or any setting that parses text, e.g. BlockPosSetting). */
	Setting<?> editingString;

	/** True while a text field has the keyboard (GUIMove leaves movement keys alone then). */
	public boolean isTyping() {
		return editingString != null
			|| (primaryInput != null && primaryInput.isFocused())
			|| (navSearchInput != null && navSearchInput.isFocused())
			|| (stringInput != null && stringInput.isFocused());
	}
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
		super(Component.literal("Void Client"));
	}

	/** A dashboard opened on the category of {@code module}, with that module's settings expanded. */
	public static VoidDashboardScreen forModule(Module module) {
		for (NavCategory nav : NavCategory.values()) {
			if (nav.modules != null && nav.modules == module.category) {
				DashboardPrefs.category = nav;
				DashboardPrefs.save();
				break;
			}
		}
		pageOpen = false;
		expandedModule = module;
		return new VoidDashboardScreen();
	}

	/** Screen shown again when the dashboard closes (Accounts button of the multiplayer screen), null = none. */
	private Screen returnTo;

	/** A dashboard opened on the Accounts page that returns to {@code parent} when closed. */
	public static VoidDashboardScreen forAccounts(Screen parent) {
		DashboardPrefs.category = NavCategory.ACCOUNTS;
		DashboardPrefs.save();
		pageOpen = false;
		VoidDashboardScreen screen = new VoidDashboardScreen();
		screen.returnTo = parent;
		return screen;
	}

	/** A dashboard opened on the HUD page with the settings of {@code element} expanded (HUD editor right-click). */
	public static VoidDashboardScreen forHudElement(HudElement element) {
		DashboardPrefs.category = NavCategory.HUD;
		DashboardPrefs.save();
		pageOpen = false;
		expandedHudElement = element;
		return new VoidDashboardScreen();
	}

	@Override
	protected void init() {
		CrimsonTheme.applyTheme(ClientStateSnapshot.INSTANCE.uiTheme);
		this.panelW = Math.max(348, Math.min(720, this.width - 20));
		this.panelH = Math.max(228, Math.min(380, this.height - 18));
		this.sidebarW = (this.panelW >= 510) ? 120 : 108;
		this.dockW = (this.panelW >= 460) ? ((this.panelW >= 540) ? 110 : 92) : 0;
		this.panelX = (this.width - this.panelW) / 2;
		this.panelY = (this.height - this.panelH) / 2;

		int centerW = panelW - sidebarW - dockW;
		int inputX = panelX + sidebarW + 26;
		int inputY = panelY + headerH + 12;
		int inputW = Math.max(80, centerW - 38);

		this.primaryInput = new EditBox(this.font, inputX, inputY, inputW, 12, Component.literal("Input"));
		this.primaryInput.setMaxLength(160);
		this.primaryInput.setBordered(false);
		this.primaryInput.setTextColor(CrimsonTheme.TEXT_PRIMARY);
		this.addWidget(this.primaryInput);

		DashboardPrefs.load();
		int[] hs = headerSearchRect();
		this.navSearchInput = new EditBox(this.font, hs[0] + 15, hs[1] + 5, Math.max(30, hs[2] - 32), 12, Component.literal("Search"));
		this.navSearchInput.setMaxLength(48);
		this.navSearchInput.setBordered(false);
		this.navSearchInput.setTextColor(CrimsonTheme.TEXT_PRIMARY);
		this.navSearchInput.setHint(navSearchHint());
		this.navSearchInput.setValue(this.navQuery);
		this.navSearchInput.setResponder(val -> {
			this.navQuery = val;
			this.contentScroll = 0;
			this.targetContentScroll = 0;
			configureInputForActiveTab();
		});

		this.stringInput = new EditBox(this.font, 0, 0, 80, 10, Component.literal("Value"));
		this.stringInput.setMaxLength(4096); // registry id lists can be long
		this.stringInput.setBordered(false);
		this.stringInput.setTextColor(CrimsonTheme.TEXT_PRIMARY);
		configureInputForActiveTab();
	}

	/** A page is visible when one is open and the sidebar search is empty. */
	boolean isPageShown() {
		return pageOpen && this.navQuery.isEmpty();
	}

	void openPage(int tab) {
		ClientStateSnapshot s = ClientStateSnapshot.INSTANCE;
		if (!this.navQuery.isEmpty()) {
			DashboardPrefs.category = TABS.get(tab).cat();
			DashboardPrefs.save();
			this.navQuery = "";
			if (this.navSearchInput != null) {
				this.navSearchInput.setValue("");
				this.navSearchInput.setFocused(false);
			}
		}
		s.activeTab = tab;
		pageOpen = true;
		this.contentScroll = 0;
		this.targetContentScroll = 0;
		this.searchQuery = "";
		this.tabSwitchMs = System.currentTimeMillis();
		configureInputForActiveTab();
	}

	void selectCategory(NavCategory cat) {
		boolean changed = DashboardPrefs.category != cat || pageOpen || !this.navQuery.isEmpty();
		DashboardPrefs.category = cat;
		DashboardPrefs.save();
		pageOpen = false;
		if (!this.navQuery.isEmpty() && this.navSearchInput != null) {
			this.navSearchInput.setValue("");
		}
		this.navQuery = "";
		if (changed) {
			this.contentScroll = 0;
			this.targetContentScroll = 0;
			this.tabSwitchMs = System.currentTimeMillis();
		}
		configureInputForActiveTab();
	}

	void startBinding(Keybind target, Module module, KeybindSetting setting) {
		this.bindingTarget = target;
		this.bindingModule = module;
		this.bindingSetting = setting;
	}

	private void finishBinding() {
		if (this.bindingModule != null) {
			VoidCore.EVENT_BUS.post(ModuleBindChangedEvent.get(this.bindingModule));
		}
		if (this.bindingSetting != null) {
			this.bindingSetting.onChanged();
		}
		this.bindingTarget = null;
		this.bindingModule = null;
		this.bindingSetting = null;
	}

	void beginStringEdit(StringSetting setting) {
		beginTextEdit(setting, setting.get());
	}

	void beginTextEdit(Setting<?> setting, String initial) {
		commitStringEdit();
		this.editingString = setting;
		this.stringInput.setValue(initial);
		this.stringInput.setFocused(true);
		this.setFocused(this.stringInput);
	}

	void placeStringInput(int x, int y, int w) {
		this.stringInput.setX(x);
		this.stringInput.setY(y);
		this.stringInput.setWidth(w);
	}

	private void commitStringEdit() {
		if (this.editingString != null) {
			if (this.editingString instanceof StringSetting ss) ss.set(this.stringInput.getValue());
			else this.editingString.parse(this.stringInput.getValue());
		}
		cancelStringEdit();
	}

	private void cancelStringEdit() {
		this.editingString = null;
		if (this.stringInput != null) this.stringInput.setFocused(false);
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

		if (!isPageShown()) {
			this.primaryInput.setVisible(false);
			this.primaryInput.setFocused(false);
			return;
		}

		switch (tab) {
			case 4 -> {
				ClientStateSnapshot s = ClientStateSnapshot.INSTANCE;
				this.primaryInput.setVisible(true);
				if (s.weaponStudioSubMode == 1) {
					this.primaryInput.setResponder(val -> {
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
					this.primaryInput.setHint(Component.literal("Exact damage...").withStyle(hintStyle()));
					this.primaryInput.setValue(formatWeaponStat(s.pendingBagDamage));
				} else if (s.weaponStudioSubMode == 2) {
					this.primaryInput.setHint(Component.literal("Search mobs...").withStyle(hintStyle()));
					this.primaryInput.setValue(this.searchQuery);
					this.primaryInput.setResponder(val -> {
						this.searchQuery = val;
					});
				} else {
					this.primaryInput.setHint(Component.literal("Search weapons...").withStyle(hintStyle()));
					this.primaryInput.setValue(this.searchQuery);
					this.primaryInput.setResponder(val -> {
						this.searchQuery = val;
						this.contentScroll = 0;
						this.targetContentScroll = 0;
					});
				}
			}
			case 5, 6, 15, 20 -> {
				this.primaryInput.setVisible(true);
				this.primaryInput.setHint(Component.translatable("vc.java.search").withStyle(hintStyle()));
				this.primaryInput.setValue(this.searchQuery);
				this.primaryInput.setResponder(val -> {
					this.searchQuery = val;
					this.contentScroll = 0;
					this.targetContentScroll = 0;
				});
			}
			case 8 -> {
				this.primaryInput.setVisible(true);
				this.primaryInput.setHint(Component.literal("Search target item...").withStyle(hintStyle()));
				this.primaryInput.setValue(this.searchQuery);
				this.primaryInput.setResponder(val -> {
					this.searchQuery = val;
				});
			}
			case 11 -> {
				this.primaryInput.setVisible(true);
				this.primaryInput.setResponder(val -> {
				});
				this.primaryInput.setHint(Component.literal("Target XP level...").withStyle(hintStyle()));
				this.primaryInput.setValue(String.valueOf(ClientStateSnapshot.INSTANCE.xpLevel));
			}
			case 12 -> {
				if (ClientStateSnapshot.INSTANCE.teleportSubTab == 3) {
					this.primaryInput.setVisible(true);
					this.primaryInput.setResponder(val -> {
					});
					this.primaryInput.setHint(Component.literal("X Y Z").withStyle(hintStyle()));
					ClientStateSnapshot s = ClientStateSnapshot.INSTANCE;
					this.primaryInput.setValue(((int) s.posX) + " " + ((int) s.posY) + " " + ((int) s.posZ));
				} else {
					this.primaryInput.setVisible(true);
					this.primaryInput.setHint(Component.translatable("vc.java.search").withStyle(hintStyle()));
					this.primaryInput.setValue(this.searchQuery);
					this.primaryInput.setResponder(val -> {
						this.searchQuery = val;
						this.contentScroll = 0;
						this.targetContentScroll = 0;
					});
				}
			}
			case 13 -> {
				this.primaryInput.setVisible(true);
				this.primaryInput.setResponder(val -> {
				});
				this.primaryInput.setHint(Component.literal("Waypoint name...").withStyle(hintStyle()));
				this.primaryInput.setValue("");
			}
			case 14 -> {
				this.primaryInput.setVisible(true);
				this.primaryInput.setResponder(val -> {
				});
				this.primaryInput.setHint(Component.literal("Enter command...").withStyle(hintStyle()));
				this.primaryInput.setValue("");
			}
			default -> {
				this.primaryInput.setVisible(false);
				this.primaryInput.setFocused(false);
			}
		}
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void renderBackground(GuiGraphics context, int mouseX, int mouseY, float delta) {
		// Native 1.21.11 Frosted Gaussian Blur (called once per frame; 100% compatible with Sodium & Iris!)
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
	public void render(GuiGraphics ctx, int mouseX, int mouseY, float delta) {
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
			applyInputTheme();
		}

		if (s.upgraderModalOpen) {
			// Pure distraction-free full-screen Ritual Sanctuary (no background panel clutter or bag-grid spoilers!)
			upgraderTab.renderRitualGachaModal(ctx, s, mouseX, mouseY);
			if (!this.hoveredTooltipStack.isEmpty()) {
				ctx.setTooltipForNextFrame(this.font, this.hoveredTooltipStack, mouseX, mouseY);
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
		ctx.blit(RenderPipelines.GUI_TEXTURED, EMBLEM_TEX, panelX + 10, panelY + 7, 0.0F, 0.0F, 20, 20, 64, 64, 64, 64);
		ctx.drawString(this.font, "VOID CLIENT", panelX + 35, panelY + 8, CrimsonTheme.TEXT_PRIMARY);
		String subLine = MOD_VERSION;
		ctx.drawString(this.font, subLine, panelX + 35, panelY + 19, CrimsonTheme.TEXT_MUTED);

		// Close Button (Rightmost)
		int closeX = panelX + panelW - 25;
		int closeY = panelY + 8;
		boolean closeHover = inRect(mouseX, mouseY, closeX, closeY, 18, 18);
		CrimsonTheme.drawSubtleButton(ctx, this.font, closeX, closeY, 18, 18, "✕", false, closeHover);
		clickZones.add(new ClickZone(closeX, closeY, 18, 18, this::onClose));

		// 5 Live Color Theme Swatches
		int swatchStep = 13;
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

		// Centered global search box (APEXX-style header)
		int[] hs = headerSearchRect();
		boolean searchFocused = this.navSearchInput.isFocused();
		CrimsonTheme.drawRoundedRect(ctx, hs[0], hs[1], hs[2], hs[3], 5.0F, CrimsonTheme.BG_INPUT);
		CrimsonTheme.drawRoundedOutline(ctx, hs[0], hs[1], hs[2], hs[3], 5.0F, 0.55F,
				searchFocused ? CrimsonTheme.CRIMSON_BRIGHT : CrimsonTheme.BORDER_SUBTLE);
		ctx.drawString(this.font, "⌕", hs[0] + 5, hs[1] + 5, searchFocused ? CrimsonTheme.CRIMSON_BRIGHT : CrimsonTheme.TEXT_MUTED);
		this.navSearchInput.setX(hs[0] + 15);
		this.navSearchInput.setY(hs[1] + 5);
		this.navSearchInput.setWidth(Math.max(30, hs[2] - 32));
		this.navSearchInput.render(ctx, mouseX, mouseY, delta);

		// (no status pills in the header: Totem / Time Stop / Wheel / RBD / Immortal / Fullbright are shown on their own pages)

		// 2. Sidebar: sectioned categories with entry-count badges (search lives in the header now)
		int sideX = panelX + 1;
		int sideY = panelY + headerH + 1;
		int sideH = panelH - headerH - 2;
		CrimsonTheme.drawRoundedRect(ctx, sideX + 1, sideY + 1, sidebarW - 1, sideH - 2, 6.0F, CrimsonTheme.BG_SIDEBAR);
		ctx.fill(sideX + sidebarW, sideY + 2, sideX + sidebarW + 1, sideY + sideH - 2, CrimsonTheme.BORDER_SUBTLE);

		int rowX = sideX + 5;
		int rowW = sidebarW - 10;
		int rowH = 20;

		int listY = sideY + 6;
		int listH = sideY + sideH - listY;
		NavCategory[] cats = NavCategory.values();
		// section labels above index 0 (PINNED), 1 (MODULES) and 7 (SYSTEM)
		int[] rowRelY = new int[cats.length];
		int sideRel = 0;
		for (int i = 0; i < cats.length; i++) {
			if (i == 0 || i == 1 || i == 7) sideRel += 15;
			rowRelY[i] = sideRel;
			sideRel += 22;
		}
		int totalSideH = sideRel + 6;
		this.maxSidebarScroll = Math.max(0, totalSideH - listH);
		this.sidebarScroll = Math.max(0.0, Math.min(this.maxSidebarScroll, this.sidebarScroll));

		boolean listMode = !this.navQuery.isEmpty();
		int selIdx = DashboardPrefs.category.ordinal();
		float targetActiveRelY = rowRelY[selIdx];
		if (this.animatedActiveTabRelY < 0.0F) {
			this.animatedActiveTabRelY = targetActiveRelY;
		} else {
			this.animatedActiveTabRelY += (targetActiveRelY - this.animatedActiveTabRelY) * (1.0F - (float) Math.exp(-uiDt * 22.0F));
		}

		ctx.enableScissor(sideX, listY, sideX + sidebarW, listY + listH);
		if (!listMode) {
			float animScreenY = listY + this.animatedActiveTabRelY - (float) this.sidebarScroll;
			CrimsonTheme.drawRoundedGradient(ctx, rowX, animScreenY, rowW, rowH, 5.0F,
					CrimsonTheme.withAlpha(CrimsonTheme.CRIMSON, 105),
					CrimsonTheme.withAlpha(CrimsonTheme.CRIMSON_DARK, 165));
			CrimsonTheme.drawRoundedOutline(ctx, rowX, animScreenY, rowW, rowH, 5.0F, 0.55F, CrimsonTheme.withAlpha(CrimsonTheme.CRIMSON_BRIGHT, 200));
			CrimsonTheme.drawRoundedRect(ctx, rowX + 1.8F, animScreenY + 4.5F, 1.3F, rowH - 9.0F, 0.65F, CrimsonTheme.CRIMSON_BRIGHT);
		}

		for (int i = 0; i < cats.length; i++) {
			NavCategory cat = cats[i];
			int catY = listY + rowRelY[i] - (int) Math.round(this.sidebarScroll);

			String section = switch (i) {
				case 0 -> "PINNED";
				case 1 -> "MODULES";
				case 7 -> "SYSTEM";
				default -> null;
			};
			if (section != null) {
				ctx.drawString(this.font, section, rowX + 2, catY - 13, CrimsonTheme.TEXT_MUTED);
			}

			boolean active = !listMode && selIdx == i;
			boolean hovered = inRect(mouseX, mouseY, sideX, listY, sidebarW, listH) && inRect(mouseX, mouseY, rowX, catY, rowW, rowH);

			if (!active && hovered) {
				CrimsonTheme.drawRoundedRect(ctx, rowX, catY, rowW, rowH, 5.0F, CrimsonTheme.BG_CARD_HOVER);
				CrimsonTheme.drawRoundedOutline(ctx, rowX, catY, rowW, rowH, 5.0F, 0.5F, CrimsonTheme.BORDER_HOVER);
			}
			int count = ModuleListView.countFor(cat);
			String cnt = count > 0 ? String.valueOf(count) : "";
			int cntW = cnt.isEmpty() ? 0 : this.font.width(cnt);
			boolean anyOn = ModuleListView.anyActive(s, cat);
			String label = (cat == NavCategory.FAVORITES ? "★ " : "") + cat.label;
			ctx.drawString(this.font, trimToWidth(label, rowW - cntW - 24), rowX + 9, catY + 6,
					active || hovered ? CrimsonTheme.TEXT_PRIMARY : CrimsonTheme.TEXT_SECONDARY);

			if (!cnt.isEmpty()) {
				ctx.drawString(this.font, cnt, rowX + rowW - 8 - cntW, catY + 6,
						anyOn ? CrimsonTheme.EMERALD : CrimsonTheme.TEXT_MUTED);
			} else if (anyOn) {
				CrimsonTheme.drawCircle(ctx, rowX + rowW - 5.5F, catY + 10.0F, 2.4F, CrimsonTheme.EMERALD);
			}

			if (catY + rowH > listY && catY < listY + listH) {
				int clipY1 = Math.max(listY, catY);
				int clipY2 = Math.min(listY + listH, catY + rowH);
				clickZones.add(new ClickZone(rowX, clipY1, rowW, clipY2 - clipY1, () -> selectCategory(cat)));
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
			ctx.drawString(this.font, glyph, ibX + 6, ibY + 5,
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

		// Fixed content header (title + stats + actions) — outside the scroll clip
		int headH = renderContentHeader(ctx, s, workX + 8, workY + 2, workW - 18, mouseX, mouseY);
		int listTop = workY + headH + 4;
		int visibleH = (workY + workH) - listTop;

		ctx.enableScissor(workX, listTop, workX + workW, workY + workH);
		int startY = listTop + 4 - (int) Math.round(this.contentScroll) + Math.round(tabSlideOffset);
		int endY = renderActiveTabContent(ctx, s, workX + 8, startY, workW - 18, listTop, workY + workH, mouseX, mouseY);
		int totalWorkH = (endY - startY) + 12;
		this.maxContentScroll = Math.max(0, totalWorkH - Math.max(1, visibleH));
		if (this.contentScroll > this.maxContentScroll) {
			this.contentScroll = this.maxContentScroll;
		}
		if (this.targetContentScroll > this.maxContentScroll) {
			this.targetContentScroll = this.maxContentScroll;
		}
		ctx.disableScissor();

		// Sleek Rounded Scrollbar Indicator (scoped to the list below the header)
		if (this.maxContentScroll > 0) {
			int sbX = workX + workW - 6;
			int trackY = listTop + 2;
			int trackH = (workY + workH) - trackY - 4;
			CrimsonTheme.drawRoundedRect(ctx, sbX, trackY, 3.0F, trackH, 1.5F, CrimsonTheme.withAlpha(CrimsonTheme.BORDER_SUBTLE, 110));
			int thumbH = Math.max(18, (int) ((visibleH / (double) totalWorkH) * trackH));
			int thumbY = trackY + (int) ((this.contentScroll / Math.max(1, this.maxContentScroll)) * (trackH - thumbH));
			CrimsonTheme.drawRoundedRect(ctx, sbX, thumbY, 3.0F, thumbH, 1.5F, CrimsonTheme.CRIMSON_BRIGHT);
		}

		// 4. Right Interactive 3D Character Showcase Dock
		if (this.dockW > 0) {
			renderPlayerShowcaseDock(ctx, s, panelX + panelW - dockW - 1, panelY + headerH + 1, dockW, panelH - headerH - 2, mouseX, mouseY);
		}

		// 5. Rounded Toast Notification Banner
		if (System.currentTimeMillis() < s.toastExpireMs && !s.toastText.isEmpty()) {
			int tw2 = Math.min(workW - 12, this.font.width(s.toastText) + 20);
			int tx = workX + workW - tw2 - 8;
			int ty = panelY + panelH - 23;
			int border = s.toastOk ? CrimsonTheme.EMERALD : CrimsonTheme.CRIMSON_BRIGHT;
			CrimsonTheme.drawRoundedRect(ctx, tx, ty, tw2, 17, 5.0F, CrimsonTheme.withAlpha(CrimsonTheme.BG_WINDOW, 246));
			CrimsonTheme.drawRoundedOutline(ctx, tx, ty, tw2, 17, 5.0F, 0.55F, CrimsonTheme.withAlpha(border, 200));
			CrimsonTheme.drawRoundedRect(ctx, tx + 2.0F, ty + 4.0F, 1.3F, 9.0F, 0.65F, border);
			ctx.drawString(this.font, trimToWidth(s.toastText, tw2 - 14), tx + 7, ty + 5, CrimsonTheme.TEXT_PRIMARY);
		}

		// 6. Held Item or Swatch Hover Tooltip
		if (!this.hoveredTooltipStack.isEmpty()) {
			ctx.setTooltipForNextFrame(this.font, this.hoveredTooltipStack, mouseX, mouseY);
		} else if (!this.hoveredCustomTip.isEmpty()) {
			ctx.setTooltipForNextFrame(this.font, Component.literal(this.hoveredCustomTip), mouseX, mouseY);
		}
	}

	void renderPlayerShowcaseDock(GuiGraphics ctx, ClientStateSnapshot s, int dx, int dy, int dw, int dh, int mx, int my) {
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
		int pillW = Math.min(innerW, this.font.width(modeStr) + 10);
		CrimsonTheme.drawBadge(ctx, this.font, dx + (dw - pillW) / 2, curY, modeStr,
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

		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null) {
			int entityScale = Math.max(22, Math.min(34, (stageH - 18) / 2));
			// Clamp look target slightly so head turn stays natural even when mouse is far away
			float lookX = Math.max(padX - 90.0F, Math.min(padX + innerW + 90.0F, (float) mx));
			float lookY = Math.max(curY - 50.0F, Math.min(curY + stageH + 50.0F, (float) my));
			InventoryScreen.renderEntityInInventoryFollowsMouse(ctx, padX + 2, curY + 2, padX + innerW - 2, curY + stageH - 4,
					entityScale, 0.0625F, lookX, lookY, mc.player);

			String pName = trimToWidth(mc.player.getName().getString(), innerW - 4);
			ctx.drawString(this.font, pName,
					dx + (dw - this.font.width(pName)) / 2, curY + stageH + 3, CrimsonTheme.TEXT_PRIMARY);
		}
		curY += stageH + 15;

		// 3. Live Health & XP Mini Vitals Card
		CrimsonTheme.drawRoundedRect(ctx, padX, curY, innerW, 36, 5.0F, CrimsonTheme.BG_CARD);
		CrimsonTheme.drawRoundedOutline(ctx, padX, curY, innerW, 36, 5.0F, 0.55F, CrimsonTheme.BORDER_SUBTLE);

		float maxHp = Math.max(1.0F, s.maxHealth);
		float hpRatio = Math.max(0.0F, Math.min(1.0F, s.health / maxHp));
		String hpTxt = String.format(Locale.ROOT, "❤ %.0f/%.0f", s.health, maxHp);
		GuiCompat.push(ctx);
		GuiCompat.translate(ctx, padX + 5.0F, curY + 4.0F);
		GuiCompat.scale(ctx, 0.78F, 0.78F);
		ctx.drawString(this.font, hpTxt, 0, 0, 0xFFFF6B84);
		GuiCompat.pop(ctx);

		int barX = padX + 5;
		int barW = innerW - 10;
		CrimsonTheme.drawRoundedRect(ctx, barX, curY + 13, barW, 4.5F, 2.2F, CrimsonTheme.BG_INPUT);
		if (hpRatio > 0.02F) {
			CrimsonTheme.drawRoundedGradient(ctx, barX, curY + 13, Math.max(4.0F, barW * hpRatio), 4.5F, 2.2F,
					0xFFFF5277, 0xFFD91E48);
		}

		String xpCoord = "✦ Lv." + s.xpLevel + " · Y:" + (int) Math.round(s.posY);
		GuiCompat.push(ctx);
		GuiCompat.translate(ctx, padX + 5.0F, curY + 23.0F);
		GuiCompat.scale(ctx, 0.76F, 0.76F);
		ctx.drawString(this.font, trimToWidth(xpCoord, (int) ((innerW - 8) / 0.76F)), 0, 0, CrimsonTheme.GOLD);
		GuiCompat.pop(ctx);

		// 4. Bottom Radial Quick-Wheel Button
		int btnY = dy + dh - quickBtnH - 5;
		boolean qHov = inRect(mx, my, padX, btnY, innerW, quickBtnH);
		String wheelKey = VoidModClient.getKeyLabel(VoidModClient.radialWheelKey, "R");
		String wheelBtnTxt = trimToWidth("Wheel [" + wheelKey + "]", innerW - 8);
		CrimsonTheme.drawSubtleButton(ctx, this.font, padX, btnY, innerW, quickBtnH, wheelBtnTxt, false, qHov);
		if (qHov) {
			this.hoveredCustomTip = "Open Quick Radial Wheel or press [" + wheelKey + "]";
		}
		clickZones.add(new ClickZone(padX, btnY, innerW, quickBtnH, () -> {
			if (this.minecraft != null) {
				this.minecraft.setScreen(new RadialWheelScreen());
			}
		}));
	}

	/**
	 * Big content header (APEXX-style): 2× page/section title, stats line and a
	 * back/favourite action button. Drawn outside the scroll clip so it stays
	 * fixed; returns its height in pixels.
	 */
	int renderContentHeader(GuiGraphics ctx, ClientStateSnapshot s, int x, int y, int w, int mx, int my) {
		int tab = s.activeTab;
		boolean pageShown = isPageShown() && tab >= 0 && tab < TABS.size();
		String title;
		String sub;
		if (!this.navQuery.isEmpty()) {
			title = "Search results";
			int n = ModuleListView.search(this.navQuery.trim().toLowerCase(Locale.ROOT)).size();
			sub = n + (n == 1 ? " result" : " results");
		} else if (pageShown) {
			TabDef def = TABS.get(tab);
			title = Component.translatableWithFallback(def.key(), def.fallback()).getString();
			sub = def.desc();
		} else {
			title = DashboardPrefs.category.label;
			sub = ModuleListView.statsLine(s, DashboardPrefs.category);
		}

		// Action button: back to the category while a page is open, otherwise favourites
		String btnLabel = pageShown ? ("‹ " + DashboardPrefs.category.label) : "★ Favourites";
		int bw = this.font.width(btnLabel) + 16;
		int bh = 16;
		int bx = x + w - bw;
		int by = y + 1;
		boolean fav = DashboardPrefs.category == NavCategory.FAVORITES;
		boolean hov = inRect(mx, my, bx, by, bw, bh);
		CrimsonTheme.drawSubtleButton(ctx, this.font, bx, by, bw, bh, btnLabel, pageShown || fav, hov);
		clickZones.add(new ClickZone(bx, by, bw, bh, pageShown
				? () -> selectCategory(DashboardPrefs.category)
				: () -> selectCategory(NavCategory.FAVORITES)));

		// 2× title (kept clear of the button)
		String clippedTitle = trimToWidth(title, Math.max(24, (w - bw - 16) / 2));
		GuiCompat.push(ctx);
		GuiCompat.translate(ctx, x, y);
		GuiCompat.scale(ctx, 2.0F, 2.0F);
		ctx.drawString(this.font, clippedTitle, 0, 0, CrimsonTheme.TEXT_PRIMARY);
		GuiCompat.pop(ctx);

		// Stats / description line
		ctx.drawString(this.font, trimToWidth(sub, w - 4), x, y + 20, CrimsonTheme.TEXT_MUTED);
		return 30;
	}

	int renderActiveTabContent(GuiGraphics ctx, ClientStateSnapshot s, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		int tab = s.activeTab;
		if (!isPageShown() || tab < 0 || tab >= tabViews.length) {
			return listView.render(ctx, s, x, y, w, clipTop, clipBot, mx, my);
		}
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
	int drawBackLocationCard(GuiGraphics ctx, ClientStateSnapshot s, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		if (!s.hasBackLocation) {
			return y;
		}
		boolean hov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, x, y, w, 24);
		CrimsonTheme.drawCard(ctx, x, y, w, 24, hov, CrimsonTheme.GOLD);
		String title = "↩ Return: " + s.backLabel;
		String coords = s.backDimension.replace("minecraft:", "") + " · " + (int) s.backX + ", " + (int) s.backY + ", " + (int) s.backZ;
		ctx.drawString(font, trimToWidth(title, w - 84), x + 8, y + 4, CrimsonTheme.GOLD);
		ctx.drawString(font, trimToWidth(coords, w - 84), x + 8, y + 14, CrimsonTheme.TEXT_SECONDARY);
		drawActionBtn(ctx, x + w - 74, y + 4, 68, 16, "↩ Back", 0xFF8C5319, clipTop, clipBot, mx, my,
				() -> sendAction("tp_back", new JsonObject()));
		return y + 28;
	}

	static ItemStack getClientStackAtSlot(int slot) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || slot < 0 || slot > 40) return ItemStack.EMPTY;
		return mc.player.getInventory().getItem(slot);
	}

	static void drawModernSlotBox(GuiGraphics ctx, int x, int y, int w, int h, boolean selected, boolean hovered, int selectedColor) {
		int bg = selected
				? CrimsonTheme.lerpColor(CrimsonTheme.BG_INPUT, selectedColor, 0.18F)
				: (hovered ? CrimsonTheme.BG_CARD_HOVER : CrimsonTheme.BG_INPUT);
		int border = selected ? CrimsonTheme.withAlpha(selectedColor, 210) : (hovered ? CrimsonTheme.CRIMSON_BRIGHT : CrimsonTheme.BORDER_SUBTLE);
		CrimsonTheme.drawRoundedRect(ctx, x, y, w, h, 4.0F, bg);
		CrimsonTheme.drawRoundedOutline(ctx, x, y, w, h, 4.0F, 0.55F, border);
	}

	int drawToggleCard(GuiGraphics ctx, int x, int y, int w, String title, boolean state,
							   int clipTop, int clipBot, int mx, int my, Runnable onClick) {
		int h = 20;
		boolean hov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, x, y, w, h);
		CrimsonTheme.drawCard(ctx, x, y, w, h, hov, state ? CrimsonTheme.CRIMSON : 0);
		int titleCol = state ? CrimsonTheme.TEXT_PRIMARY : (hov ? CrimsonTheme.TEXT_PRIMARY : CrimsonTheme.TEXT_SECONDARY);
		ctx.drawString(font, trimToWidth(title, w - 48), x + 8, y + 6, titleCol);
		CrimsonTheme.drawPillSwitch(ctx, x + w - 36, y + 3, state, hov);
		addClippedClick(x, y, w, h, clipTop, clipBot, onClick);
		return y + h + 3;
	}

	int drawSliderCard(GuiGraphics ctx, String id, int x, int y, int w, String label, String badge, int value, int min, int max,
							   int clipTop, int clipBot, int mx, int my, IntConsumer onPreview, IntConsumer onRelease) {
		int h = 28;
		boolean draggingThis = (activeSlider != null && activeSlider.id().equals(id));
		boolean hov = draggingThis || (inClip(mx, my, clipTop, clipBot) && inRect(mx, my, x, y, w, h));
		CrimsonTheme.drawCard(ctx, x, y, w, h, hov, CrimsonTheme.CRIMSON_DARK);
		CrimsonTheme.drawSlider(ctx, font, x + 8, y + 5, w - 16, label, badge, value, min, max, hov);
		if (y + h > clipTop && y < clipBot) {
			int cy1 = Math.max(clipTop, y);
			int cy2 = Math.min(clipBot, y + h);
			sliderZones.add(new SliderZone(id, x + 8, cy1, w - 16, cy2 - cy1, min, max, onPreview, onRelease));
		}
		return y + h + 4;
	}

	void drawActionBtn(GuiGraphics ctx, int x, int y, int w, int h, String label, int color,
							   int clipTop, int clipBot, int mx, int my, Runnable onClick) {
		boolean hov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, x, y, w, h);
		CrimsonTheme.drawButton(ctx, font, x, y, w, h, label, color, hov);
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

	/** Style used for EditBox placeholder hints (matches text fields on a dark theme). */
	private static Style hintStyle() {
		return Style.EMPTY.withColor(TextColor.fromRgb(CrimsonTheme.TEXT_MUTED & 0xFFFFFF));
	}

	/** Header search placeholder: styled so it reads as a hint, not typed text. */
	private static Component navSearchHint() {
		return Component.literal("Search modules...").withStyle(hintStyle());
	}

	/**
	 * Re-applies theme colors to the input fields after a palette change, without
	 * re-running {@link #configureInputForActiveTab()} (which would wipe waypoint /
	 * command text the user is typing).
	 */
	private void applyInputTheme() {
		if (navSearchInput != null) {
			navSearchInput.setTextColor(CrimsonTheme.TEXT_PRIMARY);
			navSearchInput.setHint(navSearchHint());
		}
		if (primaryInput != null) {
			primaryInput.setTextColor(CrimsonTheme.TEXT_PRIMARY);
		}
		if (stringInput != null) {
			stringInput.setTextColor(CrimsonTheme.TEXT_PRIMARY);
		}
	}

	// ==================== INPUT & SCROLL EVENTS ====================
	@Override
	public void onClose() {
		UpgraderTab.closeRitualModal(ClientStateSnapshot.INSTANCE);
		commitStringEdit();
		this.bindingTarget = null;
		if (ModuleListView.moduleSystemReady()) {
			Modules.get().save();
		}
		if (ModuleListView.hudReady()) Hud.get().save();
		if (this.returnTo != null && this.minecraft != null) {
			this.minecraft.setScreen(this.returnTo);
			return;
		}
		super.onClose();
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent click, boolean doubled) {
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

		if (this.bindingTarget != null) {
			// middle / side buttons can be bound; left or right click cancels
			if (button > 1 && this.bindingTarget.canBindTo(false, button, 0)) {
				this.bindingTarget.set(false, button, 0);
			}
			finishBinding();
			return true;
		}

		if (this.editingString != null) {
			if (this.stringInput.mouseClicked(click, doubled)) {
				return true;
			}
			commitStringEdit();
		}

		int[] hs = headerSearchRect();
		if (inRect(mouseX, mouseY, hs[0], hs[1], hs[2], hs[3])) {
			this.navSearchInput.mouseClicked(click, doubled);
			this.navSearchInput.setFocused(true);
			this.setFocused(this.navSearchInput);
			if (this.primaryInput != null) this.primaryInput.setFocused(false);
			return true;
		}
		this.navSearchInput.setFocused(false);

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
	public boolean mouseDragged(MouseButtonEvent click, double deltaX, double deltaY) {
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
	public boolean mouseReleased(MouseButtonEvent click) {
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
	public boolean keyPressed(KeyEvent input) {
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
			if (this.minecraft != null && this.minecraft.options.keyInventory.matches(input)) {
				return true;
			}
			return true;
		}

		if (this.bindingTarget != null) {
			if (keyCode == 256) {
				this.bindingTarget.set(Keybind.none());
			} else if (this.bindingTarget.canBindTo(true, keyCode, input.modifiers())) {
				this.bindingTarget.set(true, keyCode, input.modifiers());
			} else {
				return true; // lone modifier: wait for the real key
			}
			finishBinding();
			return true;
		}

		if (this.editingString != null) {
			if (keyCode == 256) {
				cancelStringEdit();
				return true;
			}
			if (keyCode == 257 || keyCode == 335) {
				commitStringEdit();
				return true;
			}
			this.stringInput.keyPressed(input);
			return true;
		}

		if (this.navSearchInput != null && this.navSearchInput.isFocused()) {
			if (keyCode == 256) {
				this.navSearchInput.setFocused(false);
				return true;
			}
			if (keyCode == 257 || keyCode == 335) {
				// Enter opens the first result
				List<ModuleListView.Entry> hits = ModuleListView.search(this.navQuery.trim().toLowerCase(Locale.ROOT));
				if (!this.navQuery.isBlank() && !hits.isEmpty()) {
					ModuleListView.Entry first = hits.get(0);
					if (first.module() == null) {
						openPage(first.tab());
					} else {
						expandedModule = first.module();
					}
				}
				this.navSearchInput.setFocused(false);
				return true;
			}
			this.navSearchInput.keyPressed(input);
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
			if (this.minecraft != null && this.minecraft.options.keyInventory.matches(input)) {
				return true;
			}
		}
		return super.keyPressed(input);
	}

	@Override
	public boolean charTyped(CharacterEvent input) {
		if (ClientStateSnapshot.INSTANCE.upgraderModalOpen) {
			return true;
		}
		if (this.editingString != null) {
			this.stringInput.charTyped(input);
			return true;
		}
		if (this.navSearchInput != null && this.navSearchInput.isFocused()) {
			this.navSearchInput.charTyped(input);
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
		if (maxW <= 8 || this.font.width(text) <= maxW) {
			return text;
		}
		return this.font.plainSubstrByWidth(text, maxW - 6) + "..";
	}

	/**
	 * Centered global search box in the header — shared by init(), render() and
	 * mouseClicked() so the EditBox always sits in exactly the same rect.
	 * Returns {x, y, w, h}.
	 */
	int[] headerSearchRect() {
		// keep clear of the title on the left and the swatch row / close on the right
		// (swatch bg starts at swatchStartX - 3 = panelX + panelW - 36 - groupW)
		int swatchGroupW = CrimsonTheme.PALETTES.length * 13 + 6;
		int left = panelX + 128;
		int right = panelX + panelW - 40 - swatchGroupW;
		int w = Math.max(70, Math.min(200, right - left));
		int x = left + Math.max(0, (right - left - w) / 2);
		return new int[]{x, panelY + 8, w, 18};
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
		Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, pitch));
	}
}
