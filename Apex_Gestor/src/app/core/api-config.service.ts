import { Injectable, isDevMode, signal } from '@angular/core';
import { Capacitor } from '@capacitor/core';

const STORAGE_KEY = 'apex.apiBaseUrl';
const LOCAL_HOSTS = new Set(['localhost', '127.0.0.1', '[::1]', '10.0.2.2']);

@Injectable({ providedIn: 'root' })
export class ApiConfigService {
  readonly baseUrl = signal(this.readInitialBaseUrl());

  setBaseUrl(value: string): void {
    const normalized = this.validateBaseUrl(value);
    localStorage.setItem(STORAGE_KEY, normalized);
    this.baseUrl.set(normalized);
  }

  reset(): void {
    localStorage.removeItem(STORAGE_KEY);
    this.baseUrl.set(this.defaultBaseUrl());
  }

  apiUrl(path: string): string {
    const normalizedPath = path.startsWith('/') ? path : `/${path}`;
    const base = this.baseUrl();
    return `${base}${normalizedPath}`;
  }

  healthUrl(): string {
    return this.apiUrl('/actuator/health');
  }

  isApiRequest(url: string): boolean {
    const trimmed = url.trim();
    if (!trimmed) {
      return false;
    }

    // Relative API paths are valid only when they are root-relative (never protocol-relative //evil.com).
    if (trimmed.startsWith('/')) {
      return !trimmed.startsWith('//') && (trimmed.startsWith('/api/') || trimmed === '/api' || trimmed.startsWith('/actuator/'));
    }

    let targetUrl: URL;
    try {
      targetUrl = new URL(trimmed);
    } catch {
      return false;
    }

    if (targetUrl.protocol !== 'http:' && targetUrl.protocol !== 'https:') {
      return false;
    }

    const pathOk = targetUrl.pathname.startsWith('/api/') || targetUrl.pathname === '/api' || targetUrl.pathname.startsWith('/actuator/');
    if (!pathOk) {
      return false;
    }

    const base = this.baseUrl();
    if (!base) {
      const currentOrigin = globalThis.location?.origin;
      return Boolean(currentOrigin && targetUrl.origin === currentOrigin);
    }

    try {
      const baseUrlObj = new URL(base);
      const basePathPrefix = baseUrlObj.pathname === '/' ? '' : baseUrlObj.pathname.replace(/\/$/, '');
      const hasPrefix = !basePathPrefix || targetUrl.pathname.startsWith(`${basePathPrefix}/`);
      if (!hasPrefix) {
        return false;
      }
      if (targetUrl.origin === baseUrlObj.origin) {
        return true;
      }
      // Allow loopback host equivalence (localhost <-> 127.0.0.1) on the exact same protocol and port.
      return targetUrl.protocol === baseUrlObj.protocol
        && effectivePort(targetUrl) === effectivePort(baseUrlObj)
        && isLoopbackHost(targetUrl.hostname)
        && isLoopbackHost(baseUrlObj.hostname);
    } catch {
      return false;
    }
  }

  private validateBaseUrl(value: string): string {
    const normalized = value.trim().replace(/\/+$/, '');
    if (!normalized) {
      return '';
    }

    let parsed: URL;
    try {
      parsed = new URL(normalized);
    } catch {
      throw new Error('URL da API inválida. Informe um endereço http(s) válido.');
    }

    if (parsed.protocol !== 'http:' && parsed.protocol !== 'https:') {
      throw new Error('Protocolo inválido para URL da API. Use http:// ou https://.');
    }

    if (parsed.username || parsed.password) {
      throw new Error('A URL da API não deve conter credenciais embutidas.');
    }

    const isLocal = LOCAL_HOSTS.has(parsed.hostname.toLowerCase());
    const requireHttps = (!isDevMode() || globalThis.location?.protocol === 'https:') && !isLocal;
    if (requireHttps && parsed.protocol !== 'https:') {
      throw new Error('Em produção, URLs externas da API exigem HTTPS.');
    }

    return parsed.toString().replace(/\/+$/, '');
  }

  private readInitialBaseUrl(): string {
    const stored = localStorage.getItem(STORAGE_KEY);
    if (stored === null || stored === 'http://localhost:8085' || stored === 'http://127.0.0.1:8085') {
      return this.defaultBaseUrl();
    }
    try {
      return this.validateBaseUrl(stored);
    } catch {
      localStorage.removeItem(STORAGE_KEY);
      return this.defaultBaseUrl();
    }
  }

  private defaultBaseUrl(): string {
    const protocol = globalThis.location?.protocol ?? 'http:';
    const desktopApiUrl = globalThis.window?.apexDesktop?.defaultApiUrl;
    if (desktopApiUrl) {
      return desktopApiUrl;
    }

    if (Capacitor.isNativePlatform() || protocol === 'capacitor:' || protocol === 'ionic:' || protocol === 'app:') {
      const androidEmulatorHost = '10.0.2.2';
      return Capacitor.getPlatform() === 'android' ? `http://${androidEmulatorHost}:8080` : 'http://localhost:8080'; // NOSONAR
    }

    const apiMode = globalThis.document
      ?.querySelector?.('meta[name="apex-api-mode"]')
      ?.getAttribute('content')
      ?.trim()
      .toLowerCase();
    if (apiMode === 'same-origin') {
      return '';
    }

    const host = globalThis.location?.hostname ?? '';
    if (host === 'localhost' || host === '127.0.0.1') {
      return 'http://localhost:8080';
    }

    // Hosted web deployments can keep the API on the same origin behind a reverse proxy.
    return '';
  }
}

function isLoopbackHost(hostname: string): boolean {
  const lower = hostname.toLowerCase();
  return lower === 'localhost' || lower === '127.0.0.1' || lower === '[::1]';
}

function effectivePort(url: URL): string {
  if (url.port) {
    return url.port;
  }
  return url.protocol === 'https:' ? '443' : '80';
}
