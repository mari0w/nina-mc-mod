package com.ninamc.core;

public final class InputState {
    private boolean sortDown;
    private boolean chainHeld;

    public Actions update(boolean sortDown, boolean chainDown, Integer chestId, boolean inWorld) {
        Integer sortChest = sortDown && !this.sortDown ? chestId : null;
        boolean newChainHeld = inWorld && chainDown;
        Boolean chainChange = newChainHeld != chainHeld ? newChainHeld : null;
        this.sortDown = sortDown;
        chainHeld = newChainHeld;
        return new Actions(sortChest, chainChange);
    }

    public record Actions(Integer sortChest, Boolean chainChange) {
    }
}
