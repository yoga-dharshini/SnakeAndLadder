package com.arsnakeladder.app.game;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Manages configurable Snake and Ladder transitions and 10x10 boustrophedon board coordinates.
 */
public class SnakeLadderManager {

    public static final int GRID_SIZE = 10;
    public static final int MAX_SQUARE = 100;
    public static final float BOARD_SPAN = 0.64f; // 64 cm wide in AR world space
    public static final float TILE_SIZE = BOARD_SPAN / GRID_SIZE;

    private final Map<Integer, Integer> ladders = new LinkedHashMap<>();
    private final Map<Integer, Integer> snakes = new LinkedHashMap<>();

    public SnakeLadderManager() {
        // Default sample ladders
        addLadder(4, 25);
        addLadder(21, 42);
        addLadder(28, 55);
        addLadder(51, 67);
        addLadder(72, 91);

        // Default sample snakes
        addSnake(99, 78);
        addSnake(95, 56);
        addSnake(62, 19);
        addSnake(47, 26);
        addSnake(36, 6);
    }

    public void addLadder(int start, int end) {
        if (start >= 1 && end <= MAX_SQUARE && end > start) {
            ladders.put(start, end);
        }
    }

    public void addSnake(int head, int tail) {
        if (head <= MAX_SQUARE && tail >= 1 && tail < head) {
            snakes.put(head, tail);
        }
    }

    public Map<Integer, Integer> getLadders() {
        return Collections.unmodifiableMap(ladders);
    }

    public Map<Integer, Integer> getSnakes() {
        return Collections.unmodifiableMap(snakes);
    }

    public boolean hasLadder(int square) {
        return ladders.containsKey(square);
    }

    public boolean hasSnake(int square) {
        return snakes.containsKey(square);
    }

    /**
     * Returns the destination square if a snake or ladder starts at {@code square},
     * or {@code square} itself if none.
     */
    public int getDestination(int square) {
        Integer ladderEnd = ladders.get(square);
        if (ladderEnd != null) {
            return ladderEnd;
        }
        Integer snakeTail = snakes.get(square);
        if (snakeTail != null) {
            return snakeTail;
        }
        return square;
    }

    /**
     * Returns the 0-based row (0 = bottom, 9 = top) for square 1..100.
     */
    public static int getRow(int square) {
        return (square - 1) / GRID_SIZE;
    }

    /**
     * Returns the 0-based column (0 = left, 9 = right) using traditional alternating numbering.
     */
    public static int getCol(int square) {
        int row = getRow(square);
        int offset = (square - 1) % GRID_SIZE;
        return (row % 2 == 0) ? offset : (GRID_SIZE - 1 - offset);
    }

    /**
     * Writes the board-local (x, z) center coordinates for {@code square} (0..100) into {@code outXZ}.
     * +X is right, -Z is forward/up on the board (towards row 9), +Z is toward the viewer (row 0).
     */
    public static void getSquareCenterXZ(int square, int playerIndex, float[] outXZ) {
        if (square <= 0) {
            // Start staging area just in front of square 1
            float baseX = -BOARD_SPAN * 0.5f + TILE_SIZE * 0.5f;
            float baseZ = BOARD_SPAN * 0.5f + TILE_SIZE * 0.85f;
            outXZ[0] = baseX + (playerIndex == 0 ? -TILE_SIZE * 0.25f : TILE_SIZE * 0.45f);
            outXZ[1] = baseZ;
            return;
        }
        int row = getRow(square);
        int col = getCol(square);
        float half = BOARD_SPAN * 0.5f;
        float x = -half + (col + 0.5f) * TILE_SIZE;
        float z = half - (row + 0.5f) * TILE_SIZE;
        outXZ[0] = x;
        outXZ[1] = z;
    }
}
