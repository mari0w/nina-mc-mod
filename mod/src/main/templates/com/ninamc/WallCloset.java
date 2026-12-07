package com.ninamc;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.SupportType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;

final class WallCloset extends TallStorageBlock {
    ${wallClosetCodecField}
    static final WallCloset BLOCK = create();
    private static final BlockEntityType<FurnitureStorage> STORAGE = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE,
        Platform.id("wall_closet"), FabricBlockEntityTypeBuilder.create(WallCloset::storage, BLOCK).build());

    private WallCloset(Properties properties) {
        super(properties, Shapes.rotateHorizontal(box(0.4, 0, 3.7, 15.6, 16, 16)));
    }

    private static WallCloset create() {
        var key = ResourceKey.create(Registries.BLOCK, Platform.id("wall_closet"));
        return Registry.register(BuiltInRegistries.BLOCK, key, new WallCloset(Properties.of().setId(key)
            .strength(1.6F).noOcclusion().sound(SoundType.WOOD).pushReaction(PushReaction.${christmasTreePushReaction})));
    }

    static void register() {
        var key = ResourceKey.create(Registries.ITEM, Platform.id("wall_closet"));
        var item = new BlockItem(BLOCK, new Item.Properties().setId(key).useBlockDescriptionPrefix());
        Registry.register(BuiltInRegistries.ITEM, key, item);
        item.registerBlocks(Item.BY_BLOCK, item);
        var tab = ResourceKey.create(Registries.CREATIVE_MODE_TAB, Platform.minecraftId("functional_blocks"));
        CreativeModeTabEvents.modifyOutputEvent(tab).register(output -> output.accept(item));
    }

    ${blockCodec}

    @Override
    protected IntegerProperty styleProperty() {
        return FurnitureAppearance.Kind.WALL_CLOSET.style;
    }

    private static FurnitureStorage storage(BlockPos pos, BlockState state) {
        return new FurnitureStorage(STORAGE, pos, state, 3);
    }

    @Override
    protected FurnitureStorage createStorage(BlockPos pos, BlockState state) {
        return storage(pos, state);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        var state = super.getStateForPlacement(context);
        var level = context.getLevel();
        var pos = context.getClickedPos();
        if (state == null || !canSurvive(state, level, pos) || !level.isLoaded(pos.above())
            || !level.getWorldBorder().isWithinBounds(pos.above())) {
            return null;
        }
        var appearance = FurnitureAppearance.placementAppearance(state, context);
        var top = appearance.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER);
        return level.isUnobstructed(top, pos.above(), CollisionContext.empty()) ? appearance : null;
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        if (state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER) {
            var lower = level.getBlockState(pos.below());
            return lower.is(this) && lower.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER
                && lower.getValue(FACING) == state.getValue(FACING);
        }
        var floor = pos.below();
        return level.getBlockState(floor).isFaceSturdy(level, floor, Direction.UP, SupportType.CENTER);
    }

    @Override
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos,
                                     Direction direction, BlockPos neighbor, BlockState neighborState, RandomSource random) {
        return direction == Direction.DOWN && !canSurvive(state, level, pos) ? Blocks.AIR.defaultBlockState()
            : super.updateShape(state, level, ticks, pos, direction, neighbor, neighborState, random);
    }

    @Override
    protected ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state, boolean includeData) {
        var item = new ItemStack(this);
        item.set(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY.with(styleProperty(), state)
            .with(FurnitureAppearance.COLOR, state));
        return item;
    }

    @Override
    protected InteractionResult useItemOn(ItemStack held, BlockState state, Level level, BlockPos pos,
                                          Player player, InteractionHand hand, BlockHitResult hit) {
        return hand == InteractionHand.MAIN_HAND ? useWithoutItem(state, level, pos, player, hit) : InteractionResult.PASS;
    }
}
