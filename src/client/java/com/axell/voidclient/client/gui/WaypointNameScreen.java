package com.axell.voidclient.client.gui;

import java.util.ArrayList;
import java.util.List;

import com.axell.voidclient.client.ClientStateSnapshot;
import com.axell.voidclient.network.VoidNetworking;
import com.google.gson.JsonObject;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

/**
 * Dedicated prompt screen for creating a custom-named Waypoint.
 * Opened by the Dashboard's Waypoints tab "+ Save" button so players can
 * type a custom waypoint name (and pick its color) instead of saving instantly.
 */
public class WaypointNameScreen extends Screen {
	private static final int[] COLORS = {
			0xFFDC1E36, 0xFFFF8822, 0xFFFFCC22, 0xFF23D17B,
			0xFF38C9FF, 0xFFA26BFF, 0xFFFF66B8
	};

	private final Screen parent;
	private int selectedColor = 0xFFDC1E36;

	private EditBox nameField;
	private String pendingName = "";
	private boolean savePressed = false;
	private boolean saveSent = false;

	private final List<ClickZone> clickZones = new ArrayList<>();

	public WaypointNameScreen(Screen parent) {
		super(Component.literal("Save Waypoint"));
		this.parent = parent;
	}

	private record ClickZone(int x, int y, int w, int h, Runnable action) {
		boolean contains(double mx, double my) {
			return mx >= x && mx < x + w && my >= y && my < y + h;
		}
	}

	private void addClickZone(int x, int y, int w, int h, Runnable action) {
		this.clickZones.add(new ClickZone(x, y, w, h, action));
	}

	@Override
	protected void init() {
		ClientStateSnapshot s = ClientStateSnapshot.INSTANCE;
		this.selectedColor = s.selectedWaypointColor;
		this.clickZones.clear();

		int panelW = Math.min(this.width - 40, 420);
		int panelX = (this.width - panelW) / 2;

		int swY = panelY() + 18;
		int swatchX = panelX + 8;
		for (int color : COLORS) {
			addClickZone(swatchX, swY + 6, 14, 14, () -> {
				this.selectedColor = color;
			});
			swatchX += 18;
		}

		int fieldY = swY + 32;
		int fieldW = panelW - 18;
		this.nameField = new EditBox(this.font, panelX + 9, fieldY, fieldW, 20,
				Component.literal("Waypoint name"));
		this.nameField.setMaxLength(36);
		this.nameField.setBordered(false);
		this.nameField.setTextColor(0xFFFFFFFF);
		this.nameField.setHint(Component.literal("Enter custom name...").withStyle(ChatFormatting.DARK_GRAY));
		this.nameField.setValue(this.pendingName);
		this.nameField.setResponder(val -> {
			this.pendingName = val == null ? "" : val;
		});
		this.addWidget(this.nameField);

		int btnY = fieldY + 32;
		int cancelW = (panelW - 18) / 2 - 6;
		int saveW = cancelW;

		addClickZone(panelX, btnY, cancelW, 20, () -> {
			if (this.minecraft != null) {
				this.minecraft.setScreen(this.parent);
			}
		});
		addClickZone(panelX + cancelW + 12, btnY, saveW, 20, () -> {
			this.savePressed = true;
			this.confirmSave();
		});

		// Auto-focus the name field
		if (this.minecraft != null) {
			this.nameField.setFocused(true);
		}
	}

	private int panelY() {
		return (this.height - 168) / 2;
	}

	private int panelX() {
		return (this.width - Math.min(this.width - 40, 420)) / 2;
	}

	private int panelW() {
		return Math.min(this.width - 40, 420);
	}

	private void confirmSave() {
		if (this.saveSent) {
			return;
		}
		String name = this.nameField.getValue().trim();
		if (name.isEmpty()) {
			// Allow empty -> server auto-names it, but nudge the user visually
			if (this.minecraft != null) {
				this.nameField.setFocused(true);
			}
			return;
		}
		this.saveSent = true;
		JsonObject o = new JsonObject();
		o.addProperty("name", name);
		o.addProperty("color", this.selectedColor);
		sendAction("waypoint_create", o);
		if (this.minecraft != null) {
			this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
			this.minecraft.setScreen(this.parent);
		}
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent click, boolean doubled) {
		double mx = click.x();
		double my = click.y();
		for (int i = this.clickZones.size() - 1; i >= 0; i--) {
			ClickZone z = this.clickZones.get(i);
			if (click.button() == 0 && z.contains(mx, my)) {
				z.action().run();
				return true;
			}
		}
		return this.nameField.mouseClicked(click, doubled);
	}

	@Override
	public boolean keyPressed(KeyEvent input) {
		if (input.key() == org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE) {
			if (this.minecraft != null) {
				this.minecraft.setScreen(this.parent);
			}
			return true;
		}
		if (this.nameField.isFocused() && this.nameField.keyPressed(input)) {
			return true;
		}
		return super.keyPressed(input);
	}

	@Override
	public boolean charTyped(CharacterEvent input) {
		if (this.nameField.isFocused() && this.nameField.charTyped(input)) {
			return true;
		}
		return super.charTyped(input);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void renderBackground(GuiGraphics ctx, int mouseX, int mouseY, float delta) {
		if (this.minecraft != null && this.minecraft.level != null) {
			try {
				this.renderBlurredBackground(ctx);
			} catch (Exception ignored) {
			}
		}
		ctx.fillGradient(0, 0, this.width, this.height,
				CrimsonTheme.withAlpha(CrimsonTheme.BG_WINDOW, 132),
				CrimsonTheme.withAlpha(CrimsonTheme.BG_HEADER_TOP, 168));
	}

	@Override
	public void render(GuiGraphics ctx, int mouseX, int mouseY, float delta) {
		this.renderBackground(ctx, mouseX, mouseY, delta);

		int panelW = panelW();
		int panelX = panelX();
		int panelY = panelY();

		// Panel frame
		CrimsonTheme.drawRoundedGradient(ctx, panelX - 6, panelY - 6, panelW + 12, 180, 8.0F,
				CrimsonTheme.withAlpha(CrimsonTheme.BG_WINDOW, 235),
				CrimsonTheme.withAlpha(CrimsonTheme.BG_HEADER_BOT, 235));
		CrimsonTheme.drawRoundedOutline(ctx, panelX - 6, panelY - 6, panelW + 12, 180, 8.0F,
				0.7F, CrimsonTheme.withAlpha(CrimsonTheme.CRIMSON, 140));

		// Title
		CrimsonTheme.drawSectionHeader(ctx, this.font, panelX, panelY, panelW, "SAVE WAYPOINT");

		// Color swatch row
		int swY = panelY + 18;
		CrimsonTheme.drawCard(ctx, panelX, swY, panelW, 26, false, this.selectedColor);
		int swatchX = panelX + 8;
		for (int color : COLORS) {
			boolean sel = (color == this.selectedColor);
			CrimsonTheme.drawRoundedRect(ctx, swatchX, swY + 6, 14, 14, 3.0F, color);
			CrimsonTheme.drawRoundedOutline(ctx, swatchX, swY + 6, 14, 14, 3.0F,
					sel ? 0.9F : 0.5F, sel ? 0xFFFFFFFF : CrimsonTheme.BORDER_SUBTLE);
			swatchX += 18;
		}

		// Name field background
		int fieldY = swY + 32;
		int fieldW = panelW - 18;
		CrimsonTheme.drawRoundedRect(ctx, panelX, fieldY - 3, fieldW + 9, 26, 5.0F, CrimsonTheme.BG_INPUT);
		CrimsonTheme.drawRoundedOutline(ctx, panelX, fieldY - 3, fieldW + 9, 26, 5.0F,
				this.savePressed && !this.saveSent ? 0.85F : 0.55F,
				(this.savePressed && !this.saveSent) ? CrimsonTheme.CRIMSON_BRIGHT : CrimsonTheme.BORDER_SUBTLE);

		// Action buttons
		int btnY = fieldY + 32;
		int cancelW = (panelW - 18) / 2 - 6;
		int saveW = cancelW;
		boolean cancelHov = isHovered(panelX, btnY, cancelW, 20, mouseX, mouseY);
		boolean saveHov = isHovered(panelX + cancelW + 12, btnY, saveW, 20, mouseX, mouseY);
		CrimsonTheme.drawSubtleButton(ctx, this.font, panelX, btnY, cancelW, 20, "Cancel", false, cancelHov);
		CrimsonTheme.drawButton(ctx, this.font, panelX + cancelW + 12, btnY, saveW, 20, "Save Waypoint",
				CrimsonTheme.CRIMSON, saveHov);

		// Coordinates hint at bottom
		ClientStateSnapshot s = ClientStateSnapshot.INSTANCE;
		String coords = "📍 " + (int) s.posX + ", " + (int) s.posY + ", " + (int) s.posZ
				+ "  ·  " + s.dimension.replace("minecraft:", "");
		int hintW = this.font.width(coords);
		CrimsonTheme.drawRoundedRect(ctx, panelX + (panelW - hintW) / 2 - 10, panelY + 150, hintW + 20, 16, 4.0F,
				CrimsonTheme.withAlpha(CrimsonTheme.BG_INPUT, 200));
		ctx.drawString(this.font, coords,
				panelX + (panelW - hintW) / 2, panelY + 154, CrimsonTheme.TEXT_SECONDARY);

		this.nameField.render(ctx, mouseX, mouseY, delta);
	}

	private boolean isHovered(int x, int y, int w, int h, int mx, int my) {
		return mx >= x && mx < x + w && my >= y && my < y + h;
	}

	@Override
	public void removed() {
		if (this.nameField != null) {
			this.nameField.setResponder(null);
		}
	}

	private static void sendAction(String action, JsonObject obj) {
		if (ClientPlayNetworking.canSend(VoidNetworking.ActionC2SPayload.ID)) {
			ClientPlayNetworking.send(new VoidNetworking.ActionC2SPayload(action, obj.toString()));
		}
	}
}
