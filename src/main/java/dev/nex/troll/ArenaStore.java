package dev.nex.troll;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Crash safety for room trolls. While a scene is built, its blocks and the player's return point are kept in
 * active-scenes.yml. If the server stops without cleaning up (crash, kill), the next start removes the leftover
 * blocks and sends the player back where they were when they next join.
 */
final class ArenaStore {
    private final JavaPlugin plugin;
    private final File file;
    private final YamlConfiguration data;

    ArenaStore(JavaPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "active-scenes.yml");
        this.data = YamlConfiguration.loadConfiguration(file);
    }

    void remember(TemporaryArena arena, UUID player, Location returnTo) {
        String path = "scenes." + arena.id;
        data.set(path + ".world", arena.world.getName());
        data.set(path + ".player", player.toString());
        data.set(path + ".return", returnTo);
        List<String> blocks = new ArrayList<>(arena.placedTypes.size());
        for (Map.Entry<Location, Material> entry : arena.placedTypes.entrySet()) {
            Location l = entry.getKey();
            blocks.add(l.getBlockX() + "," + l.getBlockY() + "," + l.getBlockZ() + "," + entry.getValue().name());
        }
        data.set(path + ".blocks", blocks);
        save();
    }

    void forget(TemporaryArena arena) {
        data.set("scenes." + arena.id, null);
        save();
    }

    /** Removes scenes left behind by an unclean shutdown. Call once on enable. */
    void recoverLeftovers() {
        ConfigurationSection scenes = data.getConfigurationSection("scenes");
        if (scenes == null) return;
        int cleared = 0;
        for (String id : scenes.getKeys(false)) {
            ConfigurationSection scene = scenes.getConfigurationSection(id);
            if (scene == null) continue;
            World world = Bukkit.getWorld(scene.getString("world", ""));
            if (world == null) continue; // keep it; the world may load later
            for (String entry : scene.getStringList("blocks")) {
                String[] parts = entry.split(",");
                if (parts.length != 4) continue;
                try {
                    Block block = world.getBlockAt(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]), Integer.parseInt(parts[2]));
                    Material placed = Material.matchMaterial(parts[3]);
                    // Scenes are only ever built in empty air, so clearing what we placed restores the world.
                    if (placed != null && block.getType() == placed) block.setType(Material.AIR, false);
                } catch (NumberFormatException ignored) { }
            }
            String player = scene.getString("player");
            Location returnTo = scene.getLocation("return");
            if (player != null && returnTo != null) data.set("returns." + player, returnTo);
            data.set("scenes." + id, null);
            cleared++;
        }
        if (cleared > 0) plugin.getLogger().info("Removed " + cleared + " troll scene(s) left over from an unclean shutdown.");
        save();
    }

    /** Where a player should be sent back to after an unclean shutdown, or null. Clears the entry. */
    Location takeReturn(UUID player) {
        String path = "returns." + player;
        Location location = data.getLocation(path);
        if (location != null) {
            data.set(path, null);
            save();
        }
        return location;
    }

    private void save() {
        try {
            if (!plugin.getDataFolder().exists()) plugin.getDataFolder().mkdirs();
            data.save(file);
        } catch (IOException ex) {
            plugin.getLogger().warning("Could not save active-scenes.yml: " + ex.getMessage());
        }
    }
}
