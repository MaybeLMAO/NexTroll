package dev.nex.troll;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.MultipleFacing;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * A sealed, temporary build placed in a verified empty (all-air) box. Every block it places is recorded
 * with the block that was there before, so {@link #restore()} puts the world back exactly as it was.
 */
final class TemporaryArena {
    final String id = UUID.randomUUID().toString();
    final World world;
    final int minX, minY, minZ, sizeX, sizeY, sizeZ;
    final Map<Location, BlockData> originalBlocks = new LinkedHashMap<>();
    final Map<Location, Material> placedTypes = new LinkedHashMap<>();
    final List<int[]> lights = new ArrayList<>();
    final Map<String, Location> points = new HashMap<>();
    Location spawn;

    TemporaryArena(World world, int minX, int minY, int minZ, int sizeX, int sizeY, int sizeZ) {
        this.world = world;
        this.minX = minX;
        this.minY = minY;
        this.minZ = minZ;
        this.sizeX = sizeX;
        this.sizeY = sizeY;
        this.sizeZ = sizeZ;
    }

    /** A location relative to the arena's minimum corner. */
    Location at(double lx, double ly, double lz) {
        return new Location(world, minX + lx, minY + ly, minZ + lz);
    }

    Location at(double lx, double ly, double lz, float yaw) {
        Location location = at(lx, ly, lz);
        location.setYaw(yaw);
        return location;
    }

    Block blockAt(int lx, int ly, int lz) {
        return world.getBlockAt(minX + lx, minY + ly, minZ + lz);
    }

    void set(int lx, int ly, int lz, Material material) {
        set(lx, ly, lz, material.createBlockData());
    }

    void set(int lx, int ly, int lz, BlockData data) {
        Block block = blockAt(lx, ly, lz);
        Location key = block.getLocation();
        originalBlocks.putIfAbsent(key, block.getBlockData().clone());
        block.setBlockData(data, false);
        placedTypes.put(key, data.getMaterial());
    }

    Material placedAt(int lx, int ly, int lz) {
        return placedTypes.get(blockAt(lx, ly, lz).getLocation());
    }

    void fill(int x1, int y1, int z1, int x2, int y2, int z2, Material material) {
        for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++)
            for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++)
                for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++) set(x, y, z, material);
    }

    /** Floor, four walls and a ceiling around the whole box, leaving the inside empty. */
    void shell(Material floor, Material walls, Material ceiling) {
        int mx = sizeX - 1, my = sizeY - 1, mz = sizeZ - 1;
        fill(0, 0, 0, mx, 0, mz, floor);
        fill(0, my, 0, mx, my, mz, ceiling);
        for (int y = 1; y < my; y++) {
            for (int x = 0; x <= mx; x++) { set(x, y, 0, walls); set(x, y, mz, walls); }
            for (int z = 1; z < mz; z++) { set(0, y, z, walls); set(mx, y, z, walls); }
        }
    }

    void light(int lx, int ly, int lz, Material material) {
        set(lx, ly, lz, material);
        lights.add(new int[]{lx, ly, lz});
    }

    /** Joins iron bars, panes and fences to their neighbours (blocks were placed without physics). */
    void connectPanes() {
        for (Map.Entry<Location, Material> entry : placedTypes.entrySet()) {
            Block block = entry.getKey().getBlock();
            if (!(block.getBlockData() instanceof MultipleFacing facing)) continue;
            for (BlockFace face : new BlockFace[]{BlockFace.NORTH, BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST}) {
                if (!facing.getAllowedFaces().contains(face)) continue;
                Block neighbour = block.getRelative(face);
                boolean connect = neighbour.getType() == block.getType()
                        || neighbour.getBlockData() instanceof MultipleFacing
                        || neighbour.getType().isOccluding();
                facing.setFace(face, connect);
            }
            block.setBlockData(facing, false);
        }
    }

    boolean containsBlock(Block block) {
        return block.getWorld().equals(world)
                && block.getX() >= minX && block.getX() < minX + sizeX
                && block.getY() >= minY && block.getY() < minY + sizeY
                && block.getZ() >= minZ && block.getZ() < minZ + sizeZ;
    }

    /** True when a player's position is inside the walls (not inside or beyond the shell). */
    boolean containsInterior(Location location) {
        if (location == null || location.getWorld() == null || !location.getWorld().equals(world)) return false;
        double x = location.getX(), y = location.getY(), z = location.getZ();
        return x >= minX + 1 && x < minX + sizeX - 1
                && y >= minY + 0.5 && y < minY + sizeY - 1
                && z >= minZ + 1 && z < minZ + sizeZ - 1;
    }

    /** Puts back every block this arena placed, unless something else has replaced it since. */
    void restore() {
        List<Map.Entry<Location, BlockData>> entries = new ArrayList<>(originalBlocks.entrySet());
        // Reverse order so attached blocks (signs, lanterns, doors) go before what they hang on.
        for (int i = entries.size() - 1; i >= 0; i--) {
            Map.Entry<Location, BlockData> entry = entries.get(i);
            Block block = entry.getKey().getBlock();
            Material placed = placedTypes.get(entry.getKey());
            if (placed != null && block.getType() == placed) block.setBlockData(entry.getValue(), false);
        }
    }

    static boolean isClear(World world, int minX, int minY, int minZ, int sizeX, int sizeY, int sizeZ) {
        for (int x = 0; x < sizeX; x++)
            for (int z = 0; z < sizeZ; z++)
                for (int y = 0; y < sizeY; y++)
                    if (!world.getBlockAt(minX + x, minY + y, minZ + z).getType().isAir()) return false;
        return true;
    }
}
