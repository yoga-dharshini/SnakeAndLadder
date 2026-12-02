package com.arsnakeladder.app.game;

/**
 * Pure Java game state machine coordinating two-player turns, dice rolls, movement,
 * snakes/ladders, and exact-100 victory detection.
 */
public class GameManager {

    public enum State {
        READY,
        DICE_ROLLING,
        PLAYER_MOVING,
        SNAKE_OR_LADDER,
        GAME_OVER
    }

    public interface GameListener {
        void onStateChanged(State state, int currentPlayer);
        void onDiceRolled(int playerIndex, int value);
        void onPlayerStep(int playerIndex, int square);
        void onSnakeOrLadder(int playerIndex, int fromSquare, int toSquare, boolean isLadder);
        void onMoveOvershoot(int playerIndex, int currentSquare, int diceValue);
        void onPlayerWon(int winnerIndex);
        void onGameReset();
    }

    private final SnakeLadderManager snakeLadderManager;
    private final DiceController diceController;
    private final PlayerController playerController;

    private State state = State.READY;
    private int currentPlayer = 0; // 0 = Player 1 (Blue), 1 = Player 2 (Red)
    private int winner = -1;
    private GameListener listener;

    public GameManager(
            SnakeLadderManager snakeLadderManager,
            DiceController diceController,
            PlayerController playerController) {
        this.snakeLadderManager = snakeLadderManager;
        this.diceController = diceController;
        this.playerController = playerController;
    }

    public void setListener(GameListener listener) {
        this.listener = listener;
    }

    public boolean canRollDice() {
        return state == State.READY;
    }

    public boolean rollDice() {
        return rollDiceInternal(-1);
    }

    public boolean rollDiceDeterministic(int fixedValue) {
        return rollDiceInternal(fixedValue);
    }

    private boolean rollDiceInternal(int fixedValue) {
        if (!canRollDice()) {
            return false;
        }
        state = State.DICE_ROLLING;
        if (fixedValue >= 1 && fixedValue <= 6) {
            diceController.startRollWithValue(fixedValue);
        } else {
            diceController.startRoll();
        }
        if (listener != null) {
            listener.onStateChanged(state, currentPlayer);
        }
        return true;
    }

    public void update(float deltaSec) {
        if (state == State.DICE_ROLLING) {
            boolean finished = diceController.update(deltaSec);
            if (finished) {
                onDiceFinished();
            }
        } else if (state == State.PLAYER_MOVING || state == State.SNAKE_OR_LADDER) {
            PlayerController.UpdateResult result = playerController.update(deltaSec);
            if (result == PlayerController.UpdateResult.STEP_COMPLETED) {
                if (listener != null) {
                    listener.onPlayerStep(currentPlayer, playerController.getPosition(currentPlayer));
                }
            } else if (result == PlayerController.UpdateResult.ALL_STEPS_COMPLETED) {
                if (listener != null) {
                    listener.onPlayerStep(currentPlayer, playerController.getPosition(currentPlayer));
                }
                checkSquareAfterMove();
            } else if (result == PlayerController.UpdateResult.SPECIAL_COMPLETED) {
                finishTurnOrWin();
            }
        }
    }

    private void onDiceFinished() {
        int diceValue = diceController.getCurrentValue();
        if (listener != null) {
            listener.onDiceRolled(currentPlayer, diceValue);
        }

        int currentSquare = playerController.getPosition(currentPlayer);
        int candidate = currentSquare + diceValue;

        if (candidate > SnakeLadderManager.MAX_SQUARE) {
            if (listener != null) {
                listener.onMoveOvershoot(currentPlayer, currentSquare, diceValue);
            }
            advanceTurn();
            return;
        }

        state = State.PLAYER_MOVING;
        playerController.startStepMove(currentPlayer, candidate);
        if (listener != null) {
            listener.onStateChanged(state, currentPlayer);
        }
    }

    private void checkSquareAfterMove() {
        int landedSquare = playerController.getPosition(currentPlayer);
        int destination = snakeLadderManager.getDestination(landedSquare);

        if (destination != landedSquare) {
            boolean isLadder = destination > landedSquare;
            state = State.SNAKE_OR_LADDER;
            playerController.startSpecialMove(currentPlayer, landedSquare, destination, isLadder);
            if (listener != null) {
                listener.onSnakeOrLadder(currentPlayer, landedSquare, destination, isLadder);
                listener.onStateChanged(state, currentPlayer);
            }
        } else {
            finishTurnOrWin();
        }
    }

    private void finishTurnOrWin() {
        int pos = playerController.getPosition(currentPlayer);
        if (pos == SnakeLadderManager.MAX_SQUARE) {
            winner = currentPlayer;
            state = State.GAME_OVER;
            if (listener != null) {
                listener.onPlayerWon(winner);
                listener.onStateChanged(state, currentPlayer);
            }
        } else {
            advanceTurn();
        }
    }

    private void advanceTurn() {
        currentPlayer = (currentPlayer + 1) % 2;
        state = State.READY;
        if (listener != null) {
            listener.onStateChanged(state, currentPlayer);
        }
    }

    public void restartGame() {
        diceController.reset();
        playerController.reset();
        currentPlayer = 0;
        winner = -1;
        state = State.READY;
        if (listener != null) {
            listener.onGameReset();
            listener.onStateChanged(state, currentPlayer);
        }
    }

    public State getState() {
        return state;
    }

    public int getCurrentPlayer() {
        return currentPlayer;
    }

    public int getWinner() {
        return winner;
    }

    public SnakeLadderManager getSnakeLadderManager() {
        return snakeLadderManager;
    }

    public DiceController getDiceController() {
        return diceController;
    }

    public PlayerController getPlayerController() {
        return playerController;
    }
}
