package com.densmp.denbarrels.barrel;

import java.util.Optional;
import javax.inject.Inject;
import javax.inject.Singleton;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Barrel;
import org.bukkit.block.Block;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * What each barrel holds, kept in the barrel block itself so it saves, loads and disappears with
 * the block.
 *
 * <p>One of the items is really in the barrel's inventory, where hoppers and comparators see it,
 * and the rest is a number beside it (the reserve). The total is always the reserve plus what is in
 * the inventory, so an item a hopper adds or takes is counted whether or not we saw it happen.
 * {@link #settle} moves items between the two until one is in the inventory again.
 */
@Singleton
public class BarrelStore {
  private final NamespacedKey itemKey;
  private final NamespacedKey reserveKey;

  /** Creates the store. */
  @Inject
  public BarrelStore(JavaPlugin plugin) {
    this.itemKey = new NamespacedKey(plugin, "item");
    this.reserveKey = new NamespacedKey(plugin, "reserve");
  }

  /** The live barrel, not a snapshot, or empty if the block is something else. */
  private static Optional<Barrel> barrel(Block block) {
    return block.getState(false) instanceof Barrel barrel ? Optional.of(barrel) : Optional.empty();
  }

  /** What the block is now. */
  public BarrelState state(Block block) {
    return barrel(block).map(this::state).orElseGet(BarrelState.NotBarrel::new);
  }

  private BarrelState state(Barrel barrel) {
    PersistentDataContainer data = barrel.getPersistentDataContainer();
    byte[] stored = data.get(itemKey, PersistentDataType.BYTE_ARRAY);
    if (stored == null) {
      return barrel.hasLootTable() || !barrel.getInventory().isEmpty()
          ? new BarrelState.Ordinary()
          : new BarrelState.Empty();
    }
    ItemStack item = ItemStack.deserializeBytes(stored);
    long count = data.getOrDefault(reserveKey, PersistentDataType.LONG, 0L);
    for (ItemStack slot : barrel.getInventory().getStorageContents()) {
      if (item.isSimilar(slot)) {
        count += slot.getAmount();
      }
    }
    return count > 0
        ? new BarrelState.Stocked(new Contents(item, count))
        : new BarrelState.Reserved(item);
  }

  /** Replaces what the barrel holds. */
  public void set(Block block, Contents contents) {
    barrel(block).ifPresent(barrel -> write(barrel, contents));
  }

  /** Makes a bulk barrel an empty one. An ordinary barrel is left as it is. */
  public void clear(Block block) {
    barrel(block)
        .ifPresent(barrel -> state(barrel).marked().ifPresent(item -> erase(barrel, item)));
  }

  /** Lets an empty barrel take this item from a hopper. Undone by {@link #settle} if none comes. */
  public void reserveFor(Block block, ItemStack item) {
    barrel(block)
        .ifPresent(
            barrel ->
                barrel
                    .getPersistentDataContainer()
                    .set(itemKey, PersistentDataType.BYTE_ARRAY, item.asOne().serializeAsBytes()));
  }

  /** Puts the barrel back to one item in the inventory after something was added or taken. */
  public void settle(Block block) {
    state(block).contents().ifPresentOrElse(held -> set(block, held), () -> clear(block));
  }

  private void erase(Barrel barrel, ItemStack item) {
    PersistentDataContainer data = barrel.getPersistentDataContainer();
    data.remove(itemKey);
    data.remove(reserveKey);
    Inventory inventory = barrel.getInventory();
    for (int slot = 0; slot < inventory.getSize(); slot++) {
      if (item.isSimilar(inventory.getItem(slot))) {
        inventory.setItem(slot, null);
      }
    }
  }

  private void write(Barrel barrel, Contents contents) {
    ItemStack item = contents.item();
    PersistentDataContainer data = barrel.getPersistentDataContainer();
    data.set(itemKey, PersistentDataType.BYTE_ARRAY, item.serializeAsBytes());
    data.set(reserveKey, PersistentDataType.LONG, contents.count() - 1);

    Inventory inventory = barrel.getInventory();
    boolean placed = false;
    for (int slot = 0; slot < inventory.getSize(); slot++) {
      ItemStack there = inventory.getItem(slot);
      boolean free = there == null || there.isEmpty() || item.isSimilar(there);
      if (!free) {
        continue; // something another plugin put there; it still drops with the barrel
      }
      inventory.setItem(slot, placed ? null : item);
      placed = true;
    }
  }
}
