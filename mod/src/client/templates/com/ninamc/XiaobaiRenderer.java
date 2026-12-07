package com.ninamc;

import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.${identifier};

final class XiaobaiRenderer extends MobRenderer<XiaobaiDog, XiaobaiModel.State, XiaobaiModel> {
    private static final ${identifier} AWAKE = Platform.id("textures/entity/xiaobai.png");
    private static final ${identifier} SLEEPING = Platform.id("textures/entity/xiaobai_sleeping.png");

    static void register() {
        EntityRendererRegistry.register(XiaobaiDog.TYPE, XiaobaiRenderer::new);
        EntityRendererRegistry.register(XiaobaiBall.TYPE, XiaobaiBallRenderer::new);
    }

    private XiaobaiRenderer(EntityRendererProvider.Context context) {
        super(context, new XiaobaiModel(XiaobaiModel.layer().bakeRoot()), 0.30F);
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
    }

    @Override
    public ${identifier} getTextureLocation(XiaobaiModel.State state) {
        return state.resting ? SLEEPING : AWAKE;
    }
}
