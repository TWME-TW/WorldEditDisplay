package dev.twme.worldeditdisplay.util;

import java.awt.Color;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.bukkit.plugin.Plugin;
import org.geysermc.geyser.api.GeyserApi;

/** Sends world-space Bedrock primitives through the local Geyser connection. */
public final class GeyserPrimitiveText {
    static final int MAX_SHAPES_PER_PACKET = 512;

    private static final Logger LOGGER = Logger.getLogger(GeyserPrimitiveText.class.getName());
    private static final String BEDROCK = "org.cloudburstmc.protocol.bedrock.";
    private static final Color INVISIBLE_TEXT = new Color(255, 255, 255, 0);
    // Matches Java's viewRange(100f) multiplied by 64 blocks (same conversion Geyser uses).
    private static final float MAX_RENDER_DISTANCE = 6400f;

    private static volatile GeyserPrimitiveText instance;
    private static volatile Dispatcher dispatcher;
    private static volatile boolean loggedInitFailure;
    private static final ThreadLocal<Batch> CURRENT_BATCH = new ThreadLocal<>();

    private final ClassLoader loader;
    private final Class<?> sessionType;
    private final Constructor<?> packetConstructor;
    private final Constructor<?> textConstructor;
    private final Constructor<?> removeConstructor;
    private final Method shapes;
    private final Method vector;
    private final Method dimension;
    private final Method dimensionId;
    private final Method useRotation;
    private final Method background;
    private final Method depthTest;
    private final Method renderDistance;
    private final Method closed;
    private final Method send;

    private GeyserPrimitiveText(ClassLoader loader) throws ReflectiveOperationException {
        this.loader = loader;
        Class<?> vectorType = loader.loadClass("org.cloudburstmc.math.vector.Vector3f");
        Class<?> textType = loader.loadClass(BEDROCK + "data.debugshape.DebugText");
        Class<?> packetType = loader.loadClass(BEDROCK + "packet.DebugDrawerPacket");
        sessionType = loader.loadClass("org.geysermc.geyser.session.GeyserSession");
        packetConstructor = packetType.getConstructor();
        textConstructor = textType.getConstructor(long.class, int.class, vectorType, Float.class,
                vectorType, Float.class, Color.class, String.class);
        removeConstructor = loader.loadClass(BEDROCK + "data.debugshape.DebugShape").getConstructor(long.class);
        shapes = packetType.getMethod("getShapes");
        vector = vectorType.getMethod("from", float.class, float.class, float.class);
        dimension = sessionType.getMethod("getBedrockDimension");
        dimensionId = dimension.getReturnType().getMethod("bedrockId");
        useRotation = textType.getMethod("setUseRotation", boolean.class);
        background = textType.getMethod("setBackgroundColor", Color.class);
        depthTest = textType.getMethod("setDepthTest", boolean.class);
        renderDistance = textType.getMethod("setMaximumRenderDistance", Float.class);
        closed = sessionType.getMethod("isClosed");
        send = sessionType.getMethod("sendUpstreamPacket", loader.loadClass(BEDROCK + "packet.BedrockPacket"));
    }

    public static synchronized boolean isAvailable(Plugin geyser) {
        if (geyser == null) return false;
        ClassLoader loader = geyser.getClass().getClassLoader();
        if (instance != null && instance.loader == loader) return true;
        try {
            GeyserPrimitiveText created = new GeyserPrimitiveText(loader);
            instance = created;
            dispatcher = created::sendBatch;
            loggedInitFailure = false;
            return true;
        } catch (ReflectiveOperationException | LinkageError error) {
            instance = null;
            dispatcher = null;
            if (!loggedInitFailure) {
                loggedInitFailure = true;
                LOGGER.log(Level.WARNING,
                        "Failed to initialize Geyser primitive text transport; falling back to particles", error);
            }
            return false;
        }
    }

    /**
     * Groups all {@link #draw} and {@link #remove} calls on the current thread into
     * as few {@code DebugDrawerPacket}s as possible, flushing when the outermost batch ends.
     * A failed flush throws from here, not from the queued calls.
     */
    public static void batch(Runnable action) {
        beginBatch();
        try {
            action.run();
        } finally {
            endBatch();
        }
    }

    public static void beginBatch() {
        Batch batch = CURRENT_BATCH.get();
        if (batch == null) {
            batch = new Batch();
            CURRENT_BATCH.set(batch);
        }
        batch.depth++;
    }

    public static void endBatch() {
        Batch batch = CURRENT_BATCH.get();
        if (batch == null) return;
        batch.depth--;
        if (batch.depth > 0) return;
        CURRENT_BATCH.remove();
        if (batch.ops.isEmpty()) return;
        Dispatcher active = dispatcher;
        if (active == null) return;
        for (Map.Entry<UUID, List<BatchOp>> entry : batch.ops.entrySet()) {
            try {
                active.send(entry.getKey(), entry.getValue());
            } catch (RuntimeException | LinkageError error) {
                retryRemovals(active, entry.getKey(), entry.getValue(), error);
                throw error;
            }
        }
    }

    // Callers forget removed IDs, so a lost removal would stay on the client.
    private static void retryRemovals(Dispatcher active, UUID viewer, List<BatchOp> ops, Throwable cause) {
        List<BatchOp> removals = ops.stream().filter(RemoveOp.class::isInstance).toList();
        if (removals.isEmpty()) return;
        try {
            active.send(viewer, removals);
        } catch (RuntimeException | LinkageError retryError) {
            if (retryError != cause) cause.addSuppressed(retryError);
        }
    }

    public static void draw(UUID viewer, List<Primitive> primitives, Color color, boolean seeThrough) {
        if (viewer == null || primitives == null || primitives.isEmpty()) return;
        DrawOp op = new DrawOp(List.copyOf(primitives), color, seeThrough);
        Batch batch = CURRENT_BATCH.get();
        if (batch != null) {
            batch.ops.computeIfAbsent(viewer, k -> new ArrayList<>()).add(op);
            return;
        }
        Dispatcher active = dispatcher;
        if (active == null) return;
        active.send(viewer, List.of(op));
    }

    public static void remove(UUID viewer, long firstId, int count) {
        if (viewer == null || count <= 0) return;
        RemoveOp op = new RemoveOp(firstId, count);
        Batch batch = CURRENT_BATCH.get();
        if (batch != null) {
            batch.ops.computeIfAbsent(viewer, k -> new ArrayList<>()).add(op);
            return;
        }
        Dispatcher active = dispatcher;
        if (active == null) return;
        active.send(viewer, List.of(op));
    }

    static void setDispatcherForTest(Dispatcher testDispatcher) {
        dispatcher = testDispatcher;
    }

    static void resetForTest() {
        CURRENT_BATCH.remove();
        dispatcher = instance != null ? instance::sendBatch : null;
    }

    private static GeyserApi safeGeyserApi() {
        try {
            return GeyserApi.api();
        } catch (RuntimeException | LinkageError ignored) {
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    private void sendBatch(UUID viewer, List<BatchOp> ops) {
        if (ops.isEmpty()) return;
        GeyserApi api = safeGeyserApi();
        if (api == null) return;
        Object session;
        try {
            session = api.connectionByUuid(viewer);
        } catch (RuntimeException | LinkageError ignored) {
            return;
        }
        if (!sessionType.isInstance(session)) return;
        try {
            if ((boolean) closed.invoke(session)) return;
            Integer cachedDimensionId = null;
            Object packet = packetConstructor.newInstance();
            List<Object> entries = (List<Object>) shapes.invoke(packet);

            for (BatchOp op : ops) {
                if (op instanceof RemoveOp removeOp) {
                    for (int i = 0; i < removeOp.count(); i++) {
                        entries.add(removeConstructor.newInstance(removeOp.firstId() + i));
                        if (entries.size() >= MAX_SHAPES_PER_PACKET) {
                            send.invoke(session, packet);
                            packet = packetConstructor.newInstance();
                            entries = (List<Object>) shapes.invoke(packet);
                        }
                    }
                } else if (op instanceof DrawOp drawOp) {
                    if (cachedDimensionId == null) {
                        Object currentDimension = dimension.invoke(session);
                        if (currentDimension == null) continue;
                        cachedDimensionId = (int) dimensionId.invoke(currentDimension);
                    }
                    int dimId = cachedDimensionId;
                    for (Primitive primitive : drawOp.primitives()) {
                        Object position = vector.invoke(null, primitive.x(), primitive.y(), primitive.z());
                        Object rotation = vector.invoke(null, primitive.pitch(), primitive.yaw(), primitive.roll());
                        Object text = textConstructor.newInstance(primitive.id(), dimId, position, primitive.scale(),
                                rotation, null, INVISIBLE_TEXT, primitive.text());
                        useRotation.invoke(text, true);
                        background.invoke(text, drawOp.color());
                        depthTest.invoke(text, !drawOp.seeThrough());
                        renderDistance.invoke(text, MAX_RENDER_DISTANCE);
                        entries.add(text);
                        if (entries.size() >= MAX_SHAPES_PER_PACKET) {
                            send.invoke(session, packet);
                            packet = packetConstructor.newInstance();
                            entries = (List<Object>) shapes.invoke(packet);
                        }
                    }
                }
            }

            if (!entries.isEmpty()) {
                send.invoke(session, packet);
            }
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("Could not send Bedrock selection geometry", exception);
        }
    }

    @FunctionalInterface
    interface Dispatcher {
        void send(UUID viewer, List<BatchOp> ops);
    }

    sealed interface BatchOp permits DrawOp, RemoveOp {}

    record DrawOp(List<Primitive> primitives, Color color, boolean seeThrough) implements BatchOp {}

    record RemoveOp(long firstId, int count) implements BatchOp {}

    private static final class Batch {
        int depth;
        final Map<UUID, List<BatchOp>> ops = new LinkedHashMap<>();
    }

    public record Primitive(long id, float x, float y, float z,
                            float pitch, float yaw, float roll, float scale, String text) {}
}
