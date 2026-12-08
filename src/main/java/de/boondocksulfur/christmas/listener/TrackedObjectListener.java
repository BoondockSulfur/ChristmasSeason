package de.boondocksulfur.christmas.listener;

import org.bukkit.entity.Entity;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityRemoveEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import de.boondocksulfur.christmas.ChristmasSeason;

/**
 * Keeps the in-memory tracking of event objects (mobs, decoration items, gift chests)
 * in sync with the world.
 *
 * <ul>
 *   <li>Event active: objects found in loading chunks are adopted (they were spawned
 *       before a restart/reload and would otherwise live forever without a cap or lifetime).</li>
 *   <li>Event inactive: they are removed - {@code /xmas off} only reaches loaded chunks.</li>
 * </ul>
 *
 * Both events fire on the thread that owns the chunk, so the managers may touch the
 * objects directly.
 */
public class TrackedObjectListener implements Listener {

    private final ChristmasSeason plugin;

    public TrackedObjectListener(ChristmasSeason plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onEntitiesLoad(EntitiesLoadEvent e) {
        boolean active = plugin.isActive();
        for (Entity entity : e.getEntities()) {
            plugin.getLoadedObjectSync().syncEntity(entity, active, true);
        }
    }

    @EventHandler
    public void onChunkLoad(ChunkLoadEvent e) {
        // A freshly generated chunk cannot contain gifts. Independent of gifts.enabled: adoption
        // only restores the lifetime of existing chests, removal must always happen
        if (e.isNewChunk()) return;
        // Gifts only exist in snow worlds (spawns and /xmasgift); other worlds skip the block entity scan
        if (!plugin.isSnowWorld(e.getWorld())) {
            // Decoration gifts can stand anywhere; without a gift look they are plain barrels
            if (plugin.getAppearanceManager().giftMaterial() == org.bukkit.Material.BARREL) {
                plugin.getGiftManager().refreshDecorInChunk(e.getChunk());
            }
            return;
        }
        if (plugin.isActive()) {
            plugin.getGiftManager().adoptInChunk(e.getChunk());
        } else {
            plugin.getGiftManager().removeInChunk(e.getChunk());
        }
    }

    /** A removed event mob drops its look display (passengers would otherwise stay behind). */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onRemove(EntityRemoveEvent e) {
        // On unload the displays go with the chunk anyway (they are never saved)
        if (e.getCause() == EntityRemoveEvent.Cause.UNLOAD) return;
        Entity entity = e.getEntity();
        if (entity.getPassengers().isEmpty()) return;
        if (plugin.getWichtelManager().isEventMob(entity) || plugin.getSnowmanManager().isEventSnowman(entity)) {
            plugin.getAppearanceManager().removePassengers(entity);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerDeath(PlayerDeathEvent e) {
        if (!e.getDrops().isEmpty()) plugin.getWichtelManager().recordDeath(e.getEntity().getLocation());
    }

    /** Stolen items keep their owner and item frame when a Wichtel or elf dies. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEventMobDeath(EntityDeathEvent e) {
        LivingEntity entity = e.getEntity();
        if (plugin.getWichtelManager().isEventMob(entity)) {
            plugin.getWichtelManager().handleDeath(entity, e.getDrops());
        }
    }
}
