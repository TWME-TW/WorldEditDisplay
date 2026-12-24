package dev.twme.worldeditdisplay.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import dev.twme.worldeditdisplay.player.PlayerData;
import dev.twme.worldeditdisplay.util.GeyserPrimitiveText.BatchOp;
import dev.twme.worldeditdisplay.util.GeyserPrimitiveText.DrawOp;
import dev.twme.worldeditdisplay.util.GeyserPrimitiveText.Primitive;
import dev.twme.worldeditdisplay.util.GeyserPrimitiveText.RemoveOp;

class GeyserPrimitiveTextTest {
    private record Sent(UUID viewer, List<BatchOp> ops) {}

    @AfterEach
    void tearDown() {
        GeyserPrimitiveText.resetForTest();
    }

    @Test
    void batchGroupsDrawsAndRemovalsInOrderPerViewer() {
        List<Sent> sent = new ArrayList<>();
        GeyserPrimitiveText.setDispatcherForTest((viewer, ops) -> sent.add(new Sent(viewer, List.copyOf(ops))));

        UUID viewer = UUID.randomUUID();
        Primitive p1 = new Primitive(1L, 0, 0, 0, 0, 0, 0, 1f, "\u00a0");
        Primitive p2 = new Primitive(2L, 1, 0, 0, 0, 0, 0, 1f, "\u00a0");

        GeyserPrimitiveText.batch(() -> {
            GeyserPrimitiveText.remove(viewer, 10L, 2);
            GeyserPrimitiveText.batch(() -> GeyserPrimitiveText.draw(viewer, List.of(p1), Color.RED, true));
            assertTrue(sent.isEmpty(), "nested batch must not flush early");
            GeyserPrimitiveText.draw(viewer, List.of(p2), Color.BLUE, false);
        });

        assertEquals(1, sent.size());
        assertEquals(viewer, sent.get(0).viewer());
        assertEquals(3, sent.get(0).ops().size());
        assertInstanceOf(RemoveOp.class, sent.get(0).ops().get(0));
        assertInstanceOf(DrawOp.class, sent.get(0).ops().get(1));
        assertInstanceOf(DrawOp.class, sent.get(0).ops().get(2));
    }

    @Test
    void batchCleansUpThreadLocalWhenActionThrows() {
        List<Sent> sent = new ArrayList<>();
        GeyserPrimitiveText.setDispatcherForTest((viewer, ops) -> sent.add(new Sent(viewer, List.copyOf(ops))));

        UUID viewer = UUID.randomUUID();
        assertThrows(IllegalStateException.class, () -> GeyserPrimitiveText.batch(() -> {
            GeyserPrimitiveText.remove(viewer, 1L, 1);
            throw new IllegalStateException("boom");
        }));

        // Removal queued before throw was flushed, and thread-local batch is cleared.
        assertEquals(1, sent.size());
        GeyserPrimitiveText.remove(viewer, 2L, 1);
        assertEquals(2, sent.size());
    }

    @Test
    void failedFlushThrowsAndRetriesRemovals() {
        List<Sent> sent = new ArrayList<>();
        GeyserPrimitiveText.setDispatcherForTest((viewer, ops) -> {
            sent.add(new Sent(viewer, List.copyOf(ops)));
            if (sent.size() == 1) throw new IllegalStateException("send failed");
        });

        UUID viewer = UUID.randomUUID();
        Primitive primitive = new Primitive(1L, 0, 0, 0, 0, 0, 0, 1f, " ");
        assertThrows(IllegalStateException.class, () -> GeyserPrimitiveText.batch(() -> {
            GeyserPrimitiveText.remove(viewer, 10L, 2);
            GeyserPrimitiveText.draw(viewer, List.of(primitive), Color.RED, true);
        }));

        assertEquals(2, sent.size());
        assertEquals(1, sent.get(1).ops().size());
        assertInstanceOf(RemoveOp.class, sent.get(1).ops().get(0));
    }

    @Test
    void ignoresNullAndEmptyInputsSafely() {
        List<Sent> sent = new ArrayList<>();
        GeyserPrimitiveText.setDispatcherForTest((viewer, ops) -> sent.add(new Sent(viewer, List.copyOf(ops))));

        UUID viewer = UUID.randomUUID();
        GeyserPrimitiveText.draw(null, List.of(), Color.RED, true);
        GeyserPrimitiveText.draw(viewer, List.of(), Color.RED, true);
        GeyserPrimitiveText.remove(null, 1L, 5);
        GeyserPrimitiveText.remove(viewer, 1L, 0);
        GeyserPrimitiveText.remove(viewer, 1L, -1);

        assertTrue(sent.isEmpty());
        assertFalse(BedrockPlayers.isBedrockPlayer(null));
        assertEquals(BedrockTransport.NONE, BedrockPlayers.transport(null, true));
    }

    @Test
    void playerDataBedrockPrimitiveTextRequiresBedrockPlayerAndTransport() {
        PlayerData data = new PlayerData(null);
        assertFalse(data.isBedrockPrimitiveText());
        data.setBedrockTransport(BedrockTransport.LOCAL_GEYSER);
        assertFalse(data.isBedrockPrimitiveText());
        assertEquals(BedrockTransport.NONE, data.getBedrockTransport());
        data.setBedrockPlayer(true);
        assertTrue(data.isBedrockPrimitiveText());
        assertFalse(data.isParticleFallback());
        data.setBedrockTransport(BedrockTransport.TEXT_DISPLAY);
        assertEquals(BedrockTransport.TEXT_DISPLAY, data.getBedrockTransport());
        assertTrue(data.isBedrockPrimitiveText());
        assertFalse(data.isParticleFallback());
        data.setBedrockTransport(null);
        assertFalse(data.isBedrockPrimitiveText());
        assertTrue(data.isParticleFallback());
    }
}
