package com.ninamc.mixin;

import com.ninamc.HospitalClient;
import com.ninamc.StrollerPlayerPose;
import com.ninamc.WardrobeBabyModel;
import com.ninamc.WardrobeClientSkin;
import ${wardrobePlayerModelPackage}.PlayerModel;
import net.minecraft.client.renderer.entity.state.${wardrobeAvatarState};
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerModel.class)
abstract class NinaWardrobeBabyModelMixin {
    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/${wardrobeAvatarState};)V", at = @At("TAIL"))
    private void ninaBabyProportions(${wardrobeAvatarState} state, CallbackInfo info) {
        if (WardrobeClientSkin.isBaby(state.skin)) {
            WardrobeBabyModel.apply((PlayerModel) (Object) this);
        }
        var model = (PlayerModel) (Object) this;
        StrollerPlayerPose.positionHands(model, state);
        HospitalClient.hideClothes(model, HospitalClient.bandaged(state));
    }
}
