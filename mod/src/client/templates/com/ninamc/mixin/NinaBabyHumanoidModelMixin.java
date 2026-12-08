package com.ninamc.mixin;

import com.ninamc.WardrobeBabyModel;
import com.ninamc.NurseryPlayerPose;
import com.ninamc.WardrobeClientSkin;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.entity.state.${wardrobeAvatarState};
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HumanoidModel.class)
abstract class NinaBabyHumanoidModelMixin {
    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V", at = @At("TAIL"))
    private void ninaApplyBabyProportions(HumanoidRenderState state, CallbackInfo info) {
        if (state instanceof ${wardrobeAvatarState} avatar) {
            var model = (HumanoidModel<?>) (Object) this;
            if (WardrobeClientSkin.isBaby(avatar.skin)) {
                WardrobeBabyModel.apply(model, avatar);
            }
            NurseryPlayerPose.applyCtArms(model, avatar);
        }
    }
}
