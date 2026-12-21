package dev.shatterdev.shatterstorage;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.command.system.CommandContext;
import com.hypixel.hytale.server.core.command.system.basecommands.AbstractPlayerCommand;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.inventory.container.CombinedItemContainer;
import com.hypixel.hytale.server.core.inventory.container.SimpleItemContainer;
import com.hypixel.hytale.server.core.modules.item.ItemModule;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

public final class StorageKitCommand extends AbstractPlayerCommand {

    public StorageKitCommand() {
        super("storagekit", "Gives a ShatterStorage starter testing kit.");
    }

    @Override
    protected void execute(
            CommandContext context,
            Store<EntityStore> store,
            Ref<EntityStore> ref,
            PlayerRef playerRef,
            World world
    ) {
        CombinedItemContainer inventory = StorageNetworkService.getPlayerCombinedInventory(store, ref);
        if (inventory == null) {
            context.sendMessage(Message.raw("Could not access your inventory."));
            return;
        }

        giveIfExists(store, ref, inventory, StorageNetworkScanner.STORAGE_HEART_ID, 2);
        giveIfExists(store, ref, inventory, StorageNetworkScanner.STORAGE_CONNECTOR_ID, 32);
        giveIfExists(store, ref, inventory, "Furniture_Crude_Chest_Small", 6);
        giveIfExists(store, ref, inventory, "Wood_Beech_Trunk", 50);
        giveIfExists(store, ref, inventory, "Wood_Softwood_Beam", 25);
        giveIfExists(store, ref, inventory, "Rock_Stone", 64);
        giveIfExists(store, ref, inventory, "Ore_Copper", 30);
        giveIfExists(store, ref, inventory, "Plant_Fruit_Apple", 16);

        context.sendMessage(Message.raw("ShatterStorage testing kit added to your inventory!"));
    }

    private static void giveIfExists(
            Store<EntityStore> store,
            Ref<EntityStore> ref,
            CombinedItemContainer inventory,
            String itemId,
            int quantity
    ) {
        if (!ItemModule.exists(itemId)) {
            return;
        }
        SimpleItemContainer.addOrDropItemStack(store, ref, inventory, new ItemStack(itemId, quantity));
    }
}
