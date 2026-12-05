package com.ninamc;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.LevelEvent;
import net.minecraft.world.level.block.state.BlockState;

final class CropHarvesting {
    private static final Set<UUID> HELD_ITEM_HARVESTERS = new HashSet<>();

    private CropHarvesting() {
    }

    static void register() {
        Platform.serverboundPlay().register(HeldItemsPayload.TYPE, HeldItemsPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(HeldItemsPayload.TYPE,
            (payload, context) -> HELD_ITEM_HARVESTERS.add(context.player().getUUID()));
        ServerPlayConnectionEvents.DISCONNECT.register(
            (handler, server) -> HELD_ITEM_HARVESTERS.remove(handler.player.getUUID()));

        UseBlockCallback.EVENT.register((user, world, hand, hit) -> {
            if (!(world instanceof ServerLevel level) || !(user instanceof ServerPlayer player)
                || !wantsHarvest(player, hand)
                || player.gameMode.getGameModeForPlayer() != GameType.SURVIVAL
                || (!HELD_ITEM_HARVESTERS.contains(player.getUUID())
                    && (!player.getMainHandItem().isEmpty() || !player.getOffhandItem().isEmpty()))) {
                return InteractionResult.PASS;
            }
            return harvest(player, level, hit.getBlockPos());
        });
    }

    static boolean predictsHarvest(Player player, Level level, InteractionHand hand, BlockPos pos) {
        return wantsHarvest(player, hand) && !player.isCreative()
            && seedling(level, pos, level.getBlockState(pos)) != null;
    }

    private static boolean wantsHarvest(Player player, InteractionHand hand) {
        return hand == InteractionHand.MAIN_HAND && player.isAlive() && player.getAbilities().mayBuild
            && !player.isShiftKeyDown();
    }

    private static InteractionResult harvest(ServerPlayer player, ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        BlockState seedling = seedling(level, pos, state);
        if (seedling == null || !level.mayInteract(player, pos)) {
            return InteractionResult.PASS;
        }

        Item plantingItem = state.getCloneItemStack(level, pos, false).getItem();
        List<ItemStack> drops = Block.getDrops(state, level, pos, null, player, ItemStack.EMPTY);
        if (!level.setBlock(pos, seedling, Block.UPDATE_ALL)) {
            return InteractionResult.PASS;
        }

        // Keep one seed or crop from the harvest for the plant that was just replanted.
        drops.stream().filter(stack -> stack.is(plantingItem)).findFirst().ifPresent(stack -> stack.shrink(1));
        for (ItemStack drop : drops) {
            Block.popResource(level, pos, drop);
        }
        level.levelEvent(LevelEvent.PARTICLES_DESTROY_BLOCK, pos, Block.getId(state));
        return InteractionResult.SUCCESS_SERVER;
    }

    private static BlockState seedling(Level level, BlockPos pos, BlockState state) {
        if (!(state.getBlock() instanceof CropBlock crop)
            || !(state.is(Blocks.WHEAT) || state.is(Blocks.CARROTS) || state.is(Blocks.POTATOES)
                || state.is(Blocks.BEETROOTS))
            || !crop.isMaxAge(state) || !level.getWorldBorder().isWithinBounds(pos)) {
            return null;
        }

        BlockState youngCrop = crop.getStateForAge(0);
        return youngCrop.canSurvive(level, pos) ? youngCrop : null;
    }

    // A client that sends this can suppress its held-item action on a mature crop.
    record HeldItemsPayload() implements CustomPacketPayload {
        static final Type<HeldItemsPayload> TYPE = new Type<>(Platform.id("harvest_with_held_items"));
        static final StreamCodec<RegistryFriendlyByteBuf, HeldItemsPayload> CODEC =
            StreamCodec.unit(new HeldItemsPayload());

        @Override
        public Type<HeldItemsPayload> type() {
            return TYPE;
        }
    }
}
