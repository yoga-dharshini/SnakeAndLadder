package com.arsnakeladder.app.render;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.opengl.GLES30;
import android.opengl.GLUtils;
import android.opengl.Matrix;

import com.arsnakeladder.app.game.DiceController;
import com.arsnakeladder.app.game.SnakeLadderManager;

/**
 * Renders the 3D virtual dice with 1-6 pip faces matching the logical top-facing value.
 */
public class DiceRenderer {

    private static final String VERTEX_SHADER =
            "#version 300 es\n"
            + "layout(location = 0) in vec3 a_Position;\n"
            + "layout(location = 1) in vec3 a_Normal;\n"
            + "layout(location = 2) in vec2 a_TexCoord;\n"
            + "uniform mat4 u_MVP;\n"
            + "uniform mat4 u_Model;\n"
            + "out vec3 v_Normal;\n"
            + "out vec2 v_TexCoord;\n"
            + "void main() {\n"
            + "   v_Normal = mat3(u_Model) * a_Normal;\n"
            + "   v_TexCoord = a_TexCoord;\n"
            + "   gl_Position = u_MVP * vec4(a_Position, 1.0);\n"
            + "}\n";

    private static final String FRAGMENT_SHADER =
            "#version 300 es\n"
            + "precision mediump float;\n"
            + "uniform sampler2D u_Texture;\n"
            + "in vec3 v_Normal;\n"
            + "in vec2 v_TexCoord;\n"
            + "out vec4 fragColor;\n"
            + "void main() {\n"
            + "   vec4 tex = texture(u_Texture, v_TexCoord);\n"
            + "   vec3 n = normalize(v_Normal);\n"
            + "   vec3 lightDir = normalize(vec3(0.3, 0.9, 0.4));\n"
            + "   float diff = max(dot(n, lightDir), 0.0);\n"
            + "   float light = 0.65 + 0.35 * diff;\n"
            + "   fragColor = vec4(tex.rgb * light, tex.a);\n"
            + "}\n";

    private static final float DICE_SIZE = 0.088f;
    private static final float DICE_OFFSET_X = 0.22f;
    private static final float DICE_OFFSET_Z = SnakeLadderManager.BOARD_SPAN * 0.5f + 0.09f;

    private int program;
    private int uMvp;
    private int uModel;
    private int uTexture;
    private int diceTextureId = -1;

    private MeshBuilder.MeshData diceMesh;
    private final float[] diceModelMatrix = new float[16];
    private final float[] mvpMatrix = new float[16];

    public void createOnGlThread() {
        program = ShaderUtils.createProgram(VERTEX_SHADER, FRAGMENT_SHADER);
        uMvp = GLES30.glGetUniformLocation(program, "u_MVP");
        uModel = GLES30.glGetUniformLocation(program, "u_Model");
        uTexture = GLES30.glGetUniformLocation(program, "u_Texture");

        diceTextureId = createDiceAtlasTexture();
        diceMesh = buildDiceMesh();
    }

    private int createDiceAtlasTexture() {
        int cell = 128;
        Bitmap bmp = Bitmap.createBitmap(cell * 3, cell * 2, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bmp);

        Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        bgPaint.setColor(Color.rgb(20, 24, 62));

        Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(5f);
        borderPaint.setColor(Color.rgb(0, 229, 255));

        Paint pipPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        pipPaint.setColor(Color.rgb(240, 252, 255));

        Paint pipGlow = new Paint(Paint.ANTI_ALIAS_FLAG);
        pipGlow.setColor(Color.argb(110, 0, 229, 255));

        RectF rect = new RectF();
        for (int face = 1; face <= 6; face++) {
            int col = (face - 1) % 3;
            int row = (face - 1) / 3;
            float ox = col * cell;
            float oy = row * cell;
            rect.set(ox + 4, oy + 4, ox + cell - 4, oy + cell - 4);
            canvas.drawRoundRect(rect, 16f, 16f, bgPaint);
            canvas.drawRoundRect(rect, 16f, 16f, borderPaint);
            drawPips(canvas, face, ox, oy, cell, pipPaint, pipGlow);
        }

        int[] tex = new int[1];
        GLES30.glGenTextures(1, tex, 0);
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, tex[0]);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR);
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bmp, 0);
        bmp.recycle();
        return tex[0];
    }

    private void drawPips(
            Canvas canvas, int face, float ox, float oy, int cell, Paint pip, Paint glow) {
        float c = cell * 0.5f;
        float lo = cell * 0.26f;
        float hi = cell * 0.74f;
        float r = cell * 0.085f;

        if (face == 1 || face == 3 || face == 5) {
            drawPip(canvas, ox + c, oy + c, r, pip, glow);
        }
        if (face >= 2) {
            drawPip(canvas, ox + lo, oy + lo, r, pip, glow);
            drawPip(canvas, ox + hi, oy + hi, r, pip, glow);
        }
        if (face >= 4) {
            drawPip(canvas, ox + hi, oy + lo, r, pip, glow);
            drawPip(canvas, ox + lo, oy + hi, r, pip, glow);
        }
        if (face == 6) {
            drawPip(canvas, ox + lo, oy + c, r, pip, glow);
            drawPip(canvas, ox + hi, oy + c, r, pip, glow);
        }
    }

    private void drawPip(Canvas canvas, float x, float y, float r, Paint pip, Paint glow) {
        canvas.drawCircle(x, y, r * 1.45f, glow);
        canvas.drawCircle(x, y, r, pip);
    }

    private MeshBuilder.MeshData buildDiceMesh() {
        MeshBuilder mb = new MeshBuilder();
        float h = DICE_SIZE * 0.5f;

        // +Y = 1, -Y = 6, +Z = 2, -Z = 5, +X = 3, -X = 4
        addAtlasFace(mb, 1, -h,  h,  h,   h,  h,  h,   h,  h, -h,  -h,  h, -h,  0,  1,  0);
        addAtlasFace(mb, 6, -h, -h, -h,   h, -h, -h,   h, -h,  h,  -h, -h,  h,  0, -1,  0);
        addAtlasFace(mb, 2, -h, -h,  h,   h, -h,  h,   h,  h,  h,  -h,  h,  h,  0,  0,  1);
        addAtlasFace(mb, 5,  h, -h, -h,  -h, -h, -h,  -h,  h, -h,   h,  h, -h,  0,  0, -1);
        addAtlasFace(mb, 3,  h, -h,  h,   h, -h, -h,   h,  h, -h,   h,  h,  h,  1,  0,  0);
        addAtlasFace(mb, 4, -h, -h, -h,  -h, -h,  h,  -h,  h,  h,  -h,  h, -h, -1,  0,  0);

        return mb.build();
    }

    private void addAtlasFace(
            MeshBuilder mb, int faceValue,
            float x0, float y0, float z0,
            float x1, float y1, float z1,
            float x2, float y2, float z2,
            float x3, float y3, float z3,
            float nx, float ny, float nz) {
        int col = (faceValue - 1) % 3;
        int row = (faceValue - 1) / 3;
        float u0 = col / 3f;
        float u1 = (col + 1) / 3f;
        float v0 = row / 2f;
        float v1 = (row + 1) / 2f;

        int i0 = mb.addVertex(x0, y0, z0, nx, ny, nz, u0, v1);
        int i1 = mb.addVertex(x1, y1, z1, nx, ny, nz, u1, v1);
        int i2 = mb.addVertex(x2, y2, z2, nx, ny, nz, u1, v0);
        int i3 = mb.addVertex(x3, y3, z3, nx, ny, nz, u0, v0);
        mb.addTriangle(i0, i1, i2);
        mb.addTriangle(i0, i2, i3);
    }

    public void draw(float[] viewProjMatrix, float[] boardModelMatrix, DiceController controller) {
        System.arraycopy(boardModelMatrix, 0, diceModelMatrix, 0, 16);
        Matrix.translateM(
                diceModelMatrix, 0,
                DICE_OFFSET_X,
                DICE_SIZE * 0.5f + 0.01f + controller.getRenderBounceY(),
                DICE_OFFSET_Z);
        Matrix.rotateM(diceModelMatrix, 0, controller.getRenderRotY(), 0f, 1f, 0f);
        Matrix.rotateM(diceModelMatrix, 0, controller.getRenderRotX(), 1f, 0f, 0f);
        Matrix.rotateM(diceModelMatrix, 0, controller.getRenderRotZ(), 0f, 0f, 1f);

        Matrix.multiplyMM(mvpMatrix, 0, viewProjMatrix, 0, diceModelMatrix, 0);

        GLES30.glUseProgram(program);
        GLES30.glUniformMatrix4fv(uMvp, 1, false, mvpMatrix, 0);
        GLES30.glUniformMatrix4fv(uModel, 1, false, diceModelMatrix, 0);
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0);
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, diceTextureId);
        GLES30.glUniform1i(uTexture, 0);

        BoardRenderer.drawMesh(diceMesh);
    }
}
