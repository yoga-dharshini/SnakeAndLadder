package com.arsnakeladder.app.ui;

import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.animation.OvershootInterpolator;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;

import com.arsnakeladder.app.R;
import com.arsnakeladder.app.ar.ARManager;
import com.arsnakeladder.app.game.GameManager;

/**
 * Manages the touchscreen HUD overlay, status indicators, event banners, and victory screen.
 */
public class UIManager {

    public interface UIActionListener {
        void onRollDiceClicked();
        void onRestartClicked();
        void onSoundToggleClicked();
        void onRepositionClicked();
        void onPlayAgainClicked();
        void onMainMenuClicked();
    }

    private final Activity activity;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private final TextView tvTrackingStatus;
    private final TextView tvPlayer1Pos;
    private final TextView tvPlayer2Pos;
    private final TextView tvCurrentTurn;
    private final TextView tvEventBanner;
    private final Button btnRollDice;
    private final Button btnSound;
    private final View victoryOverlay;
    private final ImageView ivTrophy;
    private final TextView tvWinnerTitle;

    private ObjectAnimator trophyAnimator;
    private final Runnable hideBannerRunnable;

    private boolean isBoardAnchored = false;
    private boolean isTurnReady = true;

    public UIManager(Activity activity, UIActionListener listener) {
        this.activity = activity;

        tvTrackingStatus = activity.findViewById(R.id.tvTrackingStatus);
        tvPlayer1Pos = activity.findViewById(R.id.tvPlayer1Pos);
        tvPlayer2Pos = activity.findViewById(R.id.tvPlayer2Pos);
        tvCurrentTurn = activity.findViewById(R.id.tvCurrentTurn);
        tvEventBanner = activity.findViewById(R.id.tvEventBanner);
        btnRollDice = activity.findViewById(R.id.btnRollDice);
        Button btnRestart = activity.findViewById(R.id.btnRestart);
        btnSound = activity.findViewById(R.id.btnSound);
        Button btnReposition = activity.findViewById(R.id.btnReposition);
        victoryOverlay = activity.findViewById(R.id.victoryOverlay);
        ivTrophy = activity.findViewById(R.id.ivTrophy);
        tvWinnerTitle = activity.findViewById(R.id.tvWinnerTitle);
        Button btnPlayAgain = activity.findViewById(R.id.btnPlayAgain);
        Button btnMainMenu = activity.findViewById(R.id.btnMainMenu);

        btnRollDice.setOnClickListener(v -> listener.onRollDiceClicked());
        btnRestart.setOnClickListener(v -> listener.onRestartClicked());
        btnSound.setOnClickListener(v -> listener.onSoundToggleClicked());
        btnReposition.setOnClickListener(v -> listener.onRepositionClicked());
        btnPlayAgain.setOnClickListener(v -> listener.onPlayAgainClicked());
        btnMainMenu.setOnClickListener(v -> listener.onMainMenuClicked());

        hideBannerRunnable = () -> tvEventBanner.animate()
                .alpha(0f)
                .setDuration(250)
                .withEndAction(() -> tvEventBanner.setVisibility(View.GONE))
                .start();

        refreshRollButton();
    }

    public void updateTrackingStatus(ARManager.Status status) {
        mainHandler.post(() -> {
            switch (status) {
                case SCANNING:
                    isBoardAnchored = false;
                    tvTrackingStatus.setText(R.string.tracking_initializing);
                    tvTrackingStatus.setTextColor(Color.parseColor("#FFD166"));
                    break;
                case TAP_FALLBACK:
                    isBoardAnchored = false;
                    tvTrackingStatus.setText(R.string.tracking_tap_fallback);
                    tvTrackingStatus.setTextColor(Color.parseColor("#00E5FF"));
                    break;
                case ANCHORED:
                    isBoardAnchored = true;
                    tvTrackingStatus.setText(R.string.tracking_ready);
                    tvTrackingStatus.setTextColor(Color.parseColor("#06D6A0"));
                    break;
                case TRACKING_LOST:
                    tvTrackingStatus.setText(R.string.tracking_lost);
                    tvTrackingStatus.setTextColor(Color.parseColor("#FF5C77"));
                    break;
            }
            refreshRollButton();
        });
    }

    public void updateGameState(GameManager.State state, int currentPlayer, int p1Pos, int p2Pos) {
        mainHandler.post(() -> {
            isTurnReady = (state == GameManager.State.READY);
            tvPlayer1Pos.setText("P1 (Blue): " + p1Pos);
            tvPlayer2Pos.setText("P2 (Red): " + p2Pos);

            if (currentPlayer == 0) {
                tvCurrentTurn.setText("TURN: P1");
                tvCurrentTurn.setTextColor(Color.parseColor("#4CC9F0"));
            } else {
                tvCurrentTurn.setText("TURN: P2");
                tvCurrentTurn.setTextColor(Color.parseColor("#FF5C77"));
            }
            refreshRollButton();
        });
    }

    public void showBanner(String message, int textColor) {
        mainHandler.post(() -> {
            mainHandler.removeCallbacks(hideBannerRunnable);
            tvEventBanner.animate().cancel();
            tvEventBanner.setText(message);
            tvEventBanner.setTextColor(textColor);
            tvEventBanner.setAlpha(0f);
            tvEventBanner.setVisibility(View.VISIBLE);
            tvEventBanner.animate().alpha(1f).setDuration(180).start();
            mainHandler.postDelayed(hideBannerRunnable, 2300);
        });
    }

    public void updateSoundLabel(boolean muted) {
        mainHandler.post(() -> btnSound.setText(muted ? "Sound: OFF" : "Sound: ON"));
    }

    public void showVictory(int winnerIndex) {
        mainHandler.post(() -> {
            tvWinnerTitle.setText("PLAYER " + (winnerIndex + 1) + " WINS!");
            tvWinnerTitle.setTextColor(winnerIndex == 0
                    ? Color.parseColor("#4CC9F0")
                    : Color.parseColor("#FFD166"));
            victoryOverlay.setAlpha(0f);
            victoryOverlay.setVisibility(View.VISIBLE);
            victoryOverlay.animate().alpha(1f).setDuration(300).start();

            ivTrophy.setScaleX(0.4f);
            ivTrophy.setScaleY(0.4f);
            ivTrophy.animate()
                    .scaleX(1.0f)
                    .scaleY(1.0f)
                    .setDuration(550)
                    .setInterpolator(new OvershootInterpolator())
                    .start();

            if (trophyAnimator != null) {
                trophyAnimator.cancel();
            }
            trophyAnimator = ObjectAnimator.ofPropertyValuesHolder(
                    ivTrophy,
                    PropertyValuesHolder.ofFloat(View.TRANSLATION_Y, 0f, -14f, 0f));
            trophyAnimator.setDuration(1400);
            trophyAnimator.setRepeatCount(ValueAnimator.INFINITE);
            trophyAnimator.start();
        });
    }

    public void hideVictory() {
        mainHandler.post(() -> {
            if (trophyAnimator != null) {
                trophyAnimator.cancel();
                trophyAnimator = null;
            }
            victoryOverlay.setVisibility(View.GONE);
        });
    }

    private void refreshRollButton() {
        boolean enabled = isBoardAnchored && isTurnReady;
        btnRollDice.setEnabled(enabled);
        btnRollDice.setAlpha(enabled ? 1.0f : 0.48f);
    }
}
