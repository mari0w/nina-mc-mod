package com.ninamc.core;

public final class InputState {
    private boolean sortDown;
    private boolean chainHeld;

    public Actions update(boolean sortDown, boolean chainDown, Integer containerId, boolean inWorld) {
        Integer sortContainer = sortDown && !this.sortDown ? containerId : null;
        boolean newChainHeld = inWorld && chainDown;
        Boolean chainChange = newChainHeld != chainHeld ? newChainHeld : null;
        this.sortDown = sortDown;
        chainHeld = newChainHeld;
        return new Actions(sortContainer, chainChange);
    }

    public record Actions(Integer sortContainer, Boolean chainChange) {
    }
}
