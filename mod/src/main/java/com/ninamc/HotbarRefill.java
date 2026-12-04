package com.ninamc;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.network.protocol.game.ClientboundSetPlayerInventoryPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public final class HotbarRefill {
    private static final List<TagKey<Item>> TOOL_TYPES =
        List.of(ItemTags.PICKAXES, ItemTags.AXES, ItemTags.SHOVELS, ItemTags.HOES, ItemTags.SWORDS);
    private static final Map<RefillSlot, PendingRefill> PENDING = new LinkedHashMap<>();

    private HotbarRefill() {
    }

    public static void afterPlacement(ServerPlayer player, int slot, ItemStack block) {
        PENDING.put(new RefillSlot(player, slot), new PendingRefill(block.getItem(), block));
    }

    public static void afterToolBreak(ServerPlayer player, int slot, Item item) {
        PENDING.put(new RefillSlot(player, slot), new PendingRefill(item, ItemStack.EMPTY));
    }

    public static void refillBrokenToolBeforePickup(ServerPlayer player) {
        var target = new RefillSlot(player, player.getInventory().getSelectedSlot());
        var request = PENDING.get(target);
        if (request != null && request.block().isEmpty() && refill(target, request)) {
            PENDING.remove(target);
        }
    }

    static void refillPending(MinecraftServer server) {
        if (PENDING.isEmpty()) {
            return;
        }
        // Finish the vanilla action first. Some actions clear the hand after the item has broken.
        var requests = new LinkedHashMap<>(PENDING);
        PENDING.clear();
        for (var entry : requests.entrySet()) {
            RefillSlot target = entry.getKey();
            ServerPlayer player = target.player();
            if (!player.isAlive() || server.getPlayerList().getPlayer(player.getUUID()) != player) {
                continue;
            }

            refill(target, entry.getValue());
        }
    }

    private static boolean refill(RefillSlot target, PendingRefill request) {
        ServerPlayer player = target.player();
        Inventory inventory = player.getInventory();
        int slot = target.slot();
        if (!inventory.getItem(slot).isEmpty()) {
            return false;
        }
        int sourceSlot = findReplacement(inventory, request);
        if (sourceSlot < 0) {
            return false;
        }

        ItemStack refill = inventory.removeItemNoUpdate(sourceSlot);
        inventory.setItem(slot, refill);
        inventory.setChanged();
        if (refill.getCount() == 1 && player.connection != null) {
            player.connection.send(new ClientboundSetPlayerInventoryPacket(slot, refill.copy()));
        }
        return true;
    }

    private static int findReplacement(Inventory inventory, PendingRefill request) {
        ItemStack block = request.block();
        boolean placingBlock = !block.isEmpty();
        Item item = request.item();
        TagKey<Item> toolType = placingBlock ? null : TOOL_TYPES.stream()
            .filter(tag -> item.builtInRegistryHolder().is(tag)).findFirst().orElse(null);
        int fallback = -1;
        for (int slot = Inventory.SELECTION_SIZE; slot < Inventory.INVENTORY_SIZE; slot++) {
            ItemStack candidate = inventory.getItem(slot);
            if (placingBlock ? ItemStack.isSameItemSameComponents(block, candidate) : candidate.is(item)) {
                return slot;
            }
            if (fallback < 0 && toolType != null && candidate.is(toolType)) {
                fallback = slot;
            }
        }
        return fallback;
    }

    private record RefillSlot(ServerPlayer player, int slot) {
    }

    private record PendingRefill(Item item, ItemStack block) {
    }
}
