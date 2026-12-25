package com.densmp.denbarrels.barrel;

import com.densmp.denbarrels.config.MessagesConfig;
import java.util.Optional;
import javax.inject.Inject;
import javax.inject.Provider;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.entity.Player;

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

  void taken(Player player, Contents left) {
    send(player, left.count() == 0 ? messages.get().tookLast() : messages.get().taken(), left);
  }

  private static void send(Player player, String message, Contents contents) {
    player.sendActionBar(
        MiniMessage.miniMessage()
            .deserialize(
                message,
                Placeholder.unparsed("count", Names.amount(contents.count())),
                Placeholder.component("item", contents.item().effectiveName())));
  }
}
