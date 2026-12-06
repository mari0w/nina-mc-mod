package com.ninamc;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.${hudGraphics};
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.DefaultPlayerSkin;
import ${wardrobeSkinPackage}.PlayerSkin;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.${identifier};
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Pose;
import org.joml.Quaternionf;
import org.joml.Vector3f;
${keyEventImport}
${mouseButtonEventImport}

final class WardrobeScreen extends Screen {
    private static final int GAP = 3;
    private static final int CARD_WIDTH = 31;
    private static final int CARD_HEIGHT = 49;
    private static final int PREVIEW_WIDTH = 76;
    private static final int PANEL_INSET = 5;
    private static final int GALLERY_INSET = 6;
    private static final int COLUMN_GAP = 2;
    private static final int HEADING_HEIGHT = 17;
    private static final int BUTTON_HEIGHT = 12;
    private static final int BUTTON_INSET = 7;
    private static final int GENDER_WIDTH = 25;
    private static final int CONTENT_HEIGHT = CARD_HEIGHT * WardrobeGrid.ROWS + GAP + 8;
    private static final int BRASS_TEXT = 0xFFF0D4A5;
    private static final ${identifier} ART = Platform.id("textures/gui/wardrobe.png");

    private final Wardrobe.Open opened;
    private final WardrobeGrid grid;
    private PlayerSkin original;
    private List<PlayerSkin> skins = List.of();
    private boolean female;
    private int left;
    private int top;
    private int cellsX;
    private int cellsY;
    private int cellsWidth;
    private int cellsHeight;
    private int contentY;
    private int previewX;
    private int right;
    private int bottom;
    private float rotation = -13f;
    private boolean rotating;
    private boolean scrolling;

    WardrobeScreen(Wardrobe.Open opened) {
        super(Component.translatable("block.nina_mc_mod.wardrobe"));
        this.opened = opened;
        female = Wardrobe.isFemale(opened.skin());
        grid = new WardrobeGrid(Wardrobe.SKINS.size(), Wardrobe.SKINS.indexOf(Wardrobe.outfit(opened.skin())));
    }

    @Override
    protected void init() {
        if (skins.isEmpty()) {
            original = DefaultPlayerSkin.getDefaultSkin();
            if (minecraft.player != null && minecraft.getConnection() != null) {
                var info = minecraft.getConnection().getPlayerInfo(minecraft.player.getUUID());
                if (info != null) {
                    original = info.getSkin();
                }
            }
            updateSkins();
        }
        int columns = Math.min(WardrobeGrid.COLUMNS, skins.size());
        int rows = Math.min(WardrobeGrid.ROWS, grid.totalRows());
        cellsWidth = columns * (CARD_WIDTH + GAP) - GAP;
        cellsHeight = rows * (CARD_HEIGHT + GAP) - GAP;
        int galleryWidth = cellsWidth + GALLERY_INSET * 2;
        int panelWidth = galleryWidth + PREVIEW_WIDTH + PANEL_INSET * 2 + COLUMN_GAP;
        int panelHeight = CONTENT_HEIGHT + HEADING_HEIGHT + PANEL_INSET;
        left = (width - panelWidth) / 2;
        top = (height - panelHeight) / 2;
        cellsX = left + PANEL_INSET + GALLERY_INSET;
        contentY = top + HEADING_HEIGHT;
        cellsY = contentY + (CONTENT_HEIGHT - cellsHeight) / 2;
        previewX = left + PANEL_INSET + galleryWidth + COLUMN_GAP;
        right = left + panelWidth;
        bottom = top + panelHeight;
    }

    @Override
    public void ${screenBackground}(${hudGraphics} graphics, int mouseX, int mouseY, float tickDelta) {
        graphics.fill(0, 0, width, height, 0x500C0906);
    }

    @Override
    public void ${containerRender}(${hudGraphics} graphics, int mouseX, int mouseY, float delta) {
        super.${containerRender}(graphics, mouseX, mouseY, delta);
        Art.SHADOW.draw(graphics, left - 2, top - 2, right + 3, bottom + 5);
        Art.BOARD.draw(graphics, left, top, right, bottom);
        Art.PIN.draw(graphics, left + 3, top + 3, left + 7, top + 7);
        Art.PIN.draw(graphics, right - 7, top + 3, right - 3, top + 7);
        Art.PIN.draw(graphics, left + 3, bottom - 7, left + 7, bottom - 3);
        Art.PIN.draw(graphics, right - 7, bottom - 7, right - 3, bottom - 3);
        var heading = label(getTitle(), "wardrobe_heading");
        graphics.${hudText}(font, heading, left + 12, top + 5, BRASS_TEXT, false);
        genderButton(graphics, false, genderX(), mouseX, mouseY);
        genderButton(graphics, true, genderX() + GENDER_WIDTH + GAP, mouseX, mouseY);

        int previewRight = previewX + PREVIEW_WIDTH;
        int contentBottom = contentY + CONTENT_HEIGHT;
        Art.RECESS.draw(graphics, left + PANEL_INSET, contentY, previewX - COLUMN_GAP, contentBottom);
        Art.STAGE.draw(graphics, previewX, contentY, previewRight, contentBottom);

        for (int index = grid.first(); index < grid.last(); index++) {
            int cell = index - grid.first();
            int x = cellsX + cell % WardrobeGrid.COLUMNS * (CARD_WIDTH + GAP);
            int y = cellsY + cell / WardrobeGrid.COLUMNS * (CARD_HEIGHT + GAP);
            boolean selected = index == grid.selected();
            boolean hovered = contains(mouseX, mouseY, x, y, CARD_WIDTH, CARD_HEIGHT);
            Art card = selected ? Art.SELECTED_CARD : hovered ? Art.HOVERED_CARD : Art.CARD;
            card.draw(graphics, x, y, x + CARD_WIDTH, y + CARD_HEIGHT);
            Art.GROUND_SHADOW.draw(graphics, x + 5, y + CARD_HEIGHT - 8, x + CARD_WIDTH - 5, y + CARD_HEIGHT - 2);
            figure(graphics, skins.get(index), -13f, x + 3, y + 3, x + CARD_WIDTH - 3, y + CARD_HEIGHT - 2);
        }

        if (canScroll()) {
            int trackX = cellsX + cellsWidth + 2;
            graphics.fill(trackX, cellsY, trackX + 2, cellsY + cellsHeight, 0xFF33261C);
            int thumb = Math.max(8, cellsHeight * WardrobeGrid.ROWS / grid.totalRows());
            int travel = cellsHeight - thumb;
            int offset = travel * grid.topRow() / (grid.totalRows() - WardrobeGrid.ROWS);
            graphics.fill(trackX, cellsY + offset, trackX + 2, cellsY + offset + thumb, 0xFF917343);
        }

        int actionY = buttonY();
        int previewCenter = previewX + PREVIEW_WIDTH / 2;
        int selected = grid.selected();
        var outfitName = label(Component.translatable("nina_mc_mod.wardrobe.outfit." + Wardrobe.SKINS.get(selected)), "wardrobe");
        graphics.${hudText}(font, outfitName, previewCenter - font.width(outfitName) / 2, contentY + 6, BRASS_TEXT, false);
        Art.GROUND_SHADOW.draw(graphics, previewCenter - 22, actionY - 13, previewCenter + 22, actionY - 4);
        figure(graphics, skins.get(selected), rotation, previewX + 6, contentY + 16, previewRight - 6, actionY - 5);
        actionButton(graphics, "nina_mc_mod.wardrobe.apply", previewX + BUTTON_INSET, splitButtons() - 2, mouseX, mouseY, true);
        actionButton(graphics, "nina_mc_mod.wardrobe.restore", splitButtons() + 2, previewRight - BUTTON_INSET,
            mouseX, mouseY, canRestore());
    }

    private void actionButton(${hudGraphics} graphics, String key, int x, int right, int mouseX, int mouseY, boolean enabled) {
        int y = buttonY();
        boolean hover = enabled && contains(mouseX, mouseY, x, y, right - x, BUTTON_HEIGHT);
        Art button = !enabled ? Art.DISABLED_BUTTON : hover ? Art.HOVERED_BUTTON : Art.BUTTON;
        button.draw(graphics, x, y, right, y + BUTTON_HEIGHT);
        var text = label(Component.translatable(key), "wardrobe");
        int textX = x + (right - x - font.width(text)) / 2;
        int textY = y + (BUTTON_HEIGHT - font.lineHeight) / 2;
        graphics.${hudText}(font, text, textX, textY, enabled ? BRASS_TEXT : 0xFFB5A083, false);
    }

    private void genderButton(${hudGraphics} graphics, boolean femaleOption, int x, int mouseX, int mouseY) {
        int y = top + 3;
        boolean selected = female == femaleOption;
        boolean hovered = contains(mouseX, mouseY, x, y, GENDER_WIDTH, BUTTON_HEIGHT);
        Art button = selected ? Art.SELECTED_CARD : hovered ? Art.HOVERED_BUTTON : Art.BUTTON;
        button.draw(graphics, x, y, x + GENDER_WIDTH, y + BUTTON_HEIGHT);
        var name = label(Component.translatable(femaleOption ? "nina_mc_mod.wardrobe.female" : "nina_mc_mod.wardrobe.male"), "wardrobe");
        graphics.${hudText}(font, name, x + (GENDER_WIDTH - font.width(name)) / 2,
            y + (BUTTON_HEIGHT - font.lineHeight) / 2, BRASS_TEXT, false);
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
        float scale = Math.min((bottom - y) / 2.37f, (right - x) / 1.02f);
        graphics.${submitPortraitEntity}(state, scale, new Vector3f(0, 1.03f, 0),
            new Quaternionf().rotateZ((float) Math.PI), new Quaternionf(), x, y, right, bottom);
    }

    @Override
    public boolean mouseClicked(${containerPressParameters}) {
        double mouseX = ${mousePositionX};
        double mouseY = ${mousePositionY};
        if (${mouseButtonCode} != InputConstants.MOUSE_BUTTON_LEFT) {
            return false;
        }
        for (int index = 0; index < 2; index++) {
            if (contains(mouseX, mouseY, genderX() + index * (GENDER_WIDTH + GAP), top + 3, GENDER_WIDTH, BUTTON_HEIGHT)) {
                setFemale(index == 1);
                return true;
            }
        }
        if (contains(mouseX, mouseY, cellsX, cellsY, cellsWidth, cellsHeight)) {
            int offsetX = (int) (mouseX - cellsX);
            int offsetY = (int) (mouseY - cellsY);
            int column = offsetX / (CARD_WIDTH + GAP);
            int row = offsetY / (CARD_HEIGHT + GAP);
            int index = grid.first() + row * WardrobeGrid.COLUMNS + column;
            if (index < grid.last() && offsetX % (CARD_WIDTH + GAP) < CARD_WIDTH && offsetY % (CARD_HEIGHT + GAP) < CARD_HEIGHT) {
                grid.select(index);
            }
            return true;
        }
        if (canScroll() && contains(mouseX, mouseY, cellsX + cellsWidth + 1, cellsY, 4, cellsHeight)) {
            scrolling = true;
            scrollbar(mouseY);
            return true;
        }
        int buttonLeft = previewX + BUTTON_INSET;
        int buttonRight = previewX + PREVIEW_WIDTH - BUTTON_INSET;
        int applyRight = splitButtons() - 2;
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
        if (key == InputConstants.KEY_TAB) {
            setFemale(!female);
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
        choose(Wardrobe.variant(Wardrobe.SKINS.get(grid.selected()), female));
    }

    void setFemale(boolean female) {
        if (this.female != female) {
            this.female = female;
            updateSkins();
        }
    }

    private void updateSkins() {
        List<PlayerSkin> options = new ArrayList<>(Wardrobe.SKINS.size());
        for (String id : Wardrobe.SKINS) {
            options.add(WardrobeClientSkin.option(Wardrobe.variant(id, female), original));
        }
        skins = List.copyOf(options);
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
        return contentY + CONTENT_HEIGHT - BUTTON_HEIGHT - 7;
    }

    private int genderX() {
        return right - 11 - 2 * GENDER_WIDTH - GAP;
    }

    private static boolean contains(double x, double y, int left, int top, int width, int height) {
        return x >= left && x < left + width && y >= top && y < top + height;
    }

    private enum Art {
        BOARD(0, 0, 768, 512),
        RECESS(768, 0, 256, 256),
        STAGE(768, 256, 256, 384),
        CARD(0, 512, 128, 200),
        SELECTED_CARD(128, 512, 128, 200),
        HOVERED_CARD(256, 512, 128, 200),
        BUTTON(384, 512, 192, 80),
        HOVERED_BUTTON(384, 592, 192, 80),
        DISABLED_BUTTON(576, 512, 192, 80),
        PIN(576, 592, 48, 48),
        GROUND_SHADOW(624, 592, 128, 48),
        SHADOW(0, 720, 512, 304);

        private final int u;
        private final int v;
        private final int width;
        private final int height;

        Art(int u, int v, int width, int height) {
            this.u = u;
            this.v = v;
            this.width = width;
            this.height = height;
        }

        void draw(${hudGraphics} graphics, int x, int y, int right, int bottom) {
            graphics.blit(RenderPipelines.GUI_TEXTURED, ART, x, y, u, v, right - x, bottom - y,
                width, height, 1024, 1024);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
