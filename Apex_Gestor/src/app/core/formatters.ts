import { isMaskedPiiValue, onlyDigits } from './form-validators';

const BRL_CURRENCY_FORMATTER = new Intl.NumberFormat('pt-BR', {
  style: 'currency',
  currency: 'BRL',
  minimumFractionDigits: 2,
  maximumFractionDigits: 2
});

const DATE_BR_FORMATTER = new Intl.DateTimeFormat('pt-BR', {
  day: '2-digit',
  month: '2-digit',
  year: 'numeric'
});

const DATE_TIME_BR_FORMATTER = new Intl.DateTimeFormat('pt-BR', {
  day: '2-digit',
  month: '2-digit',
  year: 'numeric',
  hour: '2-digit',
  minute: '2-digit'
});

export interface QuantityFormatOptions {
  minDecimals?: number;
  maxDecimals?: number;
  unit?: string;
}

export interface PercentFormatOptions {
  minDecimals?: number;
  maxDecimals?: number;
  /** When true, treats `0.125` as `12,50%`; when false (default), treats `12.5` as `12,50%`. */
  isRatio?: boolean;
}

function toFiniteNumber(value: unknown): number | null {
  if (value === null || value === undefined || value === '') {
    return null;
  }
  const parsed = typeof value === 'number' ? value : Number(String(value).replace(',', '.'));
  return Number.isFinite(parsed) ? parsed : null;
}

function parseDateValue(value: unknown): Date | null {
  if (value === null || value === undefined || value === '') {
    return null;
  }
  if (value instanceof Date) {
    return Number.isNaN(value.getTime()) ? null : value;
  }
  const raw = String(value).trim();
  if (!raw) {
    return null;
  }
  // Parse ISO date-only strings (YYYY-MM-DD) in local noon to avoid UTC-3 day shifts.
  const isoDateOnly = /^(\d{4})-(\d{2})-(\d{2})$/.exec(raw);
  if (isoDateOnly) {
    const parsed = new Date(Number(isoDateOnly[1]), Number(isoDateOnly[2]) - 1, Number(isoDateOnly[3]), 12, 0, 0);
    return Number.isNaN(parsed.getTime()) ? null : parsed;
  }
  const parsed = new Date(raw);
  return Number.isNaN(parsed.getTime()) ? null : parsed;
}

export function formatCurrencyBrl(value: unknown, fallback = 'R$\u00a00,00'): string {
  const num = toFiniteNumber(value);
  if (num === null) {
    return fallback;
  }
  return BRL_CURRENCY_FORMATTER.format(num);
}

export function formatDecimalBr(value: unknown, minDecimals = 2, maxDecimals = 2): string {
  const num = toFiniteNumber(value);
  if (num === null) {
    return '-';
  }
  const safeMin = Math.max(0, Math.min(minDecimals, 6));
  const safeMax = Math.max(safeMin, Math.min(maxDecimals, 6));
  return new Intl.NumberFormat('pt-BR', {
    minimumFractionDigits: safeMin,
    maximumFractionDigits: safeMax
  }).format(num);
}

export function formatQuantity(value: unknown, options: QuantityFormatOptions = {}): string {
  const num = toFiniteNumber(value);
  if (num === null) {
    return '-';
  }
  const minDecimals = options.minDecimals ?? 0;
  const maxDecimals = options.maxDecimals ?? 4;
  const formatted = formatDecimalBr(num, minDecimals, maxDecimals);
  const unit = options.unit?.trim();
  return unit ? `${formatted} ${unit}` : formatted;
}

export function formatPercentBr(value: unknown, options: PercentFormatOptions = {}): string {
  const num = toFiniteNumber(value);
  if (num === null) {
    return '-';
  }
  const ratio = options.isRatio ? num : num / 100;
  const minDecimals = options.minDecimals ?? 2;
  const maxDecimals = options.maxDecimals ?? 2;
  return new Intl.NumberFormat('pt-BR', {
    style: 'percent',
    minimumFractionDigits: minDecimals,
    maximumFractionDigits: maxDecimals
  }).format(ratio);
}

export function formatDateBr(value: unknown, fallback = '-'): string {
  const parsed = parseDateValue(value);
  return parsed ? DATE_BR_FORMATTER.format(parsed) : fallback;
}

export function formatDateTimeBr(value: unknown, fallback = '-'): string {
  const parsed = parseDateValue(value);
  return parsed ? DATE_TIME_BR_FORMATTER.format(parsed) : fallback;
}

export function formatCpfCnpj(value?: string | null): string {
  if (!value) {
    return '-';
  }
  if (isMaskedPiiValue(value)) {
    return value;
  }
  const digits = onlyDigits(value);
  if (digits.length === 11) {
    return digits.replace(/(\d{3})(\d{3})(\d{3})(\d{2})/, '$1.$2.$3-$4');
  }
  if (digits.length === 14) {
    return digits.replace(/(\d{2})(\d{3})(\d{3})(\d{4})(\d{2})/, '$1.$2.$3/$4-$5');
  }
  return value;
}

export function formatCep(value?: string | null): string {
  if (!value) {
    return '-';
  }
  if (isMaskedPiiValue(value)) {
    return value;
  }
  const digits = onlyDigits(value);
  if (digits.length === 8) {
    return digits.replace(/(\d{5})(\d{3})/, '$1-$2');
  }
  return value;
}

export function formatPhoneBr(value?: string | null): string {
  if (!value) {
    return '-';
  }
  if (isMaskedPiiValue(value)) {
    return value;
  }
  const digits = onlyDigits(value);
  if (digits.length === 11) {
    return digits.replace(/(\d{2})(\d{5})(\d{4})/, '($1) $2-$3');
  }
  if (digits.length === 10) {
    return digits.replace(/(\d{2})(\d{4})(\d{4})/, '($1) $2-$3');
  }
  return value;
}
