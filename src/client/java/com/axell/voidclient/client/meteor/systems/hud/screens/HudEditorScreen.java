/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/systems/hud/screens/HudEditorScreen.java
 * Void: plain vanilla Screen in Void's crimson style instead of Meteor's WidgetScreen. Same editing as Meteor
 * (drag with snapping, box selection, click to toggle, Enter / Delete / arrow keys); right-click on an element opens
 * its settings in the dashboard, right-click on empty space opens a small "add element" menu (Meteor:
 * AddHudElementScreen / HudElementPresetsScreen). The editor draws the HUD itself, also outside a world.
 */

package com.axell.voidclient.client.meteor.systems.hud.screens;

import com.axell.voidclient.client.gui.CrimsonTheme;
import com.axell.voidclient.client.gui.dashboard.VoidDashboardScreen;
import com.axell.voidclient.client.meteor.renderer.Renderer2D;
import com.axell.voidclient.client.meteor.systems.hud.Hud;
import com.axell.voidclient.client.meteor.systems.hud.HudElement;
import com.axell.voidclient.client.meteor.systems.hud.HudElementInfo;
import com.axell.voidclient.client.meteor.utils.Utils;
import com.axell.voidclient.client.meteor.utils.misc.input.Input;
import com.axell.voidclient.client.meteor.utils.other.Snapper;
import com.axell.voidclient.client.meteor.utils.render.color.Color;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import static com.axell.voidclient.client.meteor.VoidCore.mc;

public class HudEditorScreen extends Screen implements Snapper.Container {
    private static final Color SPLIT_LINES_COLOR = new Color(255, 255, 255, 75);

    private static final Color INACTIVE_BG_COLOR = new Color(200, 25, 25, 50);
    private static final Color INACTIVE_OL_COLOR = new Color(200, 25, 25, 200);

    private static final Color HOVER_BG_COLOR = new Color(200, 200, 200, 50);
    private static final Color HOVER_OL_COLOR = new Color(200, 200, 200, 200);

    private static final Color SELECTION_BG_COLOR = new Color(225, 225, 225, 25);
    private static final Color SELECTION_OL_COLOR = new Color(225, 225, 225, 100);

    private static final int MENU_W = 130, MENU_ROW = 12;

    private final Screen parent;
    private final Hud hud;

    private final Snapper snapper;
    private Snapper.Element selectionSnapBox;

    private int lastMouseX, lastMouseY;

    private boolean pressed;
    private int clickX, clickY;
    private final List<HudElement> selection = new ArrayList<>();
    private boolean moved, dragging;
    private HudElement addedHoveredToSelectionWhenClickedElement;

    private double splitLinesAnimation;

    // "add element" menu (GUI coordinates); the element is placed at addX / addY (framebuffer pixels)
    private boolean menuOpen;
    private HudElementInfo<?> menuInfo;
    private int menuX, menuY, addX, addY;

    public HudEditorScreen(Screen parent) {
        super(Component.literal("HUD Editor"));

        this.parent = parent;
        hud = Hud.get();
        snapper = new Snapper(this);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        hud.save();
        mc.setScreen(parent);
    }

    // input

    @Override
    public boolean mouseClicked(MouseButtonEvent click, boolean doubled) {
        if (menuOpen) {
            menuClick((int) click.x(), (int) click.y(), click.button());
            return true;
        }

        double s = mc.getWindow().getGuiScale();
        double mouseX = click.x() * s;
        double mouseY = click.y() * s;

        if (click.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            pressed = true;
            selectionSnapBox = null;

            HudElement hovered = getHovered((int) mouseX, (int) mouseY);
            dragging = hovered != null;
            if (dragging) {
                if (!selection.contains(hovered)) {
                    selection.clear();
                    selection.add(hovered);
                    addedHoveredToSelectionWhenClickedElement = hovered;
                }
            } else selection.clear();

            clickX = (int) mouseX;
            clickY = (int) mouseY;
            lastMouseX = clickX;
            lastMouseY = clickY;
        }

        return true;
    }

    @Override
    public void mouseMoved(double mouseX, double mouseY) {
        double s = mc.getWindow().getGuiScale();

        mouseX *= s;
        mouseY *= s;

        if (dragging && !selection.isEmpty()) {
            if (selectionSnapBox == null) selectionSnapBox = new SelectionBox();
            snapper.move(selectionSnapBox, (int) mouseX - lastMouseX, (int) mouseY - lastMouseY);
        }

        if (pressed && ((int) mouseX != clickX || (int) mouseY != clickY)) moved = true;

        lastMouseX = (int) mouseX;
        lastMouseY = (int) mouseY;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent click) {
        if (menuOpen) return true;

        double s = mc.getWindow().getGuiScale();
        double mouseX = click.x() * s;
        double mouseY = click.y() * s;

        if (click.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) pressed = false;

        if (addedHoveredToSelectionWhenClickedElement != null) {
            selection.remove(addedHoveredToSelectionWhenClickedElement);
            addedHoveredToSelectionWhenClickedElement = null;
        }

        if (moved) {
            if (click.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT && !dragging) fillSelection((int) mouseX, (int) mouseY);
        } else {
            if (click.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
                HudElement hovered = getHovered((int) mouseX, (int) mouseY);
                if (hovered != null) hovered.toggle();
            } else if (click.button() == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
                HudElement hovered = getHovered((int) mouseX, (int) mouseY);

                if (hovered != null) {
                    hud.save();
                    mc.setScreen(VoidDashboardScreen.forHudElement(hovered));
                } else openMenu((int) click.x(), (int) click.y(), (int) mouseX, (int) mouseY);
            }
        }

        if (click.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            snapper.unsnap();
            moved = dragging = false;
        }

        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent input) {
        if (menuOpen) {
            if (input.key() == GLFW.GLFW_KEY_ESCAPE) {
                if (menuInfo != null) menuInfo = null;
                else menuOpen = false;
            }
            return true;
        }

        if (!pressed) {
            boolean ctrl = Input.isKeyPressed(GLFW.GLFW_KEY_LEFT_CONTROL) || Input.isKeyPressed(GLFW.GLFW_KEY_RIGHT_CONTROL);

            if (input.key() == GLFW.GLFW_KEY_ENTER || input.key() == GLFW.GLFW_KEY_KP_ENTER) {
                HudElement hovered = getHovered(lastMouseX, lastMouseY);
                if (hovered != null) hovered.toggle();
                return true;
            } else if (input.key() == GLFW.GLFW_KEY_DELETE) {
                HudElement hovered = getHovered(lastMouseX, lastMouseY);

                if (hovered != null) hovered.remove();
                else {
                    for (HudElement element : selection) element.remove();
                    selection.clear();
                }
                return true;
            } else if (input.key() == GLFW.GLFW_KEY_A && ctrl) {
                // Void: select all
                selection.clear();
                for (HudElement element : hud) selection.add(element);
                return true;
            } else if (!selection.isEmpty()) {
                int pixels = ctrl ? 10 : 1;
                int dx = 0, dy = 0;

                switch (input.key()) {
                    case GLFW.GLFW_KEY_UP -> dy = -pixels;
                    case GLFW.GLFW_KEY_DOWN -> dy = pixels;
                    case GLFW.GLFW_KEY_RIGHT -> dx = pixels;
                    case GLFW.GLFW_KEY_LEFT -> dx = -pixels;
                }

                // manually move selection to bypass snapping
                if (dx != 0 || dy != 0) {
                    for (HudElement element : selection) element.move(dx, dy);
                    return true;
                }
            }
        }

        return super.keyPressed(input);
    }

    private void fillSelection(int mouseX, int mouseY) {
        int x1 = Math.min(clickX, mouseX);
        int x2 = Math.max(clickX, mouseX);

        int y1 = Math.min(clickY, mouseY);
        int y2 = Math.max(clickY, mouseY);

        for (HudElement e : hud) {
            if ((e.getX() <= x2 && e.getX2() >= x1) && (e.getY() <= y2 && e.getY2() >= y1)) selection.add(e);
        }
    }

    // add menu

    private void openMenu(int guiX, int guiY, int fbX, int fbY) {
        menuOpen = true;
        menuInfo = null;
        addX = fbX;
        addY = fbY;
        menuX = Math.min(guiX, width - MENU_W - 2);
        menuY = guiY;
    }

    private List<String> menuRows() {
        List<String> rows = new ArrayList<>();
        if (menuInfo == null) {
            for (HudElementInfo<?> info : hud.infos.values()) rows.add(info.title + (info.hasPresets() ? "  ›" : ""));
        } else {
            rows.add("‹ " + menuInfo.title);
            for (HudElementInfo<?>.Preset preset : menuInfo.presets) rows.add(preset.title);
        }
        return rows;
    }

    private int menuTop(int rows) {
        int h = rows * MENU_ROW + 6;
        return Math.max(2, Math.min(menuY, height - h - 2));
    }

    private void menuClick(int mx, int my, int button) {
        List<String> rows = menuRows();
        int top = menuTop(rows.size());
        int index = (my - top - 3) / MENU_ROW;

        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT || mx < menuX || mx > menuX + MENU_W || my < top + 3 || index < 0 || index >= rows.size()) {
            menuOpen = false;
            return;
        }

        if (menuInfo == null) {
            HudElementInfo<?> info = new ArrayList<>(hud.infos.values()).get(index);
            if (info.hasPresets()) menuInfo = info;
            else {
                hud.add(info, addX, addY);
                menuOpen = false;
            }
        } else if (index == 0) {
            menuInfo = null;
        } else {
            hud.add(menuInfo.presets.get(index - 1), addX, addY);
            menuOpen = false;
        }
    }

    private void renderMenu(GuiGraphics graphics, int mx, int my) {
        List<String> rows = menuRows();
        int top = menuTop(rows.size());
        int h = rows.size() * MENU_ROW + 6;

        CrimsonTheme.drawRoundedRect(graphics, menuX, top, MENU_W, h, 4.0F, CrimsonTheme.withAlpha(CrimsonTheme.BG_WINDOW, 235));
        CrimsonTheme.drawRoundedOutline(graphics, menuX, top, MENU_W, h, 4.0F, 0.6F, CrimsonTheme.CRIMSON_BRIGHT);

        for (int i = 0; i < rows.size(); i++) {
            int ry = top + 3 + i * MENU_ROW;
            boolean hov = mx >= menuX && mx <= menuX + MENU_W && my >= ry && my < ry + MENU_ROW;
            if (hov) CrimsonTheme.drawRoundedRect(graphics, menuX + 2, ry, MENU_W - 4, MENU_ROW, 3.0F, CrimsonTheme.withAlpha(CrimsonTheme.CRIMSON, 120));
            int color = (menuInfo != null && i == 0) ? CrimsonTheme.CRIMSON_BRIGHT : (hov ? CrimsonTheme.TEXT_PRIMARY : CrimsonTheme.TEXT_SECONDARY);
            graphics.drawString(font, font.plainSubstrByWidth(rows.get(i), MENU_W - 10), menuX + 5, ry + 2, color);
        }
    }

    // snapping

    @Override
    public Iterable<Snapper.Element> getElements() {
        return () -> new Iterator<>() {
            private final Iterator<HudElement> it = hud.iterator();

            @Override
            public boolean hasNext() {
                return it.hasNext();
            }

            @Override
            public Snapper.Element next() {
                return it.next();
            }
        };
    }

    @Override
    public boolean shouldNotSnapTo(Snapper.Element element) {
        return selection.contains((HudElement) element);
    }

    @Override
    public int getSnappingRange() {
        return hud.snappingRange.get();
    }

    // rendering

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        // Void: no blur so the HUD stays readable; a dark backdrop outside a world
        if (mc.level == null) graphics.fill(0, 0, width, height, 0xFF0E0B0D);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        this.renderBackground(graphics, mouseX, mouseY, delta);

        hud.renderElements(graphics);

        double s = mc.getWindow().getGuiScale();
        int fbMouseX = (int) (mouseX * s);
        int fbMouseY = (int) (mouseY * s);

        Renderer2D.setGraphics(graphics);

        boolean renderSplitLines = pressed && !selection.isEmpty() && moved;
        if (renderSplitLines || splitLinesAnimation > 0) renderSplitLines(renderSplitLines, delta / 20);

        Renderer2D.COLOR.begin();
        onRender(fbMouseX, fbMouseY);
        Renderer2D.COLOR.render();

        Renderer2D.setGraphics(null);

        // hint bar
        String hint = hud.isEmpty()
            ? "Right-click to add an element  ·  Esc to close"
            : "Drag to move  ·  Click toggles  ·  Right-click: settings / add  ·  Del removes  ·  Ctrl+A selects all";
        int hw = font.width(hint) + 12;
        int hx = (width - hw) / 2;
        CrimsonTheme.drawRoundedRect(graphics, hx, 4, hw, 14, 4.0F, CrimsonTheme.withAlpha(CrimsonTheme.BG_WINDOW, 200));
        CrimsonTheme.drawRoundedOutline(graphics, hx, 4, hw, 14, 4.0F, 0.5F, CrimsonTheme.withAlpha(CrimsonTheme.CRIMSON_BRIGHT, 160));
        graphics.drawString(font, hint, hx + 6, 7, CrimsonTheme.TEXT_SECONDARY);
        if (!hud.active) {
            String off = "HUD is off: it only shows in this editor (turn it on in the dashboard HUD page)";
            graphics.drawString(font, off, (width - font.width(off)) / 2, 21, CrimsonTheme.GOLD);
        }

        if (menuOpen) renderMenu(graphics, mouseX, mouseY);
    }

    private void onRender(int mouseX, int mouseY) {
        // Inactive
        for (HudElement element : hud) {
            if (!element.isActive()) renderElement(element, INACTIVE_BG_COLOR, INACTIVE_OL_COLOR);
        }

        // Selected
        if (pressed && !dragging) fillSelection(mouseX, mouseY);
        for (HudElement element : selection) renderElement(element, HOVER_BG_COLOR, HOVER_OL_COLOR);
        if (pressed && !dragging) selection.clear();

        // Selection
        if (pressed && !dragging) {
            int x1 = Math.min(clickX, mouseX);
            int x2 = Math.max(clickX, mouseX);

            int y1 = Math.min(clickY, mouseY);
            int y2 = Math.max(clickY, mouseY);

            renderQuad(x1, y1, x2 - x1, y2 - y1, SELECTION_BG_COLOR, SELECTION_OL_COLOR);
        }

        // Hovered
        if (!pressed && !menuOpen) {
            HudElement hovered = getHovered(mouseX, mouseY);
            if (hovered != null) renderElement(hovered, HOVER_BG_COLOR, HOVER_OL_COLOR);
        }
    }

    private HudElement getHovered(int mouseX, int mouseY) {
        for (HudElement element : hud) {
            if (mouseX >= element.x && mouseX <= element.x + element.getWidth() && mouseY >= element.y && mouseY <= element.y + element.getHeight())
                return element;
        }

        return null;
    }

    private void renderQuad(double x, double y, double w, double h, Color bgColor, Color olColor) {
        Renderer2D.COLOR.quad(x + 1, y + 1, w - 2, h - 2, bgColor);

        Renderer2D.COLOR.quad(x, y, w, 1, olColor);
        Renderer2D.COLOR.quad(x, y + h - 1, w, 1, olColor);
        Renderer2D.COLOR.quad(x, y + 1, 1, h - 2, olColor);
        Renderer2D.COLOR.quad(x + w - 1, y + 1, 1, h - 2, olColor);
    }

    private void renderElement(HudElement element, Color bgColor, Color olColor) {
        renderQuad(element.x, element.y, element.getWidth(), element.getHeight(), bgColor, olColor);
    }

    private void renderSplitLines(boolean increment, double delta) {
        if (increment) splitLinesAnimation += delta * 6;
        else splitLinesAnimation -= delta * 6;
        splitLinesAnimation = Mth.clamp(splitLinesAnimation, 0, 1);

        Renderer2D renderer = Renderer2D.COLOR;
        renderer.begin();

        double w = Utils.getWindowWidth();
        double h = Utils.getWindowHeight();
        double w3 = w / 3.0;
        double h3 = h / 3.0;

        int prevA = SPLIT_LINES_COLOR.a;
        SPLIT_LINES_COLOR.a *= splitLinesAnimation;

        renderSplitLine(renderer, w3, 0, w3, h);
        renderSplitLine(renderer, w3 * 2, 0, w3 * 2, h);

        renderSplitLine(renderer, 0, h3, w, h3);
        renderSplitLine(renderer, 0, h3 * 2, w, h3 * 2);

        SPLIT_LINES_COLOR.a = prevA;

        renderer.render();
    }

    private void renderSplitLine(Renderer2D renderer, double x, double y, double destX, double destY) {
        double incX = 0;
        double incY = 0;

        if (x == destX) incY = Utils.getWindowWidth() / 25.0;
        else incX = Utils.getWindowWidth() / 25.0;

        do {
            renderer.line(x, y, x + incX, y + incY, SPLIT_LINES_COLOR);

            x += incX * 2;
            y += incY * 2;

        } while (x < destX || y < destY);
    }

    public static boolean isOpen() {
        return mc != null && mc.screen instanceof HudEditorScreen;
    }

    private class SelectionBox implements Snapper.Element {
        private int x, y;
        private final int width, height;

        public SelectionBox() {
            // Void: plain bounding box of the selection (Meteor's min/max chain misses some cases)
            int x1 = Integer.MAX_VALUE;
            int y1 = Integer.MAX_VALUE;

            int x2 = Integer.MIN_VALUE;
            int y2 = Integer.MIN_VALUE;

            for (HudElement element : selection) {
                x1 = Math.min(x1, element.getX());
                y1 = Math.min(y1, element.getY());
                x2 = Math.max(x2, element.getX2());
                y2 = Math.max(y2, element.getY2());
            }

            this.x = x1;
            this.y = y1;
            this.width = x2 - x1;
            this.height = y2 - y1;
        }

        @Override
        public int getX() {
            return x;
        }

        @Override
        public int getY() {
            return y;
        }

        @Override
        public int getWidth() {
            return width;
        }

        @Override
        public int getHeight() {
            return height;
        }

        @Override
        public void setPos(int x, int y) {
            for (HudElement element : selection) element.setPos(x + (element.x - this.x), y + (element.y - this.y));

            this.x = x;
            this.y = y;
        }

        @Override
        public void move(int deltaX, int deltaY) {
            int lastX = x;
            int lastY = y;

            int border = Hud.get().border.get();
            x = Mth.clamp(x + deltaX, border, Utils.getWindowWidth() - width - border);
            y = Mth.clamp(y + deltaY, border, Utils.getWindowHeight() - height - border);

            for (HudElement element : selection) element.move(x - lastX, y - lastY);
        }
    }
}
