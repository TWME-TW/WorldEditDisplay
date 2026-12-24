package dev.twme.worldeditdisplay.listener;

import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerLocaleChangeEvent;

import dev.twme.worldeditdisplay.WorldEditDisplay;

/**
 * Listens for players changing client language.
 * Makes the plugin follow the new client language.
 */
public class PlayerLocaleChangeListener implements Listener {

    private final WorldEditDisplay plugin;

    public PlayerLocaleChangeListener(WorldEditDisplay plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerLocaleChange(PlayerLocaleChangeEvent event) {
        // Changing the client language replaces a language chosen with /wedisplay lang. The client
        // language itself is looked up for each message, so nothing has to be stored here.
        if (plugin.getLanguageManager().isAutoDetect()) {
            plugin.getLanguageManager().removePlayerLanguage(event.getPlayer().getUniqueId());
        }
    }
}
