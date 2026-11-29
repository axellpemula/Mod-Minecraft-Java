package com.axell.hardcoretools.client.gui;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

import org.joml.Matrix3x2f;

import com.axell.hardcoretools.HardcoreToolsMod;
import com.axell.hardcoretools.client.ReturnByDeathClientController;

import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

/**
 * 20s Return by Death Cinema Screen (Acts 1 & 2: 0.0s - 17.0s):
 * - Act 1  (0.0s - 5.5s):  Locked Chained Death Screen, rising soul embers & slow camera orbit over collapsed corpse
 * - Act 2A (5.5s - 7.0s):  18-vein prismatic spider-web glass cracks & travelling tip sparks across the ENTIRE screen
 * - Act 2B (7.0s - 8.95s): Full-screen 64-shard tempered glass explosion, dual shockwave & expanding grayscale dome
 * - Act 2C (7.6s - 17.0s): 9.4s ultra-smooth monochrome world fast-reverse, peripheral warp streaks & dual-ring chronometer
 * (Closes automatically at 17.0s so Act 3 shrinks the grayscale dome smoothly over 17.0s - 20.0s!)
 */
public class ReturnByDeathScreen extends Screen {
	private record CrackSegment(
			float x1, float y1,
			float x2, float y2,
			float startT, float endT,
			float widthStartPx,
			float widthEndPx,
			float alphaScale,
			int tier // 0 = primary vein, 1 = secondary fork, 2 = hairline splinter / cross-bridge
	) {
	}

	private record GlassShard(
			float cxPct, float cyPct,
			float vx, float vy,
			float rotSpeed, float flipSpeed,
			float radiusPx,
			float[] localAngles,
			float[] localRadii,
			int tintKind
	) {
	}

	private final List<CrackSegment> crackSegments = new ArrayList<>();
	private final List<GlassShard> glassShards = new ArrayList<>();
	private int builtWidth = -1;
	private int builtHeight = -1;

	public ReturnByDeathScreen() {
		super(Text.literal("Return by Death"));
	}

	@Override
	protected void init() {
		super.init();
		rebuildFractureGeometryIfNeeded(this.width, this.height);
	}

	/**
	 * Converts 1 physical framebuffer pixel into scaled GUI coordinates so glass hairlines stay
	 * razor-thin (~1px) even on GUI Scale 3x or 4x instead of ballooning into thick white bars.
	 */
	private float getPhysicalPixelSize() {
		if (this.client != null && this.client.getWindow() != null) {
			int fbW = this.client.getWindow().getFramebufferWidth();
			if (this.width > 0 && fbW > 0) {
				return Math.max(0.20F, Math.min(1.0F, (float) this.width / (float) fbW));
			}
			int scale = Math.max(1, this.client.getWindow().getScaleFactor());
			return 1.0F / scale;
		}
		return 0.5F;
	}

	private void rebuildFractureGeometryIfNeeded(int sw, int sh) {
		if (sw <= 0 || sh <= 0 || (sw == builtWidth && sh == builtHeight && !crackSegments.isEmpty())) {
			return;
		}
		builtWidth = sw;
		builtHeight = sh;
		crackSegments.clear();
		glassShards.clear();

		Random rng = new Random(0x524244313735L);
		float cx = sw * 0.5F;
		float cy = sh * 0.50F;
		float maxReach = (float) Math.hypot(cx, cy) * 1.08F;

		// 1. Build 12 natural asymmetric crystalline hairline veins + sharp angular forks + staggered stress bridges
		int veinCount = 12;
		int stepsPerVein = 8;
		float[][] veinNodesX = new float[veinCount][stepsPerVein + 1];
		float[][] veinNodesY = new float[veinCount][stepsPerVein + 1];

		for (int v = 0; v < veinCount; v++) {
			double baseAngle = (v * Math.PI * 2.0D / veinCount) + (rng.nextDouble() - 0.5D) * 0.34D;
			// Tiny micro-ring offset around impact center prevents 12 lines from piling into a white knot
			float originOffset = 1.8F + rng.nextFloat() * 2.2F;
			float curX = cx + (float) Math.cos(baseAngle) * originOffset;
			float curY = cy + (float) Math.sin(baseAngle) * originOffset;
			veinNodesX[v][0] = curX;
			veinNodesY[v][0] = curY;
			double curAngle = baseAngle;

			for (int s = 1; s <= stepsPerVein; s++) {
				float stepFrac0 = (s - 1) / (float) stepsPerVein;
				float stepFrac1 = s / (float) stepsPerVein;
				curAngle += (rng.nextDouble() - 0.5D) * 0.38D;
				float dist = maxReach * stepFrac1 * (0.88F + rng.nextFloat() * 0.20F);
				float nx = cx + (float) Math.cos(curAngle) * dist;
				float ny = cy + (float) Math.sin(curAngle) * dist;

				float startT = stepFrac0 * 0.78F + rng.nextFloat() * 0.05F;
				float endT = Math.min(0.98F, startT + 0.14F);
				// Physical pixel widths: delicate ~1.55px near impact center tapering to ~0.72px at screen edges!
				float wStart = Math.max(0.75F, 1.55F - stepFrac0 * 0.78F);
				float wEnd = Math.max(0.68F, 1.55F - stepFrac1 * 0.84F);
				float alphaScale = 0.94F - stepFrac0 * 0.22F;
				crackSegments.add(new CrackSegment(curX, curY, nx, ny, startT, endT, wStart, wEnd, alphaScale, 0));

				// Secondary angular glass fork + optional fine micro-hairline splinter
				if (s >= 2 && s <= 7 && rng.nextFloat() < 0.68F) {
					double side = rng.nextBoolean() ? 1.0D : -1.0D;
					double forkAng = curAngle + side * (0.38D + rng.nextDouble() * 0.42D);
					float forkLen = maxReach * (0.09F + rng.nextFloat() * 0.11F);
					float fx = nx + (float) Math.cos(forkAng) * forkLen;
					float fy = ny + (float) Math.sin(forkAng) * forkLen;
					float fStart = Math.min(0.91F, endT - 0.03F);
					float fEnd = Math.min(0.99F, fStart + 0.12F);
					crackSegments.add(new CrackSegment(nx, ny, fx, fy, fStart, fEnd, 1.05F, 0.58F, 0.74F, 1));

					if (rng.nextFloat() < 0.46F) {
						double subAng = forkAng - side * (0.30D + rng.nextDouble() * 0.34D);
						float subLen = forkLen * (0.48F + rng.nextFloat() * 0.34F);
						float sx = fx + (float) Math.cos(subAng) * subLen;
						float sy = fy + (float) Math.sin(subAng) * subLen;
						float sStart = Math.min(0.94F, fEnd - 0.02F);
						crackSegments.add(new CrackSegment(fx, fy, sx, sy, sStart, Math.min(1.0F, sStart + 0.09F), 0.78F, 0.45F, 0.55F, 2));
					}
				}

				veinNodesX[v][s] = nx;
				veinNodesY[v][s] = ny;
				curX = nx;
				curY = ny;
			}
		}

		// Staggered, sparse cross-fracture stress hairlines (avoids neat concentric spiderweb circles)
		int[] bridgeDepths = {1, 3, 5, 6};
		for (int baseStep : bridgeDepths) {
			float bridgeBaseT = 0.18F + (baseStep / (float) stepsPerVein) * 0.68F;
			for (int v = 0; v < veinCount; v++) {
				if (rng.nextFloat() > 0.48F) continue;
				int nextV = (v + 1) % veinCount;
				int stepB = Math.max(1, Math.min(stepsPerVein - 1, baseStep + (rng.nextInt(3) - 1)));
				float x1 = veinNodesX[v][baseStep];
				float y1 = veinNodesY[v][baseStep];
				float x2 = veinNodesX[nextV][stepB];
				float y2 = veinNodesY[nextV][stepB];
				float st = Math.min(0.93F, bridgeBaseT + rng.nextFloat() * 0.07F);
				crackSegments.add(new CrackSegment(x1, y1, x2, y2, st, Math.min(1.0F, st + 0.10F), 0.85F, 0.70F, 0.58F, 2));
			}
		}

		// 2. Build 52 Sleek Translucent Tempered Glass Shards distributed across 4 rings
		int[] ringCounts = {8, 13, 16, 15};
		float[] ringRadiusPct = {0.10F, 0.24F, 0.41F, 0.60F};
		for (int rIdx = 0; rIdx < ringCounts.length; rIdx++) {
			int count = ringCounts[rIdx];
			float rPct = ringRadiusPct[rIdx];
			for (int i = 0; i < count; i++) {
				double ang = (i * Math.PI * 2.0D / count) + (rng.nextDouble() - 0.5D) * (0.44D / (rIdx + 1));
				float distX = (float) Math.cos(ang) * rPct * (0.88F + rng.nextFloat() * 0.24F);
				float distY = (float) Math.sin(ang) * rPct * (0.88F + rng.nextFloat() * 0.24F);
				float cxPct = 0.5F + distX;
				float cyPct = 0.5F + distY;

				float speed = (150.0F + rIdx * 84.0F) + rng.nextFloat() * 145.0F;
				float vx = (float) Math.cos(ang) * speed + (rng.nextFloat() - 0.5F) * 44.0F;
				float vy = (float) Math.sin(ang) * speed - (38.0F + rng.nextFloat() * 64.0F);
				float rotSpd = (rng.nextFloat() - 0.5F) * 8.5F;
				float flipSpd = (2.6F + rng.nextFloat() * 5.6F) * (rng.nextBoolean() ? 1.0F : -1.0F);
				float baseRad = (10.0F + rIdx * 6.5F) + rng.nextFloat() * 11.5F;

				int verts = 3 + rng.nextInt(3); // 3, 4, or 5-sided irregular shard
				float[] lAng = new float[verts];
				float[] lRad = new float[verts];
				for (int k = 0; k < verts; k++) {
					lAng[k] = (float) ((k * Math.PI * 2.0D / verts) + (rng.nextDouble() - 0.5D) * 0.52D);
					lRad[k] = baseRad * (0.62F + rng.nextFloat() * 0.46F);
				}

				int tintKind = ((i + rIdx) % 4 == 0) ? 1 : (((i + rIdx * 2) % 5 == 0) ? 2 : 0);
				glassShards.add(new GlassShard(
						cxPct, cyPct, vx, vy, rotSpd, flipSpd, baseRad,
						lAng, lRad, tintKind
				));
			}
		}
	}

	@Override
	public boolean shouldPause() {
		return false;
	}

	@Override
	public boolean shouldCloseOnEsc() {
		return false;
	}

	@Override
	public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
		// Transparent background so the live collapsed camera, scattered 3D items, and rewinding world remain visible!
	}

	@Override
	public boolean mouseClicked(Click click, boolean doubled) {
		long elapsed = ReturnByDeathClientController.getElapsedMs();
		if (elapsed < ReturnByDeathClientController.getShatterMs()) {
			double mouseX = click.x();
			double mouseY = click.y();
			int bx = buttonX();
			for (int i = 0; i < BUTTON_COUNT; i++) {
				int by = buttonY(i);
				if (mouseX >= bx && mouseX <= bx + BUTTON_W && mouseY >= by && mouseY <= by + BUTTON_H) {
					// Only the clicked button gets bound by chains — vanilla-clean otherwise.
					ReturnByDeathClientController.triggerLockedButton(i);
					return true;
				}
			}
		}
		return true;
	}

	private static final int BUTTON_COUNT = 2;
	private static final int BUTTON_W = 200;
	private static final int BUTTON_H = 20;
	private static final int BUTTON_GAP = 4;
	private static final int BUTTON_TOP_OFFSET = 72;

	// Single source of truth for the death-button bounds, shared by rendering, hover
	// detection and mouseClicked so the clickable area always matches the drawn button.
	// Buttons intentionally do NOT follow the glass-pane jitter: a button that wobbles
	// under the cursor has no stable boundary and clicks land outside it.
	private int buttonX() {
		return (this.width - BUTTON_W) / 2;
	}

	private int buttonY(int index) {
		return this.height / 4 + BUTTON_TOP_OFFSET + index * (BUTTON_H + BUTTON_GAP);
	}

	@Override
	public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
		if (!ReturnByDeathClientController.isActive()) {
			if (this.client != null) {
				this.client.setScreen(null);
			}
			return;
		}
		rebuildFractureGeometryIfNeeded(this.width, this.height);

		long elapsed = ReturnByDeathClientController.getElapsedMs();
		long act1Ms = ReturnByDeathClientController.getAct1Ms();               // 5500ms
		long shatterMs = ReturnByDeathClientController.getShatterMs();         // 7000ms
		long rewindStartMs = ReturnByDeathClientController.getRewindStartMs(); // 7600ms
		long act2Ms = ReturnByDeathClientController.getAct2Ms();               // 17000ms

		// 1. Expanding Monochrome Grayscale World Dome (begins at 6.85s and covers 100% of screen by 8.15s!)
		float grayFrac = ReturnByDeathClientController.getGrayscaleRadiusFraction(elapsed);
		if (grayFrac > 0.002F) {
			ReturnByDeathClientController.renderGrayscaleWorldCircle(ctx, this.width, this.height, grayFrac);
		}

		// 2. Act 1 & Act 2A (0.0s .. 7.0s): Locked Chained Death Screen + Slow Full-Screen Spider-Web Glass Cracks!
		if (elapsed < shatterMs) {
			double crackP = elapsed <= act1Ms
					? 0.0D
					: (elapsed - act1Ms) / (double) Math.max(1L, shatterMs - act1Ms);
			renderLockedDeathScreenAndGlassCracks(ctx, elapsed, act1Ms, crackP, mouseX, mouseY);
			return;
		}

		// 3. Act 2B & 2C (7.0s .. 17.0s): Full-Screen Glass Shatter + Monochrome Smooth World Rewind!
		renderShatterAndMonochromeRewind(ctx, elapsed, shatterMs, rewindStartMs, act2Ms);
	}

	private void renderLockedDeathScreenAndGlassCracks(DrawContext ctx, long elapsed, long act1Ms, double crackP, int mx, int my) {
		int sw = this.width;
		int sh = this.height;

		// Subtle glass pane tension vibration as cracks approach full-screen break (crackP > 0.55)
		int paneJitterX = 0;
		int paneJitterY = 0;
		if (crackP > 0.50D) {
			double amp = (crackP - 0.50D) * 5.2D;
			paneJitterX = (int) Math.round(Math.sin(elapsed * 0.095D) * amp);
			paneJitterY = (int) Math.round(Math.cos(elapsed * 0.125D) * amp);
		}

		// Light translucent Crimson Death Veil — kept subtle so the third-person body and the
		// scattered 3D inventory stay clearly readable, just like the vanilla death screen.
		int topAlpha = (int) Math.min(148, 60 + elapsed * 0.007D);
		int botAlpha = (int) Math.min(168, 82 + elapsed * 0.009D);
		ctx.fillGradient(0, 0, sw, sh, (topAlpha << 24) | 0x4E0710, (botAlpha << 24) | 0x1E0206);

		// 4-edge realistic double-beat ("lub-dub") crimson pulse + rising peripheral soul embers
		drawPeripheralDeathVignetteAndEmbers(ctx, sw, sh, elapsed, crackP);

		// Subtle frost-glass sheen growing gently as the screen prepares to crack
		if (crackP > 0.0D) {
			int sheenAlpha = (int) Math.round(12 * crackP);
			ctx.fill(0, 0, sw, sh, (sheenAlpha << 24) | 0xDCE6F7);
		}

		// Scaled 2.0x Authentic Vanilla Death Title
		boolean hc = ReturnByDeathClientController.isWorldHardcore();
		String title = hc ? "Game Over!" : "You Died!";
		ctx.getMatrices().pushMatrix();
		ctx.getMatrices().translate((float) paneJitterX, (float) paneJitterY);
		ctx.getMatrices().scale(2.0F, 2.0F);
		int tw = this.textRenderer.getWidth(title);
		ctx.drawTextWithShadow(this.textRenderer, title, (sw / 2 - tw) / 2, 30, 0xFFFFEFEF);
		ctx.getMatrices().popMatrix();

		// Death Cause + Score
		String cause = ReturnByDeathClientController.getDeathMessage();
		int cw = this.textRenderer.getWidth(cause);
		ctx.drawTextWithShadow(this.textRenderer, cause, (sw - cw) / 2 + paneJitterX, 85 + paneJitterY, 0xFFF2D9DE);

		String scoreLine = "Score: \u00A7e" + ReturnByDeathClientController.getScore();
		int scw = this.textRenderer.getWidth(scoreLine);
		ctx.drawTextWithShadow(this.textRenderer, scoreLine, (sw - scw) / 2 + paneJitterX, 100 + paneJitterY, 0xFFEAEAEA);

		// Vanilla-style death buttons (clean, no locks/chains) — chains only appear on the clicked one.
		// Buttons use the stable buttonX()/buttonY() bounds (no pane jitter) so their drawn
		// edges, hover area and click area always line up.
		long sinceRattle = System.currentTimeMillis() - ReturnByDeathClientController.getLockShakeClickMs();
		int rattleX = sinceRattle < 320L ? (int) (Math.sin(sinceRattle * 0.075D) * 3.5D) : 0;

		int bx = buttonX();
		int b1y = buttonY(0);
		int b2y = buttonY(1);

		String firstLabel = hc ? "Spectate World" : "Respawn";
		int lockedIdx = ReturnByDeathClientController.getLockedButtonIndex();
		float lockP = ReturnByDeathClientController.getLockProgress();

		int hovered = -1;
		if (mx >= bx && mx <= bx + BUTTON_W) {
			if (my >= b1y && my <= b1y + BUTTON_H) hovered = 0;
			else if (my >= b2y && my <= b2y + BUTTON_H) hovered = 1;
		}

		int shake0 = (lockedIdx == 0 && lockP > 0.0F) ? rattleX : 0;
		int shake1 = (lockedIdx == 1 && lockP > 0.0F) ? rattleX : 0;

		drawVanillaDeathButton(ctx, bx + shake0, b1y, BUTTON_W, BUTTON_H, firstLabel, hovered == 0, crackP);
		drawVanillaDeathButton(ctx, bx + shake1, b2y, BUTTON_W, BUTTON_H, "Title Screen", hovered == 1, crackP);

		// Chain & padlock binding animation, ONLY on the button that was just clicked.
		// drawBindingChains draws its own dimming overlay + locked frame strictly inside
		// the button bounds, so the effect has a clear edge instead of a floating plate.
		if (lockP > 0.0F && lockedIdx >= 0 && lockedIdx < BUTTON_COUNT) {
			int lx = bx + (lockedIdx == 0 ? shake0 : shake1);
			int ly = lockedIdx == 0 ? b1y : b2y;
			drawBindingChains(ctx, lx, ly, BUTTON_W, BUTTON_H, lockP);
		}

		// Ominous Abyssal Whisper Subtitle (4-stage progression across 0..5.5s Act 1 + 5.5..7.0s fracture)
		String whisper;
		int whisperBaseRgb;
		if (elapsed < 1800L) {
			whisper = "\u2726 FATE REJECTS THIS ENDING... \u2726";
			whisperBaseRgb = 0xFCA5A5;
		} else if (elapsed < 3700L) {
			whisper = "\u26D3 BOUND BY THE COVENANT OF RETURN BY DEATH \u26D3";
			whisperBaseRgb = 0xE9D5FF;
		} else if (elapsed < act1Ms) {
			whisper = "\u2727 UNSEALING TEMPORAL ANCHOR... \u2727";
			whisperBaseRgb = 0xFDE68A;
		} else {
			whisper = "\u2736 SHATTERING THE CAUSALITY VEIL... \u2736";
			whisperBaseRgb = 0xF8FAFC;
		}
		int whisperAlpha = 205 + (int) Math.round(45 * Math.sin(elapsed * 0.006D));
		int ww = this.textRenderer.getWidth(whisper);
		ctx.drawTextWithShadow(this.textRenderer, whisper, (sw - ww) / 2, b2y + 34, (whisperAlpha << 24) | whisperBaseRgb);

		// Act 2A (5.5s .. 7.0s): Slow Full-Screen Spider-Web Glass Fracture!
		if (crackP > 0.001D) {
			drawFullScreenGlassCracks(ctx, (float) crackP);
		}
	}

	/**
	 * Renders a 4-edge double-beat ("lub-dub") crimson vignette + 20 rising peripheral soul embers
	 * during the corpse lying & glass-fracture phases while keeping the center corpse & buttons clear.
	 */
	private void drawPeripheralDeathVignetteAndEmbers(DrawContext ctx, int sw, int sh, long elapsed, double crackP) {
		// Realistic cardiac double-beat synced to ~1040ms period
		double beatPhase = (elapsed % 1040L) / 1040.0D;
		double lub = Math.exp(-Math.pow((beatPhase - 0.12D) / 0.065D, 2.0D));
		double dub = 0.68D * Math.exp(-Math.pow((beatPhase - 0.28D) / 0.055D, 2.0D));
		double heartPulse = Math.min(1.0D, lub + dub);
		int pulseAlpha = (int) Math.round((24 + 54 * heartPulse) * (1.0D - crackP * 0.35D));

		if (pulseAlpha > 2) {
			ctx.fillGradient(0, 0, sw, 48, (pulseAlpha << 24) | 0xDC2626, 0x00DC2626);
			ctx.fillGradient(0, sh - 48, sw, sh, 0x00DC2626, (pulseAlpha << 24) | 0xDC2626);
		}

		// Horizontal left & right heartbeat vignette strips
		if (pulseAlpha > 2) {
			int sideA = (pulseAlpha * 4) / 5;
			int edgeCol = (sideA << 24) | 0x991B1B;
			int clearCol = 0x00991B1B;
			float sideW = Math.min(68.0F, sw * 0.16F);
			GuiVectorRenderer.submitQuads(ctx, false, 0.0F, 0.0F, sw, sh, (vc, pose) -> {
				GuiVectorRenderer.putQuad(vc, pose,
						0.0F, 0.0F, edgeCol,
						0.0F, sh, edgeCol,
						sideW, sh, clearCol,
						sideW, 0.0F, clearCol);
				GuiVectorRenderer.putQuad(vc, pose,
						sw - sideW, 0.0F, clearCol,
						sw - sideW, sh, clearCol,
						sw, sh, edgeCol,
						sw, 0.0F, edgeCol);
			});
		}

		// 20 peripheral rising abyssal soul embers (outer left & right bands so center stays unobstructed)
		float tSec = elapsed * 0.001F;
		GuiVectorRenderer.submitQuads(ctx, true, 0.0F, 0.0F, sw, sh, (vc, pose) -> {
			for (int i = 0; i < 20; i++) {
				boolean rightSide = (i % 2 == 1);
				float seed = (i * 0.6180339F) % 1.0F;
				float bandX = 0.04F + seed * 0.24F;
				float xBase = rightSide ? (1.0F - bandX) * sw : bandX * sw;
				float sway = (float) Math.sin(tSec * (1.3F + (i % 4) * 0.35F) + i * 1.7F) * 9.0F;
				float speed = 0.11F + (i % 5) * 0.028F;
				float yFrac = 1.06F - ((tSec * speed + seed * 1.37F) % 1.12F);
				float px = xBase + sway;
				float py = yFrac * sh;

				float env = (float) Math.sin(Math.max(0.0F, Math.min(1.0F, yFrac)) * Math.PI);
				int alpha = (int) Math.round(135 * env);
				if (alpha <= 6) continue;

				int rgb = crackP > 0.25D
						? ((i % 3 == 0) ? 0xE2E8F0 : 0xC4B5FD)
						: ((i % 3 == 0) ? 0xC084FC : 0xF87171);
				int coreCol = (alpha << 24) | rgb;
				float r = 1.6F + (i % 3) * 0.65F;

				GuiVectorRenderer.putQuad(vc, pose,
						px, py - r * 1.4F, coreCol,
						px - r, py, coreCol,
						px, py + r * 1.4F, coreCol,
						px + r, py, coreCol);
			}
		});
	}

	/**
	 * Clean vanilla-looking death button ("Respawn" / "Spectate World" / "Title Screen") with a
	 * crimson abyssal tint so it still matches the Void Sovereign death screen.
	 */
	private void drawVanillaDeathButton(DrawContext ctx, int x, int y, int w, int h, String label, boolean hovered, double crackP) {
		int bg = hovered ? 0xE03A1420 : 0xD81A1016;
		ctx.fill(x, y, x + w, y + h, bg);
		int borderCol = crackP > 0.05D ? 0xB894A3B8 : (hovered ? 0xFFF87171 : 0xFF7F1D1D);
		ctx.drawStrokedRectangle(x, y, w, h, borderCol);
		ctx.fill(x + 1, y + 1, x + w - 1, y + 2, hovered ? 0x66FCA5A5 : 0x38FCA5A5);

		int textColor = hovered ? 0xFFFFFFFF : 0xFFE5E7EB;
		int lw = this.textRenderer.getWidth(label);
		ctx.drawTextWithShadow(this.textRenderer, label, x + (w - lw) / 2, y + 6, textColor);
	}

	/**
	 * Dedicated HD RGBA sprite assets for the clicked-button chain-and-padlock seal,
	 * eliminating procedural quad artifacts and keeping every link crisp across all GUI scales.
	 */
	private static final Identifier BUTTON_CHAIN_A_TEX = Identifier.of(HardcoreToolsMod.MOD_ID, "textures/gui/button_chain_a.png");
	private static final Identifier BUTTON_CHAIN_B_TEX = Identifier.of(HardcoreToolsMod.MOD_ID, "textures/gui/button_chain_b.png");
	private static final Identifier BUTTON_PADLOCK_TEX = Identifier.of(HardcoreToolsMod.MOD_ID, "textures/gui/button_padlock.png");
	private static final int CHAIN_TEX_W = 600;
	private static final int CHAIN_TEX_H = 60;
	private static final int PADLOCK_TEX_SIZE = 96;

	/**
	 * Two forged iron chains shooting across the clicked button in an X and clamped by an
	 * ornate Void Sovereign padlock in the middle, rendered from dedicated 3x HD RGBA assets.
	 * lockP goes 1.0 -> 0.0 over 1.4s, so the bindings visibly snap shut and then dissolve.
	 */
	private void drawBindingChains(DrawContext ctx, int x, int y, int w, int h, float lockP) {
		float bind = 1.0F - lockP; // 0.0 = just clicked, 1.0 = fully dissolved
		float alpha = lockP <= 0.28F ? lockP / 0.28F : 1.0F;
		float alphaF = Math.max(0.0F, Math.min(1.0F, alpha));
		int a = (int) Math.round(255 * alphaF);
		if (a <= 6) {
			return;
		}

		// 1. Locked button boundary: subtle dark veil inside the button + crisp steel/crimson frame
		int overlayA = (int) Math.round(125 * Math.min(1.0F, bind * 4.0F) * alphaF);
		if (overlayA > 0) {
			ctx.fill(x + 1, y + 1, x + w - 1, y + h - 1, (overlayA << 24) | 0x08090E);
		}
		ctx.drawStrokedRectangle(x, y, w, h, (a << 24) | 0x94A3B8);
		if (w > 4 && h > 4) {
			ctx.drawStrokedRectangle(x + 1, y + 1, w - 2, h - 2, ((a * 3 / 5) << 24) | 0xF87171);
		}

		int tint = (a << 24) | 0x00FFFFFF;

		// 2. Chain A shoots left -> right at constant 1:1 link aspect (no horizontal stretching)
		float chainAP = Math.min(1.0F, bind * 5.2F);
		int drawWA = Math.round(w * chainAP);
		int regWA = Math.round(CHAIN_TEX_W * chainAP);
		if (drawWA > 1 && regWA > 1) {
			ctx.drawTexture(RenderPipelines.GUI_TEXTURED, BUTTON_CHAIN_A_TEX, x, y,
					0.0F, 0.0F, drawWA, h, regWA, CHAIN_TEX_H, CHAIN_TEX_W, CHAIN_TEX_H, tint);
		}

		// 3. Chain B shoots right -> left right across Chain A (staggered by ~70ms for crisp X-snap)
		float chainBP = Math.max(0.0F, Math.min(1.0F, (bind - 0.05F) * 5.2F));
		int drawWB = Math.round(w * chainBP);
		int regWB = Math.round(CHAIN_TEX_W * chainBP);
		if (drawWB > 1 && regWB > 1) {
			float uStart = (float) (CHAIN_TEX_W - regWB);
			ctx.drawTexture(RenderPipelines.GUI_TEXTURED, BUTTON_CHAIN_B_TEX, x + w - drawWB, y,
					uStart, 0.0F, drawWB, h, regWB, CHAIN_TEX_H, CHAIN_TEX_W, CHAIN_TEX_H, tint);
		}

		// 4. Center Void Sovereign Padlock snapping shut with ease-out-back bounce
		float padlockRaw = Math.max(0.0F, Math.min(1.0F, (bind - 0.09F) * 4.8F));
		if (padlockRaw > 0.02F) {
			float lockScale = easeOutBack(padlockRaw);
			float cx = x + w * 0.5F;
			float cy = y + h * 0.5F;
			int lockSize = Math.max(12, h - 2); // 18x18 settled (stays strictly <= 20px button height even on bounce)
			int halfLock = lockSize / 2;

			ctx.getMatrices().pushMatrix();
			ctx.getMatrices().translate(cx, cy);
			ctx.getMatrices().scale(lockScale, lockScale);
			ctx.drawTexture(RenderPipelines.GUI_TEXTURED, BUTTON_PADLOCK_TEX, -halfLock, -halfLock,
					0.0F, 0.0F, lockSize, lockSize, PADLOCK_TEX_SIZE, PADLOCK_TEX_SIZE, PADLOCK_TEX_SIZE, PADLOCK_TEX_SIZE, tint);
			ctx.getMatrices().popMatrix();
		}

		// 5. Brief golden-crimson impact spark right as the padlock clamps shut
		float sparkEnv = Math.max(0.0F, 1.0F - Math.abs(bind - 0.16F) * 9.0F) * alphaF;
		if (sparkEnv > 0.04F) {
			int cx = x + w / 2;
			int cy = y + h / 2;
			int sa = (int) Math.round(210 * sparkEnv);
			ctx.fill(cx - 11, cy, cx + 11, cy + 1, (sa << 24) | 0xFEF3C7);
			ctx.fill(cx, cy - 8, cx + 1, cy + 8, (sa << 24) | 0xFCA5A5);
		}
	}

	/** Ease-out-back: fast snap-in with a slight overshoot, then settles at 1.0. */
	private static float easeOutBack(float t) {
		float c1 = 1.70158F;
		float c3 = c1 + 1.0F;
		float u = Math.max(0.0F, Math.min(1.0F, t)) - 1.0F;
		return 1.0F + c3 * u * u * u + c1 * u * u;
	}

	private void drawFullScreenGlassCracks(DrawContext ctx, float crackP) {
		float px = getPhysicalPixelSize();

		GuiVectorRenderer.submitQuads(ctx, false, 0.0F, 0.0F, this.width, this.height, (quads, pose) -> {
			for (CrackSegment seg : crackSegments) {
				if (crackP <= seg.startT) continue;
				float segP = Math.min(1.0F, (crackP - seg.startT) / Math.max(0.01F, seg.endT - seg.startT));
				float ex = seg.x1 + (seg.x2 - seg.x1) * segP;
				float ey = seg.y1 + (seg.y2 - seg.y1) * segP;

				float dx = ex - seg.x1;
				float dy = ey - seg.y1;
				float len = (float) Math.hypot(dx, dy);
				if (len < 0.35F) continue;

				float nx = -dy / len;
				float ny = dx / len;

				// Compute true ~1px physical-pixel half-widths, tapering to a needle point while actively growing
				float curEndW = seg.widthStartPx + (seg.widthEndPx - seg.widthStartPx) * segP;
				float tipPinch = segP < 0.99F ? 0.28F : 1.0F;
				float hwStart = seg.widthStartPx * 0.5F * px;
				float hwEnd = curEndW * 0.5F * px * tipPinch;

				// 1. Hairline dark glass-depth shadow offset by <1 physical pixel (+0.65px, +0.75px)
				float shOffX = 0.65F * px;
				float shOffY = 0.75F * px;
				int shadowA = Math.round(92.0F * seg.alphaScale);
				int shadowAEnd = Math.round(shadowA * (segP < 0.99F ? 0.35F : 0.85F));
				emitTaperedLine(quads, pose,
						seg.x1 + shOffX, seg.y1 + shOffY, nx * hwStart * 0.95F, ny * hwStart * 0.95F, (shadowA << 24) | 0x06080E,
						ex + shOffX, ey + shOffY, nx * hwEnd * 0.95F, ny * hwEnd * 0.95F, (shadowAEnd << 24) | 0x06080E);

				// 2. Subtle translucent cool-ice / amethyst refraction fringe on primary & secondary veins
				if (seg.tier <= 1) {
					int refA = Math.round((seg.tier == 0 ? 88.0F : 62.0F) * seg.alphaScale);
					int refAEnd = Math.round(refA * (segP < 0.99F ? 0.25F : 0.78F));
					int refRgb = seg.tier == 0 ? 0xC4D7F2 : 0xB8C7E0;
					emitTaperedLine(quads, pose,
							seg.x1, seg.y1, nx * hwStart * 1.18F, ny * hwStart * 1.18F, (refA << 24) | refRgb,
							ex, ey, nx * hwEnd * 1.18F, ny * hwEnd * 1.18F, (refAEnd << 24) | refRgb);
				}

				// 3. Razor-thin crystalline specular core (~0.5-0.9 physical px, semi-translucent — never thick opaque white)
				int coreA = Math.round((seg.tier == 0 ? 168.0F : (seg.tier == 1 ? 124.0F : 96.0F)) * seg.alphaScale);
				int coreAEnd = Math.round(coreA * (segP < 0.99F ? 0.35F : 0.82F));
				int coreRgb = seg.tier == 0 ? 0xEEF5FF : 0xDCE7F5;
				float coreScale = seg.tier == 0 ? 0.58F : 0.65F;
				emitTaperedLine(quads, pose,
						seg.x1, seg.y1, nx * hwStart * coreScale, ny * hwStart * coreScale, (coreA << 24) | coreRgb,
						ex, ey, nx * hwEnd * coreScale, ny * hwEnd * coreScale, (coreAEnd << 24) | coreRgb);

				// Tiny delicate 1.6px fracture-tip glint only while a primary vein is actively propagating
				if (seg.tier == 0 && segP > 0.05F && segP < 0.98F) {
					float sr = 1.6F * px;
					int tipSparkCol = 0x78E0ECFF;
					GuiVectorRenderer.putQuad(quads, pose,
							ex, ey - sr, tipSparkCol,
							ex - sr, ey, 0x48C7D2FE,
							ex, ey + sr, tipSparkCol,
							ex + sr, ey, 0x48C7D2FE);
				}
			}
		});

		// Subtle pinpoint glass-impact refraction at center (delicate 1px needles instead of a thick white flare)
		if (crackP > 0.08F) {
			float cx = this.width * 0.5F;
			float cy = this.height * 0.5F;
			float glowR = 9.0F + crackP * 20.0F;
			int centerAlpha = (int) Math.min(68, Math.round(crackP * crackP * 68.0F));
			GuiVectorRenderer.drawRadialDisc(ctx, true, cx, cy, glowR, 28, (centerAlpha << 24) | 0xE2EEFF, 0x00C4B5FD);

			int spikeAlpha = (int) Math.min(115, Math.round(crackP * 110.0F));
			if (spikeAlpha > 8) {
				float spikeLen = 8.0F + crackP * 26.0F;
				float spikeW = 0.65F * px;
				float pad = spikeLen + 3.0F;
				GuiVectorRenderer.submitQuads(ctx, true, cx - pad, cy - pad, cx + pad, cy + pad, (spikes, pose) -> {
					for (int k = 0; k < 5; k++) {
						double a = k * (Math.PI * 2.0D / 5.0D) + 0.31D;
						float cos = (float) Math.cos(a);
						float sin = (float) Math.sin(a);
						float spx = -sin * spikeW;
						float spy = cos * spikeW;
						int coreC = (spikeAlpha << 24) | 0xEEF5FF;
						int tipC = 0x00C7D2FE;
						GuiVectorRenderer.putQuad(spikes, pose,
								cx - cos * spikeLen, cy - sin * spikeLen, tipC,
								cx + spx, cy + spy, coreC,
								cx + cos * spikeLen, cy + sin * spikeLen, tipC,
								cx - spx, cy - spy, coreC);
					}
				});
			}
		}
	}

	private static void emitTaperedLine(
			VertexConsumer buf, Matrix3x2f pose,
			float x1, float y1, float ox1, float oy1, int col1,
			float x2, float y2, float ox2, float oy2, int col2
	) {
		GuiVectorRenderer.putQuad(buf, pose,
				x1 - ox1, y1 - oy1, col1,
				x1 + ox1, y1 + oy1, col1,
				x2 + ox2, y2 + oy2, col2,
				x2 - ox2, y2 - oy2, col2);
	}

	private static void emitQuadLine(
			VertexConsumer buf, Matrix3x2f pose,
			float x1, float y1, float x2, float y2,
			float ox, float oy, int argb
	) {
		GuiVectorRenderer.putQuad(buf, pose,
				x1 - ox, y1 - oy, argb,
				x1 + ox, y1 + oy, argb,
				x2 + ox, y2 + oy, argb,
				x2 - ox, y2 - oy, argb);
	}

	private void renderShatterAndMonochromeRewind(DrawContext ctx, long elapsed, long shatterMs, long rewindStartMs, long act2Ms) {
		int sw = this.width;
		int sh = this.height;
		int cx = sw / 2;
		int cy = sh / 2;

		double sinceShatterSec = (elapsed - shatterMs) / 1000.0D;
		double rewindRawP = elapsed < rewindStartMs
				? 0.0D
				: Math.min(1.0D, (elapsed - rewindStartMs) / (double) Math.max(1L, act2Ms - rewindStartMs));
		double rewindEasedP = ReturnByDeathClientController.easeInOutSine(rewindRawP);

		// 1. Subtle Glass-Break Glint + Fine Hairline Shockwave Ring at t = 7.00s .. 7.58s
		if (sinceShatterSec < 0.18D) {
			int flashAlpha = (int) Math.round(92 * Math.pow(1.0D - sinceShatterSec / 0.18D, 1.5D));
			ctx.fill(0, 0, sw, sh, (flashAlpha << 24) | 0xEEF5FF);
		}
		if (sinceShatterSec >= 0.0D && sinceShatterSec < 0.58D) {
			drawShatterShockwave(ctx, sw, sh, (float) (sinceShatterSec / 0.58D));
		}

		// 2. Peripheral Reverse-Time Warp Streaks pulling inward during fast-reverse (keeps center 100% clear!)
		if (rewindRawP > 0.01D && rewindRawP < 0.99D) {
			drawReverseTimeStreaks(ctx, sw, sh, elapsed, rewindRawP);
		}

		// 3. Cinema Widescreen Letterbox Framing (keeps center 3D monochrome world 100% crisp & clear!)
		ctx.fillGradient(0, 0, sw, 46, 0xD407090E, 0x0007090E);
		ctx.fillGradient(0, sh - 52, sw, sh, 0x0007090E, 0xDF07090E);

		// 4. Dual-Ring Astral Pocket-Watch Chronometer spinning backward during rewind
		drawMonochromeChronometer(ctx, cx, cy, Math.min(sw, sh) * 0.36F, elapsed, rewindEasedP);

		// 5. Full-Screen 64-Shard Tempered Glass Explosion tumbling & falling away (7.00s .. 8.95s)
		if (sinceShatterSec < 1.95D) {
			drawTumblingGlassShards(ctx, sw, sh, (float) sinceShatterSec);
		}

		// 6. Sleek Top & Bottom Rewind HUD Readout + Glowing Playhead Progress Bar
		double shownRewound = ReturnByDeathClientController.getRewoundSeconds() * rewindEasedP;
		String topTag = elapsed < rewindStartMs
				? "\u2726 SHATTERING FATE  \u2022  RECLAIMING SCATTERED SOUL \u2726"
				: "\u27F2 TEMPORAL REWIND IN PROGRESS";
		int topW = this.textRenderer.getWidth(topTag);
		int topX = (sw - topW) / 2;
		ctx.drawTextWithShadow(this.textRenderer, topTag, topX, 14, 0xFFE2E8F0);
		ctx.fill(topX - 22, 18, topX - 6, 19, 0x66C4B5FD);
		ctx.fill(topX + topW + 6, 18, topX + topW + 22, 19, 0x66C4B5FD);

		String timerText = String.format(Locale.ROOT, "-%.1fs  /  -%.0fs", shownRewound, ReturnByDeathClientController.getRewoundSeconds());
		int timeW = this.textRenderer.getWidth(timerText);
		ctx.drawTextWithShadow(this.textRenderer, timerText, (sw - timeW) / 2, sh - 36, CrimsonTheme.GOLD);

		// Dual-tone silver-gold progress bar with glowing diamond playhead gliding backward (right -> left)
		int barW = Math.min(260, sw - 80);
		int barX = (sw - barW) / 2;
		int barY = sh - 19;
		ctx.fill(barX - 1, barY - 1, barX + barW + 1, barY + 4, 0x550F172A);
		ctx.fill(barX, barY, barX + barW, barY + 3, 0x771E293B);
		int fillW = (int) Math.round(barW * (1.0D - rewindEasedP));
		if (fillW > 0) {
			ctx.fill(barX, barY, barX + fillW, barY + 2, 0xFFE2E8F0);
			ctx.fill(barX, barY + 2, barX + fillW, barY + 3, 0xCCFDE68A);
		}
		int headX = barX + fillW;
		ctx.fill(headX - 2, barY - 2, headX + 2, barY + 5, 0xCCFDE68A);
		ctx.fill(headX - 1, barY - 1, headX + 1, barY + 4, 0xFFFFFFFF);
	}

	private void drawShatterShockwave(DrawContext ctx, int sw, int sh, float tNorm) {
		float cx = sw * 0.5F;
		float cy = sh * 0.5F;
		float maxR = (float) Math.hypot(cx, cy) * 1.05F;
		float eased = 1.0F - (float) Math.pow(1.0D - tNorm, 2.6D);
		float r1 = eased * maxR;
		float r2 = Math.max(0.0F, eased - 0.14F) * maxR;
		int a1 = (int) Math.round(112 * (1.0F - tNorm));
		int a2 = (int) Math.round(78 * (1.0F - tNorm));

		int segs = 64;
		if (a1 > 4 && r1 > 4.0F) {
			GuiVectorRenderer.drawAnnulusRing(ctx, true, cx, cy, Math.max(0.0F, r1 - 3.4F), r1, segs, 0x00E0E7FF, (a1 << 24) | 0xEEF5FF);
		}
		if (a2 > 4 && r2 > 4.0F) {
			GuiVectorRenderer.drawAnnulusRing(ctx, true, cx, cy, Math.max(0.0F, r2 - 2.2F), r2, segs, 0x00C4B5FD, (a2 << 24) | 0xC4B5FD);
		}
	}

	private void drawReverseTimeStreaks(DrawContext ctx, int sw, int sh, long elapsed, double rewindRawP) {
		double speedEnv = Math.sin(rewindRawP * Math.PI);
		if (speedEnv <= 0.04D) {
			return;
		}
		float cx = sw * 0.5F;
		float cy = sh * 0.5F;
		float maxDiag = (float) Math.hypot(cx, cy);
		float tSec = elapsed * 0.001F;

		GuiVectorRenderer.submitQuads(ctx, true, 0.0F, 0.0F, sw, sh, (streaks, pose) -> {
			for (int i = 0; i < 28; i++) {
				double angle = (i * Math.PI * 2.0D / 28.0D) + Math.sin(i * 2.3D) * 0.09D;
				float cos = (float) Math.cos(angle);
				float sin = (float) Math.sin(angle);
				float cycle = (tSec * (1.15F + (i % 4) * 0.24F) + i * 0.37F) % 1.0F;
				float headFrac = 1.02F - cycle * 0.58F;
				float lenFrac = (0.06F + (i % 3) * 0.025F) * (float) speedEnv;
				float rInner = headFrac * maxDiag;
				float rOuter = (headFrac + lenFrac) * maxDiag;

				int alpha = (int) Math.round(92 * speedEnv * Math.sin(cycle * Math.PI));
				if (alpha <= 5) continue;

				int rgb = (i % 4 == 0) ? 0xFDE68A : ((i % 3 == 0) ? 0xC4B5FD : 0xE2E8F0);
				float ox = -sin * 0.75F;
				float oy = cos * 0.75F;
				float x0 = cx + cos * rInner, y0 = cy + sin * rInner;
				float x1 = cx + cos * rOuter, y1 = cy + sin * rOuter;
				int headCol = (alpha << 24) | rgb;
				int tailCol = 0x00E2E8F0;
				GuiVectorRenderer.putQuad(streaks, pose,
						x0 - ox, y0 - oy, headCol,
						x0 + ox, y0 + oy, headCol,
						x1 + ox, y1 + oy, tailCol,
						x1 - ox, y1 - oy, tailCol);
			}
		});
	}

	private void drawMonochromeChronometer(DrawContext ctx, int cx, int cy, float radius, long elapsed, double easedP) {
		int segs = 80;
		// 1. Outer silver hairline dial
		GuiVectorRenderer.drawAnnulusRing(ctx, true, cx, cy, Math.max(0.0F, radius - 1.5F), radius + 1.5F, segs, 0x54E2E8F0, 0x00E2E8F0);

		// 2. Inner counter-rotating arcane escapement ring
		float innerRingR = radius * 0.80F;
		GuiVectorRenderer.drawAnnulusRing(ctx, true, cx, cy, Math.max(0.0F, innerRingR - 0.9F), innerRingR + 0.9F, segs, 0x2EC4B5FD, 0x00C4B5FD);

		// 3. Center hollow escapement hub ring around crosshair
		float hubR = 15.5F;
		GuiVectorRenderer.drawAnnulusRing(ctx, true, cx, cy, hubR - 1.0F, hubR + 1.0F, 40, 0x44FDE68A, 0x00FDE68A);

		// 4. 60 Fine Second Sub-Ticks + 12 Hour Ticks + Counter-Rotating Inner Gear Notches + 3 Reverse Hands
		float pad = radius + 4.0F;
		GuiVectorRenderer.submitQuads(ctx, true, cx - pad, cy - pad, cx + pad, cy + pad, (quads, pose) -> {
			double dialSpin = -easedP * Math.PI * 2.0D;
			for (int i = 0; i < 60; i++) {
				double a = dialSpin + (i * Math.PI * 2.0D / 60.0D);
				float cos = (float) Math.cos(a);
				float sin = (float) Math.sin(a);
				boolean cardinal = (i % 15 == 0);
				boolean hourMark = (i % 5 == 0);
				float inner = cardinal ? radius - 13.0F : (hourMark ? radius - 7.5F : radius - 3.6F);
				float hw = cardinal ? 1.4F : (hourMark ? 1.0F : 0.55F);
				int col = cardinal ? 0x88FDE68A : (hourMark ? 0x6CF8FAFC : 0x34CBD5E1);
				emitQuadLine(quads, pose, cx + cos * inner, cy + sin * inner, cx + cos * radius, cy + sin * radius, -sin * hw, cos * hw, col);
			}

			double innerSpin = easedP * Math.PI * 3.0D;
			for (int i = 0; i < 24; i++) {
				double a = innerSpin + (i * Math.PI * 2.0D / 24.0D);
				float cos = (float) Math.cos(a);
				float sin = (float) Math.sin(a);
				emitQuadLine(quads, pose,
						cx + cos * (innerRingR - 3.2F), cy + sin * (innerRingR - 3.2F),
						cx + cos * (innerRingR + 2.2F), cy + sin * (innerRingR + 2.2F),
						-sin * 0.7F, cos * 0.7F, 0x36C4B5FD);
			}

			double secAngle = -Math.PI * 0.5D - easedP * Math.PI * 38.0D;
			double minAngle = -Math.PI * 0.5D - easedP * Math.PI * 14.0D;
			double hrAngle = -Math.PI * 0.5D - easedP * Math.PI * 2.5D;
			float sCos = (float) Math.cos(secAngle), sSin = (float) Math.sin(secAngle);
			float mCos = (float) Math.cos(minAngle), mSin = (float) Math.sin(minAngle);
			float hCos = (float) Math.cos(hrAngle), hSin = (float) Math.sin(hrAngle);
			emitQuadLine(quads, pose, cx + sCos * hubR, cy + sSin * hubR, cx + sCos * (radius - 6.0F), cy + sSin * (radius - 6.0F), -sSin * 0.65F, sCos * 0.65F, 0x3CC4B5FD);
			emitQuadLine(quads, pose, cx + mCos * hubR, cy + mSin * hubR, cx + mCos * (innerRingR - 6.0F), cy + mSin * (innerRingR - 6.0F), -mSin * 1.15F, mCos * 1.15F, 0x58F8FAFC);
			emitQuadLine(quads, pose, cx + hCos * hubR, cy + hSin * hubR, cx + hCos * (radius * 0.54F), cy + hSin * (radius * 0.54F), -hSin * 1.6F, hCos * 1.6F, 0x64FDE68A);
		});
	}

	private void drawTumblingGlassShards(DrawContext ctx, int sw, int sh, float tSec) {
		float fade = Math.max(0.0F, 1.0F - (tSec / 1.85F));
		int centerAlphaBase = (int) Math.round(52 * fade);
		int edgeAlphaBase = (int) Math.round(86 * fade);
		int litRimAlpha = (int) Math.round(132 * fade);
		int dimRimAlpha = (int) Math.round(46 * fade);
		if (edgeAlphaBase <= 3) {
			return;
		}

		float unitPx = getPhysicalPixelSize();
		float bevelHw = 0.50F * unitPx; // True ~1 physical pixel glass rim!

		float dragT = tSec * (1.0F - 0.16F * tSec);
		GuiVectorRenderer.submitQuads(ctx, false, 0.0F, 0.0F, sw, sh, (vc, pose) -> {
			for (GlassShard s : glassShards) {
				float px = s.cxPct * sw + s.vx * dragT;
				float py = s.cyPct * sh + s.vy * dragT + 255.0F * tSec * tSec;
				float rot = s.rotSpeed * tSec;
				float flipCos = (float) Math.cos(s.flipSpeed * tSec);
				float squeeze = Math.max(0.16F, Math.abs(flipCos));
				boolean specularGlint = Math.abs(flipCos) > 0.94F;

				int baseRgb;
				int cAlpha = centerAlphaBase;
				int eAlpha = edgeAlphaBase;
				if (specularGlint) {
					baseRgb = 0xE2EEFF;
					cAlpha = (int) Math.round(108 * fade);
					eAlpha = (int) Math.round(135 * fade);
				} else if (s.tintKind == 1) {
					baseRgb = 0x5C121B;
				} else if (s.tintKind == 2) {
					baseRgb = 0x6D5FA6;
				} else {
					baseRgb = 0x64748B;
				}
				int edgeRgb = (s.tintKind == 2) ? 0xC4B5FD : (s.tintKind == 1 ? 0xE2959E : 0xCBD5E1);
				int centerCol = (cAlpha << 24) | baseRgb;
				int edgeCol = (eAlpha << 24) | edgeRgb;
				int litRimCol = (litRimAlpha << 24) | 0xE6F0FF;
				int dimRimCol = (dimRimAlpha << 24) | 0x94A3B8;

				int verts = s.localAngles.length;
				float[] vxArr = new float[verts];
				float[] vyArr = new float[verts];
				for (int k = 0; k < verts; k++) {
					double a = s.localAngles[k] + rot;
					float lx = (float) Math.cos(a) * s.localRadii[k] * squeeze;
					float ly = (float) Math.sin(a) * s.localRadii[k];
					vxArr[k] = px + lx;
					vyArr[k] = py + ly;
				}

				// Translucent glass shard body (world stays clearly visible behind falling glass)
				for (int k = 0; k < verts; k++) {
					int nxt = (k + 1) % verts;
					GuiVectorRenderer.putTriangle(vc, pose,
							px, py, centerCol,
							vxArr[k], vyArr[k], edgeCol,
							vxArr[nxt], vyArr[nxt], edgeCol);
				}

				// Razor-thin ~1px directional bevel rim (only upper/left facets catch light)
				for (int k = 0; k < verts; k++) {
					int nxt = (k + 1) % verts;
					float dx = vxArr[nxt] - vxArr[k];
					float dy = vyArr[nxt] - vyArr[k];
					float len = (float) Math.hypot(dx, dy);
					if (len < 0.35F) continue;
					float nx = -dy / len;
					float ny = dx / len;
					boolean litEdge = (nx + ny) < 0.0F;
					emitQuadLine(vc, pose, vxArr[k], vyArr[k], vxArr[nxt], vyArr[nxt],
							nx * bevelHw, ny * bevelHw, litEdge ? litRimCol : dimRimCol);
				}
			}
		});
	}
}
