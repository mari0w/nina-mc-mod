package com.ninamc;

import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.BlockHitResult;

final class XrayViewer extends ShopFixture implements EntityBlock {
    private static final String ID = "hospital_xray_viewer";
    static BlockEntityType<FilmHolder> TYPE;

    XrayViewer(Properties properties, Design design) {
        super(properties, design);
    }

    static void register() {
        TYPE = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, Platform.id(ID),
            FabricBlockEntityTypeBuilder.create(FilmHolder::new, block(ID)).build());
    }

    @Override
    public FilmHolder newBlockEntity(BlockPos pos, BlockState state) {
        return new FilmHolder(pos, state);
    }

    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
                                          InteractionHand hand, BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND || player.isShiftKeyDown() || player.isSpectator()) {
            return InteractionResult.PASS;
        }
        if (!CtFilm.isFilm(stack)) {
            return InteractionResult.TRY_WITH_EMPTY_HAND;
        }
        if (level instanceof ServerLevel world && player instanceof ServerPlayer viewer && world.mayInteract(viewer, pos)
            && world.getBlockEntity(pos) instanceof FilmHolder holder) {
            var previous = holder.film();
            holder.setFilm(stack.copyWithCount(1));
            stack.shrink(1);
            if (!previous.isEmpty()) {
                CtFilm.give(viewer, previous);
            }
            if (!state.getValue(BlockStateProperties.LIT)) {
                world.setBlockAndUpdate(pos, state.setValue(BlockStateProperties.LIT, true));
            }
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player.isShiftKeyDown() || player.isSpectator()) {
            return InteractionResult.PASS;
        }
        if (level instanceof ServerLevel world && player instanceof ServerPlayer viewer && world.mayInteract(viewer, pos)) {
            if (world.getBlockEntity(pos) instanceof FilmHolder holder && !holder.film().isEmpty()) {
                var film = holder.film();
                holder.setFilm(ItemStack.EMPTY);
                CtFilm.give(viewer, film);
            } else {
                world.setBlockAndUpdate(pos, state.cycle(BlockStateProperties.LIT));
            }
        }
        return InteractionResult.SUCCESS;
    }

    static final class FilmHolder extends BlockEntity {
        private ItemStack film = ItemStack.EMPTY;

        FilmHolder(BlockPos pos, BlockState state) {
            super(TYPE, pos, state);
        }

        ItemStack film() {
            return film;
        }

        void setFilm(ItemStack stack) {
            film = stack;
            setChanged();
            if (level instanceof ServerLevel world) {
                var state = getBlockState();
                world.sendBlockUpdated(worldPosition, state, state, net.minecraft.world.level.block.Block.UPDATE_CLIENTS);
            }
        }

        @Override
        protected void loadAdditional(ValueInput input) {
            super.loadAdditional(input);
            var stack = input.read("Film", ItemStack.CODEC).orElse(ItemStack.EMPTY);
            film = CtFilm.isFilm(stack) ? stack.copyWithCount(1) : ItemStack.EMPTY;
        }

        @Override
        protected void saveAdditional(ValueOutput out) {
            super.saveAdditional(out);
            if (!film.isEmpty()) {
                out.store("Film", ItemStack.CODEC, film);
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
            if (level instanceof ServerLevel world && !film.isEmpty()) {
                var held = film;
                film = ItemStack.EMPTY;
                net.minecraft.world.Containers.dropItemStack(world, pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5, held);
            }
        }
    }
}
