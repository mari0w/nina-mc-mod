package com.ninamc;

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
import net.minecraft.util.RandomSource;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.CompoundContainer;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

final class KitchenCabinet extends HorizontalDirectionalBlock implements EntityBlock {
    ${kitchenCabinetCodecField}
    private static final String ID = "kitchen_cabinet";
    private static final int UPDATE_APPEARANCE = UPDATE_CLIENTS | UPDATE_KNOWN_SHAPE;
    private static final Component DOUBLE_TITLE = Component.translatable("container.nina_mc_mod.double_kitchen_cabinet");
    private static final Map<Direction, VoxelShape> SHAPES = Shapes.rotateHorizontal(box(0, 0, 0.3, 16, 16, 16));
    static final KitchenCabinet BLOCK = create();
    private static final BlockEntityType<CabinetContents> CONTENTS = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE,
        Platform.id(ID), FabricBlockEntityTypeBuilder.create(CabinetContents::new, BLOCK).build());

    private KitchenCabinet(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(ChestBlock.TYPE, ChestType.SINGLE)
            .setValue(FurnitureAppearance.Kind.KITCHEN_CABINET.style, 0)
            .setValue(FurnitureAppearance.COLOR, FurnitureAppearance.Palette.ORIGINAL));
    }

    private static KitchenCabinet create() {
        var key = ResourceKey.create(Registries.BLOCK, Platform.id(ID));
        return Registry.register(BuiltInRegistries.BLOCK, key, new KitchenCabinet(
            Properties.of().setId(key).strength(2.5F).noOcclusion().sound(SoundType.WOOD)
                .pushReaction(PushReaction.${christmasTreePushReaction})));
    }

    static void register() {
        var key = ResourceKey.create(Registries.ITEM, Platform.id(ID));
        var item = new BlockItem(BLOCK, new Item.Properties().setId(key).useBlockDescriptionPrefix());
        Registry.register(BuiltInRegistries.ITEM, key, item);
        item.registerBlocks(Item.BY_BLOCK, item);
    }

    ${blockCodec}

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, ChestBlock.TYPE, FurnitureAppearance.Kind.KITCHEN_CABINET.style, FurnitureAppearance.COLOR);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        if (level instanceof ServerLevel world && placer instanceof Player player) {
            joinNeighbor(world, pos, state, player);
        }
    }

    private static BlockState joinNeighbor(ServerLevel level, BlockPos pos, BlockState state, Player player) {
        if (state.getValue(ChestBlock.TYPE) != ChestType.SINGLE || !level.mayInteract(player, pos)) {
            return state;
        }
        for (ChestType type : new ChestType[] {ChestType.LEFT, ChestType.RIGHT}) {
            var joined = state.setValue(ChestBlock.TYPE, type);
            var neighbor = ChestBlock.getConnectedBlockPos(pos, joined);
            if (level.isLoaded(neighbor) && level.mayInteract(player, neighbor)
                && level.getBlockState(neighbor) == state) {
                level.setBlock(neighbor, state.setValue(ChestBlock.TYPE, type.getOpposite()), UPDATE_APPEARANCE);
                level.setBlock(pos, joined, UPDATE_APPEARANCE);
                return joined;
            }
        }
        return state;
    }

    @Override
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess tickAccess, BlockPos pos,
                                     Direction from, BlockPos neighborPos, BlockState neighbor, RandomSource random) {
        var type = state.getValue(ChestBlock.TYPE);
        if (type != ChestType.SINGLE && from == ChestBlock.getConnectedDirection(state) && !matchesPartner(state, neighbor)) {
            return state.setValue(ChestBlock.TYPE, ChestType.SINGLE);
        }
        return super.updateShape(state, level, tickAccess, pos, from, neighborPos, neighbor, random);
    }

    private static boolean matchesPartner(BlockState state, BlockState neighbor) {
        return neighbor.is(BLOCK) && neighbor.getValue(FACING) == state.getValue(FACING)
            && neighbor.getValue(ChestBlock.TYPE) == state.getValue(ChestBlock.TYPE).getOpposite();
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        var facing = rotate(state, mirror.getRotation(state.getValue(FACING)));
        return mirror == Mirror.NONE ? facing : facing.setValue(ChestBlock.TYPE, state.getValue(ChestBlock.TYPE).getOpposite());
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES.get(state.getValue(FACING));
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new CabinetContents(pos, state);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level instanceof ServerLevel world) {
            // Cabinets saved before pairing was added can join when a player first opens them.
            var opened = player.isSpectator() ? state : joinNeighbor(world, pos, state, player);
            var menu = getMenuProvider(opened, level, pos);
            if (menu != null) {
                player.openMenu(menu);
            }
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    protected MenuProvider getMenuProvider(BlockState state, Level level, BlockPos pos) {
        if (!(level.getBlockEntity(pos) instanceof CabinetContents cabinet)) {
            return null;
        }
        if (state.getValue(ChestBlock.TYPE) == ChestType.SINGLE) {
            return cabinet;
        }
        var partnerPos = ChestBlock.getConnectedBlockPos(pos, state);
        if (!level.isLoaded(partnerPos) || !matchesPartner(state, level.getBlockState(partnerPos))
            || !(level.getBlockEntity(partnerPos) instanceof CabinetContents partner)) {
            return null;
        }
        boolean first = state.getValue(ChestBlock.TYPE) == ChestType.RIGHT;
        var both = first ? new CompoundContainer(cabinet, partner) : new CompoundContainer(partner, cabinet);
        return new SimpleMenuProvider((id, inventory, player) ->
            cabinet.canOpen(player) && partner.canOpen(player) ? ChestMenu.sixRows(id, inventory, both) : null,
            DOUBLE_TITLE);
    }

    static void changeAppearance(ServerLevel level, Player player, BlockPos pos, BlockState state,
                                 int style, FurnitureAppearance.Palette palette) {
        var property = FurnitureAppearance.Kind.KITCHEN_CABINET.style;
        if (state.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
            var otherPos = ChestBlock.getConnectedBlockPos(pos, state);
            if (!level.isLoaded(otherPos) || !level.mayInteract(player, otherPos)) {
                return;
            }
            var other = level.getBlockState(otherPos);
            if (!matchesPartner(state, other)) {
                return;
            }
            level.setBlock(otherPos, other.setValue(property, style).setValue(FurnitureAppearance.COLOR, palette),
                UPDATE_APPEARANCE);
        }
        level.setBlock(pos, state.setValue(property, style).setValue(FurnitureAppearance.COLOR, palette), UPDATE_APPEARANCE);
    }

    private static final class CabinetContents extends BaseContainerBlockEntity {
        private static final int SIZE = 27;
        private NonNullList<ItemStack> items = NonNullList.withSize(SIZE, ItemStack.EMPTY);

        private CabinetContents(BlockPos pos, BlockState state) {
            super(CONTENTS, pos, state);
        }

        @Override
        protected Component getDefaultName() {
            return Component.translatable(BLOCK.getDescriptionId());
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
            return ChestMenu.threeRows(id, inventory, this);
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
    }
}
