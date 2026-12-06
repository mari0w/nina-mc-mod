package com.ninamc.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.ninamc.StrollerPlayerPose;
import com.ninamc.WardrobeBabyModel;
import com.ninamc.WardrobeClientSkin;
import com.ninamc.WardrobeHeadwearLayer;
import ${wardrobePlayerModelPackage}.PlayerModel;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.player.${wardrobeAvatarRenderer};
import net.minecraft.client.renderer.entity.state.${wardrobeAvatarState};
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(${wardrobeAvatarRenderer}.class)
abstract class NinaWardrobeRendererMixin extends LivingEntityRenderer<LivingEntity, ${wardrobeAvatarState}, PlayerModel> {
    protected NinaWardrobeRendererMixin(EntityRendererProvider.Context context, PlayerModel model, float shadowRadius) {
        super(context, model, shadowRadius);
    }

    @Inject(method = "<init>", at = @At("RETURN"))
    private void ninaAddWardrobeHeadwear(EntityRendererProvider.Context context, boolean slim, CallbackInfo info) {
        addLayer(new WardrobeHeadwearLayer(this));
    }

    @Inject(method = "extractRenderState(L${wardrobeAvatarDescriptor};Lnet/minecraft/client/renderer/entity/state/${wardrobeAvatarState};F)V",
        at = @At("TAIL"))
    private void ninaExtractStrollerPose(${wardrobeAvatarEntity} entity, ${wardrobeAvatarState} state, float partialTick,
                                        CallbackInfo info) {
        StrollerPlayerPose.extract(entity, state, partialTick);
    }

    @Inject(method = "scale(Lnet/minecraft/client/renderer/entity/state/${wardrobeAvatarState};Lcom/mojang/blaze3d/vertex/PoseStack;)V",
        at = @At("TAIL"))
    private void ninaScaleBaby(${wardrobeAvatarState} state, PoseStack poses, CallbackInfo info) {
        if (WardrobeClientSkin.isBaby(state.skin)) {
            if (state.isPassenger) {
                // The renderer's model Y axis points down. Keep the hips at the seat.
                poses.translate(0, WardrobeBabyModel.SEATED_MODEL_Y_OFFSET, 0);
            }
            float scale = WardrobeBabyModel.SCALE;
            poses.scale(scale, scale, scale);
        }
    }
}
