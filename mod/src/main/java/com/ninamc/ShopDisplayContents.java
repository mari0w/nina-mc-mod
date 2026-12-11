package com.ninamc;

import java.util.Arrays;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

final class ShopDisplayContents extends BlockEntity {
    private final NonNullList<ItemStack> items = NonNullList.withSize(ShopDisplay.MAX_SLOTS, ItemStack.EMPTY);
    private final String[] labels = new String[ShopDisplay.MAX_SLOTS];
    private UUID curator;

    ShopDisplayContents(BlockPos pos, BlockState state) {
        super(ShopDisplay.contentsType(), pos, state);
        Arrays.fill(labels, "");
    }

    ItemStack item(int slot) {
        return items.get(slot);
    }

    String label(int slot) {
        return labels[slot];
    }

    void setCurator(UUID playerId) {
        curator = playerId;
        setChanged();
    }

    boolean canCurate(Player player) {
        return player.isCreative() || player.getUUID().equals(curator);
    }

    void setItem(int slot, ItemStack stack) {
        items.set(slot, stack);
        notifyChange();
    }

    void setLabel(int slot, String label) {
        labels[slot] = normalizedLabel(label);
        notifyChange();
    }

    private static String normalizedLabel(String text) {
        var clean = new StringBuilder();
        text.strip().codePoints().filter(ch -> !Character.isISOControl(ch) && Character.getType(ch) != Character.FORMAT)
            .limit(12).forEach(clean::appendCodePoint);
        return clean.toString();
    }

    private void notifyChange() {
        setChanged();
        if (level instanceof ServerLevel world) {
            var state = getBlockState();
            world.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_CLIENTS);
        }
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        items.clear();
        ContainerHelper.loadAllItems(input, items);
        curator = input.read("Curator", UUIDUtil.CODEC).orElse(null);
        for (int slot = 0; slot < labels.length; slot++) {
            labels[slot] = normalizedLabel(input.getStringOr("Price" + slot, ""));
        }
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        ContainerHelper.saveAllItems(output, items);
        output.storeNullable("Curator", UUIDUtil.CODEC, curator);
        for (int slot = 0; slot < labels.length; slot++) {
            if (!labels[slot].isEmpty()) {
                output.putString("Price" + slot, labels[slot]);
            }
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveCustomOnly(registries);
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        if (level instanceof ServerLevel world) {
            Containers.dropContents(world, pos, items);
        }
    }
}
