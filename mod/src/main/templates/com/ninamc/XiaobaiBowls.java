package com.ninamc;

import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

final class XiaobaiBowls extends HorizontalDirectionalBlock {
    ${xiaobaiBowlsCodecField}
    private static final Map<Direction, VoxelShape> SHAPES = Shapes.rotateHorizontal(box(1.45, 0, 4.25, 14.55, 2.75, 11.75));
    static final XiaobaiBowls BLOCK = create();

    private XiaobaiBowls(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH)
            .setValue(FurnitureAppearance.Kind.XIAOBAI_BOWLS.style, 0)
            .setValue(FurnitureAppearance.COLOR, FurnitureAppearance.Palette.ORIGINAL));
    }

    private static XiaobaiBowls create() {
        var key = ResourceKey.create(Registries.BLOCK, Platform.id("xiaobai_bowls"));
        var block = new XiaobaiBowls(Properties.of().setId(key).strength(0.65F).noOcclusion().noCollision().sound(SoundType.WOOD));
        return Registry.register(BuiltInRegistries.BLOCK, key, block);
    }

    static void register() {
        var key = ResourceKey.create(Registries.ITEM, Platform.id("xiaobai_bowls"));
        var item = new BlockItem(BLOCK, new Item.Properties().setId(key).useBlockDescriptionPrefix());
        Registry.register(BuiltInRegistries.ITEM, key, item);
        item.registerBlocks(Item.BY_BLOCK, item);
    }

    ${blockCodec}

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, FurnitureAppearance.Kind.XIAOBAI_BOWLS.style, FurnitureAppearance.COLOR);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return rotate(state, mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES.get(state.getValue(FACING));
    }

    static Vec3 serving(BlockPos pos, BlockState state, boolean drinking) {
        var facing = state.getValue(FACING);
        double offset = (drinking ? -2.92 : 2.92) / 16;
        return Vec3.atBottomCenterOf(pos).add(-facing.getStepZ() * offset, 0.115, facing.getStepX() * offset);
    }
}
