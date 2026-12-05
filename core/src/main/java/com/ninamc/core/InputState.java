package com.ninamc.core;

public final class InputState {
    private boolean sortDown;
    private boolean chainHeld;
    private boolean lightKeyDown;

    public Actions update(boolean sortDown, boolean chainDown, Integer sortRequest, boolean inWorld) {
        Integer pressedSort = sortDown && !this.sortDown ? sortRequest : null;
        boolean newChainHeld = inWorld && chainDown;
        Boolean chainChange = newChainHeld != chainHeld ? newChainHeld : null;
        this.sortDown = sortDown;
        chainHeld = newChainHeld;
        return new Actions(pressedSort, chainChange);
    }

    public record Actions(Integer sortRequest, Boolean chainChange) {
    }

    public boolean updateLightToggle(boolean keyDown, boolean gamepadPressed, boolean inWorld) {
        boolean pressed = keyDown && !lightKeyDown;
        lightKeyDown = keyDown;
        return inWorld && (pressed || gamepadPressed);
    }
}
