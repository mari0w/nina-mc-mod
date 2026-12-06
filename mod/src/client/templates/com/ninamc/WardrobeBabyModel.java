package com.ninamc;

import ${wardrobePlayerModelPackage}.PlayerModel;

public final class WardrobeBabyModel {
    static final float TOP_TUFT_HEIGHT = 1.5f;
    public static final float SCALE = 0.53f;
    public static final float SEATED_MODEL_Y_OFFSET = 0.15f;
    private static final float HEAD_SCALE = 1.08f;

    private WardrobeBabyModel() {
    }

    public static void apply(PlayerModel model) {
        model.head.xScale *= HEAD_SCALE;
        model.head.yScale *= HEAD_SCALE;
        model.head.zScale *= HEAD_SCALE;
    }
}
