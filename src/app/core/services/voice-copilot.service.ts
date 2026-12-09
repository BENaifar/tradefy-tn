import { Injectable, NgZone } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable, BehaviorSubject, Subject, of } from 'rxjs';
import { catchError, map } from 'rxjs/operators';
import { environment } from '../../../environments/environment';
import { ApiResponse } from '../models/learning.model';
import { VoiceCopilotResponse, SimulatorCoachRequest, SimulatorCoachResponse, HighlightStep } from '../models/voice-copilot.model';

declare global {
  interface Window {
    SpeechRecognition: any;
    webkitSpeechRecognition: any;
  }
}

@Injectable({
  providedIn: 'root'
})
export class VoiceCopilotService {
  private readonly apiUrl = `${environment.apiUrl}/learning/me/voice-copilot`;

  private recognition: any = null;
  private isListeningSubject = new BehaviorSubject<boolean>(false);
  public isListening$ = this.isListeningSubject.asObservable();

  private isSpeakingSubject = new BehaviorSubject<boolean>(false);
  public isSpeaking$ = this.isSpeakingSubject.asObservable();

  private liveTranscriptSubject = new BehaviorSubject<string>('');
  public liveTranscript$ = this.liveTranscriptSubject.asObservable();

  private micErrorSubject = new Subject<string>();
  public micError$ = this.micErrorSubject.asObservable();

  private preferredVoice: SpeechSynthesisVoice | null = null;

  constructor(
    private http: HttpClient,
    private ngZone: NgZone
  ) {
    this.initSpeechSynthesis();
  }

  // --- 1. INITIALISATION DE LA SYNTHÈSE VOCALE (TTS) ---
  private initSpeechSynthesis(): void {
    if (typeof window !== 'undefined' && 'speechSynthesis' in window) {
      const updateVoices = () => {
        const voices = window.speechSynthesis.getVoices();
        // Prefer a natural-sounding English voice (en-US first, then any English voice)
        this.preferredVoice =
          voices.find(v => v.lang.startsWith('en-US') && (v.name.includes('Google') || v.name.includes('Natural') || v.name.includes('Neural'))) ||
          voices.find(v => v.lang.startsWith('en') && (v.name.includes('Google') || v.name.includes('Natural') || v.name.includes('Neural'))) ||
          voices.find(v => v.lang.startsWith('en-US')) ||
          voices.find(v => v.lang.startsWith('en')) ||
          null;
      };

      updateVoices();
      if (window.speechSynthesis.onvoiceschanged !== undefined) {
        window.speechSynthesis.onvoiceschanged = updateVoices;
      }
    }
  }

  // --- 2. GESTION DU SPEECH-TO-TEXT (STT) ---
  public isSpeechRecognitionSupported(): boolean {
    return typeof window !== 'undefined' && !!(window.SpeechRecognition || window.webkitSpeechRecognition);
  }

  public startListening(onFinalResult?: (transcript: string) => void, onError?: (msg: string) => void): void {
    if (!this.isSpeechRecognitionSupported()) {
      const msg = 'Speech recognition is not supported in this browser. Please use Google Chrome or Microsoft Edge, or type your question.';
      this.micErrorSubject.next(msg);
      if (onError) onError(msg);
      return;
    }

    if (this.isListeningSubject.value) {
      this.stopListening();
    }

    const SpeechRecognitionClass = window.SpeechRecognition || window.webkitSpeechRecognition;
    this.recognition = new SpeechRecognitionClass();
    this.recognition.lang = 'en-US';
    this.recognition.continuous = false;
    this.recognition.interimResults = true;

    this.recognition.onstart = () => {
      this.ngZone.run(() => {
        this.isListeningSubject.next(true);
        this.liveTranscriptSubject.next('');
      });
    };

    this.recognition.onresult = (event: any) => {
      this.ngZone.run(() => {
        let interim = '';
        let final = '';

        for (let i = event.resultIndex; i < event.results.length; ++i) {
          if (event.results[i].isFinal) {
            final += event.results[i][0].transcript;
          } else {
            interim += event.results[i][0].transcript;
          }
        }

        const currentText = final || interim;
        this.liveTranscriptSubject.next(currentText);

        if (final && onFinalResult) {
          onFinalResult(final.trim());
        }
      });
    };

    this.recognition.onerror = (event: any) => {
      const code = String(event?.error || 'unknown');
      const friendly = code === 'not-allowed' || code === 'service-not-allowed'
        ? 'Microphone permission denied. Allow microphone access in your browser settings, then try again.'
        : code === 'audio-capture'
          ? 'No microphone detected, or the microphone is being used by another application.'
          : code === 'no-speech'
            ? 'No speech detected. Move closer to the microphone or type your question.'
            : code === 'network'
              ? 'The browser speech service is unavailable offline. Please type your question.'
              : code === 'aborted'
                ? ''
                : `Microphone error (${code}). You can use the text field instead.`;
      this.ngZone.run(() => {
        this.isListeningSubject.next(false);
        if (friendly) {
          this.micErrorSubject.next(friendly);
          if (onError) onError(friendly);
        }
      });
    };

    this.recognition.onend = () => {
      this.ngZone.run(() => {
        this.isListeningSubject.next(false);
      });
    };

    try {
      this.recognition.start();
    } catch (err) {
      const msg = 'Unable to start the microphone. Please check your browser permissions.';
      this.isListeningSubject.next(false);
      this.micErrorSubject.next(msg);
      if (onError) onError(msg);
    }
  }

  public stopListening(): void {
    if (this.recognition) {
      try {
        this.recognition.stop();
      } catch (e) {}
      this.recognition = null;
    }
    this.isListeningSubject.next(false);
  }

  // --- 3. GESTION DU TEXT-TO-SPEECH (TTS) ---
  public speak(text: string, onEnded?: () => void): void {
    if (typeof window === 'undefined' || !('speechSynthesis' in window)) {
      if (onEnded) onEnded();
      return;
    }

    window.speechSynthesis.cancel(); // Arrêter toute voix en cours

    if (!text || !text.trim()) {
      if (onEnded) onEnded();
      return;
    }

    // Nettoyer les balises Markdown éventuelles pour la lecture vocale
    const cleanText = text.replace(/[*_#`]/g, '').trim();

    const utterance = new SpeechSynthesisUtterance(cleanText);
    utterance.lang = 'en-US';
    utterance.rate = 1.05; // Rythme naturel et énergique
    utterance.pitch = 1.0;

    if (this.preferredVoice) {
      utterance.voice = this.preferredVoice;
    }

    utterance.onstart = () => {
      this.ngZone.run(() => {
        this.isSpeakingSubject.next(true);
      });
    };

    utterance.onend = () => {
      this.ngZone.run(() => {
        this.isSpeakingSubject.next(false);
        if (onEnded) onEnded();
      });
    };

    utterance.onerror = () => {
      this.ngZone.run(() => {
        this.isSpeakingSubject.next(false);
        if (onEnded) onEnded();
      });
    };

    window.speechSynthesis.speak(utterance);
  }

  public stopSpeaking(): void {
    if (typeof window !== 'undefined' && 'speechSynthesis' in window) {
      window.speechSynthesis.cancel();
      this.isSpeakingSubject.next(false);
    }
  }

  // --- 4. APPEL BACKEND INTELLIGENT (AVEC FALLBACK INSTANTANÉ DE SÉCURITÉ DÉMO) ---
  public askVoiceCopilot(prompt: string): Observable<ApiResponse<VoiceCopilotResponse>> {
    return this.http.post<ApiResponse<any>>(this.apiUrl, { message: prompt }).pipe(
      map(res => {
        const raw = res?.data;
        if (!raw) {
          return res as ApiResponse<VoiceCopilotResponse>;
        }
        const normalized: VoiceCopilotResponse = {
          spokenResponse: raw.spokenResponse ?? raw.spoken_response ?? '',
          displayText: raw.displayText ?? raw.display_text ?? '',
          hasChart: raw.hasChart ?? raw.has_chart ?? false,
          chartConfig: raw.chartConfig ?? raw.chart_config,
          detectedIntent: raw.detectedIntent ?? raw.detected_intent ?? raw.intent,
          fallbackUsed: raw.fallbackUsed ?? raw.fallback_used ?? false,
          aiMode: raw.aiMode ?? raw.ai_mode ?? 'GEMINI_LIVE'
        };
        return {
          ...res,
          data: normalized
        };
      }),
      catchError(err => {
        console.warn('Backend call failed, using client fallback for demo:', err);
        const fallback = this.getClientFallback(prompt);
        return of({
          success: true,
          message: 'Local fallback mode enabled (backend unavailable)',
          data: {
            ...fallback,
            fallbackUsed: true,
            aiMode: 'CLIENT_FALLBACK'
          }
        });
      })
    );
  }

  private getClientFallback(prompt: string): VoiceCopilotResponse {
    const p = prompt.toLowerCase();
    if (p.includes('portefeuille') || p.includes('portfolio') || p.includes('diversif') || p.includes('actif') || p.includes('asset') || p.includes('allocation')) {
      return {
        spokenResponse: "Here is the current allocation of your assets. Your diversification is well balanced, with 42% in Tech and 28% in Forex.",
        displayText: "Overall breakdown of committed capital by asset class. Excellent sector resilience with a stabilised Sharpe ratio.",
        hasChart: true,
        chartConfig: {
          type: 'doughnut',
          title: 'Asset Allocation & Diversification',
          labels: ['Tech & US Equities', 'Forex (EUR/USD, GBP)', 'Commodities & Gold', 'Indices (CAC40, S&P)', 'Cash & Liquidity'],
          datasets: [{
            label: 'Percentage (%)',
            data: [42, 28, 14, 10, 6],
            backgroundColor: ['#4ade80', '#c7cbd1', '#f59e0b', '#e2e8f0', '#64748b']
          }]
        },
        detectedIntent: 'PORTFOLIO_DIVERSIFICATION'
      };
    } else if (p.includes('competence') || p.includes('compétence') || p.includes('skill') || p.includes('score') || p.includes('maitrise') || p.includes('maîtrise') || p.includes('master')) {
      return {
        spokenResponse: "Your overall trading score stands at 78%. Your mastery of psychology and money management is above average — great work.",
        displayText: "Analytics radar of your 5 skill pillars. Your discipline ratio reaches 85/100, sharply reducing the risk of overtrading.",
        hasChart: true,
        chartConfig: {
          type: 'bar',
          title: 'TradeX Skills Matrix (Score / 100)',
          labels: ['Risk Management', 'Technical Analysis', 'Discipline & Stop-Loss', 'Market Psychology', 'Fast Execution'],
          datasets: [{
            label: 'Current Score',
            data: [82, 74, 91, 85, 68],
            backgroundColor: ['#4ade80', '#c7cbd1', '#4ade80', '#4ade80', '#f59e0b']
          }]
        },
        detectedIntent: 'SKILL_EVALUATION'
      };
    } else {
      return {
        spokenResponse: "Risk analysis complete. Your Max Drawdown is under control at 4.2%, well below the critical threshold of 8%.",
        displayText: "Evolution of net risk and cumulative Drawdown over your recent sessions. Your profile shows excellent Stop-Loss consistency.",
        hasChart: true,
        chartConfig: {
          type: 'line',
          title: 'Drawdown and Risk Exposure Over Time (%)',
          labels: ['Week 1', 'Week 2', 'Week 3', 'Week 4', 'Week 5', 'Week 6'],
          datasets: [
            {
              label: 'Actual Drawdown (%)',
              data: [1.8, 2.5, 4.2, 3.1, 2.8, 2.1],
              borderColor: '#10b981',
              backgroundColor: 'rgba(16, 185, 129, 0.1)',
              fill: true,
              tension: 0.4
            },
            {
              label: 'Critical Tolerance Threshold (%)',
              data: [8.0, 8.0, 8.0, 8.0, 8.0, 8.0],
              borderColor: '#ef4444',
              backgroundColor: 'transparent',
              borderWidth: 1.5,
              tension: 0
            }
          ]
        },
        detectedIntent: 'RISK_DRAWDOWN_ANALYSIS'
      };
    }
  }

  // --- 5. COACH IA VOCAL ET VISUEL DU SIMULATEUR ---
  public askSimulatorCoach(req: SimulatorCoachRequest): Observable<ApiResponse<SimulatorCoachResponse>> {
    const simApiUrl = `${environment.apiUrl}/learning/me/voice-copilot/simulator`;
    return this.http.post<ApiResponse<SimulatorCoachResponse>>(simApiUrl, req).pipe(
      catchError(err => {
        console.warn('Backend /simulator call failed, using client fallback:', err);
        const fb = this.getClientSimulatorFallback(req);
        return of({
          success: true,
          message: 'Simulator Coach IA (local fallback mode)',
          data: {
            ...fb,
            fallback_used: true,
            is_demo_mode: true,
            ai_mode: 'CLIENT_FALLBACK'
          }
        });
      })
    );
  }

  private getClientSimulatorFallback(req: SimulatorCoachRequest): SimulatorCoachResponse {
    const action = req.action || 'BRIEFING';
    const step = req.stepIndex || 1;
    const total = req.totalSteps || 3;
    const asset = req.asset || 'EUR/USD';
    const priceStr = (req.currentPrice || 1.0850).toFixed(4);

    if (action === 'EXPLAIN_CHART') {
      if (step === 1) {
        return {
          spoken_response: "Look at the chart. At the top, the dotted amber line marks the major resistance. The red candle shows a pronounced upper wick, signalling a rejection at the wall of sellers.",
          display_text: "Chart Explanation (Step 1):\n• Amber line: Major resistance being tested by price.\n• Upper wick: An upward attempt immediately rejected by sellers.\n• Simulated volume: Selling pressure concentrated below the level.",
          action: 'EXPLAIN_CHART',
          highlight_sequence: [
            { target: 'RESISTANCE', label: 'Major resistance', durationMs: 4000 },
            { target: 'REJECTION', label: 'Seller rejection wick', durationMs: 4500 },
            { target: 'CURRENT_PRICE', label: 'Last simulated price', durationMs: 3500 }
          ],
          is_demo_mode: true
        };
      } else if (step === 2) {
        return {
          spoken_response: "Look at the large green impulse candle: it clearly breaks through the resistance with volume three times higher. The following candles ease back gently: this is the pullback now testing the former level.",
          display_text: "Chart Explanation (Step 2):\n• Green candle (Breakout): Close above the resistance with a surge in simulated volume (x3.2).\n• Orderly pullback: Healthy technical retest towards " + priceStr + ".\n• Polarity: The former resistance is now a potential support.",
          action: 'EXPLAIN_CHART',
          highlight_sequence: [
            { target: 'BREAKOUT', label: 'Breakout Candle (Vol x3.2)', durationMs: 4500 },
            { target: 'RESISTANCE', label: 'Former Resistance broken', durationMs: 3500 },
            { target: 'PULLBACK', label: 'Orderly Pullback & Retest', durationMs: 4500 },
            { target: 'CURRENT_PRICE', label: 'Last simulated price', durationMs: 3500 }
          ],
          is_demo_mode: true
        };
      } else {
        return {
          spoken_response: "The market continued its impulse up to the target. Notice the shrinking candle bodies, showing that buying momentum is running out of steam.",
          display_text: "Chart Explanation (Step 3):\n• Target level reached at " + priceStr + ".\n• Buying pressure weakening before consolidation.",
          action: 'EXPLAIN_CHART',
          highlight_sequence: [
            { target: 'CURRENT_PRICE', label: 'Target Level Reached', durationMs: 5000 }
          ],
          is_demo_mode: true
        };
      }
    } else if (action === 'ASK') {
      const q = (req.userQuestion || '')
        .toLowerCase()
        .normalize('NFD')
        .replace(/[̀-ͯ]/g, '');

      // 1. CARNET D'ORDRES / SPREAD / SLIPPAGE (avant "ordre" pour éviter les collisions avec "carnet d'ordres")
      if (q.includes('carnet') || q.includes('order book') || q.includes('orderbook') || q.includes('spread') || q.includes('slippage') || /\b(bid|ask)\b/.test(q) || q.includes('liquid')) {
        return {
          spoken_response: "The order book matches buyers on the Bid with sellers on the Ask. The spread is the gap between these two best prices, and a shallow order book causes slippage.",
          display_text: "L2 Order Book Microstructure:\n• Spread = Best Ask − Best Bid.\n• Slippage: the shift in average price when a large market order consumes several successive levels.",
          action: 'ASK',
          highlight_sequence: [{ target: 'CURRENT_PRICE', label: 'Liquidity & Spread', durationMs: 4000 }],
          is_demo_mode: true
        };

      // 2. DÉFINITION : C'EST QUOI UN ORDRE DE TRADING ?
      } else if (q.includes('type d\'ordre') || q.includes('ordre au marche') || /\b(ordre|ordres)\b/.test(q) || q.includes('order type') || q.includes('market order') || /\b(order|orders)\b/.test(q)) {
        return {
          spoken_response: "A trading order is an instruction sent to the market to buy or sell an asset. There are two main types: the market order, executed immediately at the available price, and the limit order, which waits for the price to reach your target. You need to choose which order to place for this step.",
          display_text: "Core Concept — What Is a Trading Order?\n\n1. Market Order: Immediate execution at the best available price. Fast, but subject to the spread.\n2. Limit Order: Buy or sell at a price agreed in advance. Ideal for entering on a pullback.\n3. Stop-Loss Order: Automatic protection that closes the position if the setup is invalidated.\n4. Take-Profit Order: Automatically banks your gains at the theoretical target.",
          action: 'ASK',
          highlight_sequence: [{ target: 'CURRENT_PRICE', label: 'Placing an Order', durationMs: 4000 }],
          is_demo_mode: true
        };

      // 3. EXPLICATION DE LA QUESTION : QUE FAIRE / AIDE AU CHOIX
      } else if (q.includes('question') || q.includes('que faire') || q.includes('fais quoi') || q.includes('dois-je faire') || q.includes('aide') || q.includes('decision') || q.includes('choisir') || q.includes('explique')
        || q.includes('what should') || q.includes('what do i') || q.includes('help') || q.includes('choose') || q.includes('explain')) {
        if (step === 1) {
          return {
            spoken_response: "At step 1, the market is testing resistance with a high rejection wick. Your mission is to assess the risk: either wait for a clean breakout confirmed by volume, or sell the rejection with a tight Stop-Loss above the wick. Buying straight away under the ceiling is the classic beginner's mistake.",
            display_text: "Coach Strategy Guide — What Should You Do at Step 1?\n\n• Market Situation: The price of " + asset + " approached the resistance, but sellers immediately rejected the attempt (visible upper wick).\n• The Trap to Avoid: Buying out of FOMO right under a wall of sellers without a confirmed breakout.\n• Your Decision: Choose from the options either to wait for the breakout to be validated with a pending order, or to trade a pullback with strict Stop-Loss protection.",
            action: 'ASK',
            highlight_sequence: [
              { target: 'RESISTANCE', label: 'Key Resistance to watch', durationMs: 4000 },
              { target: 'CURRENT_PRICE', label: 'Decision dilemma', durationMs: 3500 }
            ],
            is_demo_mode: true
          };
        } else if (step === 2) {
          return {
            spoken_response: "At step 2, the resistance was broken on strong volume, and price is now pulling back. Your mission is to take advantage of this retest: place a buy limit order on the former resistance, now support, to target the objective with an excellent reward-to-risk ratio.",
            display_text: "Coach Strategy Guide — What Should You Do at Step 2?\n\n• Market Situation: The resistance breakout was confirmed with volume x3.2. Price is now retracing towards " + priceStr + " (healthy pullback).\n• The Opportunity: Following the polarity principle, the former resistance now acts as buying support.\n• Your Decision: Place a buy limit order or confirm the entry with a Stop-Loss a few pips below the former level to capture the continuation higher.",
            action: 'ASK',
            highlight_sequence: [
              { target: 'PULLBACK', label: 'Pullback Opportunity', durationMs: 4500 },
              { target: 'RESISTANCE', label: 'Polarity Support', durationMs: 3500 }
            ],
            is_demo_mode: true
          };
        } else {
          return {
            spoken_response: "At step 3, the technical target has been reached and liquidity is thinning. Your mission is to secure your gains: either close the position to bank your profits, or raise your Stop-Loss to lock in the gain risk-free.",
            display_text: "Coach Strategy Guide — What Should You Do at Step 3?\n\n• Market Situation: The theoretical Take-Profit has been reached at " + priceStr + ". Volumes are fading.\n• Your Decision: Choose between taking full profits to consolidate your capital, or protecting your gains with a trailing Stop.",
            action: 'ASK',
            highlight_sequence: [
              { target: 'CURRENT_PRICE', label: 'Taking Profits', durationMs: 4000 }
            ],
            is_demo_mode: true
          };
        }

      // 3. ORDRE LIMITE
      } else if (q.includes('limite') || q.includes('limit')) {
        return {
          spoken_response: "A limit order lets you set the exact price at which you are willing to enter. It will only execute if the market reaches or improves on your price, which is perfect for entering on a pullback without overpaying.",
          display_text: "Learning Concept — The Limit Order:\n• Buy Limit Order: Placed below the current price to buy cheaper during a dip or retest.\n• Advantage: Full control over the execution price.\n• Drawback: Risk of not being filled if price rebounds before reaching your level.",
          action: 'ASK',
          highlight_sequence: [{ target: 'CURRENT_PRICE', label: 'Limit Order', durationMs: 4000 }],
          is_demo_mode: true
        };

      // 4. POSITION LONGUE (ACHAT) VS COURTE (VENTE / SHORT)
      } else if (q.includes('short') || q.includes('long') || q.includes('achat') || q.includes('vente') || q.includes('découvert') || q.includes('decouvert') || q.includes('buy') || q.includes('sell')) {
        return {
          spoken_response: "Going Long means buying, betting that the price will rise. Going Short, or short selling, means selling an asset to buy it back lower and profit from a decline.",
          display_text: "Learning Concept — Long vs Short:\n• Long (Buyer): You buy low to sell higher. Profit = Exit price - Entry price.\n• Short (Short seller): You borrow and sell high to buy back cheaper. Profit = Entry price - Exit price.",
          action: 'ASK',
          highlight_sequence: [{ target: 'CURRENT_PRICE', label: 'Long / Short Direction', durationMs: 4000 }],
          is_demo_mode: true
        };

      // 5. PULLBACK & RETEST
      } else if (q.includes('pullback') || q.includes('retrait') || q.includes('retest')) {
        return {
          spoken_response: "A pullback is a temporary move of price back towards a recently broken level. It confirms whether former sellers have turned into buyers and offers an entry point with an optimal risk-reward ratio.",
          display_text: "Learning Concept — The Pullback:\nAfter a resistance breakout, price retraces to test that level. If price rebounds on low selling volume, the breakout is validated and the risk/reward ratio becomes optimal.",
          action: 'ASK',
          highlight_sequence: [{ target: 'PULLBACK', label: 'Pullback Zone', durationMs: 4500 }],
          is_demo_mode: true
        };

      // 6. RÉSISTANCE & SUPPORT
      } else if (q.includes('résistance') || q.includes('resistance')) {
        return {
          spoken_response: "A resistance is a price zone where supply exceeds demand. Buyers hesitate and sellers take profits, which caps the rise.",
          display_text: "Learning Concept — Resistance:\nA technical ceiling where selling pressure halts the advance. A breakout is only reliable when it comes with a strong surge in volume.",
          action: 'ASK',
          highlight_sequence: [{ target: 'RESISTANCE', label: 'Resistance Line', durationMs: 4500 }],
          is_demo_mode: true
        };
      } else if (q.includes('support') || q.includes('plancher') || q.includes('floor')) {
        return {
          spoken_response: "A support is a technical floor where demand exceeds supply. It is a buying zone where institutional players defend the price to stop the decline.",
          display_text: "Learning Concept — Technical Support:\nA psychological price zone where the influx of buyers outweighs sell orders, triggering a rebound or a bullish consolidation.",
          action: 'ASK',
          highlight_sequence: [{ target: 'SUPPORT', label: 'Support Line', durationMs: 4500 }],
          is_demo_mode: true
        };

      // 7. STOP-LOSS & RISK MANAGEMENT
      } else if (q.includes('stop') || q.includes('perte') || q.includes('risque') || q.includes('sl') || q.includes('loss') || q.includes('risk')) {
        return {
          spoken_response: "The Stop-Loss is your life insurance. If a breakout turns out to be false, it automatically closes your position to protect your capital.",
          display_text: "Risk Rule — The Stop-Loss:\nIt should be placed beyond a technical level that invalidates the setup (e.g. below support), making sure you never risk more than 1% to 2% of your capital.",
          action: 'ASK',
          highlight_sequence: [{ target: 'SUPPORT', label: 'Support & Protection Level', durationMs: 4500 }],
          is_demo_mode: true
        };

      // 8. TAKE-PROFIT & RATIO RISK/REWARD
      } else if (q.includes('profit') || q.includes('take') || q.includes('cible') || q.includes('target') || q.includes('tp') || q.includes('ratio')) {
        return {
          spoken_response: "The Take-Profit is the order that secures your gains when price reaches your theoretical target. A good trade always aims for a reward-to-risk ratio above two, meaning you aim to gain twice what you risk losing.",
          display_text: "Learning Concept — Take-Profit & Risk/Reward Ratio:\n• Take-Profit: Automatic close in profit.\n• Risk/Reward Ratio: R = Potential Gain / Stop-Loss Risk. Aim for at least 1:2 to ensure a positive expected value.",
          action: 'ASK',
          highlight_sequence: [{ target: 'CURRENT_PRICE', label: 'Take-Profit Target', durationMs: 4000 }],
          is_demo_mode: true
        };

      // 9. DRAWDOWN & CAPITAL
      } else if (q.includes('drawdown') || q.includes('capital') || q.includes('perte max') || q.includes('max loss')) {
        return {
          spoken_response: "Drawdown measures the temporary loss your portfolio suffers relative to its highest point. A good trader makes sure the drawdown never exceeds five to eight percent to avoid wiping out the account.",
          display_text: "Risk Concept — Drawdown:\nThe gap between your capital's all-time high and its current low. Strict Stop-Loss management is the only way to keep drawdown low and steady.",
          action: 'ASK',
          highlight_sequence: [{ target: 'CURRENT_PRICE', label: 'Drawdown Indicator', durationMs: 4000 }],
          is_demo_mode: true
        };

      // 10. EFFET DE LEVIER & MARGE
      } else if (q.includes('levier') || q.includes('marge') || q.includes('lot') || q.includes('leverage') || q.includes('margin')) {
        return {
          spoken_response: "Leverage lets you increase the size of your trade beyond your actual capital. Used carefully, it optimises your exposure, but excessive leverage is the number one cause of liquidations in trading.",
          display_text: "Core Concept — Leverage & Required Margin:\nLeverage multiplies your gains proportionally, but your losses too. On a training trading floor, moderate leverage (below 1:10) is preferred to give price room to breathe.",
          action: 'ASK',
          highlight_sequence: [{ target: 'CURRENT_PRICE', label: 'Leverage Management', durationMs: 4000 }],
          is_demo_mode: true
        };

      // 11. CASSURE (BREAKOUT)
      } else if (q.includes('cassure') || q.includes('breakout') || q.includes('franchissement') || q.includes('break')) {
        return {
          spoken_response: "A breakout happens when a candle forcefully crosses a resistance or support and closes beyond it. To be confirmed, it must come with unusually high volume, often two or three times normal.",
          display_text: "Learning Concept — The Breakout:\n• Validation: A clean close beyond the level + a surge in volume.\n• False Breakout (Trap): Price temporarily exceeds the level but falls back before the close, leaving an upper wick.",
          action: 'ASK',
          highlight_sequence: [{ target: 'BREAKOUT', label: 'Breakout Candle', durationMs: 4500 }],
          is_demo_mode: true
        };

      // 12. DÉFAUT
      } else {
        return {
          spoken_response: "On this " + asset + " setup at " + priceStr + ", the market calls for method. Your question is about weighing risk. Watch how the candles react at the key level, and never enter without a protective Stop-Loss order.",
          display_text: "Coach IA Analysis — Situation on " + asset + ":\n\n• Simulated price: " + priceStr + " (Step " + step + ").\n• Analysis Method: Avoid impulsive decisions. First identify whether price is at a key level (support or resistance), check the trend of the EMA 20 and EMA 50 moving averages, then define your invalidation point (Stop-Loss) before confirming your order choice below.",
          action: 'ASK',
          highlight_sequence: [{ target: 'CURRENT_PRICE', label: 'Observation Point', durationMs: 4000 }],
          is_demo_mode: true
        };
      }
    } else {
      // BRIEFING
      if (step === 1) {
        return {
          spoken_response: "Hello Trader. We are at step 1 of the session on " + asset + ". Price is testing a major resistance with a long upper wick. Take time to study the order book before taking a position.",
          display_text: "Market Briefing — Step 1/" + total + ":\nThe price of " + asset + " stands at " + priceStr + ". A key resistance zone is currently being tested. The upper wick on the candle shows active sellers. Set your risk plan before you act.",
          action: 'BRIEFING',
          highlight_sequence: [{ target: 'CURRENT_PRICE', label: 'Last simulated price', durationMs: 3500 }],
          is_demo_mode: true
        };
      } else if (step === 2) {
        return {
          spoken_response: "Step 2. The resistance has been broken on institutional buying volume. The market is now making an orderly pullback towards " + priceStr + ". Check whether the former selling level now acts as support.",
          display_text: "Market Briefing — Step 2/" + total + ":\nBreakout confirmed above the resistance with expanding volume. Price is retracing towards " + priceStr + " in a healthy technical pullback. Watch whether polarity flips.",
          action: 'BRIEFING',
          highlight_sequence: [{ target: 'PULLBACK', label: 'Pullback towards ' + priceStr, durationMs: 4000 }],
          is_demo_mode: true
        };
      } else {
        return {
          spoken_response: "Step 3. The market has reached the technical target at " + priceStr + ". A bearish divergence is starting to appear. Think about securing your gains.",
          display_text: "Market Briefing — Step " + step + "/" + total + ":\nPrice peaks at " + priceStr + " in the Take-Profit zone. Volumes are falling. Now is the time to choose between securing gains and letting the trade run.",
          action: 'BRIEFING',
          highlight_sequence: [{ target: 'CURRENT_PRICE', label: 'Target Reached', durationMs: 4500 }],
          is_demo_mode: true
        };
      }
    }
  }
}