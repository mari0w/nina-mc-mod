package com.ninamc.core;

public enum MinimapIcon {
    ANIMAL, MONSTER, PLAYER(10, 0.055f), ZOMBIE(10, 0.04f), SKELETON(10, 0.04f),
    CREEPER(10, 0.04f), SPIDER(10, -0.04f), ENDERMAN(10, 0.08f), SLIME, WITCH(8, 0.23f),
    SHEEP(11, 0.02f), COW(10, -0.06f), PIG(10, -0.08f), CHICKEN(14, 0.10f),
    HORSE(8, -0.12f), WOLF(12, -0.02f), RABBIT(13, 0.03f);

    public static final int DISPLAY_SIZE = 7;

    private final int portraitScale;
    private final float portraitEyeOffset;

    MinimapIcon() {
        this(0, 0);
    }

    MinimapIcon(int portraitScale, float portraitEyeOffset) {
        this.portraitScale = portraitScale;
        this.portraitEyeOffset = portraitEyeOffset;
    }

    public int portraitScale() {
        return portraitScale;
    }

    public float portraitEyeOffset() {
        return portraitEyeOffset;
    }

    public static MinimapIcon forEntity(String namespace, String type, boolean hostile) {
        MinimapIcon fallback = hostile ? MONSTER : ANIMAL;
        if (!"minecraft".equals(namespace)) {
            return fallback;
        }
        return switch (type) {
            case "sheep" -> SHEEP;
            case "cow", "mooshroom" -> COW;
            case "pig" -> PIG;
            case "chicken" -> CHICKEN;
            case "horse", "donkey", "mule" -> HORSE;
            case "wolf" -> WOLF;
            case "rabbit" -> RABBIT;
            case "zombie", "zombie_villager", "husk", "drowned", "zombified_piglin" -> ZOMBIE;
            case "skeleton", "stray", "bogged", "wither_skeleton" -> SKELETON;
            case "creeper" -> CREEPER;
            case "spider", "cave_spider" -> SPIDER;
            case "enderman" -> ENDERMAN;
            case "slime", "magma_cube" -> SLIME;
            case "witch" -> WITCH;
            default -> fallback;
        };
    }
}
