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

  /** What the barrel holds in bulk. Empty for an empty or ordinary barrel. */
  public Optional<Contents> contents(Block block) {
    return barrel(block).flatMap(this::contents).filter(contents -> contents.count() > 0);
  }

  private Optional<Contents> contents(Barrel barrel) {
    PersistentDataContainer data = barrel.getPersistentDataContainer();
    byte[] stored = data.get(itemKey, PersistentDataType.BYTE_ARRAY);
    if (stored == null) {
      return Optional.empty();
    }
    ItemStack item = ItemStack.deserializeBytes(stored);
    long count = data.getOrDefault(reserveKey, PersistentDataType.LONG, 0L);
    for (ItemStack slot : barrel.getInventory().getStorageContents()) {
      if (item.isSimilar(slot)) {
        count += slot.getAmount();
      }
    }
    return Optional.of(new Contents(item, count));
  }

  /**
   * Whether the game should treat this as a normal barrel: it has loot nobody has rolled yet, or
   * was filled before it could be a bulk barrel. Once emptied it becomes one.
   */
  public boolean isOrdinary(Block block) {
    return barrel(block)
        .filter(barrel -> !barrel.getPersistentDataContainer().has(itemKey))
        .filter(barrel -> barrel.hasLootTable() || !barrel.getInventory().isEmpty())
        .isPresent();
  }

  /** Replaces what the barrel holds. */
  public void set(Block block, Contents contents) {
    barrel(block).ifPresent(barrel -> write(barrel, contents));
  }

  /** Makes the barrel an empty one. */
  public void clear(Block block) {
    barrel(block)
        .ifPresent(
            barrel -> contents(barrel).ifPresent(contents -> write(barrel, contents.withCount(0))));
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
    barrel(block)
        .ifPresent(barrel -> contents(barrel).ifPresent(contents -> write(barrel, contents)));
  }

  private void write(Barrel barrel, Contents contents) {
    PersistentDataContainer data = barrel.getPersistentDataContainer();
    if (contents.count() == 0) {
      data.remove(itemKey);
      data.remove(reserveKey);
    } else {
      data.set(itemKey, PersistentDataType.BYTE_ARRAY, contents.item().serializeAsBytes());
      data.set(reserveKey, PersistentDataType.LONG, contents.count() - 1);
    }

    Inventory inventory = barrel.getInventory();
    boolean placed = contents.count() == 0;
    for (int slot = 0; slot < inventory.getSize(); slot++) {
      ItemStack there = inventory.getItem(slot);
      boolean free = there == null || there.isEmpty() || contents.item().isSimilar(there);
      if (!free) {
        continue; // something another plugin put there; it still drops with the barrel
      }
      inventory.setItem(slot, placed ? null : contents.item());
      placed = true;
    }
  }
}
