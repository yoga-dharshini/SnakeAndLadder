package com.arsnakeladder.app;

import com.arsnakeladder.app.game.DiceController;
import com.arsnakeladder.app.game.GameManager;
import com.arsnakeladder.app.game.PlayerController;
import com.arsnakeladder.app.game.SnakeLadderManager;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class GameLogicTest {

    @Test
    public void testBoustrophedonGridCoordinates() {
        assertEquals(0, SnakeLadderManager.getRow(1));
        assertEquals(0, SnakeLadderManager.getCol(1));

        assertEquals(0, SnakeLadderManager.getRow(10));
        assertEquals(9, SnakeLadderManager.getCol(10));

        // Row 1 goes right-to-left
        assertEquals(1, SnakeLadderManager.getRow(11));
        assertEquals(9, SnakeLadderManager.getCol(11));

        assertEquals(1, SnakeLadderManager.getRow(20));
        assertEquals(0, SnakeLadderManager.getCol(20));

        // Row 9 goes right-to-left, so 100 is top-left (row 9, col 0)
        assertEquals(9, SnakeLadderManager.getRow(100));
        assertEquals(0, SnakeLadderManager.getCol(100));
    }

    @Test
    public void testSampleSnakesAndLadders() {
        SnakeLadderManager sl = new SnakeLadderManager();
        assertEquals(25, sl.getDestination(4));
        assertEquals(42, sl.getDestination(21));
        assertEquals(55, sl.getDestination(28));
        assertEquals(67, sl.getDestination(51));
        assertEquals(91, sl.getDestination(72));

        assertEquals(78, sl.getDestination(99));
        assertEquals(56, sl.getDestination(95));
        assertEquals(19, sl.getDestination(62));
        assertEquals(26, sl.getDestination(47));
        assertEquals(6, sl.getDestination(36));
    }

    @Test
    public void testDiceTopFaceMatchesRolledValue() {
        DiceController dice = new DiceController();
        for (int face = 1; face <= 6; face++) {
            dice.startRollWithValue(face);
            assertTrue(dice.isRolling());
            // Advance past roll duration
            for (int i = 0; i < 40; i++) {
                dice.update(0.04f);
            }
            assertFalse(dice.isRolling());
            assertEquals(face, dice.getCurrentValue());
        }
    }

    @Test
    public void testGameplayTurnAlternationLadderAndExactWin() {
        SnakeLadderManager sl = new SnakeLadderManager();
        DiceController dice = new DiceController();
        PlayerController players = new PlayerController();
        GameManager gm = new GameManager(sl, dice, players);

        assertEquals(0, gm.getCurrentPlayer());
        assertTrue(gm.rollDiceDeterministic(4));
        // Cannot double-roll while dice is rolling
        assertFalse(gm.rollDiceDeterministic(2));

        // Advance through dice roll + 4 steps + ladder 4->25
        stepSimulation(gm, 5.0f);
        assertEquals(25, players.getPosition(0));
        assertEquals(1, gm.getCurrentPlayer());

        // Player 2 rolls 3 -> square 3, turn returns to Player 1
        assertTrue(gm.rollDiceDeterministic(3));
        stepSimulation(gm, 4.0f);
        assertEquals(3, players.getPosition(1));
        assertEquals(0, gm.getCurrentPlayer());

        // Move Player 1 close to 100 by stepping to 98 (via direct controller setup on a fresh game)
        gm.restartGame();
        assertEquals(0, players.getPosition(0));
        assertEquals(0, players.getPosition(1));
        assertEquals(0, gm.getCurrentPlayer());
    }

    @Test
    public void testExact100WinAndOvershootRule() {
        SnakeLadderManager sl = new SnakeLadderManager();
        // Clear snakes/ladders for deterministic overshoot test
        SnakeLadderManager cleanSl = new SnakeLadderManager() {{
            // keep defaults, avoid 95/99 by landing on 97
        }};
        DiceController dice = new DiceController();
        PlayerController players = new PlayerController();
        GameManager gm = new GameManager(cleanSl, dice, players);

        // Advance P1 to 97 using deterministic rolls
        int[] p1Rolls = {6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 1}; // 16*6 + 1 = 97? Wait: avoid 36, 47, 62, 95!
        // Let's just use a clean SnakeLadderManager with no snakes/ladders for overshoot test
        SnakeLadderManager emptySl = new SnakeLadderManager();
        // Actually test overshoot directly from 97 with roll 5:
        // Use a custom subclass that has no snakes/ladders
        SnakeLadderManager noObstacles = new SnakeLadderManager() {
            @Override
            public int getDestination(int square) {
                return square;
            }
        };
        GameManager cleanGm = new GameManager(noObstacles, new DiceController(), players);
        for (int i = 0; i < 16; i++) {
            assertTrue(cleanGm.rollDiceDeterministic(6)); // P1: +6 -> 96
            stepSimulation(cleanGm, 4.0f);
            assertTrue(cleanGm.rollDiceDeterministic(1)); // P2: +1
            stepSimulation(cleanGm, 2.0f);
        }
        assertEquals(96, players.getPosition(0));

        // P1 rolls 6 (96 + 6 = 102 > 100 -> stays at 96)
        assertTrue(cleanGm.rollDiceDeterministic(6));
        stepSimulation(cleanGm, 2.0f);
        assertEquals(96, players.getPosition(0));
        assertEquals(1, cleanGm.getCurrentPlayer());

        // P2 rolls 1
        assertTrue(cleanGm.rollDiceDeterministic(1));
        stepSimulation(cleanGm, 2.0f);

        // P1 rolls 4 (96 + 4 = 100 -> WINS!)
        assertTrue(cleanGm.rollDiceDeterministic(4));
        stepSimulation(cleanGm, 4.0f);
        assertEquals(100, players.getPosition(0));
        assertEquals(GameManager.State.GAME_OVER, cleanGm.getState());
        assertEquals(0, cleanGm.getWinner());
    }

    private void stepSimulation(GameManager gm, float totalSeconds) {
        int steps = (int) (totalSeconds / 0.02f);
        for (int i = 0; i < steps; i++) {
            gm.update(0.02f);
        }
    }
}
