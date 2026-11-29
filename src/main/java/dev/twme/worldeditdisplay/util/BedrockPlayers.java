package dev.twme.worldeditdisplay.util;

import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.PluginManager;
import org.geysermc.floodgate.api.FloodgateApi;
import org.geysermc.geyser.api.GeyserApi;

/**
 * Detects Bedrock clients through a local Geyser instance or Floodgate on the backend.
 */
public final class BedrockPlayers {
    private static final Logger LOGGER = Logger.getLogger(BedrockPlayers.class.getName());
    private static volatile boolean loggedProbeFailure;

    private BedrockPlayers() {}

    public static boolean isBedrockPlayer(UUID playerId) {
        if (playerId == null) return false;
        PluginManager plugins = Bukkit.getPluginManager();
        if (plugins == null) return false;
        return (plugins.isPluginEnabled("Geyser-Spigot") && Geyser.isBedrockPlayer(playerId))
                || (plugins.isPluginEnabled("floodgate") && Floodgate.isBedrockPlayer(playerId));
    }

    public static boolean supportsPrimitiveText(UUID playerId) {
        if (playerId == null) return false;
        PluginManager plugins = Bukkit.getPluginManager();
        if (plugins == null) return false;
        Plugin geyser = plugins.getPlugin("Geyser-Spigot");
        if (geyser == null || !geyser.isEnabled() || !Geyser.isBedrockPlayer(playerId)) return false;
        // The Geyser API version is shared by builds with and without primitive text.
        try {
            Class.forName("org.geysermc.geyser.entity.type.TextDisplayEntity", false,
                    geyser.getClass().getClassLoader()).getMethod("updatePrimitiveText");
            return GeyserPrimitiveText.isAvailable(geyser);
        } catch (ReflectiveOperationException | LinkageError error) {
            if (!loggedProbeFailure) {
                loggedProbeFailure = true;
                LOGGER.log(Level.FINE,
                        "Geyser primitive text is unavailable on this Geyser build; falling back to particles", error);
            }
            return false;
        }
    }

    private static final class Geyser {
        private static boolean isBedrockPlayer(UUID playerId) {
            try {
                GeyserApi api = GeyserApi.api();
                return api != null && api.isBedrockPlayer(playerId);
            } catch (RuntimeException | LinkageError ignored) {
                return false;
            }
        }
    }

    private static final class Floodgate {
        private static boolean isBedrockPlayer(UUID playerId) {
            try {
                FloodgateApi api = FloodgateApi.getInstance();
                return api != null && api.isFloodgatePlayer(playerId);
            } catch (RuntimeException | LinkageError ignored) {
                return false;
            }
        }
    }
}
