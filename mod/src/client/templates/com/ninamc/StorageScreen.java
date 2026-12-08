package com.ninamc;

import com.mojang.blaze3d.platform.InputConstants;
import com.ninamc.mixin.NinaContainerScreenAccessor;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.${hudGraphics};
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
${mouseButtonEventImport}
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.${containerClickType};
import net.minecraft.world.inventory.Slot;

public final class StorageScreen extends AbstractContainerScreen<StorageMenu> {
    private static final String PREFIX = "nina_mc_mod.storage.";
    private static final int TEXT = 0xffe7e0d1;
    private static final int ACCENT = 0xff9ce3d5;
    private static final int MUTED = 0xffb5b9b2;
    private final List<Button> tabs = new ArrayList<>();
    private int category;
    private StoragePackets.Page page;
    private Button previous;
    private Button next;
    private EditBox search;
    private String searchText = "";
    private String matchedQuery = "";
    private List<Integer> matchedIds = List.of();
    private int searchDelay;
    private int browseRequest;
    private boolean focusCatalogOnResult;
    private boolean controllerHints;

    StorageScreen(StorageMenu menu, Inventory inventory, Component title) {
        ${storageScreenInit}
    }

    @Override
    protected void init() {
        super.init();
        tabs.clear();
        var categories = menu.cabinet()
            ? java.util.Arrays.stream(DecorationCatalog.values()).map(group -> group.key).toList()
            : java.util.Arrays.stream(StorageCategory.values()).map(group -> group.key).toList();
        int tabWidth = Math.min(39, (imageWidth - 12) / categories.size());
        int tabLeft = tabWidth == 39 ? 10 : (imageWidth - categories.size() * tabWidth) / 2;
        for (int index = 0; index < categories.size(); index++) {
            int tab = index;
            var label = Component.translatable(categories.get(index));
            tabs.add(addRenderableWidget(Button.builder(label, button -> {
                category = tab;
                refreshButtons();
                request(0);
            }).bounds(leftPos + tabLeft + index * tabWidth, topPos + 23, tabWidth - 2, 17).build()));
        }

        search = new EditBox(font, leftPos + 10, topPos + 44, 138, 16, label("search"));
        search.setMaxLength(StoragePackets.SEARCH_LIMIT);
        search.setHint(label("search"));
        search.setValue(searchText);
        search.setResponder(value -> {
            searchText = value;
            searchDelay = 4;
        });
        addRenderableWidget(search);
        if (!menu.cabinet()) {
            addRenderableWidget(Button.builder(label("store"), button -> transfer(-1, StoragePackets.STORE))
                .bounds(leftPos + 154, topPos + 43, 60, 18).build());
            addRenderableWidget(Button.builder(label("store_backpack"), button -> storeBackpack())
                .tooltip(Tooltip.create(label("store_backpack_help")))
                .bounds(leftPos + 220, topPos + 43, 60, 18).build());
        }

        previous = addRenderableWidget(Button.builder(Component.literal("‹"), button -> turnPage(-1))
            .bounds(leftPos + 66, topPos + 137, 26, 15).build());
        next = addRenderableWidget(Button.builder(Component.literal("›"), button -> turnPage(1))
            .bounds(leftPos + 198, topPos + 137, 26, 15).build());
        refreshButtons();
        request(page == null ? 0 : page.page());
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        if (searchDelay > 0 && --searchDelay == 0) {
            request(0);
        }
    }

    void receive(StoragePackets.Page update) {
        if (update.menu() == menu.containerId && update.request() == browseRequest) {
            page = update;
            refreshButtons();
            if (focusCatalogOnResult) {
                focusCatalogOnResult = false;
                setFocused(null);
                int index = page.entries().isEmpty() ? StorageMenu.CATALOG_SIZE : 0;
                NinaContainerControls.focus(minecraft, this, menu.getSlot(index));
            }
        }
    }

    private void refreshButtons() {
        for (int index = 0; index < tabs.size(); index++) {
            tabs.get(index).active = index != category;
        }
        previous.active = page != null && page.page() > 0;
        next.active = page != null && page.page() + 1 < page.pages();
    }

    private void request(int index) {
        request(index, false);
    }

    private void request(int index, boolean controllerFocus) {
        searchDelay = 0;
        String query = searchText.strip().toLowerCase(Locale.ROOT);
        if (!matchedQuery.equals(query)) {
            matchedQuery = query;
            matchedIds = query.isEmpty() ? List.of() : BuiltInRegistries.ITEM.stream()
                .filter(item -> item.getDefaultInstance().getHoverName().getString().toLowerCase(Locale.ROOT).contains(query)
                    || BuiltInRegistries.ITEM.getKey(item).toString().contains(query))
                .limit(StoragePackets.SEARCH_ITEMS_LIMIT)
                .map(BuiltInRegistries.ITEM::getId)
                .toList();
        }
        page = null;
        focusCatalogOnResult = controllerFocus;
        refreshButtons();
        ClientPlayNetworking.send(new StoragePackets.Browse(menu.containerId, ++browseRequest,
            category, index, query, matchedIds));
    }

    private boolean turnPage(int step) {
        return turnPage(step, false);
    }

    boolean turnPage(int step, boolean controllerFocus) {
        if (page != null && page.page() + step >= 0 && page.page() + step < page.pages()) {
            request(page.page() + step, controllerFocus);
            return true;
        }
        return false;
    }

    void stepCategory(int step) {
        category = Math.floorMod(category + step, tabs.size());
        request(0, true);
    }

    boolean canFocus(Slot slot) {
        return slot.index >= StorageMenu.CATALOG_SIZE || page != null && slot.index < page.entries().size();
    }

    void setControllerHints(boolean enabled) {
        controllerHints = enabled;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (scrollY != 0 && mouseY >= topPos + StorageMenu.CATALOG_Y - 1 && mouseY < topPos + 137
            && mouseX >= leftPos && mouseX < leftPos + imageWidth && turnPage(scrollY < 0 ? 1 : -1)) {
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean mouseClicked(${containerPressParameters}) {
        var accessor = (NinaContainerScreenAccessor) (AbstractContainerScreen<?>) this;
        var slot = accessor.ninaFindSlot(${mousePosition});
        if (slot != null && slot.index < StorageMenu.CATALOG_SIZE) {
            accessor.ninaSkipNextRelease(true);
            if (${mouseButtonCode} == InputConstants.MOUSE_BUTTON_LEFT) {
                int operation = !menu.cabinet() && !menu.getCarried().isEmpty() ? StoragePackets.STORE
                    : ${storageShiftDown} ? StoragePackets.TAKE_TO_INVENTORY : StoragePackets.TAKE_STACK;
                transfer(slot.index, operation);
            } else if (${mouseButtonCode} == InputConstants.MOUSE_BUTTON_RIGHT) {
                transfer(slot.index, StoragePackets.TAKE_ONE);
            }
            return true;
        }
        return super.mouseClicked(${storageClick});
    }

    @Override
    protected void slotClicked(Slot slot, int index, int button, ${containerClickType} type) {
        if (index >= 0 && index < StorageMenu.CATALOG_SIZE) {
            if (type == ${containerClickType}.QUICK_MOVE) {
                transfer(index, StoragePackets.TAKE_TO_INVENTORY);
            }
            return;
        }
        super.slotClicked(slot, index, button, type);
    }

    private void transfer(int slot, int operation) {
        if (operation == StoragePackets.STORE || operation == StoragePackets.STORE_BACKPACK
            || page != null && slot >= 0 && slot < page.entries().size()) {
            int revision = page == null ? 0 : page.revision();
            ClientPlayNetworking.send(new StoragePackets.Transfer(menu.containerId, revision, slot, operation));
        }
    }

    void storeBackpack() {
        if (!menu.cabinet()) {
            transfer(-1, StoragePackets.STORE_BACKPACK);
        }
    }

    @Override
    ${storageBackgroundMethod}(${storageBackgroundArguments}) {
        ${storageSuperBackground}
        int x = leftPos;
        int y = topPos;
        graphics.fill(x, y, x + imageWidth, y + imageHeight, 0xff111c1c);
        graphics.fill(x + 1, y + 1, x + imageWidth - 1, y + imageHeight - 1, 0xff233331);
        graphics.fill(x + 2, y + 2, x + imageWidth - 2, y + 3, 0xff6eb4a3);
        graphics.fill(x + 8, y + 62, x + imageWidth - 8, y + 136, 0xff172624);
        int selectedTabX = x + 10 + category * 39;
        graphics.fill(selectedTabX + 2, y + 40, selectedTabX + 35, y + 41, 0xff6eb4a3);
        graphics.${hudText}(font, title, x + 10, y + 9, TEXT, false);

        for (var slot : menu.slots) {
            int sx = x + slot.x;
            int sy = y + slot.y;
            graphics.fill(sx - 1, sy - 1, sx + 17, sy + 17, 0xff0e1819);
            graphics.fill(sx, sy, sx + 16, sy + 16, 0xff304542);
        }

        if (page == null) {
            centered(graphics, label("loading"), y + 93);
            return;
        }
        if (menu.cabinet()) {
            var hint = Component.translatable("nina_mc_mod.decoration_cabinet.take_help");
            graphics.${hudText}(font, hint, x + imageWidth - font.width(hint) - 10, y + 49, MUTED, false);
        } else {
            var stats = Component.translatable(PREFIX + "counts", page.chests(), page.kinds());
            graphics.${hudText}(font, stats, x + imageWidth - font.width(stats) - 10, y + 9, MUTED, false);
        }
        centered(graphics, Component.literal((page.page() + 1) + " / " + page.pages()), y + 140);
        if (controllerHints) {
            graphics.${hudText}(font, label("pad_tabs"), x + 10, y + 140, ACCENT, false);
            var pages = label("pad_pages");
            graphics.${hudText}(font, pages, x + imageWidth - font.width(pages) - 10, y + 140, ACCENT, false);
        }
        if (page.entries().isEmpty()) {
            centered(graphics, label(!menu.cabinet() && page.chests() == 0 ? "no_chests" : "empty"), y + 93);
        }
        for (int index = 0; index < page.entries().size(); index++) {
            var entry = page.entries().get(index);
            var slot = menu.getSlot(index);
            int sx = x + slot.x;
            int sy = y + slot.y;
            graphics.${storageItem}(entry.item(), sx, sy);
            if (entry.count() > 1) {
                drawCount(graphics, entry.count(), sx, sy);
            }
            if (mouseX >= sx && mouseX < sx + 16 && mouseY >= sy && mouseY < sy + 16
                && menu.getCarried().isEmpty()) {
                var name = entry.item().getHoverName();
                var quantity = Component.translatable(PREFIX + "quantity", entry.count()).withColor(ACCENT & 0xffffff);
                var lines = menu.cabinet() ? List.of(name)
                    : controllerHints ? List.of(name, quantity, label("pad_take_help")) : List.of(name, quantity);
                int tooltipX = controllerHints ? leftPos + imageWidth - 10 : mouseX;
                int tooltipY = controllerHints ? topPos + 170 : mouseY;
                graphics.setTooltipForNextFrame(font, lines,
                    Optional.empty(), tooltipX, tooltipY);
            }
        }
    }

    @Override
    protected void ${storageLabels}(${hudGraphics} graphics, int mouseX, int mouseY) {
    }

    private void drawCount(${hudGraphics} graphics, int count, int x, int y) {
        String label = shortCount(count);
        int width = font.width(label) + 1;
        float scale = Math.min(1.0F, 15.0F / width);
        var pose = graphics.pose();
        pose.pushMatrix();
        pose.translate(x + 16, y + 16).scale(scale);
        graphics.${hudText}(font, label, -width, -font.lineHeight, TEXT, true);
        pose.popMatrix();
    }

    private void centered(${hudGraphics} graphics, Component value, int y) {
        graphics.${hudText}(font, value, leftPos + (imageWidth - font.width(value)) / 2, y, MUTED, false);
    }

    private static Component label(String key) {
        return Component.translatable(PREFIX + key);
    }

    private static String shortCount(int count) {
        return count < 1_000 ? Integer.toString(count) : count < 1_000_000 ? count / 1_000 + "k" : count / 1_000_000 + "m";
    }
}
