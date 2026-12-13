package com.ninamc.launcher;

enum GraphicsMode {
    SHADERS("光影 · Iris + Sodium"),
    SODIUM("流畅 · 仅 Sodium"),
    COMPATIBLE("兼容 · 原版渲染");

    private final String label;

    GraphicsMode(String label) {
        this.label = label;
    }

    @Override
    public String toString() {
        return label;
    }
}
