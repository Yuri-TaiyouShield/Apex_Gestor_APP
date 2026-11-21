import { Injectable, inject } from '@angular/core';
import { NavigationEnd, Router } from '@angular/router';
import { filter } from 'rxjs';

import { AuthService } from './auth.service';
import { DialogService } from './ui/dialog.service';

const TIMEOUT_KEY = 'apex.session.timeoutMinutes';
const DEFAULT_TIMEOUT_MINUTES = 30;
const WARNING_BEFORE_MS = 60_000;

@Injectable({ providedIn: 'root' })
export class SessionTimeoutService {
  private readonly auth = inject(AuthService);
  private readonly dialog = inject(DialogService);
  private readonly router = inject(Router);
  private timeoutHandle: number | undefined;
  private warningHandle: number | undefined;
  private started = false;
  private warningDialogOpen = false;

  start(): void {
    if (this.started) {
      return;
    }
    this.started = true;
    ['click', 'keydown', 'mousemove', 'pointerdown', 'touchstart', 'scroll'].forEach((eventName) => {
      window.addEventListener(eventName, () => this.reset(), { passive: true });
    });
    this.router.events.pipe(
      filter((event): event is NavigationEnd => event instanceof NavigationEnd)
    ).subscribe(() => this.reset());
    this.reset();
  }

  reset(): void {
    window.clearTimeout(this.timeoutHandle);
    window.clearTimeout(this.warningHandle);
    if (!this.auth.isAuthenticated()) {
      return;
    }
    const timeoutMs = this.timeoutMinutes() * 60_000;
    const warningAt = Math.max(0, timeoutMs - WARNING_BEFORE_MS);
    this.warningHandle = window.setTimeout(() => void this.warn(), warningAt);
    this.timeoutHandle = window.setTimeout(() => this.expire(), timeoutMs);
  }

  private async warn(): Promise<void> {
    if (!this.auth.isAuthenticated()) {
      return;
    }
    this.warningDialogOpen = true;
    const keepSession = await this.dialog.confirm({
      title: 'Sessão prestes a expirar',
      message: 'Sua sessão será encerrada por inatividade. Deseja continuar conectado?',
      confirmLabel: 'Continuar conectado',
      cancelLabel: 'Encerrar',
      tone: 'warning'
    });
    this.warningDialogOpen = false;
    if (keepSession && this.auth.isAuthenticated()) {
      this.reset();
    }
  }

  private expire(): void {
    if (this.warningDialogOpen) {
      this.warningDialogOpen = false;
      this.dialog.cancel();
    }
    if (!this.auth.isAuthenticated()) {
      return;
    }
    this.auth.logout('idle');
    void this.router.navigate(['/login'], {
      replaceUrl: true,
      queryParams: { reason: 'inactivity' }
    });
  }

  private timeoutMinutes(): number {
    const configured = Number(localStorage.getItem(TIMEOUT_KEY) || DEFAULT_TIMEOUT_MINUTES);
    return Number.isFinite(configured) && configured > 0 ? configured : DEFAULT_TIMEOUT_MINUTES;
  }
}
