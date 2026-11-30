package dev.twme.worldeditdisplay.util;

/** How Bedrock primitive text reaches a Bedrock player. */
public enum BedrockTransport {
    /** No primitive text; the player gets particle outlines and point markers. */
    NONE,
    /** Bedrock packets sent through the Geyser instance running on this server. */
    LOCAL_GEYSER,
    /**
     * TextDisplay entities that Geyser on a proxy or standalone (2.12.1 build 1311 or newer)
     * translates into the same primitive text.
     */
    TEXT_DISPLAY
}
