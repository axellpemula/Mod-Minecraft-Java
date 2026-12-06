package com.axell.voidclient.client.gui;

import org.lwjgl.glfw.GLFW;

import com.axell.voidclient.client.VoidModClient;
import com.axell.voidclient.client.SystemQuestClientController;
import com.axell.voidclient.client.render.SystemHologramWorldRenderer;
import net.minecraft.client.CameraType;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

/**
 * Transparent 3D Interaction Controller for the Floating Manhwa System Hologram.
 * <p>
 * Draws zero 2D window chrome on the monitor: the entire {@code [ ! ] SYSTEM} panel
 * floats in true 3D world space ~1.56 blocks in front of the local character via
 * {@link SystemHologramWorldRenderer}. This screen unlocks the cursor for 3D raycast
 * hovering/clicking, supports Right-Drag camera orbiting, and allows live {@code F5}
 * perspective switching so the player can admire & click the 3D hologram in Third-Person.
 */
public class SystemQuestScreen extends Screen {

	public SystemQuestScreen() {
		super(Component.literal("System Hologram"));
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	protected void init() {
		super.init();
		SystemQuestClientController.notifyWindowOpened(this.minecraft);
	}

	@Override
	public void removed() {
		SystemQuestClientController.notifyWindowClosed();
		super.removed();
	}

	@Override
	public void renderBackground(GuiGraphics context, int mouseX, int mouseY, float delta) {
		// Intentionally empty: keep the 3D world & floating 3D hologram crystal-clear with zero blur/dimming.
	}

	@Override
	public void render(GuiGraphics context, int mouseX, int mouseY, float delta) {
		String perspKey = VoidModClient.getPerspectiveKeyLabel();
		String sysKey = VoidModClient.getKeyLabel(VoidModClient.systemQuestKey, "J");
		String hint = "Click: Interact  ·  Right-Drag: Orbit  ·  [" + perspKey + "] View  ·  [C] Center  ·  [" + sysKey + "] Close";
		String safeHint = this.font.plainSubstrByWidth(hint, Math.max(40, this.width - 16));
		context.drawCenteredString(
				this.font,
				safeHint,
				this.width / 2,
				this.height - 14,
				0x889CC8E6
		);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent click, boolean doubled) {
		if (click.button() == 0 && SystemHologramWorldRenderer.handleMouseClick(0)) {
			return true;
		}
		if (click.button() == 1 || click.button() == 2) {
			return true;
		}
		return super.mouseClicked(click, doubled);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent click, double offsetX, double offsetY) {
		boolean canOrbit = click.button() == 1
				|| click.button() == 2
				|| (click.button() == 0 && !SystemHologramWorldRenderer.isCursorOnPanel());
		if (canOrbit) {
			float sens = 0.28F;
			SystemQuestClientController.addCameraOrbit((float) offsetX * sens, (float) offsetY * sens);
			return true;
		}
		return super.mouseDragged(click, offsetX, offsetY);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
		if (SystemHologramWorldRenderer.handleMouseScroll(verticalAmount)) {
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
	}

	@Override
	public boolean keyPressed(KeyEvent input) {
		if (VoidModClient.systemQuestKey != null && VoidModClient.systemQuestKey.matches(input)) {
			playClick(0.92F);
			this.onClose();
			return true;
		}
		if (input.key() == GLFW.GLFW_KEY_ESCAPE) {
			playClick(0.92F);
			this.onClose();
			return true;
		}
		if (this.minecraft != null && (this.minecraft.options.keyTogglePerspective.matches(input) || input.key() == GLFW.GLFW_KEY_F5)) {
			CameraType next = this.minecraft.options.getCameraType().cycle();
			this.minecraft.options.setCameraType(next);
			playClick(1.15F);
			return true;
		}
		if (input.key() == GLFW.GLFW_KEY_C) {
			SystemQuestClientController.recenterWindowToPlayer(this.minecraft);
			playClick(1.22F);
			return true;
		}
		return super.keyPressed(input);
	}

	private void playClick(float pitch) {
		if (this.minecraft != null && this.minecraft.getSoundManager() != null) {
			this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, pitch));
		}
	}
}
