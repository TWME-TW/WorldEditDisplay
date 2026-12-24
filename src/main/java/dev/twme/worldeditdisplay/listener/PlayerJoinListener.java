package dev.twme.worldeditdisplay.listener;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

import dev.twme.worldeditdisplay.WorldEditDisplay;
import dev.twme.worldeditdisplay.player.PlayerData;
import dev.twme.worldeditdisplay.util.BedrockPlayers;
import dev.twme.worldeditdisplay.util.CuiProtocolUtil;
import dev.twme.worldeditdisplay.util.ServerRendererPreference;
import dev.twme.worldeditdisplay.util.VersionChecker;
import io.github.retrooper.packetevents.util.folia.FoliaScheduler;

/**
 * Handles player join events.
 * Initializes language, PlayerData, rendering permissions, and CUI registration.
 */
public class PlayerJoinListener implements Listener {

    private final WorldEditDisplay plugin;

    public PlayerJoinListener(WorldEditDisplay plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();

        // Initialize player language
        plugin.getLanguageManager().getPlayerLanguage(player);

        // Set auto-rendering based on permissions
        PlayerData playerData = PlayerData.getPlayerData(player);
        playerData.setRenderingEnabled(player.hasPermission("worldeditdisplay.render.auto-enable"));

        // Restore a previous /wedisplay toggle choice to keep WorldEditDisplay over a detected CUI client
        if (ServerRendererPreference.isForced(plugin, player)) {
            playerData.setServerRendererForced(true);
        }

        playerData.setBedrockPlayer(BedrockPlayers.isBedrockPlayer(player.getUniqueId()));
        if (playerData.isBedrockPlayer()) {
            playerData.setBedrockTransport(BedrockPlayers.transport(player.getUniqueId(),
                    plugin.getRenderSettings().isBedrockProxyTextDisplay()));
        }

        // Detect client version: < 1.19.4 players use particle fallback (no TextDisplay support)
        if (VersionChecker.isViaVersionAvailable()) {
            playerData.setParticleFallback(VersionChecker.needsParticleFallback(player));
        }

        // Initialize viewall/label session defaults from permission nodes
        if (player.hasPermission("worldeditdisplay.use.view.defaultenable")) {
            playerData.setViewAllEnabled(true);
            plugin.getViewAllPlayers().add(player.getUniqueId());
        }
        if (player.hasPermission("worldeditdisplay.use.view.label.defaultenable")) {
            playerData.setShowLabels(true);
        }

        // Delay one second to allow CUI registration first
        FoliaScheduler.getEntityScheduler().execute(player, plugin, () -> {
            if (!player.isOnline()) return; // player left

            CuiProtocolUtil.requestSelectionRefresh(player);
        }, null, 20L); // 20 ticks = 1 second
    }
}
