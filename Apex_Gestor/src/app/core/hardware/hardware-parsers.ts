import {
  BarcodeScanResult,
  HardwareTransportMode,
  ScaleProtocol,
  ScaleReadingResult
} from './hardware.ports';

export function validateEan13CheckDigit(code: string): boolean {
  if (!/^\d{13}$/.test(code)) {
    return false;
  }
  let sum = 0;
  for (let i = 0; i < 12; i++) {
    const digit = Number(code[i]);
    sum += i % 2 === 0 ? digit : digit * 3;
  }
  const expected = (10 - (sum % 10)) % 10;
  return expected === Number(code[12]);
}

/**
 * Analisa codigos EAN-13 padrao, EAN-8, Code128 e etiquetas de balanca brasileira (`2CCCCCWWWWWD` / `2CCCCWWWWWWWD`).
 */
export function parseEan13ScaleBarcode(
  rawScan: string,
  options: { scaleCodeLength?: number; scaleMode?: 'weight' | 'price' } = {}
): BarcodeScanResult {
  const code = String(rawScan || '').trim();
  if (!code) {
    return {
      ok: false,
      format: 'UNKNOWN',
      validCheckDigit: false,
      isScaleLabel: false,
      raw: code,
      error: 'EMPTY_BARCODE'
    };
  }

  if (/^\d{13}$/.test(code)) {
    const validCheck = validateEan13CheckDigit(code);
    if (code.startsWith('2')) {
      const scaleCodeLength = Math.max(4, Math.min(Number(options.scaleCodeLength ?? 5) || 5, 6));
      const scaleMode = options.scaleMode ?? 'weight';
      const productCode = code.slice(1, 1 + scaleCodeLength);
      const valueDigits = code.slice(1 + scaleCodeLength, 12);
      const parsedInt = Number.parseInt(valueDigits, 10);
      return {
        ok: true,
        format: 'EAN13_SCALE',
        validCheckDigit: validCheck,
        isScaleLabel: true,
        productCode,
        weightKg: scaleMode === 'weight' ? Number((parsedInt / 1000).toFixed(3)) : null,
        totalPrice: scaleMode === 'price' ? Number((parsedInt / 100).toFixed(2)) : null,
        raw: code
      };
    }

    return {
      ok: true,
      format: 'EAN13',
      validCheckDigit: validCheck,
      isScaleLabel: false,
      productCode: code,
      raw: code
    };
  }

  if (/^\d{8}$/.test(code)) {
    return {
      ok: true,
      format: 'EAN8',
      validCheckDigit: true,
      isScaleLabel: false,
      productCode: code,
      raw: code
    };
  }

  return {
    ok: true,
    format: 'CODE128',
    validCheckDigit: true,
    isScaleLabel: false,
    productCode: code,
    raw: code
  };
}

function normalizeScaleNumeric(rawDigits: string, hasSeparator: boolean): number {
  if (hasSeparator) {
    return Number.parseFloat(rawDigits.replace(',', '.'));
  }
  const intVal = Number.parseInt(rawDigits, 10);
  if (Number.isNaN(intVal)) {
    return Number.NaN;
  }
  return intVal / 1000;
}

/**
 * Parser multi-protocolo para quadros seriais das balancas Toledo Prix, Filizola e Urano.
 */
export function parseScaleSerialFrame(
  rawFrame: string,
  protocol: ScaleProtocol = 'auto',
  mode: HardwareTransportMode = 'simulation'
): ScaleReadingResult {
  const rawString = String(rawFrame ?? '');
  const hasStx = rawString.includes('\x02');
  const hasEtx = rawString.includes('\x03');
  const cleaned = rawString.replace(/[\x00-\x1f\x7f]/g, ' ').trim();
  const timestamp = Date.now();
  const simulated = mode === 'simulation';

  if (!cleaned) {
    return {
      ok: false,
      simulated,
      mode,
      protocol: protocol === 'auto' ? 'unknown' : protocol,
      weightKg: 0,
      weightGrams: 0,
      stable: false,
      unit: 'kg',
      raw: cleaned,
      timestamp,
      error: 'EMPTY_FRAME'
    };
  }

  if (/^(?:IIIII|NNNNN|SSSSS|ERR|OVER|UNDER|-+)/i.test(cleaned) || /\b(?:IIIII|SSSSS|NNNNN)\b/.test(cleaned)) {
    return {
      ok: false,
      simulated,
      mode,
      protocol: protocol === 'auto' ? 'toledo' : protocol,
      weightKg: 0,
      weightGrams: 0,
      stable: false,
      unit: 'kg',
      raw: cleaned,
      timestamp,
      error: 'UNSTABLE_OR_OVERLOAD'
    };
  }

  let detectedProtocol: string = protocol;
  if (protocol === 'auto') {
    if (cleaned.includes('*') || cleaned.includes(',')) {
      detectedProtocol = cleaned.startsWith('ST,') ? 'toledo' : 'urano';
    } else if (hasStx && hasEtx) {
      detectedProtocol = 'filizola';
    } else {
      detectedProtocol = 'toledo';
    }
  }

  const stable = !/\bUS\b|\bUNSTABLE\b|\?/i.test(cleaned);
  const match = /([+-]?\d{1,6}(?:[.,]\d{1,3})?)\s*(kg|g)?/i.exec(cleaned);
  if (!match) {
    return {
      ok: false,
      simulated,
      mode,
      protocol: detectedProtocol,
      weightKg: 0,
      weightGrams: 0,
      stable: false,
      unit: 'kg',
      raw: cleaned,
      timestamp,
      error: 'UNPARSEABLE_FRAME'
    };
  }

  const numericToken = match[1];
  const unitToken = (match[2] || '').toLowerCase();
  const hasSep = numericToken.includes('.') || numericToken.includes(',');
  let weightKg = normalizeScaleNumeric(numericToken, hasSep);

  if (!Number.isFinite(weightKg) || weightKg < 0) {
    return {
      ok: false,
      simulated,
      mode,
      protocol: detectedProtocol,
      weightKg: 0,
      weightGrams: 0,
      stable: false,
      unit: 'kg',
      raw: cleaned,
      timestamp,
      error: 'NEGATIVE_OR_INVALID_WEIGHT'
    };
  }

  if (unitToken === 'g') {
    weightKg = hasSep ? weightKg / 1000 : Number.parseInt(numericToken, 10) / 1000;
  }

  const weightGrams = Math.round(weightKg * 1000);
  const roundedKg = Number((weightGrams / 1000).toFixed(3));

  return {
    ok: true,
    simulated,
    mode,
    protocol: detectedProtocol,
    weightKg: roundedKg,
    weightGrams,
    stable,
    unit: 'kg',
    raw: cleaned,
    timestamp
  };
}
