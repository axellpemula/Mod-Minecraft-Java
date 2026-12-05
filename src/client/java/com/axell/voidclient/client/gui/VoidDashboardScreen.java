package com.axell.voidclient.client.gui;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.IntConsumer;

import com.axell.voidclient.VoidMod;
import com.axell.voidclient.autopilot.AutoPilotOre;
import com.axell.voidclient.builder.HouseBuilderCatalog;
import com.axell.voidclient.client.ClientStateSnapshot;
import com.axell.voidclient.client.VoidModClient;
import com.axell.voidclient.client.SystemQuestClientController;
import com.axell.voidclient.client.WheelClientController;
import com.axell.voidclient.feature.AdaptationFeature;
import com.axell.voidclient.feature.EnchantFeature;
import com.axell.voidclient.feature.ItemUpgraderFeature;
import com.axell.voidclient.feature.MerchantFeature;
import com.axell.voidclient.feature.SystemQuestFeature;
import com.axell.voidclient.feature.UncraftFeature;
import com.axell.voidclient.item.VoidItems;
import com.axell.voidclient.network.VoidNetworking;
import com.axell.voidclient.state.VoidStateManager;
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
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;

public class VoidDashboardScreen extends Screen {
	private static final Identifier EMBLEM_TEX = Identifier.of(VoidMod.MOD_ID, "textures/gui/emblem.png");
	private static final String MOD_VERSION = "v2.0.0";
	private static final String DEVELOPER_NAME = "xVoid Axell";
	private static boolean infoLangIndonesian = false;

	private record TabDef(String key, String fallback, Identifier icon) {
	}

	private record InfoEntry(
			Identifier icon,
			String title,
			String category,
			int accentColor,
			String descId,
			String descEn
	) {
	}

	private static final List<TabDef> TABS = List.of(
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

	private static final List<InfoEntry> INFO_ENTRIES = List.of(
			new InfoEntry(icon("merchant"), "Merchant Decree", "Village", 0xFF34D399,
					"Reroll instan, diskon 1-Emerald, restock tanpa batas, snipe buku Mending, dan breeding instan pada Villager.",
					"Instant trade reroll, 1-Emerald discounts, infinite restock, Mending book sniper, and instant breeding on Villagers."),
			new InfoEntry(icon("backpack"), "Void Backpack", "Storage", 0xFFA855F7,
					"Tekan {KEY_BACKPACK} untuk membuka 270 slot (5 halaman), Sort, Quick-Stack peti, dan overflow tambang.",
					"Press {KEY_BACKPACK} for 270 slots (5 pages), Sort, Quick-Stack to chests, and mining overflow."),
			new InfoEntry(icon("builder"), "House Builder", "Builder", 0xFF38E8B0,
					"Pratinjau 3D 308+ struktur, scan blueprint kustom, Auto-Foundation, dan tarik blok dari Backpack & peti.",
					"3D preview for 308+ structures, custom blueprint scanner, Auto-Foundation, and Backpack/chest pull."),
			new InfoEntry(icon("system_quest"), "System Quest & 3D Hologram", "Divine", 0xFF00E5FF,
					"Buka jendela Hunter 3D dengan {KEY_SYSTEM}, ekstrak prajurit bayangan dengan {KEY_ARISE}, dan aktifkan Rune Skill dengan {KEY_SKILL}.",
					"Open the 3D Hunter window with {KEY_SYSTEM}, extract Shadow Soldiers with {KEY_ARISE}, and cast Rune Skills with {KEY_SKILL}."),
			new InfoEntry(icon("adaptation"), "Wheel of Adaptation", "Divine", 0xFFFFC94A,
					"Pasang pada Sub-Slot Kepala di Inventory {KEY_INV} untuk adaptasi otomatis terhadap serangan, efek buruk, dan armor lawan.",
					"Equip in the Head Sub-Slot via Inventory {KEY_INV} to adapt to incoming hits, debuffs, and enemy armor."),
			new InfoEntry(icon("immortal"), "Immortal", "Protection", 0xFF23D17B,
					"Kebal terhadap semua jenis damage, menjaga lapar tetap penuh, dan menyelamatkan otomatis dari Void.",
					"Blocks all incoming damage, keeps hunger full, and rescues you from the Void."),
			new InfoEntry(icon("fullbright"), "Fullbright", "Protection", 0xFFFFB838,
					"Tekan {KEY_FULLBRIGHT} untuk penerangan penuh di gua gelap dan Nether tanpa efek kabut.",
					"Press {KEY_FULLBRIGHT} for clear daylight vision in dark caves and the Nether."),
			new InfoEntry(icon("totem"), "Auto-Totem", "Protection", 0xFFFFB838,
					"Memicu Totem of Undying otomatis dari slot tas mana pun saat terkena serangan mematikan.",
					"Triggers Totems of Undying directly from any bag slot upon taking fatal damage."),
			new InfoEntry(icon("rbd"), "Return by Death", "Protection", 0xFFC86BFF,
					"Mencegah kematian permanen lalu memutar balik waktu dunia ke kondisi aman beberapa detik sebelumnya.",
					"Prevents fatal death and rewinds world state back up to 60 seconds."),
			new InfoEntry(icon("timestop"), "Time Stop", "Protection", 0xFF7DD3FC,
					"Tekan {KEY_TIMESTOP} untuk membekukan waktu dunia sementara semua seranganmu menumpuk hingga waktu berjalan lagi.",
					"Press {KEY_TIMESTOP} to freeze world time and stack attacks until time resumes."),
			new InfoEntry(icon("veinminer"), "Vein Miner & Instant Smelt", "World & Ore", 0xFF38C9FF,
					"Tambang bijih & pohon sekaligus dengan Auto-Collect dan Instant Smelt hemat bahan bakar.",
					"Mine veins & trees at once with Auto-Collect and fuel-balanced Instant Smelt."),
			new InfoEntry(icon("sneakgrow"), "Sneak Grow", "World & Ore", 0xFF23D17B,
					"Jongkok di dekat tanaman atau bibit pohon untuk mempercepat pertumbuhannya secara instan.",
					"Sneak near crops or saplings to rapidly accelerate growth."),
			new InfoEntry(icon("oreplus"), "Ore Plus+", "World & Ore", 0xFFFF8C38,
					"Lipatgandakan hasil tambang bijih mentah dengan filter aktif per jenis bijih.",
					"Multiply raw ore drops with individual per-ore toggles."),
			new InfoEntry(icon("weapons"), "Weapons & Aim Assist", "Gear & Magic", 0xFFFF4264,
					"Ubah Attack Damage dan Speed senjata, serta atur Aimbot, Silent Aim, dan daftar proteksi mob.",
					"Customize weapon Damage and Speed, and configure Aimbot, Silent Aim, and target filters."),
			new InfoEntry(icon("enchant"), "Enchants & Books", "Gear & Magic", 0xFFC86BFF,
					"Pasang enchant hingga Lv. 25, gabungkan enchant bebas konflik dengan God Stack, atau ambil Enchanted Book instan.",
					"Apply enchantments up to Lv. 25, stack conflicting enchants with God Stack, or claim Enchanted Books."),
			new InfoEntry(icon("repair"), "Instant Repair", "Gear & Magic", 0xFF38C9FF,
					"Pulihkan penuh durability item di tangan, armor, hotbar, atau seluruh tas tanpa biaya XP.",
					"Restore full durability to held gear, armor, hotbar, or your entire bag."),
			new InfoEntry(icon("upgrader"), "Item Upgrader", "Gear & Magic", 0xFFE02444,
					"Korbankan item untuk peluang tempa ke item target pilihan dengan pewarisan enchant dan jaminan Pity 100%.",
					"Sacrifice items to roll for any target item with enchantment inheritance and 100% Pity."),
			new InfoEntry(icon("uncraft"), "Uncraft", "Gear & Magic", 0xFF23D17B,
					"Urai kembali item hasil crafting ke bahan dasar dan ekstrak semua enchant menjadi buku.",
					"Break crafted items back into raw materials and extract enchantments into books."),
			new InfoEntry(icon("effects"), "Effects & XP", "Gear & Magic", 0xFFC86BFF,
					"Berikan efek potion hingga durasi tak terbatas, hapus efek buruk, dan atur level XP secara instan.",
					"Apply custom or infinite potion buffs, clear debuffs, and manage XP levels."),
			new InfoEntry(icon("teleport"), "Teleport, Waypoints & Console", "Navigation", 0xFF38C9FF,
					"Teleport ke Biome, Struktur, Pemain, atau Waypoint lintas dimensi, serta kelola Gamemode dan Gamerules.",
					"Warp to Biomes, Structures, Players, or saved Waypoints, and toggle Gamemodes or Gamerules."),
			new InfoEntry(EMBLEM_TEX, "Quick Radial Wheel", "Shortcut", 0xFFFF4264,
					"Tekan {KEY_WHEEL} untuk membuka menu roda cepat berisi pintasan fitur utama.",
					"Press {KEY_WHEEL} to open the quick 8-slice shortcut wheel.")
	);

	private record NamedEntry(String id, String label) {
	}

	private static final List<NamedEntry> BIOMES = List.of(
			new NamedEntry("minecraft:cherry_grove", "Cherry Grove"),
			new NamedEntry("minecraft:mushroom_fields", "Mushroom Fields"),
			new NamedEntry("minecraft:deep_dark", "Deep Dark"),
			new NamedEntry("minecraft:lush_caves", "Lush Caves"),
			new NamedEntry("minecraft:dripstone_caves", "Dripstone Caves"),
			new NamedEntry("minecraft:meadow", "Meadow"),
			new NamedEntry("minecraft:plains", "Plains"),
			new NamedEntry("minecraft:sunflower_plains", "Sunflower Plains"),
			new NamedEntry("minecraft:flower_forest", "Flower Forest"),
			new NamedEntry("minecraft:dark_forest", "Dark Forest"),
			new NamedEntry("minecraft:jungle", "Jungle"),
			new NamedEntry("minecraft:bamboo_jungle", "Bamboo Jungle"),
			new NamedEntry("minecraft:mangrove_swamp", "Mangrove Swamp"),
			new NamedEntry("minecraft:swamp", "Swamp"),
			new NamedEntry("minecraft:desert", "Desert"),
			new NamedEntry("minecraft:badlands", "Badlands"),
			new NamedEntry("minecraft:ice_spikes", "Ice Spikes"),
			new NamedEntry("minecraft:jagged_peaks", "Jagged Peaks"),
			new NamedEntry("minecraft:warm_ocean", "Warm Ocean"),
			new NamedEntry("minecraft:crimson_forest", "Crimson Forest"),
			new NamedEntry("minecraft:warped_forest", "Warped Forest"),
			new NamedEntry("minecraft:soul_sand_valley", "Soul Sand Valley"),
			new NamedEntry("minecraft:basalt_deltas", "Basalt Deltas"),
			new NamedEntry("minecraft:end_highlands", "End Highlands")
	);

	private static final List<NamedEntry> STRUCTURES = List.of(
			new NamedEntry("minecraft:trial_chambers", "Trial Chambers"),
			new NamedEntry("minecraft:ancient_city", "Ancient City"),
			new NamedEntry("minecraft:stronghold", "Stronghold"),
			new NamedEntry("minecraft:mansion", "Woodland Mansion"),
			new NamedEntry("minecraft:monument", "Ocean Monument"),
			new NamedEntry("minecraft:village_plains", "Plains Village"),
			new NamedEntry("minecraft:village_desert", "Desert Village"),
			new NamedEntry("minecraft:village_taiga", "Taiga Village"),
			new NamedEntry("minecraft:pillager_outpost", "Pillager Outpost"),
			new NamedEntry("minecraft:desert_pyramid", "Desert Pyramid"),
			new NamedEntry("minecraft:jungle_pyramid", "Jungle Temple"),
			new NamedEntry("minecraft:igloo", "Igloo"),
			new NamedEntry("minecraft:swamp_hut", "Witch Hut"),
			new NamedEntry("minecraft:trail_ruins", "Trail Ruins"),
			new NamedEntry("minecraft:shipwreck", "Shipwreck"),
			new NamedEntry("minecraft:buried_treasure", "Buried Treasure"),
			new NamedEntry("minecraft:fortress", "Nether Fortress"),
			new NamedEntry("minecraft:bastion_remnant", "Bastion Remnant"),
			new NamedEntry("minecraft:end_city", "End City")
	);

	private static final List<NamedEntry> EFFECTS = List.of(
			new NamedEntry("minecraft:night_vision", "Night Vision"),
			new NamedEntry("minecraft:speed", "Speed"),
			new NamedEntry("minecraft:haste", "Haste"),
			new NamedEntry("minecraft:strength", "Strength"),
			new NamedEntry("minecraft:regeneration", "Regeneration"),
			new NamedEntry("minecraft:resistance", "Resistance"),
			new NamedEntry("minecraft:fire_resistance", "Fire Resistance"),
			new NamedEntry("minecraft:water_breathing", "Water Breathing"),
			new NamedEntry("minecraft:jump_boost", "Jump Boost"),
			new NamedEntry("minecraft:absorption", "Absorption"),
			new NamedEntry("minecraft:health_boost", "Health Boost"),
			new NamedEntry("minecraft:saturation", "Saturation"),
			new NamedEntry("minecraft:slow_falling", "Slow Falling"),
			new NamedEntry("minecraft:conduit_power", "Conduit Power"),
			new NamedEntry("minecraft:dolphins_grace", "Dolphin's Grace"),
			new NamedEntry("minecraft:hero_of_the_village", "Hero of the Village")
	);

	private static final int[] WAYPOINT_COLORS = {
			0xFFDC1E36, 0xFFFF8822, 0xFFFFCC22, 0xFF23D17B, 0xFF38C9FF, 0xFFA26BFF, 0xFFFF66B8
	};

	private record ClickZone(int x, int y, int w, int h, Runnable action) {
		boolean contains(double mx, double my) {
			return mx >= x && mx < x + w && my >= y && my < y + h;
		}
	}

	private record SliderZone(String id, int x, int y, int w, int h, int min, int max, IntConsumer onPreview, IntConsumer onRelease) {
		boolean contains(double mx, double my) {
			return mx >= x && mx < x + w && my >= y && my < y + h;
		}

		int valueAt(double mx) {
			double clamped = Math.max(0.0, Math.min(1.0, (mx - x) / (double) Math.max(1, w)));
			return min + (int) Math.round(clamped * (max - min));
		}
	}

	private int panelX, panelY, panelW, panelH;
	private int sidebarW = 120;
	private int dockW = 108;
	private int headerH = 34;
	private double sidebarScroll = 0.0;
	private double targetSidebarScroll = 0.0;
	private double contentScroll = 0.0;
	private double targetContentScroll = 0.0;
	private int maxContentScroll = 0;
	private int maxSidebarScroll = 0;
	private float animatedActiveTabRelY = -1.0F;
	private long tabSwitchMs = 0L;
	private long lastUiFrameNs = System.nanoTime();
	private String hoveredCustomTip = "";

	private final List<ClickZone> clickZones = new ArrayList<>();
	private final List<SliderZone> sliderZones = new ArrayList<>();
	private SliderZone activeSlider = null;
	private int pendingSliderValue = 0;

	private TextFieldWidget primaryInput;
	private String searchQuery = "";
	private ItemStack hoveredTooltipStack = ItemStack.EMPTY;

	public VoidDashboardScreen() {
		super(Text.literal("Void Client"));
	}

	private static Identifier icon(String name) {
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

	private void configureInputForActiveTab() {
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
			renderRitualGachaModal(ctx, s, mouseX, mouseY);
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

	private static String sidebarCategoryTitle(int tabIdx) {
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

	private void renderPlayerShowcaseDock(DrawContext ctx, ClientStateSnapshot s, int dx, int dy, int dw, int dh, int mx, int my) {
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

	private int renderActiveTabContent(DrawContext ctx, ClientStateSnapshot s, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		return switch (s.activeTab) {
			case 0 -> renderProtectionTab(ctx, s, x, y, w, clipTop, clipBot, mx, my);
			case 1 -> renderVeinTab(ctx, s, x, y, w, clipTop, clipBot, mx, my);
			case 2 -> renderSneakTab(ctx, s, x, y, w, clipTop, clipBot, mx, my);
			case 3 -> renderOrePlusTab(ctx, s, x, y, w, clipTop, clipBot, mx, my);
			case 4 -> renderWeaponDamageTab(ctx, s, x, y, w, clipTop, clipBot, mx, my);
			case 5 -> renderEnchantTab(ctx, s, x, y, w, clipTop, clipBot, mx, my);
			case 6 -> renderBooksTab(ctx, s, x, y, w, clipTop, clipBot, mx, my);
			case 7 -> renderRepairTab(ctx, s, x, y, w, clipTop, clipBot, mx, my);
			case 8 -> renderUpgraderTab(ctx, s, x, y, w, clipTop, clipBot, mx, my);
			case 9 -> renderUncraftTab(ctx, s, x, y, w, clipTop, clipBot, mx, my);
			case 10 -> renderEffectsTab(ctx, s, x, y, w, clipTop, clipBot, mx, my);
			case 11 -> renderXpTab(ctx, s, x, y, w, clipTop, clipBot, mx, my);
			case 12 -> renderTeleportTab(ctx, s, x, y, w, clipTop, clipBot, mx, my);
			case 13 -> renderWaypointsTab(ctx, s, x, y, w, clipTop, clipBot, mx, my);
			case 14 -> renderConsoleTab(ctx, s, x, y, w, clipTop, clipBot, mx, my);
			case 15 -> renderAdaptationTab(ctx, s, x, y, w, clipTop, clipBot, mx, my);
			case 16 -> renderSystemQuestTab(ctx, s, x, y, w, clipTop, clipBot, mx, my);
			case 17 -> renderHouseBuilderTab(ctx, s, x, y, w, clipTop, clipBot, mx, my);
			case 18 -> renderVoidBackpackTab(ctx, s, x, y, w, clipTop, clipBot, mx, my);
			case 19 -> renderMerchantTab(ctx, s, x, y, w, clipTop, clipBot, mx, my);
			case 20 -> renderInfoTab(ctx, s, x, y, w, clipTop, clipBot, mx, my);
			default -> y;
		};
	}

	// ==================== TAB 0: PROTECTION ====================
	private int renderProtectionTab(DrawContext ctx, ClientStateSnapshot s, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		CrimsonTheme.drawSectionHeader(ctx, textRenderer, x, y, w, "SURVIVAL SHIELD & VISION");
		y += 18;
		y = drawToggleCard(ctx, x, y, w, "Immortal",
				s.immortal, clipTop, clipBot, mx, my, () -> sendAction("toggle_immortal", new JsonObject()));
		y = drawToggleCard(ctx, x, y, w, "Fullbright",
				s.fullbright, clipTop, clipBot, mx, my, () -> {
					s.fullbright = !s.fullbright;
					JsonObject o = new JsonObject();
					o.addProperty("value", s.fullbright);
					sendAction("toggle_fullbright", o);
				});

		CrimsonTheme.drawSectionHeader(ctx, textRenderer, x, y + 4, w, "AUTO-TOTEM: " + s.totemCount + "");
		y += 22;
		y = drawToggleCard(ctx, x, y, w, "Auto-Totem",
				s.autoTotem, clipTop, clipBot, mx, my, () -> sendAction("toggle_autototem", new JsonObject()));
		y = drawToggleCard(ctx, x, y, w, "Auto-Refill",
				s.autoTotemOffhand, clipTop, clipBot, mx, my, () -> sendAction("toggle_autototem_offhand", new JsonObject()));
		y = drawToggleCard(ctx, x, y, w, "Low-HP Panic Saver",
				s.panicSaver, clipTop, clipBot, mx, my, () -> sendAction("toggle_panic_saver", new JsonObject()));

		y = drawSliderCard(ctx, "panic_hp", x, y, w, "Panic HP Threshold", (s.panicHpThreshold / 2.0F) + " ❤",
				s.panicHpThreshold, 2, 18, clipTop, clipBot, mx, my,
				v -> s.panicHpThreshold = v,
				v -> sendIntAction("set_panic_hp", v));

		String rbdHdr = s.returnByDeathCooldownLeft > 0
				? ("⏪ RETURN BY DEATH COOLDOWN: " + s.returnByDeathCooldownLeft + "S")
				: "⏪ RETURN BY DEATH";
		CrimsonTheme.drawSectionHeader(ctx, textRenderer, x, y + 4, w, rbdHdr);
		y += 22;
		y = drawToggleCard(ctx, x, y, w, "Return by Death",
				s.returnByDeath, clipTop, clipBot, mx, my, () -> sendAction("toggle_rbd", new JsonObject()));

		y = drawSliderCard(ctx, "rbd_sec", x, y, w,
				"Rewind Time Window",
				"-" + s.returnByDeathSeconds + "s",
				s.returnByDeathSeconds, 15, 60, clipTop, clipBot, mx, my,
				v -> s.returnByDeathSeconds = v,
				v -> sendIntAction("set_rbd_seconds", v));

		String cdBadge = s.returnByDeathCooldown == 0 ? "Always Ready" : (s.returnByDeathCooldown + "s");
		y = drawSliderCard(ctx, "rbd_cd", x, y, w,
				"Rewind Cooldown",
				cdBadge,
				s.returnByDeathCooldown, 0, 300, clipTop, clipBot, mx, my,
				v -> s.returnByDeathCooldown = v,
				v -> sendIntAction("set_rbd_cooldown", v));

		String tsKey = VoidModClient.getKeyLabel(VoidModClient.timeStopKey, "V");
		String tsHdr = s.timeStopActive
				? ("⏸ TIME STOP · FROZEN [" + tsKey + "]")
				: ("⏸ TIME STOP · [" + tsKey + "]");
		CrimsonTheme.drawSectionHeader(ctx, textRenderer, x, y + 4, w, tsHdr);
		y += 22;
		y = drawToggleCard(ctx, x, y, w, "Time Stop",
				s.timeStopEnabled, clipTop, clipBot, mx, my,
				() -> sendAction("toggle_timestop_enabled", new JsonObject()));
		return y;
	}

	// ==================== TAB 1: VEIN MINER & TREE ====================
	private int renderVeinTab(DrawContext ctx, ClientStateSnapshot s, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		CrimsonTheme.drawSectionHeader(ctx, textRenderer, x, y, w, "VEIN MINER & TREE");
		y += 18;
		y = drawToggleCard(ctx, x, y, w, "Vein Miner",
				s.veinMiner, clipTop, clipBot, mx, my, () -> sendAction("toggle_vein", new JsonObject()));
		y = drawToggleCard(ctx, x, y, w, "Tree Capitator",
				s.treeCapitator, clipTop, clipBot, mx, my, () -> sendAction("toggle_tree", new JsonObject()));
		y = drawToggleCard(ctx, x, y, w, "Auto-Collect",
				s.veinAutoCollect, clipTop, clipBot, mx, my, () -> sendAction("toggle_autocollect", new JsonObject()));
		y = drawToggleCard(ctx, x, y, w, "Instant Smelt",
				s.instantSmelt, clipTop, clipBot, mx, my, () -> sendAction("toggle_instant_smelt", new JsonObject()));
		y = drawToggleCard(ctx, x, y, w, "Fast Leaf Decay",
				s.fastLeafDecay, clipTop, clipBot, mx, my, () -> sendAction("toggle_leafdecay", new JsonObject()));

		y = drawSliderCard(ctx, "vein_max", x, y, w, "Max Blocks", s.veinMaxBlocks + "",
				s.veinMaxBlocks, 4, 128, clipTop, clipBot, mx, my,
				v -> s.veinMaxBlocks = v,
				v -> sendIntAction("set_vein_max", v));

		return renderAutoPilotSection(ctx, s, x, y, w, clipTop, clipBot, mx, my);
	}

	// ---- Auto Pilot (AI miner) — lives in the Vein & Tree tab
	private int renderAutoPilotSection(DrawContext ctx, ClientStateSnapshot s, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		CrimsonTheme.drawSectionHeader(ctx, textRenderer, x, y + 4, w, s.autoPilot ? "AUTO PILOT · RUNNING" : "AUTO PILOT");
		y += 22;
		y = drawToggleCard(ctx, x, y, w, "Auto Pilot",
				s.autoPilot, clipTop, clipBot, mx, my, () -> sendAction("ap_toggle", new JsonObject()));

		CrimsonTheme.drawSectionHeader(ctx, textRenderer, x, y + 4, w, "ORES · TAP AGAIN = ★ PRIORITY");
		y += 20;
		int half = (w - 6) / 2;
		AutoPilotOre[] ores = AutoPilotOre.values();
		for (int i = 0; i < ores.length; i += 2) {
			for (int col = 0; col < 2 && (i + col) < ores.length; col++) {
				AutoPilotOre ore = ores[i + col];
				int cx = x + col * (half + 6);
				boolean on = ore.in(s.apOreMask);
				boolean star = on && ore.in(s.apPriorityMask);
				boolean hov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, cx, y, half, 20);
				CrimsonTheme.drawCard(ctx, cx, y, half, 20, hov, star ? CrimsonTheme.GOLD : (on ? CrimsonTheme.CRIMSON : 0));
				ctx.drawTextWithShadow(textRenderer, (star ? "★ " : "") + ore.label, cx + 7, y + 6,
						star ? CrimsonTheme.GOLD : (on ? CrimsonTheme.TEXT_PRIMARY : CrimsonTheme.TEXT_MUTED));
				CrimsonTheme.drawPillSwitch(ctx, cx + half - 34, y + 3, on, hov);
				addClippedClick(cx, y, half, 20, clipTop, clipBot, () -> {
					JsonObject o = new JsonObject();
					o.addProperty("ore", ore.key);
					sendAction("ap_cycle_ore", o);
				});
			}
			y += 23;
		}
		y += 2;

		y = drawSliderCard(ctx, "ap_radius", x, y, w, "Search Radius", s.apRadius + "m",
				s.apRadius, 16, 64, clipTop, clipBot, mx, my,
				v -> s.apRadius = v,
				v -> sendIntAction("ap_set_radius", v));
		y = drawSliderCard(ctx, "ap_miny", x, y, w, "Min Y", String.valueOf(s.apMinY),
				s.apMinY, -64, 320, clipTop, clipBot, mx, my,
				v -> s.apMinY = v,
				v -> sendIntAction("ap_set_miny", v));
		y = drawSliderCard(ctx, "ap_maxy", x, y, w, "Max Y", String.valueOf(s.apMaxY),
				s.apMaxY, -64, 320, clipTop, clipBot, mx, my,
				v -> s.apMaxY = v,
				v -> sendIntAction("ap_set_maxy", v));
		y = drawSliderCard(ctx, "ap_target", x, y, w, "Stop After", s.apTarget == 0 ? "∞" : (s.apTarget + " ores"),
				s.apTarget, 0, 256, clipTop, clipBot, mx, my,
				v -> s.apTarget = v,
				v -> sendIntAction("ap_set_target", v));
		y = drawSliderCard(ctx, "ap_flee", x, y, w, "Flee At", s.apFleeHp + " HP",
				s.apFleeHp, 2, 16, clipTop, clipBot, mx, my,
				v -> s.apFleeHp = v,
				v -> sendIntAction("ap_set_flee", v));

		y = drawToggleCard(ctx, x, y, w, "Fight Mobs",
				s.apFight, clipTop, clipBot, mx, my, () -> sendAction("ap_toggle_fight", new JsonObject()));
		y = drawToggleCard(ctx, x, y, w, "Auto Eat",
				s.apEat, clipTop, clipBot, mx, my, () -> sendAction("ap_toggle_eat", new JsonObject()));
		y = drawToggleCard(ctx, x, y, w, "Place Torches",
				s.apTorch, clipTop, clipBot, mx, my, () -> sendAction("ap_toggle_torch", new JsonObject()));
		y = drawToggleCard(ctx, x, y, w, "Auto Craft",
				s.apCraft, clipTop, clipBot, mx, my, () -> sendAction("ap_toggle_craft", new JsonObject()));
		y = drawToggleCard(ctx, x, y, w, "Trash Junk",
				s.apTrash, clipTop, clipBot, mx, my, () -> sendAction("ap_toggle_trash", new JsonObject()));
		y = drawToggleCard(ctx, x, y, w, "Use Backpack",
				s.apBackpack, clipTop, clipBot, mx, my, () -> sendAction("ap_toggle_backpack", new JsonObject()));
		return y;
	}

	// ==================== TAB 2: SNEAK GROW ====================
	private int renderSneakTab(DrawContext ctx, ClientStateSnapshot s, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		CrimsonTheme.drawSectionHeader(ctx, textRenderer, x, y, w, "SNEAK GROW");
		y += 18;
		y = drawToggleCard(ctx, x, y, w, "Sneak Grow",
				s.sneakGrow, clipTop, clipBot, mx, my, () -> sendAction("toggle_sneakgrow", new JsonObject()));
		y = drawToggleCard(ctx, x, y, w, "Instant Maturity",
				s.sneakGrowInstant, clipTop, clipBot, mx, my, () -> sendAction("toggle_sneak_instant", new JsonObject()));
		y = drawToggleCard(ctx, x, y, w, "Particles",
				s.sneakGrowParticles, clipTop, clipBot, mx, my, () -> sendAction("toggle_sneak_particles", new JsonObject()));

		y = drawSliderCard(ctx, "sneak_rad", x, y, w, "Radius", s.sneakGrowRadius + "m",
				s.sneakGrowRadius, 1, 10, clipTop, clipBot, mx, my,
				v -> s.sneakGrowRadius = v,
				v -> sendIntAction("set_sneak_radius", v));
		y = drawSliderCard(ctx, "sneak_spd", x, y, w, "Growth Speed", "x" + s.sneakGrowSpeed,
				s.sneakGrowSpeed, 1, 20, clipTop, clipBot, mx, my,
				v -> s.sneakGrowSpeed = v,
				v -> sendIntAction("set_sneak_speed", v));
		return y;
	}

	// ==================== TAB 3: ORE PLUS+ ====================
	private int renderOrePlusTab(DrawContext ctx, ClientStateSnapshot s, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		CrimsonTheme.drawSectionHeader(ctx, textRenderer, x, y, w, "ORE PLUS+");
		y += 18;
		y = drawToggleCard(ctx, x, y, w, "Ore Plus+",
				s.orePlusEnabled, clipTop, clipBot, mx, my, () -> sendAction("toggle_oreplus", new JsonObject()));

		y = drawSliderCard(ctx, "ore_mult", x, y, w, "Drop Multiplier", "x" + s.orePlusMultiplier,
				s.orePlusMultiplier, 2, 4, clipTop, clipBot, mx, my,
				v -> s.orePlusMultiplier = v,
				v -> sendIntAction("set_ore_multiplier", v));

		int half = (w - 6) / 2;
		drawActionBtn(ctx, x, y, half, 18, "Enable All", CrimsonTheme.CRIMSON, clipTop, clipBot, mx, my, () -> {
			JsonObject o = new JsonObject();
			o.addProperty("enable", true);
			sendAction("set_all_ores", o);
		});
		drawActionBtn(ctx, x + half + 6, y, half, 18, "Disable All", 0xFF3A2029, clipTop, clipBot, mx, my, () -> {
			JsonObject o = new JsonObject();
			o.addProperty("enable", false);
			sendAction("set_all_ores", o);
		});
		y += 24;

		CrimsonTheme.drawSectionHeader(ctx, textRenderer, x, y, w, "ORES");
		y += 16;
		List<String> keys = VoidStateManager.ALL_ORE_KEYS;
		for (int i = 0; i < keys.size(); i += 2) {
			for (int col = 0; col < 2 && (i + col) < keys.size(); col++) {
				String key = keys.get(i + col);
				int cx = x + col * (half + 6);
				boolean on = Boolean.TRUE.equals(s.ores.getOrDefault(key, true));
				boolean hov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, cx, y, half, 20);
				CrimsonTheme.drawCard(ctx, cx, y, half, 20, hov, on ? CrimsonTheme.CRIMSON : 0);
				ctx.drawTextWithShadow(textRenderer, formatIdLabel(key), cx + 7, y + 6, on ? CrimsonTheme.TEXT_PRIMARY : CrimsonTheme.TEXT_MUTED);
				CrimsonTheme.drawPillSwitch(ctx, cx + half - 34, y + 3, on, hov);
				addClippedClick(cx, y, half, 20, clipTop, clipBot, () -> {
					JsonObject o = new JsonObject();
					o.addProperty("ore", key);
					sendAction("toggle_single_ore", o);
				});
			}
			y += 23;
		}
		return y;
	}

	// ==================== TAB 4: LIVE WEAPON DAMAGE & COMBAT AIM STUDIO ====================
	private int renderWeaponDamageTab(DrawContext ctx, ClientStateSnapshot s, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		// Top Mode Switcher: [ ⚔ All-Weapons ] | [ 🎒 Bag Forge ] | [ 🎯 Aim & FOV ]
		int gap = 4;
		int thirdW = (w - gap * 2) / 3;
		int lastW = w - (thirdW + gap) * 2;
		String[] subLabels = { "⚔ All-Weapons", "🎒 Bag Forge", "🎯 Aim & FOV" };
		int[] subWidths = { thirdW, thirdW, lastW };

		int sx = x;
		for (int i = 0; i < 3; i++) {
			int bw = subWidths[i];
			boolean active = (s.weaponStudioSubMode == i);
			boolean hov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, sx, y, bw, 19);
			CrimsonTheme.drawSubtleButton(ctx, textRenderer, sx, y, bw, 19,
					trimToWidth(subLabels[i], bw - 6), active, hov);
			if (i == 2 && (s.aimbotEnabled || s.aimSilentEnabled)) {
				CrimsonTheme.drawCircle(ctx, sx + bw - 5.0F, y + 5.0F, 1.9F, CrimsonTheme.EMERALD);
			}
			final int targetSub = i;
			addClippedClick(sx, y, bw, 19, clipTop, clipBot, () -> {
				if (s.weaponStudioSubMode != targetSub) {
					s.weaponStudioSubMode = targetSub;
					this.contentScroll = 0;
					this.targetContentScroll = 0;
					configureInputForActiveTab();
				}
			});
			sx += bw + gap;
		}
		y += 23;

		return switch (s.weaponStudioSubMode) {
			case 1 -> renderBagWeaponForgeSubMode(ctx, s, x, y, w, clipTop, clipBot, mx, my);
			case 2 -> renderCombatAimSubMode(ctx, s, x, y, w, clipTop, clipBot, mx, my);
			default -> renderWeaponCatalogSubMode(ctx, s, x, y, w, clipTop, clipBot, mx, my);
		};
	}

	private int renderWeaponCatalogSubMode(DrawContext ctx, ClientStateSnapshot s, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		int activeOverrides = 0;
		for (ClientStateSnapshot.WeaponCatalogItem wc : s.weaponCatalog) {
			if (wc.overridden) activeOverrides++;
		}

		// 1. Master Live Toggle
		y = drawToggleCard(ctx, x, y, w,
				activeOverrides > 0 ? ("Weapon Overrides · " + activeOverrides + " Active") : "Weapon Overrides",
				s.weaponStudioEnabled, clipTop, clipBot, mx, my,
				() -> sendAction("toggle_weapon_studio", new JsonObject()));

		// 2. Global Weapon Multiplier Strip
		boolean multChanged = Math.abs(s.globalWeaponMultiplier - 1.0) > 1e-4;
		CrimsonTheme.drawCard(ctx, x, y, w, 34, false, multChanged ? CrimsonTheme.GOLD : CrimsonTheme.BORDER_SUBTLE);
		ctx.drawTextWithShadow(textRenderer, "Global Multiplier", x + 8, y + 5, CrimsonTheme.TEXT_PRIMARY);
		String multBadge = String.format(Locale.US, "%.2fx", s.globalWeaponMultiplier).replaceAll("0+x$", "x").replaceAll("\\.x$", ".0x");
		int mbW = textRenderer.getWidth(multBadge) + 10;
		CrimsonTheme.drawBadge(ctx, textRenderer, x + w - mbW - 6, y + 4, multBadge,
				CrimsonTheme.withAlpha(multChanged ? CrimsonTheme.GOLD : CrimsonTheme.CRIMSON, 48),
				multChanged ? CrimsonTheme.GOLD : CrimsonTheme.TEXT_SECONDARY,
				multChanged ? CrimsonTheme.GOLD : CrimsonTheme.TEXT_PRIMARY);

		double[] multPresets = { 0.5, 1.0, 1.5, 2.0, 5.0, 10.0 };
		int mpGap = 3;
		int resetBtnW = 52;
		int availMultW = w - 16 - resetBtnW - mpGap;
		int mpW = Math.max(24, (availMultW - mpGap * (multPresets.length - 1)) / multPresets.length);
		int mpX = x + 8;
		for (double mp : multPresets) {
			boolean sel = Math.abs(s.globalWeaponMultiplier - mp) < 1e-3;
			String lbl = (mp == Math.rint(mp)) ? ((int) mp + "x") : (mp + "x");
			boolean mHov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, mpX, y + 17, mpW, 14);
			CrimsonTheme.drawSubtleButton(ctx, textRenderer, mpX, y + 17, mpW, 14, lbl, sel, mHov);
			final double targetMult = mp;
			addClippedClick(mpX, y + 17, mpW, 14, clipTop, clipBot, () -> {
				s.globalWeaponMultiplier = targetMult;
				JsonObject o = new JsonObject();
				o.addProperty("value", targetMult);
				sendAction("set_global_weapon_mult", o);
			});
			mpX += mpW + mpGap;
		}
		drawActionBtn(ctx, x + w - resetBtnW - 6, y + 17, resetBtnW, 14, "Reset All", 0xFF5A1D28, clipTop, clipBot, mx, my, () -> {
			s.globalWeaponMultiplier = 1.0;
			sendAction("reset_all_catalog_weapons", new JsonObject());
		});
		y += 38;

		// 3. Target Live Damage Slider + 1-Click Power Presets
		int sliderVal = Math.max(1, Math.min(500, (int) Math.round(s.pendingCatalogDamage)));
		y = drawSliderCard(ctx, "cat_wpn_dmg", x, y, w, "Target Damage",
				formatWeaponStat(s.pendingCatalogDamage) + " DMG",
				sliderVal, 1, 500, clipTop, clipBot, mx, my,
				v -> s.pendingCatalogDamage = v,
				v -> s.pendingCatalogDamage = v);

		int[] dmgPresets = { 10, 25, 50, 100, 250, 500, 1000, 9999 };
		int dpGap = 3;
		int dpCount = dmgPresets.length + 1; // + "×2"
		int dpW = Math.max(22, (w - dpGap * (dpCount - 1)) / dpCount);
		int dpX = x;
		for (int dp : dmgPresets) {
			boolean sel = Math.abs(s.pendingCatalogDamage - dp) < 1e-3;
			String lbl = dp >= 1000 ? (dp == 1000 ? "1K" : "9999") : Integer.toString(dp);
			boolean dHov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, dpX, y, dpW, 15);
			CrimsonTheme.drawSubtleButton(ctx, textRenderer, dpX, y, dpW, 15, lbl, sel, dHov);
			final double chosen = dp;
			addClippedClick(dpX, y, dpW, 15, clipTop, clipBot, () -> s.pendingCatalogDamage = chosen);
			dpX += dpW + dpGap;
		}
		int lastW = Math.max(22, (x + w) - dpX);
		boolean x2Hov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, dpX, y, lastW, 15);
		CrimsonTheme.drawSubtleButton(ctx, textRenderer, dpX, y, lastW, 15, "×2", false, x2Hov);
		addClippedClick(dpX, y, lastW, 15, clipTop, clipBot, () ->
				s.pendingCatalogDamage = Math.min(1_000_000.0, Math.max(1.0, Math.round(s.pendingCatalogDamage * 2.0 * 100.0) / 100.0)));
		y += 19;

		// 4. Category Filter Pills: All | Swords | Axes & Mace | Ranged | Tools
		String[] catLabels = { "All", "Swords", "Axes & Mace", "Ranged", "Tools" };
		int cGap = 3;
		int cW = (w - cGap * (catLabels.length - 1)) / catLabels.length;
		for (int ci = 0; ci < catLabels.length; ci++) {
			int cx = x + ci * (cW + cGap);
			int btnW = (ci == catLabels.length - 1) ? (x + w - cx) : cW;
			boolean cAct = (s.weaponCategoryFilter == ci);
			boolean cHov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, cx, y, btnW, 16);
			CrimsonTheme.drawSubtleButton(ctx, textRenderer, cx, y, btnW, 16,
					trimToWidth(catLabels[ci], btnW - 6), cAct, cHov);
			final int chosenCat = ci;
			addClippedClick(cx, y, btnW, 16, clipTop, clipBot, () -> {
				s.weaponCategoryFilter = chosenCat;
				this.contentScroll = 0;
				this.targetContentScroll = 0;
			});
		}
		y += 20;

		// 5. Filtered Live All-Weapons Catalog Rows
		String q = this.searchQuery == null ? "" : this.searchQuery.trim().toLowerCase(Locale.ROOT);
		String reqCat = switch (s.weaponCategoryFilter) {
			case 1 -> "sword";
			case 2 -> "axe_mace";
			case 3 -> "ranged";
			case 4 -> "tool";
			default -> "";
		};

		int shown = 0;
		for (ClientStateSnapshot.WeaponCatalogItem item : s.weaponCatalog) {
			if (!reqCat.isEmpty() && !reqCat.equals(item.category)) continue;
			if (!q.isEmpty() && !item.name.toLowerCase(Locale.ROOT).contains(q) && !item.id.toLowerCase(Locale.ROOT).contains(q)) {
				continue;
			}
			shown++;

			int rowH = 26;
			boolean hov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, x, y, w, rowH);
			int accent = item.overridden ? (s.weaponStudioEnabled ? CrimsonTheme.EMERALD : CrimsonTheme.GOLD) : 0;
			CrimsonTheme.drawCard(ctx, x, y, w, rowH, hov, accent);

			// 3D Weapon Icon
			drawModernSlotBox(ctx, x + 4, y + 3, 20, 20, item.overridden, hov, CrimsonTheme.GOLD);
			Identifier ident = Identifier.tryParse(item.id);
			if (ident != null && Registries.ITEM.containsId(ident)) {
				ItemStack preview = new ItemStack(Registries.ITEM.get(ident));
				ctx.drawItem(preview, x + 6, y + 5);
				if (hov && inRect(mx, my, x + 4, y + 3, 20, 20)) {
					this.hoveredTooltipStack = preview;
				}
			}

			// Right-side Controls: [↺] (if overridden) | [-] | [+] | [Set <val>]
			int rightX = x + w - 4;
			String setLabel = "Set " + formatWeaponStat(s.pendingCatalogDamage);
			int setBtnW = Math.max(44, textRenderer.getWidth(setLabel) + 10);
			rightX -= setBtnW;
			drawActionBtn(ctx, rightX, y + 5, setBtnW, 16, setLabel, CrimsonTheme.CRIMSON, clipTop, clipBot, mx, my, () -> {
				JsonObject o = new JsonObject();
				o.addProperty("id", item.id);
				o.addProperty("damage", s.pendingCatalogDamage);
				sendAction("set_catalog_weapon", o);
			});

			rightX -= 18;
			drawActionBtn(ctx, rightX, y + 5, 15, 16, "+", 0xFF245B42, clipTop, clipBot, mx, my, () -> {
				JsonObject o = new JsonObject();
				o.addProperty("id", item.id);
				o.addProperty("damage", Math.min(1_000_000.0, item.activeDamage + 1.0));
				sendAction("set_catalog_weapon", o);
			});

			rightX -= 17;
			drawActionBtn(ctx, rightX, y + 5, 15, 16, "-", 0xFF2D3A4B, clipTop, clipBot, mx, my, () -> {
				JsonObject o = new JsonObject();
				o.addProperty("id", item.id);
				o.addProperty("damage", Math.max(0.0, item.activeDamage - 1.0));
				sendAction("set_catalog_weapon", o);
			});

			if (item.overridden) {
				rightX -= 19;
				drawActionBtn(ctx, rightX, y + 5, 16, 16, "↺", 0xFF5A1D28, clipTop, clipBot, mx, my, () -> {
					JsonObject o = new JsonObject();
					o.addProperty("id", item.id);
					sendAction("reset_catalog_weapon", o);
				});
			}

			int availTextW = Math.max(40, rightX - (x + 29) - 4);
			ctx.drawTextWithShadow(textRenderer, trimToWidth(item.name, availTextW), x + 28, y + 4, CrimsonTheme.TEXT_PRIMARY);

			String statLine = item.overridden
					? (formatWeaponStat(item.vanillaDamage) + " → " + formatWeaponStat(item.activeDamage) + " DMG")
					: ("ranged".equals(item.category) && !item.id.endsWith("trident")
							? (formatWeaponStat(item.vanillaDamage) + " DMG")
							: (formatWeaponStat(item.vanillaDamage) + " DMG · " + formatWeaponStat(item.vanillaSpeed) + " SPD"));
			int subCol = item.overridden
					? (s.weaponStudioEnabled ? CrimsonTheme.EMERALD : CrimsonTheme.GOLD)
					: CrimsonTheme.TEXT_MUTED;
			ctx.drawTextWithShadow(textRenderer, trimToWidth(statLine, availTextW), x + 28, y + 15, subCol);

			y += rowH + 3;
		}

		if (shown == 0) {
			CrimsonTheme.drawCard(ctx, x, y, w, 24, false, 0);
			ctx.drawTextWithShadow(textRenderer, "No matching weapons found.", x + 10, y + 8, CrimsonTheme.TEXT_MUTED);
			y += 28;
		}
		return y;
	}

	private int renderBagWeaponForgeSubMode(DrawContext ctx, ClientStateSnapshot s, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		ClientStateSnapshot.BagWeaponItem selected = null;
		for (ClientStateSnapshot.BagWeaponItem bw : s.bagWeapons) {
			if (bw.slot == s.selectedWeaponSlot) {
				selected = bw;
				break;
			}
		}
		if (selected == null && !s.bagWeapons.isEmpty()) {
			selected = s.bagWeapons.get(0);
			s.selectedWeaponSlot = selected.slot;
		}

		// 1. Selected Bag Weapon Showcase Card
		ItemStack targetStack = selected != null ? getClientStackAtSlot(selected.slot) : ItemStack.EMPTY;
		int showH = 34;
		boolean showHov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, x, y, w, showH);
		int showAccent = selected == null ? CrimsonTheme.BORDER_SUBTLE
				: (selected.customItem ? CrimsonTheme.AMETHYST : (selected.catalogOverridden ? CrimsonTheme.EMERALD : CrimsonTheme.GOLD));
		CrimsonTheme.drawCard(ctx, x, y, w, showH, showHov, showAccent);
		drawModernSlotBox(ctx, x + 6, y + 7, 20, 20, !targetStack.isEmpty(), showHov, CrimsonTheme.GOLD);

		if (selected != null && !targetStack.isEmpty()) {
			ctx.drawItem(targetStack, x + 8, y + 9);
			ctx.drawStackOverlay(this.textRenderer, targetStack, x + 8, y + 9);
			if (showHov && inRect(mx, my, x + 6, y + 7, 20, 20)) {
				this.hoveredTooltipStack = targetStack;
			}

			String badgeTxt = selected.customItem ? "CUSTOM FORGED" : (selected.catalogOverridden ? "CATALOG LIVE" : s.selectedWeaponSlotLabel);
			int badgeCol = selected.customItem ? CrimsonTheme.AMETHYST : (selected.catalogOverridden ? CrimsonTheme.EMERALD : CrimsonTheme.CRIMSON_BRIGHT);
			int bw = textRenderer.getWidth(badgeTxt) + 10;
			CrimsonTheme.drawBadge(ctx, textRenderer, x + w - bw - 6, y + 5, badgeTxt,
					CrimsonTheme.withAlpha(badgeCol, 48), badgeCol, badgeCol);

			ctx.drawTextWithShadow(textRenderer, trimToWidth(selected.name, w - bw - 44), x + 32, y + 6, CrimsonTheme.GOLD);
			String statsSub = formatWeaponStat(selected.vanillaDamage) + " → " + formatWeaponStat(selected.currentDamage)
					+ " DMG  ·  " + formatWeaponStat(selected.currentSpeed) + " SPD";
			ctx.drawTextWithShadow(textRenderer, trimToWidth(statsSub, w - 40), x + 32, y + 19,
					selected.customItem ? CrimsonTheme.AMETHYST : CrimsonTheme.TEXT_SECONDARY);
		} else {
			ctx.drawTextWithShadow(textRenderer, "No item in Hotbar or Bag", x + 32, y + 13, CrimsonTheme.TEXT_MUTED);
		}
		y += showH + 5;

		// 2. Interactive 3D Bag & Hand Weapon Picker Strip
		if (!s.bagWeapons.isEmpty()) {
			CrimsonTheme.drawSectionHeader(ctx, textRenderer, x, y, w, "BAG & HAND · " + s.bagWeapons.size());
			y += 15;

			int cellW = 24;
			int cellH = 24;
			int gap = 3;
			int cols = Math.max(1, (w + gap) / (cellW + gap));
			int col = 0;
			int rowY = y;

			for (ClientStateSnapshot.BagWeaponItem bw : s.bagWeapons) {
				int cx = x + col * (cellW + gap);
				boolean isSel = (bw.slot == s.selectedWeaponSlot);
				boolean hov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, cx, rowY, cellW, cellH);

				drawModernSlotBox(ctx, cx, rowY, cellW, cellH, isSel, hov, CrimsonTheme.GOLD);
				ItemStack slotStack = getClientStackAtSlot(bw.slot);
				if (!slotStack.isEmpty()) {
					ctx.drawItem(slotStack, cx + 4, rowY + 4);
					ctx.drawStackOverlay(this.textRenderer, slotStack, cx + 4, rowY + 4);
					if (hov) {
						this.hoveredTooltipStack = slotStack;
					}
				}
				if (bw.customItem) {
					CrimsonTheme.drawCircle(ctx, cx + cellW - 4.0F, rowY + 4.0F, 1.9F, CrimsonTheme.AMETHYST);
				} else if (bw.catalogOverridden) {
					CrimsonTheme.drawCircle(ctx, cx + cellW - 4.0F, rowY + 4.0F, 1.8F, CrimsonTheme.EMERALD);
				}

				final ClientStateSnapshot.BagWeaponItem clickedItem = bw;
				addClippedClick(cx, rowY, cellW, cellH, clipTop, clipBot, () -> {
					s.selectedWeaponSlot = clickedItem.slot;
					s.pendingBagDamage = clickedItem.currentDamage;
					s.pendingBagSpeed = clickedItem.currentSpeed;
					s.lastLoadedBagWeaponSlot = clickedItem.slot;
					if (this.primaryInput != null && s.activeTab == 4 && s.weaponStudioSubMode == 1) {
						this.primaryInput.setText(formatWeaponStat(s.pendingBagDamage));
					}
					JsonObject o = new JsonObject();
					o.addProperty("slot", clickedItem.slot);
					sendAction("select_weapon_slot", o);
				});

				col++;
				if (col >= cols) {
					col = 0;
					rowY += cellH + gap;
				}
			}
			y = (col == 0 ? rowY : rowY + cellH + gap) + 4;
		}

		// 3. Custom Attack Damage Slider + 1-Click Presets (synced with top Exact Damage input!)
		int dmgSliderVal = Math.max(1, Math.min(500, (int) Math.round(s.pendingBagDamage)));
		y = drawSliderCard(ctx, "bag_wpn_dmg", x, y, w, "Attack Damage",
				formatWeaponStat(s.pendingBagDamage) + " DMG",
				dmgSliderVal, 1, 500, clipTop, clipBot, mx, my,
				v -> {
					s.pendingBagDamage = v;
					if (this.primaryInput != null && !this.primaryInput.isFocused()) {
						this.primaryInput.setText(formatWeaponStat(v));
					}
				},
				v -> {
					s.pendingBagDamage = v;
					if (this.primaryInput != null && !this.primaryInput.isFocused()) {
						this.primaryInput.setText(formatWeaponStat(v));
					}
				});

		int[] bagDmgPresets = { 10, 25, 50, 100, 250, 500, 1000, 9999 };
		int pGap = 3;
		int pW = Math.max(24, (w - pGap * (bagDmgPresets.length - 1)) / bagDmgPresets.length);
		for (int i = 0; i < bagDmgPresets.length; i++) {
			int px = x + i * (pW + pGap);
			int bw = (i == bagDmgPresets.length - 1) ? (x + w - px) : pW;
			int val = bagDmgPresets[i];
			String lbl = val == 1000 ? "1K" : Integer.toString(val);
			boolean pSel = Math.abs(s.pendingBagDamage - val) < 1e-3;
			boolean pHov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, px, y, bw, 15);
			CrimsonTheme.drawSubtleButton(ctx, textRenderer, px, y, bw, 15, lbl, pSel, pHov);
			addClippedClick(px, y, bw, 15, clipTop, clipBot, () -> {
				s.pendingBagDamage = val;
				if (this.primaryInput != null) {
					this.primaryInput.setText(formatWeaponStat(val));
				}
			});
		}
		y += 19;

		// 4. Custom Attack Speed Slider + Presets
		int spdTenths = Math.max(4, Math.min(200, (int) Math.round(s.pendingBagSpeed * 10.0)));
		y = drawSliderCard(ctx, "bag_wpn_spd", x, y, w, "Attack Speed",
				formatWeaponStat(s.pendingBagSpeed) + " SPD",
				spdTenths, 4, 200, clipTop, clipBot, mx, my,
				v -> s.pendingBagSpeed = Math.round(v * 10.0) / 100.0,
				v -> s.pendingBagSpeed = Math.round(v * 10.0) / 100.0);

		double[] spdValues = { 0.8, 1.6, 2.5, 4.0, 10.0, 20.0 };
		String[] spdLabels = { "0.8 Slow", "1.6 Sword", "2.5 Fast", "4.0 NoCD", "10 Hyper", "20 Inst" };
		int sGap = 3;
		int sW = (w - sGap * (spdValues.length - 1)) / spdValues.length;
		for (int i = 0; i < spdValues.length; i++) {
			int sx = x + i * (sW + sGap);
			int bw = (i == spdValues.length - 1) ? (x + w - sx) : sW;
			double sv = spdValues[i];
			boolean sSel = Math.abs(s.pendingBagSpeed - sv) < 1e-2;
			boolean sHov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, sx, y, bw, 15);
			CrimsonTheme.drawSubtleButton(ctx, textRenderer, sx, y, bw, 15,
					trimToWidth(spdLabels[i], bw - 4), sSel, sHov);
			addClippedClick(sx, y, bw, 15, clipTop, clipBot, () -> s.pendingBagSpeed = sv);
		}
		y += 20;

		// 5. Primary Forge & Reset Actions
		final ClientStateSnapshot.BagWeaponItem activeTarget = selected;
		int applyW = (w - 6) * 2 / 3;
		int resetW = w - applyW - 6;
		drawActionBtn(ctx, x, y, applyW, 21, "⚔ Apply Stats", CrimsonTheme.CRIMSON, clipTop, clipBot, mx, my, () -> {
			if (activeTarget == null) return;
			JsonObject o = new JsonObject();
			o.addProperty("slot", activeTarget.slot);
			o.addProperty("damage", s.pendingBagDamage);
			o.addProperty("speed", s.pendingBagSpeed);
			sendAction("apply_bag_weapon", o);
		});
		drawActionBtn(ctx, x + applyW + 6, y, resetW, 21, "↺ Reset", 0xFF5A1D28, clipTop, clipBot, mx, my, () -> {
			if (activeTarget == null) return;
			JsonObject o = new JsonObject();
			o.addProperty("slot", activeTarget.slot);
			sendAction("reset_bag_weapon", o);
		});
		y += 25;

		if (activeTarget != null && !activeTarget.itemId.isEmpty()) {
			String globalLbl = trimToWidth("🌐 Apply " + formatWeaponStat(s.pendingBagDamage) + " DMG to All " + activeTarget.name, w - 12);
			drawActionBtn(ctx, x, y, w, 18, globalLbl, 0xFF2D5B88, clipTop, clipBot, mx, my, () -> {
				JsonObject o = new JsonObject();
				o.addProperty("id", activeTarget.itemId);
				o.addProperty("damage", s.pendingBagDamage);
				o.addProperty("speed", s.pendingBagSpeed);
				sendAction("set_catalog_weapon", o);
			});
			y += 22;
		}

		return y;
	}

	private int renderCombatAimSubMode(DrawContext ctx, ClientStateSnapshot s, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		CrimsonTheme.drawSectionHeader(ctx, textRenderer, x, y, w, "AIM ASSIST");
		y += 16;

		y = drawToggleCard(ctx, x, y, w, "Aimbot",
				s.aimbotEnabled, clipTop, clipBot, mx, my, () -> sendAction("toggle_aimbot", new JsonObject()));
		y = drawToggleCard(ctx, x, y, w, "Silent Aim",
				s.aimSilentEnabled, clipTop, clipBot, mx, my, () -> sendAction("toggle_aim_silent", new JsonObject()));
		y = drawToggleCard(ctx, x, y, w, "Show FOV Circle",
				s.aimShowFovCircle, clipTop, clipBot, mx, my, () -> sendAction("toggle_aim_fov_circle", new JsonObject()));
		y = drawToggleCard(ctx, x, y, w, "Visible Targets Only",
				s.aimVisibleOnly, clipTop, clipBot, mx, my, () -> sendAction("toggle_aim_visible", new JsonObject()));
		y = drawToggleCard(ctx, x, y, w, "Weapons & Tools Only",
				s.aimWeaponOnly, clipTop, clipBot, mx, my, () -> sendAction("toggle_aim_weapon_only", new JsonObject()));
		y = drawToggleCard(ctx, x, y, w, "Auto Critical",
				s.autoCritEnabled, clipTop, clipBot, mx, my, () -> sendAction("toggle_auto_crit", new JsonObject()));

		y += 3;
		CrimsonTheme.drawSectionHeader(ctx, textRenderer, x, y, w, "TUNING");
		y += 16;

		y = drawSliderCard(ctx, "aim_fov_deg", x, y, w, "FOV Radius",
				s.aimFovDegrees + "°", s.aimFovDegrees, 5, 90, clipTop, clipBot, mx, my,
				v -> s.aimFovDegrees = v,
				v -> {
					s.aimFovDegrees = v;
					sendIntAction("set_aim_fov", v);
				});

		y = drawSliderCard(ctx, "aim_reach_blk", x, y, w, "Melee Reach",
				s.aimMaxReach + "m", s.aimMaxReach, 3, 16, clipTop, clipBot, mx, my,
				v -> s.aimMaxReach = v,
				v -> {
					s.aimMaxReach = v;
					sendIntAction("set_aim_reach", v);
				});

		String spdBadge = s.aimSmoothSpeed >= 98 ? "Instant" : (s.aimSmoothSpeed + "%");
		y = drawSliderCard(ctx, "aim_smooth_spd", x, y, w, "Lock Speed",
				spdBadge, s.aimSmoothSpeed, 5, 100, clipTop, clipBot, mx, my,
				v -> s.aimSmoothSpeed = v,
				v -> {
					s.aimSmoothSpeed = v;
					sendIntAction("set_aim_speed", v);
				});

		y += 3;
		CrimsonTheme.drawSectionHeader(ctx, textRenderer, x, y, w, "TARGET PROTECTION");
		y += 16;

		y = drawToggleCard(ctx, x, y, w, "Ignore Tamed Pets",
				s.aimProtectPets, clipTop, clipBot, mx, my, () -> sendAimProtectToggle("pets"));
		y = drawToggleCard(ctx, x, y, w, "Ignore Villagers & Golems",
				s.aimProtectVillagers, clipTop, clipBot, mx, my, () -> sendAimProtectToggle("villagers"));
		y = drawToggleCard(ctx, x, y, w, "Ignore Passive Animals",
				s.aimProtectPassive, clipTop, clipBot, mx, my, () -> sendAimProtectToggle("passive"));
		y = drawToggleCard(ctx, x, y, w, "Ignore Neutral Mobs",
				s.aimProtectNeutral, clipTop, clipBot, mx, my, () -> sendAimProtectToggle("neutral"));
		y = drawToggleCard(ctx, x, y, w, "Ignore Named Mobs",
				s.aimProtectNamed, clipTop, clipBot, mx, my, () -> sendAimProtectToggle("named"));
		y = drawToggleCard(ctx, x, y, w, "Ignore Players",
				s.aimProtectPlayers, clipTop, clipBot, mx, my, () -> sendAimProtectToggle("players"));

		y += 4;
		int customExclCount = s.aimExcludedMobs == null ? 0 : s.aimExcludedMobs.size();
		CrimsonTheme.drawSectionHeader(ctx, textRenderer, x, y, w,
				customExclCount > 0 ? ("MOB FILTER · " + customExclCount + " Protected") : "MOB FILTER");
		y += 16;

		// Filter bar: [All] | [Protected] | [Friendly/Neutral] | [Hostile] + [Clear]
		String[] grpLabels = { "All", "Protected", "Neutral", "Hostile" };
		int clearW = 46;
		int gGap = 3;
		int availW = w - clearW - gGap;
		int gW = (availW - gGap * (grpLabels.length - 1)) / grpLabels.length;
		int gx = x;
		for (int gi = 0; gi < grpLabels.length; gi++) {
			int bw = (gi == grpLabels.length - 1) ? (x + availW - gx) : gW;
			boolean act = (s.aimMobGroupFilter == gi);
			boolean hov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, gx, y, bw, 15);
			CrimsonTheme.drawSubtleButton(ctx, textRenderer, gx, y, bw, 15,
					trimToWidth(grpLabels[gi], bw - 4), act, hov);
			final int chosen = gi;
			addClippedClick(gx, y, bw, 15, clipTop, clipBot, () -> s.aimMobGroupFilter = chosen);
			gx += bw + gGap;
		}
		drawActionBtn(ctx, x + w - clearW, y, clearW, 15, "Clear", 0xFF5A1D28, clipTop, clipBot, mx, my,
				() -> sendAction("clear_aim_mob_excludes", new JsonObject()));
		y += 19;

		String q = this.searchQuery == null ? "" : this.searchQuery.trim().toLowerCase(Locale.ROOT);
		int shown = 0;
		for (ClientStateSnapshot.AimMobItem mob : s.aimMobCatalog) {
			if (s.aimMobGroupFilter == 1 && !mob.excluded) continue;
			if (s.aimMobGroupFilter == 2 && !"friendly".equals(mob.group) && !"neutral".equals(mob.group) && !"passive".equals(mob.group)) {
				continue;
			}
			if (s.aimMobGroupFilter == 3 && !"hostile".equals(mob.group)) continue;
			if (!q.isEmpty() && !mob.name.toLowerCase(Locale.ROOT).contains(q) && !mob.id.toLowerCase(Locale.ROOT).contains(q)) {
				continue;
			}
			shown++;

			int rowH = 22;
			boolean hov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, x, y, w, rowH);
			int accent = mob.excluded ? CrimsonTheme.EMERALD : 0;
			CrimsonTheme.drawCard(ctx, x, y, w, rowH, hov, accent);

			String btnLbl = mob.excluded ? "Allow" : "Protect";
			int btnCol = mob.excluded ? 0xFF2D5B88 : 0xFF245B42;
			int btnW = Math.max(46, textRenderer.getWidth(btnLbl) + 10);
			drawActionBtn(ctx, x + w - btnW - 4, y + 3, btnW, 16, btnLbl, btnCol, clipTop, clipBot, mx, my, () -> {
				JsonObject o = new JsonObject();
				o.addProperty("id", mob.id);
				sendAction("toggle_aim_mob_exclude", o);
			});

			String statusTag = mob.excluded ? "PROTECTED" : mob.group.toUpperCase(Locale.ROOT);
			int tagCol = mob.excluded ? CrimsonTheme.EMERALD
					: ("hostile".equals(mob.group) ? CrimsonTheme.CRIMSON_BRIGHT
							: ("neutral".equals(mob.group) ? CrimsonTheme.GOLD : CrimsonTheme.TEXT_SECONDARY));
			int tagW = textRenderer.getWidth(statusTag) + 8;
			int tagX = x + w - btnW - tagW - 9;
			CrimsonTheme.drawBadge(ctx, textRenderer, tagX, y + 5, statusTag,
					CrimsonTheme.withAlpha(tagCol, 40), tagCol, tagCol);

			int nameMaxW = Math.max(40, tagX - (x + 8) - 4);
			ctx.drawTextWithShadow(textRenderer, trimToWidth(mob.name, nameMaxW), x + 8, y + 7,
					mob.excluded ? CrimsonTheme.EMERALD : CrimsonTheme.TEXT_PRIMARY);

			y += rowH + 3;
		}

		if (shown == 0) {
			CrimsonTheme.drawCard(ctx, x, y, w, 22, false, 0);
			ctx.drawTextWithShadow(textRenderer, "No matching mobs in filter.", x + 8, y + 7, CrimsonTheme.TEXT_MUTED);
			y += 25;
		}
		return y;
	}

	private static void sendAimProtectToggle(String key) {
		JsonObject o = new JsonObject();
		o.addProperty("key", key);
		sendAction("toggle_aim_protect", o);
	}

	private static String formatWeaponStat(double val) {
		if (Math.abs(val - Math.rint(val)) < 1e-4) {
			return Long.toString(Math.round(val));
		}
		return String.format(Locale.US, "%.2f", val).replaceAll("0+$", "").replaceAll("\\.$", "");
	}

	// ==================== TAB 5: ENCHANTMENTS (NATIVE LV. 25) ====================
	private int renderEnchantTab(DrawContext ctx, ClientStateSnapshot s, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		y = drawTargetEnchantShowcase(ctx, s, x, y, w, clipTop, clipBot, mx, my);

		// Interactive 3D Equipment & Bag Slot Picker (no need to hold items in mainhand!)
		if (!s.gearSlots.isEmpty()) {
			CrimsonTheme.drawSectionHeader(ctx, textRenderer, x, y, w, "GEAR · " + s.gearSlots.size());
			y += 15;

			int cellW = 24;
			int cellH = 24;
			int gap = 3;
			int cols = Math.max(1, (w + gap) / (cellW + gap));
			int col = 0;
			int rowY = y;

			for (ClientStateSnapshot.GearSlotItem gi : s.gearSlots) {
				int cx = x + col * (cellW + gap);
				boolean selected = (gi.slot == s.selectedEnchantSlot);
				boolean hov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, cx, rowY, cellW, cellH);

				drawModernSlotBox(ctx, cx, rowY, cellW, cellH, selected, hov, CrimsonTheme.GOLD);

				ItemStack slotStack = getClientStackAtSlot(gi.slot);
				if (!slotStack.isEmpty()) {
					ctx.drawItem(slotStack, cx + 4, rowY + 4);
					ctx.drawStackOverlay(this.textRenderer, slotStack, cx + 4, rowY + 4);
					if (hov) {
						this.hoveredTooltipStack = slotStack;
					}
				}
				if (gi.enchantCount > 0) {
					CrimsonTheme.drawCircle(ctx, cx + cellW - 4.0F, rowY + 4.0F, 1.8F, CrimsonTheme.EMERALD);
				}

				final int targetSlot = gi.slot;
				addClippedClick(cx, rowY, cellW, cellH, clipTop, clipBot, () -> {
					s.selectedEnchantSlot = targetSlot;
					JsonObject o = new JsonObject();
					o.addProperty("slot", targetSlot);
					sendAction("select_enchant_slot", o);
				});

				col++;
				if (col >= cols) {
					col = 0;
					rowY += cellH + gap;
				}
			}
			y = (col == 0 ? rowY : rowY + cellH + gap) + 3;
		}

		// Row 1: Selected Item Auto Max (Vanilla vs Over-Enchant Lv. 25) + Clear
		int third = (w - 8) / 3;
		drawActionBtn(ctx, x, y, third, 19, "Max Vanilla", 0xFF2D5B88, clipTop, clipBot, mx, my, () -> {
			JsonObject o = new JsonObject();
			o.addProperty("over25", false);
			o.addProperty("slot", s.selectedEnchantSlot);
			sendAction("enchant_automax", o);
		});
		drawActionBtn(ctx, x + third + 4, y, third, 19, "Max Lv. 25", CrimsonTheme.CRIMSON, clipTop, clipBot, mx, my, () -> {
			JsonObject o = new JsonObject();
			o.addProperty("over25", true);
			o.addProperty("slot", s.selectedEnchantSlot);
			sendAction("enchant_automax", o);
		});
		drawActionBtn(ctx, x + (third + 4) * 2, y, w - (third + 4) * 2, 19, "Clear", 0xFF47202B, clipTop, clipBot, mx, my, () -> {
			JsonObject o = new JsonObject();
			o.addProperty("slot", s.selectedEnchantSlot);
			sendAction("enchant_clear", o);
		});
		y += 22;

		// Row 2: 1-Click Batch Auto-Max ALL Gear (Armor + Offhand + Hotbar + Bag!)
		int half = (w - 6) / 2;
		drawActionBtn(ctx, x, y, half, 18, "✦ Max All Vanilla", 0xFF245B42, clipTop, clipBot, mx, my, () -> {
			JsonObject o = new JsonObject();
			o.addProperty("over25", false);
			sendAction("enchant_automax_all", o);
		});
		drawActionBtn(ctx, x + half + 6, y, w - half - 6, 18, "✦ Max All Lv. 25", 0xFF7B2CBF, clipTop, clipBot, mx, my, () -> {
			JsonObject o = new JsonObject();
			o.addProperty("over25", true);
			sendAction("enchant_automax_all", o);
		});
		y += 22;

		y = drawToggleCard(ctx, x, y, w, "God Stack",
				s.bypassEnchantConflicts, clipTop, clipBot, mx, my, () -> sendAction("toggle_bypass_conflicts", new JsonObject()));

		y = drawSliderCard(ctx, "ench_lv", x, y, w, "Enchant Level",
				"Lv. " + s.customEnchantLevel,
				s.customEnchantLevel, 1, 25, clipTop, clipBot, mx, my,
				v -> s.customEnchantLevel = v,
				v -> s.customEnchantLevel = v);

		String q = this.searchQuery == null ? "" : this.searchQuery.trim().toLowerCase(Locale.ROOT);
		CrimsonTheme.drawSectionHeader(ctx, textRenderer, x, y, w, "ENCHANTMENTS · " + s.enchantCatalog.size());
		y += 16;

		for (ClientStateSnapshot.EnchantItem item : s.enchantCatalog) {
			if (!q.isEmpty() && !item.name.toLowerCase(Locale.ROOT).contains(q) && !item.id.toLowerCase(Locale.ROOT).contains(q)) {
				continue;
			}
			boolean hov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, x, y, w, 22);
			int accent = item.currentLevel > item.maxLevel ? CrimsonTheme.AMETHYST : (item.currentLevel > 0 ? CrimsonTheme.EMERALD : (item.fitsHeld ? CrimsonTheme.CRIMSON : 0));
			CrimsonTheme.drawCard(ctx, x, y, w, 22, hov, accent);

			int nameColor = item.curse ? 0xFFFF6666 : (item.fitsHeld ? CrimsonTheme.TEXT_PRIMARY : CrimsonTheme.TEXT_SECONDARY);
			ctx.drawTextWithShadow(textRenderer, trimToWidth(item.name, w - 120), x + 7, y + 4, nameColor);
			String sub = "Max " + EnchantFeature.toRoman(item.maxLevel);
			ctx.drawTextWithShadow(textRenderer, sub, x + 7, y + 13, CrimsonTheme.TEXT_MUTED);

			int rightX = x + w - 4;
			if (item.currentLevel > 0) {
				rightX -= 18;
				drawActionBtn(ctx, rightX, y + 3, 16, 16, "✕", 0xFF5A1D28, clipTop, clipBot, mx, my, () -> {
					JsonObject o = new JsonObject();
					o.addProperty("id", item.id);
					o.addProperty("slot", s.selectedEnchantSlot);
					sendAction("enchant_remove", o);
				});
				rightX -= 4;
			}

			int targetLv = item.maxLevel <= 1 ? 1 : s.customEnchantLevel;
			String applyLabel = "+ " + EnchantFeature.toRoman(targetLv);
			int btnW = Math.max(40, textRenderer.getWidth(applyLabel) + 10);
			rightX -= btnW;
			drawActionBtn(ctx, rightX, y + 3, btnW, 16, applyLabel,
					targetLv > item.maxLevel ? 0xFF7B2CBF : CrimsonTheme.CRIMSON, clipTop, clipBot, mx, my, () -> {
						JsonObject o = new JsonObject();
						o.addProperty("id", item.id);
						o.addProperty("level", targetLv);
						o.addProperty("slot", s.selectedEnchantSlot);
						sendAction("enchant_apply", o);
					});

			if (item.currentLevel > 0) {
				String curTag = item.currentRoman;
				int tagW = textRenderer.getWidth(curTag) + 8;
				CrimsonTheme.drawBadge(ctx, textRenderer, rightX - tagW - 4, y + 5, curTag,
						0x33D86BFF, CrimsonTheme.AMETHYST, CrimsonTheme.AMETHYST);
			}

			y += 25;
		}
		return y;
	}

	// ==================== TAB 5: ENCHANTED BOOKS ====================
	private int renderBooksTab(DrawContext ctx, ClientStateSnapshot s, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		y = drawSliderCard(ctx, "book_lv", x, y, w, "Book Level",
				"Lv. " + s.customBookLevel,
				s.customBookLevel, 1, 25, clipTop, clipBot, mx, my,
				v -> s.customBookLevel = v,
				v -> s.customBookLevel = v);

		CrimsonTheme.drawSectionHeader(ctx, textRenderer, x, y, w, "ENCHANTED BOOKS");
		y += 16;
		String q = this.searchQuery == null ? "" : this.searchQuery.trim().toLowerCase(Locale.ROOT);

		for (ClientStateSnapshot.EnchantItem item : s.enchantCatalog) {
			if (!q.isEmpty() && !item.name.toLowerCase(Locale.ROOT).contains(q) && !item.id.toLowerCase(Locale.ROOT).contains(q)) {
				continue;
			}
			boolean hov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, x, y, w, 20);
			CrimsonTheme.drawCard(ctx, x, y, w, 20, hov, CrimsonTheme.GOLD);
			ctx.drawTextWithShadow(textRenderer, trimToWidth(item.name, w - 116), x + 7, y + 6, CrimsonTheme.TEXT_PRIMARY);

			int customLv = item.maxLevel <= 1 ? 1 : s.customBookLevel;
			String giveCustom = "Lv. " + EnchantFeature.toRoman(customLv);
			int bw = Math.max(46, textRenderer.getWidth(giveCustom) + 10);
			drawActionBtn(ctx, x + w - bw - 4, y + 2, bw, 16, giveCustom, CrimsonTheme.CRIMSON, clipTop, clipBot, mx, my, () -> {
				JsonObject o = new JsonObject();
				o.addProperty("id", item.id);
				o.addProperty("level", customLv);
				sendAction("give_book", o);
			});

			if (item.maxLevel > 1) {
				String vanLabel = "Max " + EnchantFeature.toRoman(item.maxLevel);
				int vw = textRenderer.getWidth(vanLabel) + 10;
				drawActionBtn(ctx, x + w - bw - vw - 8, y + 2, vw, 16, vanLabel, 0xFF2D5B88, clipTop, clipBot, mx, my, () -> {
					JsonObject o = new JsonObject();
					o.addProperty("id", item.id);
					o.addProperty("level", item.maxLevel);
					sendAction("give_book", o);
				});
			}
			y += 23;
		}
		return y;
	}

	// ==================== TAB 6: REPAIR WORKSHOP ====================
	private int renderRepairTab(DrawContext ctx, ClientStateSnapshot s, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		y = drawHeldItemShowcase(ctx, s, x, y, w, clipTop, clipBot, mx, my);

		CrimsonTheme.drawSectionHeader(ctx, textRenderer, x, y, w,
				s.damagedCount > 0 ? ("REPAIR · " + s.damagedCount + " Damaged") : "REPAIR");
		y += 18;

		int half = (w - 6) / 2;
		drawActionBtn(ctx, x, y, half, 22, "Held Item", CrimsonTheme.CRIMSON, clipTop, clipBot, mx, my, () -> sendRepair("held"));
		drawActionBtn(ctx, x + half + 6, y, half, 22, "Armor", 0xFF2D5B88, clipTop, clipBot, mx, my, () -> sendRepair("armor"));
		y += 26;
		drawActionBtn(ctx, x, y, half, 22, "Hotbar", 0xFF2E6B4E, clipTop, clipBot, mx, my, () -> sendRepair("hotbar"));
		drawActionBtn(ctx, x + half + 6, y, half, 22, "All Inventory", 0xFF8C4A19, clipTop, clipBot, mx, my, () -> sendRepair("all"));
		return y + 26;
	}

	// ==================== TAB 7: ITEM UPGRADER (ARCANE ALTAR GACHA) ====================
	private int renderUpgraderTab(DrawContext ctx, ClientStateSnapshot s, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		var clientPlayer = MinecraftClient.getInstance().player;
		List<ItemUpgraderFeature.BagOfferSlot> bagOffers = clientPlayer == null
				? List.of()
				: ItemUpgraderFeature.collectPlayerOffers(clientPlayer.getInventory());

		// Auto-resolve selected bag offer (prefer exact slot, then matching item ID if previous stack was consumed)
		ItemUpgraderFeature.BagOfferSlot activeOffer = resolveActiveOffer(bagOffers, s);

		Identifier targetIdent = Identifier.tryParse(s.upgraderTargetId);
		Item targetItem = (targetIdent != null && Registries.ITEM.containsId(targetIdent))
				? Registries.ITEM.get(targetIdent)
				: Items.NETHERITE_INGOT;
		if (!ItemUpgraderFeature.isAllowedTarget(targetItem)) {
			targetItem = Items.NETHERITE_INGOT;
			s.upgraderTargetId = "minecraft:netherite_ingot";
		}
		ItemStack targetPreview = new ItemStack(targetItem, 1);

		int maxOwned = activeOffer == null ? 0 : activeOffer.totalCount();
		if (maxOwned > 0) {
			s.upgraderAmount = Math.max(1, Math.min(maxOwned, s.upgraderAmount));
		} else {
			s.upgraderAmount = 1;
		}

		ItemStack offerSample = activeOffer == null ? ItemStack.EMPTY : activeOffer.sample();
		double baseChance = activeOffer == null ? 0.0 : ItemUpgraderFeature.calculateWinChance(offerSample, s.upgraderAmount, targetItem);
		double pityBonus = ItemUpgraderFeature.calculatePityBonusChance(s.upgraderPity);
		double liveChance = activeOffer == null ? 0.0 : ItemUpgraderFeature.calculateEffectiveWinChance(offerSample, s.upgraderAmount, targetItem, s.upgraderPity);
		double estPityGain = activeOffer == null ? 0.0 : ItemUpgraderFeature.calculateFailPityGain(offerSample, s.upgraderAmount, targetItem);
		boolean fullPityReady = s.upgraderPity >= ItemUpgraderFeature.MAX_PITY;
		boolean softPityActive = !fullPityReady && s.upgraderPity >= ItemUpgraderFeature.SOFT_PITY_THRESHOLD;
		int failXp = activeOffer == null ? 0 : ItemUpgraderFeature.calculateFailXp(offerSample, s.upgraderAmount);
		boolean hasEnchantsToInherit = activeOffer != null && activeOffer.enchantCount() > 0
				&& (targetPreview.isDamageable() || targetPreview.isEnchantable() || targetPreview.isOf(Items.ENCHANTED_BOOK));

		long now = System.currentTimeMillis();
		boolean spinning = now < s.upgraderSpinEndMs;
		processRitualRevealIfReady(s, now);

		// 1. Top Arcane Altar Pedestal Preview Card
		boolean hasLastRecap = s.upgraderHasResult && s.upgraderResultRevealed;
		int cardH = hasLastRecap ? 56 : 40;
		int accentColor = fullPityReady ? CrimsonTheme.GOLD
				: (spinning ? CrimsonTheme.AMETHYST
						: (s.upgraderHasResult ? (s.upgraderWon ? CrimsonTheme.EMERALD : CrimsonTheme.CRIMSON_BRIGHT) : CrimsonTheme.AMETHYST));
		CrimsonTheme.drawCard(ctx, x, y, w, cardH, false, accentColor);

		// Left Pedestal: Sacrifice Item
		int leftBoxX = x + 8;
		int boxY = y + 6;
		drawModernSlotBox(ctx, leftBoxX, boxY, 28, 28, activeOffer != null, false, CrimsonTheme.GOLD);
		if (!offerSample.isEmpty()) {
			ItemStack displayIn = offerSample.copyWithCount(Math.min(99, s.upgraderAmount));
			ctx.drawItem(displayIn, leftBoxX + 6, boxY + 6);
			ctx.drawStackOverlay(textRenderer, displayIn, leftBoxX + 6, boxY + 6);
			if (inClip(mx, my, clipTop, clipBot) && inRect(mx, my, leftBoxX, boxY, 28, 28)) {
				this.hoveredTooltipStack = offerSample;
			}
		}

		// Right Pedestal: Target Reward Item
		int rightBoxX = x + w - 36;
		drawModernSlotBox(ctx, rightBoxX, boxY, 28, 28, true, false, fullPityReady ? CrimsonTheme.GOLD : CrimsonTheme.EMERALD);
		ctx.drawItem(targetPreview, rightBoxX + 6, boxY + 6);
		if (inClip(mx, my, clipTop, clipBot) && inRect(mx, my, rightBoxX, boxY, 28, 28)) {
			this.hoveredTooltipStack = targetPreview;
		}

		// Center Altar Conduit & Chance Readout
		int midX = leftBoxX + 34;
		int midW = rightBoxX - midX - 6;
		int chanceColor = fullPityReady ? CrimsonTheme.GOLD
				: (liveChance >= 70.0 ? CrimsonTheme.EMERALD : (liveChance >= 30.0 ? CrimsonTheme.GOLD : CrimsonTheme.CRIMSON_BRIGHT));
		String inLabel = activeOffer == null ? "Empty Bag" : (s.upgraderAmount + "x " + offerSample.getName().getString());
		String matchupLine = inLabel + "  ➔  " + targetPreview.getName().getString();
		ctx.drawTextWithShadow(textRenderer, trimToWidth(matchupLine, midW), midX, y + 6, CrimsonTheme.TEXT_PRIMARY);

		int pulseAlpha = 155 + (int) (100 * (0.5 + 0.5 * Math.sin(now * 0.006)));
		drawRuneDiamond(ctx, midX + 3, y + 20, 3,
				withAlpha(fullPityReady ? CrimsonTheme.GOLD : CrimsonTheme.AMETHYST, pulseAlpha), CrimsonTheme.GOLD);
		String chanceHeadline = fullPityReady ? "☀ Win Rate: 100%" : ("Win Rate: " + liveChance + "%");
		ctx.drawTextWithShadow(textRenderer, trimToWidth(chanceHeadline, midW - 10), midX + 10, y + 16, chanceColor);

		String bonusLine = hasEnchantsToInherit
				? "✦ Keeps Enchantments"
				: ("Fail: +" + failXp + " XP · +" + estPityGain + "% Pity");
		ctx.drawTextWithShadow(textRenderer, trimToWidth(bonusLine, midW), midX, y + 26,
				hasEnchantsToInherit ? CrimsonTheme.EMERALD : CrimsonTheme.TEXT_SECONDARY);

		if (hasLastRecap) {
			int pillX = x + 8;
			int pillY = y + 38;
			int pillW = w - 16;
			CrimsonTheme.drawRoundedRect(ctx, pillX, pillY, pillW, 14, 4.0F, CrimsonTheme.BG_INPUT);
			CrimsonTheme.drawRoundedOutline(ctx, pillX, pillY, pillW, 14, 4.0F, 0.5F, CrimsonTheme.BORDER_SUBTLE);
			String footerTxt = s.upgraderWon
					? ("✦ Forged " + s.upgraderTargetName)
					: ("✖ Failed · +" + s.upgraderXpRefund + " XP · +" + s.upgraderPityGain + "% Pity");
			int footerColor = s.upgraderWon
					? (s.upgraderPityTriggered ? CrimsonTheme.GOLD : CrimsonTheme.EMERALD)
					: CrimsonTheme.CRIMSON_BRIGHT;
			ctx.drawTextWithShadow(textRenderer, trimToWidth(footerTxt, pillW - 10), pillX + 5, pillY + 3, footerColor);
		}
		y += cardH + 5;

		// 1b. Arcane Pity Meter Card
		int pityCardH = 30;
		int pityAccent = fullPityReady ? CrimsonTheme.GOLD : (softPityActive ? 0xFFFF8C38 : CrimsonTheme.AMETHYST);
		CrimsonTheme.drawCard(ctx, x, y, w, pityCardH, fullPityReady, pityAccent);

		String pityLeftLabel = fullPityReady
				? "☀ PITY READY · 100%"
				: (softPityActive ? ("🔥 SOFT PITY · " + s.upgraderPity + "%") : ("✦ PITY · " + s.upgraderPity + "%"));
		ctx.drawTextWithShadow(textRenderer, pityLeftLabel, x + 8, y + 5,
				fullPityReady ? CrimsonTheme.GOLD : CrimsonTheme.TEXT_PRIMARY);

		String pityRightTag;
		int pityRightCol;
		if (fullPityReady) {
			pityRightTag = "Guaranteed";
			pityRightCol = CrimsonTheme.GOLD;
		} else if (pityBonus > 0.0) {
			pityRightTag = "+" + pityBonus + "% Rate";
			pityRightCol = softPityActive ? 0xFFFFB84D : CrimsonTheme.AMETHYST;
		} else {
			pityRightTag = "";
			pityRightCol = CrimsonTheme.TEXT_MUTED;
		}
		int prw = textRenderer.getWidth(pityRightTag);
		if (!pityRightTag.isEmpty() && x + w - prw - 8 > x + textRenderer.getWidth(pityLeftLabel) + 14) {
			ctx.drawTextWithShadow(textRenderer, pityRightTag, x + w - prw - 8, y + 5, pityRightCol);
		}

		drawArcanePityBar(ctx, x + 8, y + 17, w - 16, 8, s.upgraderPity, now);
		y += pityCardH + 5;

		// 2. Quantity Slider (when stackable count > 1)
		if (maxOwned > 1) {
			y = drawSliderCard(ctx, "upg_qty", x, y, w,
					"Quantity",
					s.upgraderAmount + " / " + maxOwned,
					s.upgraderAmount, 1, maxOwned, clipTop, clipBot, mx, my,
					v -> s.upgraderAmount = v,
					v -> s.upgraderAmount = v);
		}

		// 3. Smart 95% Fill + Roll Action Row
		int smartW = 78;
		int rollW = w - smartW - 6;
		final Item finalTargetItem = targetItem;
		final int finalMaxOwned = maxOwned;
		drawActionBtn(ctx, x, y, smartW, 21, "Max 95%", 0xFF2D4F6E, clipTop, clipBot, mx, my, () -> {
			if (!offerSample.isEmpty() && finalMaxOwned > 0) {
				s.upgraderAmount = ItemUpgraderFeature.calculateSmartAmountForMaxChance(offerSample, finalMaxOwned, finalTargetItem);
			}
		});

		String rollBtnLabel;
		int rollBtnColor;
		if (spinning) {
			rollBtnLabel = "✦ Rolling...";
			rollBtnColor = 0xFF3E1F47;
		} else if (fullPityReady) {
			rollBtnLabel = "☀ ROLL 100% PITY";
			rollBtnColor = 0xFFB87414;
		} else if (softPityActive) {
			rollBtnLabel = "🔥 ROLL · " + liveChance + "%";
			rollBtnColor = 0xFFA3264E;
		} else {
			rollBtnLabel = "✦ ROLL · " + liveChance + "%";
			rollBtnColor = 0xFF8C1D58;
		}
		final ItemUpgraderFeature.BagOfferSlot chosenOffer = activeOffer;
		drawActionBtn(ctx, x + smartW + 6, y, rollW, 21, rollBtnLabel, rollBtnColor, clipTop, clipBot, mx, my, () -> {
			triggerRitualRoll(s, chosenOffer, finalTargetItem);
		});
		y += 26;

		// 4. Bag Sacrifice Item Picker (3D Grid)
		CrimsonTheme.drawSectionHeader(ctx, textRenderer, x, y, w, "OFFERING · " + bagOffers.size());
		y += 15;
		int cell = 22;
		int gap = 3;
		int cols = Math.max(1, (w + gap) / (cell + gap));

		if (bagOffers.isEmpty()) {
			ctx.drawTextWithShadow(textRenderer, "Inventory empty.", x + 4, y + 4, CrimsonTheme.TEXT_MUTED);
			y += 18;
		} else {
			int col = 0;
			for (ItemUpgraderFeature.BagOfferSlot bo : bagOffers) {
				int gx = x + col * (cell + gap);
				int gy = y;
				boolean sel = (activeOffer != null && bo.slot() == activeOffer.slot());
				boolean hov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, gx, gy, cell, cell);

				drawModernSlotBox(ctx, gx, gy, cell, cell, sel, hov, CrimsonTheme.GOLD);

				ItemStack iconStack = bo.sample().copyWithCount(Math.min(99, bo.totalCount()));
				ctx.drawItem(iconStack, gx + 3, gy + 3);
				if (bo.totalCount() > 1) {
					String cntStr = bo.totalCount() > 99 ? "99+" : String.valueOf(bo.totalCount());
					ctx.drawTextWithShadow(textRenderer, cntStr, gx + cell - textRenderer.getWidth(cntStr) - 1, gy + cell - 9, 0xFFFFFFFF);
				}
				if (bo.enchantCount() > 0) {
					CrimsonTheme.drawCircle(ctx, gx + cell - 3.5F, gy + 3.5F, 1.7F, CrimsonTheme.EMERALD);
				}
				if (hov) {
					this.hoveredTooltipStack = bo.sample();
				}
				addClippedClick(gx, gy, cell, cell, clipTop, clipBot, () -> {
					s.upgraderSelectedSlot = bo.slot();
					s.upgraderLastSacrificeItemId = Registries.ITEM.getId(bo.sample().getItem()).toString();
					s.upgraderAmount = Math.min(s.upgraderAmount, Math.max(1, bo.totalCount()));
				});

				col++;
				if (col >= cols) {
					col = 0;
					y += cell + gap;
				}
			}
			if (col > 0) {
				y += cell + gap;
			}
			y += 4;
		}

		// 5. Target Reward Item Catalog (Featured + Full Survival Registry Search)
		String q = this.searchQuery == null ? "" : this.searchQuery.trim().toLowerCase(Locale.ROOT);
		List<Item> targetCatalog = buildUpgraderTargetCatalog(q);
		String targetHdr = q.isEmpty()
				? "TARGET ITEM"
				: ("RESULTS · " + targetCatalog.size());
		CrimsonTheme.drawSectionHeader(ctx, textRenderer, x, y, w, targetHdr);
		y += 15;

		int col = 0;
		for (Item item : targetCatalog) {
			Identifier id = Registries.ITEM.getId(item);
			String idStr = id.toString();
			int gx = x + col * (cell + gap);
			int gy = y;
			boolean sel = idStr.equals(s.upgraderTargetId);
			boolean hov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, gx, gy, cell, cell);

			drawModernSlotBox(ctx, gx, gy, cell, cell, sel, hov, CrimsonTheme.EMERALD);

			ItemStack st = new ItemStack(item, 1);
			ctx.drawItem(st, gx + 3, gy + 3);
			if (hov) {
				this.hoveredTooltipStack = st;
			}
			addClippedClick(gx, gy, cell, cell, clipTop, clipBot, () -> {
				s.upgraderTargetId = idStr;
			});

			col++;
			if (col >= cols) {
				col = 0;
				y += cell + gap;
			}
		}
		if (col > 0) {
			y += cell + gap;
		}
		return y + 6;
	}

	private static List<Item> buildUpgraderTargetCatalog(String query) {
		List<Item> list = new ArrayList<>();
		if (query.isEmpty()) {
			for (String idStr : ItemUpgraderFeature.FEATURED_TARGETS) {
				Identifier id = Identifier.tryParse(idStr);
				if (id != null && Registries.ITEM.containsId(id)) {
					Item it = Registries.ITEM.get(id);
					if (ItemUpgraderFeature.isAllowedTarget(it)) {
						list.add(it);
					}
				}
			}
			return list;
		}

		for (Item item : Registries.ITEM) {
			if (!ItemUpgraderFeature.isAllowedTarget(item)) continue;
			Identifier id = Registries.ITEM.getId(item);
			String name = item.getName().getString().toLowerCase(Locale.ROOT);
			if (id.getPath().contains(query) || name.contains(query)) {
				list.add(item);
				if (list.size() >= 64) {
					break;
				}
			}
		}
		return list;
	}

	// ==================== ARCANE ALTAR & ENERGY BURST GACHA STAGE ====================
	private static ItemUpgraderFeature.BagOfferSlot resolveActiveOffer(List<ItemUpgraderFeature.BagOfferSlot> bagOffers, ClientStateSnapshot s) {
		for (ItemUpgraderFeature.BagOfferSlot bo : bagOffers) {
			if (bo.slot() == s.upgraderSelectedSlot) {
				return bo;
			}
		}
		if (s.upgraderLastSacrificeItemId != null && !s.upgraderLastSacrificeItemId.isEmpty()) {
			for (ItemUpgraderFeature.BagOfferSlot bo : bagOffers) {
				String idStr = Registries.ITEM.getId(bo.sample().getItem()).toString();
				if (idStr.equals(s.upgraderLastSacrificeItemId)) {
					s.upgraderSelectedSlot = bo.slot();
					return bo;
				}
			}
		}
		if (!bagOffers.isEmpty()) {
			ItemUpgraderFeature.BagOfferSlot first = bagOffers.get(0);
			s.upgraderSelectedSlot = first.slot();
			return first;
		}
		return null;
	}

	private static ItemUpgraderFeature.BagOfferSlot findMatchingRerollOffer(List<ItemUpgraderFeature.BagOfferSlot> bagOffers, ClientStateSnapshot s) {
		if (s.upgraderLastSacrificeItemId == null || s.upgraderLastSacrificeItemId.isEmpty()) {
			return null;
		}
		for (ItemUpgraderFeature.BagOfferSlot bo : bagOffers) {
			if (bo.slot() == s.upgraderSelectedSlot
					&& Registries.ITEM.getId(bo.sample().getItem()).toString().equals(s.upgraderLastSacrificeItemId)) {
				return bo;
			}
		}
		for (ItemUpgraderFeature.BagOfferSlot bo : bagOffers) {
			if (Registries.ITEM.getId(bo.sample().getItem()).toString().equals(s.upgraderLastSacrificeItemId)) {
				return bo;
			}
		}
		return null;
	}

	private void triggerRitualRoll(ClientStateSnapshot s, ItemUpgraderFeature.BagOfferSlot chosenOffer, Item targetItem) {
		long clickNow = System.currentTimeMillis();
		if (clickNow < s.upgraderSpinEndMs) {
			return;
		}
		if (chosenOffer == null || chosenOffer.totalCount() <= 0) {
			s.toastText = "Your inventory has no items to sacrifice!";
			s.toastOk = false;
			s.toastExpireMs = clickNow + 2600L;
			return;
		}
		ItemStack sample = chosenOffer.sample();
		if (sample.getItem() == targetItem && chosenOffer.enchantCount() == 0) {
			s.toastText = "Pick a different Target Reward item below!";
			s.toastOk = false;
			s.toastExpireMs = clickNow + 2600L;
			return;
		}

		int useAmt = Math.max(1, Math.min(chosenOffer.totalCount(), s.upgraderAmount));
		boolean fullPityPull = s.upgraderPity >= ItemUpgraderFeature.MAX_PITY;
		s.upgraderSelectedSlot = chosenOffer.slot();
		s.upgraderAmount = useAmt;
		s.upgraderSacrificedAmount = useAmt;
		s.upgraderLastSacrificeItemId = Registries.ITEM.getId(sample.getItem()).toString();
		s.upgraderSacrificeName = sample.getName().getString();
		s.upgraderSacrificeStack = sample.copyWithCount(1);
		s.upgraderRewardStack = ItemStack.EMPTY;
		s.upgraderStartedWithFullPity = fullPityPull;
		s.upgraderChance = ItemUpgraderFeature.calculateEffectiveWinChance(sample, useAmt, targetItem, s.upgraderPity);
		s.upgraderResultTargetId = s.upgraderTargetId;
		s.upgraderTargetName = new ItemStack(targetItem, 1).getName().getString();

		s.upgraderModalOpen = true;
		s.upgraderSkipRequested = false;
		s.upgraderHasResult = false;
		s.upgraderResultRevealed = false;
		s.upgraderSpinStartMs = clickNow;
		s.upgraderSpinEndMs = clickNow + ClientStateSnapshot.RITUAL_DURATION_MS;
		s.upgraderRevealStartMs = 0L;
		s.upgraderLastTickBucket = -1;

		var sm = MinecraftClient.getInstance().getSoundManager();
		sm.play(PositionedSoundInstance.ui(SoundEvents.BLOCK_ENCHANTMENT_TABLE_USE, fullPityPull ? 0.95F : 0.76F));
		sm.play(PositionedSoundInstance.ui(SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, fullPityPull ? 1.05F : 0.68F));
		if (fullPityPull) {
			sm.play(PositionedSoundInstance.ui(SoundEvents.BLOCK_BEACON_ACTIVATE, 1.15F));
		}

		JsonObject o = new JsonObject();
		o.addProperty("slot", chosenOffer.slot());
		o.addProperty("amount", useAmt);
		o.addProperty("targetId", s.upgraderTargetId);
		sendAction("upgrader_roll", o);
	}

	private static void closeRitualModal(ClientStateSnapshot s) {
		s.upgraderModalOpen = false;
		if (s.upgraderPendingPity >= 0.0) {
			s.upgraderPity = s.upgraderPendingPity;
			s.upgraderPendingPity = -1.0;
		}
		if (s.upgraderPendingFailStreak >= 0) {
			s.upgraderFailStreak = s.upgraderPendingFailStreak;
			s.upgraderPendingFailStreak = -1;
		}
	}

	private static void skipRitualToReveal(ClientStateSnapshot s) {
		long now = System.currentTimeMillis();
		s.upgraderSkipRequested = true;
		if (s.upgraderHasResult) {
			s.upgraderSpinEndMs = now;
		}
		MinecraftClient.getInstance().getSoundManager().play(PositionedSoundInstance.ui(SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, 1.38F));
	}

	private static void processRitualRevealIfReady(ClientStateSnapshot s, long now) {
		if (now < s.upgraderSpinEndMs || !s.upgraderHasResult || s.upgraderResultRevealed) {
			return;
		}
		s.upgraderResultRevealed = true;
		s.upgraderRevealStartMs = now;

		// Commit buffered server Pity at exact explosion moment (never earlier!)
		s.upgraderPity = s.upgraderPityAfter;
		if (s.upgraderPendingPity >= 0.0) {
			s.upgraderPity = s.upgraderPendingPity;
			s.upgraderPendingPity = -1.0;
		}
		if (s.upgraderPendingFailStreak >= 0) {
			s.upgraderFailStreak = s.upgraderPendingFailStreak;
			s.upgraderPendingFailStreak = -1;
		} else if (s.upgraderWon) {
			s.upgraderFailStreak = 0;
		}

		Identifier resId = Identifier.tryParse(s.upgraderResultTargetId);
		Item rewardItem = (resId != null && Registries.ITEM.containsId(resId))
				? Registries.ITEM.get(resId)
				: Items.NETHERITE_INGOT;
		s.upgraderRewardStack = ItemUpgraderFeature.createRewardPreview(
				s.upgraderSacrificeStack,
				rewardItem,
				s.upgraderInheritedEnchants > 0,
				s.bypassEnchantConflicts
		);

		var sm = MinecraftClient.getInstance().getSoundManager();
		if (s.upgraderWon) {
			sm.play(PositionedSoundInstance.ui(SoundEvents.ENTITY_PLAYER_LEVELUP, 1.12F));
			sm.play(PositionedSoundInstance.ui(SoundEvents.BLOCK_AMETHYST_CLUSTER_BREAK, 1.25F));
			sm.play(PositionedSoundInstance.ui(SoundEvents.BLOCK_ENCHANTMENT_TABLE_USE, 1.18F));
			if (s.upgraderPityTriggered) {
				sm.play(PositionedSoundInstance.ui(SoundEvents.ITEM_TOTEM_USE, 1.15F));
			}
			String enchTag = s.upgraderInheritedEnchants > 0 ? (" · +" + s.upgraderInheritedEnchants + " Enchants") : "";
			String pityTag = s.upgraderPityTriggered ? " · 100% Pity" : "";
			s.toastText = "✦ Forged " + s.upgraderTargetName + enchTag + pityTag;
			s.toastOk = true;
			s.toastExpireMs = now + 4200L;
		} else {
			sm.play(PositionedSoundInstance.ui(SoundEvents.BLOCK_GLASS_BREAK, 0.82F));
			sm.play(PositionedSoundInstance.ui(SoundEvents.BLOCK_RESPAWN_ANCHOR_DEPLETE, 1.12F));
			sm.play(PositionedSoundInstance.ui(SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, 0.95F));
			if (s.upgraderPityAfter >= ItemUpgraderFeature.MAX_PITY) {
				sm.play(PositionedSoundInstance.ui(SoundEvents.BLOCK_BEACON_POWER_SELECT, 1.22F));
			}
			s.toastText = "✖ Failed · +" + s.upgraderXpRefund + " XP · Pity " + s.upgraderPityAfter + "%";
			s.toastOk = false;
			s.toastExpireMs = now + 4200L;
		}
	}

	private static long mixGachaSeed(long baseSeed, long salt) {
		long z = baseSeed + salt * 0x9E3779B97F4A7C15L;
		z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
		z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
		return z ^ (z >>> 31);
	}

	private static boolean isGachaWinSlot(int slotIdx, int landIdx, long spinSeed, ClientStateSnapshot s) {
		if (s.upgraderStartedWithFullPity) {
			return true;
		}
		if (slotIdx == landIdx) {
			if (s.upgraderHasResult) {
				return s.upgraderWon;
			}
			long roll = Math.floorMod(mixGachaSeed(spinSeed, slotIdx), 10000L);
			return roll < Math.round(s.upgraderChance * 100.0);
		}
		// Exciting near-miss jackpot card occasionally next to landing slot on failed pulls
		if (slotIdx == landIdx - 1 && s.upgraderHasResult && !s.upgraderWon
				&& Math.floorMod(mixGachaSeed(spinSeed, 777L), 3L) == 0L) {
			return true;
		}
		double visualRate = Math.max(0.16, Math.min(0.86, s.upgraderChance / 100.0));
		long roll = Math.floorMod(mixGachaSeed(spinSeed, slotIdx * 31L + 7L), 10000L);
		return roll < Math.round(visualRate * 10000.0);
	}

	private void renderRitualGachaModal(DrawContext ctx, ClientStateSnapshot s, int mx, int my) {
		long now = System.currentTimeMillis();
		long elapsedMs = Math.max(0L, now - s.upgraderSpinStartMs);
		boolean spinning = now < s.upgraderSpinEndMs || !s.upgraderHasResult;
		processRitualRevealIfReady(s, now);

		int stageW = Math.min(368, Math.max(288, this.width - 24));
		int stageH = Math.min(224, Math.max(198, this.height - 16));
		int stageX = (this.width - stageW) / 2;
		int stageY = (this.height - stageH) / 2;

		double chargeT = Math.max(0.0, Math.min(1.0,
				elapsedMs / (double) Math.max(1L, ClientStateSnapshot.RITUAL_DURATION_MS)));
		double revSec = (!spinning && s.upgraderRevealStartMs > 0L)
				? Math.max(0.0, (now - s.upgraderRevealStartMs) / 1000.0)
				: 0.0;

		boolean goldenPitySpin = s.upgraderStartedWithFullPity;

		// 1. Clean Translucent Backdrop Dim + Sleek Rounded Void Client Modal Panel
		ctx.fill(0, 0, this.width, this.height, 0x92040308);
		CrimsonTheme.drawPanel(ctx, stageX, stageY, stageW, stageH);

		int accentBorder = spinning
				? (goldenPitySpin ? CrimsonTheme.GOLD : CrimsonTheme.AMETHYST)
				: (s.upgraderWon ? (s.upgraderPityTriggered ? CrimsonTheme.GOLD : CrimsonTheme.EMERALD) : CrimsonTheme.CRIMSON_BRIGHT);
		CrimsonTheme.drawRoundedOutline(ctx, stageX, stageY, stageW, stageH, 8.0F, 0.65F, CrimsonTheme.withAlpha(accentBorder, 185));

		// Resolve Target Preview Stack for Roulette Cards
		Identifier resTargetId = Identifier.tryParse(
				(s.upgraderResultTargetId != null && !s.upgraderResultTargetId.isEmpty()) ? s.upgraderResultTargetId : s.upgraderTargetId);
		Item targetItemObj = (resTargetId != null && Registries.ITEM.containsId(resTargetId))
				? Registries.ITEM.get(resTargetId)
				: Items.NETHERITE_INGOT;
		ItemStack targetCardStack = ItemUpgraderFeature.createRewardPreview(
				s.upgraderSacrificeStack,
				targetItemObj,
				!s.upgraderSacrificeStack.isEmpty() && !s.upgraderSacrificeStack.getEnchantments().isEmpty(),
				s.bypassEnchantConflicts
		);
		ItemStack essenceCardStack = new ItemStack(Items.EXPERIENCE_BOTTLE);

		// 2. Clean Header + Top-Right Close Button
		String stageTitle;
		int titleColor;
		String stageSub;
		if (spinning) {
			if (goldenPitySpin) {
				stageTitle = "☀ DIVINE PITY GACHA SPIN";
				titleColor = CrimsonTheme.GOLD;
				stageSub = "100% Guaranteed Jackpot  ·  " + s.upgraderSacrificedAmount + "x " + s.upgraderSacrificeName + " ➔ " + s.upgraderTargetName;
			} else {
				stageTitle = "✦ ARCANE GACHA ROULETTE";
				titleColor = CrimsonTheme.TEXT_PRIMARY;
				stageSub = s.upgraderSacrificedAmount + "x " + s.upgraderSacrificeName + " ➔ " + s.upgraderTargetName + "  ·  Win Rate: " + s.upgraderChance + "%";
			}
		} else if (s.upgraderWon) {
			stageTitle = s.upgraderPityTriggered ? "☀ DIVINE PITY JACKPOT!" : "✦ JACKPOT FORGED!";
			titleColor = CrimsonTheme.GOLD;
			String enchTag = s.upgraderInheritedEnchants > 0 ? (" · +" + s.upgraderInheritedEnchants + " Enchants Inherited") : "";
			stageSub = "Obtained " + s.upgraderTargetName + enchTag;
		} else {
			boolean maxed = s.upgraderPityAfter >= ItemUpgraderFeature.MAX_PITY;
			stageTitle = maxed ? "☀ PITY MAXED — 100% READY!" : "✖ ESSENCE EXTRACTED";
			titleColor = maxed ? CrimsonTheme.GOLD : CrimsonTheme.CRIMSON_BRIGHT;
			stageSub = "Converted into +" + s.upgraderXpRefund + " XP & +" + s.upgraderPityGain + "% Arcane Pity";
		}

		drawCenteredText(ctx, stageTitle, stageX + stageW / 2, stageY + 7, titleColor);
		drawCenteredText(ctx, trimToWidth(stageSub, stageW - 48), stageX + stageW / 2, stageY + 19, CrimsonTheme.TEXT_SECONDARY);

		if (!spinning) {
			int xBtnX = stageX + stageW - 23;
			int xBtnY = stageY + 6;
			boolean hovX = inRect(mx, my, xBtnX, xBtnY, 16, 16);
			CrimsonTheme.drawSubtleButton(ctx, this.textRenderer, xBtnX, xBtnY, 16, 16, "✕", false, hovX);
			clickZones.add(new ClickZone(xBtnX, xBtnY, 16, 16, () -> closeRitualModal(s)));
		}

		ctx.fill(stageX + 12, stageY + 32, stageX + stageW - 12, stageY + 33, CrimsonTheme.withAlpha(CrimsonTheme.BORDER_SUBTLE, 115));

		// 3. Strictly Clipped Center Viewport (Gacha Spin Reel while spinning; Contained Pedestal on reveal)
		int viewX = stageX + 14;
		int viewY = stageY + 39;
		int viewW = stageW - 28;
		int viewH = Math.max(74, stageH - 136);
		float viewCx = viewX + viewW * 0.5F;
		float viewCy = viewY + viewH * 0.5F;

		CrimsonTheme.drawRoundedGradient(ctx, viewX, viewY, viewW, viewH, 6.0F, 0xF408060E, 0xF60C0814);
		CrimsonTheme.drawRoundedOutline(ctx, viewX, viewY, viewW, viewH, 6.0F, 0.6F,
				CrimsonTheme.withAlpha(accentBorder, spinning ? 145 : 195));

		if (spinning) {
			final int totalCards = 44;
			final int landIndex = 34;
			final int cardW = 50;
			final int cardH = Math.min(64, viewH - 14);
			final int cardGap = 6;
			final int stride = cardW + cardGap;

			long spinSeed = s.upgraderSpinStartMs ^ (Double.doubleToLongBits(s.upgraderChance) * 0x5DEECE66DL);
			double subCardJitter = (((Math.floorMod(mixGachaSeed(spinSeed, 999L), 10000L) / 10000.0) - 0.5) * 24.0);

			double startPx = 2.0 * stride;
			double endPx = landIndex * stride + subCardJitter;
			double ease = 1.0 - Math.pow(1.0 - chargeT, 4.25);
			double scrollPx = startPx + (endPx - startPx) * ease;

			// Mechanical Roulette Tick Sound each time a new card crosses the center needle
			int needleCardIdx = (int) Math.round(scrollPx / stride);
			if (needleCardIdx != s.upgraderLastTickBucket && needleCardIdx >= 2 && needleCardIdx <= landIndex) {
				s.upgraderLastTickBucket = needleCardIdx;
				boolean winPassing = isGachaWinSlot(needleCardIdx, landIndex, spinSeed, s);
				var sm = MinecraftClient.getInstance().getSoundManager();
				float tickPitch = 0.92F + (float) (chargeT * 0.52F);
				SoundEvent clickEv = Registries.SOUND_EVENT.get(Identifier.ofVanilla("ui.button.click"));
				if (clickEv != null) {
					sm.play(PositionedSoundInstance.ui(clickEv, tickPitch, 0.26F));
				}
				if (winPassing) {
					SoundEvent chimeEv = Registries.SOUND_EVENT.get(Identifier.ofVanilla("block.amethyst_block.chime"));
					if (chimeEv != null) {
						sm.play(PositionedSoundInstance.ui(chimeEv, 1.05F + (float) (chargeT * 0.35F), 0.22F));
					}
				}
			}

			ctx.enableScissor(viewX + 1, viewY + 1, viewX + viewW - 1, viewY + viewH - 1);

			// Subtle center rail line behind scrolling cards
			int railY = Math.round(viewCy);
			ctx.fill(viewX + 4, railY, viewX + viewW - 4, railY + 1, 0x24FFFFFF);

			int cardTop = Math.round(viewCy - cardH * 0.5F);
			for (int i = 0; i < totalCards; i++) {
				float cardCx = viewCx + (float) (i * stride - scrollPx);
				if (cardCx + cardW * 0.5F < viewX - 4 || cardCx - cardW * 0.5F > viewX + viewW + 4) {
					continue;
				}
				boolean winCard = isGachaWinSlot(i, landIndex, spinSeed, s);
				float distNorm = Math.min(1.0F, Math.abs(cardCx - viewCx) / (float) stride);
				float focus = 1.0F - distNorm;

				int cx0 = Math.round(cardCx - cardW * 0.5F);
				int cy0 = Math.round(cardTop - focus * 2.0F);

				int topBg = winCard
						? CrimsonTheme.lerpColor(0xEE22190A, 0xF636260C, focus)
						: CrimsonTheme.lerpColor(0xEE120F1A, 0xF21B1626, focus);
				int botBg = winCard ? 0xF4110D06 : 0xF40A0810;
				int rimCol = winCard
						? CrimsonTheme.withAlpha(CrimsonTheme.GOLD, (int) (145 + 105 * focus))
						: CrimsonTheme.withAlpha(focus > 0.55F ? CrimsonTheme.AMETHYST : CrimsonTheme.BORDER_SUBTLE, (int) (130 + 90 * focus));
				int stripCol = winCard ? CrimsonTheme.GOLD : 0xFF7B5EA7;

				CrimsonTheme.drawRoundedGradient(ctx, cx0, cy0, cardW, cardH, 4.5F, topBg, botBg);
				CrimsonTheme.drawRoundedOutline(ctx, cx0, cy0, cardW, cardH, 4.5F, 0.55F, rimCol);
				CrimsonTheme.drawRoundedRect(ctx, cx0 + 4, cy0 + cardH - 3.2F, cardW - 8, 1.6F, 0.8F, CrimsonTheme.withAlpha(stripCol, 220));

				if (winCard) {
					CrimsonTheme.drawCircle(ctx, cardCx, cy0 + cardH * 0.42F, 14.0F + focus * 2.5F,
							CrimsonTheme.withAlpha(CrimsonTheme.GOLD, (int) (26 + 34 * focus)));
				}

				float iconScale = (winCard ? 1.32F : 1.18F) + focus * 0.12F;
				drawScaledItemCentered(ctx, winCard ? targetCardStack : essenceCardStack,
						cardCx, cy0 + cardH * 0.41F, iconScale, 0.0F);

				String tag = winCard ? "JACKPOT" : "+XP";
				int tagCol = winCard ? CrimsonTheme.GOLD : CrimsonTheme.TEXT_MUTED;
				ctx.getMatrices().pushMatrix();
				float tagScale = 0.66F;
				float tw = this.textRenderer.getWidth(tag) * tagScale;
				ctx.getMatrices().translate(cardCx - tw * 0.5F, cy0 + cardH - 11.0F);
				ctx.getMatrices().scale(tagScale, tagScale);
				ctx.drawTextWithShadow(this.textRenderer, tag, 0, 0, tagCol);
				ctx.getMatrices().popMatrix();
			}

			// Soft Left & Right Edge Vignettes inside Scissored Reel
			int vigW = 28;
			for (int vx = 0; vx < vigW; vx++) {
				int a = (int) Math.round(215 * Math.pow(1.0 - (vx / (double) vigW), 1.7));
				int col = (a << 24) | 0x07050C;
				ctx.fill(viewX + 1 + vx, viewY + 1, viewX + 2 + vx, viewY + viewH - 1, col);
				ctx.fill(viewX + viewW - 2 - vx, viewY + 1, viewX + viewW - 1 - vx, viewY + viewH - 1, col);
			}

			ctx.disableScissor();

			// Crisp Center Laser Needle & Pointer Caps
			int needleCol = goldenPitySpin ? CrimsonTheme.GOLD : 0xFFFFDF75;
			int needleX = Math.round(viewCx);
			ctx.fill(needleX - 2, viewY + 2, needleX + 3, viewY + viewH - 2, CrimsonTheme.withAlpha(needleCol, 34));
			ctx.fill(needleX, viewY + 1, needleX + 1, viewY + viewH - 1, CrimsonTheme.withAlpha(needleCol, 235));
			CrimsonTheme.drawRoundedRect(ctx, viewCx - 4.5F, viewY - 1.5F, 9.0F, 3.5F, 1.5F, needleCol);
			CrimsonTheme.drawRoundedRect(ctx, viewCx - 4.5F, viewY + viewH - 2.0F, 9.0F, 3.5F, 1.5F, needleCol);
		} else {
			// ==================== STRICTLY CLIPPED REVEAL PEDESTAL ====================
			ctx.enableScissor(viewX + 1, viewY + 1, viewX + viewW - 1, viewY + viewH - 1);

			float auraR = Math.min(36.0F, viewH * 0.44F);
			double slowRot = now * 0.0008;

			if (s.upgraderWon) {
				drawSmoothRadialGlow(ctx, viewCx, viewCy - 2.0F, auraR + 10.0F, 0x4423D17B, 0x000A3822);
				drawSmoothRadialGlow(ctx, viewCx, viewCy - 2.0F, auraR * 0.82F, 0x78FFD859, 0x0023D17B);
				drawSmoothGlowRing(ctx, viewCx, viewCy - 2.0F, auraR * 0.78F, 0.55F, 2.2F, 0x99FFE074);

				if (revSec < 0.65) {
					double p = revSec / 0.65;
					float swR = (float) (8.0 + easeOutCubic(p) * (auraR + 24.0));
					int swAlpha = (int) Math.round(190 * Math.pow(1.0 - p, 1.7));
					drawSmoothGlowRing(ctx, viewCx, viewCy - 2.0F, swR, 0.75F, 3.0F, withAlpha(0xFFE680, swAlpha));
				}

				for (int i = 0; i < 6; i++) {
					double orbAng = slowRot * 1.6 + i * (Math.PI * 2.0 / 6.0);
					float orbR = auraR * 0.76F + (float) Math.sin(now * 0.003 + i) * 3.0F;
					float ox = viewCx + (float) (Math.cos(orbAng) * orbR);
					float oy = (viewCy - 2.0F) + (float) (Math.sin(orbAng) * orbR * 0.72);
					drawSmoothRadialGlow(ctx, ox, oy, 3.6F, (i % 2 == 0) ? 0xCCFFE885 : 0xCC4DFFAA, 0x00000000);
				}

				float popScale;
				if (revSec < 0.45) {
					double u = revSec / 0.45;
					double c1 = 1.70158;
					double c3 = c1 + 1.0;
					double easeBack = 1.0 + c3 * Math.pow(u - 1.0, 3.0) + c1 * Math.pow(u - 1.0, 2.0);
					popScale = (float) Math.max(0.1, 2.05 * easeBack);
				} else {
					popScale = 2.05F;
				}
				float bobY = (float) (Math.sin(now * 0.0036) * 2.0);
				ItemStack displayReward = s.upgraderRewardStack.isEmpty() ? targetCardStack : s.upgraderRewardStack;
				drawScaledItemCentered(ctx, displayReward, viewCx, viewCy - 4.0F + bobY, popScale, 0.0F);

				if (inRect(mx, my, Math.round(viewCx - 22), Math.round(viewCy - 26), 44, 44)) {
					this.hoveredTooltipStack = displayReward;
				}
			} else {
				drawSmoothRadialGlow(ctx, viewCx, viewCy - 2.0F, auraR + 6.0F, 0x38FF2E4C, 0x0020040A);
				drawSmoothGlowRing(ctx, viewCx, viewCy - 2.0F, auraR * 0.72F, 0.5F, 2.0F, 0x77FF5268);

				if (revSec < 0.55) {
					double p = revSec / 0.55;
					float swR = (float) (8.0 + easeOutCubic(p) * (auraR + 18.0));
					int swAlpha = (int) Math.round(175 * Math.pow(1.0 - p, 1.8));
					drawSmoothGlowRing(ctx, viewCx, viewCy - 2.0F, swR, 0.65F, 2.6F, withAlpha(0xFF425E, swAlpha));
				}

				for (int i = 0; i < 5; i++) {
					double xpAng = slowRot * 1.9 + i * (Math.PI * 2.0 / 5.0);
					float ox = viewCx + (float) (Math.cos(xpAng) * (auraR * 0.68F));
					float oy = (viewCy - 2.0F) + (float) (Math.sin(xpAng) * (auraR * 0.52F));
					drawSmoothRadialGlow(ctx, ox, oy, 4.2F, 0xAA9EFF4D, 0x00000000);
				}

				float xpScale = (float) (1.82 * Math.min(1.0, easeOutCubic(Math.min(1.0, revSec / 0.35))));
				float bobY = (float) (Math.sin(now * 0.0036) * 1.8);
				drawScaledItemCentered(ctx, essenceCardStack, viewCx, viewCy - 4.0F + bobY, xpScale, 0.0F);
			}

			ctx.disableScissor();
		}

		// 4. Neat Info, Spin Progress & Rounded Arcane Pity Section (Zero Overlap)
		int infoY = viewY + viewH + 7;
		if (spinning) {
			String phaseTxt = chargeT < 0.68
					? (goldenPitySpin ? "☀ Spinning Golden Guarantee Reel..." : "✦ Rolling Arcane Gacha Reel...")
					: "✦ Decelerating — Locking Fate Under Needle...";
			drawCenteredText(ctx, phaseTxt, stageX + stageW / 2, infoY, goldenPitySpin ? CrimsonTheme.GOLD : CrimsonTheme.TEXT_PRIMARY);

			// Smooth Thin Spin Deceleration Bar
			int progY = infoY + 13;
			CrimsonTheme.drawRoundedRect(ctx, viewX, progY, viewW, 5.0F, 2.5F, CrimsonTheme.BG_INPUT);
			CrimsonTheme.drawRoundedOutline(ctx, viewX, progY, viewW, 5.0F, 2.5F, 0.5F, CrimsonTheme.BORDER_SUBTLE);
			float progW = (float) (viewW * easeOutCubic(chargeT));
			if (progW > 2.0F) {
				CrimsonTheme.drawRoundedGradient(ctx, viewX, progY, progW, 5.0F, 2.5F,
						goldenPitySpin ? CrimsonTheme.GOLD : CrimsonTheme.AMETHYST,
						goldenPitySpin ? 0xFFD98218 : CrimsonTheme.CRIMSON_BRIGHT);
			}

			int skipW = 132;
			int skipH = 18;
			int skipX = stageX + (stageW - skipW) / 2;
			int skipY = stageY + stageH - 25;
			boolean canSkipNow = elapsedMs >= 250L;
			boolean hovSkip = canSkipNow && inRect(mx, my, skipX, skipY, skipW, skipH);
			CrimsonTheme.drawSubtleButton(ctx, this.textRenderer, skipX, skipY, skipW, skipH, "⏭ Skip Spin [Space]", false, hovSkip);
			if (canSkipNow) {
				clickZones.add(new ClickZone(skipX, skipY, skipW, skipH, () -> skipRitualToReveal(s)));
			}
		} else {
			String rollSummary;
			int rollCol;
			double displayPity;
			if (s.upgraderWon) {
				rollSummary = s.upgraderPityTriggered
						? "☀ 100% Divine Pity Consumed  ·  Arcane Pity Reset to 0%"
						: ("Rolled " + s.upgraderRolled + "% ≤ " + s.upgraderChance + "% Needed  ·  JACKPOT!");
				rollCol = s.upgraderPityTriggered ? CrimsonTheme.GOLD : CrimsonTheme.EMERALD;
				displayPity = s.upgraderPity;
			} else {
				double fillAnim = easeOutCubic(Math.min(1.0, revSec / 0.75));
				displayPity = s.upgraderPityBefore + (s.upgraderPityAfter - s.upgraderPityBefore) * fillAnim;
				rollSummary = "Rolled " + s.upgraderRolled + "% > " + s.upgraderChance + "% Needed  ·  Pity +" + s.upgraderPityGain + "%";
				rollCol = CrimsonTheme.TEXT_SECONDARY;
			}
			drawCenteredText(ctx, trimToWidth(rollSummary, viewW), stageX + stageW / 2, infoY, rollCol);

			int pityLblY = infoY + 12;
			boolean maxPityNow = displayPity >= ItemUpgraderFeature.MAX_PITY - 0.01;
			String pityLeft = maxPityNow
					? "☀ Pity: 100% READY"
					: String.format(Locale.ROOT, "✦ Pity: %.1f%%", displayPity);
			String pityRight = maxPityNow ? "Guaranteed" : ("Streak " + s.upgraderFailStreak);
			ctx.drawTextWithShadow(this.textRenderer, pityLeft, viewX, pityLblY,
					maxPityNow ? CrimsonTheme.GOLD : CrimsonTheme.TEXT_SECONDARY);
			ctx.drawTextWithShadow(this.textRenderer, pityRight,
					viewX + viewW - this.textRenderer.getWidth(pityRight), pityLblY,
					maxPityNow ? CrimsonTheme.GOLD : CrimsonTheme.TEXT_MUTED);

			drawArcanePityBar(ctx, viewX, pityLblY + 11, viewW, 7, displayPity, now);

			// Action Buttons
			var clientPlayer = MinecraftClient.getInstance().player;
			List<ItemUpgraderFeature.BagOfferSlot> liveOffers = clientPlayer == null
					? List.of()
					: ItemUpgraderFeature.collectPlayerOffers(clientPlayer.getInventory());
			ItemUpgraderFeature.BagOfferSlot rerollOffer = findMatchingRerollOffer(liveOffers, s);

			Identifier tIdent = Identifier.tryParse(s.upgraderTargetId);
			Item tItem = (tIdent != null && Registries.ITEM.containsId(tIdent)) ? Registries.ITEM.get(tIdent) : Items.NETHERITE_INGOT;
			boolean canRerollSameItem = rerollOffer != null
					&& rerollOffer.totalCount() > 0
					&& (rerollOffer.sample().getItem() != tItem || rerollOffer.enchantCount() > 0);

			int btnY = stageY + stageH - 25;
			int btnH = 18;
			if (canRerollSameItem) {
				int nextAmt = Math.max(1, Math.min(rerollOffer.totalCount(), s.upgraderAmount));
				double nextChance = ItemUpgraderFeature.calculateEffectiveWinChance(rerollOffer.sample(), nextAmt, tItem, s.upgraderPity);
				boolean nextIsFullPity = s.upgraderPity >= ItemUpgraderFeature.MAX_PITY;
				int btnW = (viewW - 8) / 2;
				int leftBtnX = viewX;
				int rightBtnX = viewX + btnW + 8;

				String rerollLabel = nextIsFullPity
						? "☀ Roll 100% Pity"
						: ("↻ Roll Again · " + nextChance + "%");
				int rerollCol = nextIsFullPity ? 0xFFB87414 : 0xFF7D1D58;
				boolean hovReroll = inRect(mx, my, leftBtnX, btnY, btnW, btnH);
				CrimsonTheme.drawButton(ctx, this.textRenderer, leftBtnX, btnY, btnW, btnH,
						trimToWidth(rerollLabel, btnW - 8), rerollCol, hovReroll);
				final ItemUpgraderFeature.BagOfferSlot finalReroll = rerollOffer;
				final Item finalTItem = tItem;
				clickZones.add(new ClickZone(leftBtnX, btnY, btnW, btnH, () -> triggerRitualRoll(s, finalReroll, finalTItem)));

				String closeLabel = s.upgraderWon ? "✦ Claim" : "Done";
				int closeColor = s.upgraderWon ? 0xFF1B7A4C : 0xFF352230;
				boolean hovClose = inRect(mx, my, rightBtnX, btnY, btnW, btnH);
				CrimsonTheme.drawButton(ctx, this.textRenderer, rightBtnX, btnY, btnW, btnH, closeLabel, closeColor, hovClose);
				clickZones.add(new ClickZone(rightBtnX, btnY, btnW, btnH, () -> closeRitualModal(s)));
			} else {
				int btnW = Math.min(180, viewW);
				int btnX = stageX + (stageW - btnW) / 2;
				String closeLabel = s.upgraderWon ? "✦ Claim" : "Done";
				int closeColor = s.upgraderWon ? 0xFF1B7A4C : CrimsonTheme.CRIMSON;
				boolean hovClose = inRect(mx, my, btnX, btnY, btnW, btnH);
				CrimsonTheme.drawButton(ctx, this.textRenderer, btnX, btnY, btnW, btnH, closeLabel, closeColor, hovClose);
				clickZones.add(new ClickZone(btnX, btnY, btnW, btnH, () -> closeRitualModal(s)));
			}
		}
	}

	private static void drawArcanePityBar(DrawContext ctx, int x, int y, int w, int h, double pityPct, long now) {
		double clamped = Math.max(0.0, Math.min(100.0, pityPct));
		boolean full = clamped >= 100.0;
		boolean soft = !full && clamped >= ItemUpgraderFeature.SOFT_PITY_THRESHOLD;

		float r = h * 0.5F;
		int borderCol = full ? CrimsonTheme.GOLD : (soft ? 0xFFFF8C38 : CrimsonTheme.BORDER_SUBTLE);
		CrimsonTheme.drawRoundedRect(ctx, x, y, w, h, r, CrimsonTheme.BG_INPUT);
		CrimsonTheme.drawRoundedOutline(ctx, x, y, w, h, r, 0.55F, CrimsonTheme.withAlpha(borderCol, 195));

		float fillW = (float) ((clamped / 100.0) * w);
		if (fillW > 1.5F) {
			int topCol;
			int botCol;
			if (full) {
				int pulse = (int) (35 * (0.5 + 0.5 * Math.sin(now * 0.008)));
				topCol = (0xFF << 24) | (255 << 16) | (Math.min(255, 210 + pulse) << 8) | 90;
				botCol = 0xFFD98218;
			} else if (soft) {
				topCol = 0xFFFFA040;
				botCol = 0xFFC8286E;
			} else {
				topCol = 0xFFC86BFF;
				botCol = 0xFF5D2BB8;
			}
			CrimsonTheme.drawRoundedGradient(ctx, x, y, fillW, h, Math.min(r, fillW * 0.5F), topCol, botCol);
		}

		int softX = x + (int) Math.round(w * (ItemUpgraderFeature.SOFT_PITY_THRESHOLD / 100.0));
		ctx.fill(softX, y + 1, softX + 1, y + h - 1, full ? 0x77FFFFFF : 0x88FFBC3B);
	}

	// ==================== SMOOTH OPENGL VECTOR & EASING PRIMITIVES ====================
	private static double easeOutCubic(double t) {
		double clamped = Math.max(0.0, Math.min(1.0, t));
		return 1.0 - Math.pow(1.0 - clamped, 3.0);
	}

	private static double easeInCubic(double t) {
		double clamped = Math.max(0.0, Math.min(1.0, t));
		return clamped * clamped * clamped;
	}

	private static double easeInQuad(double t) {
		double clamped = Math.max(0.0, Math.min(1.0, t));
		return clamped * clamped;
	}

	private static double easeInOutCubic(double t) {
		double c = Math.max(0.0, Math.min(1.0, t));
		return c < 0.5 ? 4.0 * c * c * c : 1.0 - Math.pow(-2.0 * c + 2.0, 3.0) / 2.0;
	}

	private static double easeInOutSine(double t) {
		double c = Math.max(0.0, Math.min(1.0, t));
		return -(Math.cos(Math.PI * c) - 1.0) / 2.0;
	}

	private static void drawSmoothRadialGlow(DrawContext ctx, float cx, float cy, float radius, int centerColor, int edgeColor) {
		if (radius <= 0.4F || ((centerColor >>> 24) & 0xFF) == 0) {
			return;
		}
		GuiVectorRenderer.drawRadialDisc(ctx, true, cx, cy, radius, 48, centerColor, edgeColor);
	}

	private static void drawSmoothGlowRing(DrawContext ctx, float cx, float cy, float radius, float coreHalfW, float featherW, int color) {
		int baseAlpha = (color >>> 24) & 0xFF;
		if (radius <= 0.8F || baseAlpha <= 0) {
			return;
		}
		int softColor = withAlpha(color, Math.max(1, (int) (baseAlpha * 0.42F)));
		int zeroColor = withAlpha(color, 0);
		float rInnerEdge = Math.max(0.2F, radius - coreHalfW - featherW);
		float rOuterEdge = radius + coreHalfW + featherW;
		float rCoreIn = Math.max(0.2F, radius - coreHalfW);
		float rCoreOut = radius + coreHalfW;
		GuiVectorRenderer.drawAnnulusRing(ctx, true, cx, cy, rInnerEdge, radius, 64, zeroColor, softColor);
		GuiVectorRenderer.drawAnnulusRing(ctx, true, cx, cy, radius, rOuterEdge, 64, softColor, zeroColor);
		GuiVectorRenderer.drawAnnulusRing(ctx, true, cx, cy, rCoreIn, rCoreOut, 64, color, color);
	}

	private static int lerpColorRgb(int c1, int c2, float t, int alpha) {
		int r1 = (c1 >>> 16) & 0xFF;
		int g1 = (c1 >>> 8) & 0xFF;
		int b1 = c1 & 0xFF;
		int r2 = (c2 >>> 16) & 0xFF;
		int g2 = (c2 >>> 8) & 0xFF;
		int b2 = c2 & 0xFF;
		int r = Math.round(r1 + (r2 - r1) * t);
		int g = Math.round(g1 + (g2 - g1) * t);
		int b = Math.round(b1 + (b2 - b1) * t);
		return (Math.max(0, Math.min(255, alpha)) << 24) | (r << 16) | (g << 8) | b;
	}

	private void drawCenteredText(DrawContext ctx, String text, int centerX, int y, int color) {
		ctx.drawTextWithShadow(this.textRenderer, text, centerX - this.textRenderer.getWidth(text) / 2, y, color);
	}

	private static int withAlpha(int rgbOrArgb, int alpha) {
		int clamped = Math.max(0, Math.min(255, alpha));
		return (clamped << 24) | (rgbOrArgb & 0x00FFFFFF);
	}

	private static void drawRuneDiamond(DrawContext ctx, int cx, int cy, int radius, int coreColor, int glowColor) {
		ctx.fill(cx - radius, cy, cx + radius + 1, cy + 1, glowColor);
		ctx.fill(cx, cy - radius, cx + 1, cy + radius + 1, glowColor);
		if (radius >= 2) {
			ctx.fill(cx - 1, cy - 1, cx + 2, cy + 2, coreColor);
		} else {
			ctx.fill(cx, cy, cx + 1, cy + 1, coreColor);
		}
	}

	private static void drawScaledItemCentered(DrawContext ctx, ItemStack stack, float cx, float cy, float scale, float tiltDeg) {
		if (stack == null || stack.isEmpty() || scale <= 0.04F) {
			return;
		}
		ctx.getMatrices().pushMatrix();
		ctx.getMatrices().translate(cx, cy);
		if (Math.abs(tiltDeg) > 0.01F) {
			ctx.getMatrices().rotate((float) Math.toRadians(tiltDeg));
		}
		ctx.getMatrices().scale(scale, scale);
		ctx.drawItem(stack, -8, -8);
		ctx.getMatrices().popMatrix();
	}

	// ==================== TAB 8: UNCRAFTER & ENCHANT BOOK EXTRACTOR ====================
	private int renderUncraftTab(DrawContext ctx, ClientStateSnapshot s, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		var mc = MinecraftClient.getInstance();
		var clientPlayer = mc.player;
		var clientWorld = mc.world;
		List<UncraftFeature.UncraftCandidate> candidates = (clientPlayer == null || clientWorld == null)
				? List.of()
				: UncraftFeature.collectUncraftableSlots(clientWorld, clientPlayer.getInventory());

		UncraftFeature.UncraftCandidate active = null;
		for (UncraftFeature.UncraftCandidate c : candidates) {
			if (c.slot() == s.uncraftSelectedSlot) {
				active = c;
				break;
			}
		}
		if (active == null && !candidates.isEmpty()) {
			active = candidates.get(0);
			s.uncraftSelectedSlot = active.slot();
		}

		int maxBatches = active == null ? 1 : Math.max(1, active.maxBatches());
		s.uncraftBatches = Math.max(1, Math.min(maxBatches, s.uncraftBatches));

		UncraftFeature.UncraftPlan plan = (active == null || clientPlayer == null || clientWorld == null)
				? new UncraftFeature.UncraftPlan(false, "No craftable or enchanted items.", 0, 0, List.of(), List.of(), false)
				: UncraftFeature.buildPlan(clientWorld, clientPlayer.getInventory(), active.slot(), s.uncraftBatches, s.uncraftSplitBooks);

		// 1. Top Deconstruction & Enchanted Book Preview Card
		List<ItemStack> allOutputs = plan.allOutputs();
		int outCell = 22;
		int outGap = 3;
		int outAreaX = x + 48;
		int outAreaW = Math.max(44, w - 56);
		int outCols = Math.max(1, (outAreaW + outGap) / (outCell + outGap));
		int outRows = allOutputs.isEmpty() ? 1 : ((allOutputs.size() + outCols - 1) / outCols);
		int previewCardH = Math.max(54, 24 + outRows * (outCell + outGap) + 4);

		CrimsonTheme.drawCard(ctx, x, y, w, previewCardH, false, plan.canUncraft() ? CrimsonTheme.EMERALD : CrimsonTheme.BORDER_SUBTLE);
		String cardHdr = active == null
				? "PREVIEW"
				: (Math.max(1, plan.requiredInputCount()) + "x " + active.sample().getName().getString());
		ctx.drawTextWithShadow(textRenderer, trimToWidth(cardHdr, w - 14), x + 8, y + 6, CrimsonTheme.GOLD);

		// Source Item 3D Slot
		int srcX = x + 8;
		int srcY = y + 20;
		drawModernSlotBox(ctx, srcX, srcY, 24, 24, active != null, false, CrimsonTheme.GOLD);
		if (active != null) {
			ItemStack inDisp = active.sample().copyWithCount(Math.min(99, Math.max(1, plan.requiredInputCount())));
			ctx.drawItem(inDisp, srcX + 4, srcY + 4);
			ctx.drawStackOverlay(textRenderer, inDisp, srcX + 4, srcY + 4);
			if (inClip(mx, my, clipTop, clipBot) && inRect(mx, my, srcX, srcY, 24, 24)) {
				this.hoveredTooltipStack = active.sample();
			}
		}
		ctx.drawTextWithShadow(textRenderer, "➔", x + 36, srcY + 8, CrimsonTheme.EMERALD);

		// Returned Raw Materials + Enchanted Books 3D Slots
		if (!plan.canUncraft()) {
			ctx.drawTextWithShadow(textRenderer, trimToWidth(plan.reason(), outAreaW), outAreaX, srcY + 8, CrimsonTheme.TEXT_MUTED);
		} else {
			for (int i = 0; i < allOutputs.size(); i++) {
				ItemStack outStack = allOutputs.get(i);
				int c = i % outCols;
				int r = i / outCols;
				int ox = outAreaX + c * (outCell + outGap);
				int oy = srcY + r * (outCell + outGap);
				boolean isBook = outStack.isOf(Items.ENCHANTED_BOOK);
				boolean hov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, ox, oy, outCell, outCell);

				drawModernSlotBox(ctx, ox, oy, outCell, outCell, true, hov, isBook ? CrimsonTheme.AMETHYST : CrimsonTheme.EMERALD);
				ctx.drawItem(outStack, ox + 3, oy + 3);
				ctx.drawStackOverlay(textRenderer, outStack, ox + 3, oy + 3);
				if (hov) {
					this.hoveredTooltipStack = outStack;
				}
			}
		}
		y += previewCardH + 5;

		// 2. Split Enchanted Books Toggle
		y = drawToggleCard(ctx, x, y, w, "Split Books",
				s.uncraftSplitBooks, clipTop, clipBot, mx, my,
				() -> s.uncraftSplitBooks = !s.uncraftSplitBooks);

		// 3. Batch Count Slider (when stackable craftable items allow >1 batch)
		if (maxBatches > 1 && active != null) {
			int perBatch = Math.max(1, active.requiredPerBatch());
			y = drawSliderCard(ctx, "uncraft_batch", x, y, w,
					"Batches",
					s.uncraftBatches + "x · " + (s.uncraftBatches * perBatch) + " items",
					s.uncraftBatches, 1, maxBatches, clipTop, clipBot, mx, my,
					v -> s.uncraftBatches = v,
					v -> s.uncraftBatches = v);
		}

		// 4. Primary Uncraft Action Button
		String btnLabel;
		if (!plan.canUncraft()) {
			btnLabel = "Select an Item";
		} else if (!plan.enchantBooks().isEmpty() && plan.disenchantOnlyKeepBase()) {
			btnLabel = "✦ Extract Books · " + plan.enchantBooks().size();
		} else if (!plan.enchantBooks().isEmpty()) {
			btnLabel = "✦ Uncraft + Extract Books";
		} else {
			btnLabel = "✦ Uncraft Item";
		}
		final UncraftFeature.UncraftCandidate chosen = active;
		drawActionBtn(ctx, x, y, w, 21, btnLabel, plan.canUncraft() ? CrimsonTheme.CRIMSON : 0xFF3A2029, clipTop, clipBot, mx, my, () -> {
			if (chosen == null || !plan.canUncraft()) return;
			JsonObject o = new JsonObject();
			o.addProperty("slot", chosen.slot());
			o.addProperty("batches", s.uncraftBatches);
			o.addProperty("splitBooks", s.uncraftSplitBooks);
			sendAction("uncraft_execute", o);
		});
		y += 26;

		// 5. 3D Uncraftable Gear / Bag Picker Grid
		CrimsonTheme.drawSectionHeader(ctx, textRenderer, x, y, w, "ITEMS · " + candidates.size());
		y += 15;
		int cell = 22;
		int gap = 3;
		int cols = Math.max(1, (w + gap) / (cell + gap));

		if (candidates.isEmpty()) {
			ctx.drawTextWithShadow(textRenderer, "No craftable or enchanted items.", x + 4, y + 4, CrimsonTheme.TEXT_MUTED);
			return y + 18;
		}

		int col = 0;
		for (UncraftFeature.UncraftCandidate cand : candidates) {
			int gx = x + col * (cell + gap);
			int gy = y;
			boolean sel = (active != null && cand.slot() == active.slot());
			boolean hov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, gx, gy, cell, cell);

			drawModernSlotBox(ctx, gx, gy, cell, cell, sel, hov, CrimsonTheme.GOLD);

			ItemStack iconSt = cand.sample().copyWithCount(Math.min(99, cand.availableCount()));
			ctx.drawItem(iconSt, gx + 3, gy + 3);
			if (cand.availableCount() > 1) {
				String cntStr = cand.availableCount() > 99 ? "99+" : String.valueOf(cand.availableCount());
				ctx.drawTextWithShadow(textRenderer, cntStr, gx + cell - textRenderer.getWidth(cntStr) - 1, gy + cell - 9, 0xFFFFFFFF);
			} else if (!cand.slotTag().isEmpty()) {
				ctx.drawTextWithShadow(textRenderer, cand.slotTag(), gx + 2, gy + 2, sel ? CrimsonTheme.GOLD : 0xFFB8A8B0);
			}
			if (cand.enchantCount() > 0) {
				ctx.fill(gx + cell - 4, gy + 2, gx + cell - 2, gy + 4, 0xFFB86BFF);
			}
			if (hov) {
				this.hoveredTooltipStack = cand.sample();
			}
			addClippedClick(gx, gy, cell, cell, clipTop, clipBot, () -> {
				s.uncraftSelectedSlot = cand.slot();
				s.uncraftBatches = 1;
			});

			col++;
			if (col >= cols) {
				col = 0;
				y += cell + gap;
			}
		}
		if (col > 0) {
			y += cell + gap;
		}
		return y + 6;
	}

	// ==================== TAB 9: POTION EFFECTS ====================
	private int renderEffectsTab(DrawContext ctx, ClientStateSnapshot s, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		y = drawToggleCard(ctx, x, y, w, "Fullbright",
				s.fullbright, clipTop, clipBot, mx, my, () -> {
					s.fullbright = !s.fullbright;
					JsonObject o = new JsonObject();
					o.addProperty("value", s.fullbright);
					sendAction("toggle_fullbright", o);
				});
		y = drawToggleCard(ctx, x, y, w, "Infinite Duration",
				s.effectInfinite, clipTop, clipBot, mx, my, () -> s.effectInfinite = !s.effectInfinite);

		if (!s.effectInfinite) {
			y = drawSliderCard(ctx, "eff_sec", x, y, w, "Duration", s.effectSeconds + "s",
					s.effectSeconds, 30, 1800, clipTop, clipBot, mx, my,
					v -> s.effectSeconds = v, v -> s.effectSeconds = v);
		}
		y = drawSliderCard(ctx, "eff_amp", x, y, w, "Amplifier",
				"Tier " + EnchantFeature.toRoman(s.effectAmplifier + 1),
				s.effectAmplifier + 1, 1, 10, clipTop, clipBot, mx, my,
				v -> s.effectAmplifier = v - 1, v -> s.effectAmplifier = v - 1);

		int half = (w - 6) / 2;
		drawActionBtn(ctx, x, y, half, 18, "Cure Negative", 0xFF2E6B4E, clipTop, clipBot, mx, my,
				() -> sendAction("effect_clear_negative", new JsonObject()));
		drawActionBtn(ctx, x + half + 6, y, half, 18, "Clear All", 0xFF5A1D28, clipTop, clipBot, mx, my,
				() -> sendAction("effect_clear_all", new JsonObject()));
		y += 24;

		CrimsonTheme.drawSectionHeader(ctx, textRenderer, x, y, w, "EFFECTS");
		y += 16;
		for (int i = 0; i < EFFECTS.size(); i += 2) {
			for (int col = 0; col < 2 && (i + col) < EFFECTS.size(); col++) {
				NamedEntry eff = EFFECTS.get(i + col);
				int cx = x + col * (half + 6);
				drawActionBtn(ctx, cx, y, half, 19, eff.label() + " " + EnchantFeature.toRoman(s.effectAmplifier + 1),
						0xFF2A1822, clipTop, clipBot, mx, my, () -> {
							JsonObject o = new JsonObject();
							o.addProperty("id", eff.id());
							o.addProperty("seconds", s.effectSeconds);
							o.addProperty("amplifier", s.effectAmplifier);
							o.addProperty("infinite", s.effectInfinite);
							sendAction("effect_apply", o);
						});
			}
			y += 22;
		}
		return y;
	}

	// ==================== TAB 8: XP MANAGER ====================
	private int renderXpTab(DrawContext ctx, ClientStateSnapshot s, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		CrimsonTheme.drawCard(ctx, x, y, w, 28, false, CrimsonTheme.EMERALD);
		ctx.drawTextWithShadow(textRenderer, "Level: " + s.xpLevel, x + 8, y + 6, CrimsonTheme.EMERALD);
		ctx.drawTextWithShadow(textRenderer, "Total XP: " + s.xpTotal, x + 8, y + 16, CrimsonTheme.TEXT_SECONDARY);
		drawActionBtn(ctx, x + w - 78, y + 5, 72, 18, "Set Level", CrimsonTheme.CRIMSON, clipTop, clipBot, mx, my, () -> {
			try {
				int lv = Integer.parseInt(this.primaryInput.getText().trim());
				sendXp("set_level", lv);
			} catch (NumberFormatException e) {
				s.toastText = "Enter a valid number.";
				s.toastOk = false;
				s.toastExpireMs = System.currentTimeMillis() + 2500L;
			}
		});
		y += 34;

		CrimsonTheme.drawSectionHeader(ctx, textRenderer, x, y, w, "QUICK XP");
		y += 16;
		int third = (w - 8) / 3;
		drawActionBtn(ctx, x, y, third, 20, "+1", 0xFF245B42, clipTop, clipBot, mx, my, () -> sendXp("add_levels", 1));
		drawActionBtn(ctx, x + third + 4, y, third, 20, "+10", 0xFF245B42, clipTop, clipBot, mx, my, () -> sendXp("add_levels", 10));
		drawActionBtn(ctx, x + (third + 4) * 2, y, w - (third + 4) * 2, 20, "+50", CrimsonTheme.CRIMSON, clipTop, clipBot, mx, my, () -> sendXp("add_levels", 50));
		y += 24;
		drawActionBtn(ctx, x, y, third, 20, "+100", 0xFF7B2CBF, clipTop, clipBot, mx, my, () -> sendXp("add_levels", 100));
		drawActionBtn(ctx, x + third + 4, y, third, 20, "-10", 0xFF47202B, clipTop, clipBot, mx, my, () -> sendXp("add_levels", -10));
		drawActionBtn(ctx, x + (third + 4) * 2, y, w - (third + 4) * 2, 20, "Reset", 0xFF6B1D2A, clipTop, clipBot, mx, my, () -> sendXp("reset", 0));
		return y + 24;
	}

	// ==================== TAB 9: TELEPORT & LOCATOR ====================
	private int renderTeleportTab(DrawContext ctx, ClientStateSnapshot s, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		y = drawBackLocationCard(ctx, s, x, y, w, clipTop, clipBot, mx, my);

		String[] subLabels = {"Biomes", "Structures", "Players", "Coords"};
		int quarter = (w - 9) / 4;
		for (int i = 0; i < 4; i++) {
			final int sub = i;
			int bx = x + i * (quarter + 3);
			boolean hov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, bx, y, quarter, 17);
			CrimsonTheme.drawSubtleButton(ctx, textRenderer, bx, y, quarter, 17, subLabels[i], s.teleportSubTab == i, hov);
			addClippedClick(bx, y, quarter, 17, clipTop, clipBot, () -> {
				s.teleportSubTab = sub;
				this.contentScroll = 0;
				configureInputForActiveTab();
			});
		}
		y += 22;

		String q = this.searchQuery == null ? "" : this.searchQuery.trim().toLowerCase(Locale.ROOT);
		if (s.teleportSubTab == 0 || s.teleportSubTab == 1) {
			y = drawToggleCard(ctx, x, y, w, "Auto Teleport",
					s.locatorAutoTp, clipTop, clipBot, mx, my, () -> s.locatorAutoTp = !s.locatorAutoTp);

			List<NamedEntry> list = (s.teleportSubTab == 0) ? BIOMES : STRUCTURES;
			String act = (s.teleportSubTab == 0) ? "tp_biome" : "tp_structure";
			int half = (w - 6) / 2;
			List<NamedEntry> filtered = new ArrayList<>();
			for (NamedEntry e : list) {
				if (q.isEmpty() || e.label().toLowerCase(Locale.ROOT).contains(q) || e.id().contains(q)) {
					filtered.add(e);
				}
			}
			for (int i = 0; i < filtered.size(); i += 2) {
				for (int col = 0; col < 2 && (i + col) < filtered.size(); col++) {
					NamedEntry entry = filtered.get(i + col);
					int cx = x + col * (half + 6);
					drawActionBtn(ctx, cx, y, half, 19, trimToWidth(entry.label(), half - 8), 0xFF281620, clipTop, clipBot, mx, my, () -> {
						JsonObject o = new JsonObject();
						o.addProperty("id", entry.id());
						o.addProperty("autoTp", s.locatorAutoTp);
						sendAction(act, o);
					});
				}
				y += 22;
			}
		} else if (s.teleportSubTab == 2) {
			CrimsonTheme.drawSectionHeader(ctx, textRenderer, x, y, w, "PLAYERS · " + s.onlinePlayers.size());
			y += 16;
			for (String pName : s.onlinePlayers) {
				if (!q.isEmpty() && !pName.toLowerCase(Locale.ROOT).contains(q)) continue;
				boolean hov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, x, y, w, 20);
				CrimsonTheme.drawCard(ctx, x, y, w, 20, hov, CrimsonTheme.CYAN);
				ctx.drawTextWithShadow(textRenderer, pName, x + 8, y + 6, CrimsonTheme.TEXT_PRIMARY);
				drawActionBtn(ctx, x + w - 58, y + 2, 54, 16, "Teleport", CrimsonTheme.CRIMSON, clipTop, clipBot, mx, my, () -> {
					JsonObject o = new JsonObject();
					o.addProperty("target", pName);
					sendAction("tp_player", o);
				});
				y += 23;
			}
		} else {
			CrimsonTheme.drawSectionHeader(ctx, textRenderer, x, y, w, "DIMENSION");
			y += 16;
			String[][] dims = {
					{"minecraft:overworld", "Overworld"},
					{"minecraft:the_nether", "The Nether"},
					{"minecraft:the_end", "The End"}
			};
			int third = (w - 8) / 3;
			for (int i = 0; i < dims.length; i++) {
				String dId = dims[i][0];
				int dx = x + i * (third + 4);
				boolean hov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, dx, y, third, 18);
				CrimsonTheme.drawSubtleButton(ctx, textRenderer, dx, y, third, 18, dims[i][1], dId.equals(s.selectedCoordDim), hov);
				addClippedClick(dx, y, third, 18, clipTop, clipBot, () -> s.selectedCoordDim = dId);
			}
			y += 24;
			drawActionBtn(ctx, x, y, w, 22, "Teleport to X Y Z", CrimsonTheme.CRIMSON, clipTop, clipBot, mx, my, () -> {
				String[] parts = this.primaryInput.getText().trim().split("[\\s,]+");
				if (parts.length < 3) {
					s.toastText = "Enter X Y Z coordinates.";
					s.toastOk = false;
					s.toastExpireMs = System.currentTimeMillis() + 2800L;
					return;
				}
				try {
					JsonObject o = new JsonObject();
					o.addProperty("dimension", s.selectedCoordDim);
					o.addProperty("x", Double.parseDouble(parts[0]));
					o.addProperty("y", Double.parseDouble(parts[1]));
					o.addProperty("z", Double.parseDouble(parts[2]));
					sendAction("tp_coords", o);
				} catch (NumberFormatException e) {
					s.toastText = "Invalid coordinates!";
					s.toastOk = false;
					s.toastExpireMs = System.currentTimeMillis() + 2600L;
				}
			});
			y += 26;
		}
		return y;
	}

	// ==================== TAB 10: WAYPOINTS ====================
	private int renderWaypointsTab(DrawContext ctx, ClientStateSnapshot s, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		y = drawBackLocationCard(ctx, s, x, y, w, clipTop, clipBot, mx, my);

		CrimsonTheme.drawCard(ctx, x, y, w, 26, false, s.selectedWaypointColor);
		ctx.drawTextWithShadow(textRenderer, "Color:", x + 7, y + 9, CrimsonTheme.TEXT_SECONDARY);
		int swX = x + 42;
		for (int color : WAYPOINT_COLORS) {
			boolean selCol = (s.selectedWaypointColor == color);
			CrimsonTheme.drawRoundedRect(ctx, swX, y + 6, 13, 13, 3.0F, color);
			CrimsonTheme.drawRoundedOutline(ctx, swX, y + 6, 13, 13, 3.0F, selCol ? 0.85F : 0.5F,
					selCol ? 0xFFFFFFFF : CrimsonTheme.BORDER_SUBTLE);
			addClippedClick(swX, y + 6, 13, 13, clipTop, clipBot, () -> s.selectedWaypointColor = color);
			swX += 16;
		}
		drawActionBtn(ctx, x + w - 74, y + 4, 70, 18, "+ Save", CrimsonTheme.CRIMSON, clipTop, clipBot, mx, my, () -> {
			if (this.client != null) {
				// Open the dedicated waypoint-name prompt so players can type a custom name & pick a color
				this.client.setScreen(new WaypointNameScreen(this));
			}
		});
		y += 30;

		int wpHalf = (w - 6) / 2;
		boolean hovBeacon = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, x, y, wpHalf, 17);
		boolean hovDeath = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, x + wpHalf + 6, y, w - wpHalf - 6, 17);
		CrimsonTheme.drawSubtleButton(ctx, textRenderer, x, y, wpHalf, 17,
				"3D Markers: " + (s.waypointBeacons ? "ON" : "OFF"), s.waypointBeacons, hovBeacon);
		CrimsonTheme.drawSubtleButton(ctx, textRenderer, x + wpHalf + 6, y, w - wpHalf - 6, 17,
				"Death Pin: " + (s.autoDeathWaypoint ? "ON" : "OFF"), s.autoDeathWaypoint, hovDeath);
		addClippedClick(x, y, wpHalf, 17, clipTop, clipBot,
				() -> sendAction("waypoint_toggle_beacons", new JsonObject()));
		addClippedClick(x + wpHalf + 6, y, w - wpHalf - 6, 17, clipTop, clipBot,
				() -> sendAction("waypoint_toggle_death_pin", new JsonObject()));
		y += 23;

		CrimsonTheme.drawSectionHeader(ctx, textRenderer, x, y, w, "WAYPOINTS · " + s.waypoints.size());
		y += 16;
		for (ClientStateSnapshot.WaypointItem wp : s.waypoints) {
			boolean hov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, x, y, w, 24);
			CrimsonTheme.drawCard(ctx, x, y, w, 24, hov, wp.color);
			ctx.drawTextWithShadow(textRenderer, trimToWidth(wp.name, w - 98), x + 8, y + 4, CrimsonTheme.TEXT_PRIMARY);
			String sub = wp.dimension.replace("minecraft:", "") + " · " + (int) wp.x + ", " + (int) wp.y + ", " + (int) wp.z;
			ctx.drawTextWithShadow(textRenderer, sub, x + 8, y + 14, CrimsonTheme.TEXT_MUTED);

			drawActionBtn(ctx, x + w - 22, y + 4, 18, 16, "✕", 0xFF5A1D28, clipTop, clipBot, mx, my, () -> {
				JsonObject o = new JsonObject();
				o.addProperty("id", wp.id);
				sendAction("waypoint_delete", o);
			});
			drawActionBtn(ctx, x + w - 68, y + 4, 42, 16, "Warp", CrimsonTheme.CRIMSON, clipTop, clipBot, mx, my, () -> {
				JsonObject o = new JsonObject();
				o.addProperty("id", wp.id);
				sendAction("waypoint_tp", o);
			});
			y += 27;
		}
		return y;
	}

	// ==================== TAB 13: COMMAND CONSOLE & GAMEMODE SWITCHER ====================
	private int renderConsoleTab(DrawContext ctx, ClientStateSnapshot s, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		drawActionBtn(ctx, x, y, w, 19, "Run Command", CrimsonTheme.CRIMSON, clipTop, clipBot, mx, my, () -> {
			JsonObject o = new JsonObject();
			o.addProperty("command", this.primaryInput.getText().trim());
			sendAction("console_run", o);
		});
		y += 25;

		String activeGmLabel = formatIdLabel(s.gameMode == null || s.gameMode.isEmpty() ? "survival" : s.gameMode);
		CrimsonTheme.drawSectionHeader(ctx, textRenderer, x, y, w, "GAMEMODE · " + activeGmLabel.toUpperCase(Locale.ROOT));
		y += 16;

		int third = (w - 8) / 3;
		drawGameModeBtn(ctx, s, x, y, third, 20, "Creative", "creative", 0xFF7B2D9E, clipTop, clipBot, mx, my);
		drawGameModeBtn(ctx, s, x + third + 4, y, third, 20, "Survival", "survival", 0xFF1F7D50, clipTop, clipBot, mx, my);
		drawGameModeBtn(ctx, s, x + (third + 4) * 2, y, w - (third + 4) * 2, 20, "Hardcore", "hardcore", CrimsonTheme.CRIMSON, clipTop, clipBot, mx, my);
		y += 23;

		int half = (w - 6) / 2;
		drawGameModeBtn(ctx, s, x, y, half, 20, "Spectator", "spectator", 0xFF236685, clipTop, clipBot, mx, my);
		drawGameModeBtn(ctx, s, x + half + 6, y, w - half - 6, 20, "Adventure", "adventure", 0xFF8F571B, clipTop, clipBot, mx, my);
		y += 26;

		CrimsonTheme.drawSectionHeader(ctx, textRenderer, x, y, w, "WORLD");
		y += 16;
		drawActionBtn(ctx, x, y, third, 18, "Day", 0xFF2D5B88, clipTop, clipBot, mx, my, () -> sendQuick("day"));
		drawActionBtn(ctx, x + third + 4, y, third, 18, "Night", 0xFF29224F, clipTop, clipBot, mx, my, () -> sendQuick("night"));
		drawActionBtn(ctx, x + (third + 4) * 2, y, w - (third + 4) * 2, 18, "Heal & Feed", 0xFF245B42, clipTop, clipBot, mx, my, () -> sendQuick("heal_feed"));
		y += 21;
		drawActionBtn(ctx, x, y, third, 18, "Clear Sky", 0xFF2D5B88, clipTop, clipBot, mx, my, () -> sendQuick("weather_clear"));
		drawActionBtn(ctx, x + third + 4, y, third, 18, "Thunder", 0xFF47335E, clipTop, clipBot, mx, my, () -> sendQuick("weather_thunder"));
		drawActionBtn(ctx, x + (third + 4) * 2, y, w - (third + 4) * 2, 18, "Clear Drops", 0xFF6B2D1D, clipTop, clipBot, mx, my, () -> sendQuick("clear_lag"));
		y += 25;

		CrimsonTheme.drawSectionHeader(ctx, textRenderer, x, y, w, "GAMERULES");
		y += 16;
		String[][] rules = {
				{"keepInventory", "Keep Inventory"},
				{"mobGriefing", "Mob Griefing"},
				{"daylightCycle", "Daylight Cycle"},
				{"weatherCycle", "Weather Cycle"},
				{"immediateRespawn", "Immediate Respawn"},
				{"pvp", "Player vs Player"}
		};
		for (String[] rule : rules) {
			String key = rule[0];
			boolean val = Boolean.TRUE.equals(s.gamerules.getOrDefault(key, false));
			y = drawToggleCard(ctx, x, y, w, rule[1], val, clipTop, clipBot, mx, my, () -> {
				JsonObject o = new JsonObject();
				o.addProperty("rule", key);
				sendAction("console_gamerule", o);
			});
		}
		return y;
	}

	// ==================== TAB 15: WHEEL OF ADAPTATION & HEAD SUB-SLOT ====================
	private int renderAdaptationTab(DrawContext ctx, ClientStateSnapshot s, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		MinecraftClient mc = MinecraftClient.getInstance();
		int localId = (mc.player != null) ? mc.player.getId() : -1;
		WheelClientController.ComputedPose pose = (localId >= 0)
				? WheelClientController.computePose(localId)
				: new WheelClientController.ComputedPose(s.wheelEquipped, s.adaptationMode, 0, 0, 0, 0, 0, 1.0F);

		// 1. Hero Head Sub-Slot & Wheel Status Card
		int heroH = 44;
		CrimsonTheme.drawCard(ctx, x, y, w, heroH, false, s.wheelEquipped ? CrimsonTheme.GOLD : CrimsonTheme.BORDER_SUBTLE);

		int slotX = x + 8;
		int slotY = y + 8;
		boolean slotHov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, slotX, slotY, 28, 28);
		drawModernSlotBox(ctx, slotX, slotY, 28, 28, s.wheelEquipped, slotHov, CrimsonTheme.GOLD);
		if (s.wheelEquipped && pose.glowIntensity() > 0.1F) {
			int ga = Math.min(95, Math.round(pose.glowIntensity() * 95.0F));
			CrimsonTheme.drawCircle(ctx, slotX + 14.0F, slotY + 14.0F, 12.0F, CrimsonTheme.withAlpha(CrimsonTheme.GOLD, ga));
		}
		ItemStack wheelStack = new ItemStack(VoidItems.WHEEL_OF_ADAPTATION);
		ctx.drawItem(wheelStack, slotX + 6, slotY + 6);
		if (slotHov) {
			this.hoveredTooltipStack = wheelStack;
		}
		addClippedClick(slotX, slotY, 28, 28, clipTop, clipBot, () -> sendAction("wheel_toggle_equip", new JsonObject()));

		int claimW = 66;
		int equipW = 64;
		int rightBtnsW = claimW + equipW + 6;
		int btnBaseX = x + w - rightBtnsW - 6;

		String invKey = VoidModClient.getInventoryKeyLabel();
		String statusTitle = s.wheelEquipped ? "☼ EQUIPPED" : "UNEQUIPPED";
		ctx.drawTextWithShadow(this.textRenderer, trimToWidth(statusTitle, Math.max(40, btnBaseX - (slotX + 36))),
				slotX + 34, y + 8, s.wheelEquipped ? CrimsonTheme.GOLD : CrimsonTheme.TEXT_SECONDARY);

		long adaptedCount = s.adaptations.stream().filter(a -> a.adapted).count();
		long evolvedCount = s.adaptations.stream().filter(a -> a.evolved).count();
		String subStats = "Slots: " + s.adaptations.size() + "/" + s.adaptationMaxSlots
				+ " · Adapted: " + adaptedCount
				+ (evolvedCount > 0 ? (" · ★" + evolvedCount) : "");
		ctx.drawTextWithShadow(this.textRenderer, trimToWidth(subStats, Math.max(40, btnBaseX - (slotX + 36))),
				slotX + 34, y + 20, CrimsonTheme.TEXT_MUTED);
		ctx.drawTextWithShadow(this.textRenderer, trimToWidth("Helmet Sub-Slot [" + invKey + "]", Math.max(40, btnBaseX - (slotX + 36))),
				slotX + 34, y + 30, CrimsonTheme.withAlpha(CrimsonTheme.TEXT_MUTED, 190));

		drawActionBtn(ctx, btnBaseX, y + 13, equipW, 18,
				s.wheelEquipped ? "Unequip" : "Equip",
				s.wheelEquipped ? 0xFF7D5A18 : 0xFF1F7A4C,
				clipTop, clipBot, mx, my,
				() -> sendAction("wheel_toggle_equip", new JsonObject()));
		drawActionBtn(ctx, btnBaseX + equipW + 6, y + 13, claimW, 18,
				"+ Give Wheel", 0xFF8C5319,
				clipTop, clipBot, mx, my,
				() -> sendAction("wheel_claim_item", new JsonObject()));
		y += heroH + 6;

		// 2. Three-Mode Selector (Defense / Balance / Attack)
		CrimsonTheme.drawSectionHeader(ctx, this.textRenderer, x, y, w, "STANCE");
		y += 16;
		int gap = 4;
		int modeW = (w - gap * 2) / 3;
		String[] modeLabels = {"🛡 Defense", "⚖ Balance", "⚔ Attack"};
		int[] modeColors = {0xFF38C9FF, CrimsonTheme.GOLD, CrimsonTheme.CRIMSON_BRIGHT};
		for (int m = 0; m < 3; m++) {
			final int modeVal = m;
			int mxBox = x + m * (modeW + gap);
			int curW = (m == 2) ? (x + w - mxBox) : modeW;
			boolean sel = (s.adaptationMode == m);
			boolean hov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, mxBox, y, curW, 19);
			int bg = sel ? CrimsonTheme.withAlpha(modeColors[m], 58) : (hov ? CrimsonTheme.BG_CARD_HOVER : CrimsonTheme.BG_CARD);
			int brd = sel ? modeColors[m] : (hov ? CrimsonTheme.BORDER_HOVER : CrimsonTheme.BORDER_SUBTLE);
			CrimsonTheme.drawRoundedRect(ctx, mxBox, y, curW, 19, 4.5F, bg);
			CrimsonTheme.drawRoundedOutline(ctx, mxBox, y, curW, 19, 4.5F, sel ? 0.85F : 0.5F, brd);
			String ml = trimToWidth(modeLabels[m], curW - 8);
			ctx.drawTextWithShadow(this.textRenderer, ml,
					mxBox + (curW - this.textRenderer.getWidth(ml)) / 2, y + 6,
					sel ? modeColors[m] : CrimsonTheme.TEXT_SECONDARY);
			addClippedClick(mxBox, y, curW, 19, clipTop, clipBot, () -> {
				s.adaptationMode = modeVal;
				sendIntAction("wheel_set_mode", modeVal);
			});
		}
		y += 23;

		String modeDesc = switch (s.adaptationMode) {
			case AdaptationFeature.MODE_DEFENSE -> "-40% DMG · No Knockback · +3 Hearts";
			case AdaptationFeature.MODE_ATTACK -> "+30% Melee DMG · Speed I · Fast Pierce";
			default -> "1.0x Adapt Speed · Tier II Counter · Pierce";
		};
		ctx.drawTextWithShadow(this.textRenderer, trimToWidth(modeDesc, w - 4), x + 2, y, CrimsonTheme.TEXT_MUTED);
		y += 13;

		// 3. Wheel Rules & Slot Capacity
		CrimsonTheme.drawSectionHeader(ctx, this.textRenderer, x, y, w, "SETTINGS");
		y += 16;
		y = drawToggleCard(ctx, x, y, w, "Keep on Death",
				s.wheelKeepOnDeath, clipTop, clipBot, mx, my,
				() -> sendAction("wheel_toggle_keep_death", new JsonObject()));

		String undyingTitle = s.wheelUndyingCooldownLeft > 0
				? ("Undying Spin · " + s.wheelUndyingCooldownLeft + "s")
				: "Undying Spin";
		y = drawToggleCard(ctx, x, y, w, undyingTitle,
				s.wheelUndyingEnabled, clipTop, clipBot, mx, my,
				() -> sendAction("wheel_toggle_undying", new JsonObject()));

		y = drawSliderCard(ctx, "wheel_slots", x, y, w,
				"Max Slots",
				s.adaptationMaxSlots + "",
				s.adaptationMaxSlots, 4, 24, clipTop, clipBot, mx, my,
				v -> s.adaptationMaxSlots = v,
				v -> sendIntAction("wheel_set_max_slots", v));

		// 4. Phenomenon Registry & Sub-Filter Bar
		int clearW = 64;
		CrimsonTheme.drawSectionHeader(ctx, this.textRenderer, x, y + 2, w - clearW - 6,
				"ADAPTATIONS · " + (s.adaptations.size() + s.attackAdaptations.size()));
		drawActionBtn(ctx, x + w - clearW, y, clearW, 15, "Clear", 0xFF6E2232,
				clipTop, clipBot, mx, my, () -> sendAction("wheel_clear_unlocked", new JsonObject()));
		y += 19;

		String[] filters = {"All", "Adapted", "Active", "Pierce · " + s.attackAdaptations.size()};
		int fGap = 4;
		int fW = (w - fGap * 3) / 4;
		for (int fi = 0; fi < filters.length; fi++) {
			final int fIdx = fi;
			int fx = x + fi * (fW + fGap);
			int curFw = (fi == filters.length - 1) ? (x + w - fx) : fW;
			boolean sel = (s.adaptationSubFilter == fi);
			boolean hov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, fx, y, curFw, 16);
			CrimsonTheme.drawSubtleButton(ctx, this.textRenderer, fx, y, curFw, 16, trimToWidth(filters[fi], curFw - 6), sel, hov);
			addClippedClick(fx, y, curFw, 16, clipTop, clipBot, () -> {
				s.adaptationSubFilter = fIdx;
				this.contentScroll = 0;
				this.targetContentScroll = 0;
			});
		}
		y += 20;

		String q = (this.searchQuery == null) ? "" : this.searchQuery.trim().toLowerCase(Locale.ROOT);
		int renderedRows = 0;

		// Defensive / Universal Phenomena rows
		if (s.adaptationSubFilter != 3) {
			for (ClientStateSnapshot.AdaptationItem item : s.adaptations) {
				if (s.adaptationSubFilter == 1 && !item.adapted) continue;
				if (s.adaptationSubFilter == 2 && item.adapted) continue;
				if (!q.isEmpty() && !item.label.toLowerCase(Locale.ROOT).contains(q)
						&& !item.key.toLowerCase(Locale.ROOT).contains(q)
						&& !item.tierName.toLowerCase(Locale.ROOT).contains(q)) {
					continue;
				}
				y = renderAdaptationEntryRow(ctx, item, x, y, w, clipTop, clipBot, mx, my);
				renderedRows++;
			}
		}

		// Offensive Attack Pierce rows
		if (s.adaptationSubFilter == 0 || s.adaptationSubFilter == 3) {
			for (ClientStateSnapshot.AttackAdaptItem atk : s.attackAdaptations) {
				if (!q.isEmpty() && !atk.label.toLowerCase(Locale.ROOT).contains(q)
						&& !atk.key.toLowerCase(Locale.ROOT).contains(q)) {
					continue;
				}
				y = renderAttackPierceEntryRow(ctx, s, atk, x, y, w, clipTop, clipBot, mx, my);
				renderedRows++;
			}
		}

		if (renderedRows == 0) {
			CrimsonTheme.drawCard(ctx, x, y, w, 30, false, 0);
			String emptyMsg = s.wheelEquipped
					? "No adaptations recorded yet."
					: ("Equip via Inventory [" + invKey + "] or click Equip.");
			ctx.drawTextWithShadow(this.textRenderer, trimToWidth(emptyMsg, w - 16), x + 8, y + 11, CrimsonTheme.TEXT_MUTED);
			y += 34;
		}

		return y;
	}

	private int renderAdaptationEntryRow(
			DrawContext ctx,
			ClientStateSnapshot.AdaptationItem item,
			int x,
			int y,
			int w,
			int clipTop,
			int clipBot,
			int mx,
			int my
	) {
		int rowH = 32;
		boolean hov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, x, y, w, rowH);
		int accent = item.evolved ? CrimsonTheme.AMETHYST : (item.adapted ? CrimsonTheme.GOLD : 0xFF38C9FF);
		CrimsonTheme.drawCard(ctx, x, y, w, rowH, hov, item.locked ? CrimsonTheme.GOLD : (item.adapted ? accent : 0));

		String catTag = switch (item.category) {
			case "proj" -> "PROJ";
			case "effect" -> "BUFF/FX";
			case "env" -> "DMG";
			default -> "MOB";
		};
		int catW = this.textRenderer.getWidth(catTag) + 8;
		CrimsonTheme.drawBadge(ctx, this.textRenderer, x + 6, y + 5, catTag,
				CrimsonTheme.withAlpha(accent, 42), accent, accent);

		int btnRightStart = x + w - 44;
		String title = item.label + " · " + item.tierName;
		ctx.drawTextWithShadow(this.textRenderer,
				trimToWidth(title, Math.max(36, btnRightStart - (x + 10 + catW))),
				x + 10 + catW, y + 6,
				item.adapted ? CrimsonTheme.TEXT_PRIMARY : CrimsonTheme.TEXT_SECONDARY);

		// Lock button & Forget button
		boolean lockHov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, x + w - 40, y + 4, 17, 15);
		CrimsonTheme.drawSubtleButton(ctx, this.textRenderer, x + w - 40, y + 4, 17, 15,
				item.locked ? "🔒" : "🔓", item.locked, lockHov);
		final String entryKey = item.key;
		addClippedClick(x + w - 40, y + 4, 17, 15, clipTop, clipBot, () -> {
			JsonObject o = new JsonObject();
			o.addProperty("key", entryKey);
			o.addProperty("attack", false);
			sendAction("wheel_toggle_lock", o);
		});

		boolean delHov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, x + w - 21, y + 4, 16, 15);
		CrimsonTheme.drawSubtleButton(ctx, this.textRenderer, x + w - 21, y + 4, 16, 15, "✕", false, delHov);
		addClippedClick(x + w - 21, y + 4, 16, 15, clipTop, clipBot, () -> {
			JsonObject o = new JsonObject();
			o.addProperty("key", entryKey);
			o.addProperty("attack", false);
			sendAction("wheel_forget_entry", o);
		});

		// Progress bar & status text (combines completed spins + live pending points toward next spin!)
		float subTurn = (float) Math.min(1.0, item.points / Math.max(1.0, item.needPoints));
		float subEvo = (float) Math.min(1.0, item.evoPoints / Math.max(1.0, item.needEvoPoints));
		float ratio = item.evolved
				? 1.0F
				: (item.adapted
						? Math.min(1.0F, (item.evoTurns + subEvo) / Math.max(1, item.evoNeeded))
						: Math.min(1.0F, (item.turns + subTurn) / Math.max(1, item.needed)));
		String stateText;
		if (item.evolved) {
			stateText = "★ TIER II · Nullify + Counter";
		} else if (item.adapted) {
			stateText = "ADAPTED · Evo " + item.evoTurns + "/" + item.evoNeeded;
		} else {
			int mitPct = Math.round(((float) item.turns / Math.max(1, item.needed)) * 100.0F);
			String tagState = item.spinning ? "☼ Spinning" : (item.active ? "Active" : "Paused");
			stateText = tagState + " " + item.turns + "/" + item.needed
					+ (mitPct > 0 ? (" · -" + mitPct + "% DMG") : "");
		}

		int barX = x + 6;
		int barY = y + 22;
		int barW = Math.max(40, Math.min(96, w / 3));
		CrimsonTheme.drawRoundedRect(ctx, barX, barY, barW, 4.5F, 2.0F, CrimsonTheme.BG_INPUT);
		if (ratio > 0.01F) {
			CrimsonTheme.drawRoundedRect(ctx, barX, barY, Math.max(4.0F, barW * ratio), 4.5F, 2.0F, accent);
		}
		ctx.drawTextWithShadow(this.textRenderer,
				trimToWidth(stateText, w - barW - 18),
				barX + barW + 6, y + 20,
				item.evolved ? CrimsonTheme.AMETHYST : (item.adapted ? CrimsonTheme.GOLD : CrimsonTheme.TEXT_MUTED));

		return y + rowH + 4;
	}

	private int renderAttackPierceEntryRow(
			DrawContext ctx,
			ClientStateSnapshot s,
			ClientStateSnapshot.AttackAdaptItem atk,
			int x,
			int y,
			int w,
			int clipTop,
			int clipBot,
			int mx,
			int my
	) {
		int rowH = 30;
		boolean hov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, x, y, w, rowH);
		int accent = CrimsonTheme.CRIMSON_BRIGHT;
		CrimsonTheme.drawCard(ctx, x, y, w, rowH, hov, atk.locked ? CrimsonTheme.GOLD : 0);

		String tag = "PIERCE";
		int tagW = this.textRenderer.getWidth(tag) + 8;
		CrimsonTheme.drawBadge(ctx, this.textRenderer, x + 6, y + 5, tag,
				CrimsonTheme.withAlpha(accent, 44), accent, accent);

		ctx.drawTextWithShadow(this.textRenderer,
				trimToWidth(atk.label, Math.max(36, (x + w - 44) - (x + 10 + tagW))),
				x + 10 + tagW, y + 6, CrimsonTheme.TEXT_PRIMARY);

		final String atkKey = atk.key;
		boolean lockHov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, x + w - 40, y + 4, 17, 15);
		CrimsonTheme.drawSubtleButton(ctx, this.textRenderer, x + w - 40, y + 4, 17, 15,
				atk.locked ? "🔒" : "🔓", atk.locked, lockHov);
		addClippedClick(x + w - 40, y + 4, 17, 15, clipTop, clipBot, () -> {
			JsonObject o = new JsonObject();
			o.addProperty("key", atkKey);
			o.addProperty("attack", true);
			sendAction("wheel_toggle_lock", o);
		});

		boolean delHov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, x + w - 21, y + 4, 16, 15);
		CrimsonTheme.drawSubtleButton(ctx, this.textRenderer, x + w - 21, y + 4, 16, 15, "✕", false, delHov);
		addClippedClick(x + w - 21, y + 4, 16, 15, clipTop, clipBot, () -> {
			JsonObject o = new JsonObject();
			o.addProperty("key", atkKey);
			o.addProperty("attack", true);
			sendAction("wheel_forget_entry", o);
		});

		int needed = Math.max(1, atk.needed);
		float ratio = Math.min(1.0F, (atk.turns + (atk.subHits / 4.0F)) / needed);
		int bonusPct = Math.round(Math.min(1.0F, (float) atk.turns / needed) * 30.0F);
		int woundPct = Math.round(Math.min(1.0F, (float) atk.turns / needed) * 75.0F);
		int barX = x + 6;
		int barY = y + 21;
		int barW = Math.max(40, Math.min(96, w / 3));
		CrimsonTheme.drawRoundedRect(ctx, barX, barY, barW, 4.5F, 2.0F, CrimsonTheme.BG_INPUT);
		if (ratio > 0.01F) {
			CrimsonTheme.drawRoundedRect(ctx, barX, barY, Math.max(4.0F, barW * ratio), 4.5F, 2.0F, accent);
		}
		String pierceLabel = (atk.turns >= needed)
				? "MAX · +30% DMG · Armor Pierce"
				: (atk.turns + "/" + needed + " · +" + bonusPct + "% DMG · -" + woundPct + "% Heal");
		ctx.drawTextWithShadow(this.textRenderer, trimToWidth(pierceLabel, w - barW - 18),
				barX + barW + 6, y + 19, (atk.turns >= needed) ? CrimsonTheme.GOLD : CrimsonTheme.TEXT_SECONDARY);

		return y + rowH + 4;
	}

	// ==================== TAB 16: HUNTER SYSTEM QUEST ====================
	private int renderSystemQuestTab(DrawContext ctx, ClientStateSnapshot s, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		String sysKey = VoidModClient.getKeyLabel(VoidModClient.systemQuestKey, "J");
		String ariseKey = VoidModClient.getKeyLabel(VoidModClient.shadowAriseKey, "Z");
		String skillKey = VoidModClient.getKeyLabel(VoidModClient.hunterSkillKey, "X");
		int rankIdx = SystemQuestFeature.getRankIndex(s.systemLevel);
		String rankCode = SystemQuestFeature.RANK_CODES[rankIdx];
		String rankTitle = SystemQuestFeature.RANK_TITLES[rankIdx];

		int heroH = 60;
		int heroAccent = s.systemMasterEnabled
				? SystemQuestClientController.HOLO_CYAN_NEON
				: SystemQuestClientController.HOLO_TEXT_MUTED;
		SystemQuestClientController.drawHologramCard(ctx, x, y, w, heroH, heroAccent, false);
		ctx.drawTexture(RenderPipelines.GUI_TEXTURED, icon("system_quest"), x + 8, y + 12, 0.0F, 0.0F, 34, 34, 64, 64, 64, 64);

		int tx = x + 48;
		ctx.drawTextWithShadow(this.textRenderer,
				s.systemMasterEnabled
						? ("[ ! ] SYSTEM · " + rankCode + " · Lv." + s.systemLevel)
						: "[ SYSTEM OFF ]",
				tx, y + 8, heroAccent);
		String line2;
		if (!s.systemMasterEnabled) {
			line2 = "Disabled — Pure Vanilla gameplay.";
		} else if (s.systemAwakened) {
			line2 = rankTitle + " · " + s.systemCoins + "G · Shadows " + s.shadowArmy.size() + "/" + s.maxShadows + " · " + s.systemStatPoints + " SP";
		} else {
			line2 = "Dormant — Awakens automatically during play.";
		}
		ctx.drawTextWithShadow(this.textRenderer, trimToWidth(line2, w - 56), tx, y + 22, SystemQuestClientController.HOLO_TEXT_WHITE);
		ctx.drawTextWithShadow(this.textRenderer,
				"Keys: [" + sysKey + "] System  ·  [" + ariseKey + "] Arise  ·  [" + skillKey + "] Skill",
				tx, y + 37, SystemQuestClientController.HOLO_TEXT_MUTED);
		y += heroH + 8;

		CrimsonTheme.drawSectionHeader(ctx, this.textRenderer, x, y, w, "SYSTEM SWITCH");
		y += 18;
		y = drawToggleCard(ctx, x, y, w, "Enable System Quest",
				s.systemMasterEnabled, clipTop, clipBot, mx, my,
				() -> sendAction("system_toggle_master", new JsonObject()));
		y += 4;

		int openH = 24;
		boolean canOpenWindow = s.systemMasterEnabled && s.systemAwakened;
		boolean hovOpen = canOpenWindow && inClip(mx, my, clipTop, clipBot) && inRect(mx, my, x, y, w, openH);
		String openLbl = !s.systemMasterEnabled
				? "[ SYSTEM OFF ]"
				: (s.systemAwakened
						? ("[ ! ] OPEN 3D SYSTEM  [" + sysKey + "]")
						: "[ AWAITING AWAKENING ]");
		SystemQuestClientController.drawHologramButton(ctx, this.textRenderer, x, y, w, openH,
				openLbl, SystemQuestClientController.HOLO_CYAN_NEON, hovOpen, canOpenWindow);
		if (canOpenWindow && inClip(mx, my, clipTop, clipBot)) {
			int fy = Math.max(y, clipTop);
			int fh = Math.min(y + openH, clipBot) - fy;
			if (fh > 0) {
				this.clickZones.add(new ClickZone(x, fy, w, fh, () -> {
					if (this.client != null) {
						this.client.getSoundManager().play(PositionedSoundInstance.ui(SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, 1.32F));
						this.client.setScreen(new SystemQuestScreen());
					}
				}));
			}
		}
		y += openH + 10;

		if (s.systemMasterEnabled) {
			CrimsonTheme.drawSectionHeader(ctx, this.textRenderer, x, y, w, "OPTIONS");
			y += 18;
			if (s.systemAwakened) {
				y = drawToggleCard(ctx, x, y, w, "Active Buffs & Quests",
						s.systemEnabled, clipTop, clipBot, mx, my,
						() -> sendAction("system_toggle_enabled", new JsonObject()));
			}
			y = drawToggleCard(ctx, x, y, w, "Daily Penalty Trial",
					s.systemPenaltyEnabled, clipTop, clipBot, mx, my,
					() -> sendAction("system_toggle_penalty", new JsonObject()));
			y = drawToggleCard(ctx, x, y, w, "3D Quest Pin",
					s.systemPinHud, clipTop, clipBot, mx, my,
					() -> sendAction("system_toggle_pin_hud", new JsonObject()));
		}

		return y + 6;
	}

	// ==================== TAB 17: HOUSE BUILDER ====================
	private int renderHouseBuilderTab(DrawContext ctx, ClientStateSnapshot s, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		CrimsonTheme.drawSectionHeader(ctx, textRenderer, x, y, w, "HOUSE BUILDER");
		y += 18;

		HouseBuilderCatalog.StructureEntry entry = HouseBuilderCatalog.getById(s.builderStructureId);
		String curName = entry != null ? entry.nameEn : s.builderStructureId;
		String curMeta = entry != null
				? (entry.sizeX + "x" + entry.sizeY + "x" + entry.sizeZ + " · " + HouseBuilderCatalog.size() + " Structures")
				: (HouseBuilderCatalog.size() + " Structures");

		int heroH = 44;
		CrimsonTheme.drawCard(ctx, x, y, w, heroH, false, 0xFF38E8B0);
		ItemStack wandStack = new ItemStack(VoidItems.BUILDER_WAND);
		ctx.drawItem(wandStack, x + 10, y + 14);
		ctx.drawTextWithShadow(textRenderer, trimToWidth(curName, w - 40), x + 34, y + 9, CrimsonTheme.TEXT_PRIMARY);
		ctx.drawTextWithShadow(textRenderer, trimToWidth(curMeta, w - 40), x + 34, y + 20, CrimsonTheme.TEXT_SECONDARY);
		String srcSummary = s.builderConsumeInventory ? "Mode: Bag Blocks" : "Mode: Free Blocks";
		ctx.drawTextWithShadow(textRenderer, srcSummary, x + 34, y + 31, s.builderConsumeInventory ? CrimsonTheme.GOLD : CrimsonTheme.EMERALD);
		y += heroH + 6;

		int half = (w - 6) / 2;
		drawActionBtn(ctx, x, y, half, 20, "Builder Studio", 0xFF19A96B, clipTop, clipBot, mx, my, () -> {
			s.builderInspectMode = false;
			if (this.client != null) {
				this.client.setScreen(new BuilderWandScreen());
			}
		});
		drawActionBtn(ctx, x + half + 6, y, w - half - 6, 20, "+ Builder Wand", 0xFF1F7EA8, clipTop, clipBot, mx, my,
				() -> sendAction("builder_claim_wand", new JsonObject()));
		y += 23;

		drawActionBtn(ctx, x, y, half, 20, "Blueprint Scanner", 0xFF0E7490, clipTop, clipBot, mx, my, () -> {
			if (this.client != null) {
				this.client.setScreen(new BlueprintScannerScreen());
			}
		});
		drawActionBtn(ctx, x + half + 6, y, w - half - 6, 20, "+ Scanner", 0xFF6D28D9, clipTop, clipBot, mx, my,
				() -> sendAction("builder_claim_scanner", new JsonObject()));
		y += 26;

		CrimsonTheme.drawSectionHeader(ctx, textRenderer, x, y, w, "OPTIONS");
		y += 18;
		y = drawToggleCard(ctx, x, y, w, "Use Bag Blocks",
				s.builderConsumeInventory, clipTop, clipBot, mx, my,
				() -> sendAction("builder_toggle_source", new JsonObject()));
		y = drawToggleCard(ctx, x, y, w, "Auto-Foundation",
				s.builderAutoFoundation, clipTop, clipBot, mx, my,
				() -> sendAction("builder_toggle_foundation", new JsonObject()));
		y = drawToggleCard(ctx, x, y, w, "Pull Backpack & Chests",
				s.builderPullContainers, clipTop, clipBot, mx, my,
				() -> sendAction("builder_toggle_pull_containers", new JsonObject()));
		y = drawToggleCard(ctx, x, y, w, "Build Particles",
				s.builderParticles, clipTop, clipBot, mx, my,
				() -> sendAction("builder_toggle_particles", new JsonObject()));
		y = drawToggleCard(ctx, x, y, w, "Clear Air",
				s.builderClearAir, clipTop, clipBot, mx, my,
				() -> sendAction("builder_toggle_clear_air", new JsonObject()));

		String spdBadge = s.builderSpeed >= 6 ? "Instant" : ("Lv." + s.builderSpeed);
		y = drawSliderCard(ctx, "builder_spd", x, y, w, "Build Speed", spdBadge,
				s.builderSpeed, 1, 6, clipTop, clipBot, mx, my,
				v -> s.builderSpeed = v,
				v -> sendIntAction("builder_set_speed", v));

		y += 2;
		drawActionBtn(ctx, x, y, half, 19, "Snap Preview", CrimsonTheme.CRIMSON, clipTop, clipBot, mx, my,
				() -> sendAction("builder_snap_here", new JsonObject()));
		String undoTxt = s.builderUndoCount > 0 ? ("Undo (" + s.builderUndoCount + ")") : "Undo";
		drawActionBtn(ctx, x + half + 6, y, w - half - 6, 19, undoTxt, 0xFF3A2029, clipTop, clipBot, mx, my,
				() -> sendAction("builder_undo", new JsonObject()));
		return y + 24;
	}

	// ==================== TAB 18: VOID BACKPACK ====================
	private int renderVoidBackpackTab(DrawContext ctx, ClientStateSnapshot s, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		CrimsonTheme.drawSectionHeader(ctx, textRenderer, x, y, w, "VOID BACKPACK");
		y += 18;

		String kBp = VoidModClient.getKeyLabel(VoidModClient.voidBackpackKey, "B");
		int heroH = 44;
		CrimsonTheme.drawCard(ctx, x, y, w, heroH, false, 0xFFA855F7);
		ctx.drawTexture(RenderPipelines.GUI_TEXTURED, icon("backpack"), x + 9, y + 12,
				0.0F, 0.0F, 20, 20, 64, 64, 64, 64);
		ctx.drawTextWithShadow(textRenderer, s.backpackUsed + " / 270 Slots",
				x + 35, y + 9, CrimsonTheme.TEXT_PRIMARY);
		ctx.drawTextWithShadow(textRenderer, "5 Pages · Key [" + kBp + "]",
				x + 35, y + 20, CrimsonTheme.TEXT_SECONDARY);
		ctx.drawTextWithShadow(textRenderer, s.backpackAutoOverflow ? "Overflow: ON" : "Overflow: OFF",
				x + 35, y + 31, s.backpackAutoOverflow ? CrimsonTheme.EMERALD : CrimsonTheme.TEXT_MUTED);
		y += heroH + 6;

		int half = (w - 6) / 2;
		drawActionBtn(ctx, x, y, half, 20, "Open [" + kBp + "]", 0xFF7E22CE, clipTop, clipBot, mx, my,
				() -> sendAction("backpack_open", new JsonObject()));
		drawActionBtn(ctx, x + half + 6, y, w - half - 6, 20, "Quick-Stack", 0xFF0F766E, clipTop, clipBot, mx, my, () -> {
			JsonObject o = new JsonObject();
			o.addProperty("includeBackpack", true);
			sendAction("backpack_quick_stack", o);
		});
		y += 24;

		drawActionBtn(ctx, x, y, half, 19, "Sort Backpack", 0xFF334155, clipTop, clipBot, mx, my,
				() -> sendAction("backpack_sort", new JsonObject()));
		drawActionBtn(ctx, x + half + 6, y, w - half - 6, 19, "Sort Bag", 0xFF334155, clipTop, clipBot, mx, my,
				() -> sendAction("backpack_sort_bag", new JsonObject()));
		y += 23;

		drawActionBtn(ctx, x, y, half, 19, "Deposit Match", 0xFF4C1D95, clipTop, clipBot, mx, my, () -> {
			JsonObject o = new JsonObject();
			o.addProperty("page", s.backpackActivePage);
			sendAction("backpack_deposit_matching", o);
		});
		drawActionBtn(ctx, x + half + 6, y, w - half - 6, 19, "Deposit Bag", 0xFF312E81, clipTop, clipBot, mx, my, () -> {
			JsonObject o = new JsonObject();
			o.addProperty("page", s.backpackActivePage);
			sendAction("backpack_deposit_bag", o);
		});
		y += 25;

		CrimsonTheme.drawSectionHeader(ctx, textRenderer, x, y, w, "OPTIONS");
		y += 18;
		y = drawToggleCard(ctx, x, y, w, "Mining Overflow",
				s.backpackAutoOverflow, clipTop, clipBot, mx, my,
				() -> sendAction("backpack_toggle_overflow", new JsonObject()));
		y = drawToggleCard(ctx, x, y, w, "Hotbar Auto-Refill",
				s.backpackAutoRefill, clipTop, clipBot, mx, my,
				() -> sendAction("backpack_toggle_refill", new JsonObject()));
		y = drawToggleCard(ctx, x, y, w, "Mining Junk Filter",
				s.backpackFilterJunk, clipTop, clipBot, mx, my,
				() -> sendAction("backpack_toggle_junk", new JsonObject()));
		y = drawToggleCard(ctx, x, y, w, "Builder Material Pull",
				s.builderPullContainers, clipTop, clipBot, mx, my,
				() -> sendAction("builder_toggle_pull_containers", new JsonObject()));
		return y + 10;
	}

	// ==================== TAB 19: MERCHANT DECREE (VILLAGER TRADE & BREEDING MASTER) ====================
	private int renderMerchantTab(DrawContext ctx, ClientStateSnapshot s, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		CrimsonTheme.drawSectionHeader(ctx, textRenderer, x, y, w, "MERCHANT DECREE");
		y += 18;

		int heroH = 42;
		CrimsonTheme.drawCard(ctx, x, y, w, heroH, false, CrimsonTheme.EMERALD);
		ctx.drawTexture(RenderPipelines.GUI_TEXTURED, icon("merchant"), x + 9, y + 11,
				0.0F, 0.0F, 20, 20, 64, 64, 64, 64);
		ctx.drawTextWithShadow(textRenderer, s.nearbyVillagers.size() + " Villagers Nearby",
				x + 35, y + 8, CrimsonTheme.TEXT_PRIMARY);
		ctx.drawTextWithShadow(textRenderer, "Side dock also active inside any Villager trade window",
				x + 35, y + 21, CrimsonTheme.TEXT_SECONDARY);
		y += heroH + 6;

		int half = (w - 6) / 2;
		drawActionBtn(ctx, x, y, half, 20, "Restock All", 0xFF0F766E, clipTop, clipBot, mx, my,
				() -> sendAction("merchant_village_restock", new JsonObject()));
		drawActionBtn(ctx, x + half + 6, y, w - half - 6, 20, "1-Emerald All", 0xFF059669, clipTop, clipBot, mx, my,
				() -> sendAction("merchant_village_discount", new JsonObject()));
		y += 24;

		drawActionBtn(ctx, x, y, half, 19, "Master Lv.5 All", 0xFFB45309, clipTop, clipBot, mx, my,
				() -> sendAction("merchant_village_max_level", new JsonObject()));
		drawActionBtn(ctx, x + half + 6, y, w - half - 6, 19, "Instant Breed", 0xFFBE185D, clipTop, clipBot, mx, my,
				() -> sendAction("merchant_village_breed", new JsonObject()));
		y += 23;

		int bookIdx = Math.floorMod(s.merchantBookIdx, MerchantTradeOverlay.BOOK_PRESETS.length);
		MerchantTradeOverlay.BookPreset preset = MerchantTradeOverlay.BOOK_PRESETS[bookIdx];
		drawActionBtn(ctx, x, y, half, 19, "Book: " + preset.shortLabel() + " ↻", 0xFF334155, clipTop, clipBot, mx, my,
				() -> s.merchantBookIdx = Math.floorMod(s.merchantBookIdx + 1, MerchantTradeOverlay.BOOK_PRESETS.length));
		drawActionBtn(ctx, x + half + 6, y, w - half - 6, 19, "Grow Babies", 0xFF475569, clipTop, clipBot, mx, my,
				() -> sendAction("merchant_village_grow_babies", new JsonObject()));
		y += 24;

		int profIdx = Math.floorMod(s.merchantProfIdx, MerchantFeature.PROFESSIONS.length);
		String selectedProf = MerchantFeature.PROFESSIONS[profIdx];
		String selectedProfLabel = MerchantFeature.formatProfessionName(selectedProf);
		drawActionBtn(ctx, x, y, w, 18, "Target Job: " + selectedProfLabel + "", 0xFF1E293B, clipTop, clipBot, mx, my,
				() -> s.merchantProfIdx = Math.floorMod(s.merchantProfIdx + 1, MerchantFeature.PROFESSIONS.length));
		y += 24;

		CrimsonTheme.drawSectionHeader(ctx, textRenderer, x, y, w, "VILLAGE AURAS");
		y += 18;
		y = drawToggleCard(ctx, x, y, w, "Infinite Restock",
				s.merchantInfiniteRestock, clipTop, clipBot, mx, my,
				() -> sendAction("merchant_toggle_restock_aura", new JsonObject()));
		y = drawToggleCard(ctx, x, y, w, "1-Emerald Discount",
				s.merchantDiscountAura, clipTop, clipBot, mx, my,
				() -> sendAction("merchant_toggle_discount_aura", new JsonObject()));
		y += 6;

		CrimsonTheme.drawSectionHeader(ctx, textRenderer, x, y, w, "NEARBY VILLAGERS · " + s.nearbyVillagers.size());
		y += 16;
		if (s.nearbyVillagers.isEmpty()) {
			CrimsonTheme.drawCard(ctx, x, y, w, 24, false, CrimsonTheme.BORDER_SUBTLE);
			ctx.drawTextWithShadow(textRenderer, "Stand near Villagers to inspect & customize",
					x + 8, y + 8, CrimsonTheme.TEXT_MUTED);
			return y + 30;
		}

		for (ClientStateSnapshot.NearbyVillagerItem vil : s.nearbyVillagers) {
			boolean hov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, x, y, w, 28);
			CrimsonTheme.drawCard(ctx, x, y, w, 28, hov, vil.baby ? CrimsonTheme.AMETHYST : CrimsonTheme.EMERALD);

			String header = vil.baby
					? ("Baby Villager · " + vil.dist + "m")
					: (vil.profName + " Lv." + vil.level + " · " + vil.dist + "m");
			ctx.drawTextWithShadow(textRenderer, trimToWidth(header, w - 134), x + 8, y + 5, CrimsonTheme.TEXT_PRIMARY);
			ctx.drawTextWithShadow(textRenderer, trimToWidth(vil.trade, w - 134), x + 8, y + 16, CrimsonTheme.TEXT_SECONDARY);

			if (!vil.baby) {
				final int targetId = vil.id;
				drawActionBtn(ctx, x + w - 124, y + 6, 38, 16, "Reroll", 0xFF6D28D9, clipTop, clipBot, mx, my, () -> {
					JsonObject o = new JsonObject();
					o.addProperty("entityId", targetId);
					sendAction("merchant_reroll", o);
				});
				drawActionBtn(ctx, x + w - 83, y + 6, 40, 16, "Snipe", 0xFF2563EB, clipTop, clipBot, mx, my, () -> {
					JsonObject o = new JsonObject();
					o.addProperty("entityId", targetId);
					o.addProperty("enchantId", preset.id());
					sendAction("merchant_snipe_book", o);
				});
				drawActionBtn(ctx, x + w - 40, y + 6, 36, 16, "Job", 0xFF0F766E, clipTop, clipBot, mx, my, () -> {
					JsonObject o = new JsonObject();
					o.addProperty("entityId", targetId);
					o.addProperty("profession", selectedProf);
					sendAction("merchant_set_profession", o);
				});
			}
			y += 31;
		}
		return y + 8;
	}

	// ==================== TAB 20: INFO, CREDITS & FEATURE GUIDE ====================
	private int renderInfoTab(DrawContext ctx, ClientStateSnapshot s, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		// 1. Hero Mod Version & Developer Credits Card
		int heroH = 54;
		CrimsonTheme.drawCard(ctx, x, y, w, heroH, false, CrimsonTheme.GOLD);
		CrimsonTheme.drawCircle(ctx, x + 22.0F, y + 27.0F, 15.5F, CrimsonTheme.withAlpha(CrimsonTheme.CRIMSON_BRIGHT, 42));
		ctx.drawTexture(RenderPipelines.GUI_TEXTURED, EMBLEM_TEX, x + 9, y + 14, 0.0F, 0.0F, 26, 26, 64, 64, 64, 64);

		int infoX = x + 42;
		ctx.drawTextWithShadow(textRenderer, "VOID CLIENT", infoX, y + 7, CrimsonTheme.TEXT_PRIMARY);
		int titleW = textRenderer.getWidth("VOID CLIENT");
		CrimsonTheme.drawBadge(ctx, textRenderer, infoX + titleW + 6, y + 5, MOD_VERSION,
				0x38FFB838, CrimsonTheme.GOLD, CrimsonTheme.GOLD);
		int verW = textRenderer.getWidth(MOD_VERSION) + 10;
		if (infoX + titleW + verW + 76 < x + w) {
			CrimsonTheme.drawBadge(ctx, textRenderer, infoX + titleW + verW + 10, y + 5, "MC 1.21.11 · Fabric",
					CrimsonTheme.BG_INPUT, CrimsonTheme.BORDER_SUBTLE, CrimsonTheme.TEXT_SECONDARY);
		}

		// [ID | EN] Language Toggle Buttons on top-right of Hero Card
		int langBtnW = 24;
		int langBtnH = 15;
		int enX = x + w - langBtnW - 6;
		int idX = enX - langBtnW - 3;
		int langY = y + 6;
		boolean hovId = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, idX, langY, langBtnW, langBtnH);
		boolean hovEn = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, enX, langY, langBtnW, langBtnH);
		CrimsonTheme.drawSubtleButton(ctx, textRenderer, idX, langY, langBtnW, langBtnH, "ID", infoLangIndonesian, hovId);
		CrimsonTheme.drawSubtleButton(ctx, textRenderer, enX, langY, langBtnW, langBtnH, "EN", !infoLangIndonesian, hovEn);
		addClippedClick(idX, langY, langBtnW, langBtnH, clipTop, clipBot, () -> infoLangIndonesian = true);
		addClippedClick(enX, langY, langBtnW, langBtnH, clipTop, clipBot, () -> infoLangIndonesian = false);

		String devLabel = (infoLangIndonesian ? "Developer: " : "Developer: ") + DEVELOPER_NAME;
		ctx.drawTextWithShadow(textRenderer, trimToWidth(devLabel, w - 50), infoX, y + 22, CrimsonTheme.GOLD);
		String repoLine = "GitHub: axellpemula/Mod-Minecraft-Java  ·  MIT License";
		ctx.drawTextWithShadow(textRenderer, trimToWidth(repoLine, w - 50), infoX, y + 35, CrimsonTheme.TEXT_MUTED);
		y += heroH + 6;

		// 2. Live Keybinds Reference Grid (Reflects actual player-configured Controls!)
		CrimsonTheme.drawSectionHeader(ctx, textRenderer, x, y, w,
				infoLangIndonesian ? "KEYBIND AKTIF" : "KEYBINDS");
		y += 15;
		int third = (w - 8) / 3;
		int half = (w - 4) / 2;
		String kMenu = VoidModClient.getKeyLabel(VoidModClient.openDashboardKey, "H");
		String kWheel = VoidModClient.getKeyLabel(VoidModClient.radialWheelKey, "R");
		String kFb = VoidModClient.getKeyLabel(VoidModClient.toggleFullbrightKey, "G");
		String kTs = VoidModClient.getKeyLabel(VoidModClient.timeStopKey, "V");
		String kSys = VoidModClient.getKeyLabel(VoidModClient.systemQuestKey, "J");
		String kArise = VoidModClient.getKeyLabel(VoidModClient.shadowAriseKey, "Z");
		String kSkill = VoidModClient.getKeyLabel(VoidModClient.hunterSkillKey, "X");
		String kBp = VoidModClient.getKeyLabel(VoidModClient.voidBackpackKey, "B");

		drawKeybindInfoChip(ctx, x, y, third, "[" + kMenu + "]", infoLangIndonesian ? "Menu" : "Dashboard");
		drawKeybindInfoChip(ctx, x + third + 4, y, third, "[" + kBp + "]", "Backpack");
		drawKeybindInfoChip(ctx, x + (third + 4) * 2, y, w - (third + 4) * 2, "[" + kWheel + "]", "Radial Wheel");
		y += 23;
		drawKeybindInfoChip(ctx, x, y, third, "[" + kFb + "]", "Fullbright");
		drawKeybindInfoChip(ctx, x + third + 4, y, third, "[" + kTs + "]", "Time Stop");
		drawKeybindInfoChip(ctx, x + (third + 4) * 2, y, w - (third + 4) * 2, "[" + kSys + "]", "System");
		y += 23;
		drawKeybindInfoChip(ctx, x, y, third, "[" + kArise + "]", "Arise");
		drawKeybindInfoChip(ctx, x + third + 4, y, third, "[" + kSkill + "]", "Rune Skill");
		drawKeybindInfoChip(ctx, x + (third + 4) * 2, y, w - (third + 4) * 2, "[" + VoidModClient.getInventoryKeyLabel() + "]",
				infoLangIndonesian ? "Sub-Slot" : "Head Slot");
		y += 25;

		// 3. Concise Feature Guide (Searchable!)
		String q = this.searchQuery == null ? "" : this.searchQuery.trim().toLowerCase(Locale.ROOT);
		CrimsonTheme.drawSectionHeader(ctx, textRenderer, x, y, w,
				infoLangIndonesian
						? ("FITUR · " + INFO_ENTRIES.size())
						: ("FEATURES · " + INFO_ENTRIES.size()));
		y += 16;

		int descMaxW = Math.max(80, w - 18);
		for (InfoEntry entry : INFO_ENTRIES) {
			String desc = VoidModClient.resolveDynamicKeyTokens(infoLangIndonesian ? entry.descId() : entry.descEn());
			if (!q.isEmpty()
					&& !entry.title().toLowerCase(Locale.ROOT).contains(q)
					&& !entry.category().toLowerCase(Locale.ROOT).contains(q)
					&& !desc.toLowerCase(Locale.ROOT).contains(q)) {
				continue;
			}

			List<OrderedText> wrapped = textRenderer.wrapLines(Text.literal(desc), descMaxW);
			int cardH = 24 + wrapped.size() * 10 + 5;
			boolean hov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, x, y, w, cardH);
			CrimsonTheme.drawCard(ctx, x, y, w, cardH, hov, entry.accentColor());

			// Feature Icon + Title + Category Badge
			ctx.drawTexture(RenderPipelines.GUI_TEXTURED, entry.icon(), x + 8, y + 5, 0.0F, 0.0F, 14, 14, 64, 64, 64, 64);
			int catW = textRenderer.getWidth(entry.category()) + 10;
			ctx.drawTextWithShadow(textRenderer, trimToWidth(entry.title(), w - catW - 34), x + 26, y + 8, CrimsonTheme.TEXT_PRIMARY);
			CrimsonTheme.drawBadge(ctx, textRenderer, x + w - catW - 6, y + 5, entry.category(),
					CrimsonTheme.withAlpha(entry.accentColor(), 42), entry.accentColor(), entry.accentColor());

			// Wrapped Feature Description Lines
			int lineY = y + 23;
			for (OrderedText line : wrapped) {
				ctx.drawTextWithShadow(textRenderer, line, x + 9, lineY, CrimsonTheme.TEXT_SECONDARY);
				lineY += 10;
			}
			y += cardH + 4;
		}
		return y;
	}

	private void drawKeybindInfoChip(DrawContext ctx, int x, int y, int w, String keyBadge, String label) {
		CrimsonTheme.drawCard(ctx, x, y, w, 20, false, CrimsonTheme.CRIMSON_DARK);
		int kw = textRenderer.getWidth(keyBadge) + 8;
		CrimsonTheme.drawBadge(ctx, textRenderer, x + 6, y + 3, keyBadge,
				0x38FFB838, CrimsonTheme.GOLD, CrimsonTheme.GOLD);
		ctx.drawTextWithShadow(textRenderer, trimToWidth(label, w - kw - 14), x + kw + 10, y + 6, CrimsonTheme.TEXT_PRIMARY);
	}

	private void drawGameModeBtn(DrawContext ctx, ClientStateSnapshot s, int x, int y, int w, int h,
								 String label, String modeKey, int activeColor, int clipTop, int clipBot, int mx, int my) {
		boolean active = modeKey.equalsIgnoreCase(s.gameMode);
		boolean hov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, x, y, w, h);

		if (active) {
			CrimsonTheme.drawButton(ctx, this.textRenderer, x, y, w, h, trimToWidth("✦ " + label, w - 6), activeColor, hov);
			CrimsonTheme.drawRoundedOutline(ctx, x, y, w, h, 4.5F, 0.65F, CrimsonTheme.GOLD);
		} else {
			int bg = hov ? CrimsonTheme.BG_CARD_HOVER : CrimsonTheme.BG_CARD;
			CrimsonTheme.drawRoundedRect(ctx, x, y, w, h, 4.5F, bg);
			CrimsonTheme.drawRoundedOutline(ctx, x, y, w, h, 4.5F, 0.55F, hov ? activeColor : CrimsonTheme.BORDER_SUBTLE);
			CrimsonTheme.drawRoundedRect(ctx, x + 2.0F, y + 4.0F, 1.2F, h - 8.0F, 0.6F, CrimsonTheme.withAlpha(activeColor, 220));
			String txt = trimToWidth(label, w - 8);
			int tx = x + 3 + (w - 3 - this.textRenderer.getWidth(txt)) / 2;
			int ty = y + (h - 8) / 2;
			ctx.drawTextWithShadow(this.textRenderer, txt, tx, ty, hov ? CrimsonTheme.TEXT_PRIMARY : CrimsonTheme.TEXT_SECONDARY);
		}

		addClippedClick(x, y, w, h, clipTop, clipBot, () -> {
			s.gameMode = modeKey;
			if ("hardcore".equals(modeKey)) {
				s.worldHardcore = true;
				s.hasSyncedWorldHardcore = true;
			} else if ("survival".equals(modeKey)) {
				s.worldHardcore = false;
				s.hasSyncedWorldHardcore = true;
			}
			JsonObject o = new JsonObject();
			o.addProperty("mode", modeKey);
			sendAction("set_gamemode", o);
		});
	}

	// ==================== REUSABLE COMPONENT HELPERS ====================
	private int drawBackLocationCard(DrawContext ctx, ClientStateSnapshot s, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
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

	private static ItemStack getClientStackAtSlot(int slot) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.player == null || slot < 0 || slot > 40) return ItemStack.EMPTY;
		return mc.player.getInventory().getStack(slot);
	}

	private static void drawModernSlotBox(DrawContext ctx, int x, int y, int w, int h, boolean selected, boolean hovered, int selectedColor) {
		int bg = selected
				? CrimsonTheme.lerpColor(CrimsonTheme.BG_INPUT, selectedColor, 0.18F)
				: (hovered ? CrimsonTheme.BG_CARD_HOVER : CrimsonTheme.BG_INPUT);
		int border = selected ? CrimsonTheme.withAlpha(selectedColor, 210) : (hovered ? CrimsonTheme.CRIMSON_BRIGHT : CrimsonTheme.BORDER_SUBTLE);
		CrimsonTheme.drawRoundedRect(ctx, x, y, w, h, 4.0F, bg);
		CrimsonTheme.drawRoundedOutline(ctx, x, y, w, h, 4.0F, 0.55F, border);
	}

	private int drawTargetEnchantShowcase(DrawContext ctx, ClientStateSnapshot s, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		ItemStack targetStack = getClientStackAtSlot(s.selectedEnchantSlot);
		boolean hov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, x, y, w, 28);
		CrimsonTheme.drawCard(ctx, x, y, w, 28, hov, targetStack.isEmpty() ? CrimsonTheme.BORDER_SUBTLE : CrimsonTheme.GOLD);

		drawModernSlotBox(ctx, x + 6, y + 4, 20, 20, !targetStack.isEmpty(), hov, CrimsonTheme.GOLD);
		if (!targetStack.isEmpty()) {
			ctx.drawItem(targetStack, x + 8, y + 6);
			ctx.drawStackOverlay(this.textRenderer, targetStack, x + 8, y + 6);

			int slotBadgeW = textRenderer.getWidth(s.targetSlotLabel) + 10;
			CrimsonTheme.drawBadge(ctx, textRenderer, x + w - slotBadgeW - 6, y + 5, s.targetSlotLabel,
					CrimsonTheme.withAlpha(CrimsonTheme.CRIMSON, 64), CrimsonTheme.CRIMSON_BRIGHT, CrimsonTheme.TEXT_SECONDARY);

			ctx.drawTextWithShadow(textRenderer, trimToWidth(targetStack.getName().getString(), w - slotBadgeW - 46), x + 32, y + 5, CrimsonTheme.GOLD);
			if (targetStack.isDamageable()) {
				int rem = targetStack.getMaxDamage() - targetStack.getDamage();
				ctx.drawTextWithShadow(textRenderer, rem + " / " + targetStack.getMaxDamage() + " Durability", x + 32, y + 16, CrimsonTheme.TEXT_SECONDARY);
			} else {
				ctx.drawTextWithShadow(textRenderer, "Selected", x + 32, y + 16, CrimsonTheme.TEXT_MUTED);
			}
			if (hov && inRect(mx, my, x + 6, y + 4, 20, 20)) {
				this.hoveredTooltipStack = targetStack;
			}
		} else {
			ctx.drawTextWithShadow(textRenderer, "No gear in Armor or Bag",
					x + 32, y + 10, CrimsonTheme.TEXT_MUTED);
		}
		return y + 32;
	}

	private int drawHeldItemShowcase(DrawContext ctx, ClientStateSnapshot s, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		MinecraftClient mc = MinecraftClient.getInstance();
		ItemStack liveStack = (mc.player != null) ? mc.player.getMainHandStack() : ItemStack.EMPTY;
		boolean hov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, x, y, w, 28);
		CrimsonTheme.drawCard(ctx, x, y, w, 28, hov, liveStack.isEmpty() ? CrimsonTheme.BORDER_SUBTLE : CrimsonTheme.GOLD);

		drawModernSlotBox(ctx, x + 6, y + 4, 20, 20, !liveStack.isEmpty(), hov, CrimsonTheme.GOLD);
		if (!liveStack.isEmpty()) {
			ctx.drawItem(liveStack, x + 8, y + 6);
			ctx.drawStackOverlay(this.textRenderer, liveStack, x + 8, y + 6);
			ctx.drawTextWithShadow(textRenderer, trimToWidth(liveStack.getName().getString(), w - 42), x + 32, y + 5, CrimsonTheme.GOLD);
			if (liveStack.isDamageable()) {
				int rem = liveStack.getMaxDamage() - liveStack.getDamage();
				ctx.drawTextWithShadow(textRenderer, rem + " / " + liveStack.getMaxDamage() + " Durability", x + 32, y + 16, CrimsonTheme.TEXT_SECONDARY);
			} else {
				ctx.drawTextWithShadow(textRenderer, "Ready", x + 32, y + 16, CrimsonTheme.TEXT_MUTED);
			}
			if (hov && inRect(mx, my, x + 6, y + 4, 20, 20)) {
				this.hoveredTooltipStack = liveStack;
			}
		} else {
			ctx.drawTextWithShadow(textRenderer, "Hold an item in mainhand",
					x + 32, y + 10, CrimsonTheme.TEXT_MUTED);
		}
		return y + 32;
	}

	private int drawToggleCard(DrawContext ctx, int x, int y, int w, String title, boolean state,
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

	private int drawSliderCard(DrawContext ctx, String id, int x, int y, int w, String label, String badge, int value, int min, int max,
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

	private void drawActionBtn(DrawContext ctx, int x, int y, int w, int h, String label, int color,
							   int clipTop, int clipBot, int mx, int my, Runnable onClick) {
		boolean hov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, x, y, w, h);
		CrimsonTheme.drawButton(ctx, textRenderer, x, y, w, h, label, color, hov);
		addClippedClick(x, y, w, h, clipTop, clipBot, onClick);
	}

	private void addClippedClick(int x, int y, int w, int h, int clipTop, int clipBot, Runnable action) {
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
		closeRitualModal(ClientStateSnapshot.INSTANCE);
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
						closeRitualModal(s);
					}
				}
			} else if (button == 1 && !spinning && (now - s.upgraderRevealStartMs) >= 300L) {
				playClickSound(0.95F);
				closeRitualModal(s);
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
						skipRitualToReveal(s);
					}
				} else if (now - s.upgraderRevealStartMs >= 250L) {
					playClickSound(0.95F);
					closeRitualModal(s);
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
	private static void sendAction(String action, JsonObject obj) {
		if (ClientPlayNetworking.canSend(VoidNetworking.ActionC2SPayload.ID)) {
			ClientPlayNetworking.send(new VoidNetworking.ActionC2SPayload(action, obj.toString()));
		}
	}

	private static void sendIntAction(String action, int value) {
		JsonObject o = new JsonObject();
		o.addProperty("value", value);
		sendAction(action, o);
	}

	private static void sendRepair(String mode) {
		JsonObject o = new JsonObject();
		o.addProperty("mode", mode);
		sendAction("repair", o);
	}

	private static void sendXp(String op, int amount) {
		JsonObject o = new JsonObject();
		o.addProperty("op", op);
		o.addProperty("amount", amount);
		sendAction("xp_action", o);
	}

	private static void sendQuick(String cmd) {
		JsonObject o = new JsonObject();
		o.addProperty("cmd", cmd);
		sendAction("console_quick", o);
	}

	private static boolean isTabFeatureActive(ClientStateSnapshot s, int tab) {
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

	private String trimToWidth(String text, int maxW) {
		if (maxW <= 8 || this.textRenderer.getWidth(text) <= maxW) {
			return text;
		}
		return this.textRenderer.trimToWidth(text, maxW - 6) + "..";
	}

	private static String formatIdLabel(String raw) {
		String[] parts = raw.split("_");
		StringBuilder sb = new StringBuilder();
		for (String p : parts) {
			if (p.isEmpty()) continue;
			if (!sb.isEmpty()) sb.append(' ');
			sb.append(Character.toUpperCase(p.charAt(0))).append(p.substring(1));
		}
		return sb.toString();
	}

	private static boolean inClip(double mx, double my, int clipTop, int clipBot) {
		return my >= clipTop && my < clipBot;
	}

	private static boolean inRect(double mx, double my, int x, int y, int w, int h) {
		return mx >= x && mx < x + w && my >= y && my < y + h;
	}

	private static void playClickSound(float pitch) {
		MinecraftClient.getInstance().getSoundManager().play(PositionedSoundInstance.ui(SoundEvents.UI_BUTTON_CLICK, pitch));
	}
}
