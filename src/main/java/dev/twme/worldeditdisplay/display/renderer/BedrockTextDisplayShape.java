package dev.twme.worldeditdisplay.display.renderer;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.joml.Matrix3f;
import org.joml.Quaternionf;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.protocol.entity.type.EntityTypes;
import com.github.retrooper.packetevents.protocol.player.User;
import com.github.retrooper.packetevents.protocol.world.Location;
import com.github.retrooper.packetevents.util.Quaternion4f;
import com.github.retrooper.packetevents.util.Vector3f;

import dev.twme.textdisplayshape.packet.PacketShapeFactory;
import dev.twme.textdisplayshape.shape.Shape;
import io.github.twme.virtualentities.VirtualEntity;
import io.github.twme.virtualentities.VirtualViewer;
import io.github.twme.virtualentities.metadata.EntityMetadataFlags;
import io.github.twme.virtualentities.metadata.GeneratedEntityMetadataKeys;
import net.kyori.adventure.text.Component;

/**
 * Bedrock overlays for players who joined through Geyser on a proxy or a standalone Geyser.
 * Each panel is sent as a single-row TextDisplay, which Geyser 2.12.1 build 1311 or newer turns
 * into the primitive text that {@link BedrockTextShape} sends through a local Geyser.
 */
final class BedrockTextDisplayShape implements Shape {
    // Geyser wraps text at the line width (200 by default); panels are up to about 625 pixels wide.
    static final int NO_WRAP_LINE_WIDTH = 1 << 16;
    // Geyser turns the transformation into Euler angles without handling gimbal lock, which happens
    // when a panel's text row runs along Z. Turning those panels this far within their own plane
    // keeps the angles accurate; the panel ends move by about 0.25 mm per block of panel width.
    static final float GIMBAL_TILT = 5.0e-4f;
    private static final Quaternionf FLIP_Y = new Quaternionf(0, 1, 0, 0);
    private static final float VIEW_RANGE = 100f;
    // Geyser makes the glyph color transparent, like the local transport; the panels hold no glyphs.
    private static final byte TRANSPARENT_TEXT = 0;
    private static final byte BILLBOARD_FIXED = 0;
    private static final Quaternion4f NO_ROTATION = new Quaternion4f(0, 0, 0, 1);

    private final PacketShapeFactory factory;
    private final List<BedrockTextGeometry.Panel> panels;
    private final int argb;
    private final boolean seeThrough;
    private final List<VirtualEntity> entities = new ArrayList<>();
    private final Set<UUID> viewers = new HashSet<>();
    private double originX;
    private double originY;
    private double originZ;
    private double offsetX;
    private double offsetY;
    private double offsetZ;
    private boolean spawned;

    BedrockTextDisplayShape(PacketShapeFactory factory, org.bukkit.Location origin,
                            List<BedrockTextGeometry.Panel> panels, org.bukkit.Color color, boolean seeThrough) {
        this.factory = factory;
        this.panels = panels;
        this.argb = color.asARGB();
        this.seeThrough = seeThrough;
        this.originX = origin.getX();
        this.originY = origin.getY();
        this.originZ = origin.getZ();
    }

    @Override
    public synchronized void spawn() {
        if (spawned) return;
        spawned = true;
        try {
            List<VirtualViewer> targets = new ArrayList<>();
            for (UUID viewer : viewers) {
                VirtualViewer target = viewer(viewer);
                if (target != null) targets.add(target);
            }
            for (BedrockTextGeometry.Panel panel : panels) {
                entities.add(spawnEntity(panel, targets));
            }
        } catch (RuntimeException | LinkageError error) {
            try {
                remove();
            } catch (RuntimeException | LinkageError cleanupError) {
                error.addSuppressed(cleanupError);
            }
            throw error;
        }
    }

    private VirtualEntity spawnEntity(BedrockTextGeometry.Panel panel, List<VirtualViewer> targets) {
        Placement placement = placement(panel, originX - offsetX, originY - offsetY, originZ - offsetZ);
        Quaternionf rotation = placement.rotation();
        float scale = placement.scale();
        VirtualEntity entity = factory.entityManager().entity(EntityTypes.TEXT_DISPLAY).metadata().build();
        entity.metadata()
                .set(GeneratedEntityMetadataKeys.TextDisplay.TEXT, Component.text(panel.text()))
                .set(GeneratedEntityMetadataKeys.TextDisplay.LINE_WIDTH, NO_WRAP_LINE_WIDTH)
                .set(GeneratedEntityMetadataKeys.TextDisplay.BACKGROUND_COLOR, argb)
                .set(GeneratedEntityMetadataKeys.TextDisplay.TEXT_OPACITY, TRANSPARENT_TEXT)
                .setFlag(EntityMetadataFlags.TextDisplay.SEE_THROUGH, seeThrough)
                .set(GeneratedEntityMetadataKeys.Display.BILLBOARD_RENDER_CONSTRAINTS, BILLBOARD_FIXED)
                .set(GeneratedEntityMetadataKeys.Display.TRANSLATION, vector(placement.translation()))
                .set(GeneratedEntityMetadataKeys.Display.SCALE, new Vector3f(scale, scale, scale))
                .set(GeneratedEntityMetadataKeys.Display.LEFT_ROTATION,
                        new Quaternion4f(rotation.x, rotation.y, rotation.z, rotation.w))
                .set(GeneratedEntityMetadataKeys.Display.RIGHT_ROTATION, NO_ROTATION)
                .set(GeneratedEntityMetadataKeys.Display.VIEW_RANGE, VIEW_RANGE);
        for (VirtualViewer target : targets) entity.addViewer(target);
        entity.spawn(origin());
        return entity;
    }

    @Override
    public synchronized void remove() {
        if (!spawned) return;
        spawned = false;
        try {
            for (VirtualEntity entity : entities) entity.remove();
        } finally {
            entities.clear();
        }
    }

    @Override
    public synchronized boolean isSpawned() {
        return spawned;
    }

    @Override
    public synchronized void addViewer(UUID viewerId) {
        if (!viewers.add(viewerId) || !spawned) return;
        VirtualViewer target = viewer(viewerId);
        if (target == null) return;
        for (VirtualEntity entity : entities) entity.addViewer(target);
    }

    @Override
    public synchronized void removeViewer(UUID viewerId) {
        if (!viewers.remove(viewerId) || !spawned) return;
        for (VirtualEntity entity : entities) entity.removeViewer(viewerId);
    }

    @Override
    public synchronized Set<UUID> getViewerUUIDs() {
        return Set.copyOf(viewers);
    }

    @Override
    public synchronized List<UUID> getEntityUUIDs() {
        List<UUID> uuids = new ArrayList<>(entities.size());
        for (VirtualEntity entity : entities) uuids.add(entity.uuid());
        return uuids;
    }

    @Override
    public int getEntityCount() {
        return panels.size();
    }

    /**
     * Keeps the entities near the player. Geyser attaches each primitive to its entity, so the
     * entity has to stay where the Bedrock client still tracks it.
     */
    @Override
    public synchronized void teleportOrigin(double x, double y, double z) {
        originX = x;
        originY = y;
        originZ = z;
        if (!spawned) return;
        Location target = origin();
        factory.batch(() -> {
            for (int i = 0; i < entities.size(); i++) {
                VirtualEntity entity = entities.get(i);
                Placement placement = placement(panels.get(i), originX - offsetX, originY - offsetY,
                        originZ - offsetZ);
                entity.metadata().set(GeneratedEntityMetadataKeys.Display.TRANSLATION,
                        vector(placement.translation()));
                entity.syncMetadata();
                entity.teleport(target);
            }
        });
    }

    @Override
    public synchronized void translate(double x, double y, double z) {
        offsetX += x;
        offsetY += y;
        offsetZ += z;
        originX += x;
        originY += y;
        originZ += z;
        if (!spawned) return;
        Location target = origin();
        // The primitives follow their entities, so only the entities move.
        factory.batch(() -> {
            for (VirtualEntity entity : entities) entity.teleport(target);
        });
    }

    private Location origin() {
        return new Location(originX, originY, originZ, 0f, 0f);
    }

    private VirtualViewer viewer(UUID viewerId) {
        Player player = Bukkit.getPlayer(viewerId);
        if (player == null || !player.isOnline()) return null;
        User user = PacketEvents.getAPI().getPlayerManager().getUser(player);
        return user == null ? null : factory.viewer(user);
    }

    private static Vector3f vector(org.joml.Vector3f value) {
        return new Vector3f(value.x, value.y, value.z);
    }

    /**
     * The TextDisplay transformation for a panel whose entity stands at {@code entity}, given in the
     * panel's original coordinates.
     */
    static Placement placement(BedrockTextGeometry.Panel panel, double entityX, double entityY, double entityZ) {
        var position = panel.position();
        return new Placement(new org.joml.Vector3f(
                (float) (position.x - entityX), (float) (position.y - entityY), (float) (position.z - entityZ)),
                geyserSafeRotation(panel.rotation()), panel.scale());
    }

    /**
     * Returns the rotation unchanged unless Geyser's Euler conversion would lose it, in which case
     * the panel is turned by {@link #GIMBAL_TILT} within its own plane, in the direction that moves
     * it further from the singular orientation.
     */
    static Quaternionf geyserSafeRotation(Quaternionf rotation) {
        if (horizontal(rotation) >= GIMBAL_TILT) return new Quaternionf(rotation);
        Quaternionf forward = new Quaternionf(rotation).rotateZ(GIMBAL_TILT);
        Quaternionf backward = new Quaternionf(rotation).rotateZ(-GIMBAL_TILT);
        return horizontal(forward) >= horizontal(backward) ? forward : backward;
    }

    // Geyser's yaw is atan2(-m20, hypot(m00, m10)); a zero hypot leaves pitch and roll undefined.
    private static double horizontal(Quaternionf rotation) {
        Matrix3f transform = new Matrix3f().rotation(rotation).rotate(FLIP_Y);
        return Math.hypot(transform.m00(), transform.m01());
    }

    record Placement(org.joml.Vector3f translation, Quaternionf rotation, float scale) {}
}
