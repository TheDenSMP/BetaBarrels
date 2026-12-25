package com.densmp.denbarrels.verify;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.lang.reflect.Method;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Barrel;
import org.bukkit.block.Block;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Loads every chunk in BetaBarrels' database and checks that each barrel now holds, in DenBarrels,
 * what BetaBarrels would have shown. Items are read with RedLib, the code the old plugin used, so
 * DenBarrels' own reading of them is checked too. Prints a report and stops the server.
 */
public class VerifyPlugin extends JavaPlugin {
  private static final int CHUNKS_PER_TICK = 5;
  private static final String GONE = "gone";

  /** A chunk's row: the world, chunk coordinates and barrels. */
  private record Row(String world, int x, int z, JsonObject barrels) {}

  private final Deque<Row> rows = new ArrayDeque<>();
  private Method readItem;
  private int matched;
  private int different;
  private int gone;
  private int empty;

  @Override
  public void onEnable() {
    try {
      readItem =
          Class.forName("redempt.redlib.itemutils.ItemUtils").getMethod("fromString", String.class);
      read(getDataFolder().toPath().resolveSibling("BetaBarrels/barrels.db"));
    } catch (ReflectiveOperationException | SQLException e) {
      throw new IllegalStateException("Cannot verify", e);
    }
    getServer().getScheduler().runTaskTimer(this, this::step, 20, 1);
  }

  private void read(Path database) throws SQLException {
    try (Connection connection = DriverManager.getConnection("jdbc:sqlite:" + database);
        Statement statement = connection.createStatement();
        ResultSet result = statement.executeQuery("SELECT x, z, world, data FROM data")) {
      while (result.next()) {
        rows.add(
            new Row(
                result.getString("world"),
                result.getInt("x"),
                result.getInt("z"),
                JsonParser.parseString(result.getString("data")).getAsJsonObject()));
      }
    }
  }

  private void step() {
    for (int i = 0; i < CHUNKS_PER_TICK && !rows.isEmpty(); i++) {
      check(rows.poll());
    }
    if (rows.isEmpty()) {
      getLogger()
          .info(
              "VERIFY DONE: "
                  + matched
                  + " barrels match, "
                  + different
                  + " differ, "
                  + gone
                  + " are no longer barrels, "
                  + empty
                  + " had no count in the old data");
      getServer().shutdown();
    }
  }

  private void check(Row row) {
    for (Map.Entry<String, JsonElement> entry : row.barrels().entrySet()) {
      JsonObject old = entry.getValue().getAsJsonObject();
      if (!old.has("item") || !old.has("count") || old.get("count").getAsLong() <= 0) {
        empty++;
        continue;
      }
      String where = row.world() + " " + entry.getKey();
      try {
        String problem = compare(row, entry.getKey(), old);
        if (GONE.equals(problem)) {
          gone++; // the old plugin never forgot barrels removed by commands such as /fill
          getLogger().info("GONE " + where + ": the block is not a barrel any more");
        } else if (problem == null) {
          matched++;
        } else {
          different++;
          getLogger().warning("DIFFERENT " + where + ": " + problem);
        }
      } catch (ReflectiveOperationException | RuntimeException e) {
        different++;
        getLogger().warning("DIFFERENT " + where + ": could not be checked: " + e);
      }
    }
  }

  /** What is wrong with a barrel, or null if it holds exactly what it did. */
  private String compare(Row row, String position, JsonObject old)
      throws ReflectiveOperationException {
    ItemStack expected = (ItemStack) readItem.invoke(null, old.get("item").getAsString());
    if (expected.getType() == Material.AIR) {
      return null; // the old plugin showed these as empty
    }
    long count = old.get("count").getAsLong();
    String wanted = count + " " + expected.getType();

    World world = getServer().getWorld(row.world());
    if (world == null || !world.isChunkGenerated(row.x(), row.z())) {
      return "wanted " + wanted + ", but the copy does not have this chunk";
    }
    String[] at = position.split(" ");
    Block block =
        world
            .getChunkAt(row.x(), row.z())
            .getWorld()
            .getBlockAt(Integer.parseInt(at[0]), Integer.parseInt(at[1]), Integer.parseInt(at[2]));
    if (!(block.getState(false) instanceof Barrel barrel)) {
      return GONE;
    }

    PersistentDataContainer data = barrel.getPersistentDataContainer();
    byte[] bytes = data.get(new NamespacedKey("denbarrels", "item"), PersistentDataType.BYTE_ARRAY);
    if (bytes == null) {
      return "wanted " + wanted + ", but nothing was moved over";
    }
    ItemStack actual = ItemStack.deserializeBytes(bytes);
    long total =
        data.getOrDefault(new NamespacedKey("denbarrels", "reserve"), PersistentDataType.LONG, 0L);
    int others = 0;
    for (ItemStack slot : barrel.getInventory().getStorageContents()) {
      if (actual.isSimilar(slot)) {
        total += slot.getAmount();
      } else if (slot != null && !slot.isEmpty()) {
        others += slot.getAmount();
      }
    }

    if (!actual.isSimilar(expected)) {
      return "wanted " + wanted + ", got a different item: " + expected + " became " + actual;
    }
    if (total != count) {
      return "wanted " + wanted + ", got " + total;
    }
    return others == 0 ? null : "right, but " + others + " other items are also in the barrel";
  }
}
