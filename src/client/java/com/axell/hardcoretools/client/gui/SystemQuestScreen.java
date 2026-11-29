package com.axell.hardcoretools.client.gui;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.lwjgl.glfw.GLFW;

import com.axell.hardcoretools.client.ClientStateSnapshot;
import com.axell.hardcoretools.client.HardcoreToolsClient;
import com.axell.hardcoretools.client.SystemQuestClientController;
import com.axell.hardcoretools.feature.SystemQuestFeature;
import com.axell.hardcoretools.network.HardcoreNetworking;
import com.google.gson.JsonObject;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;

public class SystemQuestScreen extends Screen {
	private static final String[] SUB_TABS = {"STATUS", "QUESTS", "SYSTEM STORE"};

	private record ClickZone(int x, int y, int w, int h, Runnable action) {
		boolean contains(double mx, double my) {
			return mx >= x && mx < x + w && my >= y && my < y + h;
		}
	}

	private final long openMs = System.currentTimeMillis();
	private final List<ClickZone> clickZones = new ArrayList<>();
	private int winX, winY, winW, winH;
	private double scrollY = 0.0;
	private double targetScrollY = 0.0;
	private int maxScrollY = 0;
	private long lastFrameNs = System.nanoTime();

	public SystemQuestScreen() {
		super(Text.literal("The System"));
	}

	@Override
	protected void init() {
		this.winW = MathHelper.clamp(this.width - 28, 340, 476);
		this.winH = MathHelper.clamp(this.height - 24, 232, 308);
		this.winX = (this.width - this.winW) / 2;
		this.winY = (this.height - this.winH) / 2;
	}

	@Override
	public boolean shouldPause() {
		return false;
	}

	@Override
	public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
		// Subtle dark cyan-tinted world dim so the hologram pops while keeping live world visible
		context.fillGradient(0, 0, this.width, this.height, 0x58020812, 0x78030D1C);
	}

	@Override
	public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
		this.renderBackground(ctx, mouseX, mouseY, delta);
		this.clickZones.clear();

		long nowNs = System.nanoTime();
		float dt = MathHelper.clamp((nowNs - this.lastFrameNs) / 1_000_000_000.0F, 0.0F, 0.05F);
		this.lastFrameNs = nowNs;
		this.scrollY += (this.targetScrollY - this.scrollY) * (1.0D - Math.exp(-dt * 18.0D));

		ClientStateSnapshot s = ClientStateSnapshot.INSTANCE;
		long elapsedOpen = Math.max(0L, System.currentTimeMillis() - this.openMs);
		float openT = MathHelper.clamp(elapsedOpen / 190.0F, 0.0F, 1.0F);
		float openEase = 1.0F - (float) Math.pow(1.0F - openT, 3.0D);

		long syncAgeSec = Math.max(0L, (System.currentTimeMillis() - s.systemSyncTimestampMs) / 1000L);
		int livePenalty = Math.max(0, s.penaltySecsLeft - (int) syncAgeSec);
		int windowAccent = (livePenalty > 0)
				? SystemQuestClientController.HOLO_URGENT_RED
				: SystemQuestClientController.HOLO_CYAN_NEON;

		float cx = this.width * 0.5F;
		float cy = this.height * 0.5F;
		float curH = Math.max(4.0F, this.winH * openEase);
		float curY = cy - curH * 0.5F;

		// Horizontal hologram laser slit flash on open
		if (openEase < 0.96F) {
			float halfBeam = this.winW * 0.56F;
			GuiVectorRenderer.drawLineSegment(ctx, true,
					cx - halfBeam, cy, cx + halfBeam, cy,
					3.6F * (1.0F - openEase * 0.7F),
					SystemQuestClientController.withAlpha(windowAccent, 0.9F),
					0xFFFFFFFF);
		}

		SystemQuestClientController.drawHologramWindow(
				ctx, this.winX, curY, this.winW, curH, windowAccent, openEase, true
		);

		if (openEase < 0.78F) {
			return;
		}

		if (!s.systemAwakened) {
			renderQualificationPrompt(ctx, mouseX, mouseY);
			return;
		}

		renderHeaderAndTabs(ctx, s, mouseX, mouseY, windowAccent);

		int bodyX = this.winX + 12;
		int bodyY = this.winY + 52;
		int bodyW = this.winW - 24;
		int bodyH = this.winH - 64;

		ctx.enableScissor(bodyX - 2, bodyY, bodyX + bodyW + 2, bodyY + bodyH);
		int contentEnd = switch (s.systemActiveSubTab) {
			case 1 -> renderQuestsTab(ctx, s, bodyX, bodyY - (int) Math.round(this.scrollY), bodyW, bodyY, bodyY + bodyH, mouseX, mouseY);
			case 2 -> renderStoreTab(ctx, s, bodyX, bodyY - (int) Math.round(this.scrollY), bodyW, bodyY, bodyY + bodyH, mouseX, mouseY);
			default -> renderStatusTab(ctx, s, bodyX, bodyY - (int) Math.round(this.scrollY), bodyW, bodyY, bodyY + bodyH, mouseX, mouseY);
		};
		ctx.disableScissor();

		int rawContentH = contentEnd - (bodyY - (int) Math.round(this.scrollY));
		this.maxScrollY = Math.max(0, rawContentH - bodyH + 6);
		this.targetScrollY = MathHelper.clamp(this.targetScrollY, 0.0D, this.maxScrollY);

		// Thin neon scrollbar if content overflows
		if (this.maxScrollY > 0) {
			int trackX = this.winX + this.winW - 6;
			ctx.fill(trackX, bodyY + 2, trackX + 2, bodyY + bodyH - 2, 0x4438BDF8);
			int thumbH = Math.max(18, Math.round((bodyH / (float) (bodyH + this.maxScrollY)) * (bodyH - 4)));
			int thumbY = bodyY + 2 + Math.round((float) (this.scrollY / this.maxScrollY) * (bodyH - 4 - thumbH));
			ctx.fill(trackX, thumbY, trackX + 2, thumbY + thumbH, windowAccent);
		}

		// Brief bottom toast feedback inside window
		if (s.toastText != null && !s.toastText.isBlank() && System.currentTimeMillis() < s.toastExpireMs) {
			int tCol = s.toastOk ? SystemQuestClientController.HOLO_EMERALD : SystemQuestClientController.HOLO_URGENT_RED;
			ctx.drawCenteredTextWithShadow(this.textRenderer, s.toastText, this.winX + this.winW / 2, this.winY + this.winH - 11, tCol);
		}
	}

	// =========================================================================
	// First-Time Manhwa Awakening Prompt
	// =========================================================================

	private void renderQualificationPrompt(DrawContext ctx, int mx, int my) {
		int cx = this.winX + this.winW / 2;
		int y = this.winY + 24;

		ctx.drawCenteredTextWithShadow(this.textRenderer, "[ ! ]  N O T I F I C A T I O N", cx, y, SystemQuestClientController.HOLO_CYAN_NEON);
		ctx.fill(cx - 110, y + 13, cx + 110, y + 14, 0x6600E5FF);

		y += 30;
		ctx.drawCenteredTextWithShadow(this.textRenderer, "Secret Quest: « Courage of the Weak »", cx, y, SystemQuestClientController.HOLO_GOLD);
		y += 18;
		ctx.drawCenteredTextWithShadow(this.textRenderer, "You have met all requirements to awaken", cx, y, SystemQuestClientController.HOLO_TEXT_WHITE);
		y += 12;
		ctx.drawCenteredTextWithShadow(this.textRenderer, "and become a [Player] of The System.", cx, y, SystemQuestClientController.HOLO_TEXT_WHITE);
		y += 20;
		ctx.drawCenteredTextWithShadow(this.textRenderer, "Rewards: Leveling, Stat Allocation, Daily & Main Scenarios,", cx, y, SystemQuestClientController.HOLO_TEXT_MUTED);
		y += 11;
		ctx.drawCenteredTextWithShadow(this.textRenderer, "Urgent Boss Quests, Mystery Boxes & System Store.", cx, y, SystemQuestClientController.HOLO_TEXT_MUTED);
		y += 22;
		ctx.drawCenteredTextWithShadow(this.textRenderer, "Will you accept?", cx, y, SystemQuestClientController.HOLO_CYAN_ICE);

		int btnW = 104;
		int btnH = 22;
		int btnY = this.winY + this.winH - 42;
		int acceptX = cx - btnW - 8;
		int laterX = cx + 8;

		boolean hovAccept = inRect(mx, my, acceptX, btnY, btnW, btnH);
		boolean hovLater = inRect(mx, my, laterX, btnY, btnW, btnH);
		SystemQuestClientController.drawHologramButton(ctx, this.textRenderer, acceptX, btnY, btnW, btnH,
				"[ ACCEPT ]", SystemQuestClientController.HOLO_CYAN_NEON, hovAccept, true);
		SystemQuestClientController.drawHologramButton(ctx, this.textRenderer, laterX, btnY, btnW, btnH,
				"[ LATER ]", SystemQuestClientController.HOLO_TEXT_MUTED, hovLater, true);

		this.clickZones.add(new ClickZone(acceptX, btnY, btnW, btnH, () -> {
			playChime(1.25F);
			sendAction("system_awaken", new JsonObject());
		}));
		this.clickZones.add(new ClickZone(laterX, btnY, btnW, btnH, this::close));
	}

	// =========================================================================
	// Header & Hologram Sub-Tabs
	// =========================================================================

	private void renderHeaderAndTabs(DrawContext ctx, ClientStateSnapshot s, int mx, int my, int accent) {
		int hx = this.winX + 12;
		int hy = this.winY + 9;

		ctx.drawTextWithShadow(this.textRenderer, "[ ! ]  S Y S T E M", hx, hy + 2, accent);

		// Rank Pill
		int rankIdx = SystemQuestFeature.getRankIndex(s.systemLevel);
		String rankText = SystemQuestFeature.RANK_CODES[rankIdx] + " · Lv." + s.systemLevel;
		int rankCol = SystemQuestFeature.RANK_COLORS[rankIdx];
		int rankW = this.textRenderer.getWidth(rankText) + 12;
		int rankX = hx + 104;
		ctx.fill(rankX, hy, rankX + rankW, hy + 13, 0xAA081B33);
		ctx.fill(rankX, hy, rankX + rankW, hy + 1, SystemQuestClientController.withAlpha(rankCol, 0.85F));
		ctx.fill(rankX, hy + 12, rankX + rankW, hy + 13, SystemQuestClientController.withAlpha(rankCol, 0.5F));
		ctx.drawCenteredTextWithShadow(this.textRenderer, rankText, rankX + rankW / 2, hy + 3, rankCol);

		// Close [X] button & Gold Counter on the right
		int closeX = this.winX + this.winW - 24;
		boolean hovClose = inRect(mx, my, closeX, hy - 1, 14, 14);
		SystemQuestClientController.drawHologramButton(ctx, this.textRenderer, closeX, hy - 1, 14, 14,
				"✕", SystemQuestClientController.HOLO_URGENT_RED, hovClose, true);
		this.clickZones.add(new ClickZone(closeX, hy - 1, 14, 14, this::close));

		String goldStr = String.format(Locale.US, "%,d G", s.systemCoins);
		int goldW = this.textRenderer.getWidth(goldStr);
		ctx.drawTextWithShadow(this.textRenderer, goldStr, closeX - goldW - 10, hy + 3, SystemQuestClientController.HOLO_GOLD);

		// Sub-tab bar
		int tabY = this.winY + 27;
		int tabGap = 6;
		int tabW = (this.winW - 24 - tabGap * (SUB_TABS.length - 1)) / SUB_TABS.length;
		for (int i = 0; i < SUB_TABS.length; i++) {
			final int idx = i;
			int tx = hx + i * (tabW + tabGap);
			boolean active = (s.systemActiveSubTab == i);
			boolean hov = inRect(mx, my, tx, tabY, tabW, 18);

			String label = SUB_TABS[i];
			if (i == 0 && s.systemStatPoints > 0) {
				label = "STATUS (+" + s.systemStatPoints + ")";
			} else if (i == 2 && (s.systemBlessedBoxes + s.systemSovereignBoxes) > 0) {
				label = "STORE (" + (s.systemBlessedBoxes + s.systemSovereignBoxes) + " Box)";
			}

			int tabCol = active ? accent : (hov ? SystemQuestClientController.HOLO_CYAN_SOFT : 0xFF4B6B88);
			ctx.fill(tx, tabY, tx + tabW, tabY + 18, active ? 0xD80D2B4D : (hov ? 0xB8091F38 : 0x88061426));
			ctx.fill(tx, tabY + 16, tx + tabW, tabY + 18, active ? accent : SystemQuestClientController.withAlpha(tabCol, 0.45F));
			ctx.fill(tx, tabY, tx + tabW, tabY + 1, SystemQuestClientController.withAlpha(tabCol, active ? 0.9F : 0.35F));
			ctx.drawCenteredTextWithShadow(this.textRenderer, label, tx + tabW / 2, tabY + 5,
					active ? 0xFFFFFFFF : SystemQuestClientController.HOLO_TEXT_MUTED);

			this.clickZones.add(new ClickZone(tx, tabY, tabW, 18, () -> {
				if (s.systemActiveSubTab != idx) {
					s.systemActiveSubTab = idx;
					this.scrollY = 0.0;
					this.targetScrollY = 0.0;
					playClick(1.15F);
				}
			}));
		}

		ctx.fill(this.winX + 8, this.winY + 48, this.winX + this.winW - 8, this.winY + 49, 0x4400E5FF);
	}

	// =========================================================================
	// Tab 0: STATUS & STAT ALLOCATION
	// =========================================================================

	private int renderStatusTab(DrawContext ctx, ClientStateSnapshot s, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		int rankIdx = SystemQuestFeature.getRankIndex(s.systemLevel);
		String rankCode = SystemQuestFeature.RANK_CODES[rankIdx];
		String jobTitle = SystemQuestFeature.RANK_TITLES[rankIdx];
		int rankCol = SystemQuestFeature.RANK_COLORS[rankIdx];

		// 1. Hunter Identity & EXP Card
		SystemQuestClientController.drawHologramCard(ctx, x, y, w, 52, rankCol, false);
		String playerName = this.client != null && this.client.player != null ? this.client.player.getName().getString() : "Hunter";
		ctx.drawTextWithShadow(this.textRenderer, "NAME: " + playerName, x + 8, y + 6, SystemQuestClientController.HOLO_TEXT_WHITE);
		ctx.drawTextWithShadow(this.textRenderer, "TITLE: « " + jobTitle + " »", x + 8, y + 18, rankCol);

		int cp = computeClientCombatPower(s);
		String cpStr = "CP " + String.format(Locale.US, "%,d", cp) + "  ·  " + rankCode;
		ctx.drawTextWithShadow(this.textRenderer, cpStr, x + w - this.textRenderer.getWidth(cpStr) - 8, y + 6, SystemQuestClientController.HOLO_CYAN_ICE);

		String recStr = "Quests: " + s.systemQuestsCleared + "  ·  Slain: " + s.systemMonstersSlain;
		ctx.drawTextWithShadow(this.textRenderer, recStr, x + w - this.textRenderer.getWidth(recStr) - 8, y + 18, SystemQuestClientController.HOLO_TEXT_MUTED);

		float expProg = s.systemExp / (float) Math.max(1, s.systemNeedExp);
		SystemQuestClientController.drawHologramBar(ctx, x + 8, y + 32, w - 16, 12, expProg, SystemQuestClientController.HOLO_CYAN_NEON);
		String expLabel = "LV. " + s.systemLevel + "   EXP " + s.systemExp + " / " + s.systemNeedExp
				+ " (" + Math.round(expProg * 100.0F) + "%)";
		ctx.drawCenteredTextWithShadow(this.textRenderer, expLabel, x + w / 2, y + 34, 0xFFFFFFFF);
		y += 58;

		// 2. Unspent Points & Reset Bar
		ctx.fill(x, y, x + w, y + 20, 0xAA07182E);
		String spLabel = "AVAILABLE STAT POINTS: " + s.systemStatPoints;
		ctx.drawTextWithShadow(this.textRenderer, spLabel, x + 8, y + 6,
				s.systemStatPoints > 0 ? SystemQuestClientController.HOLO_GOLD : SystemQuestClientController.HOLO_TEXT_MUTED);

		boolean hasSpent = (s.statStr > 10 || s.statVit > 10 || s.statAgi > 10 || s.statLuk > 10);
		int resetW = 74;
		int resetX = x + w - resetW - 4;
		boolean hovReset = inBounds(mx, my, resetX, y + 2, resetW, 16, clipTop, clipBot);
		SystemQuestClientController.drawHologramButton(ctx, this.textRenderer, resetX, y + 2, resetW, 16,
				"RESET STATS", SystemQuestClientController.HOLO_CYAN_SOFT, hovReset, hasSpent);
		if (hasSpent) {
			addClippedZone(resetX, y + 2, resetW, 16, clipTop, clipBot, () -> {
				playClick(0.95F);
				sendAction("system_reset_stats", new JsonObject());
			});
		}
		y += 24;

		// 3. Four Core Stat Allocation Rows
		int dStr = Math.max(0, s.statStr - 10);
		int dVit = Math.max(0, s.statVit - 10);
		int dAgi = Math.max(0, s.statAgi - 10);
		int dLuk = Math.max(0, s.statLuk - 10);

		y = renderStatRow(ctx, s, x, y, w, clipTop, clipBot, mx, my,
				"str", "STR  (Strength)", s.statStr, 0xFFFF6B6B,
				String.format(Locale.US, "+%.1f Melee Dmg · +%d%% Bow", dStr * 0.35F, Math.round(dStr * 1.2F)));
		y = renderStatRow(ctx, s, x, y, w, clipTop, clipBot, mx, my,
				"vit", "VIT  (Vitality)", s.statVit, SystemQuestClientController.HOLO_EMERALD,
				String.format(Locale.US, "+%.1f Max HP · +%.1f Armor", dVit * 0.5F, dVit * 0.15F));
		y = renderStatRow(ctx, s, x, y, w, clipTop, clipBot, mx, my,
				"agi", "AGI  (Agility)", s.statAgi, SystemQuestClientController.HOLO_CYAN_NEON,
				String.format(Locale.US, "+%d%% Speed · +%d%% AtkSpd", Math.min(65, Math.round(dAgi * 0.6F)), Math.min(150, dAgi)));
		y = renderStatRow(ctx, s, x, y, w, clipTop, clipBot, mx, my,
				"luk", "LUK  (Sense / Luck)", s.statLuk, SystemQuestClientController.HOLO_GOLD,
				String.format(Locale.US, "%.1f%% Crit (1.65×) · +%d%% Gold", Math.min(45.0F, dLuk * 0.35F), Math.round(dLuk * 1.5F)));

		y += 4;

		// 4. System Control Toggles Row
		int toggleGap = 5;
		int toggleW = (w - toggleGap * 2) / 3;
		int toggleH = 20;

		// Toggle 1: System Active / Paused
		boolean hovSys = inBounds(mx, my, x, y, toggleW, toggleH, clipTop, clipBot);
		SystemQuestClientController.drawHologramButton(ctx, this.textRenderer, x, y, toggleW, toggleH,
				"SYSTEM: " + (s.systemEnabled ? "ON" : "PAUSED"),
				s.systemEnabled ? SystemQuestClientController.HOLO_EMERALD : SystemQuestClientController.HOLO_TEXT_MUTED,
				hovSys, true);
		addClippedZone(x, y, toggleW, toggleH, clipTop, clipBot, () -> {
			playClick(1.05F);
			sendAction("system_toggle_enabled", new JsonObject());
		});

		// Toggle 2: Penalty Trial ON / OFF
		int t2x = x + toggleW + toggleGap;
		boolean hovPen = inBounds(mx, my, t2x, y, toggleW, toggleH, clipTop, clipBot);
		SystemQuestClientController.drawHologramButton(ctx, this.textRenderer, t2x, y, toggleW, toggleH,
				"PENALTY: " + (s.systemPenaltyEnabled ? "ON" : "OFF"),
				s.systemPenaltyEnabled ? SystemQuestClientController.HOLO_URGENT_RED : SystemQuestClientController.HOLO_CYAN_SOFT,
				hovPen, true);
		addClippedZone(t2x, y, toggleW, toggleH, clipTop, clipBot, () -> {
			playClick(1.05F);
			sendAction("system_toggle_penalty", new JsonObject());
		});

		// Toggle 3: Pin HUD Tracker ON / OFF
		int t3x = t2x + toggleW + toggleGap;
		boolean hovPin = inBounds(mx, my, t3x, y, w - (t3x - x), toggleH, clipTop, clipBot);
		SystemQuestClientController.drawHologramButton(ctx, this.textRenderer, t3x, y, w - (t3x - x), toggleH,
				"HUD PIN: " + (s.systemPinHud ? "ON" : "OFF"),
				s.systemPinHud ? SystemQuestClientController.HOLO_CYAN_NEON : SystemQuestClientController.HOLO_TEXT_MUTED,
				hovPin, true);
		addClippedZone(t3x, y, w - (t3x - x), toggleH, clipTop, clipBot, () -> {
			playClick(1.05F);
			sendAction("system_toggle_pin_hud", new JsonObject());
		});

		return y + toggleH + 4;
	}

	private int renderStatRow(
			DrawContext ctx,
			ClientStateSnapshot s,
			int x,
			int y,
			int w,
			int clipTop,
			int clipBot,
			int mx,
			int my,
			String statKey,
			String label,
			int value,
			int statAccent,
			String bonusText
	) {
		int rowH = 26;
		SystemQuestClientController.drawHologramCard(ctx, x, y, w, rowH, statAccent, false);
		ctx.drawTextWithShadow(this.textRenderer, label, x + 8, y + 4, SystemQuestClientController.HOLO_TEXT_WHITE);
		ctx.drawTextWithShadow(this.textRenderer, bonusText, x + 8, y + 15, SystemQuestClientController.HOLO_TEXT_MUTED);

		String valStr = Integer.toString(value);
		int btnsStartX = x + w - 90;
		ctx.drawTextWithShadow(this.textRenderer, valStr, btnsStartX - this.textRenderer.getWidth(valStr) - 8, y + 9, statAccent);

		int[] amounts = {1, 5, 10};
		for (int i = 0; i < amounts.length; i++) {
			int amt = amounts[i];
			int bx = btnsStartX + i * 29;
			int bw = 27;
			int bh = 16;
			int by = y + 5;
			boolean canSpend = s.systemStatPoints >= 1 && value < SystemQuestFeature.MAX_STAT_VALUE;
			boolean hov = inBounds(mx, my, bx, by, bw, bh, clipTop, clipBot);
			SystemQuestClientController.drawHologramButton(ctx, this.textRenderer, bx, by, bw, bh,
					"+" + amt, statAccent, hov, canSpend);
			if (canSpend) {
				addClippedZone(bx, by, bw, bh, clipTop, clipBot, () -> {
					playClick(1.2F);
					JsonObject o = new JsonObject();
					o.addProperty("stat", statKey);
					o.addProperty("amount", amt);
					sendAction("system_alloc_stat", o);
				});
			}
		}
		return y + rowH + 4;
	}

	// =========================================================================
	// Tab 1: QUESTS (Urgent / Penalty, Daily Quest & Main Scenario)
	// =========================================================================

	private int renderQuestsTab(DrawContext ctx, ClientStateSnapshot s, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		long syncAgeSec = Math.max(0L, (System.currentTimeMillis() - s.systemSyncTimestampMs) / 1000L);
		int livePenalty = Math.max(0, s.penaltySecsLeft - (int) syncAgeSec);
		int liveUrgent = Math.max(0, s.urgentSecsLeft - (int) syncAgeSec);
		int liveDawn = Math.max(0, s.dawnSecsLeft - (int) syncAgeSec);

		// 1. Active Penalty Zone Card (if active)
		if (livePenalty > 0) {
			int cardH = 44;
			SystemQuestClientController.drawHologramCard(ctx, x, y, w, cardH, SystemQuestClientController.HOLO_URGENT_RED, false);
			ctx.drawTextWithShadow(this.textRenderer, "[ ! ] PENALTY QUEST: SURVIVAL TRIAL", x + 8, y + 6, SystemQuestClientController.HOLO_URGENT_RED);
			String timer = SystemQuestClientController.formatSeconds(livePenalty);
			ctx.drawTextWithShadow(this.textRenderer, timer, x + w - this.textRenderer.getWidth(timer) - 8, y + 6, 0xFFFFFFFF);
			ctx.drawTextWithShadow(this.textRenderer, "Survive the Penalty Stalkers until timer reaches 0:00 (+1 VIT & +120 EXP).", x + 8, y + 18, SystemQuestClientController.HOLO_TEXT_WHITE);
			SystemQuestClientController.drawHologramBar(ctx, x + 8, y + 31, w - 16, 7, 1.0F - (livePenalty / 60.0F), SystemQuestClientController.HOLO_URGENT_RED);
			y += cardH + 6;
		}

		// 2. Active Urgent / Sudden Quest Card (if active)
		if (!s.urgentQuestType.isEmpty() && liveUrgent > 0) {
			int cardH = 50;
			SystemQuestClientController.drawHologramCard(ctx, x, y, w, cardH, SystemQuestClientController.HOLO_URGENT_RED, false);
			String uTitle = "[ ! ] URGENT — " + SystemQuestClientController.buildClientUrgentLabel(s);
			ctx.drawTextWithShadow(this.textRenderer, uTitle, x + 8, y + 6, SystemQuestClientController.HOLO_URGENT_RED);

			String timer = "Time: " + SystemQuestClientController.formatSeconds(liveUrgent);
			ctx.drawTextWithShadow(this.textRenderer, timer, x + w - this.textRenderer.getWidth(timer) - 52, y + 6, SystemQuestClientController.HOLO_GOLD);

			int pinX = x + w - 44;
			boolean isPinned = (s.systemPinnedCategory == 3 && s.systemPinHud);
			boolean hovPin = inBounds(mx, my, pinX, y + 4, 38, 13, clipTop, clipBot);
			SystemQuestClientController.drawHologramButton(ctx, this.textRenderer, pinX, y + 4, 38, 13,
					isPinned ? "PIN ✓" : "PIN", SystemQuestClientController.HOLO_URGENT_RED, hovPin, true);
			addClippedZone(pinX, y + 4, 38, 13, clipTop, clipBot, () -> setPinnedCat(3));

			String rewardDesc = "BOSS".equals(s.urgentQuestType)
					? "Reward: Full Heal · +900G · +6 SP · 1× Sovereign Box"
					: "Reward: Full Heal · +420G · +3 SP · 1× Blessed Box";
			ctx.drawTextWithShadow(this.textRenderer, rewardDesc, x + 8, y + 19, SystemQuestClientController.HOLO_TEXT_MUTED);
			float prog = s.urgentProg / (float) Math.max(1, s.urgentGoal);
			SystemQuestClientController.drawHologramBar(ctx, x + 8, y + 33, w - 16, 10, prog, SystemQuestClientController.HOLO_URGENT_RED);
			ctx.drawCenteredTextWithShadow(this.textRenderer, s.urgentProg + " / " + s.urgentGoal, x + w / 2, y + 34, 0xFFFFFFFF);
			y += cardH + 6;
		}

		// 3. Daily Quest Card ("Preparation to Become Strong")
		int dailyH = 104;
		boolean dailyReady = s.dailyRun >= s.dailyRunGoal && s.dailyKills >= s.dailyKillsGoal && s.dailyMine >= s.dailyMineGoal;
		int dailyAccent = s.dailyClaimed ? SystemQuestClientController.HOLO_EMERALD : SystemQuestClientController.HOLO_CYAN_NEON;
		SystemQuestClientController.drawHologramCard(ctx, x, y, w, dailyH, dailyAccent, false);

		ctx.drawTextWithShadow(this.textRenderer, "[ DAILY QUEST ]  Preparation to Become Strong", x + 8, y + 6, dailyAccent);
		String dawnStr = "Reset " + SystemQuestClientController.formatSeconds(liveDawn);
		ctx.drawTextWithShadow(this.textRenderer, dawnStr, x + w - this.textRenderer.getWidth(dawnStr) - 52, y + 6, SystemQuestClientController.HOLO_TEXT_MUTED);

		int dPinX = x + w - 44;
		boolean dPinned = (s.systemPinnedCategory == 1 && s.systemPinHud);
		boolean hovDPin = inBounds(mx, my, dPinX, y + 4, 38, 13, clipTop, clipBot);
		SystemQuestClientController.drawHologramButton(ctx, this.textRenderer, dPinX, y + 4, 38, 13,
				dPinned ? "PIN ✓" : "PIN", SystemQuestClientController.HOLO_CYAN_NEON, hovDPin, true);
		addClippedZone(dPinX, y + 4, 38, 13, clipTop, clipBot, () -> setPinnedCat(1));

		drawQuestSubBar(ctx, x + 8, y + 21, w - 16, "Cardio Movement", s.dailyRun + " / " + s.dailyRunGoal + " m",
				s.dailyRun / (float) Math.max(1, s.dailyRunGoal));
		drawQuestSubBar(ctx, x + 8, y + 40, w - 16, "Monster Subjugation", s.dailyKills + " / " + s.dailyKillsGoal,
				s.dailyKills / (float) Math.max(1, s.dailyKillsGoal));
		drawQuestSubBar(ctx, x + 8, y + 59, w - 16, "Resource Extraction", s.dailyMine + " / " + s.dailyMineGoal,
				s.dailyMine / (float) Math.max(1, s.dailyMineGoal));

		ctx.drawTextWithShadow(this.textRenderer, "Reward: Full Heal · +3 SP · Gold · 1× Blessed Box", x + 8, y + 84, SystemQuestClientController.HOLO_GOLD);
		int dClaimW = 98;
		int dClaimX = x + w - dClaimW - 6;
		boolean canClaimDaily = dailyReady && !s.dailyClaimed;
		boolean hovDClaim = inBounds(mx, my, dClaimX, y + 80, dClaimW, 17, clipTop, clipBot);
		String dBtnText = s.dailyClaimed ? "✓ CLAIMED" : (dailyReady ? "[ CLAIM REWARD ]" : "IN PROGRESS");
		SystemQuestClientController.drawHologramButton(ctx, this.textRenderer, dClaimX, y + 80, dClaimW, 17,
				dBtnText, SystemQuestClientController.HOLO_EMERALD, hovDClaim, canClaimDaily);
		if (canClaimDaily) {
			addClippedZone(dClaimX, y + 80, dClaimW, 17, clipTop, clipBot, () -> {
				playChime(1.25F);
				sendAction("system_claim_daily", new JsonObject());
			});
		}
		y += dailyH + 6;

		// 4. Main Scenario Card ("Path of the Sovereign")
		SystemQuestFeature.ScenarioDef def = SystemQuestFeature.getMainScenarioDef(s.mainChapter);
		boolean hasSecondObj = def.goalB() > 0;
		int mainH = hasSecondObj ? 98 : 80;
		boolean mainReady = s.mainProgA >= def.goalA() && (!hasSecondObj || s.mainProgB >= def.goalB());
		SystemQuestClientController.drawHologramCard(ctx, x, y, w, mainH, SystemQuestClientController.HOLO_GOLD, false);

		ctx.drawTextWithShadow(this.textRenderer, "[ MAIN SCENARIO ]  " + def.title(), x + 8, y + 6, SystemQuestClientController.HOLO_GOLD);

		int mPinX = x + w - 44;
		boolean mPinned = (s.systemPinnedCategory == 2 && s.systemPinHud);
		boolean hovMPin = inBounds(mx, my, mPinX, y + 4, 38, 13, clipTop, clipBot);
		SystemQuestClientController.drawHologramButton(ctx, this.textRenderer, mPinX, y + 4, 38, 13,
				mPinned ? "PIN ✓" : "PIN", SystemQuestClientController.HOLO_GOLD, hovMPin, true);
		addClippedZone(mPinX, y + 4, 38, 13, clipTop, clipBot, () -> setPinnedCat(2));

		ctx.drawTextWithShadow(this.textRenderer, def.lore(), x + 8, y + 18, SystemQuestClientController.HOLO_TEXT_MUTED);
		drawQuestSubBar(ctx, x + 8, y + 31, w - 16, def.objALabel(), s.mainProgA + " / " + def.goalA(),
				s.mainProgA / (float) Math.max(1, def.goalA()));
		int footerY = y + 55;
		if (hasSecondObj) {
			drawQuestSubBar(ctx, x + 8, y + 50, w - 16, def.objBLabel(), s.mainProgB + " / " + def.goalB(),
					s.mainProgB / (float) Math.max(1, def.goalB()));
			footerY = y + 73;
		}

		String boxTag = def.sovereignBoxes() > 0
				? (" · +" + def.sovereignBoxes() + " Sov.Box")
				: (def.blessedBoxes() > 0 ? (" · +" + def.blessedBoxes() + " Box") : "");
		String mReward = "+" + def.goldReward() + "G · +" + def.expReward() + " EXP · +" + def.spReward() + " SP" + boxTag;
		ctx.drawTextWithShadow(this.textRenderer, mReward, x + 8, footerY + 4, SystemQuestClientController.HOLO_CYAN_ICE);

		int mClaimW = 98;
		int mClaimX = x + w - mClaimW - 6;
		boolean hovMClaim = inBounds(mx, my, mClaimX, footerY, mClaimW, 17, clipTop, clipBot);
		SystemQuestClientController.drawHologramButton(ctx, this.textRenderer, mClaimX, footerY, mClaimW, 17,
				mainReady ? "[ CLAIM CLEAR ]" : "IN PROGRESS",
				SystemQuestClientController.HOLO_GOLD, hovMClaim, mainReady);
		if (mainReady) {
			addClippedZone(mClaimX, footerY, mClaimW, 17, clipTop, clipBot, () -> {
				playChime(1.18F);
				sendAction("system_claim_main", new JsonObject());
			});
		}
		return y + mainH + 4;
	}

	private void drawQuestSubBar(DrawContext ctx, int x, int y, int w, String label, String rightVal, float prog) {
		boolean done = prog >= 0.999F;
		int col = done ? SystemQuestClientController.HOLO_EMERALD : SystemQuestClientController.HOLO_CYAN_NEON;
		ctx.drawTextWithShadow(this.textRenderer, (done ? "✓ " : "· ") + label, x, y, done ? SystemQuestClientController.HOLO_EMERALD : SystemQuestClientController.HOLO_TEXT_WHITE);
		ctx.drawTextWithShadow(this.textRenderer, rightVal, x + w - this.textRenderer.getWidth(rightVal), y, col);
		SystemQuestClientController.drawHologramBar(ctx, x, y + 10, w, 6, prog, col);
	}

	private void setPinnedCat(int cat) {
		playClick(1.15F);
		JsonObject o = new JsonObject();
		o.addProperty("cat", cat);
		sendAction("system_set_pin_cat", o);
	}

	// =========================================================================
	// Tab 2: SYSTEM STORE & MYSTERY REWARD BOXES
	// =========================================================================

	private int renderStoreTab(DrawContext ctx, ClientStateSnapshot s, int x, int y, int w, int clipTop, int clipBot, int mx, int my) {
		// 1. Mystery Box Vault Strip
		int halfW = (w - 6) / 2;
		renderBoxVaultCard(ctx, x, y, halfW, clipTop, clipBot, mx, my,
				"Blessed Mystery Box", s.systemBlessedBoxes, "blessed",
				new ItemStack(Items.ENDER_CHEST), SystemQuestClientController.HOLO_CYAN_NEON);
		renderBoxVaultCard(ctx, x + halfW + 6, y, w - halfW - 6, clipTop, clipBot, mx, my,
				"Sovereign Relic Box", s.systemSovereignBoxes, "sovereign",
				new ItemStack(Items.NETHER_STAR), SystemQuestClientController.HOLO_GOLD);
		y += 38;

		ctx.drawTextWithShadow(this.textRenderer, "SYSTEM SUPPLY CATALOG", x + 2, y, SystemQuestClientController.HOLO_CYAN_ICE);
		y += 12;

		// 2. 2-Column Holographic Store Grid
		List<SystemQuestFeature.ShopEntry> items = SystemQuestFeature.SHOP_ITEMS;
		int colGap = 6;
		int cardW = (w - colGap) / 2;
		int cardH = 38;

		for (int i = 0; i < items.size(); i++) {
			SystemQuestFeature.ShopEntry entry = items.get(i);
			int col = i % 2;
			int row = i / 2;
			int cx = x + col * (cardW + colGap);
			int cy = y + row * (cardH + 5);

			boolean canAfford = s.systemCoins >= entry.price();
			boolean hovCard = inBounds(mx, my, cx, cy, cardW, cardH, clipTop, clipBot);
			SystemQuestClientController.drawHologramCard(ctx, cx, cy, cardW, cardH,
					canAfford ? SystemQuestClientController.HOLO_CYAN_NEON : 0xFF47627D, hovCard);

			ItemStack iconStack = resolveIconStack(entry.iconItemId(), entry.count());
			ctx.drawItem(iconStack, cx + 5, cy + 11);

			ctx.drawTextWithShadow(this.textRenderer, entry.name(), cx + 25, cy + 5, SystemQuestClientController.HOLO_TEXT_WHITE);
			String priceText = entry.price() + " G";
			ctx.drawTextWithShadow(this.textRenderer, priceText, cx + 25, cy + 16,
					canAfford ? SystemQuestClientController.HOLO_GOLD : SystemQuestClientController.HOLO_URGENT_RED);

			// Short trimmed hint
			String shortDesc = this.textRenderer.trimToWidth(entry.desc(), cardW - 66);
			ctx.drawTextWithShadow(this.textRenderer, shortDesc, cx + 25, cy + 26, SystemQuestClientController.HOLO_TEXT_MUTED);

			int buyW = 36;
			int buyX = cx + cardW - buyW - 5;
			int buyY = cy + 11;
			boolean hovBuy = inBounds(mx, my, buyX, buyY, buyW, 16, clipTop, clipBot);
			SystemQuestClientController.drawHologramButton(ctx, this.textRenderer, buyX, buyY, buyW, 16,
					"BUY", SystemQuestClientController.HOLO_CYAN_NEON, hovBuy, canAfford);
			if (canAfford) {
				addClippedZone(buyX, buyY, buyW, 16, clipTop, clipBot, () -> {
					playClick(1.2F);
					JsonObject o = new JsonObject();
					o.addProperty("id", entry.id());
					sendAction("system_shop_buy", o);
				});
			}
		}

		int totalRows = (items.size() + 1) / 2;
		return y + totalRows * (cardH + 5);
	}

	private void renderBoxVaultCard(
			DrawContext ctx,
			int x,
			int y,
			int w,
			int clipTop,
			int clipBot,
			int mx,
			int my,
			String name,
			int ownedCount,
			String boxKind,
			ItemStack icon,
			int accent
	) {
		int h = 32;
		SystemQuestClientController.drawHologramCard(ctx, x, y, w, h, accent, false);
		ctx.drawItem(icon, x + 5, y + 8);
		ctx.drawTextWithShadow(this.textRenderer, name, x + 25, y + 6, SystemQuestClientController.HOLO_TEXT_WHITE);
		ctx.drawTextWithShadow(this.textRenderer, "Owned: ×" + ownedCount, x + 25, y + 18,
				ownedCount > 0 ? accent : SystemQuestClientController.HOLO_TEXT_MUTED);

		int btnW = 48;
		int btnX = x + w - btnW - 5;
		boolean canOpen = ownedCount > 0;
		boolean hov = inBounds(mx, my, btnX, y + 8, btnW, 16, clipTop, clipBot);
		SystemQuestClientController.drawHologramButton(ctx, this.textRenderer, btnX, y + 8, btnW, 16,
				"UNSEAL", accent, hov, canOpen);
		if (canOpen) {
			addClippedZone(btnX, y + 8, btnW, 16, clipTop, clipBot, () -> {
				playChime(1.3F);
				JsonObject o = new JsonObject();
				o.addProperty("kind", boxKind);
				sendAction("system_open_box", o);
			});
		}
	}

	// =========================================================================
	// Input & Helpers
	// =========================================================================

	@Override
	public boolean mouseClicked(Click click, boolean doubled) {
		if (click.button() == 0) {
			double mx = click.x();
			double my = click.y();
			for (int i = this.clickZones.size() - 1; i >= 0; i--) {
				ClickZone cz = this.clickZones.get(i);
				if (cz.contains(mx, my)) {
					cz.action().run();
					return true;
				}
			}
		}
		return super.mouseClicked(click, doubled);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
		if (this.maxScrollY > 0) {
			this.targetScrollY = MathHelper.clamp(this.targetScrollY - verticalAmount * 24.0D, 0.0D, this.maxScrollY);
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
	}

	@Override
	public boolean keyPressed(KeyInput input) {
		if (input.key() == GLFW.GLFW_KEY_ESCAPE) {
			this.close();
			return true;
		}
		if (HardcoreToolsClient.systemQuestKey != null
				&& HardcoreToolsClient.systemQuestKey.matchesKey(input)
				&& System.currentTimeMillis() - this.openMs >= 140L) {
			playClick(0.92F);
			this.close();
			return true;
		}
		return super.keyPressed(input);
	}

	private void addClippedZone(int x, int y, int w, int h, int clipTop, int clipBot, Runnable action) {
		int y0 = Math.max(y, clipTop);
		int y1 = Math.min(y + h, clipBot);
		if (y1 > y0) {
			this.clickZones.add(new ClickZone(x, y0, w, y1 - y0, action));
		}
	}

	private static boolean inBounds(double mx, double my, int x, int y, int w, int h, int clipTop, int clipBot) {
		return my >= clipTop && my < clipBot && inRect(mx, my, x, y, w, h);
	}

	private static boolean inRect(double mx, double my, int x, int y, int w, int h) {
		return mx >= x && mx < x + w && my >= y && my < y + h;
	}

	private static int computeClientCombatPower(ClientStateSnapshot s) {
		int strScore = (s.statStr - 10) * 18;
		int vitScore = (s.statVit - 10) * 16;
		int agiScore = (s.statAgi - 10) * 15;
		int lukScore = (s.statLuk - 10) * 14;
		return 100 + s.systemLevel * 45 + strScore + vitScore + agiScore + lukScore
				+ SystemQuestFeature.getRankIndex(s.systemLevel) * 250;
	}

	private static ItemStack resolveIconStack(String idStr, int count) {
		Identifier id = Identifier.tryParse(idStr);
		if (id != null && Registries.ITEM.containsId(id)) {
			Item it = Registries.ITEM.get(id);
			if (it != Items.AIR) {
				return new ItemStack(it, Math.max(1, Math.min(64, count)));
			}
		}
		return new ItemStack(Items.NETHER_STAR);
	}

	private void playClick(float pitch) {
		if (this.client != null) {
			this.client.getSoundManager().play(PositionedSoundInstance.ui(SoundEvents.UI_BUTTON_CLICK, pitch));
		}
	}

	private void playChime(float pitch) {
		if (this.client != null) {
			this.client.getSoundManager().play(PositionedSoundInstance.ui(SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, pitch));
		}
	}

	private static void sendAction(String action, JsonObject obj) {
		if (ClientPlayNetworking.canSend(HardcoreNetworking.ActionC2SPayload.ID)) {
			ClientPlayNetworking.send(new HardcoreNetworking.ActionC2SPayload(action, obj.toString()));
		}
	}
}
