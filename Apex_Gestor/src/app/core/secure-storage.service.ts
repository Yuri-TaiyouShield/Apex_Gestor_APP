import { Injectable, InjectionToken, inject } from '@angular/core';
import { Capacitor, registerPlugin } from '@capacitor/core';

export interface ApexSecureStoragePlugin {
  getItem(options: { key: string }): Promise<{ value?: string | null } | string | null>;
  setItem(options: { key: string; value: string }): Promise<{ ok?: boolean } | void>;
  removeItem(options: { key: string }): Promise<{ ok?: boolean } | void>;
}

const DEFAULT_PLUGIN = registerPlugin<ApexSecureStoragePlugin>('ApexSecureStorage');
const UNAVAILABLE_MSG = 'ApexSecureStorage nativo indisponível nesta plataforma.';

export const APEX_SECURE_STORAGE_PLUGIN = new InjectionToken<() => ApexSecureStoragePlugin | null>(
  'APEX_SECURE_STORAGE_PLUGIN',
  {
    providedIn: 'root',
    factory: () => () => (Capacitor.isPluginAvailable('ApexSecureStorage') ? DEFAULT_PLUGIN : null)
  }
);

@Injectable({ providedIn: 'root' })
export class SecureStorageService {
  // Web targets rely on HttpOnly cookies for refresh persistence; keep in-memory only and never touch localStorage.
  private readonly memoryStore = new Map<string, string>();
  private readonly pluginProvider = inject(APEX_SECURE_STORAGE_PLUGIN, { optional: true });

  async getItem(key: string): Promise<string | null> {
    if (window.apexDesktop?.secureStorage) {
      return window.apexDesktop.secureStorage.getItem(key);
    }
    if (this.isNativeCapacitor()) {
      const native = this.nativeSecurePlugin();
      if (!native) {
        return null;
      }
      try {
        const res = await native.getItem({ key });
        return typeof res === 'string' ? res : (res?.value ?? null);
      } catch (err) {
        if (this.isUnimplemented(err)) {
          return null;
        }
        throw err;
      }
    }
    return this.memoryStore.get(key) ?? null;
  }

  async setItem(key: string, value: string): Promise<void> {
    if (window.apexDesktop?.secureStorage) {
      await window.apexDesktop.secureStorage.setItem(key, value);
      return;
    }
    if (this.isNativeCapacitor()) {
      const native = this.nativeSecurePlugin();
      if (!native) {
        throw new Error(UNAVAILABLE_MSG);
      }
      try {
        await native.setItem({ key, value });
        return;
      } catch (err) {
        throw this.isUnimplemented(err) ? new Error(UNAVAILABLE_MSG) : err;
      }
    }
    this.memoryStore.set(key, value);
    this.scrubLegacyLocalStorage(key);
  }

  async removeItem(key: string): Promise<void> {
    if (window.apexDesktop?.secureStorage) {
      await window.apexDesktop.secureStorage.removeItem(key);
      return;
    }
    if (this.isNativeCapacitor()) {
      const native = this.nativeSecurePlugin();
      if (native) {
        try {
          await native.removeItem({ key });
          return;
        } catch (err) {
          if (!this.isUnimplemented(err)) {
            throw err;
          }
        }
      }
    }
    this.memoryStore.delete(key);
    this.scrubLegacyLocalStorage(key);
  }

  private isNativeCapacitor(): boolean {
    const protocol = globalThis.location?.protocol ?? '';
    return Capacitor.isNativePlatform() || protocol === 'capacitor:' || protocol === 'ionic:';
  }

  private nativeSecurePlugin(): ApexSecureStoragePlugin | null {
    return this.pluginProvider?.() ?? null;
  }

  private isUnimplemented(err: unknown): boolean {
    return (err as { code?: string } | null)?.code === 'UNIMPLEMENTED';
  }

  private scrubLegacyLocalStorage(key: string): void {
    try {
      globalThis.localStorage?.removeItem(key);
    } catch {
      // Ignore storage access errors in restricted webviews.
    }
  }
}
