package com.ninamc;

import com.mojang.blaze3d.platform.InputConstants;
import com.ninamc.WardrobeLook.Baby;
import com.ninamc.WardrobeLook.Field;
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
    private static final int GAP = 4;
    private static final int EDITOR_WIDTH = 148;
    private static final int PREVIEW_WIDTH = 94;
    private static final int INSET = 6;
    private static final int HEADING_HEIGHT = 21;
    private static final int CONTENT_HEIGHT = 149;
    private static final int BUTTON_HEIGHT = 13;
    private static final int ROW_HEIGHT = 19;
    private static final int OPTION_OFFSET = 68;
    private static final int CARD_WIDTH = 29;
    private static final int CARD_HEIGHT = 44;
    private static final int SWATCH_WIDTH = 15;
    private static final int TAB_WIDTH = 37;
    private static final int BABY_COLUMNS = 2;
    private static final int BABY_CARD_WIDTH = 63;
    private static final int BABY_CARD_HEIGHT = 43;
    private static final int BABY_CARD_GAP = 3;
    private static final int BABY_CARD_LABEL_HEIGHT = 13;
    private static final int BRASS_TEXT = 0xFFF0D4A5;
    private static final int MUTED_TEXT = 0xFFBFA385;
    private static final ${identifier} ART = Platform.id("textures/gui/wardrobe.png");
    private static final List<Field> ADULT_FIELDS = Field.ALL.subList(Field.FACE.ordinal(), Field.ALL.size());
    private static final List<Field> APPEARANCE_FIELDS = ADULT_FIELDS.subList(0, ADULT_FIELDS.size() - 1);

    private final Wardrobe.Open opened;
    private final WardrobeLook[] adults = {WardrobeLook.DEFAULT, WardrobeLook.DEFAULT.with(Field.BODY, 1).with(Field.HAIR, 2)};
    private Field focused = Field.OUTFIT;
    private Tab tab = Tab.MALE;
    private Tab lastAdult = Tab.MALE;
    private Baby baby = Baby.CURL;
    private PlayerSkin original;
    private List<PlayerSkin> outfitCards = List.of();
    private List<PlayerSkin> babyCards = List.of();
    private int left;
    private int top;
    private int right;
    private int bottom;
    private float rotation = -13f;
    private boolean rotating;

    WardrobeScreen(Wardrobe.Open opened) {
        super(Component.translatable("block.nina_mc_mod.wardrobe"));
        this.opened = opened;
        WardrobeLook worn = WardrobeLook.decode(opened.skin());
        if (worn != null) {
            adults[worn.body()] = worn;
            setTab(worn.body() == 0 ? Tab.MALE : Tab.FEMALE);
        }
        Baby wornBaby = Baby.find(opened.skin());
        if (wornBaby != null) {
            baby = wornBaby;
            setTab(Tab.BABY);
        }
    }

    @Override
    protected void init() {
        original = DefaultPlayerSkin.getDefaultSkin();
        if (minecraft.player != null && minecraft.getConnection() != null) {
            var info = minecraft.getConnection().getPlayerInfo(minecraft.player.getUUID());
            if (info != null) {
                original = info.getSkin();
            }
        }
        outfitCards = WardrobeLook.OUTFITS.stream().map(outfit -> WardrobeClientSkin.option(outfit, original)).toList();
        babyCards = Baby.ALL.stream().map(preset -> WardrobeClientSkin.option(preset.id(), original)).toList();
        int panelWidth = EDITOR_WIDTH + PREVIEW_WIDTH + 3 * INSET;
        int panelHeight = CONTENT_HEIGHT + HEADING_HEIGHT + INSET;
        left = (width - panelWidth) / 2;
        top = (height - panelHeight) / 2;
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
        graphics.${hudText}(font, heading, left + 12, top + 6, BRASS_TEXT, false);
        for (Tab option : Tab.ALL) {
            button(graphics, option.label, tabsX() + option.ordinal() * (TAB_WIDTH + GAP), top + 4, TAB_WIDTH,
                mouseX, mouseY, tab == option, true);
        }

        boolean babyTab = tab == Tab.BABY;
        if (babyTab) {
            babyGallery(graphics, mouseX, mouseY);
        } else {
            editor(graphics, mouseX, mouseY);
        }
        int stageX = stageX();
        int stageRight = right - INSET;
        int center = (stageX + stageRight) / 2;
        Art.STAGE.draw(graphics, stageX, contentY(), stageRight, bottom - INSET);
        String title = babyTab ? baby.label() : Field.OUTFIT.optionLabel(look().outfit());
        centerText(graphics, title, center, contentY() + 8, BRASS_TEXT);
        Art.GROUND_SHADOW.draw(graphics, center - 24, buttonY() - 12, center + 24, buttonY() - 4);
        PlayerSkin preview = babyTab ? babyCards.get(baby.ordinal()) : WardrobeClientSkin.option(look().id(), original);
        figure(graphics, preview, rotation, babyTab, stageX + 4, contentY() + 20,
            stageRight - 4, buttonY() - 2);
        button(graphics, babyTab ? "nina_mc_mod.wardrobe.use_look" : "nina_mc_mod.wardrobe.apply",
            center - 38, buttonY(), 36, mouseX, mouseY, false, true);
        button(graphics, "nina_mc_mod.wardrobe.restore", center + 2, buttonY(), 36, mouseX, mouseY, false, canRestore());
    }

    private void babyGallery(${hudGraphics} graphics, int mouseX, int mouseY) {
        int editorX = left + INSET;
        Art.RECESS.draw(graphics, editorX, contentY(), editorX + EDITOR_WIDTH, bottom - INSET);
        for (Baby preset : Baby.ALL) {
            int x = babyCardX(preset);
            int y = babyCardY(preset);
            boolean hovered = contains(mouseX, mouseY, x, y, BABY_CARD_WIDTH, BABY_CARD_HEIGHT);
            Art art = baby == preset ? Art.SELECTED_CARD : hovered ? Art.HOVERED_CARD : Art.CARD;
            art.draw(graphics, x, y, x + BABY_CARD_WIDTH, y + BABY_CARD_HEIGHT);
            figure(graphics, babyCards.get(preset.ordinal()), -13f, true, x + 4, y + 3,
                x + BABY_CARD_WIDTH - 4, y + BABY_CARD_HEIGHT - BABY_CARD_LABEL_HEIGHT);
            centerText(graphics, preset.label(), x + BABY_CARD_WIDTH / 2, y + BABY_CARD_HEIGHT - BABY_CARD_LABEL_HEIGHT,
                baby == preset ? BRASS_TEXT : MUTED_TEXT);
        }
    }

    private void editor(${hudGraphics} graphics, int mouseX, int mouseY) {
        int editorX = left + INSET;
        Art.RECESS.draw(graphics, editorX, contentY(), editorX + EDITOR_WIDTH, bottom - INSET);
        WardrobeLook look = look();
        for (Field field : APPEARANCE_FIELDS) {
            int y = rowY(field);
            if (focused == field) {
                Art.HOVERED_BUTTON.draw(graphics, editorX + 5, y - 1, editorX + EDITOR_WIDTH - 5, y + BUTTON_HEIGHT + 1);
            }
            graphics.${hudText}(font, Component.translatable(field.label()), editorX + 10, y + 2,
                focused == field ? BRASS_TEXT : MUTED_TEXT, false);
            int index = look.get(field);
            if (field == Field.HAIR_COLOR || field == Field.SKIN_TONE) {
                centerText(graphics, field.optionLabel(index), editorX + 47, y + 2, MUTED_TEXT);
                for (int option = 0; option < field.size(); option++) {
                    int x = optionsX() + option * (SWATCH_WIDTH + 3);
                    boolean hovered = contains(mouseX, mouseY, x, y, SWATCH_WIDTH, BUTTON_HEIGHT);
                    int outline = option == index ? 0xFFF0D4A5 : hovered ? 0xFFB9976B : 0xFF584634;
                    graphics.fill(x, y, x + SWATCH_WIDTH, y + BUTTON_HEIGHT, outline);
                    graphics.fill(x + 2, y + 2, x + SWATCH_WIDTH - 2, y + BUTTON_HEIGHT - 2, WardrobeSkinTextures.swatch(field, option));
                }
            } else {
                button(graphics, "nina_mc_mod.wardrobe.previous", optionsX(), y, 13, mouseX, mouseY, false, true);
                centerText(graphics, field.optionLabel(index), optionsX() + 34, y + 2, BRASS_TEXT);
                button(graphics, "nina_mc_mod.wardrobe.next", optionsX() + 55, y, 13, mouseX, mouseY, false, true);
            }
        }

        int cardsY = cardsY();
        graphics.${hudText}(font, Component.translatable(Field.OUTFIT.label()), editorX + 10, cardsY - 11,
            focused == Field.OUTFIT ? BRASS_TEXT : MUTED_TEXT, false);
        for (int i = 0; i < outfitCards.size(); i++) {
            int x = cardsX() + i * (CARD_WIDTH + GAP);
            boolean hovered = contains(mouseX, mouseY, x, cardsY, CARD_WIDTH, CARD_HEIGHT);
            Art card = look.outfit() == i ? Art.SELECTED_CARD : hovered ? Art.HOVERED_CARD : Art.CARD;
            card.draw(graphics, x, cardsY, x + CARD_WIDTH, cardsY + CARD_HEIGHT);
            figure(graphics, outfitCards.get(i), -13f, false, x + 2, cardsY + 3, x + CARD_WIDTH - 2,
                cardsY + CARD_HEIGHT - 2);
        }
    }

    private void button(${hudGraphics} graphics, String key, int x, int y, int width, int mouseX, int mouseY,
                        boolean selected, boolean enabled) {
        boolean hovered = enabled && contains(mouseX, mouseY, x, y, width, BUTTON_HEIGHT);
        Art art = !enabled ? Art.DISABLED_BUTTON : selected ? Art.SELECTED_CARD : hovered ? Art.HOVERED_BUTTON : Art.BUTTON;
        art.draw(graphics, x, y, x + width, y + BUTTON_HEIGHT);
        centerText(graphics, key, x + width / 2, y + 2, enabled ? BRASS_TEXT : MUTED_TEXT);
    }

    private void centerText(${hudGraphics} graphics, String key, int center, int y, int color) {
        var text = label(Component.translatable(key), "wardrobe");
        graphics.${hudText}(font, text, center - font.width(text) / 2, y, color, false);
    }

    private static Component label(Component text, String fontName) {
        return text.copy().withStyle(style -> style.withFont(${wardrobeFont}));
    }

    private static void figure(${hudGraphics} graphics, PlayerSkin skin, float yaw, boolean baby, int x, int y, int right,
                               int bottom) {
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
        float scale = Math.min((bottom - y) / (baby ? 1.34f : 2.37f), (right - x) / 1.02f);
        graphics.${submitPortraitEntity}(state, scale, new Vector3f(0, baby ? .52f : 1.03f, 0),
            new Quaternionf().rotateZ((float) Math.PI), new Quaternionf(), x, y, right, bottom);
    }

    @Override
    public boolean mouseClicked(${containerPressParameters}) {
        if (${mouseButtonCode} != InputConstants.MOUSE_BUTTON_LEFT) {
            return false;
        }
        double mouseX = ${mousePositionX};
        double mouseY = ${mousePositionY};
        for (Tab option : Tab.ALL) {
            if (contains(mouseX, mouseY, tabsX() + option.ordinal() * (TAB_WIDTH + GAP), top + 4, TAB_WIDTH, BUTTON_HEIGHT)) {
                setTab(option);
                return true;
            }
        }
        if (tab == Tab.BABY ? chooseBaby(mouseX, mouseY) : chooseEditorOption(mouseX, mouseY)) {
            return true;
        }
        int center = (stageX() + right - INSET) / 2;
        if (contains(mouseX, mouseY, center - 38, buttonY(), 36, BUTTON_HEIGHT)) {
            applySkin();
            return true;
        }
        if (contains(mouseX, mouseY, center + 2, buttonY(), 36, BUTTON_HEIGHT)) {
            return restoreSkin();
        }
        rotating = contains(mouseX, mouseY, stageX(), contentY(), right - INSET - stageX(), buttonY() - contentY() - 2);
        return rotating;
    }

    private boolean chooseBaby(double x, double y) {
        for (Baby preset : Baby.ALL) {
            if (contains(x, y, babyCardX(preset), babyCardY(preset), BABY_CARD_WIDTH, BABY_CARD_HEIGHT)) {
                baby = preset;
                return true;
            }
        }
        return false;
    }

    private boolean chooseEditorOption(double x, double y) {
        for (Field field : APPEARANCE_FIELDS) {
            if (!contains(x, y, optionsX(), rowY(field), 72, BUTTON_HEIGHT)) {
                continue;
            }
            focused = field;
            int offset = (int) (x - optionsX());
            if (field == Field.HAIR_COLOR || field == Field.SKIN_TONE) {
                if (offset % (SWATCH_WIDTH + 3) < SWATCH_WIDTH) {
                    select(field, offset / (SWATCH_WIDTH + 3));
                }
            } else if (offset < 13 || offset >= 55 && offset < 68) {
                cycle(field, offset < 13 ? -1 : 1);
            }
            return true;
        }
        for (int index = 0; index < outfitCards.size(); index++) {
            int cardX = cardsX() + index * (CARD_WIDTH + GAP);
            if (contains(x, y, cardX, cardsY(), CARD_WIDTH, CARD_HEIGHT)) {
                focused = Field.OUTFIT;
                select(focused, index);
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseDragged(${containerDragParameters}) {
        if (rotating) {
            rotate((float) dx * 3.4f);
        }
        return rotating;
    }

    @Override
    public boolean mouseReleased(${containerReleaseParameters}) {
        boolean handled = rotating;
        rotating = false;
        return handled;
    }

    @Override
    public boolean keyPressed(${keyEventParameters}) {
        int key = ${keyEventCode};
        if (keyDirection(key)) {
            return true;
        }
        if (key == InputConstants.KEY_TAB) {
            moveTab(${storageShiftDown} ? -1 : 1);
            return true;
        }
        if (key == InputConstants.KEY_RETURN || key == InputConstants.KEY_SPACE) {
            applySkin();
            return true;
        }
        if (key == InputConstants.KEY_R && restoreSkin()) {
            return true;
        }
        if (key == InputConstants.KEY_Q || key == InputConstants.KEY_E) {
            rotate(key == InputConstants.KEY_Q ? -22.5f : 22.5f);
            return true;
        }
        return super.keyPressed(${keyEventArguments});
    }

    boolean keyDirection(int key) {
        if (tab == Tab.BABY) {
            int step = switch (key) {
                case InputConstants.KEY_LEFT -> -1;
                case InputConstants.KEY_RIGHT -> 1;
                case InputConstants.KEY_UP -> -BABY_COLUMNS;
                case InputConstants.KEY_DOWN -> BABY_COLUMNS;
                default -> 0;
            };
            if (step != 0) {
                int index = baby.ordinal();
                if (Math.abs(step) == BABY_COLUMNS) {
                    int column = index % BABY_COLUMNS;
                    int rows = 1 + (Baby.ALL.size() - 1 - column) / BABY_COLUMNS;
                    int row = Math.floorMod(index / BABY_COLUMNS + step / BABY_COLUMNS, rows);
                    index = row * BABY_COLUMNS + column;
                } else {
                    index = Math.floorMod(index + step, Baby.ALL.size());
                }
                baby = Baby.ALL.get(index);
            }
            return step != 0;
        }
        if (key == InputConstants.KEY_UP || key == InputConstants.KEY_DOWN) {
            int step = key == InputConstants.KEY_UP ? -1 : 1;
            focused = ADULT_FIELDS.get(Math.floorMod(ADULT_FIELDS.indexOf(focused) + step, ADULT_FIELDS.size()));
            return true;
        }
        if (key == InputConstants.KEY_LEFT || key == InputConstants.KEY_RIGHT) {
            cycle(focused, key == InputConstants.KEY_LEFT ? -1 : 1);
            return true;
        }
        return false;
    }

    private void cycle(Field field, int step) {
        select(field, Math.floorMod(look().get(field) + step, field.size()));
    }

    private WardrobeLook look() {
        return adults[tab.ordinal()];
    }

    private void select(Field field, int index) {
        adults[tab.ordinal()] = look().with(field, index);
    }

    private void setTab(Tab next) {
        tab = next;
        if (next != Tab.BABY) {
            lastAdult = next;
        }
    }

    void moveTab(int step) {
        setTab(Tab.ALL.get(Math.floorMod(tab.ordinal() + step, Tab.ALL.size())));
    }

    void toggleBaby() {
        setTab(tab == Tab.BABY ? lastAdult : Tab.BABY);
    }

    void applySkin() {
        choose(tab == Tab.BABY ? baby.id() : look().id());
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

    private void choose(String id) {
        if (ClientPlayNetworking.canSend(Wardrobe.Choose.TYPE)) {
            ClientPlayNetworking.send(new Wardrobe.Choose(opened.position(), id));
            onClose();
        }
    }

    void rotate(float amount) {
        rotation = Mth.wrapDegrees(rotation + amount);
    }

    private int tabsX() {
        return right - 11 - Tab.ALL.size() * (TAB_WIDTH + GAP) + GAP;
    }

    private int contentY() {
        return top + HEADING_HEIGHT;
    }

    private int rowY(Field field) {
        return contentY() + 11 + ADULT_FIELDS.indexOf(field) * ROW_HEIGHT;
    }

    private int optionsX() {
        return left + INSET + OPTION_OFFSET;
    }

    private int cardsX() {
        return left + INSET + 10;
    }

    private int cardsY() {
        return contentY() + 98;
    }

    private int babyCardX(Baby preset) {
        return left + INSET + 8 + preset.ordinal() % BABY_COLUMNS * (BABY_CARD_WIDTH + BABY_CARD_GAP);
    }

    private int babyCardY(Baby preset) {
        return contentY() + 10 + preset.ordinal() / BABY_COLUMNS * (BABY_CARD_HEIGHT + BABY_CARD_GAP);
    }

    private int stageX() {
        return left + 2 * INSET + EDITOR_WIDTH;
    }

    private int buttonY() {
        return bottom - INSET - BUTTON_HEIGHT - 6;
    }

    private static boolean contains(double x, double y, int left, int top, int width, int height) {
        return x >= left && x < left + width && y >= top && y < top + height;
    }

    private enum Tab {
        MALE("male"), FEMALE("female"), BABY("baby");

        static final List<Tab> ALL = List.of(values());
        private final String label;

        Tab(String name) {
            label = "nina_mc_mod.wardrobe." + name;
        }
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
