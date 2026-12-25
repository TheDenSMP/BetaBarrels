package com.densmp.denbarrels.legacy;

import com.densmp.denbarrels.barrel.Barrels;
import com.densmp.denbarrels.barrel.Contents;
import com.densmp.denbarrels.legacy.LegacyData.ChunkKey;
import com.densmp.denbarrels.legacy.LegacyData.Entry;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.List;
import java.util.logging.Level;
import javax.inject.Inject;
import javax.inject.Singleton;
import org.bukkit.Chunk;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Moves barrels over from BetaBarrels as their chunks load. The chunk remembers that it was done,
 * and saves together with its barrels, so nothing is ever moved twice. BetaBarrels' database is
 * only read.
 */
@Singleton
public class LegacyImporter implements Listener {
  private final JavaPlugin plugin;
  private final Barrels barrels;
  private final NamespacedKey doneKey;
  private LegacyData data = LegacyData.none();

  /** Creates the importer. */
  @Inject
  public LegacyImporter(JavaPlugin plugin, Barrels barrels) {
    this.plugin = plugin;
    this.barrels = barrels;
    this.doneKey = new NamespacedKey(plugin, "imported");
  }

  /** Reads BetaBarrels' database, if there is one, and moves over the chunks already loaded. */
  public void start() throws SQLException {
    Path database = plugin.getDataFolder().toPath().resolveSibling("BetaBarrels/barrels.db");
    if (!Files.exists(database)) {
      return;
    }
    data = LegacyData.load(database);
    int count = data.chunks().values().stream().mapToInt(List::size).sum();
    plugin.getLogger().info("BetaBarrels' database has " + count + " filled barrels.");
    for (World world : plugin.getServer().getWorlds()) {
      for (Chunk chunk : world.getLoadedChunks()) {
        importChunk(chunk);
      }
    }
  }

  /** Moves a chunk's barrels over the first time it loads. */
  @EventHandler
  public void onChunkLoad(ChunkLoadEvent event) {
    importChunk(event.getChunk());
  }

  private void importChunk(Chunk chunk) {
    List<Entry> entries =
        data.chunks().get(new ChunkKey(chunk.getWorld().getName(), chunk.getX(), chunk.getZ()));
    if (entries == null || chunk.getPersistentDataContainer().has(doneKey)) {
      return;
    }
    entries.forEach(entry -> importBarrel(chunk.getWorld(), entry));
    chunk.getPersistentDataContainer().set(doneKey, PersistentDataType.BOOLEAN, true);
  }

  private void importBarrel(World world, Entry entry) {
    Block block = world.getBlockAt(entry.x(), entry.y(), entry.z());
    String where = world.getName() + " " + entry.x() + " " + entry.y() + " " + entry.z();
    if (block.getType() != Material.BARREL) {
      plugin.getLogger().warning("No barrel at " + where + ", skipped: " + entry);
      return;
    }
    try {
      Contents contents = new Contents(LegacyItems.parse(entry.item()), entry.count());
      barrels.importContents(block, contents);
      plugin
          .getLogger()
          .info("Moved over " + where + ": " + entry.count() + " " + contents.item().getType());
    } catch (RuntimeException e) {
      plugin.getLogger().log(Level.SEVERE, "Could not move over " + where + ": " + entry, e);
    }
  }
}
