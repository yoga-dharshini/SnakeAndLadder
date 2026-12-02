package com.arsnakeladder.app.game;

/**
 * Manages player square positions and smooth step-by-step / snake-ladder 3D interpolation.
 */
public class PlayerController {

    private static final float STEP_DURATION_SEC = 0.24f;
    private static final float SPECIAL_DURATION_SEC = 0.85f;
    private static final float HOP_HEIGHT = 0.045f;

    private final int[] positions = {0, 0};
    private final float[] renderX = new float[2];
    private final float[] renderY = new float[2];
    private final float[] renderZ = new float[2];

    private final float[] tempXZStart = new float[2];
    private final float[] tempXZEnd = new float[2];

    private int activePlayer = 0;
    private int targetSquare = 0;
    private int stepFromSquare = 0;
    private int stepToSquare = 0;
    private boolean movingSteps = false;
    private boolean movingSpecial = false;
    private boolean specialIsLadder = false;
    private float moveElapsed = 0f;

    public PlayerController() {
        reset();
    }

    public void reset() {
        positions[0] = 0;
        positions[1] = 0;
        movingSteps = false;
        movingSpecial = false;
        moveElapsed = 0f;
        syncStaticPositions();
    }

    private void syncStaticPositions() {
        for (int p = 0; p < 2; p++) {
            SnakeLadderManager.getSquareCenterXZ(positions[p], p, tempXZStart);
            renderX[p] = tempXZStart[0];
            renderY[p] = 0f;
            renderZ[p] = tempXZStart[1];
        }
        applyCoLocationOffset();
    }

    private void applyCoLocationOffset() {
        if (positions[0] > 0 && positions[0] == positions[1] && !movingSteps && !movingSpecial) {
            float offset = SnakeLadderManager.TILE_SIZE * 0.16f;
            renderX[0] -= offset;
            renderX[1] += offset;
        }
    }

    /**
     * Begins square-by-square movement for {@code playerIndex} up to {@code newSquare}.
     */
    public void startStepMove(int playerIndex, int newSquare) {
        activePlayer = playerIndex;
        targetSquare = newSquare;
        if (positions[playerIndex] >= newSquare) {
            movingSteps = false;
            return;
        }
        stepFromSquare = positions[playerIndex];
        stepToSquare = stepFromSquare + 1;
        movingSteps = true;
        movingSpecial = false;
        moveElapsed = 0f;
    }

    /**
     * Begins smooth snake or ladder transition from {@code fromSquare} to {@code toSquare}.
     */
    public void startSpecialMove(int playerIndex, int fromSquare, int toSquare, boolean isLadder) {
        activePlayer = playerIndex;
        stepFromSquare = fromSquare;
        stepToSquare = toSquare;
        targetSquare = toSquare;
        movingSteps = false;
        movingSpecial = true;
        specialIsLadder = isLadder;
        moveElapsed = 0f;
    }

    public enum UpdateResult {
        NONE,
        STEP_COMPLETED,
        ALL_STEPS_COMPLETED,
        SPECIAL_COMPLETED
    }

    public UpdateResult update(float deltaSec) {
        if (!movingSteps && !movingSpecial) {
            return UpdateResult.NONE;
        }

        float duration = movingSteps ? STEP_DURATION_SEC : SPECIAL_DURATION_SEC;
        moveElapsed += deltaSec;
        float t = Math.min(1f, moveElapsed / duration);

        SnakeLadderManager.getSquareCenterXZ(stepFromSquare, activePlayer, tempXZStart);
        SnakeLadderManager.getSquareCenterXZ(stepToSquare, activePlayer, tempXZEnd);

        float smoothT = t * t * (3f - 2f * t);
        float x = tempXZStart[0] + (tempXZEnd[0] - tempXZStart[0]) * smoothT;
        float z = tempXZStart[1] + (tempXZEnd[1] - tempXZStart[1]) * smoothT;
        float y;

        if (movingSteps) {
            y = (float) Math.sin(t * Math.PI) * HOP_HEIGHT;
        } else if (specialIsLadder) {
            // Elevated arc along the ladder
            y = (float) Math.sin(t * Math.PI) * 0.085f;
        } else {
            // Sinuous S-curve slide along the snake
            float wave = (float) Math.sin(t * Math.PI * 3.0) * 0.03f * (1f - t);
            x += wave;
            y = (float) Math.sin(t * Math.PI) * 0.04f;
        }

        renderX[activePlayer] = x;
        renderY[activePlayer] = y;
        renderZ[activePlayer] = z;

        if (t >= 1f) {
            positions[activePlayer] = stepToSquare;
            moveElapsed = 0f;

            if (movingSteps) {
                if (stepToSquare < targetSquare) {
                    stepFromSquare = stepToSquare;
                    stepToSquare = stepFromSquare + 1;
                    return UpdateResult.STEP_COMPLETED;
                } else {
                    movingSteps = false;
                    syncStaticPositions();
                    return UpdateResult.ALL_STEPS_COMPLETED;
                }
            } else {
                movingSpecial = false;
                syncStaticPositions();
                return UpdateResult.SPECIAL_COMPLETED;
            }
        }
        return UpdateResult.NONE;
    }

    public int getPosition(int playerIndex) {
        return positions[playerIndex];
    }

    public float getRenderX(int playerIndex) {
        return renderX[playerIndex];
    }

    public float getRenderY(int playerIndex) {
        return renderY[playerIndex];
    }

    public float getRenderZ(int playerIndex) {
        return renderZ[playerIndex];
    }
}
