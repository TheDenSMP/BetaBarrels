package com.densmp.denbarrels.legacy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import com.densmp.denbarrels.legacy.LegacyData.ChunkKey;
import com.densmp.denbarrels.legacy.LegacyData.Entry;
import com.google.gson.JsonParser;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LegacyDataTest {
  private static final String CLAY =
      "{\"==\": \"org.bukkit.inventory.ItemStack\", \"schema_version\": 1, \"count\": 1,"
          + " \"DataVersion\": 5023, \"id\": \"minecraft:clay\"}";
  private static final String CHUNK =
      "{\"-1082 112 813\": {\"item\": "
          + new com.google.gson.JsonPrimitive(CLAY)
          + ", \"count\": 863}, \"-1083 -60 813\": {}, \"-1084 -60 813\": {\"count\": 0}}";

  @Test
  void readsFilledBarrelsAndSkipsEmptyOnes() {
    assertEquals(List.of(new Entry(-1082, 112, 813, CLAY, 863)), LegacyData.parse(CHUNK));
  }

  @Test
  void readsTheDatabaseByChunk(@TempDir Path folder) throws SQLException {
    Path database = folder.resolve("barrels.db");
    try (Connection connection = DriverManager.getConnection("jdbc:sqlite:" + database)) {
      connection
          .createStatement()
          .execute(
              "CREATE TABLE data (x INT, z INT, world STRING, data TEXT, PRIMARY KEY (x, z,"
                  + " world))");
      PreparedStatement insert =
          connection.prepareStatement("INSERT INTO data VALUES (-68, 50, 'world', ?)");
      insert.setString(1, CHUNK);
      insert.execute();
    }

    LegacyData data = LegacyData.load(database);

    assertEquals(
        Map.of(new ChunkKey("world", -68, 50), List.of(new Entry(-1082, 112, 813, CLAY, 863))),
        data.chunks());
  }

  @Test
  void keepsWholeNumbersAsIntegers() {
    Map<String, Object> item = LegacyItems.toMap(JsonParser.parseString(CLAY).getAsJsonObject());

    assertInstanceOf(Integer.class, item.get("DataVersion"));
    assertEquals("minecraft:clay", item.get("id"));
  }
}
