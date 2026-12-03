import { Injectable } from '@angular/core';
import { Capacitor } from '@capacitor/core';

interface ApexSecureStoragePlugin {
  getItem(options: { key: string }): Promise<{ value?: string | null } | string | null>;
  setItem(options: { key: string; value: string }): Promise<void>;
  removeItem(options: { key: string }): Promise<void>;
}

@Injectable({ providedIn: 'root' })
export class SecureStorageService {
  // Web targets rely on HttpOnly cookies for refresh persistence; keep in-memory only and never touch localStorage.
  private readonly memoryStore = new Map<string, string>();

  async getItem(key: string): Promise<string | null> {
    if (window.apexDesktop?.secureStorage) {
      return window.apexDesktop.secureStorage.getItem(key);
    }

    const nativePlugin = this.nativeSecurePlugin();
    if (nativePlugin) {
      const result = await nativePlugin.getItem({ key });
      if (typeof result === 'string') {
        return result;
      }
      return result?.value ?? null;
    }

    if (this.isNativeCapacitor()) {
      return null;
    }

    return this.memoryStore.get(key) ?? null;
  }

  async setItem(key: string, value: string): Promise<void> {
    if (window.apexDesktop?.secureStorage) {
      await window.apexDesktop.secureStorage.setItem(key, value);
      return;
    }

    const nativePlugin = this.nativeSecurePlugin();
    if (nativePlugin) {
      await nativePlugin.setItem({ key, value });
      return;
    }

    if (this.isNativeCapacitor()) {
      throw new Error('ApexSecureStorage nativo indisponível nesta plataforma.');
    }

    this.memoryStore.set(key, value);
    this.scrubLegacyLocalStorage(key);
  }

  async removeItem(key: string): Promise<void> {
    if (window.apexDesktop?.secureStorage) {
      await window.apexDesktop.secureStorage.removeItem(key);
      return;
    }

    const nativePlugin = this.nativeSecurePlugin();
    if (nativePlugin) {
      await nativePlugin.removeItem({ key });
      return;
    }

    this.memoryStore.delete(key);
    this.scrubLegacyLocalStorage(key);
  }

  private isNativeCapacitor(): boolean {
    if (Capacitor.isNativePlatform()) {
      return true;
    }
    const protocol = globalThis.location?.protocol ?? '';
    return protocol === 'capacitor:' || protocol === 'ionic:';
  }

  private nativeSecurePlugin(): ApexSecureStoragePlugin | null {
    const plugins = (Capacitor as unknown as { Plugins?: Record<string, unknown> }).Plugins;
    const candidate = plugins?.['ApexSecureStorage'] as Partial<ApexSecureStoragePlugin> | undefined;
    if (
      candidate
      && typeof candidate.getItem === 'function'
      && typeof candidate.setItem === 'function'
      && typeof candidate.removeItem === 'function'
    ) {
      return candidate as ApexSecureStoragePlugin;
    }
    return null;
  }

  private scrubLegacyLocalStorage(key: string): void {
    try {
      globalThis.localStorage?.removeItem(key);
    } catch {
      // Ignore storage access errors in restricted webviews.
    }
  }
}
