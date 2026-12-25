package com.densmp.denbarrels.barrel;

import org.bukkit.inventory.ItemStack;

/** What a bulk barrel holds: one kind of item, and how many. */
public record Contents(ItemStack item, long count) {

  /** Keeps its own single copy of the item. */
  public Contents {
    if (count < 0) {
      throw new IllegalArgumentException("count is " + count);
    }
    item = item.asOne();
  }

  /** The same item with more or fewer of it. */
  public Contents withCount(long newCount) {
    return new Contents(item, newCount);
  }
}
