package com.densmp.denbarrels.barrel;

import com.densmp.denbarrels.config.MessagesConfig;
import java.util.Optional;
import javax.inject.Inject;
import javax.inject.Provider;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/**
 * Tells players what their click did. Above the hotbar, because a barrel facing into a block has no
 * label to look at.
 */
public class Feedback {
  private final Provider<MessagesConfig> messages;

  /** Creates the feedback. */
  @Inject
  public Feedback(Provider<MessagesConfig> messages) {
    this.messages = messages;
  }

  void looked(Player player, Optional<Contents> contents) {
    contents.ifPresentOrElse(
        held -> send(player, messages.get().contents(), held),
        () -> player.sendActionBar(MiniMessage.miniMessage().deserialize(messages.get().empty())));
  }

  void stored(Player player, Contents contents) {
    send(player, messages.get().stored(), contents);
  }

  void wrongItem(Player player, Contents contents) {
    send(player, messages.get().wrongItem(), contents);
  }

  void taken(Player player, ItemStack item, Optional<Contents> left) {
    left.ifPresentOrElse(
        held -> send(player, messages.get().taken(), held),
        () -> send(player, messages.get().tookLast(), item, 0));
  }

  private static void send(Player player, String message, Contents contents) {
    send(player, message, contents.item(), contents.count());
  }

  private static void send(Player player, String message, ItemStack item, long count) {
    player.sendActionBar(
        MiniMessage.miniMessage()
            .deserialize(
                message,
                Placeholder.unparsed("count", Names.amount(count)),
                Placeholder.component("item", item.effectiveName())));
  }
}
