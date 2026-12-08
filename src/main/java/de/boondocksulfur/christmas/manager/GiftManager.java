package de.boondocksulfur.christmas.manager;

import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Barrel;
import org.bukkit.block.BlockState;
import org.bukkit.block.Chest;
import org.bukkit.block.Container;
import de.boondocksulfur.christmas.api.GiftOpenEvent;
import de.boondocksulfur.christmas.api.GiftSpawnEvent;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import com.tcoded.folialib.wrapper.task.WrappedTask;
import de.boondocksulfur.christmas.ChristmasSeason;
import de.boondocksulfur.christmas.util.LanguageManager;
import de.boondocksulfur.christmas.util.SpawnUtil;
import de.boondocksulfur.christmas.util.FoliaSchedulerHelper;

import java.util.*;
import java.util.function.Predicate;

/**
 * Spawns gift chests near players and removes them after their lifetime.
 *
 * <p>Every gift chest carries a PersistentDataContainer marker, so the plugin can
 * recognise its own chests after a restart or reload (adoption) and never deletes a
 * player's chest that happens to stand at a tracked position.
 */
public class GiftManager {

    private final ChristmasSeason plugin;
    private final LanguageManager lang;
    private final FoliaSchedulerHelper scheduler;
    private final Random random = new Random();

    /** Per-player spawn timers (entity scheduler). */
    private final Map<UUID, WrappedTask> playerSpawnTasks = new java.util.concurrent.ConcurrentHashMap<>();

    /** Positions of live gift chests (mutated from region threads). */
    private final Set<Location> trackedGifts = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** Lifetime tasks per chest so cleanup can cancel them. */
    private final Map<Location, WrappedTask> giftLifetimeTasks = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * Skips the costly block state of every other tile entity when scanning a chunk. Gifts are
     * chests, or barrels under a custom look (see {@link AppearanceManager}).
     */
    private static final Predicate<Block> IS_GIFT_BLOCK = block -> isGiftMaterial(block.getType());

    private final java.util.concurrent.atomic.AtomicLong lastSpawnBroadcast = new java.util.concurrent.atomic.AtomicLong();

    private final NamespacedKey giftChestKey;
    /** End of the chest's lifetime (epoch millis), so a restart keeps the remaining time. */
    private final NamespacedKey giftExpiresKey;
    /** Layers of the snow layer the chest replaced (absent = none). */
    private final NamespacedKey giftSnowKey;
    private final NamespacedKey giftOpenedKey;
    /** A gift barrel placed by a player from a gift item: keeps its look, never expires. */
    private final NamespacedKey giftDecorKey;
    /** Marks the item a broken gift barrel drops. */
    private final NamespacedKey giftItemKey;

    public GiftManager(ChristmasSeason plugin) {
        this.plugin = plugin;
        this.lang = plugin.getLanguageManager();
        this.scheduler = plugin.getFoliaScheduler();
        this.giftChestKey = new NamespacedKey(plugin, "gift-chest");
        this.giftExpiresKey = new NamespacedKey(plugin, "gift-expires");
        this.giftSnowKey = new NamespacedKey(plugin, "gift-snow");
        this.giftOpenedKey = new NamespacedKey(plugin, "gift-opened");
        this.giftDecorKey = new NamespacedKey(plugin, "gift-decor");
        this.giftItemKey = new NamespacedKey(plugin, "gift-item");
    }

    // -------------------------------------------------------------- lifecycle

    /** Starts the manager (spawn timers are per player, see {@link #startPlayerSpawning}). */
    public void start() {
        stop();
        plugin.debug("GiftManager started (per-player spawns)");
    }

    /**
     * Stops the spawn timers. Existing chests, their tracking and their lifetime
     * tasks are kept so that {@code /xmas reload} does not orphan them.
     */
    public void stop() {
        for (WrappedTask task : playerSpawnTasks.values()) {
            if (task != null) task.cancel();
        }
        playerSpawnTasks.clear();
    }

    /** Starts gift spawning for a player on the player's entity scheduler. */
    public void startPlayerSpawning(Player player) {
        if (!plugin.getConfig().getBoolean("gifts.enabled", true)) return;

        UUID uuid = player.getUniqueId();
        WrappedTask oldTask = playerSpawnTasks.remove(uuid);
        if (oldTask != null) oldTask.cancel();

        int interval = Math.max(5, plugin.getConfig().getInt("gifts.globalIntervalSeconds", 160));
        double chance = plugin.getConfig().getDouble("gifts.chancePerInterval", 1.0);

        WrappedTask task = scheduler.runForEntityTimer(player, () -> {
            if (!player.isOnline() || !player.isValid()) {
                stopPlayerSpawning(player);
                return;
            }
            if (random.nextDouble() <= chance) {
                spawnGiftNearPlayer(player);
            }
        }, () -> playerSpawnTasks.remove(uuid), 80L, interval * 20L);

        if (task != null) {
            playerSpawnTasks.put(uuid, task);
            plugin.debug("Gift spawning started for " + player.getName());
        }
    }

    /** Stops gift spawning for a player. */
    public void stopPlayerSpawning(Player player) {
        WrappedTask task = playerSpawnTasks.remove(player.getUniqueId());
        if (task != null) {
            task.cancel();
            plugin.debug("Gift spawning stopped for " + player.getName());
        }
    }

    // --------------------------------------------------------------- tracking

    /** @return number of live gift chests */
    public int getTrackedCount() {
        return trackedGifts.size();
    }

    /** @return the closest tracked gift within {@code maxDistance} blocks in the same world, or {@code null} */
    public Location nearestGift(Location from, double maxDistance) {
        Location best = null;
        double bestSq = maxDistance * maxDistance;
        for (Location gift : trackedGifts) {
            if (gift.getWorld() == null || !gift.getWorld().equals(from.getWorld())) continue;
            double d = gift.distanceSquared(from);
            if (d <= bestSq) {
                bestSq = d;
                best = gift;
            }
        }
        return best == null ? null : best.clone();
    }

    /** @return {@code true} if a tracked gift chest stands at this position (used by the protection listener) */
    public boolean isGiftChest(Location loc) {
        return loc != null && trackedGifts.contains(loc);
    }

    /** Stops tracking a gift that was broken or blown up and removes its look. Must run on the block's thread. */
    public void untrack(Location loc) {
        // The look display stands on its own and would stay behind without the barrel
        plugin.getAppearanceManager().removeGiftDisplay(loc);
        if (!trackedGifts.remove(loc)) return;
        WrappedTask lt = giftLifetimeTasks.remove(loc);
        if (lt != null) lt.cancel();
        plugin.debug("Gift chest at " + loc.getBlockX() + "," + loc.getBlockY() + "," + loc.getBlockZ() + " destroyed");
    }

    /** @return {@code true} for the block types a gift can be (see {@link AppearanceManager#giftMaterial()}) */
    public static boolean isGiftMaterial(Material m) {
        return m == Material.CHEST || m == Material.TRAPPED_CHEST || m == Material.BARREL;
    }

    /** @return {@code true} if the block state is one of our gifts (marker check) */
    public boolean isMarkedGiftChest(BlockState state) {
        return state instanceof Container c && isGiftMaterial(state.getType())
                && c.getPersistentDataContainer().has(giftChestKey, PersistentDataType.BYTE);
    }

    /** @return {@code true} for a decoration gift a player placed from a gift item */
    public boolean isDecorGift(BlockState state) {
        return state instanceof Barrel b && b.getPersistentDataContainer().has(giftDecorKey, PersistentDataType.BYTE);
    }

    /** @return the item a broken gift barrel drops, or {@code null} if gifts have no head or model look */
    public ItemStack createGiftItem() {
        return plugin.getAppearanceManager().giftItem(lang.getComponent("entity.gift-chest"), giftItemKey);
    }

    public boolean isGiftItem(ItemStack item) {
        return item != null && item.getType() == Material.BARREL && item.hasItemMeta()
                && item.getItemMeta().getPersistentDataContainer().has(giftItemKey, PersistentDataType.BYTE);
    }

    /** Turns a barrel placed from a gift item into a decoration gift. Must run on the block's thread. */
    public void placeDecorGift(Block block) {
        if (!(block.getState() instanceof Barrel barrel)) return;
        barrel.getPersistentDataContainer().set(giftDecorKey, PersistentDataType.BYTE, (byte) 1);
        barrel.customName(lang.getComponent("entity.gift-chest"));
        barrel.update();
        plugin.getAppearanceManager().ensureGiftDisplay(block);
    }

    /**
     * Recreates the look of every decoration gift in a chunk (displays are never saved).
     * Independent of the event: decoration gifts belong to players. Must run on the chunk's thread.
     */
    public void refreshDecorInChunk(Chunk chunk) {
        for (BlockState state : chunk.getTileEntities(block -> block.getType() == Material.BARREL, false)) {
            if (isDecorGift(state)) plugin.getAppearanceManager().ensureGiftDisplay(state.getBlock());
        }
    }

    /** @return the gift's own inventory (one half of a double chest at most) */
    private static Inventory giftInventory(Container gift) {
        return gift instanceof Chest chest ? chest.getBlockInventory() : gift.getInventory();
    }

    /** Barrels carry the custom look; plain chests never get a display (their lid would poke through). */
    private void refreshLook(Container gift) {
        if (gift.getType() == Material.BARREL) plugin.getAppearanceManager().ensureGiftDisplay(gift.getBlock());
    }

    /**
     * Adopts a marked chest found in a freshly loaded chunk or after a restart:
     * tracks it and continues its lifetime timer with the remaining time. Must run on the
     * chunk's thread.
     */
    public void adopt(Container chest) {
        Location loc = chest.getLocation();
        // Look displays are not saved with the chunk: recreate it on every load
        refreshLook(chest);
        if (trackedGifts.contains(loc)) return;
        trackedGifts.add(loc);
        Long expires = chest.getPersistentDataContainer().get(giftExpiresKey, PersistentDataType.LONG);
        long remainingTicks = expires == null ? lifetimeTicks() : Math.max(1L, (expires - System.currentTimeMillis()) / 50L);
        scheduleLifetime(loc, remainingTicks);
        plugin.debug("Adopted gift chest at " + loc.getBlockX() + "," + loc.getBlockY() + "," + loc.getBlockZ());
    }

    /** Adopts every marked chest in a chunk; must run on the chunk's thread. */
    public void adoptInChunk(Chunk chunk) {
        for (BlockState state : chunk.getTileEntities(IS_GIFT_BLOCK, false)) {
            if (isMarkedGiftChest(state)) {
                adopt((Container) state);
            } else if (isDecorGift(state)) {
                plugin.getAppearanceManager().ensureGiftDisplay(state.getBlock());
            }
        }
    }

    /** Removes every marked chest in a chunk (event inactive); must run on the chunk's thread. */
    public void removeInChunk(Chunk chunk) {
        for (BlockState state : chunk.getTileEntities(IS_GIFT_BLOCK, false)) {
            if (isMarkedGiftChest(state)) {
                Location loc = state.getLocation();
                trackedGifts.remove(loc);
                WrappedTask lt = giftLifetimeTasks.remove(loc);
                if (lt != null) lt.cancel();
                removeChest((Container) state);
                plugin.debug("Removed orphaned gift chest at " + loc.getBlockX() + "," + loc.getBlockY() + "," + loc.getBlockZ());
            } else if (isDecorGift(state)) {
                plugin.getAppearanceManager().ensureGiftDisplay(state.getBlock());
            }
        }
    }

    /**
     * Removes all tracked gift chests ({@code /xmas off}). Chests that were never tracked
     * are found by {@link LoadedObjectSync}.
     */
    public void cleanup() {
        int removed = 0;

        Iterator<Location> it = trackedGifts.iterator();
        while (it.hasNext()) {
            Location loc = it.next();
            WrappedTask lt = giftLifetimeTasks.remove(loc);
            if (lt != null) lt.cancel();

            scheduler.runAtLocation(loc, () -> removeIfMarked(loc));
            removed++;
            it.remove();
        }

        lang.logInfo("log.cleanup.gifts", removed);
    }

    /** Removes the block at {@code loc} if it is still one of our chests; must run on its thread. */
    private void removeIfMarked(Location loc) {
        Block block = loc.getBlock();
        if (block.getState() instanceof Container gift && isMarkedGiftChest(gift)) {
            removeChest(gift);
        }
    }

    /**
     * Removes a gift chest. While the event or a restore runs, the snow layer it replaced comes
     * back (the restore then judges it like any other snow); otherwise the spot becomes air and
     * the ground below loses its snowy top.
     */
    private void removeChest(Container chest) {
        Block block = chest.getBlock();
        plugin.getAppearanceManager().removeGiftDisplay(block.getLocation());
        Byte layers = chest.getPersistentDataContainer().get(giftSnowKey, PersistentDataType.BYTE);
        // Containers drop their contents when replaced; the loot vanishes with the chest
        giftInventory(chest).clear();
        boolean snowBack = layers != null && layers > 0
                && (plugin.isActive() || plugin.getBiomeSnowManager().isRestoring());
        if (snowBack) {
            org.bukkit.block.data.type.Snow snow = (org.bukkit.block.data.type.Snow) Material.SNOW.createBlockData();
            snow.setLayers(Math.max(snow.getMinimumLayers(), Math.min(snow.getMaximumLayers(), layers)));
            block.setBlockData(snow, false);
            return;
        }
        block.setType(Material.AIR, false);
        Block below = block.getRelative(BlockFace.DOWN);
        if (below.getBlockData() instanceof org.bukkit.block.data.Snowable ground && ground.isSnowy()) {
            ground.setSnowy(false);
            below.setBlockData(ground, false);
        }
    }

    // --------------------------------------------------------------- spawning

    /** Picks a safe spot near the player and spawns a gift there (on the region thread). */
    private void spawnGiftNearPlayer(Player player) {
        World w = player.getWorld();
        if (!plugin.isSnowWorld(w)) return;

        Location playerLoc = player.getLocation();
        scheduler.runAtLocation(playerLoc, () -> {
            int maxPerWorld = plugin.getConfig().getInt("gifts.maxPerWorld", 40);
            if (maxPerWorld > 0 && countGifts(w) >= maxPerWorld) return;

            Location loc = SpawnUtil.findSafeSpawnLocation(w, playerLoc, 8, 5);
            if (loc == null) {
                plugin.debug("No safe gift spot near " + player.getName());
                return;
            }
            if (plugin.getRegionIntegration() != null && !plugin.getRegionIntegration().canSpawnAt(loc)) {
                plugin.debug("Gift spawn blocked by region protection at " + loc.getBlockX() + "," + loc.getBlockZ());
                return;
            }
            spawnGift(w, loc);
        });
    }

    private long countGifts(World w) {
        return trackedGifts.stream().filter(loc -> w.equals(loc.getWorld())).count();
    }

    /** @return {@code true} if a spawn broadcast may go out now ({@code gifts.broadcastMinIntervalSeconds}) */
    private boolean claimBroadcastSlot() {
        long now = System.currentTimeMillis();
        long last = lastSpawnBroadcast.get();
        long minInterval = plugin.getConfig().getLong("gifts.broadcastMinIntervalSeconds", 10) * 1000L;
        return now - last >= minInterval && lastSpawnBroadcast.compareAndSet(last, now);
    }

    /**
     * Places a gift chest at the location. Must run on the location's thread.
     *
     * @return {@code true} if a chest was placed
     */
    public boolean spawnGift(World w, Location loc) {
        Block b = loc.getBlock();

        // Only free spots (air or a snow layer): never replace a carpet, rail or plate of a player
        Material current = b.getType();
        if (!current.isAir() && current != Material.SNOW) {
            plugin.debug("Gift spawn skipped: " + current + " at " + loc.getBlockX() + "," + loc.getBlockY() + "," + loc.getBlockZ());
            return false;
        }

        Material type = plugin.getAppearanceManager().giftMaterial();

        // Never merge with a player's chest into a double chest
        for (BlockFace face : type != Material.BARREL ? new BlockFace[]{BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST} : new BlockFace[0]) {
            Material neighbour = b.getRelative(face).getType();
            if (neighbour == Material.CHEST || neighbour == Material.TRAPPED_CHEST) {
                plugin.debug("Gift spawn skipped: chest next to " + loc.getBlockX() + "," + loc.getBlockY() + "," + loc.getBlockZ());
                return false;
            }
        }

        GiftSpawnEvent event = new GiftSpawnEvent(b.getLocation());
        Bukkit.getPluginManager().callEvent(event);
        if (event.isCancelled()) return false;

        int replacedSnow = b.getBlockData() instanceof org.bukkit.block.data.type.Snow snow ? snow.getLayers() : 0;
        try { b.setType(type, false); } catch (Throwable ignored) { b.setType(type); }

        BlockState state = b.getState();
        if (!(state instanceof Container chest)) return false;

        chest.customName(lang.getComponent("entity.gift-chest"));
        chest.getPersistentDataContainer().set(giftChestKey, PersistentDataType.BYTE, (byte) 1);
        chest.getPersistentDataContainer().set(giftExpiresKey, PersistentDataType.LONG, System.currentTimeMillis() + lifetimeTicks() * 50L);
        if (replacedSnow > 0) chest.getPersistentDataContainer().set(giftSnowKey, PersistentDataType.BYTE, (byte) replacedSnow);
        chest.update();

        fillGiftInventory(giftInventory(chest));
        refreshLook(chest);

        Location chestLoc = b.getLocation();
        trackedGifts.add(chestLoc);
        scheduleLifetime(chestLoc, lifetimeTicks());

        if (plugin.getConfig().getBoolean("gifts.broadcastOnSpawn", true) && claimBroadcastSlot()) {
            Bukkit.broadcast(lang.getComponent("broadcast.gift-spawned",
                    w.getName(), loc.getBlockX(), loc.getBlockY(), loc.getBlockZ()));
        }
        org.bukkit.Sound sound = plugin.resolveSound(plugin.getConfig().getString("gifts.effects.spawnSound", "block.bell.use"));
        if (sound != null) w.playSound(chestLoc, sound, 1f, 1f);
        if (plugin.getConfig().getBoolean("gifts.effects.spawnParticles", true)) {
            w.spawnParticle(org.bukkit.Particle.SNOWFLAKE, chestLoc.clone().add(0.5, 1.0, 0.5), 25, 0.4, 0.4, 0.4, 0.01);
        }
        return true;
    }

    /**
     * Called by the open listener. The first player to open a chest gets counted,
     * effects play and {@link GiftOpenEvent} is fired. Must run on the chest's thread.
     */
    public void onFirstOpen(Player player, Container chest) {
        if (chest.getPersistentDataContainer().has(giftOpenedKey, PersistentDataType.BYTE)) return;
        chest.getPersistentDataContainer().set(giftOpenedKey, PersistentDataType.BYTE, (byte) 1);
        chest.update();

        plugin.getStatsManager().incrementGiftsOpened(player.getUniqueId(), player.getName());
        Bukkit.getPluginManager().callEvent(new GiftOpenEvent(player, chest.getLocation()));

        Location loc = chest.getLocation();
        org.bukkit.Sound sound = plugin.resolveSound(plugin.getConfig().getString("gifts.effects.openSound", "entity.player.levelup"));
        if (sound != null) loc.getWorld().playSound(loc, sound, 1f, 1.3f);
        if (plugin.getConfig().getBoolean("gifts.effects.openParticles", true)) {
            loc.getWorld().spawnParticle(org.bukkit.Particle.HAPPY_VILLAGER, loc.clone().add(0.5, 1.2, 0.5), 20, 0.4, 0.4, 0.4, 0.0);
        }
        if (plugin.getConfig().getBoolean("gifts.broadcastOnOpen", false)) {
            Bukkit.broadcast(lang.getComponent("broadcast.gift-opened", player.getName(), loc.getBlockX(), loc.getBlockY(), loc.getBlockZ()));
        } else {
            lang.send(player, "gift.opened", plugin.getStatsManager().getGiftsOpened(player.getUniqueId()));
        }
    }

    private long lifetimeTicks() {
        return Math.max(10, plugin.getConfig().getInt("gifts.lifetimeSeconds", 300)) * 20L;
    }

    /** Schedules removal of the chest after {@code delayTicks}. */
    private void scheduleLifetime(Location chestLoc, long delayTicks) {
        WrappedTask old = giftLifetimeTasks.remove(chestLoc);
        if (old != null) old.cancel();

        WrappedTask lifetimeTask = scheduler.runAtLocationLater(chestLoc, () -> {
            giftLifetimeTasks.remove(chestLoc);
            // Always untrack, even if players already broke the chest (otherwise the set grows forever)
            trackedGifts.remove(chestLoc);
            // Never load a chunk for this: adopt() removes the expired chest on its next load
            World w = chestLoc.getWorld();
            if (w == null || !w.isChunkLoaded(chestLoc.getBlockX() >> 4, chestLoc.getBlockZ() >> 4)) return;
            removeIfMarked(chestLoc);
        }, delayTicks);
        if (lifetimeTask != null) {
            giftLifetimeTasks.put(chestLoc, lifetimeTask);
        }
    }

    /**
     * Fills the chest from the three loot tables. Counts and rare chances come from
     * {@code gifts.contents.*}; every table entry may use the extended format (see LootManager).
     */
    private void fillGiftInventory(Inventory inv) {
        LootManager loot = plugin.getLootManager();
        List<LootManager.LootEntry> common = loot.getList("gifts.lootTables.common");
        List<LootManager.LootEntry> extra  = loot.getList("gifts.lootTables.extra");
        List<LootManager.LootEntry> rare   = loot.getList("gifts.lootTables.rare");

        int base = LootManager.randomInRange(plugin.getConfig().getString("gifts.contents.commonItems"), 4, 7);
        for (int i = 0; i < base; i++) add(inv, loot, common);
        int deco = LootManager.randomInRange(plugin.getConfig().getString("gifts.contents.extraItems"), 1, 3);
        for (int i = 0; i < deco; i++) add(inv, loot, extra);
        int rares = 0;
        // The second rare item is a bonus on top of the first, never a replacement for it
        if (!rare.isEmpty() && random.nextDouble() < plugin.getConfig().getDouble("gifts.contents.rareChance", 0.6)) {
            rares = 1;
            if (random.nextDouble() < plugin.getConfig().getDouble("gifts.contents.secondRareChance", 0.25)) rares = 2;
        }
        for (int i = 0; i < rares; i++) add(inv, loot, rare);
    }

    /** Adds one weighted random entry of the list to the inventory. */
    private void add(Inventory inv, LootManager loot, List<LootManager.LootEntry> list) {
        LootManager.LootEntry entry = loot.pick(list);
        if (entry == null) return;
        ItemStack stack = loot.build(entry);
        if (stack != null) inv.addItem(stack);
    }
}
