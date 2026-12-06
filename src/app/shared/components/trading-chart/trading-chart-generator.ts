import { Candle, ChartLevel, PedagogicalAnnotation, Timeframe } from './trading-chart.types';

function simpleHash(str: string): number {
  let hash = 0;
  for (let i = 0; i < str.length; i++) {
    hash = (hash << 5) - hash + str.charCodeAt(i);
    hash |= 0;
  }
  return Math.abs(hash);
}

function seededRng(seed: number): () => number {
  let s = seed % 2147483647;
  if (s <= 0) s += 2147483646;
  return () => {
    s = (s * 16807) % 2147483647;
    return (s - 1) / 2147483646;
  };
}

function timeframeMinutes(tf: Timeframe): number {
  switch (tf) {
    case '1m': return 1;
    case '15m': return 15;
    case '1h': return 60;
    default: return 5;
  }
}

/**
 * Générateur de marché cumulatif TradeX Institutional
 * Garantit la CONTINUITÉ HISTORIQUE et physique stricte (open[i] === close[i-1]) entre les étapes.
 */
export function generateScenarioChartData(
  asset: string,
  currentPrice: number,
  stepIndex: number,
  situation: string,
  sessionId?: number,
  timeframe: Timeframe = '5m'
): {
  candles: Candle[];
  levels: ChartLevel[];
  annotations: PedagogicalAnnotation[];
  precision: number;
} {
  const safeAsset = asset || 'EUR/USD';
  const targetPrice = currentPrice && currentPrice > 0 ? currentPrice : 1.0850;
  const safeStep = Math.max(stepIndex || 1, 1);
  const sit = situation || '';
  const tfMin = timeframeMinutes(timeframe);

  // 1. Précision décimale et volatilité cohérente selon la classe d'actif
  let precision = 4;
  let baseTick = 0.0008;

  if (targetPrice > 1000) {
    precision = 1;
    baseTick = targetPrice * 0.002;
  } else if (targetPrice > 20) {
    precision = 2;
    baseTick = targetPrice * 0.0015;
  }

  // 2. Extraction déterministe des niveaux clés depuis la situation
  const priceMatches = sit.match(/\b\d+(\.\d{2,5})\b/g);
  let parsedLevels: number[] = [];
  if (priceMatches) {
    parsedLevels = priceMatches.map(p => parseFloat(p)).filter(p => !isNaN(p));
  }

  const baseSeed = simpleHash(safeAsset) + (sessionId || 77) * 41;
  const initialRand = seededRng(baseSeed);

  const anchorBasePrice = targetPrice > 20
    ? Number((targetPrice - baseTick * 2.4).toFixed(precision))
    : Number((targetPrice - baseTick * (safeStep === 1 ? 0.6 : safeStep * 1.1)).toFixed(precision));

  let resistancePrice = Number((targetPrice + baseTick * 1.8).toFixed(precision));
  let supportPrice = Number((targetPrice - baseTick * 2.2).toFixed(precision));

  if (parsedLevels.length > 0) {
    const candidate = parsedLevels.find(p => Math.abs(p - targetPrice) / targetPrice < 0.05);
    if (candidate) resistancePrice = Number(candidate.toFixed(precision));
    supportPrice = Number((resistancePrice - baseTick * 3.0).toFixed(precision));
  } else {
    resistancePrice = Number((anchorBasePrice + baseTick * 2.8).toFixed(precision));
    supportPrice = Number((anchorBasePrice - baseTick * 1.8).toFixed(precision));
  }

  // Assurer un écart minimal entre support, cours et résistance pour une échelle propre
  if (resistancePrice <= targetPrice) {
    resistancePrice = Number((targetPrice + baseTick * 1.4).toFixed(precision));
  }
  if (supportPrice >= targetPrice) {
    supportPrice = Number((targetPrice - baseTick * 1.6).toFixed(precision));
  }

  const baseVolume = 1200;
  const baseTime = new Date(2026, 10, 19, 13, 0, 0);
  const candles: Candle[] = [];
  let currentWalk = anchorBasePrice;

  // =========================================================================
  // SEGMENT 0 : HISTORIQUE DE BASE (30 bougies réalistes)
  // =========================================================================
  for (let i = 0; i < 30; i++) {
    const time = new Date(baseTime.getTime() + i * tfMin * 60 * 1000);
    const timeStr = `${time.getHours().toString().padStart(2, '0')}:${time.getMinutes().toString().padStart(2, '0')}`;

    const open = currentWalk;
    const meanRev = (anchorBasePrice - open) * 0.14;
    const delta = meanRev + (initialRand() - 0.48) * baseTick * 0.55;
    const close = Number((open + delta).toFixed(precision));
    const high = Number((Math.max(open, close) + initialRand() * baseTick * 0.32).toFixed(precision));
    const low = Number((Math.min(open, close) - initialRand() * baseTick * 0.32).toFixed(precision));
    const volume = Math.floor(baseVolume * (0.7 + initialRand() * 0.45));

    candles.push({
      index: i,
      time: Math.floor(time.getTime() / 1000),
      timeStr,
      open,
      high,
      low,
      close,
      volume,
      isBullish: close >= open
    });

    currentWalk = close;
  }

  // =========================================================================
  // SEGMENTS SUCCESSIFS PAR ÉTAPE (Continuité physique stricte open === prevClose)
  // =========================================================================
  const stepCandleCount = 6;
  const annotations: PedagogicalAnnotation[] = [];

  for (let s = 1; s <= safeStep; s++) {
    const stepSeed = baseSeed + s * 9973;
    const stepRand = seededRng(stepSeed);
    const isCurrentActiveStep = (s === safeStep);

    const segmentTargetPrice = isCurrentActiveStep
      ? targetPrice
      : Number((anchorBasePrice + baseTick * (s * 1.35)).toFixed(precision));

    for (let c = 0; c < stepCandleCount; c++) {
      const globalIndex = candles.length;
      const time = new Date(baseTime.getTime() + globalIndex * tfMin * 60 * 1000);
      const timeStr = `${time.getHours().toString().padStart(2, '0')}:${time.getMinutes().toString().padStart(2, '0')}`;

      const isLastCandleOfActiveStep = (isCurrentActiveStep && c === stepCandleCount - 1);
      const open = currentWalk;
      let close = open;
      let high = open;
      let low = open;
      let volume = Math.floor(baseVolume + (stepRand() - 0.35) * 380);

      if (s === 1) {
        // Étape 1 : montée progressive vers la zone haute puis rejet ordonné avec mèche sans gap artificiel
        if (c < 3) {
          const approachTarget = resistancePrice - baseTick * 0.45;
          const stepDelta = (approachTarget - open) / (3 - c);
          close = open + stepDelta + (stepRand() - 0.5) * baseTick * 0.15;
          high = Math.max(open, close) + stepRand() * baseTick * 0.25;
          low = Math.min(open, close) - stepRand() * baseTick * 0.22;
        } else if (c === 3 || c === 4) {
          const testPull = (segmentTargetPrice - open) * 0.38;
          close = open + testPull - baseTick * 0.15;
          high = Math.max(open, close, resistancePrice + baseTick * 0.12);
          low = Math.min(open, close) - baseTick * 0.18;
          volume = Math.floor(baseVolume * (c === 3 ? 2.05 : 1.55));

          if (isCurrentActiveStep && c === 3) {
            annotations.push({
              candleIndex: globalIndex,
              label: 'Rejet sous zone haute',
              subtext: `Mèche haute face à ${resistancePrice.toFixed(precision)} avec volume accru (x2.0)`,
              hint: 'Observez la longue mèche supérieure et l\'augmentation du volume : que révèle la réaction des vendeurs sur ce seuil ?',
              type: 'REJECTION',
              color: '#f23645'
            });
          }
        } else {
          close = segmentTargetPrice;
          high = Math.max(open, close) + stepRand() * baseTick * 0.18;
          low = Math.min(open, close) - stepRand() * baseTick * 0.18;
        }
      } else if (s === 2) {
        // Étape 2 : franchissement progressif de résistance puis consolidation
        if (c === 1) {
          const breakTarget = Math.max(open + baseTick * 0.85, resistancePrice + baseTick * 0.75);
          close = breakTarget;
          high = close + baseTick * 0.22;
          low = Math.min(open, close) - baseTick * 0.14;
          volume = Math.floor(baseVolume * 2.65);

          annotations.push({
            candleIndex: globalIndex,
            label: 'Impulsion directionnelle',
            subtext: `Franchissement avec pic de volume (${volume} lots)`,
            hint: 'Comparez la taille du corps de bougie et l\'histogramme de volume lors du franchissement du seuil.',
            type: 'BREAKOUT',
            color: '#089981'
          });
        } else {
          const remaining = stepCandleCount - c;
          close = remaining === 1
            ? segmentTargetPrice
            : open + (segmentTargetPrice - open) / remaining + (stepRand() - 0.5) * baseTick * 0.14;
          high = Math.max(open, close) + stepRand() * baseTick * 0.2;
          low = Math.min(open, close) - stepRand() * baseTick * 0.2;
          volume = Math.floor(baseVolume * (c >= 3 ? 0.85 : 1.1));

          if (isCurrentActiveStep && c === stepCandleCount - 1) {
            annotations.push({
              candleIndex: globalIndex,
              label: 'Zone de retest',
              subtext: `Stabilisation vers ${segmentTargetPrice.toFixed(precision)} (volume modéré)`,
              hint: 'Notez la baisse du volume pendant ce repli : s\'agit-il d\'une respiration ordonnée ou d\'un renversement violent ?',
              type: 'PULLBACK',
              color: '#c7cbd1'
            });
          }
        }
      } else {
        // Étape 3+ : poursuite lissée vers targetPrice
        const remaining = stepCandleCount - c;
        close = remaining === 1
          ? segmentTargetPrice
          : open + (segmentTargetPrice - open) / remaining + (stepRand() - 0.5) * baseTick * 0.16;
        high = Math.max(open, close) + stepRand() * baseTick * 0.22;
        low = Math.min(open, close) - stepRand() * baseTick * 0.22;

        if (isCurrentActiveStep && c === stepCandleCount - 1) {
          annotations.push({
            candleIndex: globalIndex,
            label: 'Zone cible atteinte',
            subtext: `Clôture à ${segmentTargetPrice.toFixed(precision)}`,
            hint: 'Évaluez votre ratio rendement/risque restant à proximité de ce palier.',
            type: 'REVERSAL',
            color: '#f59e0b'
          });
        }
      }

      if (isLastCandleOfActiveStep) {
        close = targetPrice;
        if (high < Math.max(open, targetPrice)) high = Math.max(open, targetPrice) + baseTick * 0.1;
        if (low > Math.min(open, targetPrice)) low = Math.min(open, targetPrice) - baseTick * 0.1;
      }

      const fOpen = Number(open.toFixed(precision));
      const fClose = Number(close.toFixed(precision));
      const fHigh = Number(Math.max(high, fOpen, fClose).toFixed(precision));
      const fLow = Number(Math.min(low, fOpen, fClose).toFixed(precision));

      candles.push({
        index: globalIndex,
        time: Math.floor(time.getTime() / 1000),
        timeStr,
        open: fOpen,
        high: fHigh,
        low: fLow,
        close: fClose,
        volume,
        isBullish: fClose >= fOpen
      });

      currentWalk = fClose;
    }
  }

  // 3. Niveaux techniques concis (évite les chevauchements sur l'axe des prix)
  const levels: ChartLevel[] = [
    {
      id: 'res-level',
      type: 'RESISTANCE',
      price: resistancePrice,
      label: `Résistance : ${resistancePrice.toFixed(precision)}`,
      shortLabel: 'R1',
      color: '#f59e0b',
      dashed: true
    },
    {
      id: 'sup-level',
      type: 'SUPPORT',
      price: supportPrice,
      label: `Support Majeur : ${supportPrice.toFixed(precision)}`,
      shortLabel: 'S1',
      color: '#c7cbd1',
      dashed: true
    },
    {
      id: 'curr-price-level',
      type: 'CURRENT_PRICE',
      price: targetPrice,
      label: `Dernier cours : ${targetPrice.toFixed(precision)}`,
      shortLabel: 'ACTUEL',
      color: '#089981',
      dashed: false
    }
  ];

  return { candles, levels, annotations, precision };
}

/**
 * Construit un flux de bougies continu strictement piloté par la trajectoire serveur `livePrices` (Lot 2 CO-OP).
 * Aucun prix futur n'est inventé : les bougies historiques servent uniquement de contexte jusqu'à livePrices[0],
 * puis chaque tick serveur produit une bougie continue (open[i] = close[i-1], close[i] = livePrices[i]).
 */
export function generateLiveCoopChartData(
  asset: string,
  livePrices: number[],
  stepIndex: number,
  situation: string,
  sessionId?: number,
  timeframe: Timeframe = '5m'
): {
  candles: Candle[];
  levels: ChartLevel[];
  annotations: PedagogicalAnnotation[];
  precision: number;
} {
  const safePrices = (livePrices || []).filter(p => typeof p === 'number' && Number.isFinite(p) && p > 0);
  if (safePrices.length === 0) {
    return generateScenarioChartData(asset, 1.088, stepIndex, situation, sessionId, timeframe);
  }

  const anchorPrice = safePrices[0];
  const baseData = generateScenarioChartData(asset, anchorPrice, 1, situation, sessionId, timeframe);
  if (safePrices.length === 1) {
    return baseData;
  }

  const precision = baseData.precision;
  const candles: Candle[] = [...baseData.candles];
  const tfMin = timeframeMinutes(timeframe);
  const lastBase = candles[candles.length - 1];
  const lastTimeSec = lastBase ? lastBase.time : Math.floor(Date.now() / 1000);
  let prevClose = lastBase ? lastBase.close : anchorPrice;
  const baseTick = anchorPrice > 1000 ? anchorPrice * 0.0015 : anchorPrice > 20 ? anchorPrice * 0.001 : 0.0005;

  for (let i = 1; i < safePrices.length; i++) {
    const close = Number(safePrices[i].toFixed(precision));
    const open = Number(prevClose.toFixed(precision));
    const rand = seededRng((sessionId || 77) + i * 919);
    const bodyMove = Math.abs(close - open);
    const wickUp = Math.max(bodyMove * 0.25, baseTick * 0.18 * rand());
    const wickDown = Math.max(bodyMove * 0.25, baseTick * 0.18 * rand());
    const high = Number((Math.max(open, close) + wickUp).toFixed(precision));
    const low = Number(Math.max(0.0001, Math.min(open, close) - wickDown).toFixed(precision));
    const tSec = lastTimeSec + i * tfMin * 60;
    const dt = new Date(tSec * 1000);
    const timeStr = `${dt.getHours().toString().padStart(2, '0')}:${dt.getMinutes().toString().padStart(2, '0')}`;
    const volume = Math.floor(950 + bodyMove * (precision <= 2 ? 120 : 120000) + rand() * 450);

    candles.push({
      index: candles.length,
      time: tSec,
      timeStr,
      open,
      high,
      low,
      close,
      volume,
      isBullish: close >= open
    });
    prevClose = close;
  }

  const latestPrice = safePrices[safePrices.length - 1];
  const currLevel = baseData.levels.find(l => l.type === 'CURRENT_PRICE');
  if (currLevel) {
    currLevel.price = Number(latestPrice.toFixed(precision));
    currLevel.label = `Dernier cours : ${latestPrice.toFixed(precision)}`;
  }

  return {
    candles,
    levels: baseData.levels,
    annotations: baseData.annotations,
    precision
  };
}