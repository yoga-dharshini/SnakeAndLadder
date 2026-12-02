package com.arsnakeladder.app.render;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.ShortBuffer;
import java.util.ArrayList;
import java.util.List;

/**
 * Lightweight 3D geometry builder producing interleaved (x, y, z, nx, ny, nz, u, v)
 * vertex buffers and index buffers for OpenGL ES 3.0.
 */
public class MeshBuilder {

    public static class MeshData {
        public final FloatBuffer vertexBuffer;
        public final ShortBuffer indexBuffer;
        public final int indexCount;

        public MeshData(FloatBuffer vertexBuffer, ShortBuffer indexBuffer, int indexCount) {
            this.vertexBuffer = vertexBuffer;
            this.indexBuffer = indexBuffer;
            this.indexCount = indexCount;
        }
    }

    private final List<Float> vertices = new ArrayList<>();
    private final List<Short> indices = new ArrayList<>();

    public int addVertex(float x, float y, float z, float nx, float ny, float nz, float u, float v) {
        int index = vertices.size() / 8;
        vertices.add(x);
        vertices.add(y);
        vertices.add(z);
        vertices.add(nx);
        vertices.add(ny);
        vertices.add(nz);
        vertices.add(u);
        vertices.add(v);
        return index;
    }

    public void addTriangle(int i0, int i1, int i2) {
        indices.add((short) i0);
        indices.add((short) i1);
        indices.add((short) i2);
    }

    public void addBox(float cx, float cy, float cz, float sx, float sy, float sz) {
        float hx = sx * 0.5f;
        float hy = sy * 0.5f;
        float hz = sz * 0.5f;

        // +Y (top)
        addQuad(
                cx - hx, cy + hy, cz + hz,
                cx + hx, cy + hy, cz + hz,
                cx + hx, cy + hy, cz - hz,
                cx - hx, cy + hy, cz - hz,
                0, 1, 0);
        // -Y (bottom)
        addQuad(
                cx - hx, cy - hy, cz - hz,
                cx + hx, cy - hy, cz - hz,
                cx + hx, cy - hy, cz + hz,
                cx - hx, cy - hy, cz + hz,
                0, -1, 0);
        // +Z (front)
        addQuad(
                cx - hx, cy - hy, cz + hz,
                cx + hx, cy - hy, cz + hz,
                cx + hx, cy + hy, cz + hz,
                cx - hx, cy + hy, cz + hz,
                0, 0, 1);
        // -Z (back)
        addQuad(
                cx + hx, cy - hy, cz - hz,
                cx - hx, cy - hy, cz - hz,
                cx - hx, cy + hy, cz - hz,
                cx + hx, cy + hy, cz - hz,
                0, 0, -1);
        // +X (right)
        addQuad(
                cx + hx, cy - hy, cz + hz,
                cx + hx, cy - hy, cz - hz,
                cx + hx, cy + hy, cz - hz,
                cx + hx, cy + hy, cz + hz,
                1, 0, 0);
        // -X (left)
        addQuad(
                cx - hx, cy - hy, cz - hz,
                cx - hx, cy - hy, cz + hz,
                cx - hx, cy + hy, cz + hz,
                cx - hx, cy + hy, cz - hz,
                -1, 0, 0);
    }

    public void addQuad(
            float x0, float y0, float z0,
            float x1, float y1, float z1,
            float x2, float y2, float z2,
            float x3, float y3, float z3,
            float nx, float ny, float nz) {
        int v0 = addVertex(x0, y0, z0, nx, ny, nz, 0f, 1f);
        int v1 = addVertex(x1, y1, z1, nx, ny, nz, 1f, 1f);
        int v2 = addVertex(x2, y2, z2, nx, ny, nz, 1f, 0f);
        int v3 = addVertex(x3, y3, z3, nx, ny, nz, 0f, 0f);
        addTriangle(v0, v1, v2);
        addTriangle(v0, v2, v3);
    }

    /**
     * Adds a 3D cylinder segment between two arbitrary 3D points (p0 -> p1).
     */
    public void addCylinderSegment(
            float x0, float y0, float z0,
            float x1, float y1, float z1,
            float r0, float r1, int sides) {
        float dx = x1 - x0;
        float dy = y1 - y0;
        float dz = z1 - z0;
        float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 1e-5f) {
            return;
        }
        float ux = dx / len;
        float uy = dy / len;
        float uz = dz / len;

        // Orthonormal basis (tx, ty, tz) and (bx, by, bz) perpendicular to u
        float refX = Math.abs(uy) < 0.9f ? 0f : 1f;
        float refY = Math.abs(uy) < 0.9f ? 1f : 0f;
        float refZ = 0f;

        float tx = uy * refZ - uz * refY;
        float ty = uz * refX - ux * refZ;
        float tz = ux * refY - uy * refX;
        float tLen = (float) Math.sqrt(tx * tx + ty * ty + tz * tz);
        tx /= tLen;
        ty /= tLen;
        tz /= tLen;

        float bx = uy * tz - uz * ty;
        float by = uz * tx - ux * tz;
        float bz = ux * ty - uy * tx;

        int baseIndex = vertices.size() / 8;
        for (int i = 0; i <= sides; i++) {
            double angle = 2.0 * Math.PI * i / sides;
            float cos = (float) Math.cos(angle);
            float sin = (float) Math.sin(angle);

            float nx = tx * cos + bx * sin;
            float ny = ty * cos + by * sin;
            float nz = tz * cos + bz * sin;

            float u = (float) i / sides;
            addVertex(x0 + nx * r0, y0 + ny * r0, z0 + nz * r0, nx, ny, nz, u, 0f);
            addVertex(x1 + nx * r1, y1 + ny * r1, z1 + nz * r1, nx, ny, nz, u, 1f);
        }

        for (int i = 0; i < sides; i++) {
            int i0 = baseIndex + i * 2;
            int i1 = i0 + 1;
            int i2 = i0 + 2;
            int i3 = i0 + 3;
            addTriangle(i0, i2, i1);
            addTriangle(i1, i2, i3);
        }
    }

    public void addSphere(float cx, float cy, float cz, float radius, int rings, int sectors) {
        int baseIndex = vertices.size() / 8;
        for (int r = 0; r <= rings; r++) {
            double v = (double) r / rings;
            double phi = v * Math.PI;
            float y = (float) Math.cos(phi);
            float sinPhi = (float) Math.sin(phi);

            for (int s = 0; s <= sectors; s++) {
                double u = (double) s / sectors;
                double theta = u * 2.0 * Math.PI;
                float x = (float) (Math.cos(theta) * sinPhi);
                float z = (float) (Math.sin(theta) * sinPhi);

                addVertex(
                        cx + x * radius,
                        cy + y * radius,
                        cz + z * radius,
                        x, y, z,
                        (float) u, (float) v);
            }
        }

        int stride = sectors + 1;
        for (int r = 0; r < rings; r++) {
            for (int s = 0; s < sectors; s++) {
                int i0 = baseIndex + r * stride + s;
                int i1 = i0 + 1;
                int i2 = i0 + stride;
                int i3 = i2 + 1;
                addTriangle(i0, i2, i1);
                addTriangle(i1, i2, i3);
            }
        }
    }

    public MeshData build() {
        FloatBuffer vBuf = ByteBuffer.allocateDirect(vertices.size() * 4)
                .order(ByteOrder.nativeOrder())
                .asFloatBuffer();
        for (int i = 0; i < vertices.size(); i++) {
            vBuf.put(vertices.get(i));
        }
        vBuf.position(0);

        ShortBuffer iBuf = ByteBuffer.allocateDirect(indices.size() * 2)
                .order(ByteOrder.nativeOrder())
                .asShortBuffer();
        for (int i = 0; i < indices.size(); i++) {
            iBuf.put(indices.get(i));
        }
        iBuf.position(0);

        return new MeshData(vBuf, iBuf, indices.size());
    }
}
