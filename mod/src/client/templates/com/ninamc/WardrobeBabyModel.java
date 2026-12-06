package com.ninamc;

import ${wardrobeSkinPackage}.PlayerSkin;
import ${wardrobePlayerModelPackage}.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;

public final class WardrobeBabyModel {
    static final float TOP_TUFT_HEIGHT = 1.5f;
    private static final float HEAD_HEIGHT_SCALE = 1.55f;
    private static final float TORSO_HEIGHT_SCALE = .51f;
    private static final float LEG_HEIGHT_SCALE = .45f;
    private static final float TORSO_OFFSET = 24f - 12f * (TORSO_HEIGHT_SCALE + LEG_HEIGHT_SCALE);
    private static final float LEG_OFFSET = 12f * (1f - LEG_HEIGHT_SCALE);
    private static final float VANILLA_PLAYER_SCALE = 15f / 16f;
    private static final float STANDING_HEIGHT = 8f * HEAD_HEIGHT_SCALE + 12f * (TORSO_HEIGHT_SCALE + LEG_HEIGHT_SCALE);

    private WardrobeBabyModel() {
    }

    public static float renderScale(PlayerSkin skin) {
        float height = STANDING_HEIGHT;
        if (WardrobeLook.Baby.TUFTS == WardrobeLook.Baby.find(WardrobeClientSkin.wardrobeId(skin))) {
            height += TOP_TUFT_HEIGHT * HEAD_HEIGHT_SCALE;
        }
        return 16f / (height * VANILLA_PLAYER_SCALE);
    }

    public static void apply(PlayerModel model) {
        model.head.y += TORSO_OFFSET;
        model.head.xScale *= 1.49f;
        model.head.yScale *= HEAD_HEIGHT_SCALE;
        model.head.zScale *= 1.40f;
        model.body.y += TORSO_OFFSET;
        model.body.xScale *= .84f;
        model.body.yScale *= TORSO_HEIGHT_SCALE;
        adjustLimb(model.leftArm, TORSO_OFFSET, TORSO_HEIGHT_SCALE, -.53f, .83f);
        adjustLimb(model.rightArm, TORSO_OFFSET, TORSO_HEIGHT_SCALE, .53f, .83f);
        adjustLimb(model.leftLeg, LEG_OFFSET, LEG_HEIGHT_SCALE, -.23f, .88f);
        adjustLimb(model.rightLeg, LEG_OFFSET, LEG_HEIGHT_SCALE, .23f, .88f);
    }

    private static void adjustLimb(ModelPart limb, float yOffset, float yScale, float xOffset, float xScale) {
        limb.y += yOffset;
        limb.yScale *= yScale;
        limb.x += xOffset;
        limb.xScale *= xScale;
    }
}
