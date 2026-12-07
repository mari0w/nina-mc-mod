package com.ninamc;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentTarget;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

final class GomokuBoard extends BlockEntity {
    private static final net.fabricmc.fabric.api.attachment.v1.AttachmentType<GomokuBoard> OPEN_BOARD =
        AttachmentRegistry.create(Platform.id("open_gomoku_board"));
    final GomokuGame game = new GomokuGame();

    GomokuBoard(BlockPos pos, BlockState state) {
        super(GomokuTable.TYPE, pos, state);
    }

    static void registerPackets() {
        Platform.clientboundPlay().register(Open.TYPE, Open.CODEC);
        Platform.serverboundPlay().register(Action.TYPE, Action.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Action.TYPE, (action, context) -> {
            var player = context.player();
            var board = find(player, action.pos());
            if (board != null && board == ((AttachmentTarget) player).getAttached(OPEN_BOARD)) {
                board.act(player, action);
            }
        });
    }

    static void open(ServerPlayer player, BlockPos pos) {
        var board = find(player, pos);
        if (board != null && ServerPlayNetworking.canSend(player, Open.TYPE)) {
            ((AttachmentTarget) player).setAttached(OPEN_BOARD, board);
            ServerPlayNetworking.send(player, new Open(pos));
        }
    }

    private static GomokuBoard find(ServerPlayer player, BlockPos pos) {
        var world = player.level();
        double reach = player.blockInteractionRange() + 0.5;
        return player.isAlive() && !player.isSpectator() && world.isLoaded(pos) && world.mayInteract(player, pos)
            && player.getEyePosition().distanceToSqr(Vec3.atCenterOf(pos)) <= reach * reach
            && world.getBlockEntity(pos) instanceof GomokuBoard board ? board : null;
    }

    boolean canReset(ServerPlayer player) {
        if (game.moves == 0 || !(level instanceof ServerLevel world)) {
            return false;
        }
        var players = world.getServer().getPlayerList();
        boolean blackOnline = game.black != null && players.getPlayer(game.black) != null;
        boolean whiteOnline = game.white != null && players.getPlayer(game.white) != null;
        boolean black = player.getUUID().equals(game.black);
        boolean white = player.getUUID().equals(game.white);
        if (game.outcome != 0) {
            return black || white || !blackOnline && !whiteOnline;
        }
        return black && !whiteOnline || white && !blackOnline || !blackOnline && !whiteOnline;
    }

    private void act(ServerPlayer player, Action action) {
        if (action.revision() != game.revision) {
            return;
        }
        if (action.cell() == Action.RESET) {
            if (!canReset(player)) {
                player.sendOverlayMessage(net.minecraft.network.chat.Component.translatable("nina_mc_mod.gomoku.reset_unavailable"));
                return;
            }
            game.reset();
        } else if (!game.play(player.getUUID(), action.cell())) {
            return;
        }
        var world = (ServerLevel) level;
        setChanged();
        var state = getBlockState();
        world.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_CLIENTS);
        world.playSound(null, worldPosition, SoundEvents.WOODEN_BUTTON_CLICK_ON, SoundSource.BLOCKS, 0.35F, 0.9F);
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.putString("board", game.board());
        output.putInt("last", game.last);
        output.putInt("revision", game.revision);
        output.storeNullable("black", UUIDUtil.CODEC, game.black);
        output.storeNullable("white", UUIDUtil.CODEC, game.white);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        game.restore(input.getStringOr("board", ""), input.read("black", UUIDUtil.CODEC).orElse(null),
            input.read("white", UUIDUtil.CODEC).orElse(null), input.getIntOr("last", -1), input.getIntOr("revision", 0));
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    record Open(BlockPos pos) implements CustomPacketPayload {
        static final Type<Open> TYPE = new Type<>(Platform.id("gomoku_open"));
        static final StreamCodec<RegistryFriendlyByteBuf, Open> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, Open::pos, Open::new);

        @Override
        public Type<Open> type() {
            return TYPE;
        }
    }

    record Action(BlockPos pos, int cell, int revision) implements CustomPacketPayload {
        static final int RESET = -1;
        static final Type<Action> TYPE = new Type<>(Platform.id("gomoku_action"));
        static final StreamCodec<RegistryFriendlyByteBuf, Action> CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, Action::pos, ByteBufCodecs.VAR_INT, Action::cell, ByteBufCodecs.VAR_INT, Action::revision, Action::new);

        @Override
        public Type<Action> type() {
            return TYPE;
        }
    }
}
