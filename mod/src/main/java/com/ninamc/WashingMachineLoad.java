package com.ninamc;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

final class WashingMachineLoad extends BlockEntity {
    private ItemStack item = ItemStack.EMPTY;

    WashingMachineLoad(BlockPos pos, BlockState state) {
        super(WashingMachine.LOAD_TYPE, pos, state);
    }

    boolean hasItem() {
        return !item.isEmpty();
    }

    void set(ItemStack stack) {
        item = stack;
        setChanged();
    }

    ItemStack take() {
        var stack = item;
        set(ItemStack.EMPTY);
        return stack;
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        item = input.read("item", ItemStack.CODEC).orElse(ItemStack.EMPTY);
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        if (hasItem()) {
            output.store("item", ItemStack.CODEC, item);
        }
    }

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        if (level instanceof ServerLevel world && hasItem()) {
            Block.popResource(world, pos, take());
        }
    }
}
