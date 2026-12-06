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
    private static final int BUTTON_HEIGHT = 17;
    private static final int LIGHT_EDGE = 0xFFFCF8EB;
    private static final int DARK_EDGE = 0xFF55534B;
    private static final int PANEL = 0xFFE4DFD0;
    private static final int SLOT = 0xFFB1AFA3;
    private static final int PREVIEW = 0xFF5A635E;
    private static final int FOCUS = 0xFF47785D;

    private final Wardrobe.Open opened;
    private final WardrobeGrid grid;
    private List<PlayerSkin> skins = List.of();
    private int left;
    private int top;
    private int cellsX;
    private int cellsY;
    private int cellsWidth;
    private int cellsHeight;
    private int cardWidth;
    private int cardHeight;
    private int previewX;
    private int previewWidth;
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
        boolean single = skins.size() == 1;
        cardWidth = single ? 64 : Math.clamp((width - 118) / WardrobeGrid.COLUMNS - GAP, 25, 45);
        cardHeight = single ? Math.clamp(height - 62, 72, 146)
            : Math.clamp((height - 54) / WardrobeGrid.ROWS, 44, 74);
        cellsWidth = columns * (cardWidth + GAP) - GAP;
        cellsHeight = rows * (cardHeight + GAP) - GAP;
        previewWidth = Math.clamp(width - cellsWidth - 36, 63, single ? 126 : 100);
        int panelWidth = cellsWidth + previewWidth + 31;
        left = (width - panelWidth) / 2;
        top = (height - cellsHeight - 53) / 2;
        cellsX = left + 9;
        cellsY = top + 32;
        previewX = cellsX + cellsWidth + 13;
        right = left + panelWidth;
        bottom = cellsY + cellsHeight + 17;
    }

    @Override
    public void ${containerRender}(${hudGraphics} graphics, int mouseX, int mouseY, float delta) {
        super.${containerRender}(graphics, mouseX, mouseY, delta);
        graphics.fill(left - 2, top - 2, right + 2, bottom + 2, 0xFF252622);
        frame(graphics, left, top, right, bottom, PANEL, LIGHT_EDGE, DARK_EDGE);
        graphics.${hudText}(font, label(getTitle(), "wardrobe_heading"), left + 10, top + 10, 0xFF252A24, false);
        graphics.fill(left + 9, top + 27, right - 9, top + 28, 0xFFB7AB93);

        for (int index = grid.first(); index < grid.last(); index++) {
            int cell = index - grid.first();
            int x = cellsX + cell % WardrobeGrid.COLUMNS * (cardWidth + GAP);
            int y = cellsY + cell / WardrobeGrid.COLUMNS * (cardHeight + GAP);
            boolean active = index == grid.selected();
            boolean hovered = contains(mouseX, mouseY, x, y, cardWidth, cardHeight);
            frame(graphics, x, y, x + cardWidth, y + cardHeight,
                active ? 0xFFD5DFCD : hovered ? 0xFFC8C7BB : SLOT,
                active ? FOCUS : 0xFF777569, active ? FOCUS : LIGHT_EDGE);
            if (active) {
                graphics.fill(x + 1, y + 1, x + cardWidth - 1, y + 2, FOCUS);
                graphics.fill(x + 1, y + cardHeight - 2, x + cardWidth - 1, y + cardHeight - 1, FOCUS);
            }
            int thumbnailHeight = Math.min(cardHeight - 6, 104);
            int thumbnailTop = y + (cardHeight - thumbnailHeight) / 2;
            figure(graphics, skins.get(index), -10f, x + 3, thumbnailTop, x + cardWidth - 3, thumbnailTop + thumbnailHeight);
        }

        if (canScroll()) {
            int trackX = cellsX + cellsWidth + 4;
            graphics.fill(trackX, cellsY, trackX + 5, cellsY + cellsHeight, DARK_EDGE);
            int thumb = Math.max(8, cellsHeight * WardrobeGrid.ROWS / grid.totalRows());
            int travel = cellsHeight - thumb;
            int offset = travel * grid.topRow() / (grid.totalRows() - WardrobeGrid.ROWS);
            graphics.fill(trackX + 1, cellsY + offset, trackX + 4, cellsY + offset + thumb, LIGHT_EDGE);
        }

        frame(graphics, previewX, cellsY, previewX + previewWidth, cellsY + cellsHeight, PREVIEW, DARK_EDGE, LIGHT_EDGE);
        int buttonY = buttonY();
        graphics.fillGradient(previewX + 1, cellsY + 1, previewX + previewWidth - 1, buttonY - 3,
            0xFF707A72, 0xFF45514B);
        figure(graphics, skins.get(grid.selected()), rotation, previewX + 4, cellsY + 5,
            previewX + previewWidth - 4, buttonY - 7);
        int applyRight = canRestore() ? splitButtons() - 1 : previewX + previewWidth - 4;
        actionButton(graphics, "nina_mc_mod.wardrobe.apply", previewX + 4, applyRight, mouseX, mouseY, true);
        if (canRestore()) {
            actionButton(graphics, "nina_mc_mod.wardrobe.restore", splitButtons() + 1,
                previewX + previewWidth - 4, mouseX, mouseY, false);
        }
        var turn = label(Component.translatable("nina_mc_mod.wardrobe.rotate"), "wardrobe");
        graphics.${hudText}(font, turn, previewX + (previewWidth - font.width(turn)) / 2, bottom - 14,
            0xFF3A3C35, false);
    }

    private void actionButton(${hudGraphics} graphics, String key, int x, int right, int mouseX, int mouseY, boolean primary) {
        int y = buttonY();
        boolean hover = contains(mouseX, mouseY, x, y, right - x, BUTTON_HEIGHT);
        int color = hover ? 0xFFDEECD9 : primary ? 0xFFC2D7BB : PANEL;
        frame(graphics, x, y, right, y + BUTTON_HEIGHT, color, LIGHT_EDGE, FOCUS);
        var text = label(Component.translatable(key), "wardrobe");
        graphics.${hudText}(font, text, x + (right - x - font.width(text)) / 2, y + 3, 0xFF1E3527, false);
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

    private static void frame(${hudGraphics} graphics, int x, int y, int right, int bottom, int color, int topEdge, int bottomEdge) {
        graphics.fill(x, y, right, bottom, color);
        graphics.fill(x, y, right, y + 1, topEdge);
        graphics.fill(x, y, x + 1, bottom, topEdge);
        graphics.fill(x, bottom - 1, right, bottom, bottomEdge);
        graphics.fill(right - 1, y, right, bottom, bottomEdge);
    }

    @Override
    public boolean mouseClicked(${containerPressParameters}) {
        double mouseX = ${mousePositionX};
        double mouseY = ${mousePositionY};
        if (${mouseButtonCode} != InputConstants.MOUSE_BUTTON_LEFT) {
            return false;
        }
        if (contains(mouseX, mouseY, cellsX, cellsY, cellsWidth, cellsHeight)) {
            int column = (int) (mouseX - cellsX) / (cardWidth + GAP);
            int row = (int) (mouseY - cellsY) / (cardHeight + GAP);
            int index = grid.first() + row * WardrobeGrid.COLUMNS + column;
            if (index < grid.last()) {
                grid.select(index);
            }
            return true;
        }
        if (canScroll() && contains(mouseX, mouseY, cellsX + cellsWidth, cellsY, 12, cellsHeight)) {
            scrolling = true;
            scrollbar(mouseY);
            return true;
        }
        if (contains(mouseX, mouseY, previewX + 4, buttonY(), previewWidth - 8, BUTTON_HEIGHT)) {
            if (canRestore() && mouseX >= splitButtons()) {
                restoreSkin();
            } else {
                applySkin();
            }
            return true;
        }
        rotating = contains(mouseX, mouseY, previewX, cellsY, previewWidth, buttonY() - cellsY);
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
        return previewX + previewWidth / 2;
    }

    private int buttonY() {
        return cellsY + cellsHeight - 21;
    }

    private static boolean contains(double x, double y, int left, int top, int width, int height) {
        return x >= left && x < left + width && y >= top && y < top + height;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
