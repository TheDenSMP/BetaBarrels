package com.densmp.denbarrels.barrel;

import java.util.Optional;
import org.bukkit.inventory.ItemStack;

/** What a bulk barrel holds: one kind of item, and at least one of it. */
public record Contents(ItemStack item, long count) {

  /** Keeps its own single copy of the item. */
  public Contents {
    if (count < 1) {
      throw new IllegalArgumentException("count is " + count);
    }
    item = item.asOne();
  }

  /** A copy, so that nothing can change what these contents are. */
  @Override
  public ItemStack item() {
    return item.clone();
  }

  /** The same item with more of it. */
  public Contents plus(long amount) {
    return new Contents(item, count + amount);
  }

  /** What is left after taking some away, or empty if that was all of it. */
  public Optional<Contents> minus(long amount) {
    return amount < count ? Optional.of(new Contents(item, count - amount)) : Optional.empty();
  }
}
