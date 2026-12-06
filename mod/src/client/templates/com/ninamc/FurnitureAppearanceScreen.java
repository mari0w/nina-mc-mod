package com.ninamc;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.${hudGraphics};
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BlockItemStateProperties;

final class FurnitureAppearanceScreen extends Screen {
    private static final String PREFIX = "nina_mc_mod.furniture.";
    private static final int PANEL_WIDTH = 300;
    private static final int PANEL_HEIGHT = 204;
    private static final int STYLES_PER_PAGE = 3;
    private static final int COLORS_PER_PAGE = 9;

    private final FurnitureAppearance.Open open;
    private final FurnitureAppearance.Kind kind;
    private final List<Tile> styles = new ArrayList<>();
    private final List<Tile> colors = new ArrayList<>();
    private int style;
    private int stylePage;
    private int colorPage;
    private Button previousStyles;
    private Button nextStyles;
    private Button previousColors;
    private Button nextColors;
    private Button applyButton;
    private String curtainWidth;
    private String curtainHeight;
    private FurnitureAppearance.Palette color;
    private ItemStack preview;

    FurnitureAppearanceScreen(FurnitureAppearance.Open open) {
        super(Component.translatable(PREFIX + "title"));
        this.open = open;
        kind = FurnitureAppearance.Kind.values()[open.kind()];
        style = open.style();
        stylePage = style / STYLES_PER_PAGE;
        color = FurnitureAppearance.Palette.byIndex(open.color());
        colorPage = color.ordinal() / COLORS_PER_PAGE;
        curtainWidth = Integer.toString(open.width());
        curtainHeight = Integer.toString(open.height());
    }

    @Override
    protected void init() {
        styles.clear();
        colors.clear();
        int x = (width - PANEL_WIDTH) / 2;
        int y = (height - panelHeight()) / 2;
        for (int index = 0; index < Math.min(STYLES_PER_PAGE, kind.styles.size()); index++) {
            int slot = index;
            styles.add(addRenderableWidget(new Tile(x + 12, y + 34 + index * 47, 66, 43, button -> {
                style = stylePage * STYLES_PER_PAGE + slot;
                updatePreview();
            })));
        }
        var palettes = FurnitureAppearance.Palette.values();
        for (int index = 0; index < Math.min(COLORS_PER_PAGE, palettes.length); index++) {
            int slot = index;
            colors.add(addRenderableWidget(new Tile(x + 90 + index * 22, y + 147, 20, 20, button -> {
                color = palettes[colorPage * COLORS_PER_PAGE + slot];
                updatePreview();
            })));
        }
        if (kind.styles.size() > STYLES_PER_PAGE) {
            previousStyles = addRenderableWidget(Button.builder(Component.literal("‹"), button -> {
                stylePage--;
                updatePreview();
            }).bounds(x + 12, y + 177, 31, 18).build());
            nextStyles = addRenderableWidget(Button.builder(Component.literal("›"), button -> {
                stylePage++;
                updatePreview();
            }).bounds(x + 47, y + 177, 31, 18).build());
        }
        if (palettes.length > COLORS_PER_PAGE) {
            previousColors = addRenderableWidget(Button.builder(Component.literal("‹"), button -> {
                colorPage--;
                updatePreview();
            }).bounds(x + 90, y + 177, 22, 18).build());
            nextColors = addRenderableWidget(Button.builder(Component.literal("›"), button -> {
                colorPage++;
                updatePreview();
            }).bounds(x + 115, y + 177, 22, 18).build());
        }
        int buttonY = y + 176;
        if (kind == FurnitureAppearance.Kind.CURTAIN) {
            addDimension(x + 137, y + 178, "width", curtainWidth, value -> curtainWidth = value);
            addDimension(x + 216, y + 178, "height", curtainHeight, value -> curtainHeight = value);
            buttonY += 32;
        }
        applyButton = addRenderableWidget(Button.builder(Component.translatable(PREFIX + "apply"), button -> apply())
            .bounds(x + 167, buttonY, 58, 20).build());
        addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, button -> onClose())
            .bounds(x + 230, buttonY, 58, 20).build());
        validateDimensions();
        updatePreview();
    }

    private void addDimension(int x, int y, String id, String value, java.util.function.Consumer<String> save) {
        var input = new EditBox(font, x, y, 26, 18, Component.translatable(PREFIX + "curtain." + id));
        input.setMaxLength(1);
        input.setValue(value);
        input.setResponder(text -> {
            save.accept(text);
            validateDimensions();
        });
        addRenderableWidget(input);
    }

    private int panelHeight() {
        return kind == FurnitureAppearance.Kind.CURTAIN ? PANEL_HEIGHT + 34 : PANEL_HEIGHT;
    }

    private void validateDimensions() {
        applyButton.active = kind != FurnitureAppearance.Kind.CURTAIN
            || Curtain.validSize(dimension(curtainWidth)) && Curtain.validSize(dimension(curtainHeight));
    }

    private static int dimension(String text) {
        return text.length() == 1 ? Character.digit(text.charAt(0), 10) : 0;
    }

    @Override
    protected void setInitialFocus() {
        setInitialFocus(styles.get(0));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void ${screenBackground}(${hudGraphics} graphics, int mouseX, int mouseY, float delta) {
        super.${screenBackground}(graphics, mouseX, mouseY, delta);
        int x = (width - PANEL_WIDTH) / 2;
        int y = (height - panelHeight()) / 2;
        graphics.fill(x, y, x + PANEL_WIDTH, y + panelHeight(), 0xff232a28);
        graphics.fill(x, y, x + PANEL_WIDTH, y + 2, 0xff91b4a4);
        graphics.fill(x + 90, y + 34, x + 286, y + 139, 0xff171e1c);
        graphics.${hudText}(font, getTitle(), x + 12, y + 12, 0xfff5efe2, false);
        if (kind == FurnitureAppearance.Kind.FURNITURE_BED) {
            var name = Component.translatable(PREFIX + kind.id + "." + kind.styles.get(style));
            var size = Component.translatable(PREFIX + kind.id + ".size", FurnitureBedModels.isDouble(style) ? 2 : 1);
            graphics.${hudText}(font, name, x + 188 - font.width(name) / 2, y + 43, 0xffd4e0d6, false);
            graphics.${hudText}(font, size, x + 188 - font.width(size) / 2, y + 127, 0xffd4e0d6, false);
        } else {
            var name = Component.translatable("block.nina_mc_mod." + kind.id);
            graphics.${hudText}(font, name, x + 188 - font.width(name) / 2, y + 43, 0xffd4e0d6, false);
        }
        drawItem(graphics, preview, x + 188, y + 91, 4.8f);
        if (kind == FurnitureAppearance.Kind.CURTAIN) {
            graphics.${hudText}(font, Component.translatable(PREFIX + "curtain.width"), x + 90, y + 183, 0xffd4e0d6, false);
            graphics.${hudText}(font, Component.translatable(PREFIX + "curtain.height"), x + 168, y + 183, 0xffd4e0d6, false);
            graphics.${hudText}(font, Component.literal("1–" + Curtain.MAX_SIZE), x + 250, y + 183, 0xff9aaa9e, false);
        }
    }

    private void updatePreview() {
        for (int index = 0; index < styles.size(); index++) {
            var tile = styles.get(index);
            int choice = stylePage * STYLES_PER_PAGE + index;
            tile.visible = choice < kind.styles.size();
            if (tile.visible) {
                tile.selected = choice == style;
                tile.model = previewStack(choice, color);
                tile.setMessage(Component.translatable(PREFIX + kind.id + "." + kind.styles.get(choice)));
            }
        }
        var palettes = FurnitureAppearance.Palette.values();
        for (int index = 0; index < colors.size(); index++) {
            var tile = colors.get(index);
            int choice = colorPage * COLORS_PER_PAGE + index;
            tile.visible = choice < palettes.length;
            if (tile.visible) {
                var option = palettes[choice];
                tile.selected = option == color;
                tile.swatch = option == FurnitureAppearance.Palette.ORIGINAL && kind == FurnitureAppearance.Kind.TRASH_CAN
                    ? FurnitureAppearance.Palette.CREAM.rgb : option.rgb;
                tile.setMessage(Component.translatable(PREFIX + "color." + option.id));
            }
        }
        if (previousStyles != null) {
            previousStyles.active = stylePage > 0;
            nextStyles.active = (stylePage + 1) * STYLES_PER_PAGE < kind.styles.size();
        }
        if (previousColors != null) {
            previousColors.active = colorPage > 0;
            nextColors.active = (colorPage + 1) * COLORS_PER_PAGE < palettes.length;
        }
        preview = previewStack(style, color);
    }

    private ItemStack previewStack(int style, FurnitureAppearance.Palette color) {
        var stack = new ItemStack(kind.block());
        stack.set(DataComponents.BLOCK_STATE,
            BlockItemStateProperties.EMPTY.with(kind.style, style).with(FurnitureAppearance.COLOR, color));
        return stack;
    }

    private void apply() {
        if (ClientPlayNetworking.canSend(FurnitureAppearance.Apply.TYPE)) {
            ClientPlayNetworking.send(new FurnitureAppearance.Apply(open.pos(), style, color.ordinal(),
                dimension(curtainWidth), dimension(curtainHeight)));
            onClose();
        }
    }

    private static void drawItem(${hudGraphics} graphics, ItemStack model, int x, int y, float scale) {
        var pose = graphics.pose();
        pose.pushMatrix();
        pose.translate(x, y);
        pose.scale(scale, scale);
        graphics.${storageItem}(model, -8, -8);
        pose.popMatrix();
    }

    private static final class Tile extends Button {
        private ItemStack model = ItemStack.EMPTY;
        private int swatch;
        private boolean selected;

        Tile(int x, int y, int width, int height, OnPress onPress) {
            super(x, y, width, height, CommonComponents.EMPTY, onPress, DEFAULT_NARRATION);
        }

        @Override
        protected void ${furnitureWidgetRender}(${hudGraphics} graphics, int mouseX, int mouseY, float delta) {
            int x = getX();
            int y = getY();
            int width = getWidth();
            int height = getHeight();
            int border = isHoveredOrFocused() ? 0xfff8efe3 : selected ? 0xffa8dbc1 : 0xff4b5952;
            graphics.fill(x, y, x + width, y + height, border);
            int inset = selected ? 2 : 1;
            int fill = model.isEmpty() ? 0xff000000 | swatch : 0xff17201d;
            graphics.fill(x + inset, y + inset, x + width - inset, y + height - inset, fill);
            if (!model.isEmpty()) {
                drawItem(graphics, model, x + width / 2, y + height / 2, 2.5f);
            }
        }
    }
}
