package de.boondocksulfur.christmas.listener;

import de.boondocksulfur.christmas.ChristmasSeason;
import org.bukkit.block.Barrel;
import org.bukkit.block.Chest;
import org.bukkit.block.Container;
import org.bukkit.block.DoubleChest;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.inventory.InventoryHolder;

/** Detects the first opening of a gift (chest or barrel) (stats, effects, broadcast, API event). */
public class GiftOpenListener implements Listener {

    private final ChristmasSeason plugin;

    public GiftOpenListener(ChristmasSeason plugin) {
        this.plugin = plugin;
    }

    @EventHandler(ignoreCancelled = true)
    public void onOpen(InventoryOpenEvent e) {
        if (!(e.getPlayer() instanceof Player player)) return;
        InventoryHolder holder = e.getInventory().getHolder(false);
        if (holder instanceof Chest || holder instanceof Barrel) {
            openedHalf(player, holder);
        } else if (holder instanceof DoubleChest dc) {
            // A player placed a chest next to the gift: both halves open together
            openedHalf(player, dc.getLeftSide(false));
            openedHalf(player, dc.getRightSide(false));
        }
    }

    private void openedHalf(Player player, InventoryHolder half) {
        if (!(half instanceof Container c)) return;
        // Fresh state: the holder of an open inventory may be a stale snapshot
        if (c.getBlock().getState() instanceof Container gift && plugin.getGiftManager().isMarkedGiftChest(gift)) {
            plugin.getGiftManager().onFirstOpen(player, gift);
        }
    }
}
