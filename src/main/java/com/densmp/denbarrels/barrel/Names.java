package com.densmp.denbarrels.barrel;

import java.util.Locale;
import java.util.regex.Pattern;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;

/** How amounts and items are written on labels, barrel items and messages. */
public final class Names {
  private static final Pattern SUMMARY = Pattern.compile("[\\d,]+x .+");

  private Names() {}

  /** A number with commas, such as 2,082. */
  public static String amount(long count) {
    return String.format(Locale.ROOT, "%,d", count);
  }

  /** Such as "2,082x Cinnabar", in white. */
  public static Component summary(Contents contents) {
    return Component.text(amount(contents.count()) + "x ", NamedTextColor.WHITE)
        .append(contents.item().effectiveName())
        .decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
  }

  /** Whether plain text looks like a {@link #summary}. */
  static boolean isSummary(String text) {
    return SUMMARY.matcher(text).matches();
  }
}
