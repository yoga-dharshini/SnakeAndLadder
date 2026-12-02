package com.arsnakeladder.app.ar;

import android.opengl.GLES11Ext;
import android.opengl.GLES30;

import com.arsnakeladder.app.render.ShaderUtils;
import com.google.ar.core.Coordinates2d;
import com.google.ar.core.Frame;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;

/**
 * Renders the live ARCore rear camera feed onto a full-screen quad using OpenGL ES 3.0.
 */
public class BackgroundRenderer {

    private static final String VERTEX_SHADER =
            "#version 300 es\n"
            + "layout(location = 0) in vec4 a_Position;\n"
            + "layout(location = 1) in vec2 a_TexCoord;\n"
            + "out vec2 v_TexCoord;\n"
            + "void main() {\n"
            + "   gl_Position = a_Position;\n"
            + "   v_TexCoord = a_TexCoord;\n"
            + "}\n";

    private static final String FRAGMENT_SHADER =
            "#version 300 es\n"
            + "#extension GL_OES_EGL_image_external_essl3 : require\n"
            + "precision mediump float;\n"
            + "uniform samplerExternalOES s_Texture;\n"
            + "in vec2 v_TexCoord;\n"
            + "out vec4 fragColor;\n"
            + "void main() {\n"
            + "   fragColor = texture(s_Texture, v_TexCoord);\n"
            + "}\n";

    private static final float[] QUAD_COORDS = {
            -1.0f, -1.0f,
             1.0f, -1.0f,
            -1.0f,  1.0f,
             1.0f,  1.0f
    };

    private final FloatBuffer quadCoords;
    private final FloatBuffer quadTexCoords;
    private int program;
    private int cameraTextureId = -1;
    private int textureUniform;

    public BackgroundRenderer() {
        quadCoords = ByteBuffer.allocateDirect(QUAD_COORDS.length * 4)
                .order(ByteOrder.nativeOrder())
                .asFloatBuffer();
        quadCoords.put(QUAD_COORDS);
        quadCoords.position(0);

        quadTexCoords = ByteBuffer.allocateDirect(8 * 4)
                .order(ByteOrder.nativeOrder())
                .asFloatBuffer();
    }

    public void createOnGlThread() {
        int[] textures = new int[1];
        GLES30.glGenTextures(1, textures, 0);
        cameraTextureId = textures[0];
        GLES30.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, cameraTextureId);
        GLES30.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE);
        GLES30.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE);
        GLES30.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR);
        GLES30.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR);

        program = ShaderUtils.createProgram(VERTEX_SHADER, FRAGMENT_SHADER);
        textureUniform = GLES30.glGetUniformLocation(program, "s_Texture");
    }

    public int getTextureId() {
        return cameraTextureId;
    }

    public void draw(Frame frame) {
        if (frame == null) {
            return;
        }
        if (frame.hasDisplayGeometryChanged() || quadTexCoords.capacity() > 0) {
            frame.transformCoordinates2d(
                    Coordinates2d.OPENGL_NORMALIZED_DEVICE_COORDINATES,
                    quadCoords,
                    Coordinates2d.TEXTURE_NORMALIZED,
                    quadTexCoords);
        }

        if (frame.getTimestamp() == 0) {
            return;
        }

        GLES30.glDisable(GLES30.GL_DEPTH_TEST);
        GLES30.glDepthMask(false);

        GLES30.glUseProgram(program);
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0);
        GLES30.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, cameraTextureId);
        GLES30.glUniform1i(textureUniform, 0);

        GLES30.glEnableVertexAttribArray(0);
        GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 0, quadCoords);

        GLES30.glEnableVertexAttribArray(1);
        GLES30.glVertexAttribPointer(1, 2, GLES30.GL_FLOAT, false, 0, quadTexCoords);

        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4);

        GLES30.glDisableVertexAttribArray(0);
        GLES30.glDisableVertexAttribArray(1);

        GLES30.glDepthMask(true);
        GLES30.glEnable(GLES30.GL_DEPTH_TEST);
    }
}
