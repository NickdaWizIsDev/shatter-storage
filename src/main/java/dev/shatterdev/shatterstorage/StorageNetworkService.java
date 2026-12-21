package dev.shatterdev.shatterstorage;

import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.inventory.InventoryComponent;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.inventory.container.CombinedItemContainer;
import com.hypixel.hytale.server.core.inventory.container.ItemContainer;
import com.hypixel.hytale.server.core.inventory.container.SimpleItemContainer;
import com.hypixel.hytale.server.core.inventory.container.SortType;
import com.hypixel.hytale.server.core.inventory.transaction.ItemStackTransaction;
import com.hypixel.hytale.server.core.inventory.transaction.ListTransaction;
import com.hypixel.hytale.server.core.inventory.transaction.MoveTransaction;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

public final class StorageNetworkService {

    public enum SortMode {
        COUNT,
        NAME;

        public SortMode next() {
            return this == COUNT ? NAME : COUNT;
        }
    }

    public record AggregatedEntry(
            ItemStack prototype,
            long totalQuantity,
            String displayNameText,
            Message displayNameMessage
    ) {
    }

    private StorageNetworkService() {
    }

    public static List<AggregatedEntry> aggregateItems(
            StorageNetworkScanner.NetworkSnapshot snapshot,
            String language,
            String searchQuery,
            SortMode sortMode
    ) {
        List<ItemStack> prototypes = new ArrayList<>();
        List<Long> totals = new ArrayList<>();

        for (StorageNetworkScanner.ConnectedChest chest : snapshot.chests()) {
            SimpleItemContainer container = chest.container();
            short cap = container.getCapacity();
            for (short slot = 0; slot < cap; slot++) {
                ItemStack stack = container.getItemStack(slot);
                if (ItemStack.isEmpty(stack)) {
                    continue;
                }
                int matchIdx = -1;
                for (int i = 0; i < prototypes.size(); i++) {
                    if (ItemStack.isEquivalentType(prototypes.get(i), stack)) {
                        matchIdx = i;
                        break;
                    }
                }
                if (matchIdx >= 0) {
                    totals.set(matchIdx, totals.get(matchIdx) + stack.getQuantity());
                } else {
                    prototypes.add(stack.withQuantity(1));
                    totals.add((long) stack.getQuantity());
                }
            }
        }

        String normalizedQuery = searchQuery == null ? "" : searchQuery.trim().toLowerCase(Locale.ROOT);
        List<AggregatedEntry> entries = new ArrayList<>(prototypes.size());
        for (int i = 0; i < prototypes.size(); i++) {
            ItemStack proto = prototypes.get(i);
            ItemNameResolver.ResolvedName resolved = ItemNameResolver.resolveItemName(proto.getItemId(), language);
            if (!normalizedQuery.isEmpty()) {
                boolean matchesName = resolved.text().toLowerCase(Locale.ROOT).contains(normalizedQuery);
                boolean matchesId = proto.getItemId().toLowerCase(Locale.ROOT).contains(normalizedQuery);
                if (!matchesName && !matchesId) {
                    continue;
                }
            }
            entries.add(new AggregatedEntry(proto, totals.get(i), resolved.text(), resolved.message()));
        }

        if (sortMode == SortMode.NAME) {
            entries.sort(Comparator.comparing(AggregatedEntry::displayNameText, String.CASE_INSENSITIVE_ORDER)
                    .thenComparing(Comparator.comparingLong(AggregatedEntry::totalQuantity).reversed()));
        } else {
            entries.sort(Comparator.comparingLong(AggregatedEntry::totalQuantity).reversed()
                    .thenComparing(AggregatedEntry::displayNameText, String.CASE_INSENSITIVE_ORDER));
        }

        return entries;
    }

    public static CombinedItemContainer getPlayerCombinedInventory(
            Store<EntityStore> store,
            Ref<EntityStore> playerEntityRef
    ) {
        if (store == null || playerEntityRef == null || !playerEntityRef.isValid()) {
            return null;
        }
        return InventoryComponent.getCombined(store, playerEntityRef, InventoryComponent.HOTBAR_FIRST);
    }

    public static ItemContainer getPlayerSectionContainer(
            Store<EntityStore> store,
            Ref<EntityStore> playerEntityRef,
            int sectionId
    ) {
        if (store == null || playerEntityRef == null || !playerEntityRef.isValid()) {
            return null;
        }
        ComponentType<EntityStore, ? extends InventoryComponent> type =
                InventoryComponent.getComponentTypeById(sectionId);
        if (type == null) {
            return null;
        }
        InventoryComponent comp = store.getComponent(playerEntityRef, type);
        return comp != null ? comp.getInventory() : null;
    }

    public static ItemContainer[] toContainerArray(StorageNetworkScanner.NetworkSnapshot snapshot) {
        List<StorageNetworkScanner.ConnectedChest> chests = snapshot.chests();
        ItemContainer[] arr = new ItemContainer[chests.size()];
        for (int i = 0; i < chests.size(); i++) {
            arr[i] = chests.get(i).container();
        }
        return arr;
    }

    public static int withdrawToPlayer(
            StorageNetworkScanner.NetworkSnapshot snapshot,
            ItemStack prototype,
            int requestedAmount,
            CombinedItemContainer playerInventory
    ) {
        if (snapshot == null || prototype == null || requestedAmount <= 0 || playerInventory == null) {
            return 0;
        }
        int remaining = requestedAmount;
        int transferred = 0;

        for (StorageNetworkScanner.ConnectedChest chest : snapshot.chests()) {
            if (remaining <= 0) {
                break;
            }
            SimpleItemContainer container = chest.container();
            short cap = container.getCapacity();
            for (short slot = 0; slot < cap && remaining > 0; slot++) {
                ItemStack stack = container.getItemStack(slot);
                if (ItemStack.isEmpty(stack) || !ItemStack.isEquivalentType(prototype, stack)) {
                    continue;
                }
                int beforeQty = stack.getQuantity();
                int take = Math.min(remaining, beforeQty);
                container.moveItemStackFromSlot(slot, take, playerInventory);
                ItemStack after = container.getItemStack(slot);
                int afterQty = ItemStack.isEmpty(after) ? 0 : after.getQuantity();
                int moved = Math.max(0, beforeQty - afterQty);
                if (moved == 0) {
                    return transferred;
                }
                transferred += moved;
                remaining -= moved;
            }
        }
        return transferred;
    }

    public static void takeAllToPlayer(
            StorageNetworkScanner.NetworkSnapshot snapshot,
            CombinedItemContainer playerInventory
    ) {
        if (snapshot == null || snapshot.chests().isEmpty() || playerInventory == null) {
            return;
        }
        for (StorageNetworkScanner.ConnectedChest chest : snapshot.chests()) {
            chest.container().moveAllItemStacksTo(playerInventory);
        }
    }

    public static void depositFromContainerSlot(
            StorageNetworkScanner.NetworkSnapshot snapshot,
            ItemContainer sourceContainer,
            short slotIndex,
            int requestedAmount
    ) {
        if (snapshot == null || snapshot.chests().isEmpty() || sourceContainer == null || requestedAmount <= 0) {
            return;
        }
        if (slotIndex < 0 || slotIndex >= sourceContainer.getCapacity()) {
            return;
        }
        ItemStack stack = sourceContainer.getItemStack(slotIndex);
        if (ItemStack.isEmpty(stack)) {
            return;
        }
        int amount = Math.min(requestedAmount, stack.getQuantity());
        ItemContainer[] chestContainers = toContainerArray(snapshot);
        sourceContainer.moveItemStackFromSlot(slotIndex, amount, chestContainers);
    }

    public static void quickStackFromPlayer(
            StorageNetworkScanner.NetworkSnapshot snapshot,
            CombinedItemContainer playerInventory
    ) {
        if (snapshot == null || snapshot.chests().isEmpty() || playerInventory == null) {
            return;
        }
        ItemContainer[] chestContainers = toContainerArray(snapshot);
        ListTransaction<MoveTransaction<ItemStackTransaction>> ignored = playerInventory.quickStackTo(chestContainers);
        if (ignored != null) {
            ignored.succeeded();
        }
    }

    public static void putAllFromPlayer(
            StorageNetworkScanner.NetworkSnapshot snapshot,
            Store<EntityStore> store,
            Ref<EntityStore> playerEntityRef
    ) {
        if (snapshot == null || snapshot.chests().isEmpty() || store == null || playerEntityRef == null || !playerEntityRef.isValid()) {
            return;
        }
        List<ItemContainer> bagContainers = new ArrayList<>(2);
        ItemContainer storage = getPlayerSectionContainer(store, playerEntityRef, InventoryComponent.STORAGE_SECTION_ID);
        if (storage != null) {
            bagContainers.add(storage);
        }
        ItemContainer backpack = getPlayerSectionContainer(store, playerEntityRef, InventoryComponent.BACKPACK_SECTION_ID);
        if (backpack != null) {
            bagContainers.add(backpack);
        }
        if (bagContainers.isEmpty()) {
            return;
        }

        ItemContainer[] chestContainers = toContainerArray(snapshot);
        for (ItemContainer bag : bagContainers) {
            bag.moveAllItemStacksTo(chestContainers);
        }
    }

    public static void sortConnectedChests(StorageNetworkScanner.NetworkSnapshot snapshot, SortType sortType) {
        if (snapshot == null || snapshot.chests().isEmpty()) {
            return;
        }
        for (StorageNetworkScanner.ConnectedChest chest : snapshot.chests()) {
            chest.container().sortItems(sortType);
        }
    }
}
