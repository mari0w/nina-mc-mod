package com.ninamc;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.BlockEntityRendererRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

final class ShopSignClient {
    private ShopSignClient() {
    }

    static void register() {
        BlockEntityRendererRegistry.register(ShopSign.TYPE, Renderer::new);
        ClientPlayNetworking.registerGlobalReceiver(ShopSign.Open.TYPE, (message, context) ->
            ClientPlatform.setScreen(context.client(), new EditScreen(message, "edit_sign")));
        ClientPlayNetworking.registerGlobalReceiver(ShopSign.SchoolOpen.TYPE, (message, context) ->
            ClientPlatform.setScreen(context.client(), new EditScreen(message.editor(), "edit_school_board")));
        ClientPlayNetworking.registerGlobalReceiver(ShopSign.ExhibitOpen.TYPE, (message, context) ->
            ClientPlatform.setScreen(context.client(), new EditScreen(message.editor(), "edit_exhibit")));
    }

    private static Component text(String key) {
        return Component.translatable(ShopSign.UI + key);
    }

    private static final class EditScreen extends Screen {
        private static final int MAX_WIDTH = 236;
        private final ShopSign.Open session;
        private final boolean genericLines;
        private String first;
        private String second;
        private boolean open;
        private int top;

        EditScreen(ShopSign.Open session, String label) {
            super(text(session.hospital() ? "edit_hospital" : session.chalkboard() ? "edit_board" : label));
            this.session = session;
            genericLines = !label.equals("edit_sign");
            first = session.first();
            second = session.second();
            open = session.open();
        }

        @Override
        protected void init() {
            int fieldWidth = Math.min(MAX_WIDTH, width - 20);
            int left = (width - fieldWidth) / 2;
            top = (height - (hasStoreStatus() ? 138 : 112)) / 2;

            Component firstLabel = text(genericLines ? "first_line"
                : session.hospital() ? "department" : session.chalkboard() ? "menu_name" : "store_name");
            var firstLine = new EditBox(font, left, top + 25, fieldWidth, 20, firstLabel);
            firstLine.setMaxLength(ShopSign.MAX_LINE_LENGTH);
            firstLine.setValue(first);
            firstLine.setHint(firstLabel);
            firstLine.setResponder(value -> first = value);
            addRenderableWidget(firstLine);

            Component secondLabel = text(hasStoreStatus() ? "menu_details" : "second_line");
            var secondLine = new EditBox(font, left, top + 51, fieldWidth, 20, secondLabel);
            secondLine.setMaxLength(ShopSign.MAX_LINE_LENGTH);
            secondLine.setValue(second);
            secondLine.setHint(secondLabel);
            secondLine.setResponder(value -> second = value);
            addRenderableWidget(secondLine);

            int footer = top + 81;
            if (hasStoreStatus()) {
                addRenderableWidget(CycleButton.booleanBuilder(text("open"), text("closed"), open)
                    .create(left, footer, fieldWidth, 20, text("status"), (button, value) -> open = value));
                footer += 26;
            }
            int buttonWidth = (fieldWidth - 8) / 2;
            addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> save())
                .bounds(left, footer, buttonWidth, 20).build());
            addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, button -> onClose())
                .bounds(left + buttonWidth + 8, footer, buttonWidth, 20).build());
            setInitialFocus(firstLine);
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }

        @Override
        public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
            super.extractBackground(graphics, mouseX, mouseY, delta);
            graphics.centeredText(font, getTitle(), width / 2, top + 7, 0xffffffff);
        }

        private boolean hasStoreStatus() {
            return session.chalkboard() && !session.hospital();
        }

        private void save() {
            if (ClientPlayNetworking.canSend(ShopSign.Apply.TYPE)) {
                ClientPlayNetworking.send(new ShopSign.Apply(session.token(), first, second, open));
            }
            onClose();
        }
    }

    private static final class RenderState extends BlockEntityRenderState {
        Direction facing;
        Face face;
        String first;
        String second;
        boolean nameless;
        boolean open;
        boolean lit;
        boolean drawSchoolText;
        String hospitalStyle;
        int fasciaPanels;
        boolean districtFascia;
        float fasciaCenter;
    }

    private enum Face {
        WALL, PROJECTING, CHALKBOARD, SCHOOL_BOARD, HANGING, FASCIA, PRICE_CARD, ESTATE, IDENTITY,
        EXHIBIT_LABEL, MUSEUM_GUIDE, FIELD_BOARD, PLANT_LABEL
    }

    private record MuseumText(float depth, float singleY, float titleY, float detailY, float width, float height) {
        static MuseumText forFace(Face face) {
            return switch (face) {
                case EXHIBIT_LABEL -> new MuseumText(12.24f, 3.25f, 4.17f, 2.25f, 10.4f, 1.35f);
                case MUSEUM_GUIDE -> new MuseumText(12.12f, 10.8f, 12.55f, 9.15f, 12.1f, 2.35f);
                case FIELD_BOARD -> new MuseumText(12.1f, 10.5f, 12.6f, 8.2f, 12.4f, 2.7f);
                case PLANT_LABEL -> new MuseumText(12.1f, 5.18f, 6.12f, 4.18f, 7.9f, 1.26f);
                default -> null;
            };
        }
    }

    private static final class Renderer implements BlockEntityRenderer<ShopSign.Text, RenderState> {
        private static final int SIGN_PAINT = 0xffffefcc;
        private static final int CHALK = 0xfff6edce;
        private final Font font;

        Renderer(BlockEntityRendererProvider.Context context) {
            font = context.font();
        }

        @Override
        public RenderState createRenderState() {
            return new RenderState();
        }

        @Override
        public void extractRenderState(ShopSign.Text sign, RenderState target, float partialTick, Vec3 camera,
                                       ModelFeatureRenderer.CrumblingOverlay overlay) {
            BlockEntityRenderer.super.extractRenderState(sign, target, partialTick, camera, overlay);
            var state = sign.getBlockState();
            var content = sign.content();
            boolean filterText = Minecraft.getInstance().isTextFilteringEnabled();
            target.facing = state.getValue(BlockStateProperties.HORIZONTAL_FACING);
            target.face = switch (((ShopFixture) state.getBlock()).fixtureId()) {
                case ShopSign.CHALKBOARD -> Face.CHALKBOARD;
                case ShopSign.SCHOOL_BOARD -> Face.SCHOOL_BOARD;
                case ShopSign.HANGING -> Face.HANGING;
                case ShopSign.PROJECTING, ShopSign.CARTOUCHE -> Face.PROJECTING;
                case ShopSign.FASCIA -> Face.FASCIA;
                case ShopSign.ESTATE_SIGN -> Face.ESTATE;
                case ShopSign.IDENTITY_SIGN -> Face.IDENTITY;
                case ShopSign.PRICE_CARD -> Face.PRICE_CARD;
                case ShopSign.EXHIBIT_LABEL -> Face.EXHIBIT_LABEL;
                case ShopSign.MUSEUM_GUIDE -> Face.MUSEUM_GUIDE;
                case ShopSign.FIELD_BOARD -> Face.FIELD_BOARD;
                case ShopSign.PLANT_LABEL -> Face.PLANT_LABEL;
                default -> Face.WALL;
            };
            target.fasciaPanels = 1;
            target.fasciaCenter = 8;
            target.districtFascia = target.face == Face.IDENTITY
                && state.getValue(ShopFixture.STYLE) == FurnitureAppearance.Kind.STREET_IDENTITY_SIGN.styles.indexOf("district");
            if ((target.face == Face.FASCIA || target.face == Face.ESTATE || target.face == Face.IDENTITY) && sign.getLevel() != null) {
                int limit = target.districtFascia ? 2 : 1;
                int left = fasciaNeighbors(sign, target.facing.getCounterClockWise(), limit);
                int right = fasciaNeighbors(sign, target.facing.getClockWise(), limit);
                target.fasciaPanels += left + right;
                target.fasciaCenter += 8 * (right - left);
            }
            target.drawSchoolText = true;
            if (target.face == Face.SCHOOL_BOARD && sign.getLevel() != null) {
                var level = sign.getLevel();
                var pos = sign.getBlockPos();
                target.drawSchoolText = ShopSign.schoolBoardOwner(level, pos, state).equals(pos);
                if (state.getValue(ShopFixture.STYLE) == 1) {
                    int left = schoolPanel(sign, target.facing.getCounterClockWise());
                    int right = schoolPanel(sign, target.facing.getClockWise());
                    target.fasciaPanels += left + right;
                    target.fasciaCenter += 8 * (right - left);
                }
            }
            target.first = content.first(filterText);
            target.second = content.second(filterText);
            target.nameless = content.rawFirst().isEmpty() && content.rawSecond().isEmpty();
            target.open = content.open();
            target.lit = state.getLightEmission() > 0;
            target.hospitalStyle = ShopSign.hospitalStyle(state);
        }

        private static int schoolPanel(ShopSign.Text sign, Direction side) {
            var level = sign.getLevel();
            var center = sign.getBlockPos();
            var panel = center.relative(side);
            var state = level.getBlockState(panel);
            var facing = sign.getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING);
            return ShopSign.isSchoolBoard(state, facing, 0) && ShopSign.schoolBoardOwner(level, panel, state).equals(center) ? 1 : 0;
        }

        private static int fasciaNeighbors(ShopSign.Text sign, Direction side, int limit) {
            var state = sign.getBlockState();
            String panel = switch (((ShopFixture) state.getBlock()).fixtureId()) {
                case ShopSign.ESTATE_SIGN -> ShopSign.ESTATE_SIGN_PANEL;
                case ShopSign.IDENTITY_SIGN -> ShopSign.IDENTITY_PANEL;
                default -> ShopSign.FASCIA_PANEL;
            };
            for (int distance = 1; distance <= limit; distance++) {
                var neighbor = sign.getLevel().getBlockState(sign.getBlockPos().relative(side, distance));
                if (!neighbor.is(ShopFixture.block(panel))
                    || neighbor.getValue(BlockStateProperties.HORIZONTAL_FACING) != state.getValue(BlockStateProperties.HORIZONTAL_FACING)
                    || !neighbor.getValue(ShopFixture.STYLE).equals(state.getValue(ShopFixture.STYLE))) {
                    return distance - 1;
                }
            }
            return limit;
        }

        @Override
        public void submit(RenderState state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
            if (state.face == Face.SCHOOL_BOARD && (!state.drawSchoolText || state.nameless)) {
                return;
            }
            pose.pushPose();
            pose.translate(0.5f, 0, 0.5f);
            pose.rotateDegrees(Axis.YP, 180f - state.facing.toYRot());
            pose.translate(-0.5f, 0, -0.5f);
            int packedLight = state.lit ? LightCoordsUtil.FULL_BRIGHT : state.lightCoords;
            var museum = MuseumText.forFace(state.face);
            if (museum != null) {
                if (state.first.isEmpty() || state.second.isEmpty()) {
                    draw(pose, collector, Component.literal(state.first.isEmpty() ? state.second : state.first),
                        8, museum.singleY, museum.depth, 180, museum.width, museum.height * 1.5f, SIGN_PAINT, packedLight);
                } else {
                    draw(pose, collector, Component.literal(state.first), 8, museum.titleY, museum.depth,
                        180, museum.width, museum.height, SIGN_PAINT, packedLight);
                    draw(pose, collector, Component.literal(state.second), 8, museum.detailY, museum.depth,
                        180, museum.width, museum.height * .84f, SIGN_PAINT, packedLight);
                }
            } else if (state.face == Face.SCHOOL_BOARD) {
                float width = state.fasciaPanels * 16f - 1.8f;
                if (state.first.isEmpty() || state.second.isEmpty()) {
                    draw(pose, collector, Component.literal(state.first.isEmpty() ? state.second : state.first),
                        state.fasciaCenter, 8.2f, 13.78f, 180, width, 6.4f, CHALK, packedLight);
                } else {
                    draw(pose, collector, Component.literal(state.first), state.fasciaCenter, 10.55f, 13.78f,
                        180, width, 3.7f, CHALK, packedLight);
                    draw(pose, collector, Component.literal(state.second), state.fasciaCenter, 5.85f, 13.78f,
                        180, width, 3.7f, CHALK, packedLight);
                }
            } else if (state.face == Face.CHALKBOARD) {
                boolean triage = state.hospitalStyle.equals("hospital_triage");
                Component heading = state.nameless ? text(triage ? "default_triage" : "default_menu") : Component.literal(state.first);
                draw(pose, collector, heading, 8, 11.05f, 4.55f, 180, 9.6f, 1.96f, CHALK, packedLight);
                draw(pose, collector, Component.literal(state.second), 8, 8.12f, 4.55f, 180, 9.6f, 1.65f, CHALK, packedLight);
                if (!triage) {
                    draw(pose, collector, text(state.open ? "open" : "closed"), 8, 4.78f, 4.55f, 180, 9.8f, 1.7f,
                        state.open ? 0xffafdca3 : 0xfff1ab95, packedLight);
                }
            } else {
                Component first = state.nameless ? text(switch (state.hospitalStyle) {
                    case "hospital_entrance" -> "default_entrance";
                    case "hospital_emergency" -> "default_emergency";
                    case "hospital_room" -> "default_room";
                    case "hospital_queue" -> "default_queue";
                    case "" -> "default_title";
                    default -> "default_department";
                })
                    : Component.literal(state.first);
                Component second = Component.literal(state.second);
                boolean twoLines = !second.getString().isEmpty();
                if (state.face == Face.HANGING) {
                    float y = twoLines ? 10.15f : 8.75f;
                    draw(pose, collector, first, 8, y, 4.78f, 180, 12.8f, 2.3f, SIGN_PAINT, packedLight);
                    draw(pose, collector, state.nameless ? first : reverseArrows(state.first), 8, y, 11.22f, 0,
                        12.8f, 2.3f, SIGN_PAINT, packedLight);
                    if (twoLines) {
                        draw(pose, collector, second, 8, 7.3f, 4.78f, 180, 12.8f, 1.7f, SIGN_PAINT, packedLight);
                        draw(pose, collector, reverseArrows(state.second), 8, 7.3f, 11.22f, 0,
                            12.8f, 1.7f, SIGN_PAINT, packedLight);
                    }
                } else if (state.face == Face.PROJECTING) {
                    float y = twoLines ? 9.55f : 8.45f;
                    draw(pose, collector, first, 7.1f, y, 7.3f, -90, 7.3f, 1.92f, SIGN_PAINT, packedLight);
                    draw(pose, collector, first, 8.9f, y, 7.3f, 90, 7.3f, 1.92f, SIGN_PAINT, packedLight);
                    if (twoLines) {
                        draw(pose, collector, second, 7.1f, 6.8f, 7.3f, -90, 7.2f, 1.55f, SIGN_PAINT, packedLight);
                        draw(pose, collector, second, 8.9f, 6.8f, 7.3f, 90, 7.2f, 1.55f, SIGN_PAINT, packedLight);
                    }
                } else if (state.face == Face.FASCIA) {
                    float width = state.fasciaPanels * 16f - 3;
                    draw(pose, collector, first, state.fasciaCenter, twoLines ? 9.45f : 8.2f, 12.13f,
                        180, width, twoLines ? 2.7f : 4.7f, SIGN_PAINT, packedLight);
                    if (twoLines) {
                        draw(pose, collector, second, state.fasciaCenter, 6.35f, 12.13f,
                            180, width, 1.65f, SIGN_PAINT, packedLight);
                    }
                } else if (state.face == Face.IDENTITY) {
                    float width = state.fasciaPanels * 16f - 3.4f;
                    float titleHeight = state.districtFascia ? 6.4f : 5.2f;
                    draw(pose, collector, first, state.fasciaCenter, twoLines ? 10.5f : 8.0f, 12.15f,
                        180, width, titleHeight, 0xfffae9cc, packedLight);
                    if (twoLines) {
                        draw(pose, collector, second, state.fasciaCenter, 5.15f, 12.15f, 180, width,
                            state.districtFascia ? 2.7f : 2.2f, 0xffdfbe87, packedLight);
                    }
                } else if (state.face == Face.ESTATE) {
                    float width = state.fasciaPanels * 16f - 3;
                    draw(pose, collector, first, state.fasciaCenter, twoLines ? 10.8f : 9.3f, 12.13f,
                        180, width, 4.9f, SIGN_PAINT, packedLight);
                    if (twoLines) {
                        draw(pose, collector, second, state.fasciaCenter, 6.25f, 12.13f, 180, width, 1.8f, SIGN_PAINT, packedLight);
                    }
                } else if (state.face == Face.PRICE_CARD) {
                    draw(pose, collector, first, 8, twoLines ? 3.32f : 2.38f, 12.25f,
                        180, 7.1f, twoLines ? 1.2f : 2.5f, SIGN_PAINT, packedLight);
                    if (twoLines) {
                        draw(pose, collector, second, 8, 1.42f, 12.25f, 180, 7.1f, 1.18f, SIGN_PAINT, packedLight);
                    }
                } else {
                    boolean arrow = state.hospitalStyle.startsWith("hospital_direction_");
                    float center = arrow ? 6.3f : 8f;
                    float maxWidth = arrow ? 10.5f : 12.15f;
                    draw(pose, collector, first, center, twoLines ? 9.6f : 8.4f, 12.13f, 180, maxWidth, 2.65f, SIGN_PAINT, packedLight);
                    if (twoLines) {
                        draw(pose, collector, second, center, 6.72f, 12.13f, 180, maxWidth, 1.75f, SIGN_PAINT, packedLight);
                    }
                }
            }
            pose.popPose();
        }

        private static Component reverseArrows(String line) {
            var mirrored = new StringBuilder(line.length());
            for (int index = 0; index < line.length(); index++) {
                mirrored.append(switch (line.charAt(index)) {
                    case '←' -> '→';
                    case '→' -> '←';
                    default -> line.charAt(index);
                });
            }
            return Component.literal(mirrored.toString());
        }

        private void draw(PoseStack pose, SubmitNodeCollector collector, Component line, float x, float y, float z,
                          float angle, float maxWidth, float maxHeight, int color, int light) {
            var letters = line.getVisualOrderText();
            int width = font.width(letters);
            if (width == 0) {
                return;
            }
            float scale = Math.min(maxWidth / width, maxHeight / font.lineHeight) / 16f;
            pose.pushPose();
            pose.translate(x / 16f, y / 16f, z / 16f);
            pose.rotateDegrees(Axis.YP, angle);
            pose.scale(scale, -scale, scale);
            collector.submitText(pose, -width / 2f, -font.lineHeight / 2f, letters, false,
                Font.DisplayMode.POLYGON_OFFSET, light, color, 0, 0);
            pose.popPose();
        }
    }
}
