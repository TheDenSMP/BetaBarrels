package com.densmp.denbarrels.config;

import me.bristermitten.mittenlib.config.Config;
import me.bristermitten.mittenlib.config.Source;
import me.bristermitten.mittenlib.config.names.NamingPattern;
import me.bristermitten.mittenlib.config.names.NamingPatterns;

/**
 * What a barrel says above the hotbar when it is clicked, in MiniMessage. {@code <count>} is how
 * many are stored after the click and {@code <item>} is the item's name. Empty turns a message off.
 */
@Config
@Source("messages.yml")
@NamingPattern(NamingPatterns.LOWER_KEBAB_CASE)
public interface MessagesConfig {

  /** An empty barrel was right-clicked with an empty hand. */
  default String empty() {
    return "<gray>Empty barrel. Right-click it holding an item to store it";
  }

  /** A barrel was right-clicked with an empty hand. */
  default String contents() {
    return "<white><count>x <item> <gray>- left-click to take 1, shift + left-click to take a"
        + " stack";
  }

  /** Something was put in. */
  default String stored() {
    return "<green>Stored. <white><count>x <item>";
  }

  /** The held item is not what the barrel holds. */
  default String wrongItem() {
    return "<red>This barrel holds <item> <gray>(<count> stored)";
  }

  /** Something was taken and some is left. */
  default String taken() {
    return "<white><count>x <item> <gray>left";
  }

  /** The last item was taken. */
  default String tookLast() {
    return "<gray>Barrel is now empty";
  }
}
