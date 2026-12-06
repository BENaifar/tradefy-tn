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
        // Privilégier une voix française naturelle
        this.preferredVoice =
          voices.find(v => v.lang.startsWith('fr') && (v.name.includes('Google') || v.name.includes('Natural') || v.name.includes('Neural'))) ||
          voices.find(v => v.lang.startsWith('fr')) ||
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
      const msg = 'Reconnaissance vocale non supportée sur ce navigateur. Utilisez Google Chrome ou Microsoft Edge, ou saisissez votre question au clavier.';
      this.micErrorSubject.next(msg);
      if (onError) onError(msg);
      return;
    }

    if (this.isListeningSubject.value) {
      this.stopListening();
    }

    const SpeechRecognitionClass = window.SpeechRecognition || window.webkitSpeechRecognition;
    this.recognition = new SpeechRecognitionClass();
    this.recognition.lang = 'fr-FR';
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
        ? 'Permission microphone refusée. Autorisez l\'accès au micro dans les paramètres de votre navigateur puis réessayez.'
        : code === 'audio-capture'
          ? 'Aucun microphone détecté ou micro occupé par une autre application.'
          : code === 'no-speech'
            ? 'Aucune parole détectée. Rapprochez-vous du micro ou saisissez votre question par écrit.'
            : code === 'network'
              ? 'Service vocal du navigateur indisponible hors ligne. Utilisez la saisie clavier.'
              : code === 'aborted'
                ? ''
                : `Erreur microphone (${code}). Utilisez le champ texte si besoin.`;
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
      const msg = 'Impossible de démarrer le microphone. Vérifiez les permissions du navigateur.';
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
    utterance.lang = 'fr-FR';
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
          message: 'Mode secours local activé (backend indisponible)',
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
    if (p.includes('portefeuille') || p.includes('diversif') || p.includes('actif') || p.includes('allocation')) {
      return {
        spokenResponse: "Voici l'allocation actuelle de vos actifs. Votre diversification est optimale avec 42% en Tech et 28% sur le Forex.",
        displayText: "Répartition globale du capital engagé par classe d'actifs. Excellente résilience sectorielle avec un ratio de Sharpe stabilisé.",
        hasChart: true,
        chartConfig: {
          type: 'doughnut',
          title: 'Allocation d\'Actifs & Diversification',
          labels: ['Tech & Actions US', 'Forex (EUR/USD, GBP)', 'Matières Premières & Or', 'Indices (CAC40, S&P)', 'Cash & Liquidités'],
          datasets: [{
            label: 'Pourcentage (%)',
            data: [42, 28, 14, 10, 6],
            backgroundColor: ['#4ade80', '#c7cbd1', '#f59e0b', '#e2e8f0', '#64748b']
          }]
        },
        detectedIntent: 'PORTFOLIO_DIVERSIFICATION'
      };
    } else if (p.includes('competence') || p.includes('compétence') || p.includes('score') || p.includes('maitrise') || p.includes('maîtrise')) {
      return {
        spokenResponse: "Votre score global de trading s'établit à 78%. Votre maîtrise de la psychologie et du money management surperforme la moyenne.",
        displayText: "Radar analytique de vos 5 piliers de compétences. Votre ratio de discipline atteint 85/100, réduisant drastiquement le risque d'overtrading.",
        hasChart: true,
        chartConfig: {
          type: 'bar',
          title: 'Matrice de Compétences TradeX (Score / 100)',
          labels: ['Gestion du Risque', 'Analyse Technique', 'Discipline & Stop-Loss', 'Psychologie de Marché', 'Exécution Rapide'],
          datasets: [{
            label: 'Score Actuel',
            data: [82, 74, 91, 85, 68],
            backgroundColor: ['#4ade80', '#c7cbd1', '#4ade80', '#4ade80', '#f59e0b']
          }]
        },
        detectedIntent: 'SKILL_EVALUATION'
      };
    } else {
      return {
        spokenResponse: "Analyse de risque validée. Votre Max Drawdown est maîtrisé à 4,2%, bien en dessous du seuil critique des 8%.",
        displayText: "Évolution temporelle du risque net et du Drawdown cumulé sur les dernières sessions. Votre profil démontre une excellente régularité de Stop-Loss.",
        hasChart: true,
        chartConfig: {
          type: 'line',
          title: 'Évolution du Drawdown et Exposition au Risque (%)',
          labels: ['Semaine 1', 'Semaine 2', 'Semaine 3', 'Semaine 4', 'Semaine 5', 'Semaine 6'],
          datasets: [
            {
              label: 'Drawdown Réel (%)',
              data: [1.8, 2.5, 4.2, 3.1, 2.8, 2.1],
              borderColor: '#10b981',
              backgroundColor: 'rgba(16, 185, 129, 0.1)',
              fill: true,
              tension: 0.4
            },
            {
              label: 'Seuil Critique Toléré (%)',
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
          message: 'Coach IA Simulateur (mode secours local)',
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
          spoken_response: "Observez le graphique. En haut, la ligne pointillée ambre indique la résistance majeure. La bougie rouge montre une mèche haute prononcée, signalant un rejet face au mur de vente.",
          display_text: "Explication du Graphique (Étape 1) :\n• Ligne ambre : Résistance majeure testée par les cours.\n• Mèche supérieure : Tentative haussière immédiatement rejetée par les vendeurs.\n• Volume simulé : Pression vendeuse concentrée sous le niveau.",
          action: 'EXPLAIN_CHART',
          highlight_sequence: [
            { target: 'RESISTANCE', label: 'Résistance majeure', durationMs: 4000 },
            { target: 'REJECTION', label: 'Mèche de rejet vendeur', durationMs: 4500 },
            { target: 'CURRENT_PRICE', label: 'Dernier cours simulé', durationMs: 3500 }
          ],
          is_demo_mode: true
        };
      } else if (step === 2) {
        return {
          spoken_response: "Regardez la grande bougie verte d'impulsion : elle franchit nettement la résistance avec un volume multiplié par trois. Les bougies suivantes refluent doucement : c'est le pullback en cours qui teste l'ancien niveau.",
          display_text: "Explication du Graphique (Étape 2) :\n• Bougie verte (Cassure) : Clôture au-dessus de la résistance avec explosion du volume simulé (x3.2).\n• Pullback ordonné : Retest technique sain vers " + priceStr + ".\n• Polarité : L'ancienne résistance est désormais un support potentiel.",
          action: 'EXPLAIN_CHART',
          highlight_sequence: [
            { target: 'BREAKOUT', label: 'Bougie de Cassure (Vol x3.2)', durationMs: 4500 },
            { target: 'RESISTANCE', label: 'Ancienne Résistance franchie', durationMs: 3500 },
            { target: 'PULLBACK', label: 'Pullback & Retest ordonné', durationMs: 4500 },
            { target: 'CURRENT_PRICE', label: 'Dernier cours simulé', durationMs: 3500 }
          ],
          is_demo_mode: true
        };
      } else {
        return {
          spoken_response: "Le marché a poursuivi son impulsion jusqu'à la cible. Observez la diminution de la taille des corps de bougies, indiquant un essoufflement de la dynamique acheteuse.",
          display_text: "Explication du Graphique (Étape 3) :\n• Niveau objectif atteint à " + priceStr + ".\n• Affaiblissement de la poussée acheteuse avant consolidation.",
          action: 'EXPLAIN_CHART',
          highlight_sequence: [
            { target: 'CURRENT_PRICE', label: 'Niveau Cible Atteint', durationMs: 5000 }
          ],
          is_demo_mode: true
        };
      }
    } else if (action === 'ASK') {
      const q = (req.userQuestion || '')
        .toLowerCase()
        .normalize('NFD')
        .replace(/[\u0300-\u036f]/g, '');

      // 1. CARNET D'ORDRES / SPREAD / SLIPPAGE (avant "ordre" pour éviter les collisions avec "carnet d'ordres")
      if (q.includes('carnet') || q.includes('spread') || q.includes('slippage') || /\b(bid|ask)\b/.test(q) || q.includes('liquid')) {
        return {
          spoken_response: "Le carnet d'ordres confronte les acheteurs au Bid et les vendeurs au Ask. Le spread est l'écart entre ces deux meilleurs prix, et un carnet peu profond provoque du slippage.",
          display_text: "Microstructure du Carnet L2 :\n• Spread = Meilleur Ask − Meilleur Bid.\n• Slippage : décalage de prix moyen quand un gros ordre au marché consomme plusieurs niveaux successifs.",
          action: 'ASK',
          highlight_sequence: [{ target: 'CURRENT_PRICE', label: 'Liquidité & Spread', durationMs: 4000 }],
          is_demo_mode: true
        };

      // 2. DÉFINITION : C'EST QUOI UN ORDRE DE TRADING ?
      } else if (q.includes('type d\'ordre') || q.includes('ordre au marche') || /\b(ordre|ordres)\b/.test(q)) {
        return {
          spoken_response: "Un ordre de trading est une instruction transmise au marché pour acheter ou vendre un actif. Il existe deux grands types : l'ordre au marché, exécuté immédiatement au prix disponible, et l'ordre limite, qui attend que le cours atteigne votre prix cible. Vous devez choisir quel ordre passer pour cette étape.",
          display_text: "Notion Fondamentale — Qu'est-ce qu'un Ordre de Trading ?\n\n1. Ordre au Marché : Exécution immédiate au meilleur prix disponible. Rapide mais soumis au spread.\n2. Ordre Limite : Achat ou vente à un prix convenu à l'avance. Idéal pour entrer sur un pullback.\n3. Ordre Stop-Loss : Protection automatique qui coupe la position en cas d'invalidation.\n4. Ordre Take-Profit : Encassement automatique des gains à l'objectif théorique.",
          action: 'ASK',
          highlight_sequence: [{ target: 'CURRENT_PRICE', label: 'Passage d\'Ordre', durationMs: 4000 }],
          is_demo_mode: true
        };

      // 3. EXPLICATION DE LA QUESTION : QUE FAIRE / AIDE AU CHOIX
      } else if (q.includes('question') || q.includes('que faire') || q.includes('fais quoi') || q.includes('dois-je faire') || q.includes('aide') || q.includes('decision') || q.includes('choisir') || q.includes('explique')) {
        if (step === 1) {
          return {
            spoken_response: "À cette étape 1, le marché teste la résistance avec une mèche haute de rejet. Votre mission est d'évaluer le risque : soit attendre une cassure nette avec confirmation de volume, soit vendre le rejet avec un Stop-Loss serré au-dessus de la mèche. Acheter immédiatement sous le plafond est l'erreur classique des débutants.",
            display_text: "Guide Stratégique du Coach — Que devez-vous faire à l'Étape 1 ?\n\n• Situation du Marché : Le cours de " + asset + " s'est approché de la résistance mais les vendeurs ont immédiatement rejeté la tentative (mèche supérieure visible).\n• Le Piège à éviter : Acheter par FOMO directement sous un mur de vente sans cassure confirmée.\n• Votre décision : Vous devez choisir parmi les choix proposés soit d'attendre la validation de la cassure par un ordre d'attente, soit d'arbitrer un repli avec protection Stop-Loss stricte.",
            action: 'ASK',
            highlight_sequence: [
              { target: 'RESISTANCE', label: 'Résistance Clé à observer', durationMs: 4000 },
              { target: 'CURRENT_PRICE', label: 'Dilemme de décision', durationMs: 3500 }
            ],
            is_demo_mode: true
          };
        } else if (step === 2) {
          return {
            spoken_response: "À l'étape 2, la résistance a été cassée avec un fort volume, et le cours effectue maintenant un pullback. Votre mission est d'exploiter ce retest : placer un ordre d'achat limite sur l'ancienne résistance devenue support pour viser l'objectif avec un excellent ratio gain-risque.",
            display_text: "Guide Stratégique du Coach — Que devez-vous faire à l'Étape 2 ?\n\n• Situation du Marché : La cassure de la résistance a été confirmée avec volume x3.2. Le cours retrace désormais vers " + priceStr + " (Pullback sain).\n• L'Opportunité : Selon le principe de polarité, l'ancienne résistance fait désormais office de support d'achat.\n• Votre décision : Placez un ordre d'achat limite ou confirmez l'entrée avec un Stop-Loss placé quelques pips sous l'ancien niveau pour capter la poursuite haussière.",
            action: 'ASK',
            highlight_sequence: [
              { target: 'PULLBACK', label: 'Pullback d\'Opportunité', durationMs: 4500 },
              { target: 'RESISTANCE', label: 'Support de Polarité', durationMs: 3500 }
            ],
            is_demo_mode: true
          };
        } else {
          return {
            spoken_response: "À l'étape 3, l'objectif technique est atteint et la liquidité diminue. Votre mission est de sécuriser vos gains : soit clôturer la position pour empocher vos profits, soit remonter votre Stop-Loss pour verrouiller la plus-value sans risque.",
            display_text: "Guide Stratégique du Coach — Que devez-vous faire à l'Étape 3 ?\n\n• Situation du Marché : Le Take-Profit théorique est atteint à " + priceStr + ". Les volumes s'affaiblissent.\n• Votre décision : Arbitrez entre la prise totale de bénéfices pour consolider votre capital, ou la protection des gains par un Stop suiveur.",
            action: 'ASK',
            highlight_sequence: [
              { target: 'CURRENT_PRICE', label: 'Prise de Bénéfices', durationMs: 4000 }
            ],
            is_demo_mode: true
          };
        }

      // 3. ORDRE LIMITE
      } else if (q.includes('limite') || q.includes('limit')) {
        return {
          spoken_response: "L'ordre limite vous permet de fixer le prix exact auquel vous acceptez d'entrer. Il ne s'exécutera que si le marché touche ou améliore votre prix, ce qui est parfait pour entrer sur un pullback sans surpayer.",
          display_text: "Notion Pédagogique — L'Ordre Limite (Limit Order) :\n• Ordre Achat Limite (Buy Limit) : Placé en-dessous du cours actuel pour acheter moins cher lors d'un creux ou retest.\n• Avantage : Maîtrise absolue du prix d'exécution.\n• Inconvénient : Risque de ne pas être exécuté si le cours rebondit avant votre niveau.",
          action: 'ASK',
          highlight_sequence: [{ target: 'CURRENT_PRICE', label: 'Ordre Limite', durationMs: 4000 }],
          is_demo_mode: true
        };

      // 4. POSITION LONGUE (ACHAT) VS COURTE (VENTE / SHORT)
      } else if (q.includes('short') || q.includes('long') || q.includes('achat') || q.includes('vente') || q.includes('découvert') || q.includes('decouvert')) {
        return {
          spoken_response: "Prendre une position Long signifie acheter en pariant sur une hausse du cours. Prendre une position Short ou vente à découvert signifie vendre un actif pour le racheter plus bas et générer un gain lors d'une baisse.",
          display_text: "Notion Pédagogique — Long vs Short :\n• Long (Acheteur) : Vous achetez à bas prix pour revendre plus haut. Profit = Prix de sortie - Prix d'entrée.\n• Short (Vendeur à découvert) : Vous empruntez et vendez à haut prix pour racheter moins cher. Profit = Prix d'entrée - Prix de sortie.",
          action: 'ASK',
          highlight_sequence: [{ target: 'CURRENT_PRICE', label: 'Direction Long / Short', durationMs: 4000 }],
          is_demo_mode: true
        };

      // 5. PULLBACK & RETEST
      } else if (q.includes('pullback') || q.includes('retrait') || q.includes('retest')) {
        return {
          spoken_response: "Un pullback est le retour temporaire du cours vers un niveau récemment franchi. Il confirme si les anciens vendeurs sont devenus acheteurs et offre un point d'entrée à ratio risque-rendement optimal.",
          display_text: "Notion Pédagogique — Le Pullback :\nAprès la cassure d'une résistance, le cours retrace pour tester ce niveau. Si les cours rebondissent avec de faibles volumes de vente, la cassure est validée et le ratio risque/rendement devient optimal.",
          action: 'ASK',
          highlight_sequence: [{ target: 'PULLBACK', label: 'Zone de Pullback', durationMs: 4500 }],
          is_demo_mode: true
        };

      // 6. RÉSISTANCE & SUPPORT
      } else if (q.includes('résistance') || q.includes('resistance')) {
        return {
          spoken_response: "Une résistance est une zone de prix où l'offre dépasse la demande. Les acheteurs hésitent et les vendeurs prennent leurs bénéfices, ce qui bloque la hausse.",
          display_text: "Notion Pédagogique — La Résistance :\nC'est un plafond technique où la pression vendeuse stoppe l'ascension. Une cassure n'est fiable que si elle s'accompagne d'une forte impulsion de volume.",
          action: 'ASK',
          highlight_sequence: [{ target: 'RESISTANCE', label: 'Ligne de Résistance', durationMs: 4500 }],
          is_demo_mode: true
        };
      } else if (q.includes('support') || q.includes('plancher')) {
        return {
          spoken_response: "Un support est un plancher technique où la demande dépasse l'offre. C'est une zone d'achat où les intervenants institutionnels défendent le cours pour stopper la baisse.",
          display_text: "Notion Pédagogique — Le Support Technique :\nZone de prix psychologique où l'afflux d'acheteurs dépasse les ordres de vente, provoquant un rebond ou une consolidation haussière.",
          action: 'ASK',
          highlight_sequence: [{ target: 'SUPPORT', label: 'Ligne de Support', durationMs: 4500 }],
          is_demo_mode: true
        };

      // 7. STOP-LOSS & RISK MANAGEMENT
      } else if (q.includes('stop') || q.includes('perte') || q.includes('risque') || q.includes('sl')) {
        return {
          spoken_response: "Le Stop-Loss est votre assurance vie. En cas de fausse cassure, il coupe automatiquement votre position pour protéger votre capital.",
          display_text: "Règle de Risque — Le Stop-Loss :\nIl doit être positionné sous un niveau technique invalidant le scénario (ex: sous le support), en veillant à ne jamais risquer plus de 1% à 2% du capital.",
          action: 'ASK',
          highlight_sequence: [{ target: 'SUPPORT', label: 'Support & Seuil de Protection', durationMs: 4500 }],
          is_demo_mode: true
        };

      // 8. TAKE-PROFIT & RATIO RISK/REWARD
      } else if (q.includes('profit') || q.includes('take') || q.includes('cible') || q.includes('tp') || q.includes('ratio')) {
        return {
          spoken_response: "Le Take-Profit est l'ordre qui sécurise vos gains lorsque le cours atteint votre objectif théorique. Un bon trade vise toujours un ratio gain sur risque supérieur à deux, c'est-à-dire gagner deux fois ce que l'on risque de perdre.",
          display_text: "Notion Pédagogique — Take-Profit & Ratio Risk/Reward :\n• Take-Profit : Clôture automatique avec profit.\n• Ratio Risk/Reward : R = Gain Potentiel / Risque Stop-Loss. Viser au minimum 1:2 pour garantir une espérance mathématique positive.",
          action: 'ASK',
          highlight_sequence: [{ target: 'CURRENT_PRICE', label: 'Objectif Take-Profit', durationMs: 4000 }],
          is_demo_mode: true
        };

      // 9. DRAWDOWN & CAPITAL
      } else if (q.includes('drawdown') || q.includes('capital') || q.includes('perte max')) {
        return {
          spoken_response: "Le Drawdown mesure la perte temporaire subie par votre portefeuille par rapport à son point le plus haut. Un bon trader s'assure que son drawdown ne dépasse jamais cinq à huit pour cent pour éviter la destruction de compte.",
          display_text: "Notion de Risque — Le Drawdown :\nC'est l'écart entre le sommet historique de votre capital et le creux actuel. Une gestion stricte du Stop-Loss est la seule méthode pour garantir un drawdown faible et régulier.",
          action: 'ASK',
          highlight_sequence: [{ target: 'CURRENT_PRICE', label: 'Indicateur Drawdown', durationMs: 4000 }],
          is_demo_mode: true
        };

      // 10. EFFET DE LEVIER & MARGE
      } else if (q.includes('levier') || q.includes('marge') || q.includes('lot')) {
        return {
          spoken_response: "L'effet de levier permet d'amplifier la taille de votre transaction au-delà de votre capital réel. Utilisé avec prudence, il optimise l'engagement, mais un levier excessif est la cause numéro un des liquidations en trading.",
          display_text: "Notion Fondamentale — Effet de Levier & Marge Requise :\nLe levier multiplie proportionnellement vos gains mais aussi vos pertes. En salle de marché pédagogique, on privilégie un levier modéré (inférieur à 1:10) pour laisser respirer le cours.",
          action: 'ASK',
          highlight_sequence: [{ target: 'CURRENT_PRICE', label: 'Gestion du Levier', durationMs: 4000 }],
          is_demo_mode: true
        };

      // 11. CASSURE (BREAKOUT)
      } else if (q.includes('cassure') || q.includes('breakout') || q.includes('franchissement')) {
        return {
          spoken_response: "Une cassure se produit lorsqu'une bougie traverse avec force une résistance ou un support et clôture au-delà. Pour être confirmée, elle doit être accompagnée d'un volume inhabituellement élevé, souvent multiplié par deux ou trois.",
          display_text: "Notion Pédagogique — La Cassure (Breakout) :\n• Validation : Clôture nette au-delà du niveau + explosion des volumes.\n• Faux Breakout (Trap) : Le cours dépasse temporairement le niveau mais réintègre avant la clôture en laissant une mèche haute.",
          action: 'ASK',
          highlight_sequence: [{ target: 'BREAKOUT', label: 'Bougie de Cassure', durationMs: 4500 }],
          is_demo_mode: true
        };

      // 12. DÉFAUT
      } else {
        return {
          spoken_response: "Sur cette configuration de " + asset + " à " + priceStr + ", le marché exige de la méthode. Votre question porte sur l'arbitrage du risque. Observez la réaction des chandeliers sur le niveau clé et n'entrez jamais sans ordre de protection Stop-Loss.",
          display_text: "Analyse Pédagogique du Coach IA — Situation sur " + asset + " :\n\n• Cours simulé : " + priceStr + " (Étape " + step + ").\n• Méthodologie d'Analyse : Ne prenez pas de décision impulsive. Identifiez d'abord si le cours est sur un niveau clé (support ou résistance), vérifiez la tendance des moyennes mobiles EMA 20 et EMA 50, puis déterminez votre point d'invalidation (Stop-Loss) avant de valider votre choix d'ordre ci-dessous.",
          action: 'ASK',
          highlight_sequence: [{ target: 'CURRENT_PRICE', label: 'Point d\'Observation', durationMs: 4000 }],
          is_demo_mode: true
        };
      }
    } else {
      // BRIEFING
      if (step === 1) {
        return {
          spoken_response: "Bonjour Trader. Nous sommes sur l'étape 1 de la séance sur " + asset + ". Le cours teste une résistance majeure avec une longue mèche haute. Prenez le temps d'observer le carnet d'ordres avant de vous positionner.",
          display_text: "Briefing de Marché — Étape 1/" + total + " :\nLe cours de " + asset + " s'établit à " + priceStr + ". Une zone de résistance clé est actuellement testée. La mèche haute sur le chandelier indique une présence vendeuse active. Définissez votre plan de risque avant d'agir.",
          action: 'BRIEFING',
          highlight_sequence: [{ target: 'CURRENT_PRICE', label: 'Dernier cours simulé', durationMs: 3500 }],
          is_demo_mode: true
        };
      } else if (step === 2) {
        return {
          spoken_response: "Étape 2. La résistance a été franchie avec un volume acheteur institutionnel. Le marché effectue actuellement un pullback ordonné vers " + priceStr + ". Vérifiez si l'ancien niveau de vente sert désormais de support.",
          display_text: "Briefing de Marché — Étape 2/" + total + " :\nCassure confirmée au-dessus de la résistance avec expansion de volume. Le cours retrace vers " + priceStr + " dans un pullback technique sain. Observez si la polarité s'inverse.",
          action: 'BRIEFING',
          highlight_sequence: [{ target: 'PULLBACK', label: 'Pullback vers ' + priceStr, durationMs: 4000 }],
          is_demo_mode: true
        };
      } else {
        return {
          spoken_response: "Étape 3. Le marché atteint l'objectif technique à " + priceStr + ". Une divergence baissière commence à se profiler. Réfléchissez à la sécurisation de vos plus-values.",
          display_text: "Briefing de Marché — Étape " + step + "/" + total + " :\nLe cours culmine à " + priceStr + " sur la zone de Take-Profit. Les volumes diminuent. C'est le moment d'arbitrer entre sécurisation et poursuite.",
          action: 'BRIEFING',
          highlight_sequence: [{ target: 'CURRENT_PRICE', label: 'Objectif Atteint', durationMs: 4500 }],
          is_demo_mode: true
        };
      }
    }
  }
}