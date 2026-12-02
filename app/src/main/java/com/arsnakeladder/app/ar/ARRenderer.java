package com.arsnakeladder.app.ar;

import android.opengl.GLES30;
import android.opengl.GLSurfaceView;
import android.opengl.Matrix;
import android.util.Log;

import com.arsnakeladder.app.game.GameManager;
import com.arsnakeladder.app.render.BoardRenderer;
import com.arsnakeladder.app.render.DiceRenderer;
import com.arsnakeladder.app.render.PlayerRenderer;
import com.google.ar.core.Anchor;
import com.google.ar.core.Camera;
import com.google.ar.core.Frame;
import com.google.ar.core.TrackingState;

import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

/**
 * OpenGL ES 3.0 GLSurfaceView.Renderer that renders the ARCore camera background
 * and the world-space 3D Snake & Ladder board, dice, and player tokens.
 */
public class ARRenderer implements GLSurfaceView.Renderer {

    private static final String TAG = "ARRenderer";

    private final ARManager arManager;
    private final GameManager gameManager;
    private final BackgroundRenderer backgroundRenderer = new BackgroundRenderer();
    private final BoardRenderer boardRenderer = new BoardRenderer();
    private final DiceRenderer diceRenderer = new DiceRenderer();
    private final PlayerRenderer playerRenderer = new PlayerRenderer();

    // Pre-allocated matrices to avoid GC pressure in the render loop
    private final float[] viewMatrix = new float[16];
    private final float[] projMatrix = new float[16];
    private final float[] viewProjMatrix = new float[16];
    private final float[] boardModelMatrix = new float[16];

    private long lastFrameNano = 0L;
    private float totalTimeSec = 0f;

    public ARRenderer(ARManager arManager, GameManager gameManager) {
        this.arManager = arManager;
        this.gameManager = gameManager;
    }

    @Override
    public void onSurfaceCreated(GL10 gl, EGLConfig config) {
        GLES30.glClearColor(0.05f, 0.05f, 0.10f, 1.0f);
        GLES30.glEnable(GLES30.GL_DEPTH_TEST);
        GLES30.glEnable(GLES30.GL_CULL_FACE);

        backgroundRenderer.createOnGlThread();
        boardRenderer.createOnGlThread(gameManager.getSnakeLadderManager());
        diceRenderer.createOnGlThread();
        playerRenderer.createOnGlThread();
        lastFrameNano = System.nanoTime();
    }

    @Override
    public void onSurfaceChanged(GL10 gl, int width, int height) {
        GLES30.glViewport(0, 0, width, height);
        arManager.onSurfaceChanged(width, height);
    }

    @Override
    public void onDrawFrame(GL10 gl) {
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT | GLES30.GL_DEPTH_BUFFER_BIT);

        long now = System.nanoTime();
        float deltaSec = (lastFrameNano == 0L) ? 0.016f : (now - lastFrameNano) / 1_000_000_000f;
        lastFrameNano = now;
        if (deltaSec > 0.05f) {
            deltaSec = 0.05f;
        }
        totalTimeSec += deltaSec;

        try {
            Frame frame = arManager.updateFrame(backgroundRenderer.getTextureId());
            if (frame == null) {
                return;
            }

            // 1. Draw live rear camera feed
            backgroundRenderer.draw(frame);

            Camera camera = frame.getCamera();
            if (camera.getTrackingState() != TrackingState.TRACKING) {
                return;
            }

            // 2. Advance game & particle animations
            gameManager.update(deltaSec);
            boardRenderer.updateParticles(deltaSec);

            // 3. Render 3D world-space objects anchored in the real environment
            Anchor anchor = arManager.getBoardAnchor();
            if (anchor != null && anchor.getTrackingState() == TrackingState.TRACKING) {
                camera.getViewMatrix(viewMatrix, 0);
                camera.getProjectionMatrix(projMatrix, 0, 0.05f, 30.0f);
                Matrix.multiplyMM(viewProjMatrix, 0, projMatrix, 0, viewMatrix, 0);

                anchor.getPose().toMatrix(boardModelMatrix, 0);

                boardRenderer.draw(viewProjMatrix, boardModelMatrix);
                diceRenderer.draw(viewProjMatrix, boardModelMatrix, gameManager.getDiceController());
                playerRenderer.draw(
                        viewProjMatrix,
                        boardModelMatrix,
                        gameManager.getPlayerController(),
                        gameManager.getCurrentPlayer(),
                        totalTimeSec);
            }
        } catch (Throwable t) {
            Log.e(TAG, "Exception on GL render thread", t);
        }
    }
}
