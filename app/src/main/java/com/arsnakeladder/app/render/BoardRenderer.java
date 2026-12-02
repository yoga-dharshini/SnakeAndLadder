package com.arsnakeladder.app.render;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.opengl.GLES30;
import android.opengl.GLUtils;
import android.opengl.Matrix;

import com.arsnakeladder.app.game.SnakeLadderManager;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Renders the futuristic 3D holographic 10x10 Snake & Ladder board, numbered tiles,
 * 3D gold ladders, colorful 3D snakes, and subtle floating particles.
 */
public class BoardRenderer {

    private static final String VERTEX_SHADER =
            "#version 300 es\n"
            + "layout(location = 0) in vec3 a_Position;\n"
            + "layout(location = 1) in vec3 a_Normal;\n"
            + "layout(location = 2) in vec2 a_TexCoord;\n"
            + "uniform mat4 u_MVP;\n"
            + "uniform mat4 u_Model;\n"
            + "out vec3 v_Normal;\n"
            + "out vec2 v_TexCoord;\n"
            + "out vec3 v_WorldPos;\n"
            + "void main() {\n"
            + "   vec4 worldPos = u_Model * vec4(a_Position, 1.0);\n"
            + "   v_WorldPos = worldPos.xyz;\n"
            + "   v_Normal = mat3(u_Model) * a_Normal;\n"
            + "   v_TexCoord = a_TexCoord;\n"
            + "   gl_Position = u_MVP * vec4(a_Position, 1.0);\n"
            + "}\n";

    private static final String FRAGMENT_SHADER =
            "#version 300 es\n"
            + "precision mediump float;\n"
            + "uniform sampler2D u_Texture;\n"
            + "uniform int u_UseTexture;\n"
            + "uniform vec4 u_Color;\n"
            + "uniform float u_Emissive;\n"
            + "in vec3 v_Normal;\n"
            + "in vec2 v_TexCoord;\n"
            + "in vec3 v_WorldPos;\n"
            + "out vec4 fragColor;\n"
            + "void main() {\n"
            + "   vec3 baseColor = (u_UseTexture == 1) ? texture(u_Texture, v_TexCoord).rgb : u_Color.rgb;\n"
            + "   float alpha = (u_UseTexture == 1) ? texture(u_Texture, v_TexCoord).a : u_Color.a;\n"
            + "   vec3 n = normalize(v_Normal);\n"
            + "   vec3 lightDir = normalize(vec3(0.35, 0.90, 0.45));\n"
            + "   float diff = max(dot(n, lightDir), 0.0);\n"
            + "   float lighting = 0.52 + 0.48 * diff + u_Emissive;\n"
            + "   fragColor = vec4(baseColor * lighting, alpha);\n"
            + "}\n";

    private static final String PARTICLE_VERTEX_SHADER =
            "#version 300 es\n"
            + "layout(location = 0) in vec3 a_Position;\n"
            + "uniform mat4 u_MVP;\n"
            + "uniform float u_PointSize;\n"
            + "void main() {\n"
            + "   gl_Position = u_MVP * vec4(a_Position, 1.0);\n"
            + "   gl_PointSize = u_PointSize;\n"
            + "}\n";

    private static final String PARTICLE_FRAGMENT_SHADER =
            "#version 300 es\n"
            + "precision mediump float;\n"
            + "uniform vec4 u_Color;\n"
            + "out vec4 fragColor;\n"
            + "void main() {\n"
            + "   vec2 c = gl_PointCoord - vec2(0.5);\n"
            + "   float r = length(c);\n"
            + "   if (r > 0.5) discard;\n"
            + "   float glow = smoothstep(0.5, 0.0, r);\n"
            + "   fragColor = vec4(u_Color.rgb, u_Color.a * glow);\n"
            + "}\n";

    private static final float[][] SNAKE_COLORS = {
            {0.10f, 0.92f, 0.62f, 1.0f}, // Neon emerald
            {1.00f, 0.25f, 0.55f, 1.0f}, // Coral magenta
            {1.00f, 0.58f, 0.15f, 1.0f}, // Electric amber-orange
            {0.72f, 0.35f, 1.00f, 1.0f}, // Neon violet
            {0.20f, 0.85f, 1.00f, 1.0f}  // Cyan-turquoise
    };

    private static final int PARTICLE_COUNT = 44;

    private int program;
    private int uMvp;
    private int uModel;
    private int uTexture;
    private int uUseTexture;
    private int uColor;
    private int uEmissive;
    private int boardTextureId = -1;

    private int particleProgram;
    private int pMvp;
    private int pPointSize;
    private int pColor;

    private MeshBuilder.MeshData topSurfaceMesh;
    private MeshBuilder.MeshData baseSlabMesh;
    private MeshBuilder.MeshData rimFrameMesh;
    private MeshBuilder.MeshData laddersMesh;
    private final List<MeshBuilder.MeshData> snakeMeshes = new ArrayList<>();

    private final float[] particleX = new float[PARTICLE_COUNT];
    private final float[] particleY = new float[PARTICLE_COUNT];
    private final float[] particleZ = new float[PARTICLE_COUNT];
    private final float[] particleSpeed = new float[PARTICLE_COUNT];
    private final FloatBuffer particleBuffer;

    private final float[] mvpMatrix = new float[16];

    public BoardRenderer() {
        particleBuffer = ByteBuffer.allocateDirect(PARTICLE_COUNT * 3 * 4)
                .order(ByteOrder.nativeOrder())
                .asFloatBuffer();
        initParticles();
    }

    private void initParticles() {
        float half = SnakeLadderManager.BOARD_SPAN * 0.55f;
        for (int i = 0; i < PARTICLE_COUNT; i++) {
            float fx = ((i * 37) % 100) / 100f * 2f - 1f;
            float fz = ((i * 73) % 100) / 100f * 2f - 1f;
            particleX[i] = fx * half;
            particleY[i] = (i % 10) * 0.022f;
            particleZ[i] = fz * half;
            particleSpeed[i] = 0.03f + (i % 5) * 0.012f;
        }
    }

    public void createOnGlThread(SnakeLadderManager manager) {
        program = ShaderUtils.createProgram(VERTEX_SHADER, FRAGMENT_SHADER);
        uMvp = GLES30.glGetUniformLocation(program, "u_MVP");
        uModel = GLES30.glGetUniformLocation(program, "u_Model");
        uTexture = GLES30.glGetUniformLocation(program, "u_Texture");
        uUseTexture = GLES30.glGetUniformLocation(program, "u_UseTexture");
        uColor = GLES30.glGetUniformLocation(program, "u_Color");
        uEmissive = GLES30.glGetUniformLocation(program, "u_Emissive");

        particleProgram = ShaderUtils.createProgram(PARTICLE_VERTEX_SHADER, PARTICLE_FRAGMENT_SHADER);
        pMvp = GLES30.glGetUniformLocation(particleProgram, "u_MVP");
        pPointSize = GLES30.glGetUniformLocation(particleProgram, "u_PointSize");
        pColor = GLES30.glGetUniformLocation(particleProgram, "u_Color");

        boardTextureId = createBoardTexture(manager);
        buildBoardGeometry(manager);
    }

    private int createBoardTexture(SnakeLadderManager manager) {
        int size = 1024;
        Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bmp);

        Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(2.8f);

        Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setFakeBoldText(true);
        textPaint.setTextSize(34f);

        Paint badgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        badgePaint.setTextAlign(Paint.Align.CENTER);
        badgePaint.setTextSize(17f);
        badgePaint.setFakeBoldText(true);

        float cell = size / 10f;
        RectF rect = new RectF();

        for (int sq = 1; sq <= 100; sq++) {
            int row = SnakeLadderManager.getRow(sq);
            int col = SnakeLadderManager.getCol(sq);

            float left = col * cell;
            float top = (9 - row) * cell;
            rect.set(left + 2f, top + 2f, left + cell - 2f, top + cell - 2f);

            boolean even = (row + col) % 2 == 0;
            if (sq == 100) {
                fillPaint.setColor(Color.rgb(55, 36, 120));
                borderPaint.setColor(Color.rgb(255, 215, 64));
            } else if (manager.hasLadder(sq)) {
                fillPaint.setColor(Color.rgb(22, 62, 88));
                borderPaint.setColor(Color.rgb(255, 209, 102));
            } else if (manager.hasSnake(sq)) {
                fillPaint.setColor(Color.rgb(72, 22, 74));
                borderPaint.setColor(Color.rgb(255, 82, 130));
            } else {
                fillPaint.setColor(even ? Color.rgb(20, 32, 78) : Color.rgb(42, 24, 92));
                borderPaint.setColor(even ? Color.rgb(0, 210, 255) : Color.rgb(157, 78, 221));
            }

            canvas.drawRoundRect(rect, 8f, 8f, fillPaint);
            canvas.drawRoundRect(rect, 8f, 8f, borderPaint);

            // Number text
            textPaint.setColor(sq == 100 ? Color.rgb(255, 224, 102) : Color.rgb(236, 248, 255));
            float textY = rect.centerY() - (textPaint.descent() + textPaint.ascent()) * 0.5f;
            canvas.drawText(String.valueOf(sq), rect.centerX(), textY, textPaint);

            if (sq == 100) {
                badgePaint.setColor(Color.rgb(255, 215, 64));
                canvas.drawText("GOAL", rect.centerX(), rect.top + 20f, badgePaint);
            } else if (sq == 1) {
                badgePaint.setColor(Color.rgb(0, 229, 255));
                canvas.drawText("START", rect.centerX(), rect.bottom - 8f, badgePaint);
            }
        }

        int[] tex = new int[1];
        GLES30.glGenTextures(1, tex, 0);
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, tex[0]);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE);
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bmp, 0);
        GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D);
        bmp.recycle();
        return tex[0];
    }

    private void buildBoardGeometry(SnakeLadderManager manager) {
        float span = SnakeLadderManager.BOARD_SPAN;
        float half = span * 0.5f;

        // Top numbered surface
        MeshBuilder top = new MeshBuilder();
        top.addQuad(
                -half, 0.001f,  half,
                 half, 0.001f,  half,
                 half, 0.001f, -half,
                -half, 0.001f, -half,
                0f, 1f, 0f);
        topSurfaceMesh = top.build();

        // 3D Base slab with visible depth
        MeshBuilder slab = new MeshBuilder();
        slab.addBox(0f, -0.015f, 0f, span + 0.025f, 0.028f, span + 0.025f);
        baseSlabMesh = slab.build();

        // Glowing holographic outer rim rails
        MeshBuilder rim = new MeshBuilder();
        float rHalf = half + 0.016f;
        float rThick = 0.006f;
        rim.addBox(0f, 0.002f,  rHalf, span + 0.038f, rThick, rThick);
        rim.addBox(0f, 0.002f, -rHalf, span + 0.038f, rThick, rThick);
        rim.addBox(-rHalf, 0.002f, 0f, rThick, rThick, span + 0.038f);
        rim.addBox( rHalf, 0.002f, 0f, rThick, rThick, span + 0.038f);
        rimFrameMesh = rim.build();

        // 3D Ladders
        MeshBuilder ladders = new MeshBuilder();
        float[] p0 = new float[2];
        float[] p1 = new float[2];
        for (Map.Entry<Integer, Integer> entry : manager.getLadders().entrySet()) {
            SnakeLadderManager.getSquareCenterXZ(entry.getKey(), 0, p0);
            SnakeLadderManager.getSquareCenterXZ(entry.getValue(), 0, p1);
            buildLadder(ladders, p0[0], p0[1], p1[0], p1[1]);
        }
        laddersMesh = ladders.build();

        // 3D Snakes
        snakeMeshes.clear();
        for (Map.Entry<Integer, Integer> entry : manager.getSnakes().entrySet()) {
            SnakeLadderManager.getSquareCenterXZ(entry.getKey(), 0, p0);
            SnakeLadderManager.getSquareCenterXZ(entry.getValue(), 0, p1);
            MeshBuilder snake = new MeshBuilder();
            buildSnake(snake, p0[0], p0[1], p1[0], p1[1]);
            snakeMeshes.add(snake.build());
        }
    }

    private void buildLadder(MeshBuilder mb, float x0, float z0, float x1, float z1) {
        float dx = x1 - x0;
        float dz = z1 - z0;
        float len = (float) Math.sqrt(dx * dx + dz * dz);
        if (len < 0.01f) return;

        // Perpendicular offset in XZ for the two side rails
        float px = (-dz / len) * 0.013f;
        float pz = (dx / len) * 0.013f;
        float yBase = 0.014f;

        mb.addCylinderSegment(x0 + px, yBase, z0 + pz, x1 + px, yBase, z1 + pz, 0.0038f, 0.0038f, 8);
        mb.addCylinderSegment(x0 - px, yBase, z0 - pz, x1 - px, yBase, z1 - pz, 0.0038f, 0.0038f, 8);

        int rungs = Math.max(3, (int) (len / 0.036f));
        for (int i = 1; i < rungs; i++) {
            float t = (float) i / rungs;
            float rx = x0 + dx * t;
            float rz = z0 + dz * t;
            mb.addCylinderSegment(rx + px, yBase, rz + pz, rx - px, yBase, rz - pz, 0.0028f, 0.0028f, 8);
        }
    }

    private void buildSnake(MeshBuilder mb, float hx, float hz, float tx, float tz) {
        float dx = tx - hx;
        float dz = tz - hz;
        float len = (float) Math.sqrt(dx * dx + dz * dz);
        if (len < 0.01f) return;

        float px = -dz / len;
        float pz = dx / len;

        int segments = 16;
        float prevX = hx;
        float prevY = 0.018f;
        float prevZ = hz;
        float prevR = 0.0105f;

        // Sculpted 3D snake head
        mb.addSphere(hx, 0.020f, hz, 0.0145f, 8, 10);

        for (int i = 1; i <= segments; i++) {
            float t = (float) i / segments;
            float wave = (float) Math.sin(t * Math.PI * 3.0) * 0.022f * (1f - 0.35f * t);
            float cx = hx + dx * t + px * wave;
            float cz = hz + dz * t + pz * wave;
            float cy = 0.015f + (float) Math.sin(t * Math.PI) * 0.008f;
            float r = 0.0105f * (1f - 0.72f * t);

            mb.addCylinderSegment(prevX, prevY, prevZ, cx, cy, cz, prevR, r, 8);
            prevX = cx;
            prevY = cy;
            prevZ = cz;
            prevR = r;
        }
    }

    public void updateParticles(float deltaSec) {
        for (int i = 0; i < PARTICLE_COUNT; i++) {
            particleY[i] += particleSpeed[i] * deltaSec;
            if (particleY[i] > 0.24f) {
                particleY[i] = 0.005f;
            }
        }
        particleBuffer.clear();
        for (int i = 0; i < PARTICLE_COUNT; i++) {
            particleBuffer.put(particleX[i]);
            particleBuffer.put(particleY[i]);
            particleBuffer.put(particleZ[i]);
        }
        particleBuffer.position(0);
    }

    public void draw(float[] viewProjMatrix, float[] modelMatrix) {
        Matrix.multiplyMM(mvpMatrix, 0, viewProjMatrix, 0, modelMatrix, 0);

        GLES30.glUseProgram(program);
        GLES30.glUniformMatrix4fv(uMvp, 1, false, mvpMatrix, 0);
        GLES30.glUniformMatrix4fv(uModel, 1, false, modelMatrix, 0);

        // 1. Base 3D slab (deep cosmic blue-purple)
        GLES30.glUniform1i(uUseTexture, 0);
        GLES30.glUniform4f(uColor, 0.07f, 0.09f, 0.24f, 1.0f);
        GLES30.glUniform1f(uEmissive, 0.05f);
        drawMesh(baseSlabMesh);

        // 2. Glowing neon cyan outer rim
        GLES30.glUniform4f(uColor, 0.0f, 0.88f, 1.0f, 1.0f);
        GLES30.glUniform1f(uEmissive, 0.45f);
        drawMesh(rimFrameMesh);

        // 3. Numbered 10x10 holographic grid top
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0);
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, boardTextureId);
        GLES30.glUniform1i(uTexture, 0);
        GLES30.glUniform1i(uUseTexture, 1);
        GLES30.glUniform1f(uEmissive, 0.18f);
        drawMesh(topSurfaceMesh);

        // 4. 3D Gold Ladders
        GLES30.glUniform1i(uUseTexture, 0);
        GLES30.glUniform4f(uColor, 1.0f, 0.82f, 0.28f, 1.0f);
        GLES30.glUniform1f(uEmissive, 0.25f);
        drawMesh(laddersMesh);

        // 5. 3D Colorful Snakes
        for (int i = 0; i < snakeMeshes.size(); i++) {
            float[] c = SNAKE_COLORS[i % SNAKE_COLORS.length];
            GLES30.glUniform4f(uColor, c[0], c[1], c[2], c[3]);
            GLES30.glUniform1f(uEmissive, 0.16f);
            drawMesh(snakeMeshes.get(i));
        }

        // 6. Subtle floating holographic particles
        drawParticles();
    }

    private void drawParticles() {
        GLES30.glEnable(GLES30.GL_BLEND);
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE);
        GLES30.glDepthMask(false);

        GLES30.glUseProgram(particleProgram);
        GLES30.glUniformMatrix4fv(pMvp, 1, false, mvpMatrix, 0);
        GLES30.glUniform1f(pPointSize, 11.0f);
        GLES30.glUniform4f(pColor, 0.35f, 0.90f, 1.0f, 0.65f);

        GLES30.glEnableVertexAttribArray(0);
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 0, particleBuffer);
        GLES30.glDrawArrays(GLES30.GL_POINTS, 0, PARTICLE_COUNT);
        GLES30.glDisableVertexAttribArray(0);

        GLES30.glDepthMask(true);
        GLES30.glDisable(GLES30.GL_BLEND);
    }

    public static void drawMesh(MeshBuilder.MeshData mesh) {
        int stride = 8 * 4;
        mesh.vertexBuffer.position(0);
        GLES30.glEnableVertexAttribArray(0);
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, stride, mesh.vertexBuffer);

        mesh.vertexBuffer.position(3);
        GLES30.glEnableVertexAttribArray(1);
        GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, stride, mesh.vertexBuffer);

        mesh.vertexBuffer.position(6);
        GLES30.glEnableVertexAttribArray(2);
        GLES30.glVertexAttribPointer(2, 2, GLES30.GL_FLOAT, false, stride, mesh.vertexBuffer);

        GLES30.glDrawElements(
                GLES30.GL_TRIANGLES,
                mesh.indexCount,
                GLES30.GL_UNSIGNED_SHORT,
                mesh.indexBuffer);

        GLES30.glDisableVertexAttribArray(0);
        GLES30.glDisableVertexAttribArray(1);
        GLES30.glDisableVertexAttribArray(2);
    }
}
