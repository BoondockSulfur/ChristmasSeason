package de.boondocksulfur.christmas.listener;

import de.boondocksulfur.christmas.ChristmasSeason;
import org.bukkit.Material;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockPlaceEvent;

/**
 * Remembers snow layers and ice that players place while the event is active, so the
 * restore does not treat them as event snow. Snow blocks, packed and blue ice are never
 * removed anyway and need no bookkeeping. Decoration items with a resource pack model cannot be
 * placed: as a block they would lose their look (a candy cane would become a candle).
 */
public class PlayerPlacementListener implements Listener {

    private final ChristmasSeason plugin;

    public PlayerPlacementListener(ChristmasSeason plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onPlaceModelDecoration(BlockPlaceEvent e) {
        if (plugin.getDecorationManager().isModelDecoration(e.getItemInHand())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        if (!plugin.isActive()) return;
        Material type = e.getBlockPlaced().getType();
        if (type != Material.SNOW && type != Material.ICE) return;
        if (!plugin.isSnowWorld(e.getBlock().getWorld())) return;
        plugin.getBiomeSnowManager().markPlayerPlaced(e.getBlock().getLocation());
    }
}
