package com.arsnakeladder.app;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.opengl.GLSurfaceView;
import android.os.Bundle;
import android.view.MotionEvent;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.arsnakeladder.app.ar.ARManager;
import com.arsnakeladder.app.ar.ARRenderer;
import com.arsnakeladder.app.audio.AudioManager;
import com.arsnakeladder.app.game.DiceController;
import com.arsnakeladder.app.game.GameManager;
import com.arsnakeladder.app.game.PlayerController;
import com.arsnakeladder.app.game.SnakeLadderManager;
import com.arsnakeladder.app.ui.UIManager;

/**
 * Main entry point hosting the ARCore GLSurfaceView, game controllers, audio, and HUD.
 */
public class MainActivity extends AppCompatActivity
        implements UIManager.UIActionListener, GameManager.GameListener {

    private static final int CAMERA_PERMISSION_CODE = 1001;

    private GLSurfaceView glSurfaceView;
    private ARManager arManager;
    private GameManager gameManager;
    private AudioManager audioManager;
    private UIManager uiManager;

    private boolean arErrorShown = false;

    @SuppressLint("ClickableViewAccessibility")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        SnakeLadderManager snakeLadderManager = new SnakeLadderManager();
        DiceController diceController = new DiceController();
        PlayerController playerController = new PlayerController();
        gameManager = new GameManager(snakeLadderManager, diceController, playerController);
        gameManager.setListener(this);

        audioManager = new AudioManager();
        arManager = new ARManager(this);
        uiManager = new UIManager(this, this);

        arManager.setStatusListener(status -> uiManager.updateTrackingStatus(status));

        glSurfaceView = findViewById(R.id.glSurfaceView);
        glSurfaceView.setPreserveEGLContextOnPause(true);
        glSurfaceView.setEGLContextClientVersion(3);
        glSurfaceView.setEGLConfigChooser(8, 8, 8, 8, 16, 0);
        glSurfaceView.setRenderer(new ARRenderer(arManager, gameManager));
        glSurfaceView.setRenderMode(GLSurfaceView.RENDERMODE_CONTINUOUSLY);

        glSurfaceView.setOnTouchListener((v, event) -> {
            if (event.getAction() == MotionEvent.ACTION_UP) {
                arManager.queueTap(event.getX(), event.getY());
            }
            return true;
        });

        uiManager.updateGameState(
                gameManager.getState(),
                gameManager.getCurrentPlayer(),
                playerController.getPosition(0),
                playerController.getPosition(1));
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!hasCameraPermission()) {
            ActivityCompat.requestPermissions(
                    this,
                    new String[]{Manifest.permission.CAMERA},
                    CAMERA_PERMISSION_CODE);
            return;
        }

        String error = arManager.resumeSession(this);
        if (error != null) {
            if (!arErrorShown) {
                arErrorShown = true;
                new AlertDialog.Builder(this)
                        .setTitle("ARCore Unavailable")
                        .setMessage(error)
                        .setPositiveButton("OK", (d, w) -> finish())
                        .setCancelable(false)
                        .show();
            }
            return;
        }

        glSurfaceView.onResume();
    }

    @Override
    protected void onPause() {
        super.onPause();
        glSurfaceView.onPause();
        arManager.pauseSession();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        arManager.destroySession();
        audioManager.release();
    }

    private boolean hasCameraPermission() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED;
    }

    @Override
    public void onRequestPermissionsResult(
            int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == CAMERA_PERMISSION_CODE) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                onResume();
            } else {
                Toast.makeText(this, R.string.camera_permission_required, Toast.LENGTH_LONG).show();
                finish();
            }
        }
    }

    // --- UIActionListener ---

    @Override
    public void onRollDiceClicked() {
        glSurfaceView.queueEvent(() -> {
            if (arManager.hasAnchoredBoard() && gameManager.rollDice()) {
                audioManager.playDiceRoll();
            }
        });
    }

    @Override
    public void onRestartClicked() {
        uiManager.hideVictory();
        glSurfaceView.queueEvent(() -> gameManager.restartGame());
    }

    @Override
    public void onSoundToggleClicked() {
        boolean muted = audioManager.toggleMute();
        uiManager.updateSoundLabel(muted);
    }

    @Override
    public void onRepositionClicked() {
        glSurfaceView.queueEvent(() -> arManager.resetAnchor());
        uiManager.showBanner("Repositioning AR board…", Color.parseColor("#00E5FF"));
    }

    @Override
    public void onPlayAgainClicked() {
        onRestartClicked();
    }

    @Override
    public void onMainMenuClicked() {
        uiManager.hideVictory();
        glSurfaceView.queueEvent(() -> {
            gameManager.restartGame();
            arManager.resetAnchor();
        });
    }

    // --- GameManager.GameListener ---

    @Override
    public void onStateChanged(GameManager.State state, int currentPlayer) {
        uiManager.updateGameState(
                state,
                currentPlayer,
                gameManager.getPlayerController().getPosition(0),
                gameManager.getPlayerController().getPosition(1));
    }

    @Override
    public void onDiceRolled(int playerIndex, int value) {
        uiManager.showBanner(
                "Player " + (playerIndex + 1) + " rolled a " + value + "!",
                Color.WHITE);
    }

    @Override
    public void onPlayerStep(int playerIndex, int square) {
        audioManager.playStep();
        uiManager.updateGameState(
                gameManager.getState(),
                gameManager.getCurrentPlayer(),
                gameManager.getPlayerController().getPosition(0),
                gameManager.getPlayerController().getPosition(1));
    }

    @Override
    public void onSnakeOrLadder(int playerIndex, int fromSquare, int toSquare, boolean isLadder) {
        if (isLadder) {
            audioManager.playLadder();
            uiManager.showBanner(
                    "Player " + (playerIndex + 1) + " climbed a ladder! (" + fromSquare + " → " + toSquare + ")",
                    Color.parseColor("#FFD166"));
        } else {
            audioManager.playSnake();
            uiManager.showBanner(
                    "Player " + (playerIndex + 1) + " encountered a snake! (" + fromSquare + " → " + toSquare + ")",
                    Color.parseColor("#FF5C77"));
        }
    }

    @Override
    public void onMoveOvershoot(int playerIndex, int currentSquare, int diceValue) {
        uiManager.showBanner(
                "Player " + (playerIndex + 1) + " rolled " + diceValue + " — need exact 100!",
                Color.parseColor("#FFD166"));
    }

    @Override
    public void onPlayerWon(int winnerIndex) {
        audioManager.playWin();
        uiManager.showVictory(winnerIndex);
    }

    @Override
    public void onGameReset() {
        uiManager.showBanner("New Game Started!", Color.parseColor("#00E5FF"));
    }
}
