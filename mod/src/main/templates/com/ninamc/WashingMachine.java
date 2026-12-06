package com.ninamc;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.${identifier};
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

final class WashingMachine extends HorizontalDirectionalBlock implements EntityBlock {
    ${washingMachineCodecField}
    private static final FurnitureAppearance.Kind KIND = FurnitureAppearance.Kind.WASHING_MACHINE;
    static final EnumProperty<Cycle> CYCLE = EnumProperty.create("cycle", Cycle.class);
    private static final List<Program> PROGRAMS = List.of(${washingMachinePrograms});
    private static final int PHASE_TICKS = 80;
    private static final String LABEL = "nina_mc_mod.furniture.washing_machine.";
    private static final Map<Direction, VoxelShape> SHAPES = Shapes.rotateHorizontal(box(0.7, 0, 0.2, 15.3, 15.3, 15.5));
    static final WashingMachine BLOCK = create();
    static final BlockEntityType<WashingMachineLoad> LOAD_TYPE = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE,
        Platform.id("washing_machine"), FabricBlockEntityTypeBuilder.create(WashingMachineLoad::new, BLOCK).build());

    private WashingMachine(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(KIND.style, 0)
            .setValue(FurnitureAppearance.COLOR, FurnitureAppearance.Palette.ORIGINAL).setValue(CYCLE, Cycle.IDLE));
    }

    private static WashingMachine create() {
        var key = ResourceKey.create(Registries.BLOCK, Platform.id("washing_machine"));
        return Registry.register(BuiltInRegistries.BLOCK, key, new WashingMachine(Properties.of().setId(key)
            .strength(2.0F).noOcclusion().sound(SoundType.METAL).pushReaction(PushReaction.${christmasTreePushReaction})));
    }

    static void register() {
        var key = ResourceKey.create(Registries.ITEM, Platform.id("washing_machine"));
        var item = new BlockItem(BLOCK, new Item.Properties().setId(key).useBlockDescriptionPrefix());
        Registry.register(BuiltInRegistries.ITEM, key, item);
        item.registerBlocks(Item.BY_BLOCK, item);
        var tab = ResourceKey.create(Registries.CREATIVE_MODE_TAB, ${identifier}.withDefaultNamespace("functional_blocks"));
        CreativeModeTabEvents.modifyOutputEvent(tab).register(output -> output.accept(item));
    }

    ${blockCodec}

    @Override
    public WashingMachineLoad newBlockEntity(BlockPos pos, BlockState state) {
        return new WashingMachineLoad(pos, state);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, KIND.style, FurnitureAppearance.COLOR, CYCLE);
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
        return state.setValue(FACING, mirror.mirror(state.getValue(FACING)));
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES.get(state.getValue(FACING));
    }

    static Component programName(int style) {
        return Component.translatable(LABEL + "program." + PROGRAMS.get(style).name().toLowerCase(Locale.ROOT));
    }

    static void applyAppearance(ServerLevel level, ServerPlayer player, BlockPos pos, BlockState state, int style,
                                FurnitureAppearance.Palette palette) {
        if (state.getValue(CYCLE) != Cycle.IDLE && state.getValue(KIND.style) != style) {
            player.sendSystemMessage(Component.translatable(LABEL + "wait"));
            return;
        }
        level.setBlock(pos, state.setValue(KIND.style, style).setValue(FurnitureAppearance.COLOR, palette), UPDATE_CLIENTS);
    }

    @Override
    protected InteractionResult useItemOn(ItemStack held, BlockState state, Level level, BlockPos pos,
                                           Player player, InteractionHand hand, BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        if (held.isEmpty()) {
            return InteractionResult.TRY_WITH_EMPTY_HAND;
        }
        return program(state).accepts(held) ? use(state, level, pos, player, held) : InteractionResult.PASS;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        return player.getMainHandItem().isEmpty() ? use(state, level, pos, player, ItemStack.EMPTY) : InteractionResult.PASS;
    }

    private InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, ItemStack held) {
        if (player.isSpectator() || player.isShiftKeyDown()) {
            return InteractionResult.PASS;
        }
        if (level instanceof ServerLevel world && player instanceof ServerPlayer viewer && world.mayInteract(viewer, pos)
            && world.getBlockEntity(pos) instanceof WashingMachineLoad load) {
            if (state.getValue(CYCLE) != Cycle.IDLE) {
                return InteractionResult.CONSUME;
            }
            if (load.hasItem()) {
                if (held.isEmpty()) {
                    var result = load.take();
                    viewer.getInventory().add(result);
                    if (!result.isEmpty()) {
                        popResource(world, pos.above(), result);
                    }
                } else {
                    viewer.sendSystemMessage(Component.translatable(LABEL + "unload"));
                }
            } else {
                if (!held.isEmpty()) {
                    load.set(held.copyWithCount(1));
                    held.consume(1, viewer);
                }
                begin(world, pos, state, program(state).first);
            }
        }
        return InteractionResult.SUCCESS;
    }

    private static Program program(BlockState state) {
        return PROGRAMS.get(state.getValue(KIND.style));
    }

    private void begin(ServerLevel level, BlockPos pos, BlockState state, Cycle cycle) {
        level.setBlock(pos, state.setValue(CYCLE, cycle), UPDATE_CLIENTS);
        level.scheduleTick(pos, this, PHASE_TICKS);
        level.playSound(null, pos, cycle == Cycle.DRYING ? SoundEvents.COPPER_BULB_TURN_ON
            : SoundEvents.BUBBLE_COLUMN_WHIRLPOOL_AMBIENT, SoundSource.BLOCKS, 0.35F, 1.05F);
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        var cycle = state.getValue(CYCLE);
        if (cycle == Cycle.IDLE) {
            return;
        }
        if (cycle == Cycle.WASH_THEN_DRY) {
            begin(level, pos, state, Cycle.DRYING);
            return;
        }
        if (level.getBlockEntity(pos) instanceof WashingMachineLoad load && load.hasItem()) {
            load.set(program(state).finish(load.take()));
        }
        level.setBlock(pos, state.setValue(CYCLE, Cycle.IDLE), UPDATE_CLIENTS);
        level.playSound(null, pos, SoundEvents.COPPER_BULB_TURN_OFF, SoundSource.BLOCKS, 0.35F, 1.15F);
    }

    private enum Program {
        WASH(Cycle.WASHING), DRY(Cycle.DRYING), COMBO(Cycle.WASH_THEN_DRY);

        private final Cycle first;

        Program(Cycle first) {
            this.first = first;
        }

        boolean accepts(ItemStack stack) {
            return this != WASH && stack.is(Items.WET_SPONGE)
                || this != DRY && stack.is(ItemTags.CAULDRON_CAN_REMOVE_DYE) && stack.has(DataComponents.DYED_COLOR);
        }

        ItemStack finish(ItemStack stack) {
            if (!accepts(stack)) {
                return stack;
            }
            if (stack.is(Items.WET_SPONGE)) {
                return stack.transmuteCopy(Items.SPONGE);
            }
            stack.remove(DataComponents.DYED_COLOR);
            return stack;
        }
    }

    enum Cycle implements StringRepresentable {
        IDLE, WASHING, WASH_THEN_DRY, DRYING;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }
}
