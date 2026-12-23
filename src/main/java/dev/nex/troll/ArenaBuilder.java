package dev.nex.troll;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Sign;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.type.Door;
import org.bukkit.block.data.type.Lantern;
import org.bukkit.block.data.type.Slab;
import org.bukkit.block.data.type.Stairs;
import org.bukkit.block.data.type.WallSign;
import org.bukkit.block.sign.Side;
import org.bukkit.entity.Player;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Random;

/** Builds the sealed scenes used by the room trolls. Every scene has a floor, walls and a ceiling. */
final class ArenaBuilder {
    enum Scene {
        BACKROOMS(25, 6, 25), HALLWAY(49, 6, 7), TRIAL(15, 8, 15), TIME_OUT(7, 6, 7),
        JAIL(7, 6, 10), VOID(7, 34, 7), EXECUTION(13, 9, 13);

        final int sizeX, sizeY, sizeZ;
        Scene(int sizeX, int sizeY, int sizeZ) { this.sizeX = sizeX; this.sizeY = sizeY; this.sizeZ = sizeZ; }
    }

    /** Hallway geometry: the player is kept within LOOP_HALF of the centre and shifted by LOOP_SHIFT. */
    static final int HALLWAY_CENTER = 24, LOOP_HALF = 6, LOOP_SHIFT = 12;
    /** Void shaft: below this local height the player is lifted by VOID_SHIFT blocks. */
    static final int VOID_LOOP_BELOW = 12, VOID_SHIFT = 20;

    private ArenaBuilder() {}

    /** Finds an empty box above the player and builds the scene there, or returns null when there is no room. */
    static TemporaryArena build(Player player, Scene scene, Random random) {
        TemporaryArena arena = findSpace(player, scene);
        if (arena == null) return null;
        switch (scene) {
            case BACKROOMS -> backrooms(arena, random);
            case HALLWAY -> hallway(arena);
            case TRIAL -> trial(arena);
            case TIME_OUT -> timeOut(arena);
            case JAIL -> jail(arena, random);
            case VOID -> voidShaft(arena);
            case EXECUTION -> execution(arena);
        }
        arena.connectPanes();
        return arena;
    }

    private static TemporaryArena findSpace(Player player, Scene scene) {
        World world = player.getWorld();
        int px = player.getLocation().getBlockX(), pz = player.getLocation().getBlockZ();
        int minX = px - scene.sizeX / 2, minZ = pz - scene.sizeZ / 2;
        int highest = world.getHighestBlockYAt(px, pz);
        int startY = Math.max(highest + 20, world.getMinHeight() + 8);
        int limit = world.getMaxHeight() - scene.sizeY - 2;
        for (int y = startY; y <= limit; y += 4) {
            if (TemporaryArena.isClear(world, minX, y, minZ, scene.sizeX, scene.sizeY, scene.sizeZ))
                return new TemporaryArena(world, minX, y, minZ, scene.sizeX, scene.sizeY, scene.sizeZ);
        }
        return null;
    }

    // ---------------------------------------------------------------- Backrooms: a random yellow maze

    private static void backrooms(TemporaryArena a, Random random) {
        a.shell(Material.YELLOW_TERRACOTTA, Material.SMOOTH_SANDSTONE, Material.WHITE_TERRACOTTA);
        for (int x = 1; x < a.sizeX - 1; x++)
            for (int z = 1; z < a.sizeZ - 1; z++)
                if (random.nextInt(18) == 0) a.set(x, 0, z, Material.BROWN_TERRACOTTA); // damp carpet stains
        int cells = 8; // 8x8 cells, 2-wide corridors, walls every 3 blocks
        boolean[][] eastOpen = new boolean[cells][cells], southOpen = new boolean[cells][cells];
        boolean[][] visited = new boolean[cells][cells];
        Deque<int[]> stack = new ArrayDeque<>();
        stack.push(new int[]{4, 4});
        visited[4][4] = true;
        while (!stack.isEmpty()) {
            int[] cell = stack.peek();
            List<int[]> options = new ArrayList<>();
            int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
            for (int[] d : dirs) {
                int nx = cell[0] + d[0], nz = cell[1] + d[1];
                if (nx >= 0 && nz >= 0 && nx < cells && nz < cells && !visited[nx][nz]) options.add(new int[]{nx, nz, d[0], d[1]});
            }
            if (options.isEmpty()) { stack.pop(); continue; }
            int[] next = options.get(random.nextInt(options.size()));
            if (next[2] == 1) eastOpen[cell[0]][cell[1]] = true;
            else if (next[2] == -1) eastOpen[next[0]][next[1]] = true;
            else if (next[3] == 1) southOpen[cell[0]][cell[1]] = true;
            else southOpen[next[0]][next[1]] = true;
            visited[next[0]][next[1]] = true;
            stack.push(new int[]{next[0], next[1]});
        }
        for (int i = 0; i < cells; i++) for (int j = 0; j < cells; j++) {
            // Knock out extra walls so it feels like open rooms, not a tidy maze.
            if (random.nextInt(3) == 0) eastOpen[i][j] = true;
            if (random.nextInt(3) == 0) southOpen[i][j] = true;
        }
        for (int i = 0; i <= cells; i++) for (int j = 0; j <= cells; j++)
            for (int y = 1; y <= 4; y++) a.set(i * 3, y, j * 3, Material.SMOOTH_SANDSTONE); // pillars
        for (int i = 0; i < cells - 1; i++) for (int j = 0; j < cells; j++) {
            if (eastOpen[i][j]) continue;
            int x = (i + 1) * 3;
            for (int z = j * 3 + 1; z <= j * 3 + 2; z++) for (int y = 1; y <= 4; y++) a.set(x, y, z, Material.SMOOTH_SANDSTONE);
        }
        for (int i = 0; i < cells; i++) for (int j = 0; j < cells - 1; j++) {
            if (southOpen[i][j]) continue;
            int z = (j + 1) * 3;
            for (int x = i * 3 + 1; x <= i * 3 + 2; x++) for (int y = 1; y <= 4; y++) a.set(x, y, z, Material.SMOOTH_SANDSTONE);
        }
        for (int i = 0; i < cells; i++) for (int j = 0; j < cells; j++)
            if ((i + j) % 2 == 0) a.light(i * 3 + 1 + random.nextInt(2), a.sizeY - 1, j * 3 + 1 + random.nextInt(2), Material.SEA_LANTERN);
        a.spawn = a.at(14.0, 1, 14.0);
    }

    // ---------------------------------------------------------------- Infinite hallway: a looping hotel corridor

    private static void hallway(TemporaryArena a) {
        int maxX = a.sizeX - 1, ceiling = a.sizeY - 1;
        for (int x = 0; x <= maxX; x++) {
            for (int z = 0; z < a.sizeZ; z++) {
                a.set(x, 0, z, (x + z) % 2 == 0 ? Material.RED_TERRACOTTA : Material.ORANGE_TERRACOTTA);
                a.set(x, ceiling, z, Material.DARK_OAK_PLANKS);
            }
            for (int y = 1; y < ceiling; y++) {
                Material inner = y == 1 ? Material.DARK_OAK_PLANKS : Material.BIRCH_PLANKS;
                a.set(x, y, 0, Material.DARK_OAK_PLANKS);
                a.set(x, y, 1, inner);
                a.set(x, y, 5, inner);
                a.set(x, y, 6, Material.DARK_OAK_PLANKS);
            }
        }
        for (int z = 2; z <= 4; z++) for (int y = 1; y < ceiling; y++) {
            a.set(0, y, z, Material.BLACK_CONCRETE);
            a.set(maxX, y, z, Material.BLACK_CONCRETE);
        }
        // Everything repeats every 6 blocks (doors alternate sides every 12), so the loop is invisible.
        for (int x = 2; x <= maxX - 2; x++) {
            int offset = Math.floorMod(x - HALLWAY_CENTER, 12);
            if (offset % 6 == 0 && x >= 8 && x <= maxX - 8) {
                Lantern lantern = (Lantern) Material.LANTERN.createBlockData();
                lantern.setHanging(true);
                a.set(x, ceiling - 1, 3, lantern);
            }
            if (offset == 3 || offset == 9) {
                boolean north = offset == 3;
                int wallZ = north ? 1 : 5;
                BlockFace facing = north ? BlockFace.SOUTH : BlockFace.NORTH;
                for (Bisected.Half half : Bisected.Half.values()) {
                    Door door = (Door) Material.DARK_OAK_DOOR.createBlockData();
                    door.setFacing(facing);
                    door.setHalf(half);
                    door.setHinge(Door.Hinge.LEFT);
                    a.set(x, half == Bisected.Half.BOTTOM ? 1 : 2, wallZ, door);
                }
                WallSign sign = (WallSign) Material.DARK_OAK_WALL_SIGN.createBlockData();
                sign.setFacing(facing);
                int signZ = north ? 2 : 4;
                a.set(x, 3, signZ, sign);
                writeSign(a.blockAt(x, 3, signZ), "", "Room 237", "", "");
            }
        }
        a.spawn = a.at(HALLWAY_CENTER + 0.5, 1, 3.5, -90f);
    }

    // ---------------------------------------------------------------- The trial: a courtroom with a dock

    private static void trial(TemporaryArena a) {
        a.shell(Material.SPRUCE_PLANKS, Material.DARK_OAK_PLANKS, Material.DARK_OAK_PLANKS);
        for (int y = 1; y < a.sizeY - 1; y++) for (int[] c : new int[][]{{1, 1}, {13, 1}, {1, 13}, {13, 13}})
            a.set(c[0], y, c[1], Material.STRIPPED_DARK_OAK_LOG);
        a.fill(4, 1, 1, 10, 1, 2, Material.DARK_OAK_PLANKS);  // raised platform behind the bench
        a.fill(4, 1, 3, 10, 2, 3, Material.DARK_OAK_PLANKS);  // the bench
        for (int x = 4; x <= 10; x++) {
            Slab slab = (Slab) Material.DARK_OAK_SLAB.createBlockData();
            slab.setType(Slab.Type.BOTTOM);
            a.set(x, 3, 3, slab);
        }
        for (int z = 5; z <= 11; z++) a.set(11, 1, z, Material.DARK_OAK_FENCE); // jury box rail
        for (int x = 6; x <= 8; x++) for (int z = 8; z <= 10; z++) {
            if (x == 7 && z == 9) continue;
            a.set(x, 1, z, Material.IRON_BARS); // the dock
            a.set(x, 2, z, Material.IRON_BARS);
        }
        for (int x = 2; x <= 4; x++) for (int z = 12; z <= 13; z++) seat(a, x, z);
        for (int x = 10; x <= 12; x++) for (int z = 12; z <= 13; z++) seat(a, x, z);
        for (int[] l : new int[][]{{3, 7}, {11, 7}, {7, 4}, {7, 12}}) {
            Lantern lantern = (Lantern) Material.LANTERN.createBlockData();
            lantern.setHanging(true);
            a.set(l[0], a.sizeY - 2, l[1], lantern);
        }
        a.light(7, a.sizeY - 1, 7, Material.SHROOMLIGHT);
        a.points.put("judge", a.at(7.5, 2, 1.5, 0f));
        a.points.put("prosecutor", a.at(2.5, 1, 6.5, -90f));
        double[][] jurors = {{12.5, 5.5}, {12.5, 7.5}, {12.5, 9.5}, {12.5, 11.5}, {13.5, 6.5}, {13.5, 10.5}};
        for (int i = 0; i < jurors.length; i++) a.points.put("juror" + i, a.at(jurors[i][0], 1, jurors[i][1], 90f));
        a.spawn = a.at(7.5, 1, 9.5, 180f);
    }

    private static void seat(TemporaryArena a, int x, int z) {
        Stairs stairs = (Stairs) Material.DARK_OAK_STAIRS.createBlockData();
        stairs.setFacing(BlockFace.SOUTH);
        a.set(x, 1, z, stairs);
    }

    // ---------------------------------------------------------------- Time out: a padded white room

    private static void timeOut(TemporaryArena a) {
        a.shell(Material.WHITE_WOOL, Material.WHITE_WOOL, Material.WHITE_WOOL);
        a.light(3, a.sizeY - 1, 3, Material.PEARLESCENT_FROGLIGHT);
        WallSign sign = (WallSign) Material.BIRCH_WALL_SIGN.createBlockData();
        sign.setFacing(BlockFace.SOUTH);
        a.set(3, 2, 1, sign);
        writeSign(a.blockAt(3, 2, 1), "TIME OUT", "", "Think about", "what you did.");
        a.spawn = a.at(3.5, 1, 4.5, 180f);
    }

    // ---------------------------------------------------------------- Jail cell: stone cell, bars, a guard outside

    private static void jail(TemporaryArena a, Random random) {
        Material[] stone = {Material.STONE_BRICKS, Material.STONE_BRICKS, Material.STONE_BRICKS, Material.CRACKED_STONE_BRICKS, Material.MOSSY_STONE_BRICKS};
        int mx = a.sizeX - 1, my = a.sizeY - 1, mz = a.sizeZ - 1;
        for (int x = 0; x <= mx; x++) for (int y = 0; y <= my; y++) for (int z = 0; z <= mz; z++) {
            boolean edge = x == 0 || x == mx || y == 0 || y == my || z == 0 || z == mz;
            if (edge) a.set(x, y, z, stone[random.nextInt(stone.length)]);
        }
        for (int x = 1; x <= 5; x++) for (int y = 1; y <= 4; y++) a.set(x, y, 5, Material.IRON_BARS);
        a.set(1, 1, 1, Material.HAY_BLOCK);
        a.set(1, 1, 2, Material.HAY_BLOCK);
        a.set(5, 1, 1, Material.CAULDRON);
        a.set(5, 4, 4, Material.IRON_CHAIN);
        a.set(5, 3, 4, Material.IRON_CHAIN);
        Lantern lantern = (Lantern) Material.LANTERN.createBlockData();
        lantern.setHanging(true);
        a.set(3, 4, 7, lantern);
        a.points.put("guard", a.at(3.5, 1, 7.5, 180f));
        a.spawn = a.at(3.5, 1, 2.5, 0f);
    }

    // ---------------------------------------------------------------- Void: a pitch-black shaft you fall down forever

    private static void voidShaft(TemporaryArena a) {
        a.shell(Material.BLACK_CONCRETE, Material.BLACK_CONCRETE, Material.BLACK_CONCRETE);
        a.spawn = a.at(3.5, a.sizeY - 4, 3.5);
    }

    // ---------------------------------------------------------------- Execution: a dark hall, a scaffold and a crowd

    private static void execution(TemporaryArena a) {
        a.shell(Material.POLISHED_BLACKSTONE, Material.POLISHED_BLACKSTONE_BRICKS, Material.POLISHED_BLACKSTONE_BRICKS);
        a.fill(5, 1, 5, 7, 1, 7, Material.DARK_OAK_PLANKS);
        for (int[] l : new int[][]{{2, 2}, {10, 2}, {2, 10}, {10, 10}}) {
            Lantern lantern = (Lantern) Material.SOUL_LANTERN.createBlockData();
            lantern.setHanging(true);
            a.set(l[0], a.sizeY - 2, l[1], lantern);
        }
        a.points.put("executioner", a.at(5.5, 2, 6.5, -90f));
        double[][] crowd = {{2.5, 2.5}, {10.5, 2.5}, {2.5, 10.5}, {10.5, 10.5}, {6.5, 1.5}, {6.5, 11.5}, {1.5, 6.5}, {11.5, 6.5}};
        for (int i = 0; i < crowd.length; i++) {
            Location spot = a.at(crowd[i][0], 1, crowd[i][1]);
            spot.setDirection(a.at(6.5, 2, 6.5).toVector().subtract(spot.toVector()));
            spot.setPitch(0);
            a.points.put("crowd" + i, spot);
        }
        a.spawn = a.at(6.5, 2, 6.5, 90f);
    }

    private static void writeSign(Block block, String... lines) {
        if (!(block.getState() instanceof Sign sign)) return;
        for (int i = 0; i < lines.length && i < 4; i++)
            sign.getSide(Side.FRONT).line(i, Component.text(lines[i], i == 0 && lines[0].equals("TIME OUT") ? NamedTextColor.DARK_RED : NamedTextColor.BLACK));
        sign.setWaxed(true);
        sign.update(true, false);
    }
}
