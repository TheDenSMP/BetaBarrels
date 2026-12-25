package com.densmp.denbarrels.barrel;

import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import javax.inject.Inject;
import javax.inject.Singleton;
import org.bukkit.Material;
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

  /** Whether clicks on this block are ours: a barrel that isn't an ordinary one. */
  public boolean isBulk(Block block) {
    return block.getType() == Material.BARREL && !store.isOrdinary(block);
  }

  /** What the barrel holds, or empty. */
  public Optional<Contents> contents(Block block) {
    return store.contents(block);
  }

  /** Stores the held stack, or everything the player carries that is the same. */
  public void deposit(Player player, Block block, boolean everything) {
    PlayerInventory inventory = player.getInventory();
    ItemStack held = inventory.getItemInMainHand();
    Optional<Contents> before = store.contents(block);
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
    int moved = 0;
    if (everything) {
      for (int slot = 0; slot < inventory.getStorageContents().length; slot++) {
        ItemStack stack = inventory.getItem(slot);
        if (item.isSimilar(stack)) {
          moved += stack.getAmount();
          inventory.setItem(slot, null);
        }
      }
    } else {
      moved = held.getAmount();
      inventory.setItemInMainHand(null);
    }

    Contents after = new Contents(item, before.map(Contents::count).orElse(0L) + moved);
    write(block, after);
    feedback.stored(player, after);
  }

  /** Gives the player one item, or a stack. */
  public void withdraw(Player player, Block block, boolean stack) {
    Contents before = store.contents(block).orElse(null);
    if (before == null) {
      return; // usually someone breaking an empty barrel
    }
    int amount = (int) Math.min(stack ? before.item().getMaxStackSize() : 1, before.count());
    Contents after = before.withCount(before.count() - amount);
    write(block, after);
    player
        .getInventory()
        .addItem(before.item().asQuantity(amount))
        .values()
        .forEach(left -> player.getWorld().dropItem(player.getLocation(), left));
    feedback.taken(player, after);
  }

  /** Fills a barrel placed from an item that held something. */
  public void fill(Block block, Contents contents) {
    if (isBulk(block) && store.contents(block).isEmpty()) {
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
    Contents contents = store.contents(block).orElse(null);
    labels.remove(block);
    store.clear(block);
    if (contents == null) {
      return false;
    }
    World world = block.getWorld();
    world.dropItem(block.getLocation().toCenterLocation(), items.create(contents));
    return true;
  }

  /** Whether a hopper may push this in. An empty barrel takes the first thing it is given. */
  public boolean accepts(Block block, ItemStack item) {
    Optional<Contents> contents = store.contents(block);
    if (contents.isEmpty()) {
      store.reserveFor(block, item);
      return true;
    }
    return contents.get().item().isSimilar(item);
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
        labels.update(block, store.contents(block));
      }
    }
  }

  private void write(Block block, Contents contents) {
    store.set(block, contents);
    labels.update(block, store.contents(block));
  }
}
