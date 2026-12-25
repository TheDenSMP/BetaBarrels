package com.densmp.denbarrels.barrel;

import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import javax.inject.Inject;
import javax.inject.Singleton;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.plugin.java.JavaPlugin;

/** Everything that can happen to a bulk barrel. */
@Singleton
public class Barrels {
  private final JavaPlugin plugin;
  private final BarrelStore store;
  private final BarrelItems items;
  private final Labels labels;
  private final Feedback feedback;
  private final Set<Block> unsettled = new HashSet<>();

  /** Creates the barrels. */
  @Inject
  public Barrels(
      JavaPlugin plugin, BarrelStore store, BarrelItems items, Labels labels, Feedback feedback) {
    this.plugin = plugin;
    this.store = store;
    this.items = items;
    this.labels = labels;
    this.feedback = feedback;
  }

  /** What the block is now. */
  public BarrelState state(Block block) {
    return store.state(block);
  }

  /** Stores what the player is holding, or tells them what is in the barrel. */
  public void deposit(Player player, Block block, Store how) {
    PlayerInventory inventory = player.getInventory();
    ItemStack held = inventory.getItemInMainHand();
    Optional<Contents> before = state(block).contents();
    if (held.isEmpty()) {
      labels.update(block, before); // BetaBarrels left some labels showing items that are gone
      feedback.looked(player, before);
      return;
    }
    if (before.isPresent() && !before.get().item().isSimilar(held)) {
      feedback.wrongItem(player, before.get());
      return;
    }

    ItemStack item = held.asOne();
    int moved =
        switch (how) {
          case HELD -> removeHeld(inventory);
          case EVERYTHING -> removeAll(inventory, item);
        };
    Contents after =
        before.map(contents -> contents.plus(moved)).orElseGet(() -> new Contents(item, moved));
    write(block, after);
    feedback.stored(player, after);
  }

  private static int removeHeld(PlayerInventory inventory) {
    int amount = inventory.getItemInMainHand().getAmount();
    inventory.setItemInMainHand(null);
    return amount;
  }

  private static int removeAll(PlayerInventory inventory, ItemStack item) {
    int amount = 0;
    for (int slot = 0; slot < inventory.getStorageContents().length; slot++) {
      ItemStack stack = inventory.getItem(slot);
      if (item.isSimilar(stack)) {
        amount += stack.getAmount();
        inventory.setItem(slot, null);
      }
    }
    return amount;
  }

  /** Gives the player one item, or a stack. */
  public void withdraw(Player player, Block block, Take take) {
    Contents before = state(block).contents().orElse(null);
    if (before == null) {
      return; // usually someone breaking an empty barrel
    }
    ItemStack item = before.item();
    int wanted =
        switch (take) {
          case ONE -> 1;
          case STACK -> item.getMaxStackSize();
        };
    int amount = (int) Math.min(wanted, before.count());
    Optional<Contents> left = before.minus(amount);
    left.ifPresentOrElse(contents -> store.set(block, contents), () -> store.clear(block));
    labels.update(block, left);
    player
        .getInventory()
        .addItem(item.asQuantity(amount))
        .values()
        .forEach(spilt -> player.getWorld().dropItem(player.getLocation(), spilt));
    feedback.taken(player, item, left);
  }

  /** Fills a barrel placed from an item that held something. */
  public void fill(Block block, Contents contents) {
    BarrelState state = state(block);
    if (state.isBulk() && state.contents().isEmpty()) {
      write(block, contents);
      return;
    }
    // gone or in use before we got to it, so hand the contents back rather than lose them
    block.getWorld().dropItem(block.getLocation().toCenterLocation(), items.create(contents));
  }

  /** Takes a barrel over from BetaBarrels, whose one item in the inventory was not counted. */
  public void importContents(Block block, Contents contents) {
    write(block, contents);
  }

  /**
   * Empties a barrel that is being destroyed and drops it as an item that keeps what it held.
   *
   * @return false if it held nothing in bulk, so the game should drop it as usual
   */
  public boolean dropFilled(Block block) {
    Optional<Contents> contents = state(block).contents();
    labels.remove(block);
    store.clear(block);
    contents.ifPresent(
        held -> {
          World world = block.getWorld();
          world.dropItem(block.getLocation().toCenterLocation(), items.create(held));
        });
    return contents.isPresent();
  }

  /** Whether a hopper may push this in. An empty barrel takes the first thing it is given. */
  public boolean accepts(Block block, ItemStack item) {
    return switch (state(block)) {
      case BarrelState.Stocked stocked -> stocked.held().item().isSimilar(item);
      case BarrelState.Empty ignored -> reserve(block, item);
      case BarrelState.Reserved ignored -> reserve(block, item);
      case BarrelState.Ordinary ignored -> true;
      case BarrelState.NotBarrel ignored -> true;
    };
  }

  private boolean reserve(Block block, ItemStack item) {
    store.reserveFor(block, item);
    return true;
  }

  /** Counts what a hopper adds or takes, once the game has moved it. */
  public void settleSoon(Block block) {
    if (unsettled.isEmpty()) {
      plugin.getServer().getScheduler().runTask(plugin, this::settleAll);
    }
    unsettled.add(block);
  }

  /** Settles every barrel a hopper has touched. */
  public void settleAll() {
    Set<Block> blocks = Set.copyOf(unsettled);
    unsettled.clear();
    for (Block block : blocks) {
      if (block.getWorld().isChunkLoaded(block.getX() >> 4, block.getZ() >> 4)) {
        store.settle(block);
        labels.update(block, state(block).contents());
      }
    }
  }

  private void write(Block block, Contents contents) {
    store.set(block, contents);
    labels.update(block, state(block).contents());
  }
}
