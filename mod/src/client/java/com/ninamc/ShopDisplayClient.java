package com.ninamc;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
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
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

final class ShopDisplayClient implements BlockEntityRenderer<ShopDisplayContents, ShopDisplayClient.State> {
    private static final float ITEM_SIZE = 0.22F;
    private static final float TEXT_SCALE = 0.008F;
    private static final int MAX_LABEL_WIDTH = 22;
    private static final float MUSEUM_LABEL_WIDTH = 0.182F;
    private static final int ITEM_DISTANCE = 24;
    private static final int LABEL_DISTANCE = 8;
    private static final int MODEL_REFRESH_TICKS = 20;
    private final ItemModelResolver models;
    private final Font font;
    private final Map<ShopDisplayContents, CachedDisplay> cache = new WeakHashMap<>();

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
    public int getViewDistance() {
        return ITEM_DISTANCE;
    }

    @Override
    public void extractRenderState(ShopDisplayContents contents, State state, float partialTick, Vec3 cameraPos,
                                   ModelFeatureRenderer.CrumblingOverlay breakProgress) {
        BlockEntityRenderState.extractBase(contents, state, breakProgress);
        var blockState = contents.getBlockState();
        var display = (ShopDisplay) blockState.getBlock();
        state.facing = blockState.getValue(BlockStateProperties.HORIZONTAL_FACING);
        state.tiers = display.tiers(blockState);
        boolean museum = display.fixtureId().equals(ShopDisplay.MUSEUM_CASE);
        boolean showLabels = cameraPos.distanceToSqr(Vec3.atCenterOf(contents.getBlockPos())) <= LABEL_DISTANCE * LABEL_DISTANCE;
        var cached = cache.computeIfAbsent(contents, ignored -> new CachedDisplay());
        var level = contents.getLevel();
        long time = level == null ? 0 : level.getGameTime();
        int size = state.tiers.size() * ShopDisplay.COLUMNS;
        for (int slot = 0; slot < size; slot++) {
            var stack = contents.item(slot);
            var previous = cached.items[slot];
            if (stack.isEmpty()) {
                cached.items[slot] = null;
                state.items[slot] = null;
            } else if (previous != null && time >= previous.builtAt
                && time - previous.builtAt < MODEL_REFRESH_TICKS && ItemStack.matches(previous.stack, stack)) {
                state.items[slot] = previous.visual;
            } else {
                var model = new ItemStackRenderState();
                models.updateForTopItem(model, stack, ItemDisplayContext.FIXED, level, null,
                    31 * contents.getBlockPos().hashCode() + slot);
                var visual = visual(model);
                state.items[slot] = visual;
                cached.items[slot] = model.isAnimated() || stack.is(Items.CLOCK) || stack.is(Items.COMPASS)
                    || stack.is(Items.RECOVERY_COMPASS) ? null : new CachedItem(stack.copy(), visual, time);
            }
            state.labels[slot] = showLabels ? label(cached, slot, contents.label(slot), museum) : null;
        }
    }

    private static ItemVisual visual(ItemStackRenderState model) {
        if (model.isEmpty()) {
            return null;
        }
        var bounds = model.getModelBoundingBox();
        var size = Math.max(bounds.getXsize(), Math.max(bounds.getYsize(), bounds.getZsize()));
        if (!Double.isFinite(size) || size < 0.0001) {
            return null;
        }
        return new ItemVisual(model, bounds.getCenter(), bounds.minY, (float) (ITEM_SIZE / size));
    }

    private Label label(CachedDisplay cached, int slot, String text, boolean museum) {
        var previous = cached.labels[slot];
        if (text.isEmpty()) {
            cached.labels[slot] = null;
            return null;
        }
        if (previous == null || !previous.text.equals(text)) {
            var visible = museum ? text : font.plainSubstrByWidth(text, MAX_LABEL_WIDTH);
            int width = font.width(visible);
            float scale = museum ? Math.min(TEXT_SCALE, MUSEUM_LABEL_WIDTH / Math.max(width, 1)) : TEXT_SCALE;
            previous = new Label(text, Component.literal(visible).getVisualOrderText(), -width / 2.0F, scale);
            cached.labels[slot] = previous;
        }
        return previous;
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
                if (state.items[slot] != null) {
                    submitItem(state, state.items[slot], tier, x, poses, collector);
                }
                if (state.labels[slot] != null) {
                    submitLabel(state, state.labels[slot], tier, x, poses, collector);
                }
            }
        }
        poses.popPose();
    }

    private static void submitItem(State state, ItemVisual item, ShopDisplay.Tier tier, double x,
                                   PoseStack poses, SubmitNodeCollector collector) {
        poses.pushPose();
        poses.translate(x, tier.surface() / 16 + 0.002, tier.itemDepth() / 16);
        poses.rotateDegrees(Axis.YP, 180);
        poses.scale(item.scale, item.scale, item.scale);
        poses.translate(-item.center.x, -item.minY, -item.center.z);
        item.model.submit(poses, collector, state.lightCoords, OverlayTexture.NO_OVERLAY, 0);
        poses.popPose();
    }

    private static void submitLabel(State state, Label label, ShopDisplay.Tier tier, double x, PoseStack poses,
                                    SubmitNodeCollector collector) {
        poses.pushPose();
        poses.translate(x, tier.labelCenter() / 16, tier.labelDepth() / 16);
        poses.scale(-label.scale, -label.scale, label.scale);
        collector.submitText(poses, label.x, -4, label.visual,
            false, Font.DisplayMode.NORMAL, state.lightCoords, 0xFF392B20, 0, 0);
        poses.popPose();
    }

    static final class State extends BlockEntityRenderState {
        private final ItemVisual[] items = new ItemVisual[ShopDisplay.MAX_SLOTS];
        private final Label[] labels = new Label[ShopDisplay.MAX_SLOTS];
        private Direction facing = Direction.NORTH;
        private List<ShopDisplay.Tier> tiers = List.of();
    }

    private static final class CachedDisplay {
        private final CachedItem[] items = new CachedItem[ShopDisplay.MAX_SLOTS];
        private final Label[] labels = new Label[ShopDisplay.MAX_SLOTS];
    }

    private record ItemVisual(ItemStackRenderState model, Vec3 center, double minY, float scale) {}
    private record CachedItem(ItemStack stack, ItemVisual visual, long builtAt) {}
    private record Label(String text, FormattedCharSequence visual, float x, float scale) {}
}
