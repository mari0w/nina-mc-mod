package com.ninamc;

import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.client.rendering.v1.FabricRenderState;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import ${wardrobePlayerModelPackage}.PlayerModel;
import net.minecraft.client.renderer.entity.state.${wardrobeAvatarState};
import net.minecraft.world.entity.Entity;

public final class WardrobeBabyModel {
    static final float TOP_TUFT_HEIGHT = 1.5f;
    private static final float SCALE = 0.53f;
    private static final float HEAD_SCALE = 1.08f;
    // The player renderer offsets the model by 1.501 blocks. The hip pivot is 12 model units down.
    private static final float SEATED_HIP_HEIGHT = 1.501f - 12.0f / 16.0f;
    private static final float FURNITURE_SEAT_OFFSET = -SEATED_HIP_HEIGHT * (1.0f - SCALE);
    private static final float VEHICLE_SEAT_OFFSET = 0.15f;
    private static final RenderStateDataKey<Boolean> FURNITURE_SEAT = RenderStateDataKey.create();

    private WardrobeBabyModel() {
    }

    public static void extractSeat(Entity player, ${wardrobeAvatarState} state) {
        var vehicle = player.getVehicle();
        boolean furniture = vehicle instanceof DiningSeat || vehicle instanceof ToiletSeat || vehicle instanceof GardenSwing
            || vehicle instanceof RockingChair || vehicle instanceof PlaygroundSlide || vehicle instanceof OfficeChair;
        ((FabricRenderState) state).setData(FURNITURE_SEAT, furniture ? Boolean.TRUE : null);
    }

    public static void scale(PoseStack poses, ${wardrobeAvatarState} state) {
        if (state.isPassenger) {
            boolean furniture = Boolean.TRUE.equals(((FabricRenderState) state).getData(FURNITURE_SEAT));
            poses.translate(0, furniture ? FURNITURE_SEAT_OFFSET : VEHICLE_SEAT_OFFSET, 0);
        }
        poses.scale(SCALE, SCALE, SCALE);
    }

    public static void apply(PlayerModel model) {
        model.head.xScale *= HEAD_SCALE;
        model.head.yScale *= HEAD_SCALE;
        model.head.zScale *= HEAD_SCALE;
    }
}
