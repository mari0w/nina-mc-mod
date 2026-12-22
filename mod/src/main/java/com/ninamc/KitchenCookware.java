package com.ninamc;

import java.util.EnumMap;
import java.util.Map;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

final class KitchenCookware extends HorizontalDirectionalBlock implements EntityBlock {
    static final IntegerProperty STAGE = IntegerProperty.create("stage", 0, 3);
    private static final int EMPTY = 0;
    private static final int LOADED = 1;
    private static final int HEATING = 2;
    private static final int READY = 3;
    private static final String LABEL = "nina_mc_mod.kitchen.";
    private static final Map<KitchenRecipes.Kind, KitchenCookware> BLOCKS = new EnumMap<>(KitchenRecipes.Kind.class);
    static BlockEntityType<CookingBatch> TYPE;
    final KitchenRecipes.Kind kind;
    private final Map<Direction, VoxelShape> shapes;

    private KitchenCookware(Properties props, KitchenRecipes.Kind kind) {
        super(props);
        this.kind = kind;
        this.shapes = Shapes.rotateHorizontal(switch (kind) {
            case PAN -> Shapes.or(box(2, 0, 2, 13, 2.5, 14), box(11, 1, 6, 16, 2.5, 10));
            case WOK -> Shapes.or(box(2, 0, 2, 14, 5, 14), box(13, 2.5, 6, 16, 4.5, 10));
            case STEAMER -> box(2, 0, 2, 14, 8, 14);
            case SOUP -> Shapes.or(box(2, 0, 2, 14, 8, 14), box(0, 4, 5, 16, 6, 11));
        });
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(STAGE, EMPTY));
    }

    static void register() {
        var tab = ResourceKey.create(Registries.CREATIVE_MODE_TAB, Platform.minecraftId("functional_blocks"));
        for (var kind : KitchenRecipes.Kind.values()) {
            String id = "kitchen_" + kind.key;
            var key = ResourceKey.create(Registries.BLOCK, Platform.id(id));
            var block = Registry.register(BuiltInRegistries.BLOCK, key, new KitchenCookware(Properties.of()
                .setId(key).strength(1.2F).noOcclusion().sound(SoundType.METAL).pushReaction(PushReaction.IMMOVEABLE), kind));
            BLOCKS.put(kind, block);
            var itemKey = ResourceKey.create(Registries.ITEM, Platform.id(id));
            var item = new BlockItem(block, new Item.Properties().setId(itemKey).useBlockDescriptionPrefix());
            Registry.register(BuiltInRegistries.ITEM, itemKey, item);
            item.registerBlocks(Item.BY_BLOCK, item);
            CreativeModeTabEvents.modifyOutputEvent(tab).register(output -> output.accept(item));
        }
        TYPE = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, Platform.id("kitchen_cookware"),
            FabricBlockEntityTypeBuilder.create(CookingBatch::new, BLOCKS.values().toArray(Block[]::new)).build());
    }

    @Override
    public CookingBatch newBlockEntity(BlockPos pos, BlockState state) {
        return new CookingBatch(pos, state);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, STAGE);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        var state = defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
        return canSurvive(state, context.getLevel(), context.getClickedPos()) ? state : null;
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader world, BlockPos pos) {
        var below = world.getBlockState(pos.below());
        return isHeatSource(below) || below.isFaceSturdy(world, pos.below(), Direction.UP);
    }

    @Override
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos,
                                     Direction direction, BlockPos neighborPos, BlockState neighbor, RandomSource random) {
        return direction == Direction.DOWN && !canSurvive(state, level, pos) ? Blocks.AIR.defaultBlockState()
            : super.updateShape(state, level, ticks, pos, direction, neighborPos, neighbor, random);
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.setValue(FACING, mirror.mirror(state.getValue(FACING)));
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shapes.get(state.getValue(FACING));
    }

    private static boolean isHeatSource(BlockState below) {
        return below.is(KitchenAppliance.COOKTOP) || below.is(Blocks.CAMPFIRE) || below.is(Blocks.SOUL_CAMPFIRE)
            || below.is(Blocks.FURNACE) || below.is(Blocks.SMOKER);
    }

    private static boolean heated(ServerLevel world, BlockPos pos) {
        var below = world.getBlockState(pos.below());
        return isHeatSource(below) && below.hasProperty(BlockStateProperties.LIT) && below.getValue(BlockStateProperties.LIT);
    }

    private void phase(ServerLevel world, BlockPos pos, BlockState state, int stage) {
        if (state.getValue(STAGE) != stage) {
            world.setBlock(pos, state.setValue(STAGE, stage), UPDATE_CLIENTS);
        }
    }

    @Override
    protected InteractionResult useItemOn(ItemStack held, BlockState state, Level level, BlockPos pos,
                                          Player player, InteractionHand hand, BlockHitResult hit) {
        if (held.isEmpty()) {
            return InteractionResult.TRY_WITH_EMPTY_HAND;
        }
        if (hand != InteractionHand.MAIN_HAND || player.isSpectator() || player.isShiftKeyDown()) {
            return InteractionResult.PASS;
        }
        return interact(state, level, pos, player, held);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hit) {
        if (!player.getMainHandItem().isEmpty() || player.isSpectator()) {
            return InteractionResult.PASS;
        }
        return interact(state, level, pos, player, ItemStack.EMPTY);
    }

    private InteractionResult interact(BlockState state, Level level, BlockPos pos, Player player, ItemStack held) {
        if (!(level instanceof ServerLevel world) || !(player instanceof ServerPlayer viewer)) {
            return InteractionResult.SUCCESS;
        }
        if (!world.mayInteract(viewer, pos) || !viewer.getAbilities().mayBuild
            || !(world.getBlockEntity(pos) instanceof CookingBatch batch)) {
            return InteractionResult.FAIL;
        }
        if (held.is(KitchenItems.item("cookbook"))) {
            guide(viewer);
            return InteractionResult.SUCCESS;
        }
        if (viewer.isShiftKeyDown() && held.isEmpty()) {
            batch.cancel(world, pos, viewer);
            phase(world, pos, state, EMPTY);
            tell(viewer, "cancelled");
            return InteractionResult.SUCCESS;
        }
        var recipe = batch.recipe();
        if (recipe != null) {
            if (!batch.ready()) {
                world.scheduleTick(pos, this, 20);
                if (!heated(world, pos)) {
                    tell(viewer, "paused");
                } else {
                    tell(viewer, "cooking", KitchenItems.name(recipe.key()), (batch.remainingTicks() + 19) / 20);
                }
                return InteractionResult.SUCCESS;
            }
            var serving = KitchenItems.serving(recipe.serving());
            if (!held.is(serving)) {
                tell(viewer, "ready", KitchenItems.name(recipe.key()), new ItemStack(serving).getHoverName());
                return InteractionResult.SUCCESS;
            }
            held.consume(1, viewer);
            batch.serve(world, pos, viewer);
            KitchenItems.give(world, pos, viewer, new ItemStack(KitchenItems.item(recipe.key())));
            phase(world, pos, state, EMPTY);
            world.playSound(null, pos, SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.BLOCKS, 0.5F, 1.1F);
            tell(viewer, "served", KitchenItems.name(recipe.key()));
            return InteractionResult.SUCCESS;
        }
        if (held.isEmpty() || held.is(KitchenItems.item("spatula")) || held.is(KitchenItems.item("ladle"))) {
            var match = KitchenRecipes.exact(kind, batch.counts());
            if (match == null) {
                var possible = KitchenRecipes.possible(kind, batch.counts());
                if (batch.empty()) {
                    tell(viewer, "empty");
                } else if (possible.isEmpty()) {
                    tell(viewer, "unknown");
                } else {
                    viewer.sendOverlayMessage(Component.translatable(LABEL + "missing", KitchenItems.name(possible.getFirst().key()),
                        missing(possible.getFirst(), batch.counts())));
                }
            } else if (!heated(world, pos)) {
                tell(viewer, "heat");
            } else {
                batch.start(match);
                phase(world, pos, state, HEATING);
                world.scheduleTick(pos, this, 20);
                world.playSound(null, pos, SoundEvents.BUBBLE_COLUMN_WHIRLPOOL_AMBIENT, SoundSource.BLOCKS, 0.35F, 1.3F);
                tell(viewer, "cooking", KitchenItems.name(match.key()), match.seconds());
            }
            return InteractionResult.SUCCESS;
        }
        if (batch.add(kind, held, viewer)) {
            phase(world, pos, state, LOADED);
            var match = KitchenRecipes.exact(kind, batch.counts());
            if (match != null) {
                tell(viewer, "complete", KitchenItems.name(match.key()));
            } else {
                var possible = KitchenRecipes.possible(kind, batch.counts());
                viewer.sendOverlayMessage(Component.translatable(LABEL + "missing", KitchenItems.name(possible.getFirst().key()),
                    missing(possible.getFirst(), batch.counts())));
            }
            world.playSound(null, pos, SoundEvents.WOODEN_BUTTON_CLICK_ON, SoundSource.BLOCKS, 0.35F, 1.15F);
        } else {
            tell(viewer, "reject");
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    protected void tick(BlockState state, ServerLevel world, BlockPos pos, RandomSource random) {
        if (!(world.getBlockEntity(pos) instanceof CookingBatch batch)) {
            phase(world, pos, state, EMPTY);
            return;
        }
        if (batch.recipe() == null) {
            phase(world, pos, state, batch.empty() ? EMPTY : LOADED);
            return;
        }
        if (!batch.ready() && heated(world, pos)) {
            batch.advance();
            world.sendParticles(ParticleTypes.CLOUD, pos.getX() + 0.5, pos.getY() + 0.6, pos.getZ() + 0.5,
                3, 0.12, 0.05, 0.12, 0.015);
        }
        if (batch.ready()) {
            phase(world, pos, state, READY);
            world.playSound(null, pos, SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.BLOCKS, 0.4F, 1.35F);
        } else {
            world.scheduleTick(pos, this, 20);
        }
    }

    private void guide(ServerPlayer player) {
        player.sendSystemMessage(Component.translatable(LABEL + "guide", getName()));
        for (var recipe : KitchenRecipes.forKind(kind)) {
            player.sendSystemMessage(Component.translatable(LABEL + "recipe", KitchenItems.name(recipe.key()),
                missing(recipe, Map.of()), recipe.seconds(), new ItemStack(KitchenItems.serving(recipe.serving())).getHoverName()));
        }
        player.sendSystemMessage(Component.translatable(LABEL + "guide_end"));
    }

    private static MutableComponent missing(KitchenRecipes.Recipe recipe, Map<String, Integer> current) {
        MutableComponent result = Component.literal("");
        boolean first = true;
        for (var ingredient : recipe.ingredients().entrySet()) {
            int remaining = ingredient.getValue() - current.getOrDefault(ingredient.getKey(), 0);
            if (remaining > 0) {
                if (!first) {
                    result.append(" · ");
                }
                result.append(KitchenItems.name(ingredient.getKey())).append(" ×" + remaining);
                first = false;
            }
        }
        return result;
    }

    private static void tell(ServerPlayer player, String key, Object... arguments) {
        player.sendOverlayMessage(Component.translatable(LABEL + key, arguments));
    }
}
