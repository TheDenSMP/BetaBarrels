package com.densmp.denbarrels.listener;

import com.densmp.denbarrels.barrel.Barrels;
import java.util.Optional;
import javax.inject.Inject;
import org.bukkit.block.Barrel;
import org.bukkit.block.Block;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.inventory.Inventory;

/**
 * Hoppers, hopper minecarts and droppers. The game moves the item itself; all we do is refuse the
 * wrong ones and count afterwards.
 */
public class HopperListener implements Listener {
  private final Barrels barrels;

  /** Creates the listener. */
  @Inject
  public HopperListener(Barrels barrels) {
    this.barrels = barrels;
  }

  /** Something is about to be moved in or out of a barrel. */
  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  public void onMove(InventoryMoveItemEvent event) {
    Block into = bulkBarrel(event.getDestination()).orElse(null);
    if (into != null) {
      if (!barrels.accepts(into, event.getItem())) {
        event.setCancelled(true);
        return;
      }
      barrels.settleSoon(into);
    }
    bulkBarrel(event.getSource()).ifPresent(barrels::settleSoon);
  }

  private Optional<Block> bulkBarrel(Inventory inventory) {
    return inventory.getHolder(false) instanceof Barrel barrel
        ? Optional.of(barrel.getBlock()).filter(block -> barrels.state(block).isBulk())
        : Optional.empty();
  }
}
