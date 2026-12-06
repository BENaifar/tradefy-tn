import { Injectable } from '@angular/core';

export type CoopSoundType =
  | 'PARTNER_JOIN'
  | 'MISSION_START'
  | 'DECISION_PROPOSE'
  | 'DECISION_APPROVE'
  | 'DECISION_REJECT'
  | 'STEP_CHANGE'
  | 'CAPITAL_CHANGE_POS'
  | 'CAPITAL_CHANGE_NEG'
  | 'MISSION_SUCCESS'
  | 'MISSION_FAIL'
  | 'COUNTDOWN_TICK'
  | 'COACH_ALERT';

@Injectable({
  providedIn: 'root'
})
export class CoopSoundService {
  private audioCtx: AudioContext | null = null;
  private soundEnabled = true;

  constructor() {
    const saved = localStorage.getItem('tradefy_coop_sound_muted');
    if (saved !== null) {
      this.soundEnabled = saved !== 'true';
    }
  }

  get isEnabled(): boolean {
    return this.soundEnabled;
  }

  toggleSound(): boolean {
    this.soundEnabled = !this.soundEnabled;
    try {
      localStorage.setItem('tradefy_coop_sound_muted', (!this.soundEnabled).toString());
    } catch {}
    if (this.soundEnabled) {
      this.play('DECISION_APPROVE');
    }
    return this.soundEnabled;
  }

  setSoundEnabled(enabled: boolean): void {
    this.soundEnabled = enabled;
    try {
      localStorage.setItem('tradefy_coop_sound_muted', (!this.soundEnabled).toString());
    } catch {}
  }

  private initCtx(): AudioContext | null {
    if (typeof window === 'undefined') return null;
    if (!this.audioCtx) {
      const AudioContextClass = window.AudioContext || (window as any).webkitAudioContext;
      if (AudioContextClass) {
        this.audioCtx = new AudioContextClass();
      }
    }
    if (this.audioCtx && this.audioCtx.state === 'suspended') {
      this.audioCtx.resume();
    }
    return this.audioCtx;
  }

  play(type: CoopSoundType): void {
    if (!this.soundEnabled) return;
    try {
      const ctx = this.initCtx();
      if (!ctx) return;
      const t = ctx.currentTime;

      switch (type) {
        case 'PARTNER_JOIN': {
          // Double note montante douce (C5 -> G5)
          this.tone(ctx, 523.25, t, 0.12, 'sine', 0.15);
          this.tone(ctx, 783.99, t + 0.12, 0.25, 'triangle', 0.18);
          break;
        }

        case 'MISSION_START': {
          // Fanfare gaming courte et énergique
          this.tone(ctx, 440.0, t, 0.1, 'triangle', 0.15);
          this.tone(ctx, 554.37, t + 0.1, 0.1, 'triangle', 0.18);
          this.tone(ctx, 659.25, t + 0.2, 0.15, 'triangle', 0.2);
          this.tone(ctx, 880.0, t + 0.32, 0.4, 'sine', 0.22);
          break;
        }

        case 'COUNTDOWN_TICK': {
          this.tone(ctx, 600, t, 0.06, 'sine', 0.12);
          break;
        }

        case 'DECISION_PROPOSE': {
          // Bip tactique d'envoi
          this.tone(ctx, 480, t, 0.08, 'sine', 0.14);
          this.tone(ctx, 720, t + 0.07, 0.14, 'sine', 0.16);
          break;
        }

        case 'DECISION_APPROVE': {
          // Accord de validation harmonieux (F# -> A -> C#)
          this.tone(ctx, 587.33, t, 0.1, 'sine', 0.15);
          this.tone(ctx, 739.99, t + 0.08, 0.12, 'sine', 0.18);
          this.tone(ctx, 880.0, t + 0.16, 0.28, 'triangle', 0.2);
          break;
        }

        case 'DECISION_REJECT': {
          // Double note grave d'avertissement
          this.tone(ctx, 320, t, 0.12, 'sawtooth', 0.1);
          this.tone(ctx, 240, t + 0.12, 0.22, 'sine', 0.12);
          break;
        }

        case 'STEP_CHANGE': {
          // Son de transition de niveau
          this.tone(ctx, 350, t, 0.08, 'triangle', 0.12);
          this.tone(ctx, 500, t + 0.08, 0.08, 'triangle', 0.14);
          this.tone(ctx, 700, t + 0.16, 0.2, 'sine', 0.15);
          break;
        }

        case 'CAPITAL_CHANGE_POS': {
          // Chime positif (gain PnL)
          this.tone(ctx, 659.25, t, 0.09, 'sine', 0.14);
          this.tone(ctx, 880.0, t + 0.09, 0.14, 'sine', 0.16);
          this.tone(ctx, 1046.5, t + 0.18, 0.25, 'sine', 0.18);
          break;
        }

        case 'CAPITAL_CHANGE_NEG': {
          // Son d'impact modéré (perte PnL)
          this.tone(ctx, 400, t, 0.1, 'triangle', 0.15);
          this.tone(ctx, 300, t + 0.09, 0.2, 'sine', 0.14);
          break;
        }

        case 'MISSION_SUCCESS': {
          // Victoire finale (Triomphe)
          const notes = [523.25, 659.25, 783.99, 1046.5];
          notes.forEach((freq, idx) => {
            this.tone(ctx, freq, t + idx * 0.12, 0.35, 'triangle', 0.2);
          });
          break;
        }

        case 'MISSION_FAIL': {
          // Échec mission (Descente)
          const notes = [440, 392, 349.23, 293.66];
          notes.forEach((freq, idx) => {
            this.tone(ctx, freq, t + idx * 0.14, 0.3, 'sine', 0.15);
          });
          break;
        }

        case 'COACH_ALERT': {
          // Signal subtil du Coach IA
          this.tone(ctx, 800, t, 0.06, 'sine', 0.12);
          this.tone(ctx, 1200, t + 0.06, 0.1, 'sine', 0.14);
          break;
        }
      }
    } catch {
      // Ignorer silencieusement si bloqué par la politique audio du navigateur
    }
  }

  private tone(
    ctx: AudioContext,
    freq: number,
    startTime: number,
    duration: number,
    type: OscillatorType = 'sine',
    gainVal: number = 0.15
  ): void {
    const osc = ctx.createOscillator();
    const gain = ctx.createGain();

    osc.type = type;
    osc.frequency.setValueAtTime(freq, startTime);

    gain.gain.setValueAtTime(0.001, startTime);
    gain.gain.exponentialRampToValueAtTime(gainVal, startTime + 0.02);
    gain.gain.exponentialRampToValueAtTime(0.0001, startTime + duration);

    osc.connect(gain);
    gain.connect(ctx.destination);

    osc.start(startTime);
    osc.stop(startTime + duration + 0.05);
  }
}
