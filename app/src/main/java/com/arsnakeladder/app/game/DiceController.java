package com.arsnakeladder.app.game;

import java.util.Random;

/**
 * Controls virtual dice rolls, animation timing, and ensures the visual top face
 * matches the rolled value (1..6).
 */
public class DiceController {

    public static final float ROLL_DURATION_SEC = 1.15f;

    private final Random random;
    private int currentValue = 1;
    private boolean rolling = false;
    private float elapsedSec = 0f;

    // Target Euler angles (in degrees) that place each face value on +Y (top)
    // Face mapping on our 3D cube:
    // +Y = 1, -Y = 6, +Z = 2, -Z = 5, +X = 3, -X = 4
    private static final float[][] FACE_TARGET_ANGLES = {
            {0f, 0f, 0f},       // 1 -> +Y already on top
            {-90f, 0f, 0f},     // 2 -> +Z rotated to +Y
            {0f, 0f, 90f},      // 3 -> +X rotated to +Y
            {0f, 0f, -90f},     // 4 -> -X rotated to +Y
            {90f, 0f, 0f},      // 5 -> -Z rotated to +Y
            {180f, 0f, 0f}      // 6 -> -Y rotated to +Y
    };

    private float startRotX = 0f;
    private float startRotY = 0f;
    private float startRotZ = 0f;
    private float targetRotX = 0f;
    private float targetRotY = 0f;
    private float targetRotZ = 0f;

    private float renderRotX = 0f;
    private float renderRotY = 0f;
    private float renderRotZ = 0f;
    private float renderBounceY = 0f;

    public DiceController() {
        this(new Random());
    }

    public DiceController(Random random) {
        this.random = random;
    }

    public int startRoll() {
        return startRollWithValue(1 + random.nextInt(6));
    }

    public int startRollWithValue(int value) {
        if (value < 1 || value > 6) {
            throw new IllegalArgumentException("Dice value must be 1..6");
        }
        currentValue = value;
        rolling = true;
        elapsedSec = 0f;

        startRotX = renderRotX % 360f;
        startRotY = renderRotY % 360f;
        startRotZ = renderRotZ % 360f;

        float[] base = FACE_TARGET_ANGLES[value - 1];
        // Add full 360-degree spins for realistic tumbling while guaranteeing exact final face
        int spinsX = 2 + random.nextInt(2);
        int spinsZ = 2 + random.nextInt(2);
        targetRotX = base[0] + spinsX * 360f;
        targetRotY = base[1] + 360f;
        targetRotZ = base[2] + spinsZ * 360f;
        return currentValue;
    }

    /**
     * Advances dice animation. Returns true on the exact frame the roll finishes.
     */
    public boolean update(float deltaSec) {
        if (!rolling) {
            return false;
        }
        elapsedSec += deltaSec;
        float t = Math.min(1f, elapsedSec / ROLL_DURATION_SEC);
        // Ease-out cubic
        float inv = 1f - t;
        float ease = 1f - inv * inv * inv;

        renderRotX = startRotX + (targetRotX - startRotX) * ease;
        renderRotY = startRotY + (targetRotY - startRotY) * ease;
        renderRotZ = startRotZ + (targetRotZ - startRotZ) * ease;
        // Parabolic bounce + small settle hop
        renderBounceY = (float) Math.abs(Math.sin(t * Math.PI * 2.5)) * (1f - t) * 0.14f;

        if (t >= 1f) {
            rolling = false;
            float[] exact = FACE_TARGET_ANGLES[currentValue - 1];
            renderRotX = exact[0];
            renderRotY = exact[1];
            renderRotZ = exact[2];
            renderBounceY = 0f;
            return true;
        }
        return false;
    }

    public void reset() {
        rolling = false;
        elapsedSec = 0f;
        currentValue = 1;
        renderRotX = 0f;
        renderRotY = 0f;
        renderRotZ = 0f;
        renderBounceY = 0f;
    }

    public boolean isRolling() {
        return rolling;
    }

    public int getCurrentValue() {
        return currentValue;
    }

    public float getRenderRotX() {
        return renderRotX;
    }

    public float getRenderRotY() {
        return renderRotY;
    }

    public float getRenderRotZ() {
        return renderRotZ;
    }

    public float getRenderBounceY() {
        return renderBounceY;
    }
}
