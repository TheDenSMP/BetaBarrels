package com.densmp.denbarrels.barrel;

import com.densmp.denbarrels.legacy.LegacyItems;
import java.util.List;
import java.util.Optional;
import javax.inject.Inject;
import javax.inject.Singleton;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

/** Barrels in an inventory that still hold what they held when they were broken. */
@Singleton
public class BarrelItems {
  private final NamespacedKey itemKey;
  private final NamespacedKey countKey;

  /** Creates the items. */
  @Inject
  public BarrelItems(JavaPlugin plugin) {
    this.itemKey = new NamespacedKey(plugin, "item");
    this.countKey = new NamespacedKey(plugin, "count");
  }

  /** A barrel item holding this. */
  public ItemStack create(Contents contents) {
    ItemStack barrel = ItemStack.of(Material.BARREL);
    barrel.editMeta(
        meta -> {
          meta.lore(List.of(Names.summary(contents)));
          PersistentDataContainer data = meta.getPersistentDataContainer();
          data.set(itemKey, PersistentDataType.BYTE_ARRAY, contents.item().serializeAsBytes());
          data.set(countKey, PersistentDataType.LONG, contents.count());
        });
    return barrel;
  }

  /** What a barrel item holds, including ones BetaBarrels made. */
  public Optional<Contents> read(ItemStack barrel) {
    var data = barrel.getPersistentDataContainer();
    byte[] item = data.get(itemKey, PersistentDataType.BYTE_ARRAY);
    Long count = data.get(countKey, PersistentDataType.LONG);
    if (item == null || count == null || count < 1) {
      return LegacyItems.read(data);
    }
    return Optional.of(new Contents(ItemStack.deserializeBytes(item), count));
  }
}
