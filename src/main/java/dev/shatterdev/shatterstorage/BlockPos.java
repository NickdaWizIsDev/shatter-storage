package dev.shatterdev.shatterstorage;

public record BlockPos(int x, int y, int z) {

    public BlockPos[] neighbors6() {
        return new BlockPos[]{
                new BlockPos(x + 1, y, z),
                new BlockPos(x - 1, y, z),
                new BlockPos(x, y + 1, z),
                new BlockPos(x, y - 1, z),
                new BlockPos(x, y, z + 1),
                new BlockPos(x, y, z - 1)
        };
    }
}
