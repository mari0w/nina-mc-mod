package com.ninamc;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.Arrays;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.BlockEntityRendererRegistry;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

final class ShopDisplayClient implements BlockEntityRenderer<ShopDisplayContents, ShopDisplayClient.State> {
    private static final float ITEM_SIZE = 0.22F;
    private static final float TEXT_SCALE = 0.008F;
    private static final int MAX_LABEL_WIDTH = 22;
    private final ItemModelResolver models;
    private final Font font;

    private ShopDisplayClient(BlockEntityRendererProvider.Context context) {
        models = context.itemModelResolver();
        font = context.font();
    }

    static void register() {
        BlockEntityRendererRegistry.register(ShopDisplay.contentsType(), ShopDisplayClient::new);
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(ShopDisplayContents contents, State state, float partialTick, Vec3 cameraPos,
                                   ModelFeatureRenderer.CrumblingOverlay breakProgress) {
        BlockEntityRenderState.extractBase(contents, state, breakProgress);
        var blockState = contents.getBlockState();
        state.facing = blockState.getValue(BlockStateProperties.HORIZONTAL_FACING);
        state.tiers = ((ShopDisplay) blockState.getBlock()).tiers(blockState);
        int size = state.tiers.size() * ShopDisplay.COLUMNS;
        for (int slot = 0; slot < size; slot++) {
            var item = state.items[slot];
            item.clear();
            models.updateForTopItem(item, contents.item(slot), ItemDisplayContext.FIXED,
                contents.getLevel(), null, 31 * contents.getBlockPos().hashCode() + slot);
            state.labels[slot] = font.plainSubstrByWidth(contents.label(slot), MAX_LABEL_WIDTH);
        }
    }

    @Override
    public void submit(State state, PoseStack poses, SubmitNodeCollector collector, CameraRenderState camera) {
        poses.pushPose();
        poses.translate(0.5, 0, 0.5);
        poses.rotateDegrees(Axis.YP, 180 - state.facing.toYRot());
        poses.translate(-0.5, 0, -0.5);
        for (int row = 0; row < state.tiers.size(); row++) {
            var tier = state.tiers.get(row);
            for (int column = 0; column < ShopDisplay.COLUMNS; column++) {
                int slot = row * ShopDisplay.COLUMNS + column;
                double x = ShopDisplay.slotCenter(column) / 16;
                if (!state.items[slot].isEmpty()) {
                    submitItem(state, state.items[slot], tier, x, poses, collector);
                }
                if (!state.labels[slot].isEmpty()) {
                    submitLabel(state, state.labels[slot], tier, x, poses, collector);
                }
            }
        }
        poses.popPose();
    }

    private static void submitItem(State state, ItemStackRenderState item, ShopDisplay.Tier tier, double x,
                                   PoseStack poses, SubmitNodeCollector collector) {
        var bounds = item.getModelBoundingBox();
        var size = Math.max(bounds.getXsize(), Math.max(bounds.getYsize(), bounds.getZsize()));
        if (!Double.isFinite(size) || size < 0.0001) {
            return;
        }
        float scale = (float) (ITEM_SIZE / size);
        poses.pushPose();
        poses.translate(x, tier.surface() / 16 + 0.002, tier.itemDepth() / 16);
        poses.rotateDegrees(Axis.YP, 180);
        poses.scale(scale, scale, scale);
        poses.translate(-bounds.getCenter().x, -bounds.minY, -bounds.getCenter().z);
        item.submit(poses, collector, state.lightCoords, OverlayTexture.NO_OVERLAY, 0);
        poses.popPose();
    }

    private void submitLabel(State state, String text, ShopDisplay.Tier tier, double x, PoseStack poses,
                             SubmitNodeCollector collector) {
        poses.pushPose();
        poses.translate(x, tier.labelCenter() / 16, tier.labelDepth() / 16);
        poses.scale(-TEXT_SCALE, -TEXT_SCALE, TEXT_SCALE);
        collector.submitText(poses, -font.width(text) / 2.0F, -4, Component.literal(text).getVisualOrderText(),
            false, Font.DisplayMode.NORMAL, state.lightCoords, 0xFF392B20, 0, 0);
        poses.popPose();
    }

    static final class State extends BlockEntityRenderState {
        private final ItemStackRenderState[] items = new ItemStackRenderState[ShopDisplay.MAX_SLOTS];
        private final String[] labels = new String[ShopDisplay.MAX_SLOTS];
        private Direction facing = Direction.NORTH;
        private List<ShopDisplay.Tier> tiers = List.of();

        private State() {
            Arrays.setAll(items, slot -> new ItemStackRenderState());
        }
    }
}
