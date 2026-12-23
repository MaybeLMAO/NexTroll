package dev.nex.troll;

import com.destroystokyo.paper.entity.Pathfinder;
import io.papermc.paper.datacomponent.item.ResolvableProfile;
import io.papermc.paper.entity.TeleportFlag;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Color;
import org.bukkit.Input;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Container;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Openable;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.AbstractVillager;
import org.bukkit.entity.Animals;
import org.bukkit.entity.Chicken;
import org.bukkit.entity.Cow;
import org.bukkit.entity.Creeper;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Rabbit;
import org.bukkit.entity.Sheep;
import org.bukkit.entity.Tameable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityDropItemEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.EntityPlaceEvent;
import org.bukkit.event.entity.ExplosionPrimeEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.hanging.HangingPlaceEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;

public final class NexTrollPlugin extends JavaPlugin implements Listener {
    static final String ENTITY_TAG = "nextroll";
    private static final String DEV_PERMISSION = "nextrolls.dev";
    private static final String NOTIFY_PERMISSION = "nex.troll.notify";
    private static final int MAX_DURATION = 3600;
    private static final String PREFIX = ChatColor.DARK_PURPLE + "[NexTroll] " + ChatColor.RESET;
    private static final String PLAYER_MENU = ChatColor.DARK_PURPLE + "Troll: Players";
    private static final String CATEGORY_MENU = ChatColor.DARK_PURPLE + "Troll: Categories";
    private static final String EFFECT_MENU = ChatColor.DARK_PURPLE + "Troll: Effects";

    private final Map<UUID, UUID> selectedTargets = new HashMap<>();
    private final Map<UUID, ActiveTroll> activeTrolls = new HashMap<>();
    private final Map<UUID, Long> cooldowns = new HashMap<>();
    private final Map<UUID, Integer> playerPages = new HashMap<>();
    private final Map<UUID, Integer> menuDurations = new HashMap<>();
    private final Map<UUID, Category> menuCategories = new HashMap<>();
    /** Lengths the menu's clock cycles through, in seconds; 0 = the configured default. Must stay sorted. */
    private static final int[] MENU_DURATIONS = {0, 10, 20, 30, 45, 60, 90, 120, 180, 300, 600};
    private final Map<UUID, Boolean> ghosts = new HashMap<>();
    private final Map<UUID, Boolean> pickupDisabled = new HashMap<>();
    private final Map<UUID, Long> fallProtection = new HashMap<>();
    private final Set<UUID> allowedTeleports = new HashSet<>();
    // Read from the async chat thread, so these two are concurrent.
    private final Set<UUID> villagerSpeakers = ConcurrentHashMap.newKeySet();
    private final Map<UUID, String> captchaCodes = new ConcurrentHashMap<>();
    private final Random random = new Random();
    private NamespacedKey modifierKey;
    private ArenaStore arenaStore;

    private enum Category { HARMLESS, MODERATION, EXTREME }
    private enum Troll {
        FAKE_OP("Fake OP", Category.HARMLESS), FAKE_BAN("Fake Ban", Category.HARMLESS),
        FAKE_DISCONNECT("Fake Disconnect", Category.HARMLESS), REVERSE_CONTROLS("Reverse Controls", Category.HARMLESS),
        RANDOM_SOUNDS("Random Sounds", Category.HARMLESS), FAKE_DIAMOND("Fake Diamond", Category.HARMLESS),
        CHICKEN_ARMY("Chicken Army", Category.HARMLESS), TINY_PLAYER("Tiny Player", Category.HARMLESS),
        GIANT_PLAYER("Giant Player", Category.HARMLESS), FAKE_HEROBRINE("Fake Herobrine", Category.HARMLESS),
        CREEPER_SURPRISE("Creeper Surprise", Category.HARMLESS), FAKE_DEATH("Fake Death", Category.HARMLESS),
        CONFUSION("Confusion", Category.HARMLESS), SLIPPERY_FEET("Slippery Feet", Category.HARMLESS),
        RANDOM_TELEPORT("Random Teleport", Category.HARMLESS), FAKE_ACHIEVEMENT("Fake Achievement", Category.HARMLESS),
        INVISIBLE_FRIEND("Invisible Friend", Category.HARMLESS), VILLAGER_LANGUAGE("Villager Language", Category.HARMLESS),
        FAKE_LIGHTNING("Fake Lightning", Category.HARMLESS), PARTY_MODE("Party Mode", Category.HARMLESS),
        LAG_SIMULATOR("Lag Simulator", Category.MODERATION), FAKE_ANTICHEAT("Fake AntiCheat", Category.MODERATION),
        PHANTOM_BLOCKS("Phantom Blocks", Category.MODERATION), FAKE_STAFF_WATCH("Fake Staff Watch", Category.MODERATION),
        INVENTORY_SHUFFLE("Inventory Shuffle", Category.MODERATION), MINING_FATIGUE("Mining Fatigue", Category.MODERATION),
        FAKE_COORDINATES("Fake Coordinates", Category.MODERATION), RANDOM_MOB_SOUNDS("Random Mob Sounds", Category.MODERATION),
        FLOATING("Floating", Category.MODERATION), JAIL_CELL("Jail Cell", Category.MODERATION),
        FAKE_WARNINGS("Fake Warnings", Category.MODERATION), SCREEN_SHAKE("Screen Shake", Category.MODERATION),
        FAKE_CAPTCHA("Fake CAPTCHA", Category.MODERATION), SLOW_MOTION("Slow Motion", Category.MODERATION),
        FAKE_INVENTORY_FULL("Fake Inventory Full", Category.MODERATION), GHOST_BLOCKS("Ghost Blocks", Category.MODERATION),
        FAKE_BAN_COUNTDOWN("Fake Ban Countdown", Category.MODERATION), MOB_TARGET("Mob Target", Category.MODERATION),
        SUSPICIOUS_PLAYER("Suspicious Player", Category.MODERATION), FAKE_CONSOLE("Fake Console", Category.MODERATION),
        THE_BACKROOMS("The Backrooms", Category.EXTREME), INFINITE_HALLWAY("Infinite Hallway", Category.EXTREME),
        THE_WATCHER("The Watcher", Category.EXTREME), VOID_EXPERIENCE("Void Experience", Category.EXTREME),
        THE_TRIAL("The Trial", Category.EXTREME), HEROBRINE_STALKING("Herobrine Stalking", Category.EXTREME),
        THE_MATRIX("The Matrix", Category.EXTREME), TIME_OUT("Time Out", Category.EXTREME),
        FAKE_WORLD_RESET("Fake World Reset", Category.EXTREME), THE_EXECUTION("The Execution", Category.EXTREME);

        final String label;
        final Category category;
        Troll(String label, Category category) { this.label = label; this.category = category; }
        String key() { return name().toLowerCase(Locale.ROOT).replace('_', '-'); }
        static Troll parse(String value) {
            String normalized = value.replace('-', '_').replace(' ', '_').toUpperCase(Locale.ROOT);
            for (Troll troll : values()) if (troll.name().equals(normalized) || troll.label.equalsIgnoreCase(value)) return troll;
            return null;
        }
    }

    /** Default lengths for effects that need more time than trolls.default-duration-seconds. */
    private static final Map<Troll, Integer> DEFAULT_DURATIONS = Map.ofEntries(
            Map.entry(Troll.THE_BACKROOMS, 30), Map.entry(Troll.INFINITE_HALLWAY, 30), Map.entry(Troll.THE_TRIAL, 26),
            Map.entry(Troll.JAIL_CELL, 20), Map.entry(Troll.VOID_EXPERIENCE, 20), Map.entry(Troll.THE_EXECUTION, 15),
            Map.entry(Troll.FAKE_CAPTCHA, 30), Map.entry(Troll.FAKE_BAN_COUNTDOWN, 13), Map.entry(Troll.FAKE_WORLD_RESET, 15),
            Map.entry(Troll.FAKE_CONSOLE, 12), Map.entry(Troll.THE_WATCHER, 30), Map.entry(Troll.HEROBRINE_STALKING, 30),
            Map.entry(Troll.FAKE_HEROBRINE, 25), Map.entry(Troll.CHICKEN_ARMY, 15), Map.entry(Troll.MOB_TARGET, 15),
            Map.entry(Troll.FAKE_DIAMOND, 20));

    private static final Sound[] SILLY_SOUNDS = {Sound.ENTITY_GHAST_SCREAM, Sound.ENTITY_ENDERMAN_SCREAM, Sound.ENTITY_CAT_AMBIENT,
            Sound.ENTITY_PIG_AMBIENT, Sound.ENTITY_VILLAGER_AMBIENT, Sound.BLOCK_GLASS_BREAK, Sound.BLOCK_WOODEN_DOOR_OPEN,
            Sound.ENTITY_ITEM_PICKUP, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, Sound.ENTITY_WITCH_CELEBRATE, Sound.BLOCK_NOTE_BLOCK_PLING,
            Sound.ENTITY_CHICKEN_AMBIENT};
    private static final Sound[] SCARY_MOB_SOUNDS = {Sound.ENTITY_ZOMBIE_AMBIENT, Sound.ENTITY_SKELETON_AMBIENT, Sound.ENTITY_SPIDER_AMBIENT,
            Sound.ENTITY_CREEPER_PRIMED, Sound.ENTITY_ENDERMAN_STARE, Sound.ENTITY_WARDEN_NEARBY_CLOSEST, Sound.AMBIENT_CAVE,
            Sound.ENTITY_CREEPER_HURT};
    private static final String[] BAN_REASONS = {"Being too good at the game", "Suspicious amounts of swag", "Illegal levels of drip",
            "Excessive bread consumption", "Punching trees without a permit", "Unauthorised fun"};
    private static final String[] DEATH_MESSAGES = {"%s fell out of the world", "%s was slain by Herobrine", "%s tried to swim in lava",
            "%s was blown up by Creeper", "%s hit the ground too hard", "%s was squashed by a falling anvil", "%s was pricked to death"};
    private static final String[][] ADVANCEMENTS = {{"Totally Legit", "Earned fair and square. Definitely."},
            {"Professional Noob", "Fall off the same cliff twice"}, {"Touch Grass", "Go outside. Please."},
            {"Dirt Collector", "Mine exactly one dirt block"}, {"Sleepless", "Forget to sleep for three days"},
            {"Main Character", "Believe the server revolves around you"}};
    private static final String[] CHARGES = {"stealing the last cookie", "excessive creeper hugging", "punching trees without a permit",
            "being suspiciously good at parkour", "placing dirt in a no-dirt zone", "first-degree jump scaring"};
    private static final String[] SENTENCES = {"ten seconds of shame", "community service: touching grass",
            "life in Minecraft prison (suspended)", "one formal apology to the chickens"};
    private static final String[] WARNING_REASONS = {"Excessive jumping", "Breathing too loudly", "Suspicious walking patterns",
            "Looking at blocks the wrong way", "Being a little too cool"};

    private static final class ActiveTroll {
        final Troll troll;
        final Location originalLocation;
        final int durationTicks;
        final Map<PotionEffectType, PotionEffect> previousEffects = new HashMap<>();
        final Set<Attribute> modifiedAttributes = new HashSet<>();
        final List<BukkitTask> tasks = new ArrayList<>();
        final List<UUID> entities = new ArrayList<>();
        final Set<Location> fakeBlocks = new HashSet<>();
        TemporaryArena arena;
        boolean frozen;
        boolean looping;
        long lastNotice;
        ItemStack[] inventoryBefore, inventoryShuffled;
        ActiveTroll(Troll troll, Location originalLocation, int durationTicks) {
            this.troll = troll;
            this.originalLocation = originalLocation;
            this.durationTicks = durationTicks;
        }
    }

    // =================================================================== lifecycle

    @Override public void onEnable() {
        saveDefaultConfig();
        modifierKey = new NamespacedKey(this, "troll-effect");
        arenaStore = new ArenaStore(this);
        arenaStore.recoverLeftovers();
        for (World world : Bukkit.getWorlds())
            for (Entity entity : world.getEntities())
                if (entity.getScoreboardTags().contains(ENTITY_TAG)) entity.remove();
        for (String command : List.of("troll", "undotroll", "ghost", "pickupoff")) {
            if (getCommand(command) != null) getCommand(command).setExecutor(this);
        }
        Bukkit.getPluginManager().registerEvents(this, this);
        for (Player player : Bukkit.getOnlinePlayers()) {
            updateVisibility(player);
            clearLeftovers(player);
        }
        getLogger().info("NexTroll enabled. All effects are temporary and are undone when they end.");
    }

    @Override public void onDisable() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            stopTroll(player);
            if (ghosts.getOrDefault(player.getUniqueId(), false)) setGhost(player, false, false);
        }
    }

    // =================================================================== commands and menus

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String name = command.getName().toLowerCase(Locale.ROOT);
        if (name.equals("ghost")) {
            if (!(sender instanceof Player player)) return tell(sender, "Only players can use this command.");
            if (!player.hasPermission("nexghost.use")) return tell(sender, "You do not have permission.");
            setGhost(player, !ghosts.getOrDefault(player.getUniqueId(), false), true);
            return true;
        }
        if (name.equals("pickupoff")) {
            if (!(sender instanceof Player player)) return tell(sender, "Only players can use this command.");
            if (!player.hasPermission("nexghost.use")) return tell(sender, "You do not have permission.");
            if (!ghosts.getOrDefault(player.getUniqueId(), false)) return tell(sender, "Enable /ghost first.");
            boolean disabled = !pickupDisabled.getOrDefault(player.getUniqueId(), true);
            pickupDisabled.put(player.getUniqueId(), disabled);
            return tell(sender, "Ghost item pickup " + (disabled ? "disabled" : "enabled") + ".");
        }
        if (!sender.hasPermission("nex.troll")) return tell(sender, "You do not have permission.");
        if (name.equals("undotroll")) {
            if (!(sender instanceof Player player)) return tell(sender, "Only players can use this command.");
            UUID targetId = selectedTargets.get(player.getUniqueId());
            Player target = targetId == null ? null : Bukkit.getPlayer(targetId);
            if (target == null) return tell(sender, "Your most recent target is not online.");
            if (stopTroll(target)) tell(sender, "Stopped the troll on " + target.getName() + ".");
            else tell(sender, target.getName() + " has no active troll.");
            return true;
        }
        if (args.length == 0) {
            if (!(sender instanceof Player player)) return tell(sender, "Use /troll list from console.");
            openPlayerMenu(player, 0);
            return true;
        }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "list" -> listTrolls(sender);
            case "player" -> {
                if (args.length < 3) return tell(sender, "Usage: /troll player <name> <troll> [duration]");
                Player target = Bukkit.getPlayerExact(args[1]);
                if (target == null) return tell(sender, "Player is not online.");
                // An optional last argument like 45, 45s or 2m sets the duration.
                Integer seconds = args.length >= 4 ? parseDuration(args[args.length - 1]) : null;
                Troll troll = Troll.parse(seconds != null ? join(Arrays.copyOf(args, args.length - 1), 2) : join(args, 2));
                if (troll == null) return tell(sender, "Unknown troll. Use /troll list.");
                selectedTargets.put(senderId(sender), target.getUniqueId());
                applyTroll(sender, target, troll, seconds);
            }
            case "random" -> {
                if (args.length < 2) return tell(sender, "Usage: /troll random <name> [duration]");
                Player target = Bukkit.getPlayerExact(args[1]);
                if (target == null) return tell(sender, "Player is not online.");
                Integer seconds = null;
                if (args.length >= 3) {
                    seconds = parseDuration(args[2]);
                    if (seconds == null) return tell(sender, "Duration must be a number of seconds, like 45, 45s or 2m.");
                }
                List<Troll> allowed = enabledTrolls(sender);
                if (allowed.isEmpty()) return tell(sender, "No enabled trolls are available to you.");
                selectedTargets.put(senderId(sender), target.getUniqueId());
                applyTroll(sender, target, allowed.get(random.nextInt(allowed.size())), seconds);
            }
            case "stop" -> {
                if (args.length < 2) return tell(sender, "Usage: /troll stop <name>");
                Player target = Bukkit.getPlayerExact(args[1]);
                if (target == null) return tell(sender, "Player is not online.");
                selectedTargets.put(senderId(sender), target.getUniqueId());
                if (stopTroll(target)) tell(sender, "Stopped the troll on " + target.getName() + ".");
                else tell(sender, target.getName() + " has no active troll.");
            }
            default -> tell(sender, "Use /troll, /troll player, /troll random, /troll list, or /troll stop.");
        }
        return true;
    }

    private void openPlayerMenu(Player viewer, int page) {
        List<Player> players = new ArrayList<>(Bukkit.getOnlinePlayers());
        players.remove(viewer);
        if (viewer.hasPermission(DEV_PERMISSION)) players.addFirst(viewer); // test on yourself
        Inventory inv = Bukkit.createInventory(null, 54, PLAYER_MENU);
        int start = Math.max(0, page) * 45;
        for (int i = start; i < Math.min(start + 45, players.size()); i++) {
            Player target = players.get(i);
            ItemStack head = new ItemStack(Material.PLAYER_HEAD);
            SkullMeta meta = (SkullMeta) head.getItemMeta();
            meta.setOwningPlayer(target);
            meta.setDisplayName(ChatColor.YELLOW + target.getName());
            head.setItemMeta(meta);
            inv.setItem(i - start, head);
        }
        if (page > 0) inv.setItem(45, menuItem(Material.ARROW, "Previous page"));
        inv.setItem(49, menuItem(Material.BARRIER, "Close"));
        if (start + 45 < players.size()) inv.setItem(53, menuItem(Material.ARROW, "Next page"));
        playerPages.put(viewer.getUniqueId(), page);
        viewer.openInventory(inv);
    }

    private void openCategoryMenu(Player viewer, Player target) {
        Inventory inv = Bukkit.createInventory(null, 27, CATEGORY_MENU);
        inv.setItem(11, menuItem(Material.SUNFLOWER, "Harmless", "Light pranks; inventory is always preserved."));
        inv.setItem(13, menuItem(Material.IRON_BARS, "Moderation", "Fake staff and anti-cheat scares."));
        inv.setItem(15, menuItem(Material.NETHER_STAR, "Extreme", "Sealed rooms and horror scenes."));
        inv.setItem(22, menuItem(Material.PLAYER_HEAD, "Target: " + target.getName()));
        viewer.openInventory(inv);
    }

    private void openEffectsMenu(Player viewer, Category category, Player target) {
        menuCategories.put(viewer.getUniqueId(), category);
        Integer chosen = menuDurations.get(viewer.getUniqueId());
        List<Troll> trolls = enabledTrolls(viewer).stream().filter(t -> t.category == category).toList();
        Inventory inv = Bukkit.createInventory(null, 54, EFFECT_MENU);
        for (int i = 0; i < Math.min(45, trolls.size()); i++) {
            Troll troll = trolls.get(i);
            inv.setItem(i, menuItem(category == Category.HARMLESS ? Material.FIREWORK_STAR : category == Category.MODERATION ? Material.IRON_INGOT : Material.NETHER_STAR,
                    troll.label, "Click to apply to " + target.getName(), "Duration: " + formatSeconds(chosen != null ? chosen : durationSeconds(troll))));
        }
        inv.setItem(45, menuItem(Material.CLOCK, "Duration: " + (chosen == null ? "Default" : formatSeconds(chosen)),
                "Left-click: longer", "Right-click: shorter", "Or use /troll player <name> <troll> <seconds>"));
        inv.setItem(49, menuItem(Material.ARROW, "Back"));
        inv.setItem(53, menuItem(Material.PLAYER_HEAD, "Target: " + target.getName()));
        viewer.openInventory(inv);
    }

    private static boolean isMenu(String title) {
        return title.equals(PLAYER_MENU) || title.equals(CATEGORY_MENU) || title.equals(EFFECT_MENU);
    }

    @EventHandler public void onMenuClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player viewer)) return;
        String title = event.getView().getTitle();
        if (!isMenu(title)) return;
        event.setCancelled(true);
        ItemStack item = event.getCurrentItem();
        if (item == null || !item.hasItemMeta()) return;
        String display = ChatColor.stripColor(item.getItemMeta().getDisplayName());
        if (title.equals(PLAYER_MENU)) {
            if (display.equals("Close")) { viewer.closeInventory(); return; }
            if (display.equals("Next page") || display.equals("Previous page")) {
                int page = playerPages.getOrDefault(viewer.getUniqueId(), 0) + (display.equals("Next page") ? 1 : -1);
                openPlayerMenu(viewer, Math.max(0, page)); return;
            }
            Player target = Bukkit.getPlayerExact(display);
            if (target != null) {
                selectedTargets.put(viewer.getUniqueId(), target.getUniqueId());
                openCategoryMenu(viewer, target);
            }
            return;
        }
        UUID targetId = selectedTargets.get(viewer.getUniqueId());
        Player target = targetId == null ? null : Bukkit.getPlayer(targetId);
        if (target == null) { viewer.closeInventory(); tell(viewer, "That player is no longer online."); return; }
        if (title.equals(CATEGORY_MENU)) {
            if (display.startsWith("Target:")) return;
            Category category = switch (display) { case "Harmless" -> Category.HARMLESS; case "Moderation" -> Category.MODERATION; case "Extreme" -> Category.EXTREME; default -> null; };
            if (category != null) openEffectsMenu(viewer, category, target);
            return;
        }
        if (display.equals("Back")) { openCategoryMenu(viewer, target); return; }
        if (display.startsWith("Duration:")) {
            // Cycle through the preset lengths; index 0 means "use the configured default".
            Integer current = menuDurations.get(viewer.getUniqueId());
            int index = current == null ? 0 : Math.max(0, Arrays.binarySearch(MENU_DURATIONS, current));
            index = Math.floorMod(index + (event.isRightClick() ? -1 : 1), MENU_DURATIONS.length);
            if (MENU_DURATIONS[index] == 0) menuDurations.remove(viewer.getUniqueId());
            else menuDurations.put(viewer.getUniqueId(), MENU_DURATIONS[index]);
            openEffectsMenu(viewer, menuCategories.getOrDefault(viewer.getUniqueId(), Category.HARMLESS), target);
            return;
        }
        Troll troll = Troll.parse(display);
        if (troll != null) { viewer.closeInventory(); applyTroll(viewer, target, troll, menuDurations.get(viewer.getUniqueId())); }
    }

    /** Without this, items dragged across the menu would land in it and be lost when it closes. */
    @EventHandler public void onMenuDrag(InventoryDragEvent event) {
        if (isMenu(event.getView().getTitle())) event.setCancelled(true);
    }

    // =================================================================== starting and stopping trolls

    /** @param chosenSeconds a duration picked by the sender, or null for the configured one */
    private void applyTroll(CommandSender sender, Player target, Troll troll, Integer chosenSeconds) {
        if (!isEnabled(troll)) { tell(sender, "That troll is disabled in config."); return; }
        if (troll.category == Category.MODERATION && !sender.hasPermission("nex.troll.moderation")) { tell(sender, "You need nex.troll.moderation."); return; }
        if (troll.category == Category.EXTREME && !sender.hasPermission("nex.troll.extreme")) { tell(sender, "You need nex.troll.extreme."); return; }
        // nextrolls.dev lets you test trolls on yourself, even if you are exempt. Other exempt players stay protected.
        boolean selfTest = target.equals(sender) && sender.hasPermission(DEV_PERMISSION);
        if (target.equals(sender) && !selfTest) { tell(sender, "You cannot troll yourself."); return; }
        String exempt = getConfig().getString("trolls.exempt-permission", "nex.troll.exempt");
        if (!selfTest && !exempt.isBlank() && target.hasPermission(exempt)) { tell(sender, target.getName() + " is exempt from trolls."); return; }
        long now = System.currentTimeMillis();
        UUID senderId = senderId(sender);
        long available = cooldowns.getOrDefault(senderId, 0L);
        if (now < available) { tell(sender, "Wait " + ((available - now + 999) / 1000) + "s before using another troll."); return; }
        cooldowns.put(senderId, now + getConfig().getLong("trolls.cooldown-seconds", 8) * 1000L);

        stopTroll(target);
        int seconds = chosenSeconds != null ? Math.max(1, Math.min(MAX_DURATION, chosenSeconds)) : durationSeconds(troll);
        ActiveTroll active = new ActiveTroll(troll, target.getLocation().clone(), seconds * 20);
        for (PotionEffectType type : potionTypes(troll)) {
            PotionEffect current = target.getPotionEffect(type);
            if (current != null) active.previousEffects.put(type, current);
        }
        activeTrolls.put(target.getUniqueId(), active);
        ArenaBuilder.Scene scene = sceneFor(troll);
        if (scene != null) {
            if (!enterScene(target, active, scene)) {
                activeTrolls.remove(target.getUniqueId());
                cooldowns.remove(senderId);
                tell(sender, "There is no empty space above " + target.getName() + " to build " + troll.label + ". Try again where there is open sky.");
                return;
            }
        } else {
            runEffect(target, troll, active);
        }
        active.tasks.add(Bukkit.getScheduler().runTaskLater(this, () -> {
            if (activeTrolls.get(target.getUniqueId()) == active) stopTroll(target);
        }, seconds * 20L));
        logTroll(sender.getName(), target.getName(), troll.label);
        notifyStaff(sender, target, ChatColor.YELLOW + sender.getName() + ChatColor.GRAY + " applied " + ChatColor.WHITE + troll.label
                + ChatColor.GRAY + " to " + ChatColor.YELLOW + target.getName() + ChatColor.GRAY + " for " + formatSeconds(seconds) + ".");
    }

    /**
     * The target is never told. The sender and online staff with nex.troll.notify see the message,
     * except the target themself (unless they trolled themself).
     */
    private void notifyStaff(CommandSender sender, Player target, String message) {
        tell(sender, message);
        for (Player staff : Bukkit.getOnlinePlayers()) {
            if (staff.equals(sender) || staff.equals(target) || !staff.hasPermission(NOTIFY_PERMISSION)) continue;
            tell(staff, message);
        }
        if (sender instanceof Player) getLogger().info(ChatColor.stripColor(message));
    }

    /** Undoes everything a troll did. Returns false when the player had no active troll. */
    private boolean stopTroll(Player target) {
        UUID id = target.getUniqueId();
        ActiveTroll active = activeTrolls.remove(id);
        villagerSpeakers.remove(id);
        captchaCodes.remove(id);
        if (active == null) return false;
        for (BukkitTask task : active.tasks) task.cancel();
        for (UUID entityId : active.entities) {
            Entity entity = Bukkit.getEntity(entityId);
            if (entity != null) entity.remove();
        }
        for (Location location : new ArrayList<>(active.fakeBlocks)) unfake(target, active, location);
        for (PotionEffectType type : potionTypes(active.troll)) {
            target.removePotionEffect(type);
            PotionEffect previous = active.previousEffects.get(type);
            if (previous != null) target.addPotionEffect(previous);
        }
        for (Attribute attribute : active.modifiedAttributes) {
            AttributeInstance instance = target.getAttribute(attribute);
            if (instance != null) instance.removeModifier(modifierKey);
        }
        restoreInventoryOrder(target, active);
        if (active.troll == Troll.FAKE_BAN || active.troll == Troll.FAKE_CAPTCHA || active.troll == Troll.FAKE_DEATH
                || active.troll == Troll.FAKE_DISCONNECT) target.resetTitle();
        boolean sendHome = active.arena != null || active.troll == Troll.RANDOM_TELEPORT;
        if (sendHome && target.isOnline() && !target.isDead()) {
            pluginTeleport(target, active.originalLocation);
            target.setVelocity(new Vector());
            target.setFallDistance(0);
        }
        if (active.arena != null) {
            active.arena.restore();
            arenaStore.forget(active.arena);
        }
        if (active.arena != null || active.troll == Troll.FLOATING) fallProtection.put(id, System.currentTimeMillis() + 10_000L);
        // The target is never told they were trolled; the effect just ends.
        return true;
    }

    private void finish(Player player, ActiveTroll active) {
        if (activeTrolls.get(player.getUniqueId()) == active) stopTroll(player);
    }

    private List<PotionEffectType> potionTypes(Troll troll) {
        return switch (troll) {
            case CONFUSION -> List.of(PotionEffectType.NAUSEA);
            case MINING_FATIGUE -> List.of(PotionEffectType.MINING_FATIGUE);
            case SLOW_MOTION -> List.of(PotionEffectType.SLOWNESS);
            case FLOATING -> List.of(PotionEffectType.LEVITATION);
            case SUSPICIOUS_PLAYER -> List.of(PotionEffectType.GLOWING);
            case FAKE_BAN, FAKE_DISCONNECT, FAKE_DEATH, THE_EXECUTION -> List.of(PotionEffectType.BLINDNESS);
            case INFINITE_HALLWAY, FAKE_WORLD_RESET -> List.of(PotionEffectType.DARKNESS);
            default -> List.of();
        };
    }

    private static ArenaBuilder.Scene sceneFor(Troll troll) {
        return switch (troll) {
            case THE_BACKROOMS -> ArenaBuilder.Scene.BACKROOMS;
            case INFINITE_HALLWAY -> ArenaBuilder.Scene.HALLWAY;
            case THE_TRIAL -> ArenaBuilder.Scene.TRIAL;
            case TIME_OUT -> ArenaBuilder.Scene.TIME_OUT;
            case JAIL_CELL -> ArenaBuilder.Scene.JAIL;
            case VOID_EXPERIENCE -> ArenaBuilder.Scene.VOID;
            case THE_EXECUTION -> ArenaBuilder.Scene.EXECUTION;
            default -> null;
        };
    }

    // =================================================================== effects that happen where the player stands

    private void runEffect(Player p, Troll t, ActiveTroll a) {
        String who = p.getName();
        int ticks = a.durationTicks;
        switch (t) {
            case FAKE_OP -> {
                p.sendMessage(ChatColor.GRAY + "" + ChatColor.ITALIC + "[Server: Made " + who + " a server operator]");
                p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.6f, 1.4f);
            }
            case FAKE_BAN -> {
                a.frozen = true;
                potion(p, PotionEffectType.BLINDNESS, ticks, 0);
                p.sendTitle(ChatColor.RED + "You are banned from this server.", ChatColor.GRAY + "Reason: " + pick(BAN_REASONS), 5, ticks, 10);
                p.playSound(p.getLocation(), Sound.BLOCK_ANVIL_LAND, 0.6f, 0.5f);
            }
            case FAKE_DISCONNECT -> {
                a.frozen = true;
                potion(p, PotionEffectType.BLINDNESS, 75, 0);
                p.sendTitle(ChatColor.WHITE + "Connection Lost", ChatColor.GRAY + "Internal Exception: java.net.SocketException: Connection reset", 0, 75, 0);
                later(p, a, 25, () -> p.sendActionBar(ChatColor.GRAY + "Reconnecting..."));
                later(p, a, 50, () -> p.sendActionBar(ChatColor.GRAY + "Reconnecting..."));
                later(p, a, 75, () -> finish(p, a));
            }
            case REVERSE_CONTROLS -> {
                modifier(p, a, Attribute.MOVEMENT_SPEED, -1.0);
                p.sendActionBar(ChatColor.YELLOW + "Your legs feel... backwards?");
                repeat(p, a, 1, 1, () -> reverseStep(p));
            }
            case RANDOM_SOUNDS -> repeat(p, a, 5, 20, () -> { if (random.nextInt(10) < 7) playAround(p, pick(SILLY_SOUNDS)); });
            case RANDOM_MOB_SOUNDS -> repeat(p, a, 5, 20, () -> { if (random.nextInt(10) < 7) playAround(p, pick(SCARY_MOB_SOUNDS)); });
            case FAKE_DIAMOND -> fakeDiamond(p, a);
            case CHICKEN_ARMY -> chickenArmy(p, a);
            case TINY_PLAYER -> {
                modifier(p, a, Attribute.SCALE, -0.75);
                p.playSound(p.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 0.6f, 1.8f);
                p.sendActionBar(ChatColor.LIGHT_PURPLE + "You feel... smaller.");
            }
            case GIANT_PLAYER -> {
                modifier(p, a, Attribute.SCALE, 1.5);
                p.playSound(p.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 0.6f, 0.5f);
                p.sendActionBar(ChatColor.LIGHT_PURPLE + "You feel... HUGE.");
            }
            case FAKE_HEROBRINE -> fakeHerobrine(p, a);
            case CREEPER_SURPRISE -> creeperSurprise(p, a);
            case FAKE_DEATH -> {
                a.frozen = true;
                potion(p, PotionEffectType.BLINDNESS, 70, 0);
                Bukkit.broadcast(Component.text(String.format(pick(DEATH_MESSAGES), who)));
                p.sendHurtAnimation(0);
                p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_HURT, 1f, 1f);
                p.sendTitle(ChatColor.RED + "You died!", ChatColor.WHITE + "Score: " + ChatColor.YELLOW + random.nextInt(1000), 0, 90, 10);
                later(p, a, 100, () -> finish(p, a));
            }
            case CONFUSION -> potion(p, PotionEffectType.NAUSEA, ticks, 0);
            case SLIPPERY_FEET -> {
                p.sendActionBar(ChatColor.AQUA + "Whoa, the ground is so slippery!");
                BlockData ice = Material.PACKED_ICE.createBlockData();
                repeat(p, a, 1, 2, () -> {
                    Block under = p.getLocation().getBlock().getRelative(BlockFace.DOWN);
                    for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                        Block block = under.getRelative(dx, 0, dz);
                        if (block.getType().isSolid() && block.getType().isOccluding() && !a.fakeBlocks.contains(block.getLocation()))
                            fake(p, a, block.getLocation(), ice);
                    }
                });
            }
            case RANDOM_TELEPORT -> {
                for (int i = 0; i < 3; i++) later(p, a, 1 + (long) i * ticks / 3, () -> {
                    Location spot = spotAround(p, 3, 6);
                    if (spot == null) return;
                    spot.setYaw(p.getLocation().getYaw());
                    spot.setPitch(p.getLocation().getPitch());
                    pluginTeleport(p, spot);
                    p.playSound(spot, Sound.ENTITY_ENDERMAN_TELEPORT, 0.6f, 1.2f);
                });
            }
            case FAKE_ACHIEVEMENT -> {
                String[] adv = ADVANCEMENTS[random.nextInt(ADVANCEMENTS.length)];
                Component hover = Component.text(adv[0], NamedTextColor.GREEN).appendNewline().append(Component.text(adv[1], NamedTextColor.GRAY));
                Bukkit.broadcast(Component.text(who + " has made the advancement ")
                        .append(Component.text("[" + adv[0] + "]", NamedTextColor.GREEN).hoverEvent(HoverEvent.showText(hover))));
                p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
            }
            case INVISIBLE_FRIEND -> invisibleFriend(p, a);
            case VILLAGER_LANGUAGE -> {
                villagerSpeakers.add(p.getUniqueId());
                p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_AMBIENT, 1f, 1f);
                p.sendActionBar(ChatColor.GREEN + "Hrmm? Hmm hrmm!");
            }
            case FAKE_LIGHTNING -> {
                p.getWorld().strikeLightningEffect(p.getLocation());
                for (int i = 1; i <= 2; i++) later(p, a, i * 15L, () ->
                        p.getWorld().strikeLightningEffect(p.getLocation().add(random.nextInt(9) - 4, 0, random.nextInt(9) - 4)));
            }
            case PARTY_MODE -> partyMode(p, a);
            case LAG_SIMULATOR -> lagSimulator(p, a);
            case FAKE_ANTICHEAT -> fakeAntiCheat(p, a);
            case FAKE_WARNINGS -> {
                for (int i = 1; i <= 3; i++) {
                    final int n = i;
                    later(p, a, 5 + (long) (i - 1) * ticks / 3, () -> {
                        p.sendMessage(ChatColor.RED + "" + ChatColor.BOLD + "WARNING " + ChatColor.DARK_GRAY + "» " + ChatColor.GRAY + "You have been warned by " + ChatColor.WHITE + "Console" + ChatColor.GRAY + ".");
                        p.sendMessage(ChatColor.GRAY + "Reason: " + ChatColor.WHITE + pick(WARNING_REASONS) + ChatColor.DARK_GRAY + " (" + n + "/3)");
                        p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1f, 0.5f);
                        if (n == 3) p.sendTitle(ChatColor.DARK_RED + "FINAL WARNING", ChatColor.GRAY + "Next offence: permanent ban", 5, 50, 10);
                    });
                }
            }
            case PHANTOM_BLOCKS -> phantomBlocks(p, a);
            case FAKE_STAFF_WATCH -> {
                p.sendMessage(ChatColor.GRAY + "" + ChatColor.ITALIC + "[Staff] A moderator started spectating you.");
                repeat(p, a, 1, 20, () -> p.sendActionBar(ChatColor.RED + "◉ " + ChatColor.GRAY + "You are being watched by staff"));
                repeat(p, a, 60, 60, () -> { if (random.nextBoolean()) playAround(p, Sound.ENTITY_PLAYER_BREATH); });
            }
            case INVENTORY_SHUFFLE -> {
                shuffleInventory(p, a);
                later(p, a, ticks / 2, () -> shuffleInventory(p, a));
            }
            case MINING_FATIGUE -> {
                potion(p, PotionEffectType.MINING_FATIGUE, ticks, 2);
                p.sendActionBar(ChatColor.GRAY + "Your arms feel heavy...");
            }
            case FAKE_COORDINATES -> repeat(p, a, 1, 10, () -> p.sendActionBar(ChatColor.GRAY + "XYZ: " + ChatColor.WHITE
                    + (random.nextInt(60_000_000) - 30_000_000) + " / " + (random.nextInt(380) - 64) + " / " + (random.nextInt(60_000_000) - 30_000_000)));
            case FLOATING -> {
                potion(p, PotionEffectType.LEVITATION, ticks, 0);
                p.sendActionBar(ChatColor.AQUA + "You feel lighter than air...");
            }
            case SCREEN_SHAKE -> {
                int[] tick = {0};
                repeat(p, a, 1, 2, () -> {
                    tick[0]++;
                    if (tick[0] % 20 < 10) {
                        p.sendHurtAnimation(random.nextFloat() * 360f);
                        if (tick[0] % 2 == 0) p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.6f, 0.5f);
                    }
                });
            }
            case FAKE_CAPTCHA -> {
                String code = randomCode();
                captchaCodes.put(p.getUniqueId(), code);
                a.frozen = true;
                p.sendTitle(ChatColor.YELLOW + "Are you a robot?", ChatColor.GRAY + "Type " + ChatColor.WHITE + code + ChatColor.GRAY + " in chat to continue", 5, ticks, 10);
                p.sendMessage(ChatColor.GOLD + "[Security] " + ChatColor.YELLOW + "Unusual activity detected. Type " + ChatColor.WHITE + ChatColor.BOLD + code
                        + ChatColor.YELLOW + " in chat to prove you are human.");
                repeat(p, a, 100, 100, () -> p.sendMessage(ChatColor.GOLD + "[Security] " + ChatColor.YELLOW + "Waiting for verification: " + ChatColor.WHITE + code));
            }
            case SLOW_MOTION -> potion(p, PotionEffectType.SLOWNESS, ticks, 2);
            case FAKE_INVENTORY_FULL -> p.sendActionBar(ChatColor.RED + "Inventory full!");
            case GHOST_BLOCKS -> ghostBlocks(p, a);
            case FAKE_BAN_COUNTDOWN -> {
                int count = Math.max(3, Math.min(10, ticks / 20 - 3));
                String reason = pick(BAN_REASONS);
                for (int i = 0; i <= count; i++) {
                    final int n = count - i;
                    later(p, a, 1 + i * 20L, () -> {
                        if (n > 0) {
                            p.sendTitle(ChatColor.RED + "Ban in " + n + "...", ChatColor.GRAY + "Reason: " + reason, 0, 25, 0);
                            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1f, 0.5f + n * 0.1f);
                        } else {
                            p.sendTitle(ChatColor.DARK_RED + "BANNED", ChatColor.GRAY + "Goodbye!", 0, 40, 10);
                            p.playSound(p.getLocation(), Sound.BLOCK_ANVIL_LAND, 1f, 0.6f);
                        }
                    });
                }
            }
            case MOB_TARGET -> mobTarget(p, a);
            case SUSPICIOUS_PLAYER -> {
                potion(p, PotionEffectType.GLOWING, ticks, 0);
                p.sendMessage(ChatColor.RED + "[Server] Your account has been flagged for suspicious activity. Please stay where you are while staff review your gameplay.");
                p.sendTitle(ChatColor.RED + "FLAGGED", ChatColor.GRAY + "Your account is under review", 5, 50, 10);
            }
            case FAKE_CONSOLE -> fakeConsole(p, a);
            case THE_WATCHER -> watcher(p, a);
            case HEROBRINE_STALKING -> herobrineStalking(p, a);
            case THE_MATRIX -> matrix(p, a);
            case FAKE_WORLD_RESET -> worldReset(p, a);
            default -> { } // room trolls are started by enterScene
        }
    }

    private void reverseStep(Player p) {
        Input input = p.getCurrentInput();
        int forward = (input.isForward() ? 1 : 0) - (input.isBackward() ? 1 : 0);
        int left = (input.isLeft() ? 1 : 0) - (input.isRight() ? 1 : 0);
        if ((forward == 0 && left == 0) || !p.isOnGround() || input.isJump()) return;
        double yaw = Math.toRadians(p.getLocation().getYaw());
        double fx = -Math.sin(yaw), fz = Math.cos(yaw), lx = Math.cos(yaw), lz = Math.sin(yaw);
        // Walking speed is set to zero, so the only movement is this push the opposite way to the keys.
        Vector push = new Vector(-forward * fx - left * lx, 0, -forward * fz - left * lz);
        if (push.lengthSquared() < 1.0E-4) return;
        push.normalize().multiply(input.isSprint() ? 0.26 : 0.2);
        p.setVelocity(new Vector(push.getX(), p.getVelocity().getY(), push.getZ()));
    }

    private void fakeDiamond(Player p, ActiveTroll a) {
        Location spot = spotAround(p, 3, 5);
        if (spot == null) spot = p.getLocation().add(forward(p.getLocation()).multiply(2));
        ItemDisplay diamond = spawnPrivate(p, a, spot.clone().add(0, 0.3, 0), ItemDisplay.class, d -> {
            d.setItemStack(new ItemStack(Material.DIAMOND));
            d.setBillboard(Display.Billboard.VERTICAL);
            d.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(0.45f, 0.45f, 0.45f), new AxisAngle4f()));
            d.setTeleportDuration(2);
        });
        p.sendMessage(ChatColor.AQUA + "Is that... a diamond?");
        Location[] base = {diamond.getLocation()};
        int[] tick = {0};
        repeat(p, a, 2, 2, () -> {
            if (!diamond.isValid()) return;
            tick[0]++;
            Location bob = base[0].clone().add(0, Math.sin(tick[0] * 0.3) * 0.08, 0);
            diamond.teleport(bob);
            if (near(p, bob, 1.6)) {
                // It always gets away just before it can be picked up.
                p.spawnParticle(Particle.POOF, bob, 6, 0.1, 0.1, 0.1, 0.01);
                p.playSound(bob, Sound.ENTITY_ITEM_PICKUP, 0.5f, 0.6f);
                Location next = spotAround(p, 4, 7);
                if (next != null) base[0] = next.add(0, 0.3, 0);
            }
        });
    }

    private void chickenArmy(Player p, ActiveTroll a) {
        List<Chicken> chickens = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            Location spot = spotAround(p, 3, 6);
            if (spot == null) continue;
            chickens.add(spawnPrivate(p, a, spot, Chicken.class, c -> { c.setInvulnerable(true); c.setEggLayTime(Integer.MAX_VALUE); }));
        }
        p.sendActionBar(ChatColor.GOLD + "The chickens have chosen you.");
        repeat(p, a, 10, 10, () -> {
            for (Chicken chicken : chickens) {
                if (!chicken.isValid() || !chicken.getWorld().equals(p.getWorld())) continue;
                Pathfinder pathfinder = chicken.getPathfinder();
                if (chicken.getLocation().distanceSquared(p.getLocation()) > 4) pathfinder.moveTo(p, 1.6);
                else pathfinder.stopPathfinding();
            }
            if (random.nextBoolean()) p.playSound(p.getLocation(), Sound.ENTITY_CHICKEN_AMBIENT, 1f, 0.8f + random.nextFloat() * 0.4f);
        });
    }

    private void fakeHerobrine(Player p, ActiveTroll a) {
        Location spot = spotInView(p, 14, 20);
        if (spot == null) spot = spotAround(p, 10, 16);
        if (spot == null) { p.playSound(p.getLocation(), Sound.AMBIENT_CAVE, 1f, 0.6f); return; }
        Mannequin herobrine = spawnFigure(p, a, faceToward(spot, p.getEyeLocation()), null);
        p.playSound(p.getLocation(), Sound.AMBIENT_CAVE, 1f, 0.6f);
        int[] seen = {0};
        repeat(p, a, 5, 5, () -> {
            if (!herobrine.isValid()) return;
            face(herobrine, p);
            if (isLookingAt(p, herobrine.getEyeLocation(), 12)) seen[0]++;
            if (near(p, herobrine.getLocation(), 9) || seen[0] >= 6) {
                herobrine.remove();
                p.playSound(p.getLocation(), Sound.AMBIENT_CAVE, 0.8f, 0.5f);
                later(p, a, 40, () -> finish(p, a));
            }
        });
    }

    private void creeperSurprise(Player p, ActiveTroll a) {
        Location spot = spotBehind(p, 2);
        if (spot == null) spot = p.getLocation().subtract(forward(p.getLocation()).multiply(2));
        Creeper creeper = spawnPrivate(p, a, faceToward(spot, p.getEyeLocation()), Creeper.class, c -> {
            c.setAI(false);
            c.setInvulnerable(true);
            c.setExplosionRadius(0);
        });
        p.playSound(spot, Sound.ENTITY_CREEPER_PRIMED, 1f, 0.5f);
        later(p, a, 30, () -> {
            Location at = creeper.getLocation();
            creeper.remove();
            p.spawnParticle(Particle.EXPLOSION_EMITTER, at, 1);
            p.playSound(at, Sound.ENTITY_GENERIC_EXPLODE, 1f, 1f);
            p.sendHurtAnimation(0);
        });
        later(p, a, 70, () -> finish(p, a));
    }

    private void invisibleFriend(Player p, ActiveTroll a) {
        Location[] last = {p.getLocation()};
        String[] lines = {"hi " + p.getName(), "can i follow you?", "wait for me", "i'm right behind you", "why won't you look at me", "hehe"};
        repeat(p, a, 8, 8, () -> {
            Location now = p.getLocation();
            if (now.getWorld().equals(last[0].getWorld()) && now.distanceSquared(last[0]) > 0.04) {
                Location behind = now.clone().subtract(forward(now).multiply(2));
                Block ground = behind.clone().subtract(0, 0.5, 0).getBlock();
                Sound step = ground.getType().isSolid() ? ground.getBlockData().getSoundGroup().getStepSound() : Sound.BLOCK_STONE_STEP;
                p.playSound(behind, step, 0.7f, 1f);
            }
            last[0] = now;
        });
        for (int i = 1; i <= 3; i++) {
            later(p, a, (long) i * a.durationTicks / 4, () -> {
                p.sendMessage(ChatColor.GRAY + "<???> " + ChatColor.WHITE + pick(lines));
                playAround(p, Sound.ENTITY_PLAYER_BREATH);
            });
        }
    }

    private void partyMode(Player p, ActiveTroll a) {
        Color[] colors = {Color.RED, Color.ORANGE, Color.YELLOW, Color.LIME, Color.AQUA, Color.BLUE, Color.FUCHSIA, Color.PURPLE};
        float[] notes = {0.5f, 0.6f, 0.7f, 0.8f, 0.9f, 1.0f, 1.2f, 1.5f, 2.0f};
        ChatColor[] rainbow = {ChatColor.RED, ChatColor.GOLD, ChatColor.YELLOW, ChatColor.GREEN, ChatColor.AQUA, ChatColor.BLUE, ChatColor.LIGHT_PURPLE};
        int[] tick = {0};
        repeat(p, a, 1, 4, () -> {
            tick[0]++;
            Location center = p.getLocation().add(0, 1, 0);
            p.getWorld().spawnParticle(Particle.DUST, center, 14, 1.2, 0.9, 1.2, new Particle.DustOptions(colors[random.nextInt(colors.length)], 1.4f));
            if (tick[0] % 2 == 0) p.getWorld().playSound(center, Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, notes[random.nextInt(notes.length)]);
            if (tick[0] % 5 == 0) {
                p.getWorld().spawnParticle(Particle.FIREWORK, center.clone().add(0, 2, 0), 30, 0.5, 0.5, 0.5, 0.15);
                p.getWorld().playSound(center, Sound.ENTITY_FIREWORK_ROCKET_BLAST, 0.7f, 1f);
            }
            p.sendActionBar(rainbow[tick[0] % rainbow.length] + "" + ChatColor.BOLD + "PARTY MODE!");
        });
    }

    private void lagSimulator(Player p, ActiveTroll a) {
        Deque<Location> history = new ArrayDeque<>();
        int[] tick = {0};
        int[] next = {30};
        repeat(p, a, 1, 1, () -> {
            tick[0]++;
            history.addLast(p.getLocation());
            if (history.size() > 25) history.removeFirst();
            if (tick[0] < next[0] || history.size() < 20 || p.getVehicle() != null) return;
            // Rubber-band back to where they stood a second ago.
            Location back = history.peekFirst().clone();
            if (back.getWorld().equals(p.getWorld()) && back.distanceSquared(p.getLocation()) > 1) {
                back.setYaw(p.getLocation().getYaw());
                back.setPitch(p.getLocation().getPitch());
                pluginTeleport(p, back);
            }
            history.clear();
            next[0] = tick[0] + 25 + random.nextInt(30);
        });
    }

    private void fakeAntiCheat(Player p, ActiveTroll a) {
        String[] checks = {"Speed (Type A)", "Fly (Type C)", "KillAura (Type B)", "Reach (Type A)", "Timer (Type D)", "Scaffold (Type E)"};
        Location[] mark = {p.getLocation()};
        int flags = 4;
        for (int i = 0; i < flags; i++) {
            final int violation = (i + 1) * (2 + random.nextInt(3));
            later(p, a, 10 + (long) i * Math.max(20, a.durationTicks - 30) / flags, () -> {
                p.sendMessage(ChatColor.DARK_GRAY + "[" + ChatColor.RED + "AC" + ChatColor.DARK_GRAY + "] " + ChatColor.WHITE + p.getName()
                        + ChatColor.GRAY + " failed " + ChatColor.WHITE + pick(checks) + ChatColor.GRAY + " VL: " + ChatColor.RED + violation);
                if (near(p, mark[0], 15) && p.getVehicle() == null) {
                    Location setback = mark[0].clone();
                    setback.setYaw(p.getLocation().getYaw());
                    setback.setPitch(p.getLocation().getPitch());
                    pluginTeleport(p, setback);
                    p.sendActionBar(ChatColor.RED + "Setback");
                }
                mark[0] = p.getLocation();
            });
        }
        later(p, a, a.durationTicks - 15L, () -> p.sendMessage(ChatColor.DARK_GRAY + "[" + ChatColor.RED + "AC" + ChatColor.DARK_GRAY + "] "
                + ChatColor.RED + p.getName() + " has been flagged for manual review."));
    }

    private void phantomBlocks(Player p, ActiveTroll a) {
        BlockData[] blocks = {Material.COBBLESTONE.createBlockData(), Material.OAK_PLANKS.createBlockData(), Material.STONE.createBlockData(), Material.DIRT.createBlockData()};
        repeat(p, a, 5, 12, () -> {
            Location front = p.getLocation().add(forward(p.getLocation()).multiply(1.8));
            Block own = p.getLocation().getBlock();
            BlockData data = blocks[random.nextInt(blocks.length)];
            for (int dy = 0; dy <= 1; dy++) {
                Block block = front.clone().add(0, dy, 0).getBlock();
                if (!block.getType().isAir() || block.equals(own) || block.equals(own.getRelative(BlockFace.UP))) continue;
                Location location = block.getLocation();
                fake(p, a, location, data);
                later(p, a, 30, () -> unfake(p, a, location));
            }
        });
    }

    private void ghostBlocks(Player p, ActiveTroll a) {
        List<Location> walls = new ArrayList<>();
        Location center = p.getLocation();
        for (int dx = -4; dx <= 4; dx++) for (int dy = 0; dy <= 4; dy++) for (int dz = -4; dz <= 4; dz++) {
            if (dx * dx + dy * dy + dz * dz > 20) continue;
            Block block = center.getBlock().getRelative(dx, dy, dz);
            if (block.getType().isSolid()) walls.add(block.getLocation());
        }
        BlockData air = Material.AIR.createBlockData();
        boolean[] hidden = {false};
        repeat(p, a, 1, 20, () -> {
            hidden[0] = !hidden[0];
            for (Location location : walls) {
                if (hidden[0]) fake(p, a, location, air);
                else unfake(p, a, location);
            }
            if (hidden[0]) p.playSound(p.getLocation(), Sound.BLOCK_BEACON_DEACTIVATE, 0.4f, 1.6f);
        });
    }

    private void mobTarget(Player p, ActiveTroll a) {
        List<Mob> fans = new ArrayList<>();
        for (Entity entity : p.getNearbyEntities(24, 12, 24)) {
            if (fans.size() >= 12) break;
            if (entity instanceof Mob mob && (mob instanceof Animals || mob instanceof AbstractVillager)
                    && !(mob instanceof Tameable tameable && tameable.isTamed())) fans.add(mob);
        }
        while (fans.size() < 5) {
            Location spot = spotAround(p, 6, 12);
            if (spot == null) break;
            Class<? extends Mob> type = random.nextBoolean() ? Cow.class : Sheep.class;
            fans.add(spawnPrivate(p, a, spot, type, mob -> mob.setInvulnerable(true)));
        }
        p.sendActionBar(ChatColor.GREEN + "You feel like you're being watched...");
        repeat(p, a, 1, 10, () -> {
            for (Mob mob : fans) {
                if (!mob.isValid() || !mob.getWorld().equals(p.getWorld())) continue;
                mob.lookAt(p);
                if (mob.getLocation().distanceSquared(p.getLocation()) > 6.25) mob.getPathfinder().moveTo(p, 1.25);
                else mob.getPathfinder().stopPathfinding();
            }
        });
    }

    private void fakeConsole(Player p, ActiveTroll a) {
        String name = p.getName();
        String[] lines = {
                ChatColor.GRAY + "Locating player data for " + name + "...",
                ChatColor.GRAY + "Found " + name + ".dat (" + (40 + random.nextInt(200)) + " KB)",
                ChatColor.GRAY + "Deleting inventory... 34%",
                ChatColor.GRAY + "Deleting inventory... 78%",
                ChatColor.GRAY + "Deleting inventory... 100%",
                ChatColor.RED + "[WARN]: Player data for " + name + " has been wiped."};
        DateTimeFormatter clock = DateTimeFormatter.ofPattern("HH:mm:ss");
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            later(p, a, 1 + i * 30L, () -> p.sendMessage(ChatColor.DARK_GRAY + "[" + LocalTime.now().format(clock) + " INFO]: " + line));
        }
    }

    private void watcher(Player p, ActiveTroll a) {
        // The Watcher looks exactly like you.
        ResolvableProfile self = ResolvableProfile.resolvableProfile(p.getPlayerProfile());
        double[] distance = {14};
        Mannequin[] figure = {null};
        int[] wait = {0};
        Runnable appear = () -> {
            Location spot = spotBehind(p, distance[0]);
            if (spot == null) spot = spotAround(p, (int) distance[0] - 2, (int) distance[0] + 2);
            if (spot != null) figure[0] = spawnFigure(p, a, faceToward(spot, p.getEyeLocation()), self);
        };
        appear.run();
        p.sendMessage(ChatColor.DARK_PURPLE + "" + ChatColor.ITALIC + "Something is watching you...");
        repeat(p, a, 5, 5, () -> {
            Mannequin current = figure[0];
            if (current == null || !current.isValid()) {
                if (--wait[0] <= 0) { appear.run(); wait[0] = 8; }
                return;
            }
            face(current, p);
            if (isLookingAt(p, current.getEyeLocation(), 15) || near(p, current.getLocation(), 3)) {
                current.remove();
                figure[0] = null;
                wait[0] = 8;
                distance[0] = Math.max(4, distance[0] - 2.5);
                p.playSound(p.getLocation(), Sound.AMBIENT_CAVE, 0.7f, 0.5f);
            }
        });
        repeat(p, a, 20, 20, () -> p.playSound(p.getLocation(), Sound.ENTITY_WARDEN_HEARTBEAT, (float) Math.max(0.2, 1.2 - distance[0] / 16), 1f));
    }

    private void herobrineStalking(Player p, ActiveTroll a) {
        Mannequin[] current = {null};
        int[] life = {0};
        p.sendMessage(ChatColor.GRAY + "" + ChatColor.ITALIC + "You feel like you're not alone...");
        repeat(p, a, 20, 5, () -> {
            Mannequin figure = current[0];
            if (figure != null && figure.isValid()) {
                face(figure, p);
                life[0] -= 5;
                if (life[0] <= 0 || isLookingAt(p, figure.getEyeLocation(), 12)) {
                    figure.remove();
                    current[0] = null;
                    p.playSound(p.getLocation(), Sound.ENTITY_ENDERMAN_STARE, 0.3f, 0.6f);
                }
                return;
            }
            if (random.nextInt(8) != 0) return;
            Location spot = random.nextInt(3) == 0 ? spotInView(p, 16, 22) : spotBehind(p, 5 + random.nextInt(4));
            if (spot == null) return;
            current[0] = spawnFigure(p, a, faceToward(spot, p.getEyeLocation()), null);
            life[0] = 40;
            p.playSound(spot, Sound.AMBIENT_CAVE, 0.5f, 0.6f);
        });
    }

    private void matrix(Player p, ActiveTroll a) {
        p.sendTitle(ChatColor.GREEN + "Wake up, " + p.getName() + "...", ChatColor.DARK_GREEN + "The Matrix has you.", 10, 60, 20);
        BlockData code = Material.LIME_CONCRETE.createBlockData();
        repeat(p, a, 1, 2, () -> {
            Location center = p.getLocation();
            for (int i = 0; i < 8; i++)
                p.spawnParticle(Particle.FALLING_DUST, center.clone().add(random.nextDouble() * 14 - 7, 4 + random.nextDouble() * 3, random.nextDouble() * 14 - 7), 1, 0, 0, 0, 0, code);
        });
        repeat(p, a, 1, 10, () -> {
            StringBuilder bits = new StringBuilder();
            for (int i = 0; i < 28; i++) bits.append(random.nextBoolean() ? '1' : '0');
            p.sendActionBar(ChatColor.GREEN + bits.toString());
            if (random.nextInt(3) == 0) p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BIT, 0.2f, 1.8f);
        });
        later(p, a, a.durationTicks / 3, () -> {
            p.sendMessage(ChatColor.GREEN + "Follow the white rabbit.");
            Location spot = spotAround(p, 3, 5);
            if (spot != null) spawnPrivate(p, a, spot, Rabbit.class, r -> { r.setRabbitType(Rabbit.Type.WHITE); r.setInvulnerable(true); });
        });
        later(p, a, a.durationTicks * 2L / 3, () -> p.sendMessage(ChatColor.GREEN + "Knock, knock, " + p.getName() + "."));
    }

    private void worldReset(Player p, ActiveTroll a) {
        int count = 10;
        p.sendMessage(ChatColor.RED + "[Server] " + ChatColor.YELLOW + "A full world reset will begin in " + count + " seconds.");
        for (int i = 0; i <= count; i++) {
            final int n = count - i;
            later(p, a, 1 + i * 20L, () -> {
                if (n > 0) {
                    p.sendTitle(ChatColor.RED + "" + n, ChatColor.GRAY + "World reset in progress", 0, 25, 0);
                    p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1f, 0.5f);
                    if (n <= 3 || n == 5) p.sendMessage(ChatColor.RED + "[Server] " + ChatColor.YELLOW + "World reset in " + n + "...");
                    return;
                }
                potion(p, PotionEffectType.DARKNESS, a.durationTicks, 0);
                p.sendTitle(ChatColor.DARK_RED + "RESETTING WORLD...", "", 0, 60, 10);
                p.playSound(p.getLocation(), Sound.BLOCK_BEACON_DEACTIVATE, 1f, 0.5f);
                // Everything around them vanishes (for them only), leaving a tiny island under their feet.
                BlockData air = Material.AIR.createBlockData();
                Block feet = p.getLocation().getBlock();
                for (int dx = -6; dx <= 6; dx++) for (int dy = -6; dy <= 6; dy++) for (int dz = -6; dz <= 6; dz++) {
                    if (dx * dx + dy * dy + dz * dz > 36) continue;
                    if (dy < 0 && Math.abs(dx) <= 1 && Math.abs(dz) <= 1) continue;
                    Block block = feet.getRelative(dx, dy, dz);
                    if (!block.getType().isAir()) fake(p, a, block.getLocation(), air);
                }
                later(p, a, 60, () -> p.sendTitle("", ChatColor.GRAY + "World reset complete.", 5, 40, 10));
            });
        }
    }

    // =================================================================== room trolls (sealed builds)

    private boolean enterScene(Player p, ActiveTroll a, ArenaBuilder.Scene scene) {
        TemporaryArena arena = ArenaBuilder.build(p, scene, random);
        if (arena == null) return false;
        a.arena = arena;
        arenaStore.remember(arena, p.getUniqueId(), a.originalLocation);
        if (p.isInsideVehicle()) p.leaveVehicle();
        Location spawn = arena.spawn.clone();
        spawn.setPitch(0);
        p.setFallDistance(0);
        pluginTeleport(p, spawn);
        p.setVelocity(new Vector());
        switch (scene) {
            case BACKROOMS -> backroomsScene(p, a);
            case HALLWAY -> hallwayScene(p, a);
            case TRIAL -> trialScene(p, a);
            case TIME_OUT -> {
                p.sendTitle(ChatColor.RED + "TIME OUT", ChatColor.GRAY + "Sit quietly for " + a.durationTicks / 20 + " seconds.", 5, 50, 10);
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1f, 0.5f);
                countdownBar(p, a, ChatColor.RED + "Time out: ");
            }
            case JAIL -> jailScene(p, a);
            case VOID -> voidScene(p, a);
            case EXECUTION -> executionScene(p, a);
        }
        return true;
    }

    private void countdownBar(Player p, ActiveTroll a, String label) {
        int[] left = {a.durationTicks / 20};
        repeat(p, a, 0, 20, () -> {
            p.sendActionBar(label + ChatColor.WHITE + left[0] + "s");
            left[0] = Math.max(0, left[0] - 1);
        });
    }

    private void backroomsScene(Player p, ActiveTroll a) {
        TemporaryArena arena = a.arena;
        p.sendTitle(ChatColor.YELLOW + "You noclipped out of reality", ChatColor.GRAY + "Level 0", 10, 60, 20);
        BlockData dark = Material.WHITE_TERRACOTTA.createBlockData();
        // Flickering lights are shown to this player only, so the real blocks never change.
        repeat(p, a, 20, 6, () -> {
            if (arena.lights.isEmpty() || random.nextInt(3) != 0) return;
            int[] l = arena.lights.get(random.nextInt(arena.lights.size()));
            Location light = arena.blockAt(l[0], l[1], l[2]).getLocation();
            fake(p, a, light, dark);
            later(p, a, 3 + random.nextInt(6), () -> unfake(p, a, light));
        });
        repeat(p, a, 10, 60, () -> p.playSound(p.getLocation(), Sound.BLOCK_BEACON_AMBIENT, 0.6f, 0.5f));
        Sound[] noises = {Sound.AMBIENT_CAVE, Sound.BLOCK_STONE_STEP, Sound.ENTITY_PLAYER_BREATH};
        repeat(p, a, 100, 80, () -> { if (random.nextBoolean()) playAround(p, pick(noises)); });
        later(p, a, a.durationTicks / 2, () -> p.sendMessage(ChatColor.DARK_GRAY + "" + ChatColor.ITALIC + "You hear footsteps somewhere in the maze..."));
    }

    private void hallwayScene(Player p, ActiveTroll a) {
        p.sendTitle(ChatColor.DARK_RED + "Room 237", ChatColor.GRAY + "The hallway never ends...", 10, 60, 20);
        potion(p, PotionEffectType.DARKNESS, a.durationTicks, 0);
        repeat(p, a, 60, 90, () -> {
            Location door = p.getLocation().add(random.nextBoolean() ? 6 : -6, 1, random.nextBoolean() ? 1.5 : -1.5);
            p.playSound(door, Sound.ENTITY_ZOMBIE_ATTACK_WOODEN_DOOR, 0.5f, 0.8f);
        });
        later(p, a, a.durationTicks / 2, () -> p.sendMessage(ChatColor.DARK_PURPLE + "" + ChatColor.ITALIC + "Come play with us, " + p.getName() + "..."));
    }

    private void trialScene(Player p, ActiveTroll a) {
        TemporaryArena arena = a.arena;
        Mannequin judge = spawnFigure(p, a, arena.points.get("judge"), null);
        judge.getEquipment().setItemInMainHand(new ItemStack(Material.MACE));
        judge.getEquipment().setChestplate(dyed(Material.LEATHER_CHESTPLATE, Color.BLACK));
        judge.getEquipment().setLeggings(dyed(Material.LEATHER_LEGGINGS, Color.BLACK));
        Mannequin prosecutor = spawnFigure(p, a, arena.points.get("prosecutor"), null);
        prosecutor.getEquipment().setChestplate(dyed(Material.LEATHER_CHESTPLATE, Color.GRAY));
        List<Mannequin> jurors = new ArrayList<>();
        for (int i = 0; i < 6; i++) jurors.add(spawnFigure(p, a, arena.points.get("juror" + i), profileFor(p, i)));
        String charge = pick(CHARGES), sentence = pick(SENTENCES);
        int d = a.durationTicks;
        String judgeTag = ChatColor.GOLD + "[Judge] " + ChatColor.WHITE;
        Runnable gavel = () -> {
            judge.swingMainHand();
            p.playSound(judge.getLocation(), Sound.ENTITY_ZOMBIE_ATTACK_WOODEN_DOOR, 0.8f, 1.4f);
        };
        gavel.run();
        p.sendTitle(ChatColor.GOLD + "ORDER IN THE COURT!", ChatColor.GRAY + "The Server v. " + p.getName(), 5, 50, 10);
        later(p, a, d * 12L / 100, () -> p.sendMessage(judgeTag + "We are here for the case of The Server versus " + p.getName() + "."));
        later(p, a, d * 25L / 100, () -> {
            prosecutor.swingMainHand();
            p.sendMessage(ChatColor.RED + "[Prosecutor] " + ChatColor.WHITE + "Your Honour, the defendant is accused of " + charge + ".");
        });
        later(p, a, d * 40L / 100, () -> {
            p.sendMessage(judgeTag + "How does the defendant plead?");
            p.sendActionBar(ChatColor.GRAY + "(You may not speak.)");
        });
        later(p, a, d * 50L / 100, () -> { gavel.run(); p.sendMessage(judgeTag + "Silence. The court will take that as guilty."); });
        later(p, a, d * 60L / 100, () -> p.sendMessage(judgeTag + "Members of the jury, what is your verdict?"));
        boolean[] drumRoll = {true};
        repeat(p, a, d * 60L / 100, 6, () -> { if (drumRoll[0]) p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASEDRUM, 0.8f, 1f); });
        later(p, a, d * 75L / 100, () -> {
            drumRoll[0] = false;
            for (Mannequin juror : jurors) if (juror.isValid()) juror.swingMainHand();
            p.sendTitle(ChatColor.DARK_RED + "GUILTY", ChatColor.GRAY + "The jury has spoken.", 0, 50, 10);
            p.playSound(p.getLocation(), Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 0.6f, 1.2f);
        });
        later(p, a, d * 85L / 100, () -> { gavel.run(); p.sendMessage(judgeTag + "I sentence you to " + sentence + ". Court is adjourned."); });
    }

    private void jailScene(Player p, ActiveTroll a) {
        Mannequin guard = spawnFigure(p, a, a.arena.points.get("guard"), null);
        guard.getEquipment().setHelmet(new ItemStack(Material.IRON_HELMET));
        guard.getEquipment().setChestplate(new ItemStack(Material.IRON_CHESTPLATE));
        guard.getEquipment().setItemInMainHand(new ItemStack(Material.IRON_SWORD));
        p.sendTitle(ChatColor.GRAY + "JAILED", ChatColor.WHITE + "Sentence: " + a.durationTicks / 20 + " seconds", 5, 50, 10);
        p.playSound(p.getLocation(), Sound.BLOCK_IRON_DOOR_CLOSE, 1f, 0.7f);
        countdownBar(p, a, ChatColor.GRAY + "Sentence: ");
        String[] lines = {"Behave yourself.", "No talking in the cells.", "Nice try.", "You're not going anywhere."};
        repeat(p, a, 80, 120, () -> {
            guard.swingMainHand();
            p.sendMessage(ChatColor.BLUE + "[Guard] " + ChatColor.WHITE + pick(lines));
        });
    }

    private void voidScene(Player p, ActiveTroll a) {
        p.sendTitle(ChatColor.DARK_PURPLE + "Falling into the void...", "", 5, 60, 20);
        repeat(p, a, 1, 1, () -> {
            Location center = p.getLocation();
            for (int i = 0; i < 3; i++)
                p.spawnParticle(Particle.END_ROD, center.clone().add(random.nextDouble() * 4 - 2, random.nextDouble() * 4 - 1, random.nextDouble() * 4 - 2), 0, 0, 1, 0, 0.8);
        });
        repeat(p, a, 0, 160, () -> p.playSound(p.getLocation(), Sound.ITEM_ELYTRA_FLYING, 0.6f, 0.6f));
        later(p, a, a.durationTicks / 2, () -> p.sendMessage(ChatColor.DARK_PURPLE + "" + ChatColor.ITALIC + "There is no bottom."));
    }

    private void executionScene(Player p, ActiveTroll a) {
        a.frozen = true;
        TemporaryArena arena = a.arena;
        Mannequin executioner = spawnFigure(p, a, arena.points.get("executioner"), null);
        executioner.getEquipment().setHelmet(dyed(Material.LEATHER_HELMET, Color.BLACK));
        executioner.getEquipment().setChestplate(dyed(Material.LEATHER_CHESTPLATE, Color.BLACK));
        executioner.getEquipment().setItemInMainHand(new ItemStack(Material.NETHERITE_AXE));
        for (int i = 0; i < 8; i++) spawnFigure(p, a, arena.points.get("crowd" + i), profileFor(p, i));
        p.sendTitle(ChatColor.DARK_RED + "THE EXECUTION", ChatColor.GRAY + "The crowd has gathered...", 10, 50, 10);
        repeat(p, a, 20, 10, () -> p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASEDRUM, 1f, 0.8f));
        later(p, a, 60, () -> p.sendMessage(ChatColor.DARK_RED + "[Executioner] " + ChatColor.GRAY + "Any last words, " + p.getName() + "?"));
        for (int i = 3; i >= 1; i--) {
            final int n = i;
            later(p, a, 100 + (3 - i) * 20L, () -> p.sendTitle(ChatColor.RED + "" + n, "", 0, 20, 0));
        }
        later(p, a, 160, () -> {
            executioner.swingMainHand();
            p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1f, 0.6f);
            p.playSound(p.getLocation(), Sound.BLOCK_ANVIL_LAND, 1f, 0.6f);
            potion(p, PotionEffectType.BLINDNESS, 50, 0);
            p.sendHurtAnimation(90);
            p.sendTitle(ChatColor.DARK_RED + "EXECUTED", "", 0, 50, 10);
        });
    }

    // =================================================================== helpers

    private void repeat(Player p, ActiveTroll a, long delay, long period, Runnable action) {
        BukkitTask task = new BukkitRunnable() {
            @Override public void run() {
                if (!isCurrent(p, a)) { cancel(); return; }
                action.run();
            }
        }.runTaskTimer(this, delay, period);
        a.tasks.add(task);
    }

    private void later(Player p, ActiveTroll a, long delay, Runnable action) {
        a.tasks.add(Bukkit.getScheduler().runTaskLater(this, () -> { if (isCurrent(p, a)) action.run(); }, Math.max(1, delay)));
    }

    private boolean isCurrent(Player p, ActiveTroll a) {
        return p.isOnline() && activeTrolls.get(p.getUniqueId()) == a;
    }

    private void potion(Player p, PotionEffectType type, int ticks, int amplifier) {
        p.addPotionEffect(new PotionEffect(type, Math.max(1, ticks), amplifier, false, false, false));
    }

    /** Attribute changes use one named modifier, so they can always be removed (even after a crash). */
    private void modifier(Player p, ActiveTroll a, Attribute attribute, double amount) {
        AttributeInstance instance = p.getAttribute(attribute);
        if (instance == null) return;
        instance.removeModifier(modifierKey);
        instance.addModifier(new AttributeModifier(modifierKey, amount, AttributeModifier.Operation.MULTIPLY_SCALAR_1));
        a.modifiedAttributes.add(attribute);
    }

    private void clearLeftovers(Player player) {
        for (Attribute attribute : List.of(Attribute.SCALE, Attribute.MOVEMENT_SPEED)) {
            AttributeInstance instance = player.getAttribute(attribute);
            if (instance != null && instance.getModifier(modifierKey) != null) instance.removeModifier(modifierKey);
        }
        Location home = arenaStore.takeReturn(player.getUniqueId());
        if (home != null) {
            pluginTeleport(player, home);
            player.setFallDistance(0);
        }
    }

    private void fake(Player p, ActiveTroll a, Location blockLocation, BlockData data) {
        a.fakeBlocks.add(blockLocation);
        p.sendBlockChange(blockLocation, data);
    }

    private void unfake(Player p, ActiveTroll a, Location blockLocation) {
        if (a.fakeBlocks.remove(blockLocation) && p.isOnline() && p.getWorld().equals(blockLocation.getWorld()))
            p.sendBlockChange(blockLocation, blockLocation.getBlock().getBlockData());
    }

    private void shuffleInventory(Player p, ActiveTroll a) {
        PlayerInventory inventory = p.getInventory();
        ItemStack[] before = copy(inventory.getStorageContents());
        List<ItemStack> items = new ArrayList<>(Arrays.asList(copy(before)));
        Collections.shuffle(items, random);
        ItemStack[] after = items.toArray(new ItemStack[0]);
        inventory.setStorageContents(after);
        if (a.inventoryBefore == null) a.inventoryBefore = before;
        a.inventoryShuffled = copy(after);
        p.playSound(p.getLocation(), Sound.ENTITY_ITEM_PICKUP, 1f, 0.5f);
        p.sendActionBar(ChatColor.YELLOW + "Huh? Where did everything go?");
    }

    /** Puts the original order back, but only if the player has not touched their inventory since. */
    private void restoreInventoryOrder(Player p, ActiveTroll a) {
        if (a.inventoryBefore == null || !p.isOnline()) return;
        if (Arrays.equals(p.getInventory().getStorageContents(), a.inventoryShuffled)) p.getInventory().setStorageContents(a.inventoryBefore);
    }

    private static ItemStack[] copy(ItemStack[] items) {
        ItemStack[] result = new ItemStack[items.length];
        for (int i = 0; i < items.length; i++) result[i] = items[i] == null ? null : items[i].clone();
        return result;
    }

    private <T extends Entity> T spawnPrivate(Player viewer, ActiveTroll a, Location at, Class<T> type, Consumer<? super T> setup) {
        T entity = at.getWorld().spawn(at, type, e -> {
            e.setVisibleByDefault(false);
            e.setPersistent(false);
            e.addScoreboardTag(ENTITY_TAG);
            if (e instanceof LivingEntity living) living.setCollidable(false);
            setup.accept(e);
        });
        viewer.showEntity(this, entity);
        a.entities.add(entity.getUniqueId());
        return entity;
    }

    private Mannequin spawnFigure(Player viewer, ActiveTroll a, Location at, ResolvableProfile profile) {
        return spawnPrivate(viewer, a, at, Mannequin.class, m -> {
            m.setInvulnerable(true);
            m.setSilent(true);
            m.setImmovable(true);
            m.setDescription(null);
            if (profile != null) m.setProfile(profile);
        });
    }

    /** Skins of other online players, so the jury and crowd look like people from the server. */
    private ResolvableProfile profileFor(Player viewer, int index) {
        List<Player> others = new ArrayList<>(Bukkit.getOnlinePlayers());
        others.remove(viewer);
        if (others.isEmpty()) return null;
        return ResolvableProfile.resolvableProfile(others.get(index % others.size()).getPlayerProfile());
    }

    private static ItemStack dyed(Material leather, Color color) {
        ItemStack stack = new ItemStack(leather);
        if (stack.getItemMeta() instanceof LeatherArmorMeta meta) {
            meta.setColor(color);
            stack.setItemMeta(meta);
        }
        return stack;
    }

    private void face(LivingEntity entity, Player target) {
        Location look = faceToward(entity.getLocation(), target.getEyeLocation());
        entity.setRotation(look.getYaw(), look.getPitch());
    }

    private static Location faceToward(Location from, Location target) {
        Location result = from.clone();
        Vector direction = target.toVector().subtract(from.clone().add(0, 1.6, 0).toVector());
        if (direction.lengthSquared() > 1.0E-4) result.setDirection(direction);
        return result;
    }

    private static Vector forward(Location location) {
        double yaw = Math.toRadians(location.getYaw());
        return new Vector(-Math.sin(yaw), 0, Math.cos(yaw));
    }

    private static boolean near(Player p, Location location, double distance) {
        return location.getWorld() != null && location.getWorld().equals(p.getWorld()) && p.getLocation().distanceSquared(location) <= distance * distance;
    }

    private boolean isLookingAt(Player p, Location target, double degrees) {
        Location eye = p.getEyeLocation();
        if (!eye.getWorld().equals(target.getWorld())) return false;
        Vector toTarget = target.toVector().subtract(eye.toVector());
        if (toTarget.lengthSquared() < 0.01) return true;
        return Math.toDegrees(eye.getDirection().angle(toTarget)) <= degrees && p.hasLineOfSight(target);
    }

    /** A spot where something can stand (solid floor, two blocks of air), searching up and down from around. */
    private Location standable(Location around, int range) {
        World world = around.getWorld();
        int x = around.getBlockX(), z = around.getBlockZ(), y0 = around.getBlockY();
        for (int i = 0; i <= range * 2; i++) {
            int y = y0 + (i % 2 == 0 ? i / 2 : -(i / 2 + 1));
            if (y <= world.getMinHeight() || y >= world.getMaxHeight() - 2) continue;
            Block feet = world.getBlockAt(x, y, z);
            if (feet.isPassable() && !feet.isLiquid() && feet.getRelative(BlockFace.UP).isPassable()
                    && feet.getRelative(BlockFace.DOWN).getType().isSolid()) return new Location(world, x + 0.5, y, z + 0.5);
        }
        return null;
    }

    private Location spotAround(Player p, int minDistance, int maxDistance) {
        for (int attempt = 0; attempt < 12; attempt++) {
            double angle = random.nextDouble() * Math.PI * 2;
            double distance = minDistance + random.nextDouble() * Math.max(0, maxDistance - minDistance);
            Location spot = standable(p.getLocation().add(Math.cos(angle) * distance, 0, Math.sin(angle) * distance), 3);
            if (spot != null) return spot;
        }
        return null;
    }

    private Location spotBehind(Player p, double distance) {
        for (int attempt = 0; attempt < 5; attempt++) {
            Location base = p.getLocation();
            base.setYaw(base.getYaw() + (random.nextFloat() - 0.5f) * 50f);
            Location spot = standable(base.clone().subtract(forward(base).multiply(distance)), 3);
            if (spot != null) return spot;
        }
        return null;
    }

    private Location spotInView(Player p, int minDistance, int maxDistance) {
        for (int attempt = 0; attempt < 8; attempt++) {
            Location base = p.getLocation();
            base.setYaw(base.getYaw() + (random.nextFloat() - 0.5f) * 40f);
            double distance = minDistance + random.nextDouble() * (maxDistance - minDistance);
            Location spot = standable(base.clone().add(forward(base).multiply(distance)), 6);
            if (spot != null && p.hasLineOfSight(spot.clone().add(0, 1.5, 0))) return spot;
        }
        return null;
    }

    private void playAround(Player p, Sound sound) {
        double angle = random.nextDouble() * Math.PI * 2, distance = 2 + random.nextDouble() * 4;
        Location at = p.getLocation().add(Math.cos(angle) * distance, random.nextDouble() * 3 - 1, Math.sin(angle) * distance);
        p.playSound(at, sound, 1f, 0.8f + random.nextFloat() * 0.4f);
    }

    private void pluginTeleport(Player p, Location location, TeleportFlag... flags) {
        allowedTeleports.add(p.getUniqueId());
        try {
            p.teleport(location, PlayerTeleportEvent.TeleportCause.PLUGIN, flags);
        } finally {
            allowedTeleports.remove(p.getUniqueId());
        }
    }

    /** Seamlessly shifts the player along the looping hallway or back up the void shaft, keeping their speed. */
    private void loopShift(Player p, ActiveTroll a, double dx, double dy) {
        if (a.looping) return;
        a.looping = true;
        Bukkit.getScheduler().runTask(this, () -> {
            a.looping = false;
            if (!isCurrent(p, a)) return;
            Location target = p.getLocation().add(dx, dy, 0);
            pluginTeleport(p, target, TeleportFlag.Relative.VELOCITY_X, TeleportFlag.Relative.VELOCITY_Y,
                    TeleportFlag.Relative.VELOCITY_Z, TeleportFlag.Relative.VELOCITY_ROTATION);
            if (!near(p, target, 1.5)) pluginTeleport(p, target);
        });
    }

    private <T> T pick(T[] values) { return values[random.nextInt(values.length)]; }

    /** Reads "45", "45s" or "2m" as seconds; returns null for anything else. */
    private static Integer parseDuration(String text) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(\\d{1,5})([sm]?)", java.util.regex.Pattern.CASE_INSENSITIVE).matcher(text.trim());
        if (!m.matches()) return null;
        int value = Integer.parseInt(m.group(1)) * (m.group(2).equalsIgnoreCase("m") ? 60 : 1);
        return value <= 0 ? null : Math.min(MAX_DURATION, value);
    }

    private static String formatSeconds(int seconds) {
        if (seconds < 60) return seconds + "s";
        return seconds / 60 + "m" + (seconds % 60 == 0 ? "" : " " + seconds % 60 + "s");
    }

    private String randomCode() {
        String chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
        StringBuilder code = new StringBuilder();
        for (int i = 0; i < 5; i++) code.append(chars.charAt(random.nextInt(chars.length())));
        return code.toString();
    }

    private static String villagerize(String message) {
        String[] noises = {"Hmm", "Hrmm", "Hurr", "Hmmph", "Hrm", "Huh"};
        ThreadLocalRandom r = ThreadLocalRandom.current();
        String[] words = message.trim().split("\\s+");
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < words.length; i++) {
            if (i > 0) result.append(' ');
            String noise = noises[r.nextInt(noises.length)];
            result.append(i == 0 ? noise : noise.toLowerCase(Locale.ROOT));
        }
        result.append(message.endsWith("?") ? "?" : message.endsWith("!") ? "!" : ".");
        return result.toString();
    }

    private UUID senderId(CommandSender sender) {
        return sender instanceof Player p ? p.getUniqueId() : UUID.nameUUIDFromBytes(sender.getName().getBytes());
    }

    private List<Troll> enabledTrolls(CommandSender sender) {
        List<Troll> result = new ArrayList<>();
        for (Troll troll : Troll.values()) {
            if (!isEnabled(troll)) continue;
            if (troll.category == Category.MODERATION && !sender.hasPermission("nex.troll.moderation")) continue;
            if (troll.category == Category.EXTREME && !sender.hasPermission("nex.troll.extreme")) continue;
            result.add(troll);
        }
        return result;
    }
    private boolean isEnabled(Troll troll) { return getConfig().getBoolean("trolls.enabled." + troll.key(), true); }
    private int defaultDuration() { return Math.max(1, getConfig().getInt("trolls.default-duration-seconds", 10)); }
    private int durationSeconds(Troll troll) {
        int seconds = troll == Troll.TIME_OUT
                ? getConfig().getInt("trolls.time-out-duration-seconds", 30)
                : getConfig().getInt("trolls.durations." + troll.key(), DEFAULT_DURATIONS.getOrDefault(troll, defaultDuration()));
        return Math.max(1, Math.min(3600, seconds));
    }
    private void listTrolls(CommandSender sender) {
        tell(sender, "Enabled trolls you can use:");
        for (Troll troll : enabledTrolls(sender)) tell(sender, "- " + troll.key() + " (" + troll.category.name().toLowerCase(Locale.ROOT) + ", " + durationSeconds(troll) + "s)");
    }
    private void logTroll(String actor, String target, String troll) {
        if (!getConfig().getBoolean("trolls.log-history", true)) return;
        String fileName = getConfig().getString("trolls.history-file", "troll-history.log");
        try {
            if (!getDataFolder().exists()) getDataFolder().mkdirs();
            Files.writeString(getDataFolder().toPath().resolve(fileName), Instant.now() + " | " + actor + " -> " + target + " | " + troll + System.lineSeparator(), StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException ex) { getLogger().warning("Could not append troll history: " + ex.getMessage()); }
    }
    private static ItemStack menuItem(Material material, String name, String... lore) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        meta.setDisplayName(ChatColor.YELLOW + name);
        if (lore.length > 0) meta.setLore(Arrays.stream(lore).map(s -> ChatColor.GRAY + s).toList());
        stack.setItemMeta(meta);
        return stack;
    }
    private static String join(String[] args, int start) { return String.join(" ", Arrays.copyOfRange(args, start, args.length)); }
    private static boolean tell(CommandSender sender, String message) { sender.sendMessage(PREFIX + message); return true; }

    // =================================================================== listeners: player lifecycle

    @EventHandler public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        if (ghosts.getOrDefault(player.getUniqueId(), false) && getConfig().getBoolean("ghost.fake-leave-join-messages", true)) event.setJoinMessage(null);
        Bukkit.getScheduler().runTask(this, () -> {
            if (!player.isOnline()) return;
            updateVisibility(player);
            clearLeftovers(player);
        });
    }

    @EventHandler public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        if (ghosts.getOrDefault(player.getUniqueId(), false) && getConfig().getBoolean("ghost.fake-leave-join-messages", true)) event.setQuitMessage(null);
        stopTroll(player);
        ghosts.remove(player.getUniqueId());
        pickupDisabled.remove(player.getUniqueId());
        fallProtection.remove(player.getUniqueId());
    }

    @EventHandler public void onDeath(PlayerDeathEvent event) {
        stopTroll(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onChat(AsyncChatEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        String code = captchaCodes.get(id);
        if (code != null) {
            event.setCancelled(true);
            boolean correct = PlainTextComponentSerializer.plainText().serialize(event.message()).trim().equalsIgnoreCase(code);
            Bukkit.getScheduler().runTask(this, () -> captchaAnswer(event.getPlayer(), correct));
            return;
        }
        if (villagerSpeakers.contains(id)) {
            event.message(Component.text(villagerize(PlainTextComponentSerializer.plainText().serialize(event.message()))));
            Bukkit.getScheduler().runTask(this, () -> {
                Player player = event.getPlayer();
                if (player.isOnline()) player.getWorld().playSound(player.getLocation(), Sound.ENTITY_VILLAGER_AMBIENT, 1f, 1f);
            });
        }
    }

    private void captchaAnswer(Player player, boolean correct) {
        ActiveTroll active = activeTrolls.get(player.getUniqueId());
        if (active == null || active.troll != Troll.FAKE_CAPTCHA || !player.isOnline()) return;
        if (correct) {
            player.sendMessage(ChatColor.GOLD + "[Security] " + ChatColor.GREEN + "Verification complete. Thank you!");
            player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1.2f);
            finish(player, active);
        } else {
            player.sendMessage(ChatColor.GOLD + "[Security] " + ChatColor.RED + "Incorrect code. Please try again.");
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
        }
    }

    @EventHandler public void onPickup(EntityPickupItemEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        if (ghosts.getOrDefault(player.getUniqueId(), false) && pickupDisabled.getOrDefault(player.getUniqueId(), true)) { event.setCancelled(true); return; }
        ActiveTroll active = activeTrolls.get(player.getUniqueId());
        if (active != null && active.troll == Troll.FAKE_INVENTORY_FULL) {
            event.setCancelled(true);
            long now = System.currentTimeMillis();
            if (now - active.lastNotice > 1500) {
                active.lastNotice = now;
                player.sendActionBar(ChatColor.RED + "Inventory full!");
            }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        Player player = event.getPlayer();
        Location from = event.getFrom(), to = event.getTo();
        ActiveTroll active = activeTrolls.get(player.getUniqueId());
        if (active != null) {
            if (active.frozen && (from.getX() != to.getX() || from.getZ() != to.getZ() || to.getY() > from.getY())) {
                Location stay = from.clone();
                stay.setYaw(to.getYaw());
                stay.setPitch(to.getPitch());
                event.setTo(stay);
                return;
            }
            TemporaryArena arena = active.arena;
            if (arena != null) {
                if (active.troll == Troll.INFINITE_HALLWAY) {
                    double offset = to.getX() - (arena.minX + ArenaBuilder.HALLWAY_CENTER + 0.5);
                    if (offset > ArenaBuilder.LOOP_HALF) loopShift(player, active, -ArenaBuilder.LOOP_SHIFT, 0);
                    else if (offset < -ArenaBuilder.LOOP_HALF) loopShift(player, active, ArenaBuilder.LOOP_SHIFT, 0);
                } else if (active.troll == Troll.VOID_EXPERIENCE && to.getY() < arena.minY + ArenaBuilder.VOID_LOOP_BELOW) {
                    loopShift(player, active, 0, ArenaBuilder.VOID_SHIFT);
                }
                if (!arena.containsInterior(to)) {
                    Location back = arena.spawn.clone();
                    back.setYaw(to.getYaw());
                    back.setPitch(to.getPitch());
                    event.setTo(back);
                    return;
                }
            }
        }
        if (!ghosts.getOrDefault(player.getUniqueId(), false)) return;
        Block destination = to.getBlock();
        if (isDoor(destination.getType())) openDoorForGhost(destination);
        Block above = destination.getRelative(0, 1, 0);
        if (isDoor(above.getType())) openDoorForGhost(above);
    }

    /** Ender pearls, chorus fruit, /home, /spawn, /tpa and the like cannot take a player out of a scene early. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        Player player = event.getPlayer();
        if (allowedTeleports.contains(player.getUniqueId())) return;
        ActiveTroll active = activeTrolls.get(player.getUniqueId());
        if (active == null || active.arena == null || active.arena.containsInterior(event.getTo())) return;
        event.setCancelled(true);
        player.sendActionBar(ChatColor.DARK_GRAY + "Something stops you from leaving...");
    }

    @EventHandler(ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        Entity entity = event.getEntity();
        if (entity.getScoreboardTags().contains(ENTITY_TAG)) { event.setCancelled(true); return; }
        if (!(entity instanceof Player player)) return;
        EntityDamageEvent.DamageCause cause = event.getCause();
        if (cause == EntityDamageEvent.DamageCause.KILL || cause == EntityDamageEvent.DamageCause.WORLD_BORDER) return;
        ActiveTroll active = activeTrolls.get(player.getUniqueId());
        if (active != null && (active.arena != null || active.frozen)) { event.setCancelled(true); return; }
        if (active != null && (active.troll == Troll.TINY_PLAYER || active.troll == Troll.GIANT_PLAYER)
                && cause == EntityDamageEvent.DamageCause.SUFFOCATION) { event.setCancelled(true); return; }
        if (cause == EntityDamageEvent.DamageCause.FALL) {
            Long until = fallProtection.get(player.getUniqueId());
            if (until != null) {
                if (System.currentTimeMillis() < until) event.setCancelled(true);
                else fallProtection.remove(player.getUniqueId());
            }
        }
    }

    // =================================================================== listeners: protecting scenes

    private boolean isSceneBlock(Block block) {
        for (ActiveTroll active : activeTrolls.values())
            if (active.arena != null && active.arena.containsBlock(block)) return true;
        return false;
    }

    private boolean inScene(Player player) {
        ActiveTroll active = activeTrolls.get(player.getUniqueId());
        return active != null && active.arena != null;
    }

    @EventHandler(ignoreCancelled = true) public void onBlockBreak(BlockBreakEvent event) { if (isSceneBlock(event.getBlock())) event.setCancelled(true); }
    @EventHandler(ignoreCancelled = true) public void onBlockPlace(BlockPlaceEvent event) { if (isSceneBlock(event.getBlockPlaced())) event.setCancelled(true); }
    @EventHandler(ignoreCancelled = true) public void onIgnite(BlockIgniteEvent event) { if (isSceneBlock(event.getBlock())) event.setCancelled(true); }
    @EventHandler(ignoreCancelled = true) public void onBurn(BlockBurnEvent event) { if (isSceneBlock(event.getBlock())) event.setCancelled(true); }
    @EventHandler(ignoreCancelled = true) public void onBucket(PlayerBucketEmptyEvent event) { if (isSceneBlock(event.getBlock())) event.setCancelled(true); }
    @EventHandler(ignoreCancelled = true) public void onHangingPlace(HangingPlaceEvent event) { if (isSceneBlock(event.getEntity().getLocation().getBlock())) event.setCancelled(true); }
    @EventHandler(ignoreCancelled = true) public void onEntityPlace(EntityPlaceEvent event) { if (isSceneBlock(event.getEntity().getLocation().getBlock())) event.setCancelled(true); }
    @EventHandler(ignoreCancelled = true) public void onDropItem(PlayerDropItemEvent event) { if (inScene(event.getPlayer())) event.setCancelled(true); }
    @EventHandler(ignoreCancelled = true) public void onBlockExplode(BlockExplodeEvent event) { event.blockList().removeIf(this::isSceneBlock); }

    @EventHandler(ignoreCancelled = true) public void onEntityExplode(EntityExplodeEvent event) {
        if (event.getEntity().getScoreboardTags().contains(ENTITY_TAG)) { event.setCancelled(true); return; }
        event.blockList().removeIf(this::isSceneBlock);
    }

    @EventHandler(ignoreCancelled = true) public void onCreatureSpawn(CreatureSpawnEvent event) {
        // Dark scenes would otherwise spawn mobs in seconds.
        if (event.getSpawnReason() != CreatureSpawnEvent.SpawnReason.CUSTOM && isSceneBlock(event.getLocation().getBlock())) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true) public void onExplosionPrime(ExplosionPrimeEvent event) {
        if (event.getEntity().getScoreboardTags().contains(ENTITY_TAG)) event.setCancelled(true);
    }

    @EventHandler public void onTrollEntityDeath(EntityDeathEvent event) {
        if (!event.getEntity().getScoreboardTags().contains(ENTITY_TAG)) return;
        event.getDrops().clear();
        event.setDroppedExp(0);
    }

    @EventHandler(ignoreCancelled = true) public void onTrollEntityDrop(EntityDropItemEvent event) {
        if (event.getEntity().getScoreboardTags().contains(ENTITY_TAG)) event.setCancelled(true);
    }

    // =================================================================== ghost mode

    private void setGhost(Player player, boolean enabled, boolean announce) {
        ghosts.put(player.getUniqueId(), enabled);
        if (enabled) pickupDisabled.putIfAbsent(player.getUniqueId(), false);
        else pickupDisabled.remove(player.getUniqueId());
        for (Player viewer : Bukkit.getOnlinePlayers()) updateVisibilityFor(viewer, player);
        if (announce && getConfig().getBoolean("ghost.fake-leave-join-messages", true)) {
            Bukkit.broadcastMessage(enabled ? ChatColor.YELLOW + player.getName() + " left the game" : ChatColor.YELLOW + player.getName() + " joined the game");
        }
        if (announce) tell(player, "Ghost mode " + (enabled ? "enabled" : "disabled") + ".");
    }
    private void updateVisibility(Player viewer) {
        for (Player subject : Bukkit.getOnlinePlayers()) updateVisibilityFor(viewer, subject);
    }
    private void updateVisibilityFor(Player viewer, Player subject) {
        if (viewer.equals(subject)) return;
        if (ghosts.getOrDefault(subject.getUniqueId(), false) && !viewer.hasPermission("nex.ghostshow")) viewer.hidePlayer(this, subject);
        else viewer.showPlayer(this, subject);
    }

    @EventHandler public void onInteract(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        if (!ghosts.getOrDefault(player.getUniqueId(), false)) return;
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getClickedBlock() == null) return;
        Block clicked = event.getClickedBlock();
        if (getConfig().getBoolean("ghost.silent-chest-open", true) && clicked.getState() instanceof Container container) {
            event.setCancelled(true);
            player.openInventory(container.getInventory());
            return;
        }
        if (isDoor(clicked.getType())) openDoorForGhost(clicked);
        // Hiding the player entity also hides its particles to viewers who cannot see ghosts.
    }

    private void openDoorForGhost(Block block) {
        if (!getConfig().getBoolean("ghost.phase-through-doors", true)) return;
        BlockData original = block.getBlockData().clone();
        if (!(original instanceof Openable openable) || openable.isOpen()) return;
        openable.setOpen(true);
        block.setBlockData(original, false);
        Bukkit.getScheduler().runTaskLater(this, () -> {
            if (!block.getType().isAir() && block.getBlockData() instanceof Openable current && current.isOpen()) {
                BlockData restore = original.clone();
                if (restore instanceof Openable restoreOpenable) restoreOpenable.setOpen(false);
                block.setBlockData(restore, false);
            }
        }, 40L);
    }
    private boolean isDoor(Material material) { return material.name().endsWith("_DOOR") || material.name().endsWith("_TRAPDOOR"); }
}
