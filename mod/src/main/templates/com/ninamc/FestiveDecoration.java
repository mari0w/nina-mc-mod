package com.ninamc;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.SupportType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

final class FestiveDecoration extends HorizontalDirectionalBlock {
    static final IntegerProperty STYLE = IntegerProperty.create("style", 0, ${festiveMaxStyle});
    private static final List<Design> DESIGNS = List.of(
        ${festiveDefinitions});
    private static final Map<String, FestiveDecoration> BLOCKS = new LinkedHashMap<>();
    private final Design design;

    private FestiveDecoration(Properties properties, Design design) {
        super(properties);
        this.design = design;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH)
            .setValue(STYLE, 0).setValue(FurnitureAppearance.COLOR, FurnitureAppearance.Palette.ORIGINAL));
    }

    static void register() {
        var tab = ResourceKey.create(Registries.CREATIVE_MODE_TAB, Platform.minecraftId("functional_blocks"));
        for (var design : DESIGNS) {
            var blockKey = ResourceKey.create(Registries.BLOCK, Platform.id(design.id));
            var properties = Properties.of().setId(blockKey).strength(.4f).sound(design.sound)
                .noOcclusion().pushReaction(PushReaction.${christmasTreePushReaction})
                .lightLevel(state -> design.variant(state.getValue(STYLE)).light);
            if (!design.solid) {
                properties.noCollision();
            }
            var block = Registry.register(BuiltInRegistries.BLOCK, blockKey, new FestiveDecoration(properties, design));
            BLOCKS.put(design.id, block);
            var itemKey = ResourceKey.create(Registries.ITEM, Platform.id(design.id));
            var item = Registry.register(BuiltInRegistries.ITEM, itemKey,
                new BlockItem(block, new Item.Properties().setId(itemKey).useBlockDescriptionPrefix()));
            item.registerBlocks(Item.BY_BLOCK, item);
            CreativeModeTabEvents.modifyOutputEvent(tab).register(output -> output.accept(item));
        }
    }

    static FestiveDecoration block(String id) {
        return BLOCKS.get(id);
    }

    static Block[] blocks() {
        return BLOCKS.values().toArray(Block[]::new);
    }

    static int tint(BlockState state) {
        var color = state.getValue(FurnitureAppearance.COLOR);
        return color == FurnitureAppearance.Palette.ORIGINAL ? 0xffffffff : 0xff000000 | color.rgb;
    }

    int styleIndex(int index) {
        return design.styleIndex(index);
    }

    ${festiveCodec}

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, STYLE, FurnitureAppearance.COLOR);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        boolean wallMounted = design.mount != Mount.FLOOR;
        var facing = wallMounted ? context.getClickedFace() : context.getHorizontalDirection().getOpposite();
        if (!facing.getAxis().isHorizontal()) {
            return null;
        }
        var state = defaultBlockState().setValue(FACING, facing);
        return canSurvive(state, context.getLevel(), context.getClickedPos()) ? state : null;
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        var mount = design.mount;
        var face = mount == Mount.FLOOR ? Direction.UP : state.getValue(FACING);
        var support = pos.relative(face.getOpposite());
        var supportingState = level.getBlockState(support);
        if (supportingState.isFaceSturdy(level, support, face, SupportType.CENTER)) {
            return true;
        }
        return switch (mount) {
            case DOOR -> supportingState.getBlock() instanceof DoorBlock;
            case MANTEL -> supportingState.is(Fireplace.BLOCK);
            case GARLAND -> supportingState.is(VillaRailing.BLOCK) && switch (face) {
                case NORTH -> supportingState.getValue(BlockStateProperties.NORTH);
                case EAST -> supportingState.getValue(BlockStateProperties.EAST);
                case SOUTH -> supportingState.getValue(BlockStateProperties.SOUTH);
                case WEST -> supportingState.getValue(BlockStateProperties.WEST);
                default -> false;
            };
            case FLOOR -> false;
        };
    }

    @Override
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos,
                                     Direction direction, BlockPos neighbor, BlockState other, RandomSource random) {
        var support = design.mount == Mount.FLOOR ? Direction.DOWN : state.getValue(FACING).getOpposite();
        return direction == support && !canSurvive(state, level, pos) ? Blocks.AIR.defaultBlockState()
            : super.updateShape(state, level, ticks, pos, direction, neighbor, other, random);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return design.variant(state.getValue(STYLE)).shapes.get(state.getValue(FACING));
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return rotate(state, mirror.getRotation(state.getValue(FACING)));
    }

    private enum Mount {
        FLOOR, DOOR, MANTEL, GARLAND
    }

    private record Design(String id, Mount mount, SoundType sound, boolean solid, List<Variant> variants) {
        int styleIndex(int index) {
            return index < variants.size() ? index : 0;
        }

        Variant variant(int index) {
            return variants.get(styleIndex(index));
        }
    }

    private record Variant(Map<Direction, VoxelShape> shapes, int light) {
        Variant(VoxelShape outline, int light) {
            this(Shapes.rotateHorizontal(outline), light);
        }
    }
}
