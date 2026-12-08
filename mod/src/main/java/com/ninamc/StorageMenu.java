package com.ninamc;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

final class StorageMenu extends AbstractContainerMenu {
    static final int WIDTH = 290;
    static final int HEIGHT = 236;
    static final int COLUMNS = 12;
    static final int ROWS = 4;
    static final int CATALOG_SIZE = COLUMNS * ROWS;
    static final int CATALOG_X = (WIDTH - COLUMNS * 18) / 2;
    static final int CATALOG_Y = 64;
    private static final int INVENTORY_X = (WIDTH - 9 * 18) / 2;
    private static final int INVENTORY_Y = 156;
    private static final int BACKPACK_END = CATALOG_SIZE + 27;
    private static final int REFRESH_TICKS = 20;
    static final MenuType<StorageMenu> TYPE = Registry.register(BuiltInRegistries.MENU, Platform.id("storage_hub"),
        new MenuType<>((id, inventory) -> new StorageMenu(id, inventory, null, BlockPos.ZERO, null, false),
            FeatureFlags.DEFAULT_FLAGS));
    static final MenuType<StorageMenu> CABINET_TYPE = Registry.register(BuiltInRegistries.MENU, Platform.id("decoration_cabinet"),
        new MenuType<>((id, inventory) -> new StorageMenu(id, inventory, null, BlockPos.ZERO, null, true),
            FeatureFlags.DEFAULT_FLAGS));

    private final ServerLevel level;
    private final BlockPos origin;
    private final ServerPlayer viewer;
    private final boolean cabinet;
    private List<StoragePackets.Entry> stock = List.of();
    private StoragePackets.Page published;
    private StorageCategory category = StorageCategory.ALL;
    private String query = "";
    private Set<Integer> foundIds = Set.of();
    private int page;
    private int browseRequest;
    private int chestCount;
    private int revision;
    private long refreshAt;
    private boolean inventoryDirty;

    static void register() {
        Platform.clientboundPlay().register(StoragePackets.Page.TYPE, StoragePackets.Page.CODEC);
        Platform.serverboundPlay().register(StoragePackets.Browse.TYPE, StoragePackets.Browse.CODEC);
        Platform.serverboundPlay().register(StoragePackets.Transfer.TYPE, StoragePackets.Transfer.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(StoragePackets.Browse.TYPE, (payload, context) -> {
            var player = context.player();
            if (player.containerMenu instanceof StorageMenu menu && menu.accepts(player, payload.menu())) {
                menu.browse(payload);
            }
        });
        ServerPlayNetworking.registerGlobalReceiver(StoragePackets.Transfer.TYPE, (payload, context) -> {
            var player = context.player();
            if (player.containerMenu instanceof StorageMenu menu && menu.accepts(player, payload.menu())) {
                menu.transfer(payload);
            }
        });
    }

    StorageMenu(int id, Inventory inventory, ServerLevel level, BlockPos origin, ServerPlayer viewer) {
        this(id, inventory, level, origin, viewer, false);
    }

    StorageMenu(int id, Inventory inventory, ServerLevel level, BlockPos origin, ServerPlayer viewer, boolean cabinet) {
        super(cabinet ? CABINET_TYPE : TYPE, id);
        this.level = level;
        this.origin = origin.immutable();
        this.viewer = viewer;
        this.cabinet = cabinet;
        var catalogSlots = new SimpleContainer(CATALOG_SIZE);
        for (int slot = 0; slot < CATALOG_SIZE; slot++) {
            addSlot(new CatalogSlot(catalogSlots, slot, CATALOG_X + slot % COLUMNS * 18, CATALOG_Y + slot / COLUMNS * 18));
        }
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                addSlot(new Slot(inventory, 9 + row * 9 + column, INVENTORY_X + column * 18, INVENTORY_Y + row * 18));
            }
        }
        for (int column = 0; column < 9; column++) {
            addSlot(new Slot(inventory, column, INVENTORY_X + column * 18, INVENTORY_Y + 58));
        }
    }

    boolean cabinet() {
        return cabinet;
    }

    @Override
    public boolean stillValid(Player player) {
        return level == null || (player.level() == level && player.isAlive() && !player.isSpectator()
            && level.getChunkSource().getChunkNow(origin.getX() >> 4, origin.getZ() >> 4) != null
            && level.mayInteract(player, origin)
            && (!cabinet || level.mayInteract(player, origin.above()) && DecorationCabinet.isComplete(level, origin))
            && stillValid(ContainerLevelAccess.create(level, origin), player, cabinet ? DecorationCabinet.BLOCK : StorageHub.BLOCK));
    }

    @Override
    public void broadcastChanges() {
        if (!cabinet && published != null && (inventoryDirty || level.getGameTime() >= refreshAt) && stillValid(viewer)) {
            refresh(nearby());
            publish(false);
        }
        super.broadcastChanges();
    }

    static void chestChanged(ServerLevel level, BlockPos pos) {
        for (var player : level.players()) {
            if (player.containerMenu instanceof StorageMenu menu && !menu.cabinet && menu.level == level
                && menu.origin.distSqr(pos) <= StorageNetwork.RADIUS * StorageNetwork.RADIUS) {
                menu.inventoryDirty = true;
            }
        }
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        if (cabinet || viewer == null || index < CATALOG_SIZE || index >= slots.size() || !stillValid(player)) {
            return ItemStack.EMPTY;
        }
        var slot = getSlot(index);
        var stack = slot.getItem();
        if (stack.isEmpty() || !slot.mayPickup(player)) {
            return ItemStack.EMPTY;
        }
        var chests = nearby();
        int moved = StorageNetwork.deposit(chests, stack);
        if (moved == 0) {
            return ItemStack.EMPTY;
        }
        slot.set(stack.copyWithCount(stack.getCount() - moved));
        refresh(chests);
        publish(false);
        return stack.copyWithCount(moved);
    }

    private boolean accepts(ServerPlayer player, int id) {
        return viewer == player && containerId == id && stillValid(player);
    }

    private List<Container> nearby() {
        return StorageNetwork.nearby(level, origin, viewer);
    }

    private void browse(StoragePackets.Browse request) {
        browseRequest = request.request();
        category = StorageCategory.fromId(request.category());
        query = request.query().strip().toLowerCase(Locale.ROOT);
        foundIds = Set.copyOf(request.itemIds());
        page = Math.max(0, request.page());
        if (cabinet) {
            stock = DecorationCatalog.entries(request.category());
        } else if (published == null || inventoryDirty || level.getGameTime() >= refreshAt) {
            refresh(nearby());
        }
        publish(true);
    }

    private void transfer(StoragePackets.Transfer request) {
        if (request.operation() == StoragePackets.STORE_BACKPACK) {
            if (!cabinet) {
                storeBackpack();
            }
            return;
        }
        if (request.operation() == StoragePackets.STORE) {
            var stack = getCarried();
            if (!cabinet && !stack.isEmpty()) {
                var chests = nearby();
                int moved = StorageNetwork.deposit(chests, stack);
                setCarried(stack.copyWithCount(stack.getCount() - moved));
                afterTransfer(chests);
            }
            return;
        }
        if (published == null || request.revision() != published.revision() || request.slot() < 0
            || request.slot() >= published.entries().size() || !getCarried().isEmpty()
            || request.operation() < StoragePackets.TAKE_STACK || request.operation() > StoragePackets.TAKE_TO_INVENTORY) {
            return;
        }

        var item = published.entries().get(request.slot()).item();
        if (cabinet) {
            int count = request.operation() == StoragePackets.TAKE_TO_INVENTORY ? item.getMaxStackSize() : 1;
            var taken = item.copyWithCount(count);
            moveItemStackTo(taken, CATALOG_SIZE, slots.size(), true);
            if (!taken.isEmpty()) {
                viewer.sendOverlayMessage(Component.translatable("nina_mc_mod.decoration_cabinet.inventory_full"));
            }
            super.broadcastChanges();
            return;
        }
        var chests = nearby();
        int limit = request.operation() == StoragePackets.TAKE_ONE ? 1 : item.getMaxStackSize();
        int quantity = StorageNetwork.available(chests, item, limit);
        if (quantity != 0) {
            var taken = item.copyWithCount(quantity);
            if (request.operation() == StoragePackets.TAKE_TO_INVENTORY) {
                moveItemStackTo(taken, CATALOG_SIZE, slots.size(), false);
                quantity -= taken.getCount();
            } else {
                setCarried(taken);
            }
            StorageNetwork.take(chests, item, quantity);
        }
        afterTransfer(chests);
    }

    private void storeBackpack() {
        var chests = nearby();
        for (int index = CATALOG_SIZE; index < BACKPACK_END; index++) {
            var slot = getSlot(index);
            var stack = slot.getItem();
            if (!stack.isEmpty() && slot.mayPickup(viewer)) {
                int moved = StorageNetwork.deposit(chests, stack);
                if (moved > 0) {
                    slot.set(stack.copyWithCount(stack.getCount() - moved));
                }
            }
        }
        afterTransfer(chests);
    }

    private void afterTransfer(List<Container> chests) {
        refresh(chests);
        publish(false);
        super.broadcastChanges();
    }

    private void refresh(List<Container> chests) {
        chestCount = chests.size();
        stock = StorageNetwork.catalogue(chests);
        inventoryDirty = false;
        refreshAt = level.getGameTime() + REFRESH_TICKS;
    }

    private void publish(boolean force) {
        var matches = stock.stream().filter(this::matches).toList();
        int pages = Math.max(1, (matches.size() + CATALOG_SIZE - 1) / CATALOG_SIZE);
        page = Math.min(page, pages - 1);
        int start = page * CATALOG_SIZE;
        var entries = List.copyOf(matches.subList(start, Math.min(matches.size(), start + CATALOG_SIZE)));
        boolean sameCells = sameCells(entries);
        if (!force && sameCells && sameStockCounts(entries, pages, matches.size())) {
            return;
        }
        if (force || !sameCells) {
            revision++;
        }
        published = new StoragePackets.Page(containerId, browseRequest, revision, page, pages, chestCount, matches.size(), entries);
        ServerPlayNetworking.send(viewer, published);
    }

    private boolean sameCells(List<StoragePackets.Entry> entries) {
        if (published == null || published.page() != page || published.entries().size() != entries.size()) {
            return false;
        }
        for (int index = 0; index < entries.size(); index++) {
            if (!ItemStack.matches(entries.get(index).item(), published.entries().get(index).item())) {
                return false;
            }
        }
        return true;
    }

    private boolean matches(StoragePackets.Entry entry) {
        var item = entry.item();
        if (!cabinet && category != StorageCategory.ALL && StorageCategory.of(item) != category) {
            return false;
        }
        return query.isEmpty() || foundIds.contains(BuiltInRegistries.ITEM.getId(item.getItem()))
            || cabinet && BuiltInRegistries.ITEM.getKey(item.getItem()).toString().contains(query)
            || item.getHoverName().getString().toLowerCase(Locale.ROOT).contains(query);
    }

    private boolean sameStockCounts(List<StoragePackets.Entry> entries, int pages, int total) {
        if (published.pages() != pages || published.chests() != chestCount || published.kinds() != total) {
            return false;
        }
        for (int index = 0; index < entries.size(); index++) {
            if (entries.get(index).count() != published.entries().get(index).count()) {
                return false;
            }
        }
        return true;
    }

    private static final class CatalogSlot extends Slot {
        CatalogSlot(Container container, int index, int x, int y) {
            super(container, index, x, y);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return false;
        }

        @Override
        public boolean mayPickup(Player player) {
            return false;
        }
    }
}
