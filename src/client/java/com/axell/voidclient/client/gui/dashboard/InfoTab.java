package com.axell.voidclient.client.gui.dashboard;

import java.util.List;
import java.util.Locale;
import com.axell.voidclient.VoidMod;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import com.axell.voidclient.client.ClientStateSnapshot;
import com.axell.voidclient.client.VoidModClient;
import com.axell.voidclient.client.gui.*;

import static com.axell.voidclient.client.gui.dashboard.VoidDashboardScreen.*;

/** Dashboard tab #20: Info. */
final class InfoTab extends DashboardTab {
	InfoTab(VoidDashboardScreen dash) {
		super(dash);
	}

	private static final String DEVELOPER_NAME = "xVoid Axell";

	private static boolean infoLangIndonesian = false;

	private record InfoEntry(
			Identifier icon,
			String title,
			String category,
			int accentColor,
			String descId,
			String descEn
	) {
	}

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

	// ==================== TAB 20: INFO, CREDITS & FEATURE GUIDE ====================
	@Override
	int render(GuiGraphics ctx, ClientStateSnapshot s, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		// 1. Hero Mod Version & Developer Credits Card
		int heroH = 54;
		CrimsonTheme.drawCard(ctx, x, y, w, heroH, false, CrimsonTheme.GOLD);
		CrimsonTheme.drawCircle(ctx, x + 22.0F, y + 27.0F, 15.5F, CrimsonTheme.withAlpha(CrimsonTheme.CRIMSON_BRIGHT, 42));
		ctx.blit(RenderPipelines.GUI_TEXTURED, EMBLEM_TEX, x + 9, y + 14, 0.0F, 0.0F, 26, 26, 64, 64, 64, 64);

		int infoX = x + 42;
		ctx.drawString(textRenderer, "VOID CLIENT", infoX, y + 7, CrimsonTheme.TEXT_PRIMARY);
		int titleW = textRenderer.width("VOID CLIENT");
		CrimsonTheme.drawBadge(ctx, textRenderer, infoX + titleW + 6, y + 5, MOD_VERSION,
				0x38FFB838, CrimsonTheme.GOLD, CrimsonTheme.GOLD);
		int verW = textRenderer.width(MOD_VERSION) + 10;
		if (infoX + titleW + verW + 76 < x + w) {
			CrimsonTheme.drawBadge(ctx, textRenderer, infoX + titleW + verW + 10, y + 5, "MC " + VoidMod.MC_VERSION + " · Fabric",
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
		ctx.drawString(textRenderer, trimToWidth(devLabel, w - 50), infoX, y + 22, CrimsonTheme.GOLD);
		String repoLine = "GitHub: axellpemula/Mod-Minecraft-Java  ·  MIT License";
		ctx.drawString(textRenderer, trimToWidth(repoLine, w - 50), infoX, y + 35, CrimsonTheme.TEXT_MUTED);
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
		String q = dash.searchQuery == null ? "" : dash.searchQuery.trim().toLowerCase(Locale.ROOT);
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

			List<FormattedCharSequence> wrapped = textRenderer.split(Component.literal(desc), descMaxW);
			int cardH = 24 + wrapped.size() * 10 + 5;
			boolean hov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, x, y, w, cardH);
			CrimsonTheme.drawCard(ctx, x, y, w, cardH, hov, entry.accentColor());

			// Feature Icon + Title + Category Badge
			ctx.blit(RenderPipelines.GUI_TEXTURED, entry.icon(), x + 8, y + 5, 0.0F, 0.0F, 14, 14, 64, 64, 64, 64);
			int catW = textRenderer.width(entry.category()) + 10;
			ctx.drawString(textRenderer, trimToWidth(entry.title(), w - catW - 34), x + 26, y + 8, CrimsonTheme.TEXT_PRIMARY);
			CrimsonTheme.drawBadge(ctx, textRenderer, x + w - catW - 6, y + 5, entry.category(),
					CrimsonTheme.withAlpha(entry.accentColor(), 42), entry.accentColor(), entry.accentColor());

			// Wrapped Feature Description Lines
			int lineY = y + 23;
			for (FormattedCharSequence line : wrapped) {
				ctx.drawString(textRenderer, line, x + 9, lineY, CrimsonTheme.TEXT_SECONDARY);
				lineY += 10;
			}
			y += cardH + 4;
		}
		return y;
	}

	private void drawKeybindInfoChip(GuiGraphics ctx, int x, int y, int w, String keyBadge, String label) {
		CrimsonTheme.drawCard(ctx, x, y, w, 20, false, CrimsonTheme.CRIMSON_DARK);
		int kw = textRenderer.width(keyBadge) + 8;
		CrimsonTheme.drawBadge(ctx, textRenderer, x + 6, y + 3, keyBadge,
				0x38FFB838, CrimsonTheme.GOLD, CrimsonTheme.GOLD);
		ctx.drawString(textRenderer, trimToWidth(label, w - kw - 14), x + kw + 10, y + 6, CrimsonTheme.TEXT_PRIMARY);
	}
}
