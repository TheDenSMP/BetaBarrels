package com.densmp.denbarrels.barrel;

import java.util.List;
import java.util.Optional;
import javax.inject.Inject;
import javax.inject.Singleton;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Directional;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemFrame;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

/** The invisible item frame on a barrel's front that shows what is inside. */
@Singleton
public class Labels {
  private final NamespacedKey key;

  /** Creates the labels. */
  @Inject
  public Labels(JavaPlugin plugin) {
    this.key = new NamespacedKey(plugin, "label");
  }

  /** The block a frame hangs on. */
  private static Block support(ItemFrame frame) {
    return frame.getLocation().getBlock().getRelative(frame.getAttachedFace());
  }

  /** The barrel this entity is the label of, or empty if it is anything else. */
  public Optional<Block> barrelOf(Entity entity) {
    return entity instanceof ItemFrame frame && isLabel(frame)
        ? Optional.of(support(frame)).filter(block -> front(block).isPresent())
        : Optional.empty();
  }

  /** Whether this is one of our labels, even if its barrel is gone. */
  public boolean isLabel(ItemFrame frame) {
    return frame.getPersistentDataContainer().has(key) || isFromBetaBarrels(frame);
  }

  /**
   * BetaBarrels didn't mark its frames. They are invisible, and either named like "30x Clay" or, on
   * an empty barrel, hold nothing. An empty one only counts while it hangs on a barrel or on the
   * gap one just left, so that invisible frames built elsewhere are left alone.
   */
  private static boolean isFromBetaBarrels(ItemFrame frame) {
    if (frame.isVisible()) {
      return false;
    }
    ItemStack item = frame.getItem();
    if (item.isEmpty()) {
      Block support = support(frame);
      return support.getType().isAir()
          || front(support).filter(face -> face == frame.getFacing()).isPresent();
    }
    Component name = item.hasItemMeta() ? item.getItemMeta().displayName() : null;
    return name != null
        && Names.isSummary(PlainTextComponentSerializer.plainText().serialize(name));
  }

  private static Optional<BlockFace> front(Block block) {
    return block.getType() == org.bukkit.Material.BARREL
            && block.getBlockData() instanceof Directional facing
        ? Optional.of(facing.getFacing())
        : Optional.empty();
  }

  /** Shows what the barrel holds, or nothing if it is empty. */
  public void update(Block block, Optional<Contents> contents) {
    BlockFace face = front(block).orElse(null);
    if (face == null || !block.getRelative(face).getChunk().isEntitiesLoaded()) {
      return; // a frame we can't see yet would end up with a second one on top
    }
    List<ItemFrame> frames = framesOn(block, face);
    List<ItemFrame> labels = frames.stream().filter(this::isLabel).toList();
    labels.stream().skip(1).forEach(Entity::remove);

    if (!labels.isEmpty()) {
      show(labels.getFirst(), contents);
    } else if (contents.isPresent() && frames.isEmpty() && block.getRelative(face).isPassable()) {
      show(spawn(block, face), contents);
    }
  }

  /** Takes the label off a barrel that is going away. */
  public void remove(Block block) {
    front(block)
        .ifPresent(
            face ->
                framesOn(block, face).stream().filter(this::isLabel).forEach(ItemFrame::remove));
  }

  private static List<ItemFrame> framesOn(Block block, BlockFace face) {
    Location front = block.getRelative(face).getLocation().toCenterLocation();
    return front.getNearbyEntitiesByType(ItemFrame.class, 1).stream()
        .filter(frame -> frame.getFacing() == face && support(frame).equals(block))
        .toList();
  }

  private ItemFrame spawn(Block block, BlockFace face) {
    Location front = block.getRelative(face).getLocation();
    return front
        .getWorld()
        .spawn(
            front,
            ItemFrame.class,
            frame -> {
              // left to itself the server hangs it on whichever neighbour comes first
              frame.setFacingDirection(face, true);
              frame.setVisible(false);
            });
  }

  private void show(ItemFrame frame, Optional<Contents> contents) {
    frame.getPersistentDataContainer().set(key, PersistentDataType.BOOLEAN, true);
    ItemStack shown =
        contents
            .map(
                held -> {
                  ItemStack item = held.item();
                  item.editMeta(meta -> meta.displayName(Names.summary(held)));
                  return item;
                })
            .orElse(ItemStack.empty());
    if (!shown.equals(frame.getItem())) {
      frame.setItem(shown, false);
    }
  }
}
