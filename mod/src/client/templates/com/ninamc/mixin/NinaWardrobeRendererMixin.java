package com.ninamc.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.ninamc.HandHoldingPose;
import com.ninamc.HospitalBandageLayer;
import com.ninamc.HospitalClient;
import com.ninamc.PlayerExpressions;
import com.ninamc.core.FacialExpression;
import com.ninamc.NurseryPlayerPose;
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
        addLayer(new HospitalBandageLayer(this, context));
        addLayer(new WardrobeHeadwearLayer(this));
    }

    @Inject(method = "extractRenderState(L${wardrobeAvatarDescriptor};Lnet/minecraft/client/renderer/entity/state/${wardrobeAvatarState};F)V",
        at = @At("TAIL"))
    private void ninaExtractWardrobePose(${wardrobeAvatarEntity} entity, ${wardrobeAvatarState} state, float partialTick,
                                         CallbackInfo info) {
        StrollerPlayerPose.extract(entity, state, partialTick);
        WardrobeBabyModel.extractSeat(entity, state);
        NurseryPlayerPose.extract(entity, state, partialTick);
        HospitalClient.hideEquipment(entity, state);
        HandHoldingPose.extract(entity, state, partialTick);
        var expression = state.deathTime > 0 || state.hasRedOverlay || HospitalClient.bandaged(state)
            ? FacialExpression.SAD : PlayerExpressions.visible(entity);
        var gaze = state.deathTime > 0 ? FacialExpression.Gaze.CENTER : FacialExpression.Gaze.fromHeadYaw(state.yRot);
        state.skin = WardrobeClientSkin.express(state.skin, expression, gaze);
    }

    @Inject(method = "setupRotations(Lnet/minecraft/client/renderer/entity/state/${wardrobeAvatarState};Lcom/mojang/blaze3d/vertex/PoseStack;FF)V",
        at = @At("HEAD"), cancellable = true)
    private void ninaLieInNurseryBed(${wardrobeAvatarState} state, PoseStack poses, float bodyRotation,
                                    float scale, CallbackInfo info) {
        if (NurseryPlayerPose.rotate(poses, state)) {
            info.cancel();
        }
    }

    @Inject(method = "scale(Lnet/minecraft/client/renderer/entity/state/${wardrobeAvatarState};Lcom/mojang/blaze3d/vertex/PoseStack;)V",
        at = @At("TAIL"))
    private void ninaScaleBaby(${wardrobeAvatarState} state, PoseStack poses, CallbackInfo info) {
        StrollerPlayerPose.offsetSlide(poses, state);
        if (WardrobeClientSkin.isBaby(state.skin)) {
            WardrobeBabyModel.scale(poses, state);
        }
    }
}
