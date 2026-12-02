package com.arsnakeladder.app.audio;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Generates and plays lightweight synthesized PCM sound effects for dice rolls,
 * player steps, ladders, snakes, UI taps, and victory fanfare.
 */
public class AudioManager {

    private static final int SAMPLE_RATE = 22050;

    private final ExecutorService audioExecutor = Executors.newSingleThreadExecutor();
    private volatile boolean muted = false;

    private final short[] diceSound;
    private final short[] stepSound;
    private final short[] ladderSound;
    private final short[] snakeSound;
    private final short[] winSound;

    public AudioManager() {
        diceSound = synthDiceRattle();
        stepSound = synthToneSequence(new double[]{520}, 0.06, 0.28);
        ladderSound = synthToneSequence(new double[]{440, 554, 659, 880}, 0.09, 0.32);
        snakeSound = synthSlide(620, 180, 0.42, 0.32);
        winSound = synthToneSequence(new double[]{523, 659, 784, 1046}, 0.13, 0.36);
    }

    public boolean isMuted() {
        return muted;
    }

    public void setMuted(boolean muted) {
        this.muted = muted;
    }

    public boolean toggleMute() {
        muted = !muted;
        return muted;
    }

    public void playDiceRoll() {
        playSamples(diceSound);
    }

    public void playStep() {
        playSamples(stepSound);
    }

    public void playLadder() {
        playSamples(ladderSound);
    }

    public void playSnake() {
        playSamples(snakeSound);
    }

    public void playWin() {
        playSamples(winSound);
    }

    private void playSamples(final short[] samples) {
        if (muted || samples == null || samples.length == 0) {
            return;
        }
        audioExecutor.execute(() -> {
            AudioTrack track = null;
            try {
                int byteLen = samples.length * 2;
                track = new AudioTrack.Builder()
                        .setAudioAttributes(new AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_GAME)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                                .build())
                        .setAudioFormat(new AudioFormat.Builder()
                                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                .setSampleRate(SAMPLE_RATE)
                                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                                .build())
                        .setBufferSizeInBytes(byteLen)
                        .setTransferMode(AudioTrack.MODE_STATIC)
                        .build();
                track.write(samples, 0, samples.length);
                track.play();
                Thread.sleep((long) ((samples.length / (float) SAMPLE_RATE) * 1000f) + 30);
            } catch (Throwable ignored) {
            } finally {
                if (track != null) {
                    try {
                        track.stop();
                        track.release();
                    } catch (Throwable ignored) {
                    }
                }
            }
        });
    }

    public void release() {
        audioExecutor.shutdownNow();
    }

    private short[] synthToneSequence(double[] freqs, double noteDurSec, double amp) {
        int noteSamples = (int) (SAMPLE_RATE * noteDurSec);
        short[] out = new short[freqs.length * noteSamples];
        for (int n = 0; n < freqs.length; n++) {
            double f = freqs[n];
            int offset = n * noteSamples;
            for (int i = 0; i < noteSamples; i++) {
                double t = i / (double) SAMPLE_RATE;
                double env = Math.sin(Math.PI * i / noteSamples);
                double val = Math.sin(2.0 * Math.PI * f * t) * env * amp;
                out[offset + i] = (short) (val * Short.MAX_VALUE);
            }
        }
        return out;
    }

    private short[] synthSlide(double startFreq, double endFreq, double durSec, double amp) {
        int count = (int) (SAMPLE_RATE * durSec);
        short[] out = new short[count];
        double phase = 0.0;
        for (int i = 0; i < count; i++) {
            double progress = i / (double) count;
            double freq = startFreq + (endFreq - startFreq) * progress;
            phase += 2.0 * Math.PI * freq / SAMPLE_RATE;
            double env = 1.0 - progress * 0.7;
            out[i] = (short) (Math.sin(phase) * env * amp * Short.MAX_VALUE);
        }
        return out;
    }

    private short[] synthDiceRattle() {
        int count = (int) (SAMPLE_RATE * 0.28);
        short[] out = new short[count];
        for (int i = 0; i < count; i++) {
            double t = i / (double) SAMPLE_RATE;
            double pulse = (i % 900 < 240) ? 1.0 : 0.15;
            double env = (1.0 - (i / (double) count)) * pulse;
            double val = Math.sin(2.0 * Math.PI * (260 + (i % 5) * 45) * t) * env * 0.30;
            out[i] = (short) (val * Short.MAX_VALUE);
        }
        return out;
    }
}
