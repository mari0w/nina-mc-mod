package com.ninamc;

import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RespawnAnchorBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

final class XiaobaiBed extends HorizontalDirectionalBlock {
    ${xiaobaiBedCodecField}
    private static final double PAD_HEIGHT = 2.35;
    private static final double RIM_HEIGHT = 3.86;
    private static final VoxelShape PAD = Shapes.or(
        box(0.29, 0, 2.74, 15.71, PAD_HEIGHT, 13.26),
        box(2.74, 0, 0.29, 13.26, PAD_HEIGHT, 15.71));
    private static final Map<Direction, VoxelShape> OUTLINES = Shapes.rotateHorizontal(Shapes.or(PAD,
        box(0.48, PAD_HEIGHT, 3.0, 2.08, RIM_HEIGHT, 13.25),
        box(13.92, PAD_HEIGHT, 3.0, 15.52, RIM_HEIGHT, 13.25),
        box(2.75, PAD_HEIGHT, 13.25, 13.25, RIM_HEIGHT, 15.52),
        box(4.0, PAD_HEIGHT, 0.29, 12.0, 2.45, 1.85)));
    static final XiaobaiBed BLOCK = registerBlock();

    private XiaobaiBed(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    private static XiaobaiBed registerBlock() {
        var id = Platform.id("xiaobai_bed");
        var blockKey = ResourceKey.create(Registries.BLOCK, id);
        var block = new XiaobaiBed(Properties.of().strength(0.8F).noOcclusion().sound(SoundType.WOOL).setId(blockKey));
        return Registry.register(BuiltInRegistries.BLOCK, blockKey, block);
    }

    static void register() {
        var key = ResourceKey.create(Registries.ITEM, Platform.id("xiaobai_bed"));
        var item = new BlockItem(BLOCK, new Item.Properties().setId(key).useBlockDescriptionPrefix());
        Registry.register(BuiltInRegistries.ITEM, key, item);
        item.registerBlocks(Item.BY_BLOCK, item);
    }

    static Vec3 cushion(BlockPos pos) {
        return Vec3.atBottomCenterOf(pos).add(0, PAD_HEIGHT / 16.0, 0);
    }

    static float facing(BlockState state) {
        return state.getValue(FACING).toYRot();
    }

    static BlockPos opening(BlockPos pos, BlockState state) {
        return pos.relative(state.getValue(FACING));
    }

    static TeleportTransition findRespawn(ServerPlayer player, TeleportTransition.PostTeleportTransition post) {
        var config = player.getRespawnConfig();
        if (config == null || !(player.level() instanceof ServerLevel current)) {
            return null;
        }
        var location = ${dogBedRespawnData};
        ServerLevel level = current.getServer().getLevel(location.dimension());
        BlockPos pos = location.pos();
        if (level == null || !level.getWorldBorder().isWithinBounds(pos)) {
            return null;
        }
        BlockState state = level.getBlockState(pos);
        if (!state.is(BLOCK)) {
            return null;
        }
        return RespawnAnchorBlock.findStandUpPosition(player.getType(), level, pos)
            .filter(level.getWorldBorder()::isWithinBounds)
            .map(feet -> new TeleportTransition(level, feet, Vec3.ZERO, facing(state), 0.0F, post))
            .orElse(null);
    }

    ${xiaobaiBedCodecMethod}

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return OUTLINES.get(state.getValue(FACING));
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return PAD;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                               Player player, BlockHitResult hit) {
        if (player.isSpectator()) {
            return InteractionResult.PASS;
        }
        if (player instanceof ServerPlayer resident && level instanceof ServerLevel world) {
            resident.setRespawnPosition(${dogBedRespawnConfig}, true);
            if (world.dimension() == Level.OVERWORLD && player.mayBuild() && world.mayInteract(player, pos)) {
                boolean movingHome = player.isShiftKeyDown() && player.getMainHandItem().isEmpty()
                    && player.getOffhandItem().isEmpty();
                XiaobaiCompanion.chooseHome(resident, world, pos, movingHome);
            }
        }
        return InteractionResult.SUCCESS;
    }
}
