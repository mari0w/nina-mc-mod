package com.ninamc;

import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.SupportType;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.BlockHitResult;

final class StudyDesk extends KitchenAppliance implements EntityBlock {
    ${studyDeskCodecField}
    static final IntegerProperty STYLE = IntegerProperty.create("style", 0, ${studyDeskStyleCount} - 1);
    private static final List<List<Map<Direction, net.minecraft.world.phys.shapes.VoxelShape>>> SHAPES =
        List.of(${studyDeskShapes});
    static final StudyDesk BLOCK = create();
    private static final BlockEntityType<Drawers> STORAGE = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE,
        Platform.id("study_desk"), FabricBlockEntityTypeBuilder.create(Drawers::new, BLOCK).build());

    private StudyDesk(Properties properties) {
        super(properties, SHAPES);
    }

    private static StudyDesk create() {
        var key = ResourceKey.create(Registries.BLOCK, Platform.id("study_desk"));
        return Registry.register(BuiltInRegistries.BLOCK, key, new StudyDesk(Properties.of().setId(key)
            .strength(1.6F).noOcclusion().sound(SoundType.WOOD).pushReaction(PushReaction.${christmasTreePushReaction})));
    }

    static void register() {
        registerItem("study_desk", BLOCK);
    }

    ${studyDeskCodec}

    @Override
    protected IntegerProperty styleProperty() {
        return STYLE;
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        var below = pos.below();
        return level.getBlockState(below).isFaceSturdy(level, below, Direction.UP, SupportType.CENTER);
    }

    @Override
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos,
                                     Direction direction, BlockPos neighbor, BlockState neighborState, RandomSource random) {
        return direction == Direction.DOWN && !canSurvive(state, level, pos) ? Blocks.AIR.defaultBlockState()
            : super.updateShape(state, level, ticks, pos, direction, neighbor, neighborState, random);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return root(pos, state).equals(pos) ? new Drawers(pos, state) : null;
    }

    @Override
    protected MenuProvider getMenuProvider(BlockState state, Level level, BlockPos pos) {
        var base = root(pos, state);
        if (complete(level, base, level.getBlockState(base)) && level.getBlockEntity(base) instanceof Drawers drawers) {
            return drawers;
        }
        return null;
    }

    @Override
    protected InteractionResult useItemOn(ItemStack held, BlockState state, Level level, BlockPos pos,
                                           Player player, InteractionHand hand, BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND || hit.getDirection() == Direction.UP && held.getItem() instanceof BlockItem) {
            return InteractionResult.PASS;
        }
        return useWithoutItem(state, level, pos, player, hit);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                                BlockHitResult hit) {
        if (player.isShiftKeyDown() || player.isSpectator()) {
            return InteractionResult.PASS;
        }
        if (level instanceof ServerLevel world && world.mayInteract(player, pos)
            && world.mayInteract(player, root(pos, state))) {
            var menu = getMenuProvider(state, level, pos);
            if (menu != null) {
                player.openMenu(menu);
            }
        }
        return InteractionResult.SUCCESS;
    }

    private static final class Drawers extends BaseContainerBlockEntity {
        private static final int SIZE = 18;
        private NonNullList<ItemStack> items = NonNullList.withSize(SIZE, ItemStack.EMPTY);

        private Drawers(BlockPos pos, BlockState state) {
            super(STORAGE, pos, state);
        }

        @Override
        protected Component getDefaultName() {
            return Component.translatable("container.nina_mc_mod.study_desk");
        }

        @Override
        public int getContainerSize() {
            return SIZE;
        }

        @Override
        protected NonNullList<ItemStack> getItems() {
            return items;
        }

        @Override
        protected void setItems(NonNullList<ItemStack> items) {
            this.items = items;
        }

        @Override
        protected AbstractContainerMenu createMenu(int id, Inventory inventory) {
            return new ChestMenu(MenuType.GENERIC_9x2, id, inventory, this, 2);
        }

        @Override
        protected void loadAdditional(ValueInput input) {
            super.loadAdditional(input);
            items = NonNullList.withSize(SIZE, ItemStack.EMPTY);
            ContainerHelper.loadAllItems(input, items);
        }

        @Override
        protected void saveAdditional(ValueOutput output) {
            super.saveAdditional(output);
            ContainerHelper.saveAllItems(output, items);
        }

        @Override
        public void preRemoveSideEffects(BlockPos pos, BlockState oldState) {
            if (level instanceof ServerLevel world) {
                Containers.dropContents(world, pos, this);
            }
        }
    }
}
