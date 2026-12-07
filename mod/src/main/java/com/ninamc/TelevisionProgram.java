package com.ninamc;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

final class TelevisionProgram extends BlockEntity {
    private TelevisionChannel channel = TelevisionChannel.LOGO;
    private long startedAt;

    TelevisionProgram(BlockPos pos, BlockState state) {
        super(Television.PROGRAM_TYPE, pos, state);
    }

    static void register() {
        Platform.serverboundPlay().register(NextChannel.TYPE, NextChannel.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(NextChannel.TYPE, (packet, context) ->
            FurnitureAppearance.nextTelevisionChannel(context.player(), packet.pos()));
    }

    TelevisionChannel channel() {
        return channel;
    }

    long startedAt() {
        return startedAt;
    }

    void select(TelevisionChannel selected, long start) {
        channel = selected;
        startedAt = start;
        setChanged();
        if (level instanceof ServerLevel world) {
            var state = getBlockState();
            world.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_CLIENTS);
        }
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.putString("channel", channel.id);
        output.putLong("started_at", startedAt);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        channel = TelevisionChannel.fromId(input.getStringOr("channel", ""));
        startedAt = Math.max(0, input.getLongOr("started_at", 0));
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    record NextChannel(BlockPos pos) implements CustomPacketPayload {
        static final Type<NextChannel> TYPE = new Type<>(Platform.id("tv_next_channel"));
        static final StreamCodec<RegistryFriendlyByteBuf, NextChannel> CODEC =
            StreamCodec.composite(BlockPos.STREAM_CODEC, NextChannel::pos, NextChannel::new);

        @Override
        public Type<NextChannel> type() {
            return TYPE;
        }
    }
}
