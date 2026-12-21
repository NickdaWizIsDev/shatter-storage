package dev.shatterdev.shatterstorage;

import com.hypixel.hytale.codec.Codec;
import com.hypixel.hytale.codec.KeyedCodec;
import com.hypixel.hytale.codec.builder.BuilderCodec;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.protocol.packets.interface_.CustomPageLifetime;
import com.hypixel.hytale.protocol.packets.interface_.CustomUIEventBindingType;
import com.hypixel.hytale.server.core.asset.type.item.config.Item;
import com.hypixel.hytale.server.core.entity.entities.player.pages.InteractiveCustomUIPage;
import com.hypixel.hytale.server.core.inventory.InventoryComponent;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.inventory.container.CombinedItemContainer;
import com.hypixel.hytale.server.core.inventory.container.ItemContainer;
import com.hypixel.hytale.server.core.inventory.container.SortType;
import com.hypixel.hytale.server.core.modules.item.ItemModule;
import com.hypixel.hytale.server.core.ui.builder.EventData;
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder;
import com.hypixel.hytale.server.core.ui.builder.UIEventBuilder;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

import java.util.List;

public final class StorageHeartPage extends InteractiveCustomUIPage<StorageHeartPage.StorageEventData> {

    private static final String PAGE_UI = "ShatterStorage/StorageHeartPage.ui";
    private static final String CARD_UI = "ShatterStorage/StorageItemCard.ui";
    private static final String SLOT_UI = "ShatterStorage/InventorySlot.ui";

    private static final String ACTION_SEARCH = "Search";
    private static final String ACTION_TAKE_ALL = "TakeAll";
    private static final String ACTION_PUT_ALL = "PutAll";
    private static final String ACTION_QUICK_STACK = "QuickStack";
    private static final String ACTION_AUTO_SORT = "AutoSort";
    private static final String ACTION_WITHDRAW_STACK = "WithdrawStack";
    private static final String ACTION_WITHDRAW_ONE = "WithdrawOne";
    private static final String ACTION_DEPOSIT_STORAGE_STACK = "DepositStorageStack";
    private static final String ACTION_DEPOSIT_STORAGE_ONE = "DepositStorageOne";
    private static final String ACTION_DEPOSIT_HOTBAR_STACK = "DepositHotbarStack";
    private static final String ACTION_DEPOSIT_HOTBAR_ONE = "DepositHotbarOne";

    private final BlockPos heartPos;
    private String searchQuery = "";
    private StorageNetworkService.SortMode sortMode = StorageNetworkService.SortMode.COUNT;
    private List<StorageNetworkService.AggregatedEntry> lastStoredEntries = List.of();

    public StorageHeartPage(PlayerRef playerRef, BlockPos heartPos) {
        super(playerRef, CustomPageLifetime.CanDismissOrCloseThroughInteraction, StorageEventData.CODEC);
        this.heartPos = heartPos;
    }

    @Override
    public void build(
            Ref<EntityStore> entityRef,
            UICommandBuilder cmd,
            UIEventBuilder events,
            Store<EntityStore> store
    ) {
        cmd.append(PAGE_UI);

        events.addEventBinding(
                CustomUIEventBindingType.ValueChanged,
                "#SearchInput",
                EventData.of("Action", ACTION_SEARCH).append("@SearchQuery", "#SearchInput.Value")
        );
        events.addEventBinding(
                CustomUIEventBindingType.Activating,
                "#TakeAllButton",
                EventData.of("Action", ACTION_TAKE_ALL),
                false
        );
        events.addEventBinding(
                CustomUIEventBindingType.Activating,
                "#PutAllButton",
                EventData.of("Action", ACTION_PUT_ALL),
                false
        );
        events.addEventBinding(
                CustomUIEventBindingType.Activating,
                "#QuickStackButton",
                EventData.of("Action", ACTION_QUICK_STACK),
                false
        );
        events.addEventBinding(
                CustomUIEventBindingType.Activating,
                "#AutosortButton",
                EventData.of("Action", ACTION_AUTO_SORT),
                false
        );

        populateGrids(entityRef, store, cmd, events);
    }

    @Override
    public void handleDataEvent(
            Ref<EntityStore> entityRef,
            Store<EntityStore> store,
            StorageEventData data
    ) {
        if (data == null || data.action == null) {
            return;
        }

        World world = store.getExternalData().getWorld();
        if (world == null) {
            return;
        }
        StorageNetworkScanner.NetworkSnapshot snapshot = StorageNetworkScanner.scan(world.getChunkStore(), heartPos);
        CombinedItemContainer playerInventory = StorageNetworkService.getPlayerCombinedInventory(store, entityRef);

        switch (data.action) {
            case ACTION_SEARCH -> {
                this.searchQuery = data.searchQuery != null ? data.searchQuery : "";
            }
            case ACTION_TAKE_ALL -> {
                StorageNetworkService.takeAllToPlayer(snapshot, playerInventory);
            }
            case ACTION_PUT_ALL -> {
                StorageNetworkService.putAllFromPlayer(snapshot, store, entityRef);
            }
            case ACTION_QUICK_STACK -> {
                StorageNetworkService.quickStackFromPlayer(snapshot, playerInventory);
            }
            case ACTION_AUTO_SORT -> {
                this.sortMode = this.sortMode.next();
                StorageNetworkService.sortConnectedChests(snapshot, SortType.NAME);
            }
            case ACTION_WITHDRAW_STACK, ACTION_WITHDRAW_ONE -> {
                int idx = parseIndex(data.indexStr);
                if (idx >= 0 && idx < lastStoredEntries.size() && playerInventory != null) {
                    StorageNetworkService.AggregatedEntry entry = lastStoredEntries.get(idx);
                    ItemStack proto = entry.prototype();
                    int amount = ACTION_WITHDRAW_ONE.equals(data.action) ? 1 : resolveMaxStack(proto);
                    StorageNetworkService.withdrawToPlayer(snapshot, proto, amount, playerInventory);
                }
            }
            case ACTION_DEPOSIT_STORAGE_STACK, ACTION_DEPOSIT_STORAGE_ONE -> {
                int slot = parseIndex(data.indexStr);
                ItemContainer storage = StorageNetworkService.getPlayerSectionContainer(
                        store, entityRef, InventoryComponent.STORAGE_SECTION_ID
                );
                if (storage != null && slot >= 0 && slot < storage.getCapacity()) {
                    ItemStack stack = storage.getItemStack((short) slot);
                    if (!ItemStack.isEmpty(stack)) {
                        int amount = ACTION_DEPOSIT_STORAGE_ONE.equals(data.action) ? 1 : stack.getQuantity();
                        StorageNetworkService.depositFromContainerSlot(snapshot, storage, (short) slot, amount);
                    }
                }
            }
            case ACTION_DEPOSIT_HOTBAR_STACK, ACTION_DEPOSIT_HOTBAR_ONE -> {
                int slot = parseIndex(data.indexStr);
                ItemContainer hotbar = StorageNetworkService.getPlayerSectionContainer(
                        store, entityRef, InventoryComponent.HOTBAR_SECTION_ID
                );
                if (hotbar != null && slot >= 0 && slot < hotbar.getCapacity()) {
                    ItemStack stack = hotbar.getItemStack((short) slot);
                    if (!ItemStack.isEmpty(stack)) {
                        int amount = ACTION_DEPOSIT_HOTBAR_ONE.equals(data.action) ? 1 : stack.getQuantity();
                        StorageNetworkService.depositFromContainerSlot(snapshot, hotbar, (short) slot, amount);
                    }
                }
            }
            default -> {
                return;
            }
        }

        UICommandBuilder cmd = new UICommandBuilder();
        UIEventBuilder events = new UIEventBuilder();
        populateGrids(entityRef, store, cmd, events);
        this.sendUpdate(cmd, events, false);
    }

    private void populateGrids(
            Ref<EntityStore> entityRef,
            Store<EntityStore> store,
            UICommandBuilder cmd,
            UIEventBuilder events
    ) {
        World world = store.getExternalData().getWorld();
        StorageNetworkScanner.NetworkSnapshot snapshot = world != null
                ? StorageNetworkScanner.scan(world.getChunkStore(), heartPos)
                : new StorageNetworkScanner.NetworkSnapshot(heartPos, List.of(), 0, 0, 0);

        String language = playerRef.getLanguage();
        List<StorageNetworkService.AggregatedEntry> storedEntries = StorageNetworkService.aggregateItems(
                snapshot, language, searchQuery, sortMode
        );
        this.lastStoredEntries = storedEntries;

        int chestCount = snapshot.chests().size();
        int connectorCount = snapshot.connectorCount();
        String chestWord = chestCount == 1 ? "Chest" : "Chests";
        String connWord = connectorCount == 1 ? "Connector" : "Connectors";
        String typeWord = storedEntries.size() == 1 ? "Item Type" : "Item Types";
        cmd.set("#NetworkStats.Text",
                chestCount + " " + chestWord
                        + "  |  " + connectorCount + " " + connWord
                        + "  |  " + snapshot.usedSlots() + " / " + snapshot.totalSlots() + " Slots"
                        + "  |  " + storedEntries.size() + " " + typeWord
        );

        cmd.clear("#StorageGrid");
        if (storedEntries.isEmpty()) {
            String emptyMsg;
            if (chestCount == 0) {
                emptyMsg = "No connected chests found. Place chests next to this Storage Heart or link them with Storage Connectors.";
            } else if (searchQuery != null && !searchQuery.isBlank()) {
                emptyMsg = "No stored items match \"" + searchQuery.trim() + "\".";
            } else {
                emptyMsg = "Connected chests are empty. Click an item in your inventory below to deposit it.";
            }
            cmd.set("#EmptyStateLabel.Text", emptyMsg);
            cmd.set("#EmptyStateLabel.Visible", true);
        } else {
            cmd.set("#EmptyStateLabel.Visible", false);
            for (int i = 0; i < storedEntries.size(); i++) {
                StorageNetworkService.AggregatedEntry entry = storedEntries.get(i);
                String prefix = "#StorageGrid[" + i + "]";
                cmd.append("#StorageGrid", CARD_UI);
                cmd.set(prefix + " #ItemSlot.ItemId", getSafeItemId(entry.prototype().getItemId()));
                cmd.set(prefix + " #ItemQuantity.Text", formatQuantity(entry.totalQuantity()));
                cmd.set(prefix + " #ItemName.Text", truncateName(entry.displayNameText(), 24));

                events.addEventBinding(
                        CustomUIEventBindingType.Activating,
                        prefix + " #CardButton",
                        EventData.of("Action", ACTION_WITHDRAW_STACK).append("Index", String.valueOf(i)),
                        false
                );
                events.addEventBinding(
                        CustomUIEventBindingType.RightClicking,
                        prefix + " #CardButton",
                        EventData.of("Action", ACTION_WITHDRAW_ONE).append("Index", String.valueOf(i)),
                        false
                );
            }
        }

        // Render normal 4x9 storage grid + 1x9 hotbar grid
        ItemContainer storage = StorageNetworkService.getPlayerSectionContainer(
                store, entityRef, InventoryComponent.STORAGE_SECTION_ID
        );
        ItemContainer hotbar = StorageNetworkService.getPlayerSectionContainer(
                store, entityRef, InventoryComponent.HOTBAR_SECTION_ID
        );

        populateNormalInventoryGrid(
                "#PlayerStorageGrid",
                storage,
                36,
                ACTION_DEPOSIT_STORAGE_STACK,
                ACTION_DEPOSIT_STORAGE_ONE,
                cmd,
                events
        );
        populateNormalInventoryGrid(
                "#PlayerHotbarGrid",
                hotbar,
                9,
                ACTION_DEPOSIT_HOTBAR_STACK,
                ACTION_DEPOSIT_HOTBAR_ONE,
                cmd,
                events
        );
    }

    private void populateNormalInventoryGrid(
            String gridSelector,
            ItemContainer container,
            int fallbackSlots,
            String stackAction,
            String oneAction,
            UICommandBuilder cmd,
            UIEventBuilder events
    ) {
        cmd.clear(gridSelector);
        int slotCount = container != null ? container.getCapacity() : fallbackSlots;
        for (int i = 0; i < slotCount; i++) {
            String prefix = gridSelector + "[" + i + "]";
            cmd.append(gridSelector, SLOT_UI);
            ItemStack stack = container != null ? container.getItemStack((short) i) : null;
            if (!ItemStack.isEmpty(stack)) {
                cmd.set(prefix + " #ItemSlot.ItemId", getSafeItemId(stack.getItemId()));
                cmd.set(prefix + " #ItemSlot.Visible", true);
                int qty = stack.getQuantity();
                cmd.set(prefix + " #ItemQuantity.Text", qty > 1 ? String.valueOf(qty) : "");

                events.addEventBinding(
                        CustomUIEventBindingType.Activating,
                        prefix + " #SlotButton",
                        EventData.of("Action", stackAction).append("Index", String.valueOf(i)),
                        false
                );
                events.addEventBinding(
                        CustomUIEventBindingType.RightClicking,
                        prefix + " #SlotButton",
                        EventData.of("Action", oneAction).append("Index", String.valueOf(i)),
                        false
                );
            } else {
                cmd.set(prefix + " #ItemSlot.Visible", false);
                cmd.set(prefix + " #ItemQuantity.Text", "");
                cmd.set(prefix + " #SlotButton.Disabled", true);
            }
        }
    }

    private static String getSafeItemId(String itemId) {
        return (itemId != null && ItemModule.exists(itemId)) ? itemId : "Unknown";
    }

    private static int resolveMaxStack(ItemStack prototype) {
        Item item = prototype.getItem();
        if (item != null && item.getMaxStack() > 0) {
            return item.getMaxStack();
        }
        return 100;
    }

    private static String formatQuantity(long qty) {
        if (qty >= 1_000_000L) {
            return String.format("%.1fM", qty / 1_000_000.0);
        }
        if (qty >= 10_000L) {
            return String.format("%.1fk", qty / 1_000.0);
        }
        return String.valueOf(qty);
    }

    private static String truncateName(String name, int maxLen) {
        if (name == null) {
            return "";
        }
        if (name.length() <= maxLen) {
            return name;
        }
        return name.substring(0, maxLen - 1) + "…";
    }

    private static int parseIndex(String indexStr) {
        if (indexStr == null || indexStr.isEmpty()) {
            return -1;
        }
        try {
            return Integer.parseInt(indexStr);
        } catch (NumberFormatException ignored) {
            return -1;
        }
    }

    public static final class StorageEventData {

        public static final BuilderCodec<StorageEventData> CODEC = BuilderCodec.builder(
                        StorageEventData.class, StorageEventData::new
                )
                .append(new KeyedCodec<>("Action", Codec.STRING),
                        (d, v) -> d.action = v,
                        d -> d.action)
                .add()
                .append(new KeyedCodec<>("Index", Codec.STRING),
                        (d, v) -> d.indexStr = v,
                        d -> d.indexStr)
                .add()
                .append(new KeyedCodec<>("@SearchQuery", Codec.STRING),
                        (d, v) -> d.searchQuery = v,
                        d -> d.searchQuery)
                .add()
                .build();

        private String action;
        private String indexStr;
        private String searchQuery;

        public StorageEventData() {
        }
    }
}
