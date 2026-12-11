package com.ninamc;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentTarget;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.StringUtil;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

final class ShopSign extends ShopFixture implements EntityBlock {
    static final String WALL = "shop_wall_sign";
    static final String PROJECTING = "shop_projecting_sign";
    static final String CHALKBOARD = "shop_chalkboard";
    static final String SCHOOL_BOARD = "xiaobuwan_school_chalkboard";
    static final String HANGING = "hospital_wayfinding_lightbox";
    static final String FASCIA = "street_fascia_sign";
    static final String ESTATE_SIGN = "estate_nameplate";
    static final String ESTATE_SIGN_PANEL = "estate_nameplate_panel";
    static final String IDENTITY_SIGN = "street_identity_sign";
    static final String IDENTITY_PANEL = "street_identity_panel";
    static final String FASCIA_PANEL = "street_fascia_panel";
    static final String CARTOUCHE = "street_cartouche_sign";
    static final String MENU_STAND = "street_menu_stand";
    static final String PRICE_CARD = "street_price_card";
    static final String EXHIBIT_LABEL = "museum_exhibit_label";
    static final String MUSEUM_GUIDE = "museum_guide_stand";
    static final String FIELD_BOARD = "field_lesson_board";
    static final String PLANT_LABEL = "field_plant_label";
    static final String UI = "nina_mc_mod.shop_sign.";
    static final int MAX_LINE_LENGTH = 36;
    private static final AttachmentType<Editing> EDITING = AttachmentRegistry.create(Platform.id("shop_sign_editing"));
    private static final StreamCodec<io.netty.buffer.ByteBuf, String> NETWORK_LINE = ByteBufCodecs.stringUtf8(MAX_LINE_LENGTH);
    private static final Content INITIAL_CONTENT = new Content("", "", "", "", true);
    private static final DataComponentType<Content> SIGN_TEXT = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE,
        Platform.id("shop_sign_text"), DataComponentType.<Content>builder().persistent(Content.CODEC)
            .networkSynchronized(ByteBufCodecs.fromCodec(Content.CODEC)).build());
    static BlockEntityType<Text> TYPE;

    ShopSign(Properties properties, ShopFixture.Design design) {
        super(properties, design);
    }

    static void register() {
        TYPE = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, Platform.id("shop_sign"),
            FabricBlockEntityTypeBuilder.create(Text::new, ShopFixture.block(WALL),
                ShopFixture.block(PROJECTING), ShopFixture.block(CHALKBOARD), ShopFixture.block(HANGING),
                ShopFixture.block(FASCIA), ShopFixture.block(CARTOUCHE), ShopFixture.block(MENU_STAND),
                ShopFixture.block(PRICE_CARD), ShopFixture.block(ESTATE_SIGN), ShopFixture.block(IDENTITY_SIGN),
                ShopFixture.block(SCHOOL_BOARD), ShopFixture.block(EXHIBIT_LABEL), ShopFixture.block(MUSEUM_GUIDE),
                ShopFixture.block(FIELD_BOARD), ShopFixture.block(PLANT_LABEL)).build());
        Platform.clientboundPlay().register(Open.TYPE, Open.CODEC);
        Platform.clientboundPlay().register(SchoolOpen.TYPE, SchoolOpen.CODEC);
        Platform.clientboundPlay().register(ExhibitOpen.TYPE, ExhibitOpen.CODEC);
        Platform.serverboundPlay().register(Apply.TYPE, Apply.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Apply.TYPE, (request, context) -> apply(context.player(), request));
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new Text(pos, state);
    }

    @Override
    protected InteractionResult useItemOn(ItemStack held, BlockState state, Level level, BlockPos pos,
                                          Player player, InteractionHand hand, BlockHitResult hit) {
        return hand == InteractionHand.MAIN_HAND ? useWithoutItem(state, level, pos, player, hit) : InteractionResult.PASS;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                               Player player, BlockHitResult hit) {
        if (player.isSpectator() || player.isShiftKeyDown()) {
            return InteractionResult.PASS;
        }
        boolean school = state.is(ShopFixture.block(SCHOOL_BOARD));
        boolean exhibit = switch (fixtureId()) {
            case EXHIBIT_LABEL, MUSEUM_GUIDE, FIELD_BOARD, PLANT_LABEL -> true;
            default -> false;
        };
        if (player instanceof ServerPlayer viewer && level instanceof ServerLevel world
            && canEdit(viewer, world, pos)
            && ServerPlayNetworking.canSend(viewer, school ? SchoolOpen.TYPE : exhibit ? ExhibitOpen.TYPE : Open.TYPE)) {
            var owner = schoolBoardOwner(world, pos, state);
            if (!canEdit(viewer, world, owner) || !(world.getBlockEntity(owner) instanceof Text sign)) {
                return InteractionResult.SUCCESS;
            }
            var token = UUID.randomUUID();
            var content = sign.content;
            ((AttachmentTarget) viewer).setAttached(EDITING, new Editing(world, sign, token, content));
            boolean filtered = viewer.isTextFilteringEnabled();
            var editor = new Open(token, content.first(filtered), content.second(filtered),
                state.is(ShopFixture.block(CHALKBOARD)), content.open(), !hospitalStyle(state).isEmpty());
            ServerPlayNetworking.send(viewer, school ? new SchoolOpen(editor) : exhibit ? new ExhibitOpen(editor) : editor);
        }
        return InteractionResult.SUCCESS;
    }

    static BlockPos schoolBoardOwner(BlockGetter level, BlockPos pos, BlockState state) {
        if (!state.is(ShopFixture.block(SCHOOL_BOARD)) || state.getValue(STYLE) != 0) {
            return pos;
        }
        var facing = state.getValue(BlockStateProperties.HORIZONTAL_FACING);
        var first = pos.relative(facing.getClockWise());
        var second = pos.relative(facing.getCounterClockWise());
        boolean firstIsCenter = isSchoolBoard(level.getBlockState(first), facing, 1);
        boolean secondIsCenter = isSchoolBoard(level.getBlockState(second), facing, 1);
        if (firstIsCenter == secondIsCenter) {
            return pos;
        }
        return firstIsCenter ? first : second;
    }

    static boolean isSchoolBoard(BlockState state, Direction facing, int style) {
        return state.is(ShopFixture.block(SCHOOL_BOARD)) && state.getValue(BlockStateProperties.HORIZONTAL_FACING) == facing
            && state.getValue(STYLE) == style;
    }

    static String hospitalStyle(BlockState state) {
        final FurnitureAppearance.Kind kind;
        if (state.is(ShopFixture.block(WALL))) {
            kind = FurnitureAppearance.Kind.SHOP_WALL_SIGN;
        } else if (state.is(ShopFixture.block(HANGING))) {
            return "hospital_hanging";
        } else if (state.is(ShopFixture.block(CHALKBOARD))) {
            kind = FurnitureAppearance.Kind.SHOP_CHALKBOARD;
        } else {
            return "";
        }
        var block = (ShopFixture) state.getBlock();
        var style = kind.styles.get(block.styleIndex(state.getValue(STYLE)));
        return style.startsWith("hospital_") ? style : "";
    }

    private static boolean canEdit(ServerPlayer player, ServerLevel world, BlockPos pos) {
        double reach = player.blockInteractionRange() + 0.5;
        return player.level() == world && !player.hasDisconnected() && player.isAlive() && !player.isSpectator()
            && player.getEyePosition().distanceToSqr(Vec3.atCenterOf(pos)) <= reach * reach
            && world.isLoaded(pos) && world.mayInteract(player, pos);
    }

    private static void apply(ServerPlayer viewer, Apply request) {
        var holder = (AttachmentTarget) viewer;
        var session = holder.getAttached(EDITING);
        if (session == null || !session.token.equals(request.token()) || !session.valid(viewer)) {
            return;
        }
        holder.removeAttached(EDITING);
        var world = session.world;
        var sign = session.sign;
        boolean open = !sign.getBlockState().is(ShopFixture.block(CHALKBOARD)) || request.open();
        viewer.getTextFilter().processMessageBundle(List.of(cleanLine(request.first()), cleanLine(request.second())))
            .thenAcceptAsync(lines -> {
                if (session.valid(viewer)) {
                    var first = lines.getFirst();
                    var second = lines.getLast();
                    sign.update(world, new Content(first.raw(), second.raw(), first.filteredOrEmpty(), second.filteredOrEmpty(), open));
                }
            }, world.getServer());
    }

    private static String cleanLine(String line) {
        return StringUtil.filterText(line).strip();
    }

    @Override
    protected ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state, boolean includeData) {
        var stack = super.getCloneItemStack(level, pos, state, includeData);
        if (includeData && level.getBlockEntity(pos) instanceof Text sign && !INITIAL_CONTENT.equals(sign.content)) {
            stack.set(SIGN_TEXT, sign.content);
        }
        return stack;
    }

    private record Editing(ServerLevel world, Text sign, UUID token, Content original) {
        boolean valid(ServerPlayer player) {
            var pos = sign.getBlockPos();
            return sign.content == original && canEdit(player, world, pos) && world.getBlockEntity(pos) == sign;
        }
    }

    record Content(String rawFirst, String rawSecond, String filteredFirst, String filteredSecond, boolean open) {
        private static final Codec<String> LINE = Codec.string(0, MAX_LINE_LENGTH);
        static final Codec<Content> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            LINE.fieldOf("first").forGetter(Content::rawFirst),
            LINE.fieldOf("second").forGetter(Content::rawSecond),
            LINE.fieldOf("filtered_first").forGetter(Content::filteredFirst),
            LINE.fieldOf("filtered_second").forGetter(Content::filteredSecond),
            Codec.BOOL.fieldOf("open").forGetter(Content::open)
        ).apply(instance, Content::new));

        String first(boolean filtered) {
            return filtered ? filteredFirst : rawFirst;
        }

        String second(boolean filtered) {
            return filtered ? filteredSecond : rawSecond;
        }
    }

    static final class Text extends BlockEntity {
        private static final String TAG = "shop_sign_text";
        private Content content = INITIAL_CONTENT;

        Text(BlockPos pos, BlockState state) {
            super(TYPE, pos, state);
        }

        Content content() {
            return content;
        }

        private void update(ServerLevel world, Content next) {
            content = next;
            setChanged();
            var state = getBlockState();
            world.sendBlockUpdated(getBlockPos(), state, state, UPDATE_CLIENTS);
        }

        @Override
        protected void loadAdditional(ValueInput input) {
            super.loadAdditional(input);
            var previous = content;
            content = input.read(TAG, Content.CODEC).orElse(INITIAL_CONTENT);
            var world = getLevel();
            var state = getBlockState();
            if (world != null && world.isClientSide() && state.is(ShopFixture.block(SCHOOL_BOARD)) && !previous.equals(content)) {
                world.sendBlockUpdated(getBlockPos(), state, state, UPDATE_CLIENTS);
            }
        }

        @Override
        protected void saveAdditional(ValueOutput output) {
            super.saveAdditional(output);
            if (!INITIAL_CONTENT.equals(content)) {
                output.store(TAG, Content.CODEC, content);
            }
        }

        @Override
        protected void applyImplicitComponents(DataComponentGetter components) {
            super.applyImplicitComponents(components);
            content = components.getOrDefault(SIGN_TEXT, INITIAL_CONTENT);
        }

        @Override
        protected void collectImplicitComponents(DataComponentMap.Builder components) {
            super.collectImplicitComponents(components);
            if (!INITIAL_CONTENT.equals(content)) {
                components.set(SIGN_TEXT, content);
            }
        }

        @Override
        public void removeComponentsFromTag(ValueOutput output) {
            super.removeComponentsFromTag(output);
            output.discard(TAG);
        }

        @Override
        public ClientboundBlockEntityDataPacket getUpdatePacket() {
            return ClientboundBlockEntityDataPacket.create(this);
        }

        @Override
        public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
            return saveCustomOnly(registries);
        }
    }

    record Open(UUID token, String first, String second, boolean chalkboard, boolean open, boolean hospital)
            implements CustomPacketPayload {
        static final Type<Open> TYPE = new Type<>(Platform.id("shop_sign_open"));
        static final StreamCodec<RegistryFriendlyByteBuf, Open> CODEC = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC, Open::token, NETWORK_LINE, Open::first, NETWORK_LINE, Open::second,
            ByteBufCodecs.BOOL, Open::chalkboard, ByteBufCodecs.BOOL, Open::open,
            ByteBufCodecs.BOOL, Open::hospital, Open::new);

        @Override
        public Type<Open> type() {
            return TYPE;
        }
    }

    record SchoolOpen(Open editor) implements CustomPacketPayload {
        static final Type<SchoolOpen> TYPE = new Type<>(Platform.id("school_board_open"));
        static final StreamCodec<RegistryFriendlyByteBuf, SchoolOpen> CODEC =
            Open.CODEC.map(SchoolOpen::new, SchoolOpen::editor);

        @Override
        public Type<SchoolOpen> type() {
            return TYPE;
        }
    }

    record ExhibitOpen(Open editor) implements CustomPacketPayload {
        static final Type<ExhibitOpen> TYPE = new Type<>(Platform.id("exhibit_label_open"));
        static final StreamCodec<RegistryFriendlyByteBuf, ExhibitOpen> CODEC =
            Open.CODEC.map(ExhibitOpen::new, ExhibitOpen::editor);

        @Override
        public Type<ExhibitOpen> type() {
            return TYPE;
        }
    }

    record Apply(UUID token, String first, String second, boolean open) implements CustomPacketPayload {
        static final Type<Apply> TYPE = new Type<>(Platform.id("shop_sign_apply"));
        static final StreamCodec<RegistryFriendlyByteBuf, Apply> CODEC = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC, Apply::token, NETWORK_LINE, Apply::first, NETWORK_LINE, Apply::second,
            ByteBufCodecs.BOOL, Apply::open, Apply::new);

        @Override
        public Type<Apply> type() {
            return TYPE;
        }
    }
}
