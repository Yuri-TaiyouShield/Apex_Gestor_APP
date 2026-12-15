export interface ParsedApiError {
  status: number;
  title: string;
  message: string;
  code?: string;
  traceId?: string;
  violations: string[];
  fieldErrors: Record<string, string>;
  isNetworkError: boolean;
}

const DEFAULT_TITLES_BY_STATUS: Record<number, string> = {
  400: 'Dados inválidos',
  401: 'Sessão expirada',
  402: 'Licença necessária',
  403: 'Acesso negado',
  404: 'Registro não encontrado',
  409: 'Conflito de dados',
  422: 'Regra de negócio não atendida',
  500: 'Erro interno',
  502: 'Falha de comunicação',
  503: 'Serviço indisponível',
  504: 'Tempo limite excedido'
};

const UNSAFE_RAW_TEXT_PATTERN =
  /(<!doctype|<html|<head|<body|<script|<style|<\/[a-z]+>|stacktrace|exception\s+in\s+thread|\bat\s+[a-z0-9_.$]+\([^)]*:\d+\)|traceback\s+\(most\s+recent|caused\s+by:)/i;

/**
 * Converte erros HTTP do Spring Boot (ProblemDetail RFC 7807, filtros de seguranca ou rede)
 * em um modelo uniforme para sumarios de erro e exibicao por campo.
 */
export function parseApiError(
  error: unknown,
  fallbackMessage = 'Não foi possível concluir a operação. Tente novamente.'
): ParsedApiError {
  const httpErr = asRecord(error);
  const rawStatus = typeof httpErr?.['status'] === 'number' ? httpErr['status'] : 0;
  const status = Number.isFinite(rawStatus) ? rawStatus : 0;
  const headerTraceId = readTraceIdFromHeaders(httpErr?.['headers']);

  if (status === 0) {
    return {
      status: 0,
      title: 'Sem conexão com o servidor',
      message: fallbackMessage,
      traceId: headerTraceId,
      violations: [],
      fieldErrors: {},
      isNetworkError: true
    };
  }

  const rawBody = httpErr?.['error'];
  const parsedBody = parseBody(rawBody);
  const violations = status >= 500 ? [] : extractViolations(parsedBody);
  const fieldErrors = status >= 500 ? {} : buildFieldErrors(parsedBody, violations);

  const title = readSafeText(parsedBody?.['title'])
    ?? DEFAULT_TITLES_BY_STATUS[status]
    ?? 'Operação não concluída';

  const code = readNonBlankString(parsedBody?.['code']);
  const traceId = readNonBlankString(parsedBody?.['traceId']) ?? headerTraceId;

  // Never expose raw non-JSON 5xx HTML/stacktrace responses to the UI.
  const stringBody = status < 500 && typeof rawBody === 'string' && !parsedBody
    ? readSafeText(rawBody)
    : undefined;
  const firstFieldMessage = Object.values(fieldErrors)[0];
  const message = readSafeText(parsedBody?.['detail'])
    ?? readSafeText(parsedBody?.['motivoBloqueio'])
    ?? readSafeText(parsedBody?.['message'])
    ?? stringBody
    ?? firstFieldMessage
    ?? fallbackMessage;

  return {
    status,
    title,
    message,
    code,
    traceId,
    violations,
    fieldErrors,
    isNetworkError: false
  };
}

/**
 * Normaliza caminhos de violacao Spring/Bean Validation (ex.: `enderecos[0].cep` -> `enderecos.0.cep`).
 */
export function normalizeViolationField(field: string): string {
  return field
    .trim()
    .replace(/\[(\d+)\]/g, '.$1')
    .replace(/^\.+|\.+$/g, '');
}

export function flattenApiErrorMessages(parsed: ParsedApiError): string[] {
  const messages: string[] = [];
  const seen = new Set<string>();

  const pushUnique = (value: string | undefined): void => {
    const trimmed = value?.trim();
    if (!trimmed || seen.has(trimmed)) {
      return;
    }
    seen.add(trimmed);
    messages.push(trimmed);
  };

  pushUnique(parsed.message);
  for (const violation of parsed.violations) {
    pushUnique(violation);
  }
  return messages;
}

function parseBody(raw: unknown): Record<string, unknown> | null {
  if (raw && typeof raw === 'object' && !Array.isArray(raw)) {
    return raw as Record<string, unknown>;
  }
  if (typeof raw === 'string') {
    const trimmed = raw.trim();
    if (trimmed.startsWith('{') && trimmed.endsWith('}')) {
      try {
        const parsed = JSON.parse(trimmed);
        return asRecord(parsed);
      } catch {
        return null;
      }
    }
  }
  return null;
}

function extractViolations(body: Record<string, unknown> | null): string[] {
  const raw = body?.['violations'];
  if (!Array.isArray(raw)) {
    return [];
  }
  return raw
    .filter((entry): entry is string => typeof entry === 'string')
    .map((entry) => entry.trim())
    .filter((entry) => entry.length > 0);
}

function buildFieldErrors(
  body: Record<string, unknown> | null,
  violations: string[]
): Record<string, string> {
  const map: Record<string, string> = {};

  const rawFieldErrors = asRecord(body?.['fieldErrors']);
  if (rawFieldErrors) {
    for (const [key, val] of Object.entries(rawFieldErrors)) {
      const normalizedKey = normalizeViolationField(key);
      const message = readNonBlankString(val);
      if (normalizedKey && message) {
        map[normalizedKey] = message;
      }
    }
  }

  for (const violation of violations) {
    const colonIndex = violation.indexOf(':');
    if (colonIndex <= 0) {
      continue;
    }
    const rawField = violation.slice(0, colonIndex);
    const rawMsg = violation.slice(colonIndex + 1).trim();
    const field = normalizeViolationField(rawField);
    if (!field || !rawMsg) {
      continue;
    }
    map[field] = map[field] ? `${map[field]}; ${rawMsg}` : rawMsg;
  }

  return map;
}

function readSafeText(value: unknown): string | undefined {
  const trimmed = readNonBlankString(value);
  if (!trimmed || trimmed.length > 320 || UNSAFE_RAW_TEXT_PATTERN.test(trimmed)) {
    return undefined;
  }
  return trimmed;
}

function readTraceIdFromHeaders(headers: unknown): string | undefined {
  if (!headers || typeof headers !== 'object') {
    return undefined;
  }
  const candidate = headers as { get?: (name: string) => string | null };
  if (typeof candidate.get !== 'function') {
    return undefined;
  }
  return readNonBlankString(candidate.get('X-Trace-Id') ?? candidate.get('x-trace-id'));
}

function readNonBlankString(value: unknown): string | undefined {
  if (typeof value !== 'string') {
    return undefined;
  }
  const trimmed = value.trim();
  return trimmed.length > 0 ? trimmed : undefined;
}

function asRecord(value: unknown): Record<string, unknown> | null {
  if (value && typeof value === 'object' && !Array.isArray(value)) {
    return value as Record<string, unknown>;
  }
  return null;
}
