import { ChangeDetectionStrategy, Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivatedRoute, Router } from '@angular/router';
import { IonButton, IonCard, IonCardContent, IonContent, IonIcon } from '@ionic/angular/standalone';
import { finalize } from 'rxjs';

import { parseApiError } from '../../core/api-error';
import { ApexApiService } from '../../core/apex-api.service';
import { AuthService } from '../../core/auth.service';
import { readCrudReturnQueryParams, resolveAuthUserScope } from '../../core/crud-list-state';
import { Usuario } from '../../core/models';
import { SessionService } from '../../core/session.service';
import { DialogService } from '../../core/ui/dialog.service';
import { ToastService } from '../../core/ui/toast.service';
import { date } from '../../core/view-utils';
import {
  ApexBreadcrumb,
  ApexEmptyStateComponent,
  ApexErrorSummaryComponent,
  ApexPageHeaderComponent,
  ApexSkeletonComponent,
  ApexStatusBadgeComponent
} from '../../shared/ui';
import {
  USER_LIST_DEFAULTS,
  USER_MANAGE_ROLES,
  canAssignProfileRole
} from './users.constants';

@Component({
  selector: 'app-user-detail',
  standalone: true,
  imports: [
    IonButton,
    IonCard,
    IonCardContent,
    IonContent,
    IonIcon,
    ApexEmptyStateComponent,
    ApexErrorSummaryComponent,
    ApexPageHeaderComponent,
    ApexSkeletonComponent,
    ApexStatusBadgeComponent
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <ion-content>
      <main class="page user-detail-page">
        <apex-page-header
          kicker="Pessoas e Acessos"
          [title]="user()?.nome || 'Detalhes do funcionário'"
          [subtitle]="user()?.login || 'Consulta estruturada de credenciais e perfil de acesso.'"
          [breadcrumbs]="breadcrumbs()"
        >
          <ion-button fill="outline" type="button" (click)="goBack()">
            <ion-icon slot="start" name="return-down-back-outline" aria-hidden="true"></ion-icon>
            Voltar à listagem
          </ion-button>

          @if (user(); as item) {
            @if (canManageTarget(item)) {
              <ion-button class="apex-btn-gradient" type="button" (click)="goToEdit(item)">
                <ion-icon slot="start" name="create-outline" aria-hidden="true"></ion-icon>
                Editar
              </ion-button>
              @if (item.status !== 0) {
                <ion-button fill="outline" color="danger" type="button" [disabled]="mutating()" (click)="deactivate(item)">
                  <ion-icon slot="start" name="ban-outline" aria-hidden="true"></ion-icon>
                  Desativar
                </ion-button>
              }
            }
          }
        </apex-page-header>

        @if (loading()) {
          <ion-card class="toolbar-card">
            <ion-card-content class="apex-skeleton-card">
              <apex-skeleton height="24px" width="38%" />
              <apex-skeleton height="18px" width="60%" />
            </ion-card-content>
          </ion-card>
        } @else if (errorMessage()) {
          <apex-error-summary title="Usuário não disponível" [message]="errorMessage()" [traceId]="errorTraceId()" />
          <apex-empty-state icon="person-circle-outline" title="Não foi possível exibir este usuário" description="Retorne à listagem para escolher outro registro.">
            <ion-button fill="outline" type="button" (click)="goBack()">Voltar para usuários</ion-button>
          </apex-empty-state>
        } @else {
          @if (user(); as item) {
            <ion-card class="data-card">
              <ion-card-content class="apex-form-stack">
                <div class="apex-section-head">
                  <h2>Identificação e perfil RBAC</h2>
                  <apex-status-badge [tone]="item.status === 0 ? 'neutral' : 'success'">
                    {{ item.status === 0 ? 'Inativo' : 'Ativo' }}
                  </apex-status-badge>
                </div>
                <dl class="apex-spec-grid">
                  <div><dt>ID interno</dt><dd>#{{ item.idUsuario }}</dd></div>
                  <div><dt>Login</dt><dd class="apex-mono">{{ item.login }}</dd></div>
                  <div><dt>Nome completo</dt><dd>{{ item.nome }}</dd></div>
                  <div><dt>Perfil RBAC</dt><dd>{{ item.perfil?.nome || 'Sem perfil' }}</dd></div>
                  <div><dt>Data de nascimento</dt><dd>{{ formatDate(item.dataNascimento) }}</dd></div>
                  <div><dt>Segurança</dt><dd>Senha armazenada via hash irreversível</dd></div>
                </dl>
              </ion-card-content>
            </ion-card>
          }
        }
      </main>
    </ion-content>
  `,
  styles: [`.user-detail-page { display: grid; gap: 16px; }`]
})
export class UserDetailPage {
  private readonly api = inject(ApexApiService);
  private readonly auth = inject(AuthService);
  private readonly session = inject(SessionService);
  private readonly dialog = inject(DialogService);
  private readonly toast = inject(ToastService);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly destroyRef = inject(DestroyRef);

  readonly user = signal<Usuario | null>(null);
  readonly loading = signal(false);
  readonly mutating = signal(false);
  readonly errorMessage = signal('');
  readonly errorTraceId = signal<string | undefined>(undefined);

  readonly canManage = computed(() => this.session.hasAnyRole(USER_MANAGE_ROLES));
  readonly breadcrumbs = computed<ApexBreadcrumb[]>(() => [
    { label: 'Início', link: '/' },
    { label: 'Funcionários e Usuários', link: '/users' },
    { label: this.user()?.nome || 'Detalhes' }
  ]);

  constructor() {
    const id = Number(this.route.snapshot?.paramMap?.get('id'));
    if (!Number.isFinite(id) || id <= 0) {
      this.errorMessage.set('Identificador de usuário inválido.');
      return;
    }
    this.loading.set(true);
    this.api
      .getById<Usuario>('/api/usuarios', Math.trunc(id))
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.loading.set(false))
      )
      .subscribe({
        next: (data) => this.user.set(data),
        error: (err: unknown) => {
          const parsed = parseApiError(err, 'Não foi possível carregar o usuário.');
          this.errorMessage.set(parsed.message);
          this.errorTraceId.set(parsed.traceId);
        }
      });
  }

  canManageTarget(item: Usuario): boolean {
    return this.canManage() && canAssignProfileRole(item.perfil?.nome, this.session.roles());
  }

  formatDate(value?: string): string {
    return date(value);
  }

  goBack(): void {
    const queryParams = readCrudReturnQueryParams('users', resolveAuthUserScope(this.auth), USER_LIST_DEFAULTS);
    void this.router.navigate(['/users'], { queryParams });
  }

  goToEdit(item: Usuario): void {
    if (!item.idUsuario || !this.canManageTarget(item)) return;
    void this.router.navigate(['/users', item.idUsuario, 'edit']);
  }

  async deactivate(item: Usuario): Promise<void> {
    if (!item.idUsuario || !this.canManageTarget(item)) return;
    const confirmed = await this.dialog.confirm({
      title: 'Desativar usuário?',
      message: `Desativar "${item.nome}"?`,
      confirmLabel: 'Desativar',
      cancelLabel: 'Cancelar',
      tone: 'danger'
    });
    if (!confirmed) return;

    this.mutating.set(true);
    this.api
      .patch<Usuario>(`/api/usuarios/${item.idUsuario}/desativar`)
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.mutating.set(false))
      )
      .subscribe({
        next: (updated) => {
          this.user.set({ ...item, ...updated, status: 0 });
          this.toast.success('Usuário desativado.');
        },
        error: (err: unknown) => {
          this.toast.danger(parseApiError(err, 'Não foi possível desativar o usuário.').message);
        }
      });
  }
}
