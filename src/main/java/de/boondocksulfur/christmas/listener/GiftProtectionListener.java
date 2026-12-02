package de.boondocksulfur.christmas.listener;

import org.bukkit.Material;
import org.bukkit.block.Chest;
import org.bukkit.block.DoubleChest;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.InventoryHolder;
import de.boondocksulfur.christmas.ChristmasSeason;

/**
 * Protects gift chests from hoppers and explosions. Players can still open and break
 * them - only automated emptying and creeper/TNT damage are prevented.
 * Can be disabled via {@code gifts.protectChests}.
 */
public class GiftProtectionListener implements Listener {

    private final ChristmasSeason plugin;

    public GiftProtectionListener(ChristmasSeason plugin) {
        this.plugin = plugin;
    }

    private boolean protectionEnabled() {
        return plugin.getConfig().getBoolean("gifts.protectChests", true);
    }

    /** Holders must come without a block state snapshot ({@code getHolder(false)}): this runs for every hopper move. */
    private boolean isGiftHolder(InventoryHolder holder) {
        if (holder instanceof Chest chest) {
            return plugin.getGiftManager().isGiftChest(chest.getLocation());
        }
        // A player may place a chest next to a gift chest, so check both halves
        if (holder instanceof DoubleChest dc) {
            return isGiftHolder(dc.getLeftSide(false)) || isGiftHolder(dc.getRightSide(false));
        }
        return false;
    }

    /** Hoppers, hopper minecarts etc. must not empty gift chests. */
    @EventHandler(ignoreCancelled = true)
    public void onInventoryMove(InventoryMoveItemEvent e) {
        // Cheap checks first: this event fires for every hopper transfer on the server
        if (e.getSource().getType() != InventoryType.CHEST) return;
        if (plugin.getGiftManager().getTrackedCount() == 0 || !protectionEnabled()) return;
        if (isGiftHolder(e.getSource().getHolder(false))) {
            e.setCancelled(true);
        }
    }

    /** Creepers, TNT etc. do not destroy gift chests. */
    @EventHandler(ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent e) {
        if (!protectionEnabled()) return;
        e.blockList().removeIf(b -> b.getType() == Material.CHEST
                && plugin.getGiftManager().isGiftChest(b.getLocation()));
    }

    /** Block explosions (beds in the Nether, respawn anchors) as well. */
    @EventHandler(ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent e) {
        if (!protectionEnabled()) return;
        e.blockList().removeIf(b -> b.getType() == Material.CHEST
                && plugin.getGiftManager().isGiftChest(b.getLocation()));
    }
}
