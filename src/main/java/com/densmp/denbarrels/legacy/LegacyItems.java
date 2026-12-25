package com.densmp.denbarrels.legacy;

import com.densmp.denbarrels.barrel.Contents;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import io.papermc.paper.persistence.PersistentDataContainerView;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

/** Reads items as BetaBarrels wrote them: Bukkit's config format as JSON. */
public final class LegacyItems {
  private static final NamespacedKey KEY = new NamespacedKey("betabarrels", "item");

  private LegacyItems() {}

  /** What a BetaBarrels barrel item holds. */
  public static Optional<Contents> read(PersistentDataContainerView barrel) {
    String json = barrel.get(KEY, PersistentDataType.STRING);
    if (json == null) {
      return Optional.empty();
    }
    JsonObject stored = JsonParser.parseString(json).getAsJsonObject();
    long count = stored.get("count").getAsLong();
    return count < 1
        ? Optional.empty()
        : Optional.of(new Contents(parse(stored.get("item").getAsString()), count));
  }

  /** One serialized item. */
  static ItemStack parse(String json) {
    return ItemStack.deserialize(toMap(JsonParser.parseString(json).getAsJsonObject()));
  }

  static Map<String, Object> toMap(JsonObject object) {
    Map<String, Object> map = new LinkedHashMap<>();
    object.entrySet().forEach(entry -> map.put(entry.getKey(), toJava(entry.getValue())));
    return map;
  }

  private static Object toJava(JsonElement element) {
    return switch (element) {
      case JsonObject object -> toMap(object);
      case JsonArray array -> {
        List<Object> list = new ArrayList<>();
        array.forEach(child -> list.add(toJava(child)));
        yield list;
      }
      case JsonPrimitive value when value.isBoolean() -> value.getAsBoolean();
      case JsonPrimitive value when value.isNumber() -> toNumber(value.getAsBigDecimal());
      case JsonPrimitive value -> value.getAsString();
      default -> null;
    };
  }

  /** Bukkit casts whole numbers to Integer, so they must not arrive as Double or Long. */
  private static Number toNumber(BigDecimal value) {
    try {
      return value.intValueExact();
    } catch (ArithmeticException expected) {
      return value.doubleValue();
    }
  }
}
