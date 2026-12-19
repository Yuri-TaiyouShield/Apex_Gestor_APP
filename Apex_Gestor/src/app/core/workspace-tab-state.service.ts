import { Injectable, inject } from '@angular/core';

import { AuthService } from './auth.service';
import { SessionService } from './session.service';

@Injectable({ providedIn: 'root' })
export class WorkspaceTabStateService {
  private readonly auth = inject(AuthService);
  private readonly session = inject(SessionService);
  private readonly states = new Map<string, unknown>();

  constructor() {
    window.addEventListener('apex-auth-cleared', () => this.states.clear());
    window.addEventListener('apex-filial-changed', () => this.states.clear());
  }

  getState<T>(tabKey: string): T | null {
    return (this.states.get(this.scopedKey(tabKey)) as T | undefined) ?? null;
  }

  setState<T>(tabKey: string, value: T): void {
    this.states.set(this.scopedKey(tabKey), value);
  }

  clearState(tabKey: string): void {
    this.states.delete(this.scopedKey(tabKey));
  }

  clearAll(): void {
    this.states.clear();
  }

  private scopedKey(tabKey: string): string {
    const empresa = this.session.activeEmpresaId() ?? 1;
    const filial = this.session.activeFilialId() ?? 1;
    const user = this.auth.user()?.login ?? 'anon';
    return `E${empresa}:F${filial}:U${user}:${tabKey}`;
  }
}
