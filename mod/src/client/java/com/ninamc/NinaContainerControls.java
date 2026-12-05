package com.ninamc;

import com.ninamc.mixin.NinaContainerScreenAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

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
        double x = client.mouseHandler.getScaledXPos(window);
        double y = client.mouseHandler.getScaledYPos(window);
        var trash = screen instanceof InventoryTrashTarget target ? target.ninaTrashArea() : null;
        boolean overTrash = trash != null && trash.contains(x, y);
        int left = access.ninaLeftPos() + 8;
        int top = access.ninaTopPos() + 8;
        if (hovered != null) {
            x = left + hovered.x;
            y = top + hovered.y;
        } else if (overTrash) {
            x = trash.centerX();
            y = trash.centerY();
        }
        boolean directional = hovered != null || overTrash;
        int closestX = 0;
        int closestY = 0;
        double bestScore = Double.POSITIVE_INFINITY;
        for (var slot : screen.getMenu().slots) {
            if (!slot.isActive()) {
                continue;
            }
            int slotX = left + slot.x;
            int slotY = top + slot.y;
            double score = score(slotX - x, slotY - y, dx, dy, directional);
            if (score < bestScore) {
                bestScore = score;
                closestX = slotX;
                closestY = slotY;
            }
        }
        if (trash != null && !overTrash) {
            double score = score(trash.centerX() - x, trash.centerY() - y, dx, dy, directional);
            if (score < bestScore) {
                bestScore = score;
                closestX = trash.centerX();
                closestY = trash.centerY();
            }
        }
        if (bestScore < Double.POSITIVE_INFINITY) {
            double targetX = (double) closestX * window.getScreenWidth() / window.getGuiScaledWidth();
            double targetY = (double) closestY * window.getScreenHeight() / window.getGuiScaledHeight();
            ClientGamepads.moveCursor(client, targetX - client.mouseHandler.xpos(), targetY - client.mouseHandler.ypos());
        }
    }

    private static double score(double x, double y, int dx, int dy, boolean directional) {
        if (!directional) {
            return Math.hypot(x, y);
        }
        double forward = x * dx + y * dy;
        return forward > 0 ? forward + 2 * Math.abs(x * dy - y * dx) : Double.POSITIVE_INFINITY;
    }
}
