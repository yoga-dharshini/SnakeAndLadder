import { AudioManager } from './audioManager.js';
import { GameManager, GameState } from './gameLogic.js';
import { SceneRenderer } from './sceneRenderer.js';

const canvas = document.getElementById('gameCanvas');
const videoEl = document.getElementById('arCameraFeed');
const statusBadge = document.getElementById('statusBadge');
const tvPlayer1Pos = document.getElementById('tvPlayer1Pos');
const tvPlayer2Pos = document.getElementById('tvPlayer2Pos');
const tvCurrentTurn = document.getElementById('tvCurrentTurn');
const eventBanner = document.getElementById('eventBanner');

const btnRollDice = document.getElementById('btnRollDice');
const btnRestart = document.getElementById('btnRestart');
const btnSound = document.getElementById('btnSound');
const btnResetView = document.getElementById('btnResetView');
const btnOpponentMode = document.getElementById('btnOpponentMode');
const btnArToggle = document.getElementById('btnArToggle');
const btnHelp = document.getElementById('btnHelp');

const victoryOverlay = document.getElementById('victoryOverlay');
const tvWinnerTitle = document.getElementById('tvWinnerTitle');
const btnPlayAgain = document.getElementById('btnPlayAgain');
const btnCloseVictory = document.getElementById('btnCloseVictory');

const helpOverlay = document.getElementById('helpOverlay');
const btnCloseHelp = document.getElementById('btnCloseHelp');

const gameManager = new GameManager();
const audioManager = new AudioManager();
const sceneRenderer = new SceneRenderer(canvas, gameManager.snakeLadderManager);

let vsAi = false;
let arStream = null;
let bannerTimer = null;
let aiRollTimeout = null;

function getPlayerLabel(index) {
  if (index === 0) return 'Player 1';
  return vsAi ? 'AI Bot' : 'Player 2';
}

function showBanner(message, color = '#ffffff') {
  clearTimeout(bannerTimer);
  eventBanner.textContent = message;
  eventBanner.style.color = color;
  eventBanner.classList.remove('hidden');
  bannerTimer = setTimeout(() => {
    eventBanner.classList.add('hidden');
  }, 2300);
}

function updateHud() {
  const p1 = gameManager.playerController.getPosition(0);
  const p2 = gameManager.playerController.getPosition(1);
  tvPlayer1Pos.textContent = `P1 (Blue): ${p1}`;
  tvPlayer2Pos.textContent = `${vsAi ? 'BOT' : 'P2'} (Red): ${p2}`;

  if (gameManager.currentPlayer === 0) {
    tvCurrentTurn.textContent = 'TURN: P1';
    tvCurrentTurn.className = 'turn-indicator p1-turn';
  } else {
    tvCurrentTurn.textContent = vsAi ? 'TURN: BOT' : 'TURN: P2';
    tvCurrentTurn.className = 'turn-indicator p2-turn';
  }

  const isHumanTurn = !(vsAi && gameManager.currentPlayer === 1);
  btnRollDice.disabled = !gameManager.canRollDice() || !isHumanTurn;
}

function scheduleAiTurnIfNeeded() {
  clearTimeout(aiRollTimeout);
  if (vsAi && gameManager.currentPlayer === 1 && gameManager.canRollDice()) {
    aiRollTimeout = setTimeout(() => {
      if (vsAi && gameManager.currentPlayer === 1 && gameManager.rollDice()) {
        audioManager.playDiceRoll();
      }
    }, 650);
  }
}

gameManager.setListener({
  onStateChanged(state) {
    updateHud();
    if (state === GameState.READY) {
      scheduleAiTurnIfNeeded();
    }
  },
  onDiceRolled(playerIndex, value) {
    showBanner(`${getPlayerLabel(playerIndex)} rolled a ${value}!`, '#ffffff');
  },
  onPlayerStep() {
    audioManager.playStep();
    updateHud();
  },
  onSnakeOrLadder(playerIndex, fromSquare, toSquare, isLadder) {
    const who = getPlayerLabel(playerIndex);
    if (isLadder) {
      audioManager.playLadder();
      showBanner(`${who} climbed a ladder! (${fromSquare} → ${toSquare})`, '#ffd166');
    } else {
      audioManager.playSnake();
      showBanner(`${who} hit a snake! (${fromSquare} → ${toSquare})`, '#ff5c77');
    }
  },
  onMoveOvershoot(playerIndex, _currentSquare, diceValue) {
    showBanner(
      `${getPlayerLabel(playerIndex)} rolled ${diceValue} — need exact 100!`,
      '#ffd166'
    );
  },
  onPlayerWon(winnerIndex) {
    audioManager.playWin();
    const title =
      winnerIndex === 0
        ? 'PLAYER 1 WINS!'
        : vsAi
        ? 'AI BOT WINS!'
        : 'PLAYER 2 WINS!';
    tvWinnerTitle.textContent = title;
    tvWinnerTitle.style.color = winnerIndex === 0 ? '#4cc9f0' : '#ffd166';
    victoryOverlay.classList.remove('hidden');
  },
  onGameReset() {
    victoryOverlay.classList.add('hidden');
    showBanner('New Game Started!', '#00e5ff');
  },
});

function triggerHumanRoll() {
  if (vsAi && gameManager.currentPlayer === 1) return;
  if (gameManager.rollDice()) {
    audioManager.playDiceRoll();
  }
}

btnRollDice.addEventListener('click', triggerHumanRoll);

btnRestart.addEventListener('click', () => {
  clearTimeout(aiRollTimeout);
  gameManager.restartGame();
});

btnPlayAgain.addEventListener('click', () => {
  clearTimeout(aiRollTimeout);
  gameManager.restartGame();
});

btnCloseVictory.addEventListener('click', () => {
  victoryOverlay.classList.add('hidden');
});

btnSound.addEventListener('click', () => {
  const muted = audioManager.toggleMute();
  btnSound.textContent = muted ? 'Sound: OFF' : 'Sound: ON';
});

btnResetView.addEventListener('click', () => {
  sceneRenderer.resetView();
  showBanner('Camera view reset', '#00e5ff');
});

btnOpponentMode.addEventListener('click', () => {
  vsAi = !vsAi;
  btnOpponentMode.textContent = vsAi ? 'Mode: vs AI' : 'Mode: 2P';
  btnOpponentMode.classList.toggle('active', vsAi);
  clearTimeout(aiRollTimeout);
  gameManager.restartGame();
  showBanner(vsAi ? 'Playing vs AI Bot' : '2-Player Pass & Play', '#00e5ff');
});

async function toggleArCamera() {
  if (arStream) {
    for (const track of arStream.getTracks()) track.stop();
    arStream = null;
    videoEl.srcObject = null;
    videoEl.classList.add('hidden');
    sceneRenderer.setArMode(false);
    btnArToggle.classList.remove('active');
    statusBadge.textContent = '3D Arena Ready';
    statusBadge.style.color = '#06d6a0';
    return;
  }

  if (!navigator.mediaDevices?.getUserMedia) {
    showBanner('Camera API unavailable in this browser', '#ffd166');
    return;
  }

  try {
    arStream = await navigator.mediaDevices.getUserMedia({
      video: { facingMode: { ideal: 'environment' } },
      audio: false,
    });
    videoEl.srcObject = arStream;
    videoEl.classList.remove('hidden');
    sceneRenderer.setArMode(true);
    btnArToggle.classList.add('active');
    statusBadge.textContent = 'AR Camera Active';
    statusBadge.style.color = '#00e5ff';
    showBanner('AR Camera active — drag to position view!', '#00e5ff');
  } catch {
    showBanner('Camera permission denied — staying in 3D Arena', '#ffd166');
  }
}

btnArToggle.addEventListener('click', toggleArCamera);

btnHelp.addEventListener('click', () => helpOverlay.classList.remove('hidden'));
btnCloseHelp.addEventListener('click', () => helpOverlay.classList.add('hidden'));
helpOverlay.addEventListener('click', (e) => {
  if (e.target === helpOverlay) helpOverlay.classList.add('hidden');
});

window.addEventListener('keydown', (e) => {
  if (e.code === 'Space') {
    e.preventDefault();
    triggerHumanRoll();
  } else if (e.key === 'r' || e.key === 'R') {
    clearTimeout(aiRollTimeout);
    gameManager.restartGame();
  }
});

// Main animation loop
let lastTimeMs = performance.now();
let elapsedSec = 0;

function animate(nowMs) {
  requestAnimationFrame(animate);
  const deltaSec = Math.min(0.05, (nowMs - lastTimeMs) / 1000);
  lastTimeMs = nowMs;
  elapsedSec += deltaSec;

  gameManager.update(deltaSec);
  sceneRenderer.render(deltaSec, elapsedSec, gameManager);
}

updateHud();
requestAnimationFrame(animate);
