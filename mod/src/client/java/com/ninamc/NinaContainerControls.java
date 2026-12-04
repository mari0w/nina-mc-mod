package com.ninamc;

import com.ninamc.mixin.NinaContainerScreenAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;

final class NinaContainerControls {
    private NinaContainerControls() {
    }

    static void quickMove(AbstractContainerScreen<?> screen) {
        var access = (NinaContainerScreenAccessor) screen;
        var slot = access.ninaHoveredSlot();
        if (slot != null && slot.isActive()) {
            ClientPlatform.quickMove(access, slot);
        }
    }

    static void snap(Minecraft client, AbstractContainerScreen<?> screen, int dx, int dy) {
        var access = (NinaContainerScreenAccessor) screen;
        var window = client.getWindow();
        var hovered = access.ninaHoveredSlot();
        double x = client.mouseHandler.getScaledXPos(window) - access.ninaLeftPos() - 8;
        double y = client.mouseHandler.getScaledYPos(window) - access.ninaTopPos() - 8;
        Slot closest = null;
        double bestScore = Double.POSITIVE_INFINITY;
        for (var slot : screen.getMenu().slots) {
            if (!slot.isActive()) {
                continue;
            }
            double score;
            if (hovered == null) {
                score = Math.hypot(slot.x - x, slot.y - y);
            } else {
                int offsetX = slot.x - hovered.x;
                int offsetY = slot.y - hovered.y;
                int forward = offsetX * dx + offsetY * dy;
                if (forward <= 0) {
                    continue;
                }
                score = forward + 2 * Math.abs(offsetX * dy - offsetY * dx);
            }
            if (score < bestScore) {
                bestScore = score;
                closest = slot;
            }
        }
        if (closest != null) {
            double targetX = (access.ninaLeftPos() + closest.x + 8.0) * window.getScreenWidth()
                / window.getGuiScaledWidth();
            double targetY = (access.ninaTopPos() + closest.y + 8.0) * window.getScreenHeight()
                / window.getGuiScaledHeight();
            ClientGamepads.moveCursor(client, targetX - client.mouseHandler.xpos(), targetY - client.mouseHandler.ypos());
        }
    }
}
