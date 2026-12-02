package com.arsnakeladder.app.render;

import android.opengl.GLES30;
import android.opengl.Matrix;

import com.arsnakeladder.app.game.PlayerController;

/**
 * Renders the two distinct 3D player tokens (Player 1: Blue, Player 2: Red)
 * with glowing base rings and active-turn bobbing.
 */
public class PlayerRenderer {

    private static final String VERTEX_SHADER =
            "#version 300 es\n"
            + "layout(location = 0) in vec3 a_Position;\n"
            + "layout(location = 1) in vec3 a_Normal;\n"
            + "layout(location = 2) in vec2 a_TexCoord;\n"
            + "uniform mat4 u_MVP;\n"
            + "uniform mat4 u_Model;\n"
            + "out vec3 v_Normal;\n"
            + "void main() {\n"
            + "   v_Normal = mat3(u_Model) * a_Normal;\n"
            + "   gl_Position = u_MVP * vec4(a_Position, 1.0);\n"
            + "}\n";

    private static final String FRAGMENT_SHADER =
            "#version 300 es\n"
            + "precision mediump float;\n"
            + "uniform vec4 u_Color;\n"
            + "uniform float u_Emissive;\n"
            + "in vec3 v_Normal;\n"
            + "out vec4 fragColor;\n"
            + "void main() {\n"
            + "   vec3 n = normalize(v_Normal);\n"
            + "   vec3 lightDir = normalize(vec3(0.4, 0.9, 0.35));\n"
            + "   float diff = max(dot(n, lightDir), 0.0);\n"
            + "   float light = 0.55 + 0.45 * diff + u_Emissive;\n"
            + "   fragColor = vec4(u_Color.rgb * light, u_Color.a);\n"
            + "}\n";

    private int program;
    private int uMvp;
    private int uModel;
    private int uColor;
    private int uEmissive;

    private MeshBuilder.MeshData tokenBodyMesh;
    private MeshBuilder.MeshData tokenRingMesh;

    private final float[] tokenModelMatrix = new float[16];
    private final float[] mvpMatrix = new float[16];

    public void createOnGlThread() {
        program = ShaderUtils.createProgram(VERTEX_SHADER, FRAGMENT_SHADER);
        uMvp = GLES30.glGetUniformLocation(program, "u_MVP");
        uModel = GLES30.glGetUniformLocation(program, "u_Model");
        uColor = GLES30.glGetUniformLocation(program, "u_Color");
        uEmissive = GLES30.glGetUniformLocation(program, "u_Emissive");

        // Sleek 3D pawn body + spherical crown
        MeshBuilder body = new MeshBuilder();
        body.addCylinderSegment(0f, 0.002f, 0f, 0f, 0.012f, 0f, 0.018f, 0.015f, 16);
        body.addCylinderSegment(0f, 0.012f, 0f, 0f, 0.044f, 0f, 0.013f, 0.006f, 16);
        body.addSphere(0f, 0.052f, 0f, 0.012f, 10, 14);
        tokenBodyMesh = body.build();

        // Base accent ring
        MeshBuilder ring = new MeshBuilder();
        ring.addCylinderSegment(0f, 0.001f, 0f, 0f, 0.005f, 0f, 0.021f, 0.021f, 18);
        tokenRingMesh = ring.build();
    }

    public void draw(
            float[] viewProjMatrix,
            float[] boardModelMatrix,
            PlayerController controller,
            int activePlayer,
            float pulseTimeSec) {
        GLES30.glUseProgram(program);

        for (int p = 0; p < 2; p++) {
            float x = controller.getRenderX(p);
            float y = controller.getRenderY(p);
            float z = controller.getRenderZ(p);

            boolean isActive = (p == activePlayer);
            float pulse = isActive ? (0.18f + 0.14f * (float) Math.sin(pulseTimeSec * 5.0)) : 0.06f;

            System.arraycopy(boardModelMatrix, 0, tokenModelMatrix, 0, 16);
            Matrix.translateM(tokenModelMatrix, 0, x, y, z);
            Matrix.multiplyMM(mvpMatrix, 0, viewProjMatrix, 0, tokenModelMatrix, 0);

            GLES30.glUniformMatrix4fv(uMvp, 1, false, mvpMatrix, 0);
            GLES30.glUniformMatrix4fv(uModel, 1, false, tokenModelMatrix, 0);

            // Body color (Player 1 = Blue, Player 2 = Red)
            if (p == 0) {
                GLES30.glUniform4f(uColor, 0.12f, 0.58f, 1.0f, 1.0f);
            } else {
                GLES30.glUniform4f(uColor, 1.0f, 0.22f, 0.36f, 1.0f);
            }
            GLES30.glUniform1f(uEmissive, pulse);
            BoardRenderer.drawMesh(tokenBodyMesh);

            // Glowing base ring
            if (p == 0) {
                GLES30.glUniform4f(uColor, 0.0f, 0.90f, 1.0f, 1.0f);
            } else {
                GLES30.glUniform4f(uColor, 1.0f, 0.55f, 0.65f, 1.0f);
            }
            GLES30.glUniform1f(uEmissive, isActive ? 0.50f : 0.18f);
            BoardRenderer.drawMesh(tokenRingMesh);
        }
    }
}
