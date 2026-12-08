package com.ninamc;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentTarget;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.Vec3;

final class FurnitureAppearance {
    static final EnumProperty<Palette> COLOR = EnumProperty.create("color", Palette.class);
    private static final AttachmentType<Editing> EDITING =
        AttachmentRegistry.create(Platform.id("furniture_editing"));
    private static final Codec<Map<String, Preference>> PREFERENCES_CODEC =
        Codec.unboundedMap(Codec.STRING, Preference.CODEC);
    private static final AttachmentType<Map<String, Preference>> PREFERENCES =
        AttachmentRegistry.create(Platform.id("furniture_appearance_preferences"), builder -> builder
            .persistent(PREFERENCES_CODEC).copyOnDeath()
            .syncWith(ByteBufCodecs.fromCodec(PREFERENCES_CODEC), AttachmentSyncPredicate.targetOnly()));

    static void register() {
        Platform.clientboundPlay().register(Open.TYPE, Open.CODEC);
        Platform.serverboundPlay().register(Request.TYPE, Request.CODEC);
        Platform.serverboundPlay().register(EntityRequest.TYPE, EntityRequest.CODEC);
        Platform.serverboundPlay().register(Apply.TYPE, Apply.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Request.TYPE, (request, context) ->
            open(context.player(), request.pos()));
        ServerPlayNetworking.registerGlobalReceiver(EntityRequest.TYPE, (request, context) -> {
            var player = context.player();
            var entity = player.level().getEntity(request.entityId());
            if (entity instanceof BabyStroller stroller) {
                openStroller(player, stroller);
            } else if (entity instanceof HospitalDoctor doctor) {
                openDoctor(player, doctor);
            } else if (entity instanceof GardenSwing swing) {
                openSwing(player, swing);
            } else if (entity instanceof RockingChair chair) {
                openRockingChair(player, chair);
            } else if (entity instanceof NurseryBed bed) {
                openNurseryBed(player, bed);
            } else if (entity instanceof PlaygroundSlide slide) {
                openSlide(player, slide);
            } else if (entity instanceof OfficeChair chair) {
                openOfficeChair(player, chair);
            } else if (entity instanceof HospitalTransport transport) {
                openHospitalTransport(player, transport);
            }
        });
        ServerPlayNetworking.registerGlobalReceiver(Apply.TYPE, (request, context) ->
            apply(context.player(), request));

        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (hand != InteractionHand.MAIN_HAND || !player.isShiftKeyDown() || player.isSpectator()
                || Kind.of(level.getBlockState(hit.getBlockPos())) == null) {
                return InteractionResult.PASS;
            }
            if (player instanceof ServerPlayer serverPlayer) {
                open(serverPlayer, hit.getBlockPos());
            }
            return InteractionResult.SUCCESS;
        });
    }

    static BlockState placementAppearance(BlockState state, BlockPlaceContext context) {
        if (state == null || !state.hasProperty(COLOR)) {
            return state;
        }
        var kind = Kind.of(state);
        if (kind == null) {
            return state;
        }

        var appearance = placementProperties(context, kind);
        var style = appearance.get(kind.style);
        var palette = appearance.get(COLOR);
        if (style != null) {
            state = state.setValue(kind.style, style);
        }
        return palette == null ? state : state.setValue(COLOR, palette);
    }

    static BlockItemStateProperties placementProperties(UseOnContext context, Kind kind) {
        var component = context.getItemInHand().getOrDefault(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY);
        if (context.getPlayer() == null || component.get(kind.style) != null || component.get(COLOR) != null) {
            return component;
        }

        var preferences = ((AttachmentTarget) context.getPlayer()).getAttached(PREFERENCES);
        var preference = preferences == null ? null : preferences.get(kind.id);
        if (preference == null) {
            return component;
        }
        int style = kind.styles.indexOf(preference.style);
        var palette = Palette.byId(preference.color);
        if (style >= 0) {
            component = component.with(kind.style, style);
        }
        return palette == null ? component : component.with(COLOR, palette);
    }

    static void rememberApplied(ServerPlayer player, Kind kind, BlockPos pos, int style, Palette palette) {
        var applied = player.level().getBlockState(pos);
        if (!applied.is(kind.block()) || applied.getValue(kind.style) != style || applied.getValue(COLOR) != palette) {
            return;
        }
        remember(player, kind, style, palette);
    }

    private static void remember(ServerPlayer player, Kind kind, int style, Palette palette) {
        var owner = (AttachmentTarget) player;
        var previous = owner.getAttached(PREFERENCES);
        var preference = new Preference(kind.styles.get(style), palette.id);
        if (previous != null && preference.equals(previous.get(kind.id))) {
            return;
        }
        var updated = previous == null ? new HashMap<String, Preference>() : new HashMap<>(previous);
        updated.put(kind.id, preference);
        owner.setAttached(PREFERENCES, Map.copyOf(updated));
    }

    private static void open(ServerPlayer player, BlockPos hit) {
        var level = (ServerLevel) player.level();
        if (!canEdit(player, level, hit)
            || !ServerPlayNetworking.canSend(player, Open.TYPE)) {
            return;
        }
        var state = level.getBlockState(hit);
        var kind = Kind.of(state);
        if (kind == null) {
            return;
        }
        var pos = hit;
        DiningTable.Layout table = null;
        ModernSofa.Layout sofa = null;
        if (kind == Kind.DINING_TABLE) {
            table = DiningTable.findLayout(level, hit, state);
            if (table == null || !DiningTable.canEdit(player, level, table)) {
                return;
            }
            pos = table.root();
        } else if (kind == Kind.MODERN_SOFA) {
            sofa = ModernSofa.findLayout(level, hit, state);
            if (sofa == null || !ModernSofa.canEdit(player, level, sofa)) {
                return;
            }
            pos = sofa.root();
        } else if (kind == Kind.CHRISTMAS_TREE) {
            pos = ChristmasTree.root(hit, state);
        } else if (kind == Kind.SHOWER) {
            pos = Shower.root(hit, state);
        } else if (kind == Kind.FURNITURE_BED) {
            pos = FurnitureBed.root(hit, state);
            if (!FurnitureBed.complete(level, pos)) {
                return;
            }
        } else if (kind == Kind.TELEVISION) {
            pos = Television.root(hit, state);
            if (!level.isLoaded(pos) || !Television.canEdit(level, pos, level.getBlockState(pos), player)) {
                return;
            }
        } else if (state.getBlock() instanceof SlidingDoor door) {
            pos = SlidingDoor.root(hit, state);
            if (!door.canEdit(level, pos, level.getBlockState(pos), player)) {
                return;
            }
        } else if (state.getBlock() instanceof HospitalAssembly assembly) {
            pos = assembly.root(hit, state);
            if (!assembly.canEdit(level, pos, level.getBlockState(pos), player)) {
                return;
            }
        } else if (kind == Kind.DECORATION_CABINET) {
            pos = DecorationCabinet.root(hit, state);
            if (!DecorationCabinet.canUse(level, pos, player)) {
                return;
            }
        } else if (state.getBlock() instanceof KitchenAppliance appliance) {
            pos = KitchenAppliance.root(hit, state);
            if (!level.isLoaded(pos) || !appliance.complete(level, pos, level.getBlockState(pos))) {
                return;
            }
        } else if (state.getBlock() instanceof Fan.FloorFan fan) {
            pos = fan.root(hit, state);
            if (!fan.canEdit(level, pos, level.getBlockState(pos), player)) {
                return;
            }
        } else if (state.getBlock() instanceof ModernLamp lamp) {
            pos = lamp.root(hit, state);
        } else if (kind.stacked && state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER) {
            pos = hit.below();
        }
        var anchor = table != null || sofa != null || kind == Kind.TELEVISION || kind == Kind.CHRISTMAS_TREE
            || kind == Kind.DECORATION_CABINET
            || state.getBlock() instanceof KitchenAppliance
            || state.getBlock() instanceof Fan.FloorFan || state.getBlock() instanceof SlidingDoor
            || state.getBlock() instanceof HospitalAssembly
            ? hit : pos;
        if (!canEdit(player, level, anchor)) {
            return;
        }
        var base = level.getBlockState(pos);
        if (!base.is(kind.block()) || kind.stacked && upperHalf(level, pos, base) == null) {
            return;
        }

        BlockEntity adjustablePart = null;
        int firstDimension = sofa != null ? sofa.seats() : table == null ? 0 : table.length();
        int secondDimension = table == null ? 0 : table.width();
        if (kind == Kind.TELEVISION) {
            var size = Television.size(base);
            firstDimension = size.width();
            secondDimension = size.height();
        }
        if (kind == Kind.CHRISTMAS_TREE) {
            firstDimension = ChristmasTree.height(base);
        }
        if (kind == Kind.NEON_GARLAND && NeonGarland.editablePeer(level, pos, player) == null) {
            return;
        }
        if (kind == Kind.CURTAIN) {
            if (!(level.getBlockEntity(pos) instanceof CurtainPart part) || part.layout() == null) {
                return;
            }
            adjustablePart = part;
            firstDimension = part.layout().width();
            secondDimension = part.layout().height();
        } else if (kind == Kind.FIREPLACE) {
            if (!(level.getBlockEntity(pos) instanceof FireplacePart part) || part.layout() == null) {
                return;
            }
            adjustablePart = part;
            firstDimension = part.layout().width();
            secondDimension = part.layout().height();
        }
        ((AttachmentTarget) player).setAttached(EDITING, new Editing(level, pos.immutable(), anchor.immutable(), kind, table, adjustablePart, sofa, null));
        int style = base.getValue(kind.style);
        if (kind.block() instanceof FestiveDecoration decoration) {
            style = decoration.styleIndex(style);
        } else if (kind.block() instanceof ShopFixture fixture) {
            style = fixture.styleIndex(style);
            if (fixture instanceof FlowerVase) {
                firstDimension = base.getValue(FlowerVase.FLOWER);
            }
        } else if (kind.block() instanceof ModernLamp lamp) {
            style = lamp.styleIndex(style);
        }
        ServerPlayNetworking.send(player, new Open(pos, kind.ordinal(), style, base.getValue(COLOR).ordinal(),
            firstDimension, secondDimension));
    }

    static void openStroller(ServerPlayer player, BabyStroller stroller) {
        if (stroller.canCustomize(player)) {
            openEntity(player, stroller, Kind.BABY_STROLLER, stroller.style(), stroller.palette());
        }
    }

    static void openDoctor(ServerPlayer player, HospitalDoctor doctor) {
        if (doctor.canCustomize(player)) {
            openEntity(player, doctor, Kind.HOSPITAL_DOCTOR, doctor.style(), doctor.palette());
        }
    }

    static void openSwing(ServerPlayer player, GardenSwing swing) {
        if (swing.canCustomize(player)) {
            var size = swing.layout();
            openEntity(player, swing, Kind.GARDEN_SWING, swing.style(), swing.palette(), size.width(), size.heightAndArc());
        }
    }

    static void openRockingChair(ServerPlayer player, RockingChair chair) {
        if (chair.canCustomize(player)) {
            openEntity(player, chair, Kind.ROCKING_CHAIR, chair.style(), chair.palette());
        }
    }

    static void openNurseryBed(ServerPlayer player, NurseryBed bed) {
        if (bed.canCustomize(player)) {
            openEntity(player, bed, bed.kind(), bed.style(), bed.palette());
        }
    }

    static void openSlide(ServerPlayer player, PlaygroundSlide slide) {
        if (slide.canCustomize(player)) {
            openEntity(player, slide, Kind.PLAYGROUND_SLIDE, slide.style(), slide.palette());
        }
    }

    static void openOfficeChair(ServerPlayer player, OfficeChair chair) {
        if (chair.canCustomize(player)) {
            openEntity(player, chair, Kind.OFFICE_CHAIR, chair.style(), chair.palette());
        }
    }

    static void openHospitalTransport(ServerPlayer player, HospitalTransport transport) {
        if (transport.canCustomize(player)) {
            openEntity(player, transport, transport.design().kind(), transport.style(), transport.palette());
        }
    }

    private static void openEntity(ServerPlayer player, Entity entity, Kind kind, int style, Palette palette) {
        openEntity(player, entity, kind, style, palette, 0, 0);
    }

    private static void openEntity(ServerPlayer player, Entity entity, Kind kind, int style, Palette palette,
                                   int firstDimension, int secondDimension) {
        if (!ServerPlayNetworking.canSend(player, Open.TYPE)) {
            return;
        }
        var pos = entity.blockPosition();
        ((AttachmentTarget) player).setAttached(EDITING, new Editing((ServerLevel) player.level(), pos, pos, kind,
            null, null, null, entity));
        ServerPlayNetworking.send(player, new Open(pos, kind.ordinal(), style, palette.ordinal(), firstDimension, secondDimension));
    }

    private static boolean canEdit(ServerPlayer player, ServerLevel level, BlockPos pos) {
        double reach = player.blockInteractionRange();
        return player.level() == level && player.isAlive() && !player.isSpectator()
            && player.getEyePosition().distanceToSqr(Vec3.atCenterOf(pos)) <= (reach + 0.5) * (reach + 0.5)
            && level.isLoaded(pos) && level.mayInteract(player, pos);
    }

    static void nextTelevisionChannel(ServerPlayer player, BlockPos pos) {
        var editing = ((AttachmentTarget) player).getAttached(EDITING);
        if (editing == null || editing.kind != Kind.TELEVISION || !editing.pos.equals(pos)
            || !canEdit(player, editing.level, editing.anchor)) {
            return;
        }
        var anchor = editing.level.getBlockState(editing.anchor);
        if (anchor.is(Television.BLOCK) && Television.root(editing.anchor, anchor).equals(pos)) {
            Television.nextChannel(editing.level, pos, editing.level.getBlockState(pos), player);
        }
    }

    private static void apply(ServerPlayer player, Apply request) {
        var editing = ((AttachmentTarget) player).removeAttached(EDITING);
        if (editing == null || !editing.pos.equals(request.pos)) {
            return;
        }
        var kind = editing.kind;
        var palette = Palette.byIndex(request.color);
        if (palette == null || request.style < 0 || request.style >= kind.styles.size()) {
            return;
        }
        if (editing.entity instanceof BabyStroller stroller) {
            if (stroller.canCustomize(player)) {
                stroller.setAppearance(request.style, palette);
                remember(player, kind, request.style, palette);
            }
            return;
        }
        if (editing.entity instanceof RockingChair chair) {
            if (chair.canCustomize(player)) {
                chair.setAppearance(request.style, palette);
                remember(player, kind, request.style, palette);
            }
            return;
        }
        if (editing.entity instanceof OfficeChair chair) {
            if (chair.canCustomize(player)) {
                chair.setAppearance(request.style, palette);
                remember(player, kind, request.style, palette);
            }
            return;
        }
        if (editing.entity instanceof HospitalTransport transport) {
            if (transport.canCustomize(player)) {
                transport.setAppearance(request.style, palette);
                remember(player, kind, request.style, palette);
            }
            return;
        }
        if (editing.entity instanceof NurseryBed bed) {
            if (bed.canCustomize(player)) {
                bed.setAppearance(request.style, palette);
                remember(player, kind, request.style, palette);
            }
            return;
        }
        if (editing.entity instanceof PlaygroundSlide slide) {
            if (slide.applyAppearance(player, request.style, palette)) {
                remember(player, kind, request.style, palette);
            }
            return;
        }
        if (editing.entity instanceof GardenSwing swing) {
            var size = GardenSwing.Layout.fromMenu(request.firstDimension, request.secondDimension);
            if (swing.applyLayout(player, size, request.style, palette)) {
                remember(player, kind, request.style, palette);
            }
            return;
        }
        if (editing.entity instanceof HospitalDoctor doctor) {
            if (doctor.canCustomize(player)) {
                doctor.setAppearance(request.style, palette);
                remember(player, kind, request.style, palette);
            }
            return;
        }
        if (!canEdit(player, editing.level, editing.anchor)) {
            return;
        }
        var level = editing.level;
        var pos = editing.pos;
        var state = level.getBlockState(pos);
        if (!state.is(kind.block())) {
            return;
        }
        if (kind == Kind.VILLA_RAILING) {
            if (VillaRailing.changeConnectedAppearance(level, player, pos, request.style, palette)) {
                rememberApplied(player, kind, pos, request.style, palette);
            }
            return;
        }
        if (kind == Kind.CHRISTMAS_TREE) {
            if (ChristmasTree.configure(player, level, pos, request.firstDimension, request.style, palette)) {
                rememberApplied(player, kind, pos, request.style, palette);
            }
            return;
        }
        if (kind == Kind.DECORATION_CABINET) {
            if (DecorationCabinet.changeAppearance(level, pos, player, request.style, palette)) {
                rememberApplied(player, kind, pos, request.style, palette);
            }
            return;
        }
        applyToFurniture(player, editing, state, request, palette);
        rememberApplied(player, kind, pos, request.style, palette);
    }

    private static void applyToFurniture(ServerPlayer player, Editing editing, BlockState state, Apply request, Palette palette) {
        var kind = editing.kind;
        var level = editing.level;
        var pos = editing.pos;
        if (kind == Kind.SHOWER) {
            Shower.changeAppearance(player, level, pos, request.style, palette);
            return;
        }
        if (kind == Kind.FURNITURE_BED) {
            FurnitureBed.changeAppearance(player, level, pos, request.style, palette);
            return;
        }
        if (state.getBlock() instanceof SlidingDoor door) {
            door.changeAppearance(level, pos, state, player, request.style, palette);
            return;
        }
        if (state.getBlock() instanceof HospitalAssembly assembly) {
            assembly.changeAppearance(level, pos, state, player, request.style, palette);
            return;
        }
        if (state.getBlock() instanceof KitchenAppliance appliance) {
            appliance.changeAppearance(level, pos, state, player, request.style, palette);
            return;
        }
        if (state.getBlock() instanceof Fan.FloorFan fan) {
            fan.changeAppearance(level, pos, state, player, request.style, palette);
            return;
        }
        if (state.getBlock() instanceof ModernLamp lamp) {
            lamp.changeAppearance(level, pos, player, request.style, palette);
            return;
        }
        if (kind == Kind.DINING_TABLE) {
            var table = DiningTable.findLayout(level, editing.anchor, level.getBlockState(editing.anchor));
            if (editing.table.equals(table)) {
                DiningTable.apply(player, level, table, request.firstDimension, request.secondDimension, request.style, palette);
            }
            return;
        }
        if (kind == Kind.NEON_GARLAND) {
            NeonGarland.changeAppearance(level, pos, player, request.style, palette);
            return;
        }
        if (kind == Kind.CURTAIN) {
            if (editing.adjustablePart instanceof CurtainPart part && level.getBlockEntity(pos) == part) {
                Curtain.changeAppearance(level, player, part, state, request.style, palette,
                    request.firstDimension, request.secondDimension);
            }
            return;
        }
        if (kind == Kind.FIREPLACE) {
            if (editing.adjustablePart instanceof FireplacePart part && level.getBlockEntity(pos) == part) {
                Fireplace.changeAppearance(level, player, part, state, request.style, palette,
                    request.firstDimension, request.secondDimension);
            }
            return;
        }
        if (kind == Kind.KITCHEN_CABINET) {
            KitchenCabinet.changeAppearance(level, player, pos, state, request.style, palette);
            return;
        }
        if (kind == Kind.TELEVISION) {
            var anchorState = level.getBlockState(editing.anchor);
            if (anchorState.is(Television.BLOCK) && Television.root(editing.anchor, anchorState).equals(pos)) {
                Television.changeAppearance(level, pos, state, player, request.style, palette,
                    request.firstDimension, request.secondDimension);
            }
            return;
        }
        if (kind == Kind.WASHING_MACHINE) {
            WashingMachine.applyAppearance(level, player, pos, state, request.style, palette);
            return;
        }
        if (kind == Kind.MODERN_SOFA) {
            var sofa = ModernSofa.findLayout(level, editing.anchor, level.getBlockState(editing.anchor));
            if (editing.sofa.equals(sofa)) {
                ModernSofa.apply(player, level, sofa, request.firstDimension, request.style, palette);
            }
            return;
        }
        if (kind.stacked) {
            var top = upperHalf(level, pos, state);
            if (top == null || !level.mayInteract(player, pos.above())) {
                return;
            }
            level.setBlock(pos.above(), top.setValue(kind.style, request.style).setValue(COLOR, palette),
                Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
        level.setBlock(pos, state.setValue(kind.style, request.style).setValue(COLOR, palette),
            Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
    }

    private static BlockState upperHalf(ServerLevel level, BlockPos pos, BlockState lower) {
        var top = level.getBlockState(pos.above());
        return lower.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER
            && top.is(lower.getBlock()) && top.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER
            && lower.getValue(BlockStateProperties.HORIZONTAL_FACING) == top.getValue(BlockStateProperties.HORIZONTAL_FACING)
            ? top : null;
    }

    enum Kind {
        TRASH_CAN("trash_can", () -> TrashCan.BLOCK, List.of(${trashCanStyles}), false),
        WARDROBE("wardrobe", () -> WardrobeBlock.BLOCK, List.of(${wardrobeStyles}), true),
        CHRISTMAS_TREE("christmas_tree", () -> ChristmasTree.BLOCK, List.of(${christmasTreeStyles}), false),
        TOILET("toilet", () -> Toilet.BLOCK, List.of(${toiletStyles}), false),
        WASHBASIN("washbasin", () -> Washbasin.BLOCK, List.of(${washbasinStyles}), false),
        SHOWER("shower", () -> Shower.BLOCK, List.of(${showerStyles}), false),
        XIAOBAI_BOWLS("xiaobai_bowls", () -> XiaobaiBowls.BLOCK, List.of(${xiaobaiBowlsStyles}), false),
        FURNITURE_BED("furniture_bed", () -> FurnitureBed.BLOCK, List.of(${furnitureBedStyles}), false),
        CEILING_LAMP("ceiling_lamp", () -> ModernLamp.CEILING_LAMP, List.of(${ceilingLampStyles}), ModernLamp.STYLE),
        PENDANT_LAMP("pendant_lamp", () -> ModernLamp.PENDANT_LAMP, List.of(${pendantLampStyles}), ModernLamp.STYLE),
        FLOOR_LAMP("floor_lamp", () -> ModernLamp.FLOOR_LAMP, List.of(${floorLampStyles}), ModernLamp.STYLE),
        TABLE_LAMP("table_lamp", () -> ModernLamp.TABLE_LAMP, List.of(${tableLampStyles}), ModernLamp.STYLE),
        DINING_TABLE("dining_table", () -> DiningTable.BLOCK, List.of(${diningTableStyles}), false),
        DINING_STOOL("dining_stool", () -> DiningStool.BLOCK, List.of(${diningStoolStyles}), false),
        CURTAIN("curtain", () -> Curtain.BLOCK, List.of(${curtainStyles}), false),
        REFRIGERATOR("refrigerator", () -> Refrigerator.BLOCK, List.of(${refrigeratorStyles}), true),
        WASHING_MACHINE("washing_machine", () -> WashingMachine.BLOCK, List.of(${washingMachineStyles}), false),
        KITCHEN_CABINET("kitchen_cabinet", () -> KitchenCabinet.BLOCK, List.of(${kitchenCabinetStyles}), false),
        COOKTOP("cooktop", () -> KitchenAppliance.COOKTOP, List.of(${cooktopStyles}), KitchenAppliance.STYLE),
        RANGE_HOOD("range_hood", () -> KitchenAppliance.RANGE_HOOD, List.of(${rangeHoodStyles}), KitchenAppliance.STYLE),
        MODERN_SOFA("modern_sofa", () -> ModernSofa.BLOCK, List.of(${modernSofaStyles}), false),
        VILLA_RAILING("villa_railing", () -> VillaRailing.BLOCK, List.of(${villaRailingStyles}), false),
        FIREPLACE("fireplace", () -> Fireplace.BLOCK, List.of(${fireplaceStyles}), false),
        BABY_STROLLER("baby_stroller", null, List.of(${babyStrollerStyles}), false),
        TELEVISION("television", () -> Television.BLOCK, List.of(${televisionStyles}), false),
        NEON_GARLAND("neon_garland", () -> NeonGarland.BLOCK, List.of(${neonGarlandStyles}), false),
        HOSPITAL_DOCTOR("hospital_doctor", null, List.of(${hospitalDoctorStyles}), false),
        GARDEN_SWING("garden_swing", null, List.of(${gardenSwingStyles}), false),
        WALL_AIR_CONDITIONER("wall_air_conditioner", () -> AirConditioner.WALL,
            List.of(${wallAirConditionerStyles}), AirConditioner.STYLE),
        FLOOR_AIR_CONDITIONER("floor_air_conditioner", () -> AirConditioner.FLOOR,
            List.of(${floorAirConditionerStyles}), true, AirConditioner.STYLE),
        AIR_CONDITIONER_OUTDOOR_UNIT("air_conditioner_outdoor_unit", () -> AirConditioner.OUTDOOR,
            List.of(${outdoorAirConditionerStyles}), AirConditioner.STYLE),
        CEILING_FAN("ceiling_fan", () -> Fan.CEILING, List.of(${ceilingFanStyles}), Fan.STYLE),
        FLOOR_FAN("floor_fan", () -> Fan.FLOOR, List.of(${floorFanStyles}), Fan.FLOOR_STYLE),
        COMPUTER("computer", () -> Computer.BLOCK, List.of(${computerStyles}), false),
        ROCKING_CHAIR("rocking_chair", null, List.of(${rockingChairStyles}), false),
        GOMOKU_TABLE("gomoku_table", () -> GomokuTable.BLOCK, List.of(${gomokuStyles}), false),
        BATHTUB("bathtub", () -> Bathtub.BLOCK, List.of(${bathtubStyles}), Bathtub.STYLE),
        PIANO("piano", () -> Piano.BLOCK, List.of(${pianoStyles}), false),
        PLAYGROUND_SLIDE("playground_slide", null, List.of(${playgroundSlideStyles}), false),
        NIGHTSTAND("nightstand", () -> Nightstand.BLOCK, List.of(${nightstandStyles}), false),
        STUDY_DESK("study_desk", () -> StudyDesk.BLOCK, List.of(${studyDeskStyles}), StudyDesk.STYLE),
        OFFICE_CHAIR("office_chair", null, List.of(${officeChairStyles}), false),
        BABY_CRIB("baby_crib", null, List.of(${babyCribStyles}), false),
        ROCKING_CRADLE("rocking_cradle", null, List.of(${rockingCradleStyles}), false),
        SLIDING_DOOR("sliding_door", () -> SlidingDoor.BLOCK, List.of(${slidingDoorStyles}), false),
        WALL_CLOSET("wall_closet", () -> WallCloset.BLOCK, List.of(${wallClosetStyles}), true),
        ${festiveKinds},
        DECORATION_CABINET("decoration_cabinet", () -> DecorationCabinet.BLOCK, List.of(${decorationCabinetStyles}), false),
        ${shopKinds};

        final String id;
        private final Supplier<Block> block;
        final List<String> styles;
        final IntegerProperty style;
        final boolean stacked;

        Kind(String id, Supplier<Block> block, List<String> styles, boolean stacked) {
            this(id, block, styles, stacked, IntegerProperty.create("style", 0, styles.size() - 1));
        }

        Kind(String id, Supplier<Block> block, List<String> styles, IntegerProperty style) {
            this(id, block, styles, false, style);
        }

        Kind(String id, Supplier<Block> block, List<String> styles, boolean stacked, IntegerProperty style) {
            this.id = id;
            this.block = block;
            this.styles = styles;
            this.stacked = stacked;
            this.style = style;
        }

        Block block() {
            return block == null ? null : block.get();
        }

        static Kind of(BlockState state) {
            for (var kind : values()) {
                if (kind.block != null && state.is(kind.block())) {
                    return kind;
                }
            }
            return null;
        }
    }

    enum Palette implements StringRepresentable {
        ${furniturePaletteValues};

        private static final Palette[] VALUES = values();
        final String id;
        final int rgb;

        Palette(String id, int rgb) {
            this.id = id;
            this.rgb = rgb;
        }

        @Override
        public String getSerializedName() {
            return id;
        }

        static Palette byId(String id) {
            for (var palette : VALUES) {
                if (palette.id.equals(id)) {
                    return palette;
                }
            }
            return null;
        }

        static Palette byIndex(int index) {
            return index >= 0 && index < VALUES.length ? VALUES[index] : null;
        }
    }

    private record Preference(String style, String color) {
        private static final Codec<Preference> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("style").forGetter(Preference::style),
            Codec.STRING.fieldOf("color").forGetter(Preference::color)
        ).apply(instance, Preference::new));
    }

    private record Editing(ServerLevel level, BlockPos pos, BlockPos anchor, Kind kind, DiningTable.Layout table,
                           BlockEntity adjustablePart, ModernSofa.Layout sofa, Entity entity) {
    }

    record Request(BlockPos pos) implements CustomPacketPayload {
        static final Type<Request> TYPE = new Type<>(Platform.id("furniture_open_request"));
        static final StreamCodec<RegistryFriendlyByteBuf, Request> CODEC =
            StreamCodec.composite(BlockPos.STREAM_CODEC, Request::pos, Request::new);

        @Override
        public Type<Request> type() {
            return TYPE;
        }
    }

    record EntityRequest(int entityId) implements CustomPacketPayload {
        static final Type<EntityRequest> TYPE = new Type<>(Platform.id("furniture_entity_open_request"));
        static final StreamCodec<RegistryFriendlyByteBuf, EntityRequest> CODEC =
            StreamCodec.composite(ByteBufCodecs.VAR_INT, EntityRequest::entityId, EntityRequest::new);

        @Override
        public Type<EntityRequest> type() {
            return TYPE;
        }
    }

    record Apply(BlockPos pos, int style, int color, int firstDimension, int secondDimension) implements CustomPacketPayload {
        static final Type<Apply> TYPE = new Type<>(Platform.id("furniture_apply"));
        static final StreamCodec<RegistryFriendlyByteBuf, Apply> CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, Apply::pos, ByteBufCodecs.VAR_INT, Apply::style, ByteBufCodecs.VAR_INT, Apply::color,
            ByteBufCodecs.VAR_INT, Apply::firstDimension, ByteBufCodecs.VAR_INT, Apply::secondDimension, Apply::new);

        @Override
        public Type<Apply> type() {
            return TYPE;
        }
    }

    record Open(BlockPos pos, int kind, int style, int color, int firstDimension, int secondDimension) implements CustomPacketPayload {
        static final Type<Open> TYPE = new Type<>(Platform.id("furniture_open"));
        static final StreamCodec<RegistryFriendlyByteBuf, Open> CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, Open::pos, ByteBufCodecs.VAR_INT, Open::kind,
            ByteBufCodecs.VAR_INT, Open::style, ByteBufCodecs.VAR_INT, Open::color,
            ByteBufCodecs.VAR_INT, Open::firstDimension, ByteBufCodecs.VAR_INT, Open::secondDimension, Open::new);

        @Override
        public Type<Open> type() {
            return TYPE;
        }
    }
}
