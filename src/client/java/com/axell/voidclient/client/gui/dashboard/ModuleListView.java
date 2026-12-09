package com.axell.voidclient.client.gui.dashboard;

import com.axell.voidclient.client.meteor.settings.ColorListSetting;
import com.axell.voidclient.client.meteor.systems.hud.Hud;
import com.axell.voidclient.client.meteor.systems.hud.HudElement;
import com.axell.voidclient.client.meteor.systems.hud.HudElementInfo;
import com.axell.voidclient.client.meteor.systems.hud.elements.keyboard.KeyboardHud;
import com.axell.voidclient.client.meteor.systems.hud.screens.HudEditorScreen;
import com.axell.voidclient.client.meteor.systems.Systems;
import com.axell.voidclient.client.meteor.pathing.BaritoneUtils;
import com.axell.voidclient.client.meteor.pathing.IPathManager;
import com.axell.voidclient.client.meteor.pathing.PathManagers;
import com.axell.voidclient.client.meteor.systems.accounts.Account;
import com.axell.voidclient.client.meteor.systems.accounts.Accounts;
import com.axell.voidclient.client.meteor.systems.accounts.AccountsController;
import com.axell.voidclient.client.meteor.systems.accounts.TokenAccount;
import com.axell.voidclient.client.meteor.systems.accounts.types.CrackedAccount;
import com.axell.voidclient.client.meteor.systems.accounts.types.SessionAccount;
import com.axell.voidclient.client.meteor.systems.accounts.types.TheAlteningAccount;
import com.axell.voidclient.client.meteor.utils.render.PlayerHeadUtils;

import java.io.File;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.StringJoiner;
import java.util.function.IntConsumer;

import com.axell.voidclient.client.ClientStateSnapshot;
import com.axell.voidclient.client.compat.ClientCompat;
import com.axell.voidclient.client.gui.CrimsonTheme;
import com.axell.voidclient.client.meteor.settings.BlockDataSetting;
import com.axell.voidclient.client.meteor.settings.BlockListSetting;
import com.axell.voidclient.client.meteor.settings.BlockPosSetting;
import com.axell.voidclient.client.meteor.settings.BlockSetting;
import com.axell.voidclient.client.meteor.settings.EnchantmentListSetting;
import com.axell.voidclient.client.meteor.settings.EntityTypeListSetting;
import com.axell.voidclient.client.meteor.settings.GenericSetting;
import com.axell.voidclient.client.meteor.settings.IBlockData;
import com.axell.voidclient.client.meteor.settings.ItemListSetting;
import com.axell.voidclient.client.meteor.settings.ItemSetting;
import com.axell.voidclient.client.meteor.settings.ModuleListSetting;
import com.axell.voidclient.client.meteor.settings.ParticleTypeListSetting;
import com.axell.voidclient.client.meteor.settings.StatusEffectListSetting;
import com.axell.voidclient.client.meteor.settings.StorageBlockListSetting;
import com.axell.voidclient.client.meteor.settings.StringListSetting;
import com.axell.voidclient.client.meteor.settings.FileSetting;
import com.axell.voidclient.client.meteor.settings.PacketListSetting;
import com.axell.voidclient.client.meteor.settings.ScreenHandlerListSetting;
import com.axell.voidclient.client.meteor.settings.SoundEventListSetting;
import com.axell.voidclient.client.meteor.settings.BoolSetting;
import com.axell.voidclient.client.meteor.settings.ColorSetting;
import com.axell.voidclient.client.meteor.settings.DoubleSetting;
import com.axell.voidclient.client.meteor.settings.EnumSetting;
import com.axell.voidclient.client.meteor.settings.IntSetting;
import com.axell.voidclient.client.meteor.settings.KeybindSetting;
import com.axell.voidclient.client.meteor.settings.Setting;
import com.axell.voidclient.client.meteor.settings.SettingGroup;
import com.axell.voidclient.client.meteor.settings.Settings;
import com.axell.voidclient.client.meteor.settings.StringSetting;
import com.axell.voidclient.client.meteor.settings.Vector3dSetting;
import com.axell.voidclient.client.meteor.systems.modules.Module;
import com.axell.voidclient.client.meteor.systems.modules.Modules;
import com.axell.voidclient.client.meteor.systems.modules.misc.Notebot;
import com.axell.voidclient.client.meteor.systems.modules.misc.swarm.Swarm;
import com.axell.voidclient.client.meteor.systems.modules.render.marker.BaseMarker;
import com.axell.voidclient.client.meteor.systems.modules.render.marker.Marker;
import com.axell.voidclient.client.meteor.utils.misc.IChangeable;
import com.axell.voidclient.client.meteor.utils.misc.ICopyable;
import com.axell.voidclient.client.meteor.utils.misc.ISerializable;
import com.axell.voidclient.client.meteor.utils.render.color.SettingColor;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

import static com.axell.voidclient.client.gui.dashboard.VoidDashboardScreen.*;

/**
 * Category list of the dashboard: Void pages (open their own panel) and modules (toggle + settings that are
 * built from the module's {@link Setting}s). Also shows search results across all categories.
 */
final class ModuleListView extends DashboardTab {
	private static final int ROW_H = 20;
	/** Height of a grid card in the category/search list (title + description rows). */
	private static final int CARD_H = 30;

	/** One row: either a Void page (tab index) or a module. */
	record Entry(int tab, Module module) {
		String name() {
			if (module != null) return module.title;
			TabDef def = TABS.get(tab);
			return Component.translatableWithFallback(def.key(), def.fallback()).getString();
		}

		/** Card description: module blurb, or the page's translated description (falls back to the built-in one). */
		String desc() {
			if (module != null) return module.description;
			TabDef def = TABS.get(tab);
			return Component.translatableWithFallback(def.key() + ".desc", def.desc()).getString();
		}

		boolean favorite() {
			return module != null ? module.favorite : DashboardPrefs.isFavorite(TABS.get(tab).key());
		}

		void toggleFavorite() {
			if (module != null) {
				module.favorite = !module.favorite;
				Modules.get().save();
			} else {
				DashboardPrefs.toggleFavorite(TABS.get(tab).key());
			}
		}

		boolean active(ClientStateSnapshot s) {
			return module != null ? module.isActive() : isTabFeatureActive(s, tab);
		}

		boolean matches(String q) {
			if (name().toLowerCase(Locale.ROOT).contains(q)) return true;
			if (module == null) return false;
			if (module.name.contains(q)) return true;
			for (String alias : module.aliases) {
				if (alias.toLowerCase(Locale.ROOT).contains(q)) return true;
			}
			return false;
		}
	}

	/** Slider values of settings that only apply on release (DoubleSetting#onSliderRelease). */
	private final Map<String, Double> pendingDoubles = new HashMap<>();
	private final java.util.Set<String> openColors = new java.util.HashSet<>();
	/** Unsaved per-block copies (BlockDataSetting rows), keyed by row id; stored in the setting on first change. */
	private final Map<String, Object> pendingBlockData = new HashMap<>();
	/** Settings currently being drawn by settingGroups. */
	private Settings rowSettings;
	/** Editors of the Keyboard HUD's custom keys, built once per key. */
	private final Map<KeyboardHud.Key, Settings> keySettings = new java.util.IdentityHashMap<>();

	ModuleListView(VoidDashboardScreen dash) {
		super(dash);
	}

	// ------------------------------------------------------------------ entries

	static List<Module> modulesOf(NavCategory cat) {
		if (cat.modules == null || !moduleSystemReady()) return List.of();
		List<Module> list = Modules.get().getGroup(cat.modules);
		return list == null ? List.of() : list;
	}

	static boolean moduleSystemReady() {
		try {
			return Modules.get() != null;
		} catch (Throwable t) {
			return false;
		}
	}

	static List<Entry> entriesFor(NavCategory cat) {
		List<Entry> out = new ArrayList<>();
		if (cat == NavCategory.FAVORITES) {
			for (int i = 0; i < TABS.size(); i++) {
				if (DashboardPrefs.isFavorite(TABS.get(i).key())) out.add(new Entry(i, null));
			}
			if (moduleSystemReady()) {
				for (Module m : Modules.get().getAll()) {
					if (m.favorite) out.add(new Entry(-1, m));
				}
			}
			return out;
		}
		for (int i = 0; i < TABS.size(); i++) {
			if (TABS.get(i).cat() == cat) out.add(new Entry(i, null));
		}
		for (Module m : modulesOf(cat)) out.add(new Entry(-1, m));
		return out;
	}

	static List<Entry> search(String q) {
		List<Entry> out = new ArrayList<>();
		for (NavCategory cat : NavCategory.values()) {
			if (cat == NavCategory.FAVORITES) continue;
			for (Entry e : entriesFor(cat)) {
				if (e.matches(q)) out.add(e);
			}
		}
		return out;
	}

	/** Number of entries shown for a category in the sidebar badge (special pages count their own items). */
	static int countFor(NavCategory cat) {
		if (cat == NavCategory.HUD) {
			return hudReady() ? Hud.get().getElements().size() : 0;
		}
		if (cat == NavCategory.ACCOUNTS) {
			return accountsReady() ? accountCount() : 0;
		}
		if (cat == NavCategory.BARITONE) {
			return BaritoneUtils.IS_AVAILABLE ? 1 : entriesFor(cat).size();
		}
		return entriesFor(cat).size();
	}

	static boolean anyActive(ClientStateSnapshot s, NavCategory cat) {
		if (cat == NavCategory.HUD) return hudReady() && Hud.get().active;
		if (cat == NavCategory.BARITONE) return BaritoneUtils.IS_AVAILABLE;
		for (Entry e : entriesFor(cat)) {
			if (e.active(s)) return true;
		}
		return false;
	}

	private static int accountCount() {
		int n = 0;
		for (Account<?> ignored : Accounts.get()) n++;
		return n;
	}

	/** Stats line under the big content header of a category (HUD/Accounts/Baritone report their own state). */
	static String statsLine(ClientStateSnapshot s, NavCategory cat) {
		if (cat == NavCategory.HUD) {
			return hudReady()
					? Hud.get().getElements().size() + " elements · " + (Hud.get().active ? "on" : "off")
					: "HUD not loaded";
		}
		if (cat == NavCategory.ACCOUNTS) {
			return accountsReady() ? accountCount() + " accounts" : "Accounts not loaded";
		}
		if (cat == NavCategory.BARITONE) {
			return BaritoneUtils.IS_AVAILABLE ? "Pathing tools" : "Not installed";
		}
		List<Entry> es = entriesFor(cat);
		int on = 0;
		for (Entry e : es) {
			if (e.active(s)) on++;
		}
		return es.size() + " features · " + on + " on";
	}

	// ------------------------------------------------------------------ list

	@Override
	int render(GuiGraphics ctx, ClientStateSnapshot s, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		String q = dash.navQuery.trim().toLowerCase(Locale.ROOT);
		NavCategory cat = DashboardPrefs.category;
		List<Entry> list = q.isEmpty() ? entriesFor(cat) : search(q);

		if (q.isEmpty() && cat == NavCategory.HUD) return hudPanel(ctx, x, y, w, clipTop, clipBot, mx, my);
		if (q.isEmpty() && cat == NavCategory.ACCOUNTS) return accountsPanel(ctx, x, y, w, clipTop, clipBot, mx, my);
		if (q.isEmpty() && cat == NavCategory.BARITONE) return baritonePanel(ctx, x, y, w, clipTop, clipBot, mx, my);

		if (list.isEmpty()) {
			String empty = !q.isEmpty() ? "No results" : (cat == NavCategory.FAVORITES ? "Star a feature to pin it here" : "Nothing here yet");
			ctx.drawString(textRenderer, empty, x + 6, y + 2, CrimsonTheme.TEXT_MUTED);
			return y + 14;
		}

		// APEXX-style card grid: 2 columns when there is room, 1 otherwise.
		final int gap = 6;
		int cols = w >= 300 ? 2 : 1;
		int colW = (w - gap) / cols;
		int rowY = y;   // top of the current row
		int col = 0;
		for (Entry e : list) {
			boolean expanded = e.module() != null && e.module() == dash.expandedModule;
			if (expanded) {
				// An open settings card takes the whole row
				if (col > 0) rowY += CARD_H + gap;
				int bottom = moduleCard(ctx, s, e, x, rowY, w, clipTop, clipBot, mx, my);
				rowY = bottom + gap;
				col = 0;
				continue;
			}
			int cx = x + col * (colW + gap);
			int bottom = e.module() != null
					? moduleCard(ctx, s, e, cx, rowY, colW, clipTop, clipBot, mx, my)
					: pageCard(ctx, s, e, cx, rowY, colW, clipTop, clipBot, mx, my);
			col++;
			if (col >= cols) {
				col = 0;
				rowY = bottom + gap;
			}
		}
		if (col > 0) rowY += CARD_H + gap;
		return rowY;
	}

	/** Void page card: name + description + chevron; opens the page. Returns the card's bottom edge. */
	private int pageCard(GuiGraphics ctx, ClientStateSnapshot s, Entry e, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		boolean hov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, x, y, w, CARD_H);
		CrimsonTheme.drawCard(ctx, x, y, w, CARD_H, hov, e.active(s) ? CrimsonTheme.EMERALD : 0);
		ctx.drawString(textRenderer, trimToWidth(e.name(), w - 44), x + 8, y + 5, hov ? CrimsonTheme.TEXT_PRIMARY : CrimsonTheme.TEXT_SECONDARY);
		ctx.drawString(textRenderer, trimToWidth(e.desc(), w - 44), x + 8, y + 16, CrimsonTheme.TEXT_MUTED);
		ctx.drawString(textRenderer, "›", x + w - 11, y + 11, hov ? CrimsonTheme.CRIMSON_BRIGHT : CrimsonTheme.TEXT_MUTED);

		addClippedClick(x, y, w, CARD_H, clipTop, clipBot, () -> dash.openPage(e.tab()));
		drawStar(ctx, e, x + w - 28, y, hov, clipTop, clipBot, mx, my);
		return y + CARD_H;
	}

	/** Module card: title, keybind, toggle pill, description; click expands its settings. Returns the bottom edge (incl. settings). */
	private int moduleCard(GuiGraphics ctx, ClientStateSnapshot s, Entry e, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		Module m = e.module();
		boolean open = dash.expandedModule == m;
		boolean hov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, x, y, w, CARD_H);
		CrimsonTheme.drawCard(ctx, x, y, w, CARD_H, hov || open, m.isActive() ? CrimsonTheme.CRIMSON : 0);
		String title = trimToWidth(m.title, w - 76);
		ctx.drawString(textRenderer, title, x + 8, y + 5,
				m.isActive() || hov ? CrimsonTheme.TEXT_PRIMARY : CrimsonTheme.TEXT_SECONDARY);
		if (m.keybind.isSet()) {
			String key = trimToWidth(m.keybind.toString(), 40);
			int kw = textRenderer.width(key);
			int kx = x + w - 62 - kw;
			if (kx > x + 8 + textRenderer.width(title) + 6) ctx.drawString(textRenderer, key, kx, y + 5, CrimsonTheme.TEXT_MUTED);
		}
		CrimsonTheme.drawPillSwitch(ctx, x + w - 36, y + 8, m.isActive(), hov);
		ctx.drawString(textRenderer, trimToWidth(m.description, w - 68), x + 8, y + 16, CrimsonTheme.TEXT_MUTED);
		if (hov && !m.description.isEmpty()) dash.hoveredCustomTip = m.description;

		addClippedClick(x, y, w, CARD_H, clipTop, clipBot, () -> dash.expandedModule = open ? null : m);
		addClippedClick(x + w - 40, y, 40, CARD_H, clipTop, clipBot, m::toggle);
		drawStar(ctx, e, x + w - 54, y, hov, clipTop, clipBot, mx, my);
		y += CARD_H;

		if (open) y = settingsPanel(ctx, m, x + 8, y + 4, w - 8, clipTop, clipBot, mx, my);
		return y;
	}

	private void drawStar(GuiGraphics ctx, Entry e, int sx, int y, boolean rowHover, int clipTop, int clipBot, int mx, int my) {
		boolean fav = e.favorite();
		boolean hov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, sx - 2, y, 14, CARD_H);
		if (fav || rowHover) {
			ctx.drawString(textRenderer, fav ? "★" : "☆", sx, y + 11, fav ? CrimsonTheme.GOLD : (hov ? CrimsonTheme.TEXT_PRIMARY : CrimsonTheme.TEXT_MUTED));
		}
		addClippedClick(sx - 2, y, 14, CARD_H, clipTop, clipBot, e::toggleFavorite);
	}

	// ------------------------------------------------------------------ settings

	private int settingsPanel(GuiGraphics ctx, Module m, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		y = settingGroups(ctx, m.name, m.settings, x, y, w, clipTop, clipBot, mx, my);
		if (m instanceof Marker marker) y = markerList(ctx, marker, x, y, w, clipTop, clipBot, mx, my);
		if (m instanceof Notebot notebot) y = notebotPanel(ctx, notebot, x, y, w, clipTop, clipBot, mx, my);
		if (m instanceof Swarm swarm) y = swarmPanel(ctx, swarm, x, y, w, clipTop, clipBot, mx, my);

		boolean binding = dash.bindingTarget == m.keybind;
		y = valueRow(ctx, x, y, w, "Bind", binding ? "Press a key" : m.keybind.toString(), binding, clipTop, clipBot, mx, my,
				() -> dash.startBinding(m.keybind, m, null));
		int half = (w - 4) / 2;
		drawActionBtn(ctx, x, y, half, 16, "Reset", CrimsonTheme.CRIMSON_DARK, clipTop, clipBot, mx, my, () -> {
			m.settings.reset();
			Modules.get().save();
		});
		drawActionBtn(ctx, x + half + 4, y, w - half - 4, 16, m.chatFeedback ? "Chat: ON" : "Chat: OFF", CrimsonTheme.CRIMSON_DARK,
				clipTop, clipBot, mx, my, () -> m.chatFeedback = !m.chatFeedback);
		return y + 22;
	}

	/** All visible settings of {@code settings}, with group titles when there is more than one group. */
	private int settingGroups(GuiGraphics ctx, String idPrefix, Settings settings, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		rowSettings = settings;
		boolean groupTitles = settings.sizeGroups() > 1;
		for (SettingGroup group : settings) {
			boolean any = false;
			for (Setting<?> st : group) {
				if (st.isVisible()) {
					any = true;
					break;
				}
			}
			if (!any) continue;
			if (groupTitles) {
				ctx.drawString(textRenderer, group.name, x + 2, y + 2, CrimsonTheme.TEXT_MUTED);
				y += 13;
			}
			for (Setting<?> st : group) {
				if (st.isVisible()) {
					y = settingRow(ctx, idPrefix, st, x, y, w, clipTop, clipBot, mx, my);
					rowSettings = settings; // nested editors draw their own Settings
				}
			}
		}
		return y;
	}

	// ------------------------------------------------------------------ Marker (Meteor: Marker#fillList + MarkerScreen)

	private int markerList(GuiGraphics ctx, Marker marker, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		List<BaseMarker> markers = marker.getMarkers();
		for (int i = 0; i < markers.size(); i++) {
			BaseMarker bm = markers.get(i);
			String id = "marker/" + System.identityHashCode(bm);
			boolean open = openColors.contains(id);
			boolean hov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, x, y, w, ROW_H);
			CrimsonTheme.drawCard(ctx, x, y, w, ROW_H, hov || open, bm.isActive() ? CrimsonTheme.CRIMSON : 0);
			String label = bm.getName() + "  " + bm.getTypeName() + " · " + bm.getDimension();
			ctx.drawString(textRenderer, trimToWidth(label, w - 70), x + 8, y + 6, hov || bm.isActive() ? CrimsonTheme.TEXT_PRIMARY : CrimsonTheme.TEXT_SECONDARY);
			CrimsonTheme.drawPillSwitch(ctx, x + w - 36, y + 3, bm.isActive(), hov);
			boolean delHov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, x + w - 56, y, 16, ROW_H);
			ctx.drawString(textRenderer, "✕", x + w - 52, y + 6, delHov ? CrimsonTheme.CRIMSON_BRIGHT : CrimsonTheme.TEXT_MUTED);

			addClippedClick(x, y, w, ROW_H, clipTop, clipBot, () -> {
				if (!openColors.remove(id)) openColors.add(id);
			});
			addClippedClick(x + w - 40, y, 40, ROW_H, clipTop, clipBot, () -> {
				bm.toggle();
				Modules.get().save();
			});
			addClippedClick(x + w - 56, y, 16, ROW_H, clipTop, clipBot, () -> {
				marker.removeMarker(bm);
				openColors.remove(id);
				Modules.get().save();
			});
			y += ROW_H + 3;

			if (open) y = settingGroups(ctx, id, bm.settings, x + 8, y, w - 8, clipTop, clipBot, mx, my);
		}

		String[] types = marker.getTypeNames();
		int bw = (w - 4 * (types.length - 1)) / Math.max(1, types.length);
		for (int i = 0; i < types.length; i++) {
			String type = types[i];
			drawActionBtn(ctx, x + i * (bw + 4), y, bw, 16, "+ " + type, CrimsonTheme.CRIMSON_DARK, clipTop, clipBot, mx, my, () -> {
				marker.addMarker(type);
				Modules.get().save();
			});
		}
		return y + 22;
	}

	// ------------------------------------------------------------------ Notebot (Meteor: Notebot#getWidget + NotebotSongsScreen)

	private int notebotPanel(GuiGraphics ctx, Notebot notebot, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		ctx.drawString(textRenderer, trimToWidth(notebot.getStatus(), w - 4), x + 2, y + 2, CrimsonTheme.TEXT_SECONDARY);
		y += 14;

		int third = (w - 8) / 3;
		drawActionBtn(ctx, x, y, third, 16, notebot.isPlaying() ? "Pause" : "Resume", CrimsonTheme.CRIMSON_DARK, clipTop, clipBot, mx, my, notebot::pause);
		drawActionBtn(ctx, x + third + 4, y, third, 16, "Stop", CrimsonTheme.CRIMSON_DARK, clipTop, clipBot, mx, my, notebot::stop);
		drawActionBtn(ctx, x + 2 * (third + 4), y, w - 2 * (third + 4), 16, "Align Center", CrimsonTheme.CRIMSON_DARK, clipTop, clipBot, mx, my, notebot::alignCenter);
		y += 20;

		int half = (w - 4) / 2;
		drawActionBtn(ctx, x, y, half, 16, "Random Song", CrimsonTheme.CRIMSON_DARK, clipTop, clipBot, mx, my, notebot::playRandomSong);
		drawActionBtn(ctx, x + half + 4, y, w - half - 4, 16, "Open Songs Folder", CrimsonTheme.CRIMSON_DARK, clipTop, clipBot, mx, my,
				() -> ClientCompat.openFile(Notebot.songsFolder()));
		y += 20;

		List<File> songs = Notebot.getSongFiles();
		if (songs.isEmpty()) {
			ctx.drawString(textRenderer, "No .nbs / .txt songs in config/void_client/notebot", x + 2, y + 2, CrimsonTheme.TEXT_MUTED);
			return y + 16;
		}

		String listId = "notebot/songs";
		boolean all = openColors.contains(listId);
		int shown = all ? songs.size() : Math.min(songs.size(), 12);
		for (int i = 0; i < shown; i++) {
			File song = songs.get(i);
			boolean hov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, x, y, w, ROW_H);
			CrimsonTheme.drawCard(ctx, x, y, w, ROW_H, hov, 0);
			ctx.drawString(textRenderer, trimToWidth(song.getName(), w - 120), x + 8, y + 6, hov ? CrimsonTheme.TEXT_PRIMARY : CrimsonTheme.TEXT_SECONDARY);
			drawActionBtn(ctx, x + w - 108, y + 2, 52, ROW_H - 4, "Preview", CrimsonTheme.CRIMSON_DARK, clipTop, clipBot, mx, my, () -> notebot.previewSong(song));
			drawActionBtn(ctx, x + w - 52, y + 2, 48, ROW_H - 4, "Play", CrimsonTheme.CRIMSON, clipTop, clipBot, mx, my, () -> notebot.loadSong(song));
			y += ROW_H + 3;
		}
		if (songs.size() > 12) {
			drawActionBtn(ctx, x, y, w, 16, all ? "Show less" : "Show all " + songs.size() + " songs", CrimsonTheme.CRIMSON_DARK, clipTop, clipBot, mx, my, () -> {
				if (!openColors.remove(listId)) openColors.add(listId);
			});
			y += 20;
		}
		return y + 2;
	}

	// ------------------------------------------------------------------ Swarm (Meteor: Swarm#getWidget)

	private int swarmPanel(GuiGraphics ctx, Swarm swarm, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		ctx.drawString(textRenderer, trimToWidth(swarm.getStatus(), w - 4), x + 2, y + 2, CrimsonTheme.TEXT_SECONDARY);
		y += 14;
		int third = (w - 8) / 3;
		drawActionBtn(ctx, x, y, third, 16, "Start", CrimsonTheme.CRIMSON, clipTop, clipBot, mx, my, swarm::start);
		drawActionBtn(ctx, x + third + 4, y, third, 16, "Stop", CrimsonTheme.CRIMSON_DARK, clipTop, clipBot, mx, my, swarm::close);
		drawActionBtn(ctx, x + 2 * (third + 4), y, w - 2 * (third + 4), 16, "Guide", CrimsonTheme.CRIMSON_DARK, clipTop, clipBot, mx, my, swarm::openGuide);
		return y + 22;
	}

	// ------------------------------------------------------------------ setting rows

	@SuppressWarnings({"unchecked", "rawtypes"})
	private int settingRow(GuiGraphics ctx, String idPrefix, Setting<?> st, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		String id = idPrefix + "/" + st.name;
		boolean hov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, x, y, w, ROW_H);
		if (hov && !st.description.isEmpty()) dash.hoveredCustomTip = st.description;

		if (st instanceof BoolSetting b) {
			return drawToggleCard(ctx, x, y, w, b.title, b.get(), clipTop, clipBot, mx, my, () -> b.set(!b.get()));
		}
		if (st instanceof IntSetting is && is.noSlider) {
			return textSettingRow(ctx, is, is.title, String.valueOf(is.get()), x, y, w, clipTop, clipBot, mx, my);
		}
		if (st instanceof Vector3dSetting vs) {
			String v = num(vs.get().x) + ", " + num(vs.get().y) + ", " + num(vs.get().z);
			return textSettingRow(ctx, vs, vs.title, v, x, y, w, clipTop, clipBot, mx, my);
		}
		if (st instanceof BlockPosSetting bs) {
			return blockPosRow(ctx, bs, x, y, w, clipTop, clipBot, mx, my);
		}
		if (st instanceof IntSetting is) {
			int lo = Math.max(is.min, is.sliderMin);
			int hi = Math.min(is.max, is.sliderMax);
			if (hi <= lo) hi = lo + 1;
			IntConsumer apply = v -> is.set(v);
			return drawSliderCard(ctx, id, x, y, w, is.title, String.valueOf(is.get()), is.get(), lo, hi, clipTop, clipBot, mx, my, apply, apply);
		}
		if (st instanceof DoubleSetting ds) {
			return doubleRow(ctx, id, ds, x, y, w, clipTop, clipBot, mx, my);
		}
		if (st instanceof EnumSetting<?> es) {
			return valueRow(ctx, x, y, w, es.title, es.get().toString(), false, clipTop, clipBot, mx, my, () -> cycle(es));
		}
		if (st instanceof ColorSetting cs) {
			return colorRow(ctx, id, cs, x, y, w, clipTop, clipBot, mx, my);
		}
		if (st instanceof KeybindSetting ks) {
			boolean binding = dash.bindingTarget == ks.get();
			return valueRow(ctx, x, y, w, ks.title, binding ? "Press a key" : ks.get().toString(), binding, clipTop, clipBot, mx, my,
					() -> dash.startBinding(ks.get(), null, ks));
		}
		if (st instanceof StringSetting ss) {
			return stringRow(ctx, ss, x, y, w, clipTop, clipBot, mx, my);
		}
		if (st instanceof BlockListSetting || st instanceof ItemListSetting || st instanceof EntityTypeListSetting
				|| st instanceof ParticleTypeListSetting || st instanceof StringListSetting || st instanceof EnchantmentListSetting
				|| st instanceof StatusEffectListSetting || st instanceof ModuleListSetting || st instanceof StorageBlockListSetting || st instanceof BlockSetting || st instanceof ItemSetting
				|| st instanceof PacketListSetting || st instanceof SoundEventListSetting || st instanceof ScreenHandlerListSetting || st instanceof FileSetting) {
			return idListRow(ctx, st, x, y, w, clipTop, clipBot, mx, my);
		}
		if (st instanceof GenericSetting<?> gs) {
			return genericRow(ctx, id, gs, x, y, w, clipTop, clipBot, mx, my);
		}
		if (st instanceof BlockDataSetting<?> bds) {
			return blockDataRow(ctx, id, (BlockDataSetting) bds, x, y, w, clipTop, clipBot, mx, my);
		}
		if (st instanceof ColorListSetting cls) {
			return colorListRow(ctx, id, cls, x, y, w, clipTop, clipBot, mx, my);
		}
		// other values: summary only for now
		return valueRow(ctx, x, y, w, st.title, summary(st.get()), false, clipTop, clipBot, mx, my, null);
	}

	/** Registry lists as comma-separated ids ("stone, diamond_ore"); the summary shows until clicked. */
	private int idListRow(GuiGraphics ctx, Setting<?> st, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		if (dash.editingString == st) return textEditRow(ctx, st.title, x, y, w, mx, my);
		String ids = idText(st.get());
		return valueRow(ctx, x, y, w, st.title, summary(st.get()), false, clipTop, clipBot, mx, my, () -> dash.beginTextEdit(st, ids));
	}

	/** Expandable row; the value's own settings (IGeneric#createSettings) are drawn underneath. */
	private int genericRow(GuiGraphics ctx, String id, GenericSetting<?> gs, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		boolean open = openColors.contains(id);
		y = expandRow(ctx, id, gs.title, open ? "−" : "+", open, x, y, w, clipTop, clipBot, mx, my);
		if (open) y = settingGroups(ctx, id, gs.createSettings(), x + 8, y, w - 8, clipTop, clipBot, mx, my);
		return y;
	}

	/**
	 * Per-block values (Meteor: BlockDataSetting screen). Lists the blocks of the module's block list plus any block
	 * that already has its own value; a block without one edits a copy of the default that is stored on first change.
	 */
	private <T extends ICopyable<T> & ISerializable<T> & IChangeable & IBlockData<T>> int blockDataRow(GuiGraphics ctx, String id,
			BlockDataSetting<T> bds, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		Settings owner = rowSettings;
		Set<Block> blocks = new LinkedHashSet<>();
		if (owner != null) {
			for (SettingGroup group : owner) {
				for (Setting<?> other : group) {
					if (other instanceof BlockListSetting bl) blocks.addAll(bl.get());
				}
			}
		}
		blocks.addAll(bds.get().keySet());

		boolean open = openColors.contains(id);
		y = expandRow(ctx, id, bds.title, bds.get().size() + " custom", open, x, y, w, clipTop, clipBot, mx, my);
		if (!open) return y;

		int ix = x + 8, iw = w - 8;
		if (blocks.isEmpty()) {
			ctx.drawString(textRenderer, "Add blocks first", ix + 2, y + 2, CrimsonTheme.TEXT_MUTED);
			return y + 14;
		}
		for (Block block : blocks) {
			String bid = id + "/" + BuiltInRegistries.BLOCK.getKey(block);
			T custom = bds.get().get(block);
			boolean bopen = openColors.contains(bid);
			int rowY = y;
			y = expandRow(ctx, bid, block.getName().getString(), custom != null ? "Custom" : "Default", bopen, ix, y, custom != null ? iw - 20 : iw,
					clipTop, clipBot, mx, my);
			if (custom != null) {
				boolean delHov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, ix + iw - 16, rowY, 16, ROW_H);
				ctx.drawString(textRenderer, "✕", ix + iw - 12, rowY + 6, delHov ? CrimsonTheme.CRIMSON_BRIGHT : CrimsonTheme.TEXT_MUTED);
				addClippedClick(ix + iw - 16, rowY, 16, ROW_H, clipTop, clipBot, () -> {
					bds.get().remove(block);
					pendingBlockData.remove(bid);
					bds.onChanged();
				});
			}
			if (!bopen) continue;
			T data = custom;
			if (data == null) {
				@SuppressWarnings("unchecked")
				T pending = (T) pendingBlockData.get(bid);
				if (pending == null) {
					pending = bds.defaultData.get().copy();
					pendingBlockData.put(bid, pending);
				}
				data = pending;
			} else {
				pendingBlockData.remove(bid);
			}
			y = settingGroups(ctx, bid, data.createSettings(block, bds), ix + 8, y, iw - 8, clipTop, clipBot, mx, my);
		}
		return y;
	}

	/** Card that toggles {@code id} in the open set; {@code value} is shown on the right. */
	private int expandRow(GuiGraphics ctx, String id, String title, String value, boolean open, int x, int y, int w,
						  int clipTop, int clipBot, int mx, int my) {
		boolean hov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, x, y, w, ROW_H);
		CrimsonTheme.drawCard(ctx, x, y, w, ROW_H, hov || open, 0);
		String v = trimToWidth(value, Math.max(30, w / 2 - 8));
		int vw = textRenderer.width(v);
		ctx.drawString(textRenderer, trimToWidth(title, w - vw - 24), x + 8, y + 6, hov || open ? CrimsonTheme.TEXT_PRIMARY : CrimsonTheme.TEXT_SECONDARY);
		ctx.drawString(textRenderer, v, x + w - vw - 8, y + 6, CrimsonTheme.CRIMSON_BRIGHT);
		addClippedClick(x, y, w, ROW_H, clipTop, clipBot, () -> {
			if (!openColors.remove(id)) openColors.add(id);
		});
		return y + ROW_H + 3;
	}

	private int doubleRow(GuiGraphics ctx, String id, DoubleSetting ds, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		double lo = Math.max(ds.min, ds.sliderMin);
		double hi = Math.min(ds.max, ds.sliderMax);
		if (hi <= lo) hi = lo + 1;
		final double fLo = lo, fHi = hi;
		double shown = pendingDoubles.getOrDefault(id, ds.get());
		int pos = (int) Math.round((shown - lo) / (hi - lo) * 1000.0);
		String badge = String.format(Locale.ROOT, "%." + Math.max(0, ds.decimalPlaces) + "f", shown);
		double scale = Math.pow(10, Math.max(0, ds.decimalPlaces));
		IntConsumer apply = v -> {
			pendingDoubles.remove(id);
			ds.set(Math.round((fLo + (fHi - fLo) * v / 1000.0) * scale) / scale);
		};
		IntConsumer preview = ds.onSliderRelease
				? v -> pendingDoubles.put(id, Math.round((fLo + (fHi - fLo) * v / 1000.0) * scale) / scale)
				: apply;
		return drawSliderCard(ctx, id, x, y, w, ds.title, badge, pos, 0, 1000, clipTop, clipBot, mx, my, preview, apply);
	}

	private int colorRow(GuiGraphics ctx, String id, ColorSetting cs, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		return colorEditor(ctx, id, cs.title, cs.get(), cs::onChanged, x, y, w, clipTop, clipBot, mx, my);
	}

	/** Color swatch row; expands to RGBA sliders and the rainbow toggle. {@code changed} runs after every edit. */
	private int colorEditor(GuiGraphics ctx, String id, String title, SettingColor c, Runnable changed, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		boolean open = openColors.contains(id);
		boolean hov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, x, y, w, ROW_H);
		CrimsonTheme.drawCard(ctx, x, y, w, ROW_H, hov || open, 0);
		ctx.drawString(textRenderer, trimToWidth(title, w - 50), x + 8, y + 6, hov ? CrimsonTheme.TEXT_PRIMARY : CrimsonTheme.TEXT_SECONDARY);
		int sw = 22;
		CrimsonTheme.drawRoundedRect(ctx, x + w - sw - 6, y + 5, sw, 10, 3.0F, 0xFF000000 | (c.getPacked() & 0xFFFFFF));
		CrimsonTheme.drawRoundedOutline(ctx, x + w - sw - 6, y + 5, sw, 10, 3.0F, 0.55F, CrimsonTheme.BORDER_SUBTLE);
		addClippedClick(x, y, w, ROW_H, clipTop, clipBot, () -> {
			if (!openColors.remove(id)) openColors.add(id);
		});
		y += ROW_H + 3;
		if (!open) return y;

		int ix = x + 6, iw = w - 6;
		y = channel(ctx, id + "/r", "Red", c.r, ix, y, iw, clipTop, clipBot, mx, my, v -> { c.r = v; changed.run(); });
		y = channel(ctx, id + "/g", "Green", c.g, ix, y, iw, clipTop, clipBot, mx, my, v -> { c.g = v; changed.run(); });
		y = channel(ctx, id + "/b", "Blue", c.b, ix, y, iw, clipTop, clipBot, mx, my, v -> { c.b = v; changed.run(); });
		y = channel(ctx, id + "/a", "Alpha", c.a, ix, y, iw, clipTop, clipBot, mx, my, v -> { c.a = v; changed.run(); });
		return drawToggleCard(ctx, ix, y, iw, "Rainbow", c.rainbow, clipTop, clipBot, mx, my, () -> {
			c.rainbow = !c.rainbow;
			changed.run();
		});
	}

	/** Color list (Meteor: ColorListSetting screen): one color editor per entry, remove buttons and "+ Color". */
	private int colorListRow(GuiGraphics ctx, String id, ColorListSetting cls, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		boolean open = openColors.contains(id);
		List<SettingColor> colors = cls.get();
		y = expandRow(ctx, id, cls.title, colors.size() + " colors", open, x, y, w, clipTop, clipBot, mx, my);
		if (!open) return y;

		int ix = x + 8, iw = w - 8;
		for (int i = 0; i < colors.size(); i++) {
			SettingColor c = colors.get(i);
			int rowY = y;
			y = colorEditor(ctx, id + "/" + i, "#" + i, c, cls::onChanged, ix, y, iw - 20, clipTop, clipBot, mx, my);
			final int index = i;
			boolean delHov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, ix + iw - 16, rowY, 16, ROW_H);
			ctx.drawString(textRenderer, "✕", ix + iw - 12, rowY + 6, delHov ? CrimsonTheme.CRIMSON_BRIGHT : CrimsonTheme.TEXT_MUTED);
			addClippedClick(ix + iw - 16, rowY, 16, ROW_H, clipTop, clipBot, () -> {
				if (index < cls.get().size()) {
					cls.get().remove(index);
					cls.onChanged();
				}
			});
		}
		int half = (iw - 4) / 2;
		drawActionBtn(ctx, ix, y, half, 16, "+ Color", CrimsonTheme.CRIMSON_DARK, clipTop, clipBot, mx, my, () -> {
			cls.get().add(new SettingColor());
			cls.onChanged();
		});
		drawActionBtn(ctx, ix + half + 4, y, iw - half - 4, 16, "Reset", CrimsonTheme.CRIMSON_DARK, clipTop, clipBot, mx, my, cls::reset);
		return y + 22;
	}

	// ------------------------------------------------------------------ HUD (Meteor: HudTab, HudElementScreen, AddHudElementScreen)

	static boolean hudReady() {
		try {
			return Systems.get(Hud.class) != null;
		} catch (Throwable t) {
			return false;
		}
	}

	private int hudPanel(GuiGraphics ctx, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		if (!hudReady()) {
			ctx.drawString(textRenderer, "HUD not loaded", x + 6, y + 2, CrimsonTheme.TEXT_MUTED);
			return y + 14;
		}
		Hud hud = Hud.get();

		y = drawToggleCard(ctx, x, y, w, "HUD active", hud.active, clipTop, clipBot, mx, my, () -> {
			hud.active = !hud.active;
			hud.save();
		});

		int third = (w - 8) / 3;
		drawActionBtn(ctx, x, y, third, 16, "Editor", CrimsonTheme.CRIMSON, clipTop, clipBot, mx, my, () -> {
			hud.save();
			client.setScreen(new HudEditorScreen(dash));
		});
		drawActionBtn(ctx, x + third + 4, y, third, 16, "Meteor layout", CrimsonTheme.CRIMSON_DARK, clipTop, clipBot, mx, my, () -> {
			hud.resetToDefaultElementsNow();
			VoidDashboardScreen.expandedHudElement = null;
			hud.save();
		});
		drawActionBtn(ctx, x + 2 * (third + 4), y, w - 2 * (third + 4), 16, "Clear", CrimsonTheme.CRIMSON_DARK, clipTop, clipBot, mx, my, () -> {
			for (HudElement e : new ArrayList<>(hud.getElements())) hud.remove(e);
			VoidDashboardScreen.expandedHudElement = null;
			hud.save();
		});
		y += 22;

		String gid = "hud/global";
		boolean gopen = openColors.contains(gid);
		y = expandRow(ctx, gid, "Global settings", gopen ? "−" : "+", gopen, x, y, w, clipTop, clipBot, mx, my);
		if (gopen) y = settingGroups(ctx, gid, hud.settings, x + 8, y, w - 8, clipTop, clipBot, mx, my);

		y += 4;
		CrimsonTheme.drawSectionHeader(ctx, textRenderer, x, y, w, "ELEMENTS (" + hud.getElements().size() + ")");
		y += 18;
		if (hud.getElements().isEmpty()) {
			ctx.drawString(textRenderer, "No elements, add one below or load the Meteor layout", x + 6, y + 2, CrimsonTheme.TEXT_MUTED);
			y += 16;
		}
		for (HudElement e : new ArrayList<>(hud.getElements())) y = hudElementRow(ctx, hud, e, x, y, w, clipTop, clipBot, mx, my);

		y += 4;
		CrimsonTheme.drawSectionHeader(ctx, textRenderer, x, y, w, "ADD ELEMENT");
		y += 18;
		for (HudElementInfo<?> info : hud.infos.values()) y = hudAddRow(ctx, hud, info, x, y, w, clipTop, clipBot, mx, my);
		return y;
	}

	private int hudElementRow(GuiGraphics ctx, Hud hud, HudElement e, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		boolean open = VoidDashboardScreen.expandedHudElement == e;
		boolean hov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, x, y, w, ROW_H);
		CrimsonTheme.drawCard(ctx, x, y, w, ROW_H, hov || open, e.isActive() ? CrimsonTheme.CRIMSON : 0);
		String pos = e.box.xAnchor + " " + e.box.yAnchor;
		ctx.drawString(textRenderer, trimToWidth(e.info.title, w - 76), x + 8, y + 6, e.isActive() || hov ? CrimsonTheme.TEXT_PRIMARY : CrimsonTheme.TEXT_SECONDARY);
		int pw = textRenderer.width(pos);
		int px = x + w - 62 - pw;
		if (px > x + 8 + textRenderer.width(e.info.title) + 6) ctx.drawString(textRenderer, pos, px, y + 6, CrimsonTheme.TEXT_MUTED);
		CrimsonTheme.drawPillSwitch(ctx, x + w - 36, y + 3, e.isActive(), hov);
		boolean delHov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, x + w - 56, y, 16, ROW_H);
		ctx.drawString(textRenderer, "✕", x + w - 52, y + 6, delHov ? CrimsonTheme.CRIMSON_BRIGHT : CrimsonTheme.TEXT_MUTED);
		if (hov && !e.info.description.isEmpty()) dash.hoveredCustomTip = e.info.description;

		addClippedClick(x, y, w, ROW_H, clipTop, clipBot, () -> VoidDashboardScreen.expandedHudElement = open ? null : e);
		addClippedClick(x + w - 40, y, 40, ROW_H, clipTop, clipBot, () -> {
			e.toggle();
			hud.save();
		});
		addClippedClick(x + w - 56, y, 16, ROW_H, clipTop, clipBot, () -> {
			e.remove();
			if (VoidDashboardScreen.expandedHudElement == e) VoidDashboardScreen.expandedHudElement = null;
			hud.save();
		});
		y += ROW_H + 3;
		if (!open) return y;

		int ix = x + 8, iw = w - 8;
		String id = "hud/" + System.identityHashCode(e);
		y = settingGroups(ctx, id, e.settings, ix, y, iw, clipTop, clipBot, mx, my);
		if (e instanceof KeyboardHud kb && kb.isCustomPreset()) y = keyboardKeys(ctx, id, kb, ix, y, iw, clipTop, clipBot, mx, my);

		int half = (iw - 4) / 2;
		drawActionBtn(ctx, ix, y, half, 16, "Reset settings", CrimsonTheme.CRIMSON_DARK, clipTop, clipBot, mx, my, () -> {
			e.settings.reset();
			hud.save();
		});
		drawActionBtn(ctx, ix + half + 4, y, iw - half - 4, 16, e.autoAnchors ? "Anchors: auto" : "Anchors: fixed", CrimsonTheme.CRIMSON_DARK,
				clipTop, clipBot, mx, my, () -> {
					e.autoAnchors = !e.autoAnchors;
					if (e.autoAnchors) e.box.updateAnchors();
				});
		return y + 22;
	}

	// ------------------------------------------------------------------ Accounts (Meteor: AccountsScreen, WAccount, Add*AccountScreen)

	static boolean accountsReady() {
		try {
			return Systems.get(Accounts.class) != null;
		} catch (Throwable t) {
			return false;
		}
	}

	/** Text boxes of the "add account" rows; committing the text (Enter) adds the account. */
	private final StringSetting addCracked = accountInput("cracked", value -> {
		String username = value.trim();
		if (username.isEmpty()) return;
		/// @see net.minecraft.util.StringUtil#isValidPlayerName
		if (username.length() > 16 || !username.chars().allMatch(c -> c > 32 && c < 127)) {
			AccountsController.status = "Usernames are 1-16 characters without spaces";
			AccountsController.statusError = true;
			return;
		}
		AccountsController.add(new CrackedAccount(username));
	});
	private final StringSetting addSession = accountInput("session", value -> {
		if (!value.isBlank()) AccountsController.add(new SessionAccount(value.trim()));
	});
	private final StringSetting addAltening = accountInput("altening", value -> {
		if (!value.isBlank()) AccountsController.add(new TheAlteningAccount(value.trim()));
	});
	/** Account whose remove button was clicked once (second click removes, Meteor: WConfirmedMinus). */
	private Account<?> confirmRemove;

	private static StringSetting accountInput(String name, java.util.function.Consumer<String> onCommit) {
		return new StringSetting.Builder().name(name).defaultValue("").onChanged(onCommit).build();
	}

	private int accountsPanel(GuiGraphics ctx, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		if (!accountsReady()) {
			ctx.drawString(textRenderer, "Accounts not loaded", x + 6, y + 2, CrimsonTheme.TEXT_MUTED);
			return y + 14;
		}

		// current session
		CrimsonTheme.drawCard(ctx, x, y, w, ROW_H, false, CrimsonTheme.EMERALD);
		String user = client.getUser().getName();
		ctx.drawString(textRenderer, "Logged in as", x + 8, y + 6, CrimsonTheme.TEXT_SECONDARY);
		ctx.drawString(textRenderer, trimToWidth(user, w - 90), x + 14 + textRenderer.width("Logged in as"), y + 6, CrimsonTheme.TEXT_PRIMARY);
		y += ROW_H + 3;

		String status = AccountsController.busy() && AccountsController.status.isEmpty() ? "Working..." : AccountsController.status;
		if (!status.isEmpty()) {
			int color = AccountsController.statusError ? CrimsonTheme.CRIMSON_BRIGHT : CrimsonTheme.TEXT_MUTED;
			ctx.drawString(textRenderer, trimToWidth((AccountsController.busy() ? "… " : "") + status, w - 8), x + 4, y + 2, color);
			y += 14;
		}

		y += 2;
		List<Account<?>> list = new ArrayList<>();
		for (Account<?> account : Accounts.get()) list.add(account);
		CrimsonTheme.drawSectionHeader(ctx, textRenderer, x, y, w, "ACCOUNTS (" + list.size() + ")");
		y += 18;
		if (list.isEmpty()) {
			ctx.drawString(textRenderer, "No accounts yet, add one below", x + 6, y + 2, CrimsonTheme.TEXT_MUTED);
			y += 16;
		}
		for (Account<?> account : list) y = accountRow(ctx, account, user, x, y, w, clipTop, clipBot, mx, my);

		y += 4;
		CrimsonTheme.drawSectionHeader(ctx, textRenderer, x, y, w, "ADD ACCOUNT");
		y += 18;
		y = accountInputRow(ctx, addCracked, "Cracked", "username", x, y, w, clipTop, clipBot, mx, my);
		y = accountInputRow(ctx, addSession, "Session", "access token", x, y, w, clipTop, clipBot, mx, my);
		y = accountInputRow(ctx, addAltening, "TheAltening", "token", x, y, w, clipTop, clipBot, mx, my);

		if (!AccountsController.microsoftPending) {
			drawActionBtn(ctx, x, y, w, 16, "Microsoft (browser login)", CrimsonTheme.CRIMSON, clipTop, clipBot, mx, my, AccountsController::startMicrosoft);
			y += 22;
		} else {
			String url = AccountsController.microsoftUrl;
			int half = (w - 4) / 2;
			drawActionBtn(ctx, x, y, half, 16, url == null ? "Opening browser..." : "Copy link", CrimsonTheme.CRIMSON, clipTop, clipBot, mx, my, () -> {
				if (url != null) client.keyboardHandler.setClipboard(url);
			});
			drawActionBtn(ctx, x + half + 4, y, w - half - 4, 16, "Cancel", CrimsonTheme.CRIMSON_DARK, clipTop, clipBot, mx, my, AccountsController::cancelMicrosoft);
			y += 22;
			ctx.drawString(textRenderer, trimToWidth("If the link does not open, copy it into your browser", w - 8), x + 4, y, CrimsonTheme.TEXT_MUTED);
			y += 14;
		}
		return y;
	}

	private int accountRow(GuiGraphics ctx, Account<?> account, String user, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		boolean current = user.equalsIgnoreCase(account.getUsername());
		boolean hov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, x, y, w, ROW_H);
		CrimsonTheme.drawCard(ctx, x, y, w, ROW_H, hov, current ? CrimsonTheme.EMERALD : 0);

		// head
		PlayerHeadUtils.Skin head = account.getCache().getHeadTexture();
		if (head != null) {
			PlayerHeadUtils.drawHead(ctx, head, x + 5, y + 3, 14);
		} else {
			CrimsonTheme.drawRoundedRect(ctx, x + 5, y + 3, 14, 14, 3.0F, CrimsonTheme.BG_INPUT);
			String initial = account.getUsername().isEmpty() ? "?" : account.getUsername().substring(0, 1).toUpperCase(Locale.ROOT);
			ctx.drawString(textRenderer, initial, x + 12 - textRenderer.width(initial) / 2, y + 6, CrimsonTheme.TEXT_SECONDARY);
		}

		// buttons from the right: remove, login, copy token
		int bx = x + w - 4;
		boolean confirming = confirmRemove == account;
		int rw = confirming ? 46 : 16;
		bx -= rw;
		drawActionBtn(ctx, bx, y + 2, rw, 16, confirming ? "Sure?" : "✕", CrimsonTheme.CRIMSON_DARK, clipTop, clipBot, mx, my, () -> {
			if (confirmRemove == account) {
				confirmRemove = null;
				AccountsController.remove(account);
			} else {
				confirmRemove = account;
			}
		});
		bx -= 44;
		drawActionBtn(ctx, bx, y + 2, 40, 16, AccountsController.busy() ? "..." : "Login", CrimsonTheme.CRIMSON, clipTop, clipBot, mx, my,
				() -> AccountsController.login(account));
		if (account instanceof TokenAccount token) {
			bx -= 44;
			drawActionBtn(ctx, bx, y + 2, 40, 16, "Token", CrimsonTheme.CRIMSON_DARK, clipTop, clipBot, mx, my, () -> {
				client.keyboardHandler.setClipboard(token.getToken());
				AccountsController.status = "Copied the " + account.getType() + " token of " + account.getUsername();
				AccountsController.statusError = false;
			});
			if (hov && inRect(mx, my, bx, y + 2, 40, 16)) dash.hoveredCustomTip = "Copy the token to the clipboard";
		}

		String type = "(" + account.getType() + ")";
		int tw = textRenderer.width(type);
		int nameX = x + 24;
		int typeX = bx - 6 - tw;
		ctx.drawString(textRenderer, trimToWidth(account.getUsername(), Math.max(20, typeX - nameX - 6)), nameX, y + 6,
				current ? CrimsonTheme.EMERALD : (hov ? CrimsonTheme.TEXT_PRIMARY : CrimsonTheme.TEXT_SECONDARY));
		if (typeX > nameX + 30) ctx.drawString(textRenderer, type, typeX, y + 6, CrimsonTheme.TEXT_MUTED);
		return y + ROW_H + 3;
	}

	private int accountInputRow(GuiGraphics ctx, StringSetting input, String title, String hint, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		if (dash.editingString == input) return textEditRow(ctx, title, x, y, w, mx, my);
		return valueRow(ctx, x, y, w, "Add " + title, "+ " + hint, false, clipTop, clipBot, mx, my, () -> dash.beginTextEdit(input, ""));
	}

	// ------------------------------------------------------------------ Baritone (Meteor: PathManagerTab)

	/** Baritone's values are read into the wrappers once per dashboard (Meteor: PathManagerTab calls onActivated). */
	private boolean baritoneSynced;

	private int baritonePanel(GuiGraphics ctx, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		if (!BaritoneUtils.IS_AVAILABLE) {
			ctx.drawString(textRenderer, "Baritone is not installed.", x + 6, y + 2, CrimsonTheme.TEXT_SECONDARY);
			ctx.drawString(textRenderer, trimToWidth("Install a Baritone api-fabric build for this Minecraft version", w - 12), x + 6, y + 16, CrimsonTheme.TEXT_MUTED);
			ctx.drawString(textRenderer, trimToWidth("to enable Excavator, Swarm pathing and click-to-path.", w - 12), x + 6, y + 28, CrimsonTheme.TEXT_MUTED);
			return y + 44;
		}
		IPathManager.ISettings pathSettings = PathManagers.get().getSettings();
		Settings settings = pathSettings.get();
		if (!baritoneSynced) {
			baritoneSynced = true;
			settings.onActivated();
		}

		ctx.drawString(textRenderer, trimToWidth("Path manager: " + PathManagers.get().getName(), w - 8), x + 4, y + 2, CrimsonTheme.TEXT_MUTED);
		y += 14;
		drawActionBtn(ctx, x, y, w, 16, "Save to Baritone settings.txt", CrimsonTheme.CRIMSON, clipTop, clipBot, mx, my, pathSettings::save);
		y += 22;
		return settingGroups(ctx, "baritone", settings, x, y, w, clipTop, clipBot, mx, my);
	}

	/** Custom keys of the Keyboard HUD (Meteor: KeyboardHud#fillTable + CustomKeySettingScreen). */
	private int keyboardKeys(GuiGraphics ctx, String id, KeyboardHud kb, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		ctx.drawString(textRenderer, "Custom keys", x + 2, y + 2, CrimsonTheme.TEXT_MUTED);
		y += 13;
		for (KeyboardHud.Key key : new ArrayList<>(kb.getCustomKeys())) {
			String kid = id + "/key/" + System.identityHashCode(key);
			boolean open = openColors.contains(kid);
			int rowY = y;
			y = expandRow(ctx, kid, "Key", key.keybind.toString(), open, x, y, w - 20, clipTop, clipBot, mx, my);
			boolean delHov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, x + w - 16, rowY, 16, ROW_H);
			ctx.drawString(textRenderer, "✕", x + w - 12, rowY + 6, delHov ? CrimsonTheme.CRIMSON_BRIGHT : CrimsonTheme.TEXT_MUTED);
			addClippedClick(x + w - 16, rowY, 16, ROW_H, clipTop, clipBot, () -> {
				kb.removeCustomKey(key);
				openColors.remove(kid);
				keySettings.remove(key);
			});
			if (open) {
				Settings ks = keySettings.computeIfAbsent(key, kb::createKeySettings);
				y = settingGroups(ctx, kid, ks, x + 8, y, w - 8, clipTop, clipBot, mx, my);
			}
		}
		int half = (w - 4) / 2;
		drawActionBtn(ctx, x, y, half, 16, "+ Key", CrimsonTheme.CRIMSON_DARK, clipTop, clipBot, mx, my, kb::addCustomKey);
		drawActionBtn(ctx, x + half + 4, y, w - half - 4, 16, "Reset keys", CrimsonTheme.CRIMSON_DARK, clipTop, clipBot, mx, my, () -> {
			kb.resetCustomKeys();
			keySettings.clear();
		});
		return y + 22;
	}

	/** One element type: "+" adds it in the middle of the screen; the presets open underneath. */
	private int hudAddRow(GuiGraphics ctx, Hud hud, HudElementInfo<?> info, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		String id = "hud/add/" + info.name;
		boolean presets = info.hasPresets();
		boolean open = presets && openColors.contains(id);
		boolean hov = inClip(mx, my, clipTop, clipBot) && inRect(mx, my, x, y, w, ROW_H);
		CrimsonTheme.drawCard(ctx, x, y, w, ROW_H, hov || open, 0);
		ctx.drawString(textRenderer, trimToWidth(info.title, w - 90), x + 8, y + 6, hov ? CrimsonTheme.TEXT_PRIMARY : CrimsonTheme.TEXT_SECONDARY);
		if (presets) {
			String pl = info.presets.size() + " presets " + (open ? "−" : "+");
			ctx.drawString(textRenderer, pl, x + w - 34 - textRenderer.width(pl), y + 6, CrimsonTheme.TEXT_MUTED);
		}
		if (hov && !info.description.isEmpty()) dash.hoveredCustomTip = info.description;
		if (presets) addClippedClick(x, y, w - 30, ROW_H, clipTop, clipBot, () -> {
			if (!openColors.remove(id)) openColors.add(id);
		});
		drawActionBtn(ctx, x + w - 26, y + 2, 22, 16, "+", CrimsonTheme.CRIMSON, clipTop, clipBot, mx, my, () -> {
			hud.add(info, newElementX(), newElementY());
			hud.save();
		});
		y += ROW_H + 3;
		if (!open) return y;

		int cols = 2;
		int bw = (w - 8 - 4 * (cols - 1)) / cols;
		int i = 0;
		for (HudElementInfo<?>.Preset preset : info.presets) {
			int col = i % cols;
			drawActionBtn(ctx, x + 8 + col * (bw + 4), y, bw, 16, trimToWidth(preset.title, bw - 6), CrimsonTheme.CRIMSON_DARK, clipTop, clipBot, mx, my, () -> {
				hud.add(preset, newElementX(), newElementY());
				hud.save();
			});
			if (col == cols - 1) y += 19;
			i++;
		}
		if (i % cols != 0) y += 19;
		return y + 3;
	}

	private static int newElementX() {
		return com.axell.voidclient.client.meteor.utils.Utils.getWindowWidth() / 2;
	}

	private static int newElementY() {
		return com.axell.voidclient.client.meteor.utils.Utils.getWindowHeight() / 2;
	}

	private int channel(GuiGraphics ctx, String id, String label, int value, int x, int y, int w, int clipTop, int clipBot, int mx, int my, IntConsumer set) {
		return drawSliderCard(ctx, id, x, y, w, label, String.valueOf(value), value, 0, 255, clipTop, clipBot, mx, my, set, set);
	}

	private int stringRow(GuiGraphics ctx, StringSetting ss, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		return textSettingRow(ctx, ss, ss.title, ss.get(), x, y, w, clipTop, clipBot, mx, my);
	}

	/** Value row that turns into a text box on click; the text is applied with Setting#parse on Enter. */
	private int textSettingRow(GuiGraphics ctx, Setting<?> st, String title, String value, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		if (dash.editingString != st) {
			String v = value.isEmpty() ? "-" : value;
			return valueRow(ctx, x, y, w, title, v, false, clipTop, clipBot, mx, my, () -> dash.beginTextEdit(st, value));
		}
		return textEditRow(ctx, title, x, y, w, mx, my);
	}

	private int textEditRow(GuiGraphics ctx, String title, int x, int y, int w, int mx, int my) {
		CrimsonTheme.drawCard(ctx, x, y, w, ROW_H, true, CrimsonTheme.CRIMSON);
		int titleW = Math.min(w / 2, textRenderer.width(title));
		ctx.drawString(textRenderer, trimToWidth(title, w / 2), x + 8, y + 6, CrimsonTheme.TEXT_PRIMARY);
		int bx = x + 8 + titleW + 8;
		int bw = Math.max(30, x + w - 6 - bx);
		CrimsonTheme.drawRoundedRect(ctx, bx, y + 3, bw, 14, 4.0F, CrimsonTheme.BG_INPUT);
		CrimsonTheme.drawRoundedOutline(ctx, bx, y + 3, bw, 14, 4.0F, 0.55F, CrimsonTheme.CRIMSON_BRIGHT);
		dash.placeStringInput(bx + 4, y + 6, bw - 8);
		dash.stringInput.render(ctx, mx, my, 0.0F);
		return y + ROW_H + 3;
	}

	private static String num(double d) {
		if (d == Math.rint(d) && Math.abs(d) < 1e9) return String.valueOf((long) d);
		String s = String.format(Locale.ROOT, "%.3f", d);
		s = s.replaceAll("0+$", "");
		return s.endsWith(".") ? s.substring(0, s.length() - 1) : s;
	}

	/** x, y, z as text plus a button that takes the player's block position. */
	private int blockPosRow(GuiGraphics ctx, BlockPosSetting bs, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		if (dash.editingString == bs) return textEditRow(ctx, bs.title, x, y, w, mx, my);
		BlockPos p = bs.get();
		String v = p.getX() + ", " + p.getY() + ", " + p.getZ();
		int bw = 40;
		valueRow(ctx, x, y, w - bw - 4, bs.title, v, false, clipTop, clipBot, mx, my, () -> dash.beginTextEdit(bs, v));
		drawActionBtn(ctx, x + w - bw, y + 2, bw, 16, "Here", CrimsonTheme.CRIMSON_DARK, clipTop, clipBot, mx, my, () -> {
			Minecraft mc = Minecraft.getInstance();
			if (mc.player != null) bs.set(mc.player.blockPosition());
		});
		return y + ROW_H + 3;
	}

	/** Card with the title left and the current value right; click runs {@code onClick} (null = read-only). */
	private int valueRow(GuiGraphics ctx, int x, int y, int w, String title, String value, boolean highlight,
						 int clipTop, int clipBot, int mx, int my, Runnable onClick) {
		boolean hov = onClick != null && inClip(mx, my, clipTop, clipBot) && inRect(mx, my, x, y, w, ROW_H);
		CrimsonTheme.drawCard(ctx, x, y, w, ROW_H, hov || highlight, highlight ? CrimsonTheme.GOLD : 0);
		int maxValueW = Math.max(30, w / 2 - 8);
		String v = trimToWidth(value, maxValueW);
		int vw = textRenderer.width(v);
		ctx.drawString(textRenderer, trimToWidth(title, w - vw - 24), x + 8, y + 6, hov ? CrimsonTheme.TEXT_PRIMARY : CrimsonTheme.TEXT_SECONDARY);
		ctx.drawString(textRenderer, v, x + w - vw - 8, y + 6, highlight ? CrimsonTheme.GOLD : (onClick == null ? CrimsonTheme.TEXT_MUTED : CrimsonTheme.CRIMSON_BRIGHT));
		if (onClick != null) addClippedClick(x, y, w, ROW_H, clipTop, clipBot, onClick);
		return y + ROW_H + 3;
	}

	@SuppressWarnings({"unchecked", "rawtypes"})
	private static void cycle(EnumSetting es) {
		Enum<?> cur = (Enum<?>) es.get();
		Object[] values = cur.getDeclaringClass().getEnumConstants();
		es.set(values[(cur.ordinal() + 1) % values.length]);
	}

	private static String idText(Object value) {
		if (value instanceof Collection<?> c) {
			StringJoiner j = new StringJoiner(", ");
			for (Object o : c) j.add(shortId(o));
			return j.toString();
		}
		return value == null ? "" : shortId(value);
	}

	/** Registry id without the "minecraft:" namespace. */
	private static String shortId(Object o) {
		if (o instanceof com.axell.voidclient.client.meteor.systems.modules.Module m) return m.name;
		Identifier key = null;
		if (o instanceof Block b) key = BuiltInRegistries.BLOCK.getKey(b);
		else if (o instanceof Item i) key = BuiltInRegistries.ITEM.getKey(i);
		else if (o instanceof EntityType<?> e) key = BuiltInRegistries.ENTITY_TYPE.getKey(e);
		else if (o instanceof ParticleType<?> p) key = BuiltInRegistries.PARTICLE_TYPE.getKey(p);
		else if (o instanceof net.minecraft.world.level.block.entity.BlockEntityType<?> be) key = BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(be);
		else if (o instanceof net.minecraft.world.effect.MobEffect e) key = BuiltInRegistries.MOB_EFFECT.getKey(e);
		else if (o instanceof ResourceKey<?> rk) key = rk.identifier();
		else if (o instanceof net.minecraft.sounds.SoundEvent se) key = BuiltInRegistries.SOUND_EVENT.getKey(se);
		else if (o instanceof net.minecraft.world.inventory.MenuType<?> mt) key = BuiltInRegistries.MENU.getKey(mt);
		else if (o instanceof net.minecraft.network.protocol.PacketType<?> pt) return pt.toString(); // "clientbound/minecraft:..."
		else if (o instanceof java.io.File f) return f.getPath();
		if (key == null) return String.valueOf(o);
		return "minecraft".equals(key.getNamespace()) ? key.getPath() : key.toString();
	}

	private static String summary(Object value) {
		if (value instanceof Collection<?> c) return c.size() + " selected";
		if (value instanceof Block b) return b.getName().getString();
		if (value instanceof Item i) return new ItemStack(i).getHoverName().getString();
		return String.valueOf(value);
	}
}
