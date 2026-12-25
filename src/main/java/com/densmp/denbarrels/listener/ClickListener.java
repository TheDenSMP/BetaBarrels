package com.densmp.denbarrels.listener;

import com.densmp.denbarrels.barrel.Barrels;
import com.densmp.denbarrels.barrel.Labels;
import javax.inject.Inject;
import org.bukkit.GameMode;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.event.Event.Result;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.hanging.HangingBreakByEntityEvent;
import org.bukkit.event.hanging.HangingBreakEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

/**
 * Right-click stores and left-click takes, on the barrel or its label. Sneaking stores everything
 * or takes a stack.
 */
public class ClickListener implements Listener {
  private final Barrels barrels;
  private final Labels labels;
  private boolean asking;

  /** Creates the listener. */
  @Inject
  public ClickListener(Barrels barrels, Labels labels) {
    this.barrels = barrels;
    this.labels = labels;
  }

  /** A click on the barrel itself. */
  @EventHandler(priority = EventPriority.HIGHEST)
  public void onInteract(PlayerInteractEvent event) {
    Block block = event.getClickedBlock();
    Player player = event.getPlayer();
    if (asking
        || block == null
        || event.useInteractedBlock() == Result.DENY
        || player.getGameMode() == GameMode.SPECTATOR
        || !barrels.isBulk(block)) {
      return;
    }

    if (event.getAction() == Action.LEFT_CLICK_BLOCK) {
      take(player, block, event.getBlockFace());
      return;
    }
    if (event.getAction() != Action.RIGHT_CLICK_BLOCK || buildsAgainst(event, block)) {
      return;
    }
    event.setCancelled(true);
    if (event.getHand() == EquipmentSlot.HAND) {
      barrels.deposit(player, block, player.isSneaking());
    }
  }

  /** Sneaking with something the barrel doesn't hold places it against the barrel, as usual. */
  private boolean buildsAgainst(PlayerInteractEvent event, Block block) {
    ItemStack held = event.getItem();
    return event.getPlayer().isSneaking()
        && held != null
        && barrels.contents(block).filter(stored -> !stored.item().isSimilar(held)).isPresent();
  }

  /** A right-click on the label. */
  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  public void onInteractLabel(PlayerInteractEntityEvent event) {
    Block block = labels.barrelOf(event.getRightClicked()).orElse(null);
    if (block == null) {
      return;
    }
    event.setCancelled(true);
    Player player = event.getPlayer();
    // fires once per hand
    if (event.getHand() == EquipmentSlot.HAND
        && barrels.isBulk(block)
        && mayUse(player, block, event.getRightClicked().getFacing())) {
      barrels.deposit(player, block, player.isSneaking());
    }
  }

  /** A left-click on a label showing an item. */
  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  public void onHitLabel(EntityDamageByEntityEvent event) {
    Block block = labels.barrelOf(event.getEntity()).orElse(null);
    if (block == null) {
      return;
    }
    event.setCancelled(true);
    if (event.getDamager() instanceof Player player) {
      take(player, block, event.getEntity().getFacing());
    }
  }

  /** A label only goes when its barrel does, and never drops an item frame. */
  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  public void onBreakLabel(HangingBreakEvent event) {
    if (!(event.getEntity() instanceof org.bukkit.entity.ItemFrame frame)
        || !labels.isLabel(frame)) {
      return;
    }
    event.setCancelled(true);
    Block block = labels.barrelOf(frame).orElse(null);
    if (block == null) {
      frame.remove();
    } else if (event instanceof HangingBreakByEntityEvent hit
        && hit.getRemover() instanceof Player player) {
      take(player, block, frame.getFacing());
    }
  }

  /** Bulk barrels have no screen to open. */
  @EventHandler(ignoreCancelled = true)
  public void onOpen(InventoryOpenEvent event) {
    if (event.getInventory().getHolder(false) instanceof org.bukkit.block.Barrel barrel
        && barrels.isBulk(barrel.getBlock())) {
      event.setCancelled(true);
    }
  }

  private void take(Player player, Block block, BlockFace face) {
    if (barrels.contents(block).isPresent() && mayUse(player, block, face)) {
      barrels.withdraw(player, block, player.isSneaking());
    }
  }

  /**
   * Whether claims and regions let the player open this barrel. They only look at right-clicks on
   * containers, so a left-click or a click on the label has to be asked about as one.
   */
  private boolean mayUse(Player player, Block block, BlockFace face) {
    PlayerInteractEvent question =
        new PlayerInteractEvent(
            player,
            Action.RIGHT_CLICK_BLOCK,
            player.getInventory().getItemInMainHand(),
            block,
            face,
            EquipmentSlot.HAND);
    asking = true;
    try {
      return question.callEvent() || question.useInteractedBlock() != Result.DENY;
    } finally {
      asking = false;
    }
  }
}
