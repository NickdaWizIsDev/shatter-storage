package dev.shatterdev.shatterstorage;

import com.hypixel.hytale.codec.builder.BuilderCodec;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.protocol.InteractionType;
import com.hypixel.hytale.server.core.entity.InteractionContext;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.modules.interaction.interaction.CooldownHandler;
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.client.SimpleBlockInteraction;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkGrid;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.joml.Vector3i;

public final class OpenStorageHeartInteraction extends SimpleBlockInteraction {

    public static final BuilderCodec<OpenStorageHeartInteraction> CODEC = BuilderCodec.builder(
            OpenStorageHeartInteraction.class,
            OpenStorageHeartInteraction::new,
            SimpleBlockInteraction.CODEC
    ).documentation("Opens the Storage Heart interface for the connected chest network.").build();

    public OpenStorageHeartInteraction() {
    }

    @Override
    protected void interactWithBlock(
            World world,
            CommandBuffer<EntityStore> commandBuffer,
            InteractionType type,
            InteractionContext context,
            ItemStack itemInHand,
            ChunkGrid chunkGrid,
            Vector3i targetBlock,
            CooldownHandler cooldownHandler
    ) {
        Ref<EntityStore> entityRef = context.getEntity();
        if (entityRef == null || !entityRef.isValid()) {
            return;
        }
        Store<EntityStore> store = entityRef.getStore();
        Player player = commandBuffer.getComponent(entityRef, Player.getComponentType());
        PlayerRef playerRef = commandBuffer.getComponent(entityRef, PlayerRef.getComponentType());
        if (player == null || playerRef == null || !playerRef.isValid()) {
            return;
        }

        BlockPos heartPos = StorageNetworkScanner.resolveOrigin(chunkGrid, targetBlock.x, targetBlock.y, targetBlock.z);
        StorageHeartPage page = new StorageHeartPage(playerRef, heartPos);
        player.getPageManager().openCustomPage(entityRef, store, page);
    }

    @Override
    protected void simulateInteractWithBlock(
            InteractionType type,
            InteractionContext context,
            ItemStack itemInHand,
            World world,
            ChunkGrid chunkGrid,
            Vector3i targetBlock
    ) {
    }
}
