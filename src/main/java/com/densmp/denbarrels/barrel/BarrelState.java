package com.densmp.denbarrels.barrel;

import java.util.Optional;
import org.bukkit.inventory.ItemStack;

/**
 * What a block is, as far as we are concerned. A barrel goes from {@link Empty} to {@link Stocked}
 * and back, by way of {@link Reserved} when a hopper fills it. An {@link Ordinary} one becomes
 * {@link Empty} once the game has emptied it.
 */
public sealed interface BarrelState {
  /** Not a barrel at all. */
  record NotBarrel() implements BarrelState {}

  /** A barrel left to the game: it holds ordinary items or unrolled loot. */
  record Ordinary() implements BarrelState {}

  /** A barrel that will take any item. */
  record Empty() implements BarrelState {}

  /** A hopper has been told it may push this item in, and nothing has arrived yet. */
  record Reserved(ItemStack item) implements BarrelState {}

  /** A barrel holding items in bulk. */
  record Stocked(Contents held) implements BarrelState {}

  /** Whether clicks and hoppers on it are ours to handle. */
  default boolean isBulk() {
    return switch (this) {
      case NotBarrel ignored -> false;
      case Ordinary ignored -> false;
      case Empty ignored -> true;
      case Reserved ignored -> true;
      case Stocked ignored -> true;
    };
  }

  /** What it holds in bulk, if anything. */
  default Optional<Contents> contents() {
    return this instanceof Stocked stocked ? Optional.of(stocked.held()) : Optional.empty();
  }

  /** The item written on the barrel, whether any has arrived or not. */
  default Optional<ItemStack> marked() {
    return switch (this) {
      case Stocked stocked -> Optional.of(stocked.held().item());
      case Reserved reserved -> Optional.of(reserved.item());
      case NotBarrel ignored -> Optional.empty();
      case Ordinary ignored -> Optional.empty();
      case Empty ignored -> Optional.empty();
    };
  }
}
