/**
 * Synthesized Web Audio API sound effects matching AudioManager.java:
 * dice rattle, step blip, ladder arpeggio, snake slide, and victory fanfare.
 */

export class AudioManager {
  constructor() {
    this.ctx = null;
    this.muted = false;
  }

  #ensureContext() {
    if (this.muted) return null;
    if (!this.ctx) {
      const AudioCtx = window.AudioContext || window.webkitAudioContext;
      if (!AudioCtx) return null;
      this.ctx = new AudioCtx();
    }
    if (this.ctx.state === 'suspended') {
      this.ctx.resume().catch(() => {});
    }
    return this.ctx;
  }

  isMuted() {
    return this.muted;
  }

  toggleMute() {
    this.muted = !this.muted;
    return this.muted;
  }

  playDiceRoll() {
    const ctx = this.#ensureContext();
    if (!ctx) return;

    const now = ctx.currentTime;
    const pulses = 7;
    for (let i = 0; i < pulses; i++) {
      const start = now + i * 0.04;
      const osc = ctx.createOscillator();
      const gain = ctx.createGain();
      osc.type = 'triangle';
      osc.frequency.setValueAtTime(260 + (i % 5) * 45, start);

      const env = (1 - i / pulses) * 0.16;
      gain.gain.setValueAtTime(0.001, start);
      gain.gain.linearRampToValueAtTime(env, start + 0.008);
      gain.gain.exponentialRampToValueAtTime(0.001, start + 0.032);

      osc.connect(gain);
      gain.connect(ctx.destination);
      osc.start(start);
      osc.stop(start + 0.036);
    }
  }

  playStep() {
    this.#playToneSequence([520], 0.06, 0.18);
  }

  playLadder() {
    this.#playToneSequence([440, 554.37, 659.25, 880], 0.09, 0.22);
  }

  playSnake() {
    const ctx = this.#ensureContext();
    if (!ctx) return;

    const now = ctx.currentTime;
    const dur = 0.42;
    const osc = ctx.createOscillator();
    const gain = ctx.createGain();

    osc.type = 'sine';
    osc.frequency.setValueAtTime(620, now);
    osc.frequency.linearRampToValueAtTime(180, now + dur);

    gain.gain.setValueAtTime(0.22, now);
    gain.gain.exponentialRampToValueAtTime(0.005, now + dur);

    osc.connect(gain);
    gain.connect(ctx.destination);
    osc.start(now);
    osc.stop(now + dur + 0.02);
  }

  playWin() {
    this.#playToneSequence([523.25, 659.25, 783.99, 1046.5], 0.13, 0.25);
  }

  #playToneSequence(freqs, noteDurSec, amp) {
    const ctx = this.#ensureContext();
    if (!ctx) return;

    const now = ctx.currentTime;
    freqs.forEach((freq, idx) => {
      const start = now + idx * noteDurSec;
      const osc = ctx.createOscillator();
      const gain = ctx.createGain();
      osc.type = 'sine';
      osc.frequency.setValueAtTime(freq, start);

      gain.gain.setValueAtTime(0.001, start);
      gain.gain.linearRampToValueAtTime(amp, start + noteDurSec * 0.35);
      gain.gain.exponentialRampToValueAtTime(0.001, start + noteDurSec);

      osc.connect(gain);
      gain.connect(ctx.destination);
      osc.start(start);
      osc.stop(start + noteDurSec + 0.01);
    });
  }
}
