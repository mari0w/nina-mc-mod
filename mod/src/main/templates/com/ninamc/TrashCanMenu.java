package com.ninamc;

import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.${containerClickType};
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

final class TrashCanMenu extends AbstractContainerMenu {
    static final int DISPOSAL_SLOT = 0;
    static final MenuType<TrashCanMenu> TYPE = new MenuType<>(TrashCanMenu::new, FeatureFlags.DEFAULT_FLAGS);

    private final ContainerLevelAccess access;

    private TrashCanMenu(int id, Inventory inventory) {
        this(id, inventory, ContainerLevelAccess.NULL);
    }

    TrashCanMenu(int id, Inventory inventory, ContainerLevelAccess access) {
        super(TYPE, id);
        this.access = access;
        addSlot(new Slot(new SimpleContainer(1), 0, 80, 27) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return false;
            }
        });
        addStandardInventorySlots(inventory, 8, 72);
    }

    @Override
    public boolean stillValid(Player player) {
        return player.isAlive() && !player.isSpectator()
            && access.evaluate((level, pos) -> player.level() == level && level.mayInteract(player, pos), true)
            && stillValid(access, player, TrashCan.BLOCK);
    }

    @Override
    public void clicked(int slot, int button, ${containerClickType} type, Player player) {
        if (slot == DISPOSAL_SLOT) {
            if (type == ${containerClickType}.PICKUP && button == 0 && stillValid(player)) {
                setCarried(ItemStack.EMPTY);
            }
            return;
        }
        super.clicked(slot, button, type, player);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }
}
