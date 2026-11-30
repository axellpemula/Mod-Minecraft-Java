package com.axell.hardcoretools.client.gui;

import org.lwjgl.glfw.GLFW;

import com.axell.hardcoretools.client.HardcoreToolsClient;
import com.axell.hardcoretools.client.SystemQuestClientController;
import com.axell.hardcoretools.client.render.SystemHologramWorldRenderer;

import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.option.Perspective;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;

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
		super(Text.literal("System Hologram"));
	}

	@Override
	public boolean shouldPause() {
		return false;
	}

	@Override
	protected void init() {
		super.init();
		SystemQuestClientController.notifyWindowOpened(this.client);
	}

	@Override
	public void removed() {
		SystemQuestClientController.notifyWindowClosed();
		super.removed();
	}

	@Override
	public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
		// Intentionally empty: keep the 3D world & floating 3D hologram crystal-clear with zero blur/dimming.
	}

	@Override
	public void render(DrawContext context, int mouseX, int mouseY, float delta) {
		String perspKey = HardcoreToolsClient.getPerspectiveKeyLabel();
		String sysKey = HardcoreToolsClient.getKeyLabel(HardcoreToolsClient.systemQuestKey, "J");
		String hint = "Click: Interact  ·  Right-Drag: Orbit  ·  [" + perspKey + "] View  ·  [C] Center  ·  [" + sysKey + "] Close";
		String safeHint = this.textRenderer.trimToWidth(hint, Math.max(40, this.width - 16));
		context.drawCenteredTextWithShadow(
				this.textRenderer,
				safeHint,
				this.width / 2,
				this.height - 14,
				0x889CC8E6
		);
	}

	@Override
	public boolean mouseClicked(Click click, boolean doubled) {
		if (click.button() == 0 && SystemHologramWorldRenderer.handleMouseClick(0)) {
			return true;
		}
		if (click.button() == 1 || click.button() == 2) {
			return true;
		}
		return super.mouseClicked(click, doubled);
	}

	@Override
	public boolean mouseDragged(Click click, double offsetX, double offsetY) {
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
	public boolean keyPressed(KeyInput input) {
		if (HardcoreToolsClient.systemQuestKey != null && HardcoreToolsClient.systemQuestKey.matchesKey(input)) {
			playClick(0.92F);
			this.close();
			return true;
		}
		if (input.key() == GLFW.GLFW_KEY_ESCAPE) {
			playClick(0.92F);
			this.close();
			return true;
		}
		if (this.client != null && (this.client.options.togglePerspectiveKey.matchesKey(input) || input.key() == GLFW.GLFW_KEY_F5)) {
			Perspective next = this.client.options.getPerspective().next();
			this.client.options.setPerspective(next);
			playClick(1.15F);
			return true;
		}
		if (input.key() == GLFW.GLFW_KEY_C) {
			SystemQuestClientController.recenterWindowToPlayer(this.client);
			playClick(1.22F);
			return true;
		}
		return super.keyPressed(input);
	}

	private void playClick(float pitch) {
		if (this.client != null && this.client.getSoundManager() != null) {
			this.client.getSoundManager().play(PositionedSoundInstance.ui(SoundEvents.UI_BUTTON_CLICK, pitch));
		}
	}
}
