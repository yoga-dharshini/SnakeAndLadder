/**
 * Pure JavaScript port of the ARSnakeAndLadder game engine:
 * SnakeLadderManager, DiceController, PlayerController, and GameManager.
 */

export const GRID_SIZE = 10;
export const MAX_SQUARE = 100;
export const BOARD_SPAN = 0.64; // 64 cm logical board span
export const TILE_SIZE = BOARD_SPAN / GRID_SIZE;

export const GameState = Object.freeze({
  READY: 'READY',
  DICE_ROLLING: 'DICE_ROLLING',
  PLAYER_MOVING: 'PLAYER_MOVING',
  SNAKE_OR_LADDER: 'SNAKE_OR_LADDER',
  GAME_OVER: 'GAME_OVER',
});

export class SnakeLadderManager {
  constructor() {
    this.ladders = new Map([
      [4, 25],
      [21, 42],
      [28, 55],
      [51, 67],
      [72, 91],
    ]);

    this.snakes = new Map([
      [99, 78],
      [95, 56],
      [62, 19],
      [47, 26],
      [36, 6],
    ]);
  }

  hasLadder(square) {
    return this.ladders.has(square);
  }

  hasSnake(square) {
    return this.snakes.has(square);
  }

  getDestination(square) {
    if (this.ladders.has(square)) {
      return this.ladders.get(square);
    }
    if (this.snakes.has(square)) {
      return this.snakes.get(square);
    }
    return square;
  }

  static getRow(square) {
    return Math.floor((square - 1) / GRID_SIZE);
  }

  static getCol(square) {
    const row = SnakeLadderManager.getRow(square);
    const offset = (square - 1) % GRID_SIZE;
    return row % 2 === 0 ? offset : GRID_SIZE - 1 - offset;
  }

  static getSquareCenterXZ(square, playerIndex) {
    if (square <= 0) {
      const baseX = -BOARD_SPAN * 0.5 + TILE_SIZE * 0.5;
      const baseZ = BOARD_SPAN * 0.5 + TILE_SIZE * 0.85;
      return [
        baseX + (playerIndex === 0 ? -TILE_SIZE * 0.25 : TILE_SIZE * 0.45),
        baseZ,
      ];
    }
    const row = SnakeLadderManager.getRow(square);
    const col = SnakeLadderManager.getCol(square);
    const half = BOARD_SPAN * 0.5;
    const x = -half + (col + 0.5) * TILE_SIZE;
    const z = half - (row + 0.5) * TILE_SIZE;
    return [x, z];
  }
}

// Target Euler angles (in degrees) placing each face value on +Y (top).
// Face mapping: +Y=1, -Y=6, +Z=2, -Z=5, +X=3, -X=4
const FACE_TARGET_ANGLES = [
  [0, 0, 0],    // 1
  [-90, 0, 0],  // 2
  [0, 0, 90],   // 3
  [0, 0, -90],  // 4
  [90, 0, 0],   // 5
  [180, 0, 0],  // 6
];

export class DiceController {
  static ROLL_DURATION_SEC = 1.15;

  constructor(rng = Math.random) {
    this.rng = rng;
    this.reset();
  }

  startRoll() {
    const value = 1 + Math.floor(this.rng() * 6);
    return this.startRollWithValue(value);
  }

  startRollWithValue(value) {
    if (value < 1 || value > 6) {
      throw new Error('Dice value must be 1..6');
    }
    this.currentValue = value;
    this.rolling = true;
    this.elapsedSec = 0;

    this.startRotX = this.renderRotX % 360;
    this.startRotY = this.renderRotY % 360;
    this.startRotZ = this.renderRotZ % 360;

    const base = FACE_TARGET_ANGLES[value - 1];
    const spinsX = 2 + Math.floor(this.rng() * 2);
    const spinsZ = 2 + Math.floor(this.rng() * 2);
    this.targetRotX = base[0] + spinsX * 360;
    this.targetRotY = base[1] + 360;
    this.targetRotZ = base[2] + spinsZ * 360;
    return this.currentValue;
  }

  update(deltaSec) {
    if (!this.rolling) {
      return false;
    }
    this.elapsedSec += deltaSec;
    const t = Math.min(1, this.elapsedSec / DiceController.ROLL_DURATION_SEC);
    const inv = 1 - t;
    const ease = 1 - inv * inv * inv;

    this.renderRotX = this.startRotX + (this.targetRotX - this.startRotX) * ease;
    this.renderRotY = this.startRotY + (this.targetRotY - this.startRotY) * ease;
    this.renderRotZ = this.startRotZ + (this.targetRotZ - this.startRotZ) * ease;
    this.renderBounceY = Math.abs(Math.sin(t * Math.PI * 2.5)) * (1 - t) * 0.14;

    if (t >= 1) {
      this.rolling = false;
      const exact = FACE_TARGET_ANGLES[this.currentValue - 1];
      this.renderRotX = exact[0];
      this.renderRotY = exact[1];
      this.renderRotZ = exact[2];
      this.renderBounceY = 0;
      return true;
    }
    return false;
  }

  reset() {
    this.rolling = false;
    this.elapsedSec = 0;
    this.currentValue = 1;
    this.startRotX = 0;
    this.startRotY = 0;
    this.startRotZ = 0;
    this.targetRotX = 0;
    this.targetRotY = 0;
    this.targetRotZ = 0;
    this.renderRotX = 0;
    this.renderRotY = 0;
    this.renderRotZ = 0;
    this.renderBounceY = 0;
  }
}

export const PlayerUpdateResult = Object.freeze({
  NONE: 'NONE',
  STEP_COMPLETED: 'STEP_COMPLETED',
  ALL_STEPS_COMPLETED: 'ALL_STEPS_COMPLETED',
  SPECIAL_COMPLETED: 'SPECIAL_COMPLETED',
});

export class PlayerController {
  static STEP_DURATION_SEC = 0.24;
  static SPECIAL_DURATION_SEC = 0.85;
  static HOP_HEIGHT = 0.045;

  constructor() {
    this.positions = [0, 0];
    this.renderX = [0, 0];
    this.renderY = [0, 0];
    this.renderZ = [0, 0];
    this.reset();
  }

  reset() {
    this.positions[0] = 0;
    this.positions[1] = 0;
    this.activePlayer = 0;
    this.targetSquare = 0;
    this.stepFromSquare = 0;
    this.stepToSquare = 0;
    this.movingSteps = false;
    this.movingSpecial = false;
    this.specialIsLadder = false;
    this.moveElapsed = 0;
    this.syncStaticPositions();
  }

  syncStaticPositions() {
    for (let p = 0; p < 2; p++) {
      const [x, z] = SnakeLadderManager.getSquareCenterXZ(this.positions[p], p);
      this.renderX[p] = x;
      this.renderY[p] = 0;
      this.renderZ[p] = z;
    }
    this.applyCoLocationOffset();
  }

  applyCoLocationOffset() {
    if (
      this.positions[0] > 0 &&
      this.positions[0] === this.positions[1] &&
      !this.movingSteps &&
      !this.movingSpecial
    ) {
      const offset = TILE_SIZE * 0.16;
      this.renderX[0] -= offset;
      this.renderX[1] += offset;
    }
  }

  startStepMove(playerIndex, newSquare) {
    this.activePlayer = playerIndex;
    this.targetSquare = newSquare;
    if (this.positions[playerIndex] >= newSquare) {
      this.movingSteps = false;
      return;
    }
    this.stepFromSquare = this.positions[playerIndex];
    this.stepToSquare = this.stepFromSquare + 1;
    this.movingSteps = true;
    this.movingSpecial = false;
    this.moveElapsed = 0;
  }

  startSpecialMove(playerIndex, fromSquare, toSquare, isLadder) {
    this.activePlayer = playerIndex;
    this.stepFromSquare = fromSquare;
    this.stepToSquare = toSquare;
    this.targetSquare = toSquare;
    this.movingSteps = false;
    this.movingSpecial = true;
    this.specialIsLadder = isLadder;
    this.moveElapsed = 0;
  }

  update(deltaSec) {
    if (!this.movingSteps && !this.movingSpecial) {
      return PlayerUpdateResult.NONE;
    }

    const duration = this.movingSteps
      ? PlayerController.STEP_DURATION_SEC
      : PlayerController.SPECIAL_DURATION_SEC;

    this.moveElapsed += deltaSec;
    const t = Math.min(1, this.moveElapsed / duration);

    const [sx, sz] = SnakeLadderManager.getSquareCenterXZ(this.stepFromSquare, this.activePlayer);
    const [ex, ez] = SnakeLadderManager.getSquareCenterXZ(this.stepToSquare, this.activePlayer);

    const smoothT = t * t * (3 - 2 * t);
    let x = sx + (ex - sx) * smoothT;
    const z = sz + (ez - sz) * smoothT;
    let y = 0;

    if (this.movingSteps) {
      y = Math.sin(t * Math.PI) * PlayerController.HOP_HEIGHT;
    } else if (this.specialIsLadder) {
      y = Math.sin(t * Math.PI) * 0.085;
    } else {
      const wave = Math.sin(t * Math.PI * 3.0) * 0.03 * (1 - t);
      x += wave;
      y = Math.sin(t * Math.PI) * 0.04;
    }

    this.renderX[this.activePlayer] = x;
    this.renderY[this.activePlayer] = y;
    this.renderZ[this.activePlayer] = z;

    if (t >= 1) {
      this.positions[this.activePlayer] = this.stepToSquare;
      this.moveElapsed = 0;

      if (this.movingSteps) {
        if (this.stepToSquare < this.targetSquare) {
          this.stepFromSquare = this.stepToSquare;
          this.stepToSquare = this.stepFromSquare + 1;
          return PlayerUpdateResult.STEP_COMPLETED;
        }
        this.movingSteps = false;
        this.syncStaticPositions();
        return PlayerUpdateResult.ALL_STEPS_COMPLETED;
      }

      this.movingSpecial = false;
      this.syncStaticPositions();
      return PlayerUpdateResult.SPECIAL_COMPLETED;
    }

    return PlayerUpdateResult.NONE;
  }

  getPosition(playerIndex) {
    return this.positions[playerIndex];
  }
}

export class GameManager {
  constructor(
    snakeLadderManager = new SnakeLadderManager(),
    diceController = new DiceController(),
    playerController = new PlayerController()
  ) {
    this.snakeLadderManager = snakeLadderManager;
    this.diceController = diceController;
    this.playerController = playerController;
    this.state = GameState.READY;
    this.currentPlayer = 0;
    this.winner = -1;
    this.listener = null;
  }

  setListener(listener) {
    this.listener = listener;
  }

  canRollDice() {
    return this.state === GameState.READY;
  }

  rollDice() {
    return this.#rollDiceInternal(-1);
  }

  rollDiceDeterministic(fixedValue) {
    return this.#rollDiceInternal(fixedValue);
  }

  #rollDiceInternal(fixedValue) {
    if (!this.canRollDice()) {
      return false;
    }
    this.state = GameState.DICE_ROLLING;
    if (fixedValue >= 1 && fixedValue <= 6) {
      this.diceController.startRollWithValue(fixedValue);
    } else {
      this.diceController.startRoll();
    }
    this.listener?.onStateChanged?.(this.state, this.currentPlayer);
    return true;
  }

  update(deltaSec) {
    if (this.state === GameState.DICE_ROLLING) {
      const finished = this.diceController.update(deltaSec);
      if (finished) {
        this.#onDiceFinished();
      }
    } else if (
      this.state === GameState.PLAYER_MOVING ||
      this.state === GameState.SNAKE_OR_LADDER
    ) {
      const result = this.playerController.update(deltaSec);
      if (result === PlayerUpdateResult.STEP_COMPLETED) {
        this.listener?.onPlayerStep?.(
          this.currentPlayer,
          this.playerController.getPosition(this.currentPlayer)
        );
      } else if (result === PlayerUpdateResult.ALL_STEPS_COMPLETED) {
        this.listener?.onPlayerStep?.(
          this.currentPlayer,
          this.playerController.getPosition(this.currentPlayer)
        );
        this.#checkSquareAfterMove();
      } else if (result === PlayerUpdateResult.SPECIAL_COMPLETED) {
        this.#finishTurnOrWin();
      }
    }
  }

  #onDiceFinished() {
    const diceValue = this.diceController.currentValue;
    this.listener?.onDiceRolled?.(this.currentPlayer, diceValue);

    const currentSquare = this.playerController.getPosition(this.currentPlayer);
    const candidate = currentSquare + diceValue;

    if (candidate > MAX_SQUARE) {
      this.listener?.onMoveOvershoot?.(this.currentPlayer, currentSquare, diceValue);
      this.#advanceTurn();
      return;
    }

    this.state = GameState.PLAYER_MOVING;
    this.playerController.startStepMove(this.currentPlayer, candidate);
    this.listener?.onStateChanged?.(this.state, this.currentPlayer);
  }

  #checkSquareAfterMove() {
    const landedSquare = this.playerController.getPosition(this.currentPlayer);
    const destination = this.snakeLadderManager.getDestination(landedSquare);

    if (destination !== landedSquare) {
      const isLadder = destination > landedSquare;
      this.state = GameState.SNAKE_OR_LADDER;
      this.playerController.startSpecialMove(
        this.currentPlayer,
        landedSquare,
        destination,
        isLadder
      );
      this.listener?.onSnakeOrLadder?.(
        this.currentPlayer,
        landedSquare,
        destination,
        isLadder
      );
      this.listener?.onStateChanged?.(this.state, this.currentPlayer);
    } else {
      this.#finishTurnOrWin();
    }
  }

  #finishTurnOrWin() {
    const pos = this.playerController.getPosition(this.currentPlayer);
    if (pos === MAX_SQUARE) {
      this.winner = this.currentPlayer;
      this.state = GameState.GAME_OVER;
      this.listener?.onPlayerWon?.(this.winner);
      this.listener?.onStateChanged?.(this.state, this.currentPlayer);
    } else {
      this.#advanceTurn();
    }
  }

  #advanceTurn() {
    this.currentPlayer = (this.currentPlayer + 1) % 2;
    this.state = GameState.READY;
    this.listener?.onStateChanged?.(this.state, this.currentPlayer);
  }

  restartGame() {
    this.diceController.reset();
    this.playerController.reset();
    this.currentPlayer = 0;
    this.winner = -1;
    this.state = GameState.READY;
    this.listener?.onGameReset?.();
    this.listener?.onStateChanged?.(this.state, this.currentPlayer);
  }
}
