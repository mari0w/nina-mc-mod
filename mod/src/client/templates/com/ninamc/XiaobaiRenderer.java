package com.ninamc;

import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.${identifier};
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

final class XiaobaiRenderer extends MobRenderer<XiaobaiDog, XiaobaiModel.State, XiaobaiModel> {
    private static final ${identifier} AWAKE = Platform.id("textures/entity/xiaobai.png");
    private static final ${identifier} SLEEPING = Platform.id("textures/entity/xiaobai_sleeping.png");
    private final ItemModelResolver items;
    private final ItemStack ball = new ItemStack(XiaobaiBall.item());

    static void register() {
        EntityRendererRegistry.register(XiaobaiDog.TYPE, XiaobaiRenderer::new);
        EntityRendererRegistry.register(XiaobaiBall.TYPE, XiaobaiBallRenderer::new);
    }

    private XiaobaiRenderer(EntityRendererProvider.Context context) {
        super(context, new XiaobaiModel(XiaobaiModel.layer().bakeRoot()), 0.30F);
        items = context.getItemModelResolver();
        addLayer(new MouthLayer(this));
    }

    @Override
    public XiaobaiModel.State createRenderState() {
        return new XiaobaiModel.State();
    }

    @Override
    public void extractRenderState(XiaobaiDog dog, XiaobaiModel.State state, float partialTick) {
        super.extractRenderState(dog, state, partialTick);
        state.resting = dog.isResting();
        state.wagging = dog.isWagging();
        state.sniffing = dog.isSniffing();
        state.eating = dog.isEating();
        if (dog.isCarryingBall()) {
            items.updateForLiving(state.mouthItem, ball, ItemDisplayContext.GROUND, dog);
        } else {
            state.mouthItem.clear();
        }
    }

    @Override
    public ${identifier} getTextureLocation(XiaobaiModel.State state) {
        return state.resting ? SLEEPING : AWAKE;
    }

    private static final class MouthLayer extends RenderLayer<XiaobaiModel.State, XiaobaiModel> {
        MouthLayer(XiaobaiRenderer parent) {
            super(parent);
        }

        @Override
        public void submit(PoseStack poses, SubmitNodeCollector collector, int light,
                           XiaobaiModel.State state, float headYaw, float headPitch) {
            if (state.isInvisible || state.mouthItem.isEmpty()) {
                return;
            }
            poses.pushPose();
            getParentModel().translateToMouth(poses);
            state.mouthItem.submit(poses, collector, light, OverlayTexture.NO_OVERLAY, state.outlineColor);
            poses.popPose();
        }
    }
}
