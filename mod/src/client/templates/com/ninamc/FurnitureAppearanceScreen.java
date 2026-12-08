package com.ninamc;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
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
import org.joml.Quaternionf;
import org.joml.Vector3f;

final class FurnitureAppearanceScreen extends Screen {
    private static final String PREFIX = "nina_mc_mod.furniture.";
    private static final int PANEL_WIDTH = 300;
    private static final int PANEL_HEIGHT = 204;
    private static final int SOFA_DIMENSION_ROW_HEIGHT = 25;
    private static final int DINING_DIMENSION_ROW_HEIGHT = 25;
    private static final int WIDTH_HEIGHT_ROW = 34;
    private static final int STYLES_PER_PAGE = 3;
    private static final int COLORS_PER_PAGE = 9;
    private static final int[] DOCTOR_SWATCHES = {${hospitalDoctorSwatches}};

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
    private FurnitureAppearance.Palette color;
    private ItemStack preview;
    private Button applyButton;
    private String firstDimensionText;
    private String secondDimensionText;
    private String swingArcText;
    private int sofaSeats;
    private Button twoSeats;
    private Button threeSeats;
    private EditBox televisionWidth;

    FurnitureAppearanceScreen(FurnitureAppearance.Open open) {
        super(Component.translatable(PREFIX + "title"));
        this.open = open;
        kind = FurnitureAppearance.Kind.values()[open.kind()];
        style = open.style();
        stylePage = style / STYLES_PER_PAGE;
        color = FurnitureAppearance.Palette.byIndex(open.color());
        colorPage = color.ordinal() / COLORS_PER_PAGE;
        firstDimensionText = Integer.toString(open.firstDimension());
        if (kind == FurnitureAppearance.Kind.GARDEN_SWING) {
            var size = GardenSwing.Layout.fromMenu(open.firstDimension(), open.secondDimension());
            if (size == null) size = GardenSwing.DEFAULT_LAYOUT;
            firstDimensionText = Integer.toString(size.width());
            secondDimensionText = Integer.toString(size.height());
            swingArcText = Integer.toString(size.arc());
        } else {
            secondDimensionText = Integer.toString(open.secondDimension());
        }
        sofaSeats = open.firstDimension();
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
                selectStyle(stylePage * STYLES_PER_PAGE + slot);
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
        int footer = y + 176 + dimensionRowHeight();
        if (isDiningTable()) {
            addDimension(x + 141, y + 175, 34, 4, "dining_table.width_input", secondDimensionText,
                value -> secondDimensionText = value);
            addDimension(x + 243, y + 175, 34, 4, "dining_table.length_input", firstDimensionText,
                value -> firstDimensionText = value);
        } else if (kind == FurnitureAppearance.Kind.CHRISTMAS_TREE) {
            addDimension(x + 148, y + 178, 28, 2, "christmas_tree.height", firstDimensionText,
                value -> firstDimensionText = value);
        } else if (isVerticalFurniture()) {
            addDimension(x + 137, y + 178, 26, 1, kind.id + ".width", firstDimensionText,
                value -> firstDimensionText = value);
            addDimension(x + 216, y + 178, 26, 1, kind.id + ".height", secondDimensionText,
                value -> secondDimensionText = value);
        } else if (isTelevision()) {
            televisionWidth = addDimension(x + 137, y + 178, 26, 1, "television.width", firstDimensionText, value -> {
                firstDimensionText = value;
                updatePreview();
            });
            addDimension(x + 216, y + 178, 26, 1, "television.height", secondDimensionText, value -> {
                secondDimensionText = value;
                updatePreview();
            });
            if (ClientPlayNetworking.canSend(TelevisionProgram.NextChannel.TYPE)) {
                addRenderableWidget(Button.builder(Component.translatable(PREFIX + "television.next_channel"), button -> {
                    ClientPlayNetworking.send(new TelevisionProgram.NextChannel(open.pos()));
                    onClose();
                }).bounds(x + 90, footer, 72, 20).build());
            }
        } else if (kind == FurnitureAppearance.Kind.GARDEN_SWING) {
            addDimension(x + 122, y + 178, 22, 1, "garden_swing.width", firstDimensionText,
                value -> firstDimensionText = value);
            addDimension(x + 184, y + 178, 22, 1, "garden_swing.height", secondDimensionText,
                value -> secondDimensionText = value);
            addDimension(x + 260, y + 178, 26, 2, "garden_swing.arc", swingArcText,
                value -> swingArcText = value);
        } else if (isSofa()) {
            twoSeats = sofaSizeButton(x + 90, y + 175, 2);
            threeSeats = sofaSizeButton(x + 192, y + 175, 3);
        }
        if (kind.styles.size() > STYLES_PER_PAGE) {
            previousStyles = addRenderableWidget(Button.builder(Component.literal("‹"), button -> {
                stylePage--;
                updatePreview();
            }).bounds(x + 12, footer + 1, 31, 18).build());
            nextStyles = addRenderableWidget(Button.builder(Component.literal("›"), button -> {
                stylePage++;
                updatePreview();
            }).bounds(x + 47, footer + 1, 31, 18).build());
        }
        if (palettes.length > COLORS_PER_PAGE) {
            previousColors = addRenderableWidget(Button.builder(Component.literal("‹"), button -> {
                colorPage--;
                updatePreview();
            }).bounds(x + 90, footer + 1, 22, 18).build());
            nextColors = addRenderableWidget(Button.builder(Component.literal("›"), button -> {
                colorPage++;
                updatePreview();
            }).bounds(x + 115, footer + 1, 22, 18).build());
        }
        applyButton = addRenderableWidget(Button.builder(Component.translatable(PREFIX + "apply"), button -> apply())
            .bounds(x + 167, footer, 58, 20).build());
        addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, button -> onClose())
            .bounds(x + 230, footer, 58, 20).build());
        updatePreview();
        updateApplyButton();
    }

    private boolean isDiningTable() {
        return kind == FurnitureAppearance.Kind.DINING_TABLE;
    }

    private boolean isVerticalFurniture() {
        return kind == FurnitureAppearance.Kind.CURTAIN || kind == FurnitureAppearance.Kind.FIREPLACE;
    }

    private boolean isTelevision() {
        return kind == FurnitureAppearance.Kind.TELEVISION;
    }

    private void selectStyle(int selected) {
        boolean usePresetWidth = isTelevision() && dimension(firstDimensionText) == Television.presetWidth(style)
            && dimension(secondDimensionText) == 1;
        style = selected;
        if (usePresetWidth) {
            televisionWidth.setValue(Integer.toString(Television.presetWidth(style)));
        }
        updatePreview();
    }

    private int dimensionRowHeight() {
        return switch (kind) {
            case DINING_TABLE -> DINING_DIMENSION_ROW_HEIGHT;
            case MODERN_SOFA -> SOFA_DIMENSION_ROW_HEIGHT;
            case CURTAIN, FIREPLACE, TELEVISION, GARDEN_SWING, CHRISTMAS_TREE -> WIDTH_HEIGHT_ROW;
            default -> 0;
        };
    }

    private boolean isSofa() {
        return kind == FurnitureAppearance.Kind.MODERN_SOFA;
    }

    private Button sofaSizeButton(int x, int y, int seats) {
        return addRenderableWidget(Button.builder(Component.translatable(PREFIX + "modern_sofa.seats_" + seats), button -> {
            sofaSeats = seats;
            updatePreview();
            setFocused(seats == 2 ? threeSeats : twoSeats);
        }).bounds(x, y, 96, 18).build());
    }

    private int panelHeight() {
        return PANEL_HEIGHT + dimensionRowHeight();
    }

    private EditBox addDimension(int x, int y, int fieldWidth, int digits, String label, String value, Consumer<String> save) {
        var field = new EditBox(font, x, y, fieldWidth, 18, Component.translatable(PREFIX + label));
        field.setMaxLength(digits);
        field.setValue(value);
        field.setResponder(text -> {
            save.accept(text);
            updateApplyButton();
        });
        return addRenderableWidget(field);
    }

    private static int dimension(String value) {
        return value.length() == 1 ? Character.digit(value.charAt(0), 10) : -1;
    }

    private int firstDimension() {
        if (kind == FurnitureAppearance.Kind.CHRISTMAS_TREE) {
            return firstDimensionText.matches("[0-9]{1,2}") ? Integer.parseInt(firstDimensionText) : -1;
        }
        return dimension(firstDimensionText);
    }

    private int swingArc() {
        return swingArcText != null && swingArcText.matches("[0-9]{2}") ? Integer.parseInt(swingArcText) : -1;
    }

    private void updateApplyButton() {
        int first = firstDimension();
        int second = dimension(secondDimensionText);
        applyButton.active = switch (kind) {
            case DINING_TABLE -> DiningTable.validDimensions(first, second);
            case CHRISTMAS_TREE -> ChristmasTree.validHeight(first);
            case CURTAIN -> Curtain.validSize(first) && Curtain.validSize(second);
            case FIREPLACE -> Fireplace.validDimensions(first, second);
            case TELEVISION -> Television.validSize(first, second);
            case GARDEN_SWING -> GardenSwing.Layout.valid(first, second, swingArc());
            default -> true;
        };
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
        var appliance = kind.block() instanceof KitchenAppliance kitchen ? kitchen : null;
        if (kind == FurnitureAppearance.Kind.FURNITURE_BED || appliance != null) {
            var name = Component.translatable(PREFIX + kind.id + "." + kind.styles.get(style));
            var size = appliance == null
                ? Component.translatable(PREFIX + kind.id + ".size", FurnitureBedModels.isDouble(style) ? 2 : 1)
                : Component.translatable(PREFIX + "kitchen.size", appliance.width(style));
            graphics.${hudText}(font, name, x + 188 - font.width(name) / 2, y + 43, 0xffd4e0d6, false);
            graphics.${hudText}(font, size, x + 188 - font.width(size) / 2, y + 127, 0xffd4e0d6, false);
        } else if (kind == FurnitureAppearance.Kind.WASHING_MACHINE) {
            var name = Component.translatable(PREFIX + kind.id + "." + kind.styles.get(style));
            var program = WashingMachine.programName(style);
            graphics.${hudText}(font, name, x + 188 - font.width(name) / 2, y + 43, 0xffd4e0d6, false);
            graphics.${hudText}(font, program, x + 188 - font.width(program) / 2, y + 127, 0xffd4e0d6, false);
        } else {
            var name = isSofa() || isTelevision() || kind == FurnitureAppearance.Kind.COMPUTER || kind == FurnitureAppearance.Kind.BABY_STROLLER
                || kind == FurnitureAppearance.Kind.HOSPITAL_DOCTOR || kind == FurnitureAppearance.Kind.GARDEN_SWING
                || kind == FurnitureAppearance.Kind.ROCKING_CHAIR || kind == FurnitureAppearance.Kind.WALL_CLOSET
                || NurseryBed.supports(kind) || HospitalTransport.supports(kind)
                || (kind.block() instanceof ShopFixture fixture && fixture.isCommercial())
                ? Component.translatable(PREFIX + kind.id + "." + kind.styles.get(style))
                : Component.translatable("block.nina_mc_mod." + kind.id);
            graphics.${hudText}(font, name, x + 188 - font.width(name) / 2, y + 43, 0xffd4e0d6, false);
            if (kind == FurnitureAppearance.Kind.BABY_STROLLER) {
                var size = Component.translatable(PREFIX + "baby_stroller.size");
                graphics.${hudText}(font, size, x + 188 - font.width(size) / 2, y + 127, 0xffa5b3a8, false);
            }
        }
        if (isDiningTable()) {
            graphics.${hudText}(font, Component.translatable(PREFIX + "dining_table.width", DiningTable.MAX_WIDTH),
                x + 90, y + 180, 0xffd4e0d6, false);
            graphics.${hudText}(font, Component.translatable(PREFIX + "dining_table.length", DiningTable.MAX_LENGTH),
                x + 178, y + 180, 0xffd4e0d6, false);
            drawItem(graphics, preview, x + 159, y + 93, 4.35f);
            drawFootprint(graphics, x + 238, y + 94);
        } else if (kind == FurnitureAppearance.Kind.WASHING_MACHINE) {
            drawItem(graphics, preview, x + 188, y + 88, 4.0f);
        } else if (kind == FurnitureAppearance.Kind.HOSPITAL_DOCTOR) {
            drawDoctor(graphics, style, color, x + 115, y + 53, x + 261, y + 137);
        } else {
            drawItem(graphics, preview, x + 188, y + 91, 4.8f);
        }
        if (kind == FurnitureAppearance.Kind.GARDEN_SWING) {
            graphics.${hudText}(font, Component.translatable(PREFIX + "garden_swing.width"), x + 90, y + 183, 0xffd4e0d6, false);
            graphics.${hudText}(font, Component.translatable(PREFIX + "garden_swing.height"), x + 152, y + 183, 0xffd4e0d6, false);
            graphics.${hudText}(font, Component.translatable(PREFIX + "garden_swing.arc"), x + 214, y + 183, 0xffd4e0d6, false);
            graphics.${hudText}(font, Component.translatable(PREFIX + "garden_swing.limits"), x + 90, y + 197, 0xff9aaa9e, false);
        } else if (kind == FurnitureAppearance.Kind.CHRISTMAS_TREE) {
            graphics.${hudText}(font, Component.translatable(PREFIX + "christmas_tree.height"), x + 90, y + 183, 0xffd4e0d6, false);
            graphics.${hudText}(font, Component.literal(ChristmasTree.MIN_HEIGHT + "–" + ChristmasTree.MAX_HEIGHT),
                x + 185, y + 183, 0xff9aaa9e, false);
        } else if (isVerticalFurniture() || isTelevision()) {
            graphics.${hudText}(font, Component.translatable(PREFIX + kind.id + ".width"), x + 90, y + 183, 0xffd4e0d6, false);
            graphics.${hudText}(font, Component.translatable(PREFIX + kind.id + ".height"), x + 168, y + 183, 0xffd4e0d6, false);
            var limits = switch (kind) {
                case FIREPLACE -> "1–" + Fireplace.MAX_WIDTH + " / 1–" + Fireplace.MAX_HEIGHT;
                case TELEVISION -> "1–" + Television.MAX_WIDTH + " × 1–" + Television.MAX_HEIGHT;
                default -> "1–" + Curtain.MAX_SIZE;
            };
            graphics.${hudText}(font, Component.literal(limits), x + 248, y + 183, 0xff9aaa9e, false);
        }
    }

    private void drawFootprint(${hudGraphics} graphics, int x, int y) {
        int length = dimension(firstDimensionText);
        int width = dimension(secondDimensionText);
        if (!DiningTable.validDimensions(length, width)) {
            return;
        }
        int tile = 7;
        int left = x - length * tile / 2;
        int top = y - width * tile / 2;
        for (int column = 0; column < length; column++) {
            for (int row = 0; row < width; row++) {
                int tileX = left + column * tile;
                int tileY = top + row * tile;
                graphics.fill(tileX, tileY, tileX + tile - 1, tileY + tile - 1, 0xff000000 | color.rgb);
            }
        }
    }

    private void updatePreview() {
        for (int index = 0; index < styles.size(); index++) {
            var tile = styles.get(index);
            int choice = stylePage * STYLES_PER_PAGE + index;
            tile.visible = choice < kind.styles.size();
            if (tile.visible) {
                tile.selected = choice == style;
                if (kind == FurnitureAppearance.Kind.HOSPITAL_DOCTOR) {
                    tile.doctorStyle = choice;
                } else {
                    tile.model = previewStack(choice, color);
                }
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
                tile.swatch = option.rgb;
                if (option == FurnitureAppearance.Palette.ORIGINAL) {
                    if (kind == FurnitureAppearance.Kind.TRASH_CAN) {
                        tile.swatch = FurnitureAppearance.Palette.CREAM.rgb;
                    } else if (kind == FurnitureAppearance.Kind.BABY_STROLLER) {
                        tile.swatch = FurnitureAppearance.Palette.SAGE.rgb;
                    } else if (kind == FurnitureAppearance.Kind.GARDEN_SWING) {
                        tile.swatch = switch (style) {
                            case 1 -> FurnitureAppearance.Palette.CHARCOAL.rgb;
                            case 2 -> FurnitureAppearance.Palette.SAGE.rgb;
                            default -> FurnitureAppearance.Palette.SAND.rgb;
                        };
                    } else if (kind == FurnitureAppearance.Kind.HOSPITAL_DOCTOR) {
                        tile.swatch = DOCTOR_SWATCHES[style];
                    }
                }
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
        if (isSofa()) {
            twoSeats.active = sofaSeats != 2;
            threeSeats.active = sofaSeats != 3;
        }
        if (kind != FurnitureAppearance.Kind.HOSPITAL_DOCTOR) {
            preview = previewStack(style, color);
        }
    }

    private ItemStack previewStack(int style, FurnitureAppearance.Palette color) {
        if (kind == FurnitureAppearance.Kind.BABY_STROLLER) {
            return BabyStroller.appearanceStack(style, color);
        }
        if (kind == FurnitureAppearance.Kind.GARDEN_SWING) {
            return GardenSwing.appearanceStack(style, color);
        }
        if (kind == FurnitureAppearance.Kind.OFFICE_CHAIR) {
            return OfficeChair.appearanceStack(style, color);
        }
        if (kind == FurnitureAppearance.Kind.PLAYGROUND_SLIDE) {
            return PlaygroundSlide.appearanceStack(style, color);
        }
        if (kind == FurnitureAppearance.Kind.ROCKING_CHAIR) {
            return RockingChair.appearanceStack(style, color);
        }
        if (NurseryBed.supports(kind)) {
            return NurseryBed.appearanceStack(kind, style, color);
        }
        if (HospitalTransport.supports(kind)) {
            return HospitalTransport.appearanceStack(kind, style, color);
        }
        var stack = new ItemStack(kind.block());
        var properties = BlockItemStateProperties.EMPTY.with(kind.style, style).with(FurnitureAppearance.COLOR, color);
        if (isSofa()) {
            properties = properties.with(ModernSofa.SEATS, sofaSeats);
        } else if (isTelevision() && style == this.style) {
            properties = properties.with(Television.PART,
                Television.itemPart(style, dimension(firstDimensionText), dimension(secondDimensionText)));
        } else if (kind == FurnitureAppearance.Kind.FLOWER_VASE) {
            properties = properties.with(FlowerVase.FLOWER, open.firstDimension());
        }
        stack.set(DataComponents.BLOCK_STATE, properties);
        return stack;
    }

    private void apply() {
        if (ClientPlayNetworking.canSend(FurnitureAppearance.Apply.TYPE)) {
            int first = isSofa() ? sofaSeats : firstDimension();
            int second = dimension(secondDimensionText);
            if (kind == FurnitureAppearance.Kind.GARDEN_SWING) {
                int arc = swingArc();
                if (!GardenSwing.Layout.valid(first, second, arc)) return;
                second = new GardenSwing.Layout(first, second, arc).heightAndArc();
            }
            ClientPlayNetworking.send(new FurnitureAppearance.Apply(open.pos(), style, color.ordinal(),
                first, second));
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

    private static void drawDoctor(${hudGraphics} graphics, int style, FurnitureAppearance.Palette color,
                                   int x, int y, int right, int bottom) {
        var state = HospitalDoctorRenderer.preview(style, color);
        ${portraitStateLighting}
        float scale = (bottom - y) / 2.2f;
        graphics.${submitPortraitEntity}(state, scale, new Vector3f(0f, 0.99f, 0f),
            new Quaternionf().rotateZ((float) Math.PI), new Quaternionf(), x, y, right, bottom);
    }

    private final class Tile extends Button {
        private ItemStack model = ItemStack.EMPTY;
        private int doctorStyle = -1;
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
            int fill = doctorStyle < 0 && model.isEmpty() ? 0xff000000 | swatch : 0xff17201d;
            graphics.fill(x + inset, y + inset, x + width - inset, y + height - inset, fill);
            if (doctorStyle >= 0) {
                drawDoctor(graphics, doctorStyle, color, x + 2, y + 2, x + width - 2, y + height - 2);
            } else if (!model.isEmpty()) {
                drawItem(graphics, model, x + width / 2, y + height / 2, 2.5f);
            }
        }
    }
}
