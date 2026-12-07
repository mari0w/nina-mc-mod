package com.ninamc;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

final class GarlandEndpoint extends BlockEntity {
    private BlockPos peer;
    private Direction peerFace;

    GarlandEndpoint(BlockPos pos, BlockState state) {
        super(NeonGarland.ENDPOINT_TYPE, pos, state);
    }

    BlockPos peer() {
        return peer;
    }

    GarlandSpan span() {
        return peer == null ? null : GarlandSpan.between(worldPosition, getBlockState().getValue(NeonGarland.FACE), peer, peerFace);
    }

    void connect(BlockPos other, Direction face) {
        peer = other.immutable();
        peerFace = face;
        setChanged();
        if (level instanceof ServerLevel world) {
            var state = getBlockState();
            world.sendBlockUpdated(worldPosition, state, state, NeonGarland.UPDATE_CLIENTS);
        }
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        if (peer != null) {
            output.store("peer", BlockPos.CODEC, peer);
            output.store("peer_face", Direction.CODEC, peerFace);
        }
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        peer = input.read("peer", BlockPos.CODEC).orElse(null);
        peerFace = input.read("peer_face", Direction.CODEC).orElse(Direction.DOWN);
        if (peer != null && !span().validLength() && !GarlandSpan.wasValid(
            worldPosition, getBlockState().getValue(NeonGarland.FACE), peer, peerFace)) {
            peer = null;
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState oldState) {
        if (level instanceof ServerLevel world && peer != null) {
            NeonGarland.removePeer(world, this);
        }
    }
}
