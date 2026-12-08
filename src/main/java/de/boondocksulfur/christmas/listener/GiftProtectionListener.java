package de.boondocksulfur.christmas.listener;

import org.bukkit.Material;
import org.bukkit.block.Barrel;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.Chest;
import org.bukkit.block.DoubleChest;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.entity.Item;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import java.util.List;
import de.boondocksulfur.christmas.ChristmasSeason;
import de.boondocksulfur.christmas.manager.GiftManager;

/**
 * Protects gifts (chests, trapped chests, or barrels under a custom look) from hoppers and explosions. Players can still open and break
 * them - only automated emptying and creeper/TNT damage are prevented.
 * Can be disabled via {@code gifts.protectChests}. Destroyed chests are untracked either way.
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
        if (holder instanceof Chest || holder instanceof Barrel) {
            return plugin.getGiftManager().isGiftChest(((BlockState) holder).getLocation());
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
        InventoryType type = e.getSource().getType();
        if (type != InventoryType.CHEST && type != InventoryType.BARREL) return;
        if (plugin.getGiftManager().getTrackedCount() == 0 || !protectionEnabled()) return;
        if (isGiftHolder(e.getSource().getHolder(false))) {
            e.setCancelled(true);
        }
    }

    /** Creepers, TNT etc. do not destroy gift chests. */
    @EventHandler(ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent e) {
        if (!protectionEnabled()) return;
        e.blockList().removeIf(b -> GiftManager.isGiftMaterial(b.getType())
                && plugin.getGiftManager().isGiftChest(b.getLocation()));
    }

    /** Block explosions (beds in the Nether, respawn anchors) as well. */
    @EventHandler(ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent e) {
        if (!protectionEnabled()) return;
        e.blockList().removeIf(b -> GiftManager.isGiftMaterial(b.getType())
                && plugin.getGiftManager().isGiftChest(b.getLocation()));
    }

    /** A broken chest no longer counts against the cap, attracts elves or keeps the hopper protection. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        untrackDestroyed(List.of(e.getBlock()));
    }

    /** Explosions only reach gift chests when {@code gifts.protectChests} is off. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntityExplodeDone(EntityExplodeEvent e) {
        untrackDestroyed(e.blockList());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockExplodeDone(BlockExplodeEvent e) {
        untrackDestroyed(e.blockList());
    }

    private void untrackDestroyed(List<Block> blocks) {
        GiftManager gifts = plugin.getGiftManager();
        boolean tracked = gifts.getTrackedCount() > 0;
        for (Block b : blocks) {
            if (tracked && GiftManager.isGiftMaterial(b.getType()) && gifts.isGiftChest(b.getLocation())) {
                gifts.untrack(b.getLocation());
            } else if (b.getType() == Material.BARREL && gifts.isDecorGift(b.getState(false))) {
                plugin.getAppearanceManager().removeGiftDisplay(b.getLocation());
            }
        }
    }

    /** A gift item placed by a player becomes a decoration gift with the gift look. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        if (e.getBlockPlaced().getType() != Material.BARREL) return;
        if (!plugin.getGiftManager().isGiftItem(e.getItemInHand())) return;
        plugin.getGiftManager().placeDecorGift(e.getBlockPlaced());
    }

    /** A broken gift barrel drops a gift item instead of a plain barrel; its contents drop as usual. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDrop(BlockDropItemEvent e) {
        BlockState state = e.getBlockState();
        if (state.getType() != Material.BARREL) return;
        GiftManager gifts = plugin.getGiftManager();
        if (!gifts.isMarkedGiftChest(state) && !gifts.isDecorGift(state)) return;
        ItemStack gift = gifts.createGiftItem();
        if (gift == null) return;
        for (Item item : e.getItems()) {
            ItemStack stack = item.getItemStack();
            if (stack.getType() == Material.BARREL && stack.getAmount() == 1 && !gifts.isGiftItem(stack)) {
                item.setItemStack(gift);
                return;
            }
        }
    }
}
