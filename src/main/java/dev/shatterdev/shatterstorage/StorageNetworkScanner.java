package dev.shatterdev.shatterstorage;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.inventory.container.SimpleItemContainer;
import com.hypixel.hytale.server.core.modules.block.BlockModule;
import com.hypixel.hytale.server.core.modules.block.components.ItemContainerBlock;
import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockSection;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkGrid;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import com.hypixel.hytale.server.core.util.FillerBlockUtil;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class StorageNetworkScanner {

    public static final String STORAGE_HEART_ID = "Storage_Heart";
    public static final String STORAGE_CONNECTOR_ID = "Storage_Connector";
    public static final int MAX_VISITED_VOXELS = 4096;

    public record ConnectedChest(BlockPos origin, BlockType blockType, SimpleItemContainer container) {
    }

    public record NetworkSnapshot(
            BlockPos heartPos,
            List<ConnectedChest> chests,
            int connectorCount,
            int totalSlots,
            int usedSlots
    ) {
    }

    private StorageNetworkScanner() {
    }

    public static BlockPos resolveOrigin(ChunkGrid chunkGrid, int x, int y, int z) {
        if (chunkGrid == null) {
            return new BlockPos(x, y, z);
        }
        Store<ChunkStore> chunkStore = chunkGrid.getStore();
        if (chunkStore == null) {
            return new BlockPos(x, y, z);
        }
        Ref<ChunkStore> sectionRef = chunkGrid.getChunkSectionReferenceAtBlock(x, y, z);
        if (sectionRef == null || !sectionRef.isValid()) {
            return new BlockPos(x, y, z);
        }
        BlockSection section = chunkStore.getComponent(sectionRef, BlockSection.getComponentType());
        if (section == null) {
            return new BlockPos(x, y, z);
        }
        int filler = section.getFiller(x, y, z);
        if (filler == 0) {
            return new BlockPos(x, y, z);
        }
        return new BlockPos(
                x - FillerBlockUtil.unpackX(filler),
                y - FillerBlockUtil.unpackY(filler),
                z - FillerBlockUtil.unpackZ(filler)
        );
    }

    public static NetworkSnapshot scan(ChunkGrid chunkGrid, BlockPos heartPos) {
        if (chunkGrid == null || heartPos == null) {
            return new NetworkSnapshot(heartPos, List.of(), 0, 0, 0);
        }
        Store<ChunkStore> chunkStore = chunkGrid.getStore();
        if (chunkStore == null) {
            return new NetworkSnapshot(heartPos, List.of(), 0, 0, 0);
        }

        Set<BlockPos> visitedVoxels = new HashSet<>();
        Set<BlockPos> countedConnectors = new HashSet<>();
        Map<BlockPos, ConnectedChest> chestsByOrigin = new LinkedHashMap<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();

        visitedVoxels.add(heartPos);
        queue.add(heartPos);

        while (!queue.isEmpty() && visitedVoxels.size() < MAX_VISITED_VOXELS) {
            BlockPos current = queue.poll();
            for (BlockPos nb : current.neighbors6()) {
                if (visitedVoxels.contains(nb)) {
                    continue;
                }
                Ref<ChunkStore> sectionRef = chunkGrid.getChunkSectionReferenceAtBlock(nb.x(), nb.y(), nb.z());
                if (sectionRef == null || !sectionRef.isValid()) {
                    continue;
                }
                BlockSection section = chunkStore.getComponent(sectionRef, BlockSection.getComponentType());
                if (section == null) {
                    continue;
                }
                int blockId = section.get(nb.x(), nb.y(), nb.z());
                if (blockId == 0) {
                    continue;
                }

                int filler = section.getFiller(nb.x(), nb.y(), nb.z());
                int originX = nb.x() - FillerBlockUtil.unpackX(filler);
                int originY = nb.y() - FillerBlockUtil.unpackY(filler);
                int originZ = nb.z() - FillerBlockUtil.unpackZ(filler);
                BlockPos originPos = new BlockPos(originX, originY, originZ);

                Ref<ChunkStore> originSectionRef;
                BlockSection originSection;
                if (filler == 0) {
                    originSectionRef = sectionRef;
                    originSection = section;
                } else {
                    originSectionRef = chunkGrid.getChunkSectionReferenceAtBlock(originX, originY, originZ);
                    if (originSectionRef == null || !originSectionRef.isValid()) {
                        continue;
                    }
                    originSection = chunkStore.getComponent(originSectionRef, BlockSection.getComponentType());
                    if (originSection == null) {
                        continue;
                    }
                }

                int originBlockId = originSection.get(originX, originY, originZ);
                if (originBlockId == 0) {
                    originBlockId = blockId;
                }
                BlockType originBlockType = BlockType.getAssetMap().getAsset(originBlockId);
                if (originBlockType == null || originBlockType == BlockType.EMPTY) {
                    continue;
                }

                // Case A: Chest / ItemContainerBlock
                Ref<ChunkStore> blockEntityRef = BlockModule.getBlockEntity(
                        chunkStore, originSectionRef, originX, originY, originZ
                );
                if (blockEntityRef != null && blockEntityRef.isValid()) {
                    ItemContainerBlock containerBlock = chunkStore.getComponent(
                            blockEntityRef, ItemContainerBlock.getComponentType()
                    );
                    if (containerBlock != null) {
                        SimpleItemContainer itemContainer = containerBlock.getItemContainer();
                        if (itemContainer != null) {
                            if (visitedVoxels.add(nb)) {
                                queue.add(nb);
                            }
                            if (!chestsByOrigin.containsKey(originPos)) {
                                chestsByOrigin.put(originPos, new ConnectedChest(originPos, originBlockType, itemContainer));
                                enqueueMultiBlockParts(chunkGrid, chunkStore, originPos, visitedVoxels, queue);
                            }
                            continue;
                        }
                    }
                }

                // Case B: Storage_Connector or Storage_Heart
                String cleanId = ItemNameResolver.sanitizeBlockId(originBlockType);
                if (STORAGE_CONNECTOR_ID.equals(cleanId)) {
                    if (visitedVoxels.add(nb)) {
                        queue.add(nb);
                    }
                    countedConnectors.add(originPos);
                } else if (STORAGE_HEART_ID.equals(cleanId)) {
                    if (visitedVoxels.add(nb)) {
                        queue.add(nb);
                    }
                }
            }
        }

        List<ConnectedChest> chests = new ArrayList<>(chestsByOrigin.values());
        int totalSlots = 0;
        int usedSlots = 0;
        for (ConnectedChest chest : chests) {
            SimpleItemContainer container = chest.container();
            short cap = container.getCapacity();
            totalSlots += cap;
            for (short slot = 0; slot < cap; slot++) {
                ItemStack stack = container.getItemStack(slot);
                if (!ItemStack.isEmpty(stack)) {
                    usedSlots++;
                }
            }
        }

        return new NetworkSnapshot(heartPos, chests, countedConnectors.size(), totalSlots, usedSlots);
    }

    private static void enqueueMultiBlockParts(
            ChunkGrid chunkGrid,
            Store<ChunkStore> chunkStore,
            BlockPos origin,
            Set<BlockPos> visitedVoxels,
            ArrayDeque<BlockPos> queue
    ) {
        for (int dx = -2; dx <= 2; dx++) {
            for (int dy = -2; dy <= 2; dy++) {
                for (int dz = -2; dz <= 2; dz++) {
                    if (visitedVoxels.size() >= MAX_VISITED_VOXELS) {
                        return;
                    }
                    int vx = origin.x() + dx;
                    int vy = origin.y() + dy;
                    int vz = origin.z() + dz;
                    BlockPos candidate = new BlockPos(vx, vy, vz);
                    if (visitedVoxels.contains(candidate)) {
                        continue;
                    }
                    Ref<ChunkStore> sectionRef = chunkGrid.getChunkSectionReferenceAtBlock(vx, vy, vz);
                    if (sectionRef == null || !sectionRef.isValid()) {
                        continue;
                    }
                    BlockSection section = chunkStore.getComponent(sectionRef, BlockSection.getComponentType());
                    if (section == null || section.get(vx, vy, vz) == 0) {
                        continue;
                    }
                    int filler = section.getFiller(vx, vy, vz);
                    int ox = vx - FillerBlockUtil.unpackX(filler);
                    int oy = vy - FillerBlockUtil.unpackY(filler);
                    int oz = vz - FillerBlockUtil.unpackZ(filler);
                    if (ox == origin.x() && oy == origin.y() && oz == origin.z()) {
                        if (visitedVoxels.add(candidate)) {
                            queue.add(candidate);
                        }
                    }
                }
            }
        }
    }
}
