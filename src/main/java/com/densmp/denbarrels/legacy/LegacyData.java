package com.densmp.denbarrels.legacy;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Everything in BetaBarrels' {@code barrels.db}, by chunk. */
record LegacyData(Map<ChunkKey, List<Entry>> chunks) {

  /** A chunk in a world. */
  record ChunkKey(String world, int x, int z) {}

  /** One barrel. {@code item} is as BetaBarrels wrote it. */
  record Entry(int x, int y, int z, String item, long count) {}

  static LegacyData none() {
    return new LegacyData(Map.of());
  }

  static LegacyData load(Path database) throws SQLException {
    Map<ChunkKey, List<Entry>> chunks = new HashMap<>();
    try (Connection connection = DriverManager.getConnection("jdbc:sqlite:" + database);
        Statement statement = connection.createStatement();
        ResultSet rows = statement.executeQuery("SELECT x, z, world, data FROM data")) {
      while (rows.next()) {
        List<Entry> entries = parse(rows.getString("data"));
        if (!entries.isEmpty()) {
          chunks.put(
              new ChunkKey(rows.getString("world"), rows.getInt("x"), rows.getInt("z")), entries);
        }
      }
    }
    return new LegacyData(Map.copyOf(chunks));
  }

  /** Reads one chunk's {@code {"x y z": {"item": ..., "count": ...}}}, skipping empty barrels. */
  static List<Entry> parse(String json) {
    List<Entry> entries = new ArrayList<>();
    for (Map.Entry<String, JsonElement> barrel :
        JsonParser.parseString(json).getAsJsonObject().entrySet()) {
      JsonObject data = barrel.getValue().getAsJsonObject();
      if (!data.has("item") || !data.has("count") || data.get("count").getAsLong() <= 0) {
        continue;
      }
      String[] at = barrel.getKey().split(" ");
      entries.add(
          new Entry(
              Integer.parseInt(at[0]),
              Integer.parseInt(at[1]),
              Integer.parseInt(at[2]),
              data.get("item").getAsString(),
              data.get("count").getAsLong()));
    }
    return List.copyOf(entries);
  }
}
