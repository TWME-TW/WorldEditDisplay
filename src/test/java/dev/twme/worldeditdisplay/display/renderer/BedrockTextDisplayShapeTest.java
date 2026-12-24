package dev.twme.worldeditdisplay.display.renderer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.bukkit.Axis;
import org.joml.Matrix3d;
import org.joml.Quaternionf;
import org.joml.Vector3d;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import dev.twme.worldeditdisplay.display.renderer.BedrockTextDisplayShape.Placement;
import dev.twme.worldeditdisplay.display.renderer.BedrockTextGeometry.Panel;
import dev.twme.worldeditdisplay.display.renderer.BedrockTextGeometry.Stroke;
import dev.twme.worldeditdisplay.util.GeyserPrimitiveText.Primitive;

/**
 * Checks that a panel sent as a TextDisplay through a remote Geyser lands where the local
 * transport draws it. {@link #geyser} ports Geyser's translation, in float precision like Geyser.
 */
class BedrockTextDisplayShapeTest {
    // The gimbal tilt and Geyser's float math move corners by under a millimetre. Far from 0,0
    // the local transport's float world coordinates round by more than that.
    private static final double CORNER_TOLERANCE = 0.001;

    @Test
    void remoteGeyserDrawsPanelsWhereTheLocalTransportDoesThem() {
        for (Vector3d entity : List.of(new Vector3d(-86.3, -58.38, -66.7), new Vector3d(12_349.5, 65.62, -23_451.2))) {
            List<Panel> panels = selectionPanels(entity);
            int tilted = 0;
            double worst = 0;
            for (Panel panel : panels) {
                Placement placement = BedrockTextDisplayShape.placement(panel, entity.x, entity.y, entity.z);
                if (!placement.rotation().equals(panel.rotation(), 0f)) tilted++;

                Primitive local = BedrockTextShape.primitive(panel, 0, 0, 0, 0);
                Primitive remote = geyser(placement, entity);
                assertEquals(local.scale(), remote.scale(), local.scale() * 1e-5f);
                worst = Math.max(worst, cornerDistance(local, remote, panel));
            }
            assertTrue(tilted > 0, "the selection should include panels whose rows run along Z");
            double tolerance = CORNER_TOLERANCE + 2 * Math.ulp((float) Math.max(Math.abs(entity.x), Math.abs(entity.z)));
            assertTrue(worst < tolerance, "worst corner distance " + worst + " at " + entity);
        }
    }

    @Test
    void geyserLosesRowsAlongZWithoutTheTilt() {
        Vector3d entity = new Vector3d(-86.3, -58.38, -66.7);
        double worst = 0;
        for (Panel panel : selectionPanels(entity)) {
            Placement placement = BedrockTextDisplayShape.placement(panel, entity.x, entity.y, entity.z);
            Placement untilted = new Placement(placement.translation(), panel.rotation(), placement.scale());
            worst = Math.max(worst, cornerDistance(BedrockTextShape.primitive(panel, 0, 0, 0, 0),
                    geyser(untilted, entity), panel));
        }
        assertTrue(worst > 0.1, "Geyser's Euler conversion was expected to misplace untilted panels, worst " + worst);
    }

    @Test
    void placementIsRelativeToTheEntity() {
        Panel panel = BedrockTextGeometry.line(new Vector3f(10, 64, 10), new Vector3f(20, 64, 10), 0.06f).get(0);
        Placement placement = BedrockTextDisplayShape.placement(panel, 8.5, 63, 12.25);

        assertEquals(panel.position().x - 8.5, placement.translation().x, 1e-5);
        assertEquals(panel.position().y - 63, placement.translation().y, 1e-5);
        assertEquals(panel.position().z - 12.25, placement.translation().z, 1e-5);
        assertEquals(panel.scale(), placement.scale());
        assertTrue(placement.rotation().equals(panel.rotation(), 0f));
    }

    @Test
    void lineWidthKeepsTheWidestPanelOnOneRow() {
        // Geyser counts at most 9 pixels for any character; faces stay under 625 pixels per row.
        Panel widest = BedrockTextGeometry.face(new Vector3f(0, 64, 0), new Vector3f(40, 64, 0),
                new Vector3f(0, 64.5f, 0), false).get(0);
        assertTrue(widest.text().length() * 9 < BedrockTextDisplayShape.NO_WRAP_LINE_WIDTH);
    }

    /** Lines, cuboid edges, faces and sloped shapes like the renderers produce around the entity. */
    private static List<Panel> selectionPanels(Vector3d around) {
        Vector3f min = new Vector3f((float) Math.floor(around.x) - 3, (float) Math.floor(around.y) - 2,
                (float) Math.floor(around.z) - 3);
        Vector3f max = new Vector3f(min).add(10, 7, 6);
        List<Panel> panels = new ArrayList<>();
        Vector3f[] corners = new Vector3f[8];
        for (int i = 0; i < 8; i++) {
            corners[i] = new Vector3f((i & 4) == 0 ? min.x : max.x, (i & 2) == 0 ? min.y : max.y,
                    (i & 1) == 0 ? min.z : max.z);
        }
        int[][] edges = {{0, 1}, {0, 4}, {1, 5}, {4, 5}, {2, 3}, {2, 6}, {3, 7}, {6, 7}, {0, 2}, {1, 3}, {4, 6}, {5, 7}};
        for (int[] edge : edges) {
            Vector3f start = corners[edge[0]];
            Vector3f end = corners[edge[1]];
            panels.addAll(BedrockTextGeometry.line(start, end, 0.06f));
            for (Axis axis : Axis.values()) {
                int component = axis.ordinal();
                if (start.get(component) != end.get(component)) continue;
                int inward = start.get(component) == min.get(component) ? 1 : -1;
                panels.addAll(BedrockTextGeometry.line(start, end, 0.06f, new Stroke(axis, inward)));
            }
        }
        // Cuboid faces: bottom/top, north/south, west/east.
        panels.addAll(BedrockTextGeometry.cuboidFace(corners[0], corners[4], corners[1]));
        panels.addAll(BedrockTextGeometry.cuboidFace(corners[2], corners[6], corners[3]));
        panels.addAll(BedrockTextGeometry.cuboidFace(corners[0], corners[4], corners[2]));
        panels.addAll(BedrockTextGeometry.cuboidFace(corners[1], corners[5], corners[3]));
        panels.addAll(BedrockTextGeometry.cuboidFace(corners[0], corners[1], corners[2]));
        panels.addAll(BedrockTextGeometry.cuboidFace(corners[4], corners[5], corners[6]));
        // Polygon walls, polyhedron triangles and sloped cylinder or ellipsoid strokes.
        panels.addAll(BedrockTextGeometry.face(corners[0], corners[5], corners[2], false));
        panels.addAll(BedrockTextGeometry.face(corners[0], corners[7], corners[6], true));
        panels.addAll(BedrockTextGeometry.face(corners[1], corners[6], corners[4], true));
        panels.addAll(BedrockTextGeometry.line(corners[0], corners[7], 0.06f));
        panels.addAll(BedrockTextGeometry.line(corners[1], new Vector3f(corners[1]).add(0.3f, 0, 4), 0.06f));
        panels.addAll(BedrockTextGeometry.line(corners[2], new Vector3f(corners[2]).add(0, 0.2f, 5), 0.06f));
        return panels;
    }

    /** Largest distance between matching corners of the two drawn text boxes. */
    private static double cornerDistance(Primitive local, Primitive remote, Panel panel) {
        double halfWidth = (panel.text().length() * 9 + 1) * 0.025 * panel.scale() / 2;
        double height = 0.25 * panel.scale();
        double worst = 0;
        for (double[] corner : new double[][] {{-halfWidth, 0}, {halfWidth, 0}, {-halfWidth, -height}, {halfWidth, -height}}) {
            Vector3d a = bedrockPoint(local, corner[0], corner[1]);
            Vector3d b = bedrockPoint(remote, corner[0], corner[1]);
            worst = Math.max(worst, a.distance(b));
        }
        return worst;
    }

    /** Bedrock rebuilds the rotation from Geyser's angles as Rz(roll) Ry(yaw) Rx(pitch). */
    private static Vector3d bedrockPoint(Primitive primitive, double x, double y) {
        Matrix3d rotation = new Matrix3d()
                .rotateZ(Math.toRadians(primitive.roll()))
                .rotateY(Math.toRadians(primitive.yaw()))
                .rotateX(Math.toRadians(primitive.pitch()));
        return rotation.transform(new Vector3d(x, y, 0)).add(primitive.x(), primitive.y(), primitive.z());
    }

    // ---------------------------------------------------------------------------------------------
    //  Geyser 2.12.1 build 1312, TextDisplayEntity#applyTransformation and the CloudburstMC Math it
    //  calls, for a FIXED billboard with zero yaw and pitch and one line of text. Matrices are
    //  row-major float[16], as Cloudburst's Matrix4f.
    // ---------------------------------------------------------------------------------------------

    private static final float JAVA_LINE_HEIGHT = 0.25f;
    private static final float BEDROCK_LINE_HEIGHT = 0.266071429f;
    private static final float BEDROCK_SCALE_FACTOR = JAVA_LINE_HEIGHT / BEDROCK_LINE_HEIGHT;
    private static final float BEDROCK_ANCHOR_OFFSET = JAVA_LINE_HEIGHT * 0.1f;

    private static Primitive geyser(Placement placement, Vector3d entity) {
        Quaternionf left = placement.rotation();
        float scale = placement.scale();
        float[] lsr = mul(mul(rotation(left.x, left.y, left.z, left.w), scaling(scale, scale, scale, 1)),
                rotation(0, 0, 0, 1));
        float[] matrix = mul(mul(mul(angleDegAxisY(-0f), angleDegAxisX(0f)), lsr), angleDegAxisY(180));

        float m00 = matrix[0], m01 = matrix[1], m02 = matrix[2];
        float m10 = matrix[4], m11 = matrix[5], m12 = matrix[6];
        float m20 = matrix[8], m21 = matrix[9], m22 = matrix[10];
        double sx = Math.sqrt(m00 * m00 + m10 * m10 + m20 * m20);
        double sy = Math.sqrt(m01 * m01 + m11 * m11 + m21 * m21);
        double sz = Math.sqrt(m02 * m02 + m12 * m12 + m22 * m22);
        float textScale = (float) (((sx + sy) / 2) * BEDROCK_SCALE_FACTOR);

        double ix = 1 / sx, iy = 1 / sy, iz = 1 / sz;
        double r00 = m00 * ix, r10 = m10 * ix, r20 = m20 * ix;
        double r01 = m01 * iy, r11 = m11 * iy, r21 = m21 * iy;
        double r02 = m02 * iz, r12 = m12 * iz, r22 = m22 * iz;
        float pitch = (float) Math.toDegrees(Math.atan2(r21, r22));
        float yaw = (float) Math.toDegrees(Math.atan2(-r20, Math.hypot(r00, r10)));
        float roll = (float) Math.toDegrees(Math.atan2(r10, r00));

        float anchorY = JAVA_LINE_HEIGHT * 1 - BEDROCK_ANCHOR_OFFSET;
        float[] anchor = transform(matrix, 0, anchorY, 0, 1);
        org.joml.Vector3f translation = placement.translation();
        float relX = anchor[0] + translation.x, relY = anchor[1] + translation.y, relZ = anchor[2] + translation.z;
        // The primitive is attached to the entity, which Geyser keeps at the Java position in floats.
        return new Primitive(0, (float) entity.x + relX, (float) entity.y + relY, (float) entity.z + relZ,
                pitch, yaw, roll, textScale, "");
    }

    private static float[] rotation(float x, float y, float z, float w) {
        float length = (float) Math.sqrt(x * x + y * y + z * z + w * w);
        x /= length;
        y /= length;
        z /= length;
        w /= length;
        return new float[] {
                1 - 2 * y * y - 2 * z * z, 2 * x * y - 2 * w * z, 2 * x * z + 2 * w * y, 0,
                2 * x * y + 2 * w * z, 1 - 2 * x * x - 2 * z * z, 2 * y * z - 2 * w * x, 0,
                2 * x * z - 2 * w * y, 2 * y * z + 2 * x * w, 1 - 2 * x * x - 2 * y * y, 0,
                0, 0, 0, 1};
    }

    private static float[] scaling(float x, float y, float z, float w) {
        return new float[] {x, 0, 0, 0, 0, y, 0, 0, 0, 0, z, 0, 0, 0, 0, w};
    }

    private static float[] mul(float[] a, float[] b) {
        float[] result = new float[16];
        for (int row = 0; row < 4; row++) {
            for (int column = 0; column < 4; column++) {
                result[row * 4 + column] = a[row * 4] * b[column] + a[row * 4 + 1] * b[4 + column]
                        + a[row * 4 + 2] * b[8 + column] + a[row * 4 + 3] * b[12 + column];
            }
        }
        return result;
    }

    private static float[] transform(float[] m, float x, float y, float z, float w) {
        return new float[] {
                m[0] * x + m[1] * y + m[2] * z + m[3] * w,
                m[4] * x + m[5] * y + m[6] * z + m[7] * w,
                m[8] * x + m[9] * y + m[10] * z + m[11] * w};
    }

    private static float[] angleDegAxisY(float degrees) {
        float[] sinCos = tableSinCos((float) Math.toRadians(degrees) / 2);
        return rotation(0, sinCos[0], 0, sinCos[1]);
    }

    private static float[] angleDegAxisX(float degrees) {
        float[] sinCos = tableSinCos((float) Math.toRadians(degrees) / 2);
        return rotation(sinCos[0], 0, 0, sinCos[1]);
    }

    // TrigMath.sin and cos: a 2^22 entry table, no interpolation.
    private static float[] tableSinCos(float angle) {
        int size = 1 << 22;
        int index = (int) Math.floor(angle * (size / (2 * Math.PI)));
        return new float[] {
                (float) Math.sin(((index & (size - 1)) * (2 * Math.PI)) / size),
                (float) Math.sin((((index + size / 4) & (size - 1)) * (2 * Math.PI)) / size)};
    }
}
