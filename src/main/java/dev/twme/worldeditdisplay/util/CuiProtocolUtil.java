package dev.twme.worldeditdisplay.util;

import java.nio.charset.StandardCharsets;
import java.util.List;

import org.bukkit.entity.Player;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPluginMessage;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerPluginMessage;

import dev.twme.worldeditdisplay.common.Constants;

/**
 * Helpers for the client-to-server side of the WorldEdit CUI protocol.
 */
public final class CuiProtocolUtil {
    private static final String CUI_VERSION_MESSAGE = "v|4";
    private static final List<String> CLEAR_MESSAGES = List.of("s|clear", "+s|clear");

    private CuiProtocolUtil() {
    }

    /**
     * Makes the client mod drop everything it draws: the player's selection and all multi-regions.
     *
     * <p>Needed whenever WorldEditDisplay takes over from an active client mod. From then on CUI
     * messages no longer reach the client, so its last regions would stay on screen until the
     * player changes world or reconnects. Sent silently, because WorldEditDisplay's own listener
     * would intercept the messages.</p>
     */
    public static void clearClientRegions(Player player) {
        for (String message : CLEAR_MESSAGES) {
            PacketEvents.getAPI().getPlayerManager().sendPacketSilently(player,
                    new WrapperPlayServerPluginMessage(Constants.CUI_CHANNEL,
                            message.getBytes(StandardCharsets.UTF_8)));
        }
    }

    /**
     * Registers the CUI channel and sends the protocol version as if it came from
     * the player. WorldEdit responds by sending the player's current selection,
     * which lets WorldEditDisplay rebuild its server-side selection state.
     */
    public static void requestSelectionRefresh(Player player) {
        WrapperPlayClientPluginMessage registerPacket = new WrapperPlayClientPluginMessage(
                Constants.REGISTER_CHANNEL,
                Constants.CUI_CHANNEL.getBytes(StandardCharsets.UTF_8)
        );
        WrapperPlayClientPluginMessage cuiVersionPacket = new WrapperPlayClientPluginMessage(
                Constants.CUI_CHANNEL,
                CUI_VERSION_MESSAGE.getBytes(StandardCharsets.UTF_8)
        );

        PacketEvents.getAPI().getPlayerManager().receivePacketSilently(player, registerPacket);
        PacketEvents.getAPI().getPlayerManager().receivePacketSilently(player, cuiVersionPacket);
    }
}
