package com.densmp.denbarrels.listener;

import com.densmp.denbarrels.barrel.BarrelItems;
import com.densmp.denbarrels.barrel.Barrels;
import java.util.List;
import javax.inject.Inject;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Barrels keep what they hold when they are broken and placed again. These run last, once nothing
 * can stop the barrel from going.
 */
public class BlockListener implements Listener {
  private final JavaPlugin plugin;
  private final Barrels barrels;
  private final BarrelItems items;

  /** Creates the listener. */
  @Inject
  public BlockListener(JavaPlugin plugin, Barrels barrels, BarrelItems items) {
    this.plugin = plugin;
    this.barrels = barrels;
    this.items = items;
  }

  /** Fills a barrel placed from an item that held something. */
  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  public void onPlace(BlockPlaceEvent event) {
    Block block = event.getBlockPlaced();
    if (block.getType() != Material.BARREL) {
      return;
    }
    // Read now: placing uses the item up, so by the next tick the event's stack is empty
    items
        .read(event.getItemInHand())
        .ifPresent(
            contents ->
                plugin
                    .getServer()
                    .getScheduler()
                    .runTask(plugin, () -> barrels.fill(block, contents)));
  }

  /** Drops the barrel with its contents still inside. */
  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  public void onBreak(BlockBreakEvent event) {
    if (isBulk(event.getBlock()) && barrels.dropFilled(event.getBlock())) {
      event.setDropItems(false);
    }
  }

  /** Blown up by a creeper or TNT. */
  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  public void onEntityExplode(EntityExplodeEvent event) {
    explode(event.blockList());
  }

  /** Blown up by a bed or respawn anchor. */
  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  public void onBlockExplode(BlockExplodeEvent event) {
    explode(event.blockList());
  }

  private void explode(List<Block> blocks) {
    List.copyOf(blocks).stream().filter(this::isBulk).forEach(this::destroy);
  }

  /** Burnt away. */
  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  public void onBurn(BlockBurnEvent event) {
    if (isBulk(event.getBlock())) {
      destroy(event.getBlock());
    }
  }

  /** Smashed by a mob, such as the wither. */
  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  public void onEntityChangeBlock(EntityChangeBlockEvent event) {
    if (event.getTo() != Material.BARREL && isBulk(event.getBlock())) {
      destroy(event.getBlock());
    }
  }

  private void destroy(Block block) {
    if (barrels.dropFilled(block)) {
      block.setType(Material.AIR);
    }
  }

  private boolean isBulk(Block block) {
    return barrels.state(block).isBulk();
  }
}
