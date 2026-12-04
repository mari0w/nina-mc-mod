package com.ninamc.core;

public final class InputState {
    private boolean sortDown;
    private boolean chainHeld;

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
}
