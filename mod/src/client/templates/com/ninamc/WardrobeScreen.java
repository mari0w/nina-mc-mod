package com.ninamc;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.${hudGraphics};
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.DefaultPlayerSkin;
import ${wardrobeSkinPackage}.PlayerSkin;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Pose;
import org.joml.Quaternionf;
import org.joml.Vector3f;
${keyEventImport}
${mouseButtonEventImport}

final class WardrobeScreen extends Screen {
    private static final int GAP = 3;
    private static final int CARD_WIDTH = 33;
    private static final int CARD_HEIGHT = 49;
    private static final int PREVIEW_WIDTH = 82;
    private static final int MIN_CONTENT_HEIGHT = 79;
    private static final int PADDING = 8;
    private static final int COLUMN_GAP = 10;
    private static final int HEADING_HEIGHT = 24;
    private static final int FOOTER_HEIGHT = 16;
    private static final int BUTTON_HEIGHT = 15;
    private static final int BUTTON_INSET = 2;
    private static final int BORDER = 0xFFACA797;
    private static final int PANEL = 0xFFF0EBDE;
    private static final int SLOT = 0xFFE2DDD0;
    private static final int FOCUS = 0xFF647D65;

    private final Wardrobe.Open opened;
    private final WardrobeGrid grid;
    private List<PlayerSkin> skins = List.of();
    private int left;
    private int top;
    private int cellsX;
    private int cellsY;
    private int cellsWidth;
    private int cellsHeight;
    private int contentY;
    private int contentHeight;
    private int previewX;
    private int right;
    private int bottom;
    private float rotation = -13f;
    private boolean rotating;
    private boolean scrolling;

    WardrobeScreen(Wardrobe.Open opened) {
        super(Component.translatable("block.nina_mc_mod.wardrobe"));
        this.opened = opened;
        grid = new WardrobeGrid(Wardrobe.SKINS.size(), Wardrobe.SKINS.indexOf(opened.skin()));
    }

    @Override
    protected void init() {
        if (skins.isEmpty()) {
            PlayerSkin original = DefaultPlayerSkin.getDefaultSkin();
            if (minecraft.player != null && minecraft.getConnection() != null) {
                var info = minecraft.getConnection().getPlayerInfo(minecraft.player.getUUID());
                if (info != null) {
                    original = info.getSkin();
                }
            }
            List<PlayerSkin> options = new ArrayList<>(Wardrobe.SKINS.size());
            for (String id : Wardrobe.SKINS) {
                options.add(WardrobeClientSkin.option(id, original));
            }
            skins = List.copyOf(options);
        }
        int columns = Math.min(WardrobeGrid.COLUMNS, skins.size());
        int rows = Math.min(WardrobeGrid.ROWS, grid.totalRows());
        cellsWidth = columns * (CARD_WIDTH + GAP) - GAP;
        cellsHeight = rows * (CARD_HEIGHT + GAP) - GAP;
        contentHeight = Math.max(MIN_CONTENT_HEIGHT, cellsHeight);
        int panelWidth = cellsWidth + PREVIEW_WIDTH + PADDING * 2 + COLUMN_GAP;
        int panelHeight = contentHeight + HEADING_HEIGHT + FOOTER_HEIGHT;
        left = (width - panelWidth) / 2;
        top = (height - panelHeight) / 2;
        cellsX = left + PADDING;
        contentY = top + HEADING_HEIGHT;
        cellsY = contentY + Math.max(0, (contentHeight - BUTTON_HEIGHT - 3 - cellsHeight) / 2);
        previewX = cellsX + cellsWidth + COLUMN_GAP;
        right = left + panelWidth;
        bottom = top + panelHeight;
    }

    @Override
    public void ${containerRender}(${hudGraphics} graphics, int mouseX, int mouseY, float delta) {
        super.${containerRender}(graphics, mouseX, mouseY, delta);
        graphics.fill(left + 1, top + 2, right + 1, bottom + 2, 0x66221D18);
        frame(graphics, left, top, right, bottom, PANEL, BORDER);
        var heading = label(getTitle(), "wardrobe_heading");
        graphics.${hudText}(font, heading, cellsX, top + 6, 0xFF302E27, false);
        graphics.fill(cellsX, top + 18, right - PADDING, top + 19, 0xFFCEC6B6);

        for (int index = grid.first(); index < grid.last(); index++) {
            int cell = index - grid.first();
            int x = cellsX + cell % WardrobeGrid.COLUMNS * (CARD_WIDTH + GAP);
            int y = cellsY + cell / WardrobeGrid.COLUMNS * (CARD_HEIGHT + GAP);
            boolean active = index == grid.selected();
            boolean hovered = contains(mouseX, mouseY, x, y, CARD_WIDTH, CARD_HEIGHT);
            frame(graphics, x, y, x + CARD_WIDTH, y + CARD_HEIGHT,
                active ? 0xFFDBE4D5 : hovered ? 0xFFE8E3D6 : SLOT, active ? FOCUS : BORDER);
            figure(graphics, skins.get(index), -10f, x + 3, y + 3, x + CARD_WIDTH - 3, y + CARD_HEIGHT - 3);
        }

        if (canScroll()) {
            int trackX = cellsX + cellsWidth + 3;
            graphics.fill(trackX, cellsY, trackX + 4, cellsY + cellsHeight, BORDER);
            int thumb = Math.max(8, cellsHeight * WardrobeGrid.ROWS / grid.totalRows());
            int travel = cellsHeight - thumb;
            int offset = travel * grid.topRow() / (grid.totalRows() - WardrobeGrid.ROWS);
            graphics.fill(trackX + 1, cellsY + offset, trackX + 3, cellsY + offset + thumb, FOCUS);
        }

        int previewRight = previewX + PREVIEW_WIDTH;
        int actionY = buttonY();
        frame(graphics, previewX, contentY, previewRight, actionY - 3, 0xFF6B756E, 0xFF7E8A7D);
        graphics.fillGradient(previewX + 1, contentY + 1, previewRight - 1, actionY - 4,
            0xFF788579, 0xFF4B5851);
        figure(graphics, skins.get(grid.selected()), rotation, previewX + 4, contentY + 4,
            previewRight - 4, actionY - 6);

        int applyRight = canRestore() ? splitButtons() - 2 : previewRight - BUTTON_INSET;
        actionButton(graphics, "nina_mc_mod.wardrobe.apply", previewX + BUTTON_INSET, applyRight, mouseX, mouseY, true);
        if (canRestore()) {
            actionButton(graphics, "nina_mc_mod.wardrobe.restore", splitButtons() + 2,
                previewRight - BUTTON_INSET, mouseX, mouseY, false);
        }
        var turn = label(Component.translatable("nina_mc_mod.wardrobe.rotate"), "wardrobe_hint");
        centeredText(graphics, turn, previewX, previewRight, contentY + contentHeight, bottom, 0xFF5C6054);
    }

    private void actionButton(${hudGraphics} graphics, String key, int x, int right, int mouseX, int mouseY, boolean primary) {
        int y = buttonY();
        boolean hover = contains(mouseX, mouseY, x, y, right - x, BUTTON_HEIGHT);
        int fill = primary ? (hover ? 0xFF446D50 : 0xFF355740) : (hover ? 0xFFF8F4EA : 0xFFE8E5D8);
        int border = primary ? 0xFF2C4B36 : 0xFFA3A696;
        frame(graphics, x, y, right, y + BUTTON_HEIGHT, fill, border);
        var text = label(Component.translatable(key), "wardrobe");
        centeredText(graphics, text, x, right, y, y + BUTTON_HEIGHT, primary ? 0xFFFAF6E9 : 0xFF344737);
    }

    private void centeredText(${hudGraphics} graphics, Component text, int left, int right, int top, int bottom, int color) {
        int x = left + (right - left - font.width(text)) / 2;
        int y = top + Math.round((bottom - top - font.lineHeight) / 2f) + 1;
        graphics.${hudText}(font, text, x, y, color, false);
    }

    private static Component label(Component component, String fontName) {
        return component.copy().withStyle(style -> style.withFont(${wardrobeFont}));
    }

    private static void figure(${hudGraphics} graphics, PlayerSkin skin, float yaw, int x, int y, int right, int bottom) {
        var state = new WardrobePreviewState();
        state.skin = skin;
        state.pose = Pose.STANDING;
        state.scale = 1f;
        state.ageScale = 1f;
        state.boundingBoxWidth = 0.6f;
        state.boundingBoxHeight = 1.8f;
        state.bodyRot = 180f + yaw;
        state.showHat = true;
        state.showJacket = true;
        state.showLeftPants = true;
        state.showRightPants = true;
        state.showLeftSleeve = true;
        state.showRightSleeve = true;
        ${portraitStateLighting}
        float scale = Math.min((bottom - y) / 2.06f, (right - x) / 1.02f);
        graphics.${submitPortraitEntity}(state, scale, new Vector3f(0, 0.91f, 0),
            new Quaternionf().rotateZ((float) Math.PI), new Quaternionf(), x, y, right, bottom);
    }

    private static void frame(${hudGraphics} graphics, int x, int y, int right, int bottom, int color, int border) {
        graphics.fill(x, y, right, bottom, border);
        graphics.fill(x + 1, y + 1, right - 1, bottom - 1, color);
    }

    @Override
    public boolean mouseClicked(${containerPressParameters}) {
        double mouseX = ${mousePositionX};
        double mouseY = ${mousePositionY};
        if (${mouseButtonCode} != InputConstants.MOUSE_BUTTON_LEFT) {
            return false;
        }
        if (contains(mouseX, mouseY, cellsX, cellsY, cellsWidth, cellsHeight)) {
            int column = (int) (mouseX - cellsX) / (CARD_WIDTH + GAP);
            int row = (int) (mouseY - cellsY) / (CARD_HEIGHT + GAP);
            int index = grid.first() + row * WardrobeGrid.COLUMNS + column;
            if (index < grid.last()) {
                grid.select(index);
            }
            return true;
        }
        if (canScroll() && contains(mouseX, mouseY, cellsX + cellsWidth + 3, cellsY, 4, cellsHeight)) {
            scrolling = true;
            scrollbar(mouseY);
            return true;
        }
        int buttonLeft = previewX + BUTTON_INSET;
        int buttonRight = previewX + PREVIEW_WIDTH - BUTTON_INSET;
        int applyRight = canRestore() ? splitButtons() - 2 : buttonRight;
        if (contains(mouseX, mouseY, buttonLeft, buttonY(), applyRight - buttonLeft, BUTTON_HEIGHT)) {
            applySkin();
            return true;
        }
        int restoreLeft = splitButtons() + 2;
        if (canRestore() && contains(mouseX, mouseY, restoreLeft, buttonY(), buttonRight - restoreLeft, BUTTON_HEIGHT)) {
            return restoreSkin();
        }
        rotating = contains(mouseX, mouseY, previewX, contentY, PREVIEW_WIDTH, buttonY() - contentY - 3);
        return rotating;
    }

    @Override
    public boolean mouseDragged(${containerDragParameters}) {
        if (rotating) {
            rotate((float) dx * 3.4f);
            return true;
        }
        if (scrolling) {
            scrollbar(${mousePositionY});
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseReleased(${containerReleaseParameters}) {
        boolean handled = rotating || scrolling;
        rotating = false;
        scrolling = false;
        return handled;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        if (vertical == 0 || !canScroll() || !contains(mouseX, mouseY, left, top, right - left, bottom - top)) {
            return false;
        }
        grid.scroll(vertical > 0 ? -1 : 1);
        return true;
    }

    @Override
    public boolean keyPressed(${keyEventParameters}) {
        int key = ${keyEventCode};
        if (keyDirection(key)) {
            return true;
        }
        if (key == InputConstants.KEY_RETURN || key == InputConstants.KEY_SPACE) {
            applySkin();
            return true;
        }
        if (key == InputConstants.KEY_R && canRestore()) {
            restoreSkin();
            return true;
        }
        if (key == InputConstants.KEY_Q || key == InputConstants.KEY_E) {
            rotate(key == InputConstants.KEY_Q ? -22.5f : 22.5f);
            return true;
        }
        return super.keyPressed(${keyEventArguments});
    }

    boolean keyDirection(int key) {
        if (key == InputConstants.KEY_LEFT || key == InputConstants.KEY_RIGHT) {
            grid.move(key == InputConstants.KEY_LEFT ? -1 : 1, 0);
            return true;
        }
        if (key == InputConstants.KEY_UP || key == InputConstants.KEY_DOWN) {
            grid.move(0, key == InputConstants.KEY_UP ? -1 : 1);
            return true;
        }
        return false;
    }

    void applySkin() {
        choose(Wardrobe.SKINS.get(grid.selected()));
    }

    boolean restoreSkin() {
        if (!canRestore()) {
            return false;
        }
        choose(Wardrobe.ORIGINAL);
        return true;
    }

    private boolean canRestore() {
        return !Wardrobe.ORIGINAL.equals(opened.skin());
    }

    private boolean canScroll() {
        return grid.totalRows() > WardrobeGrid.ROWS;
    }

    private void choose(String id) {
        if (ClientPlayNetworking.canSend(Wardrobe.Choose.TYPE)) {
            ClientPlayNetworking.send(new Wardrobe.Choose(opened.position(), id));
            onClose();
        }
    }

    void rotate(float amount) {
        rotation = Mth.wrapDegrees(rotation + amount);
    }

    private void scrollbar(double y) {
        int range = Math.max(0, grid.totalRows() - WardrobeGrid.ROWS);
        int row = (int) Math.round((y - cellsY) * range / cellsHeight);
        grid.scroll(row - grid.topRow());
    }

    private int splitButtons() {
        return previewX + PREVIEW_WIDTH / 2;
    }

    private int buttonY() {
        return contentY + contentHeight - BUTTON_HEIGHT;
    }

    private static boolean contains(double x, double y, int left, int top, int width, int height) {
        return x >= left && x < left + width && y >= top && y < top + height;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
