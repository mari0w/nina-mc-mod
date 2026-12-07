package com.ninamc;

import net.minecraft.util.StringRepresentable;

enum GarlandMode implements StringRepresentable {
    STEADY("steady"),
    TWINKLE("twinkle"),
    BREATH("breath"),
    CHASE("chase"),
    OFF("off");

    private static final GarlandMode[] MODES = values();
    private final String id;

    GarlandMode(String id) {
        this.id = id;
    }

    GarlandMode next() {
        return MODES[(ordinal() + 1) % MODES.length];
    }

    @Override
    public String getSerializedName() {
        return id;
    }
}
