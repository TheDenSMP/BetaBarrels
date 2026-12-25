package com.densmp.denbarrels;

import com.densmp.denbarrels.barrel.Barrels;
import com.densmp.denbarrels.config.ConfigLoaderModule;
import com.densmp.denbarrels.legacy.LegacyImporter;
import com.densmp.denbarrels.listener.BlockListener;
import com.densmp.denbarrels.listener.ClickListener;
import com.densmp.denbarrels.listener.HopperListener;
import com.google.inject.Injector;
import java.sql.SQLException;
import java.util.List;
import java.util.logging.Level;
import me.bristermitten.mittenlib.MittenLib;
import org.bukkit.event.Listener;
import org.bukkit.plugin.java.JavaPlugin;

/** Barrels that hold any amount of one item. Replaces BetaBarrels. */
public class DenBarrels extends JavaPlugin {
  private Injector injector;

  @Override
  public void onEnable() {
    if (getServer().getPluginManager().getPlugin("BetaBarrels") != null) {
      getLogger().severe("BetaBarrels is still installed. Remove its jar and keep its folder.");
      getServer().getPluginManager().disablePlugin(this);
      return;
    }
    injector = MittenLib.withDefaults(this).config(new ConfigLoaderModule()).setup();

    LegacyImporter importer = injector.getInstance(LegacyImporter.class);
    try {
      importer.start();
    } catch (SQLException e) {
      // carrying on would let players refill barrels that still have contents waiting
      getLogger().log(Level.SEVERE, "Could not read BetaBarrels' database, so not starting", e);
      getServer().getPluginManager().disablePlugin(this);
      return;
    }

    List<Listener> listeners =
        List.of(
            importer,
            injector.getInstance(ClickListener.class),
            injector.getInstance(BlockListener.class),
            injector.getInstance(HopperListener.class));
    listeners.forEach(listener -> getServer().getPluginManager().registerEvents(listener, this));
  }

  @Override
  public void onDisable() {
    if (injector != null) {
      injector.getInstance(Barrels.class).settleAll();
    }
  }
}
