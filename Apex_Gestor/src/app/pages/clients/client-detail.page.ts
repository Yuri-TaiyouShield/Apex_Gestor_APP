import { ChangeDetectionStrategy, Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivatedRoute, Router } from '@angular/router';
import { IonButton, IonCard, IonCardContent, IonContent, IonIcon } from '@ionic/angular/standalone';
import { finalize } from 'rxjs';

import { parseApiError } from '../../core/api-error';
import { ApexApiService } from '../../core/apex-api.service';
import { AuthService } from '../../core/auth.service';
import { AgendamentoEntrega, Cliente } from '../../core/models';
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
  CLIENT_DISABLE_ROLES,
  CLIENT_WRITE_ROLES,
  formatDocumentDisplay,
  readClientsReturnQueryParams,
  resolveClientUserScope
} from './clients.constants';

@Component({
  selector: 'app-client-detail',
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
      <main class="page client-detail-page">
        <apex-page-header
          kicker="Cadastros CRM"
          [title]="client()?.nomeRazao || 'Detalhes do cliente'"
          [subtitle]="client()?.nomeFantasia || 'Consulta estruturada de dados cadastrais, contatos e endereços.'"
          [breadcrumbs]="breadcrumbs()"
        >
          <ion-button fill="outline" type="button" (click)="goBack()">
            <ion-icon slot="start" name="return-down-back-outline" aria-hidden="true"></ion-icon>
            Voltar à listagem
          </ion-button>

          @if (client(); as item) {
            @if (canEdit() && !item.anonimizado) {
              <ion-button class="apex-btn-gradient" type="button" (click)="goToEdit()">
                <ion-icon slot="start" name="create-outline" aria-hidden="true"></ion-icon>
                Editar
              </ion-button>
            }

            @if (!item.anonimizado && (isClientActive(item) ? canDisable() : canEdit())) {
              <ion-button
                fill="outline"
                [color]="isClientActive(item) ? 'danger' : 'success'"
                type="button"
                [disabled]="mutating()"
                (click)="toggleStatus(item)"
              >
                <ion-icon
                  slot="start"
                  [name]="isClientActive(item) ? 'ban-outline' : 'checkmark-circle-outline'"
                  aria-hidden="true"
                ></ion-icon>
                {{ isClientActive(item) ? 'Desativar' : 'Reativar' }}
              </ion-button>
            }
          }
        </apex-page-header>

        @if (loading()) {
          <ion-card class="toolbar-card">
            <ion-card-content class="skeleton-stack">
              <apex-skeleton height="24px" width="36%" />
              <apex-skeleton height="18px" width="75%" />
              <apex-skeleton height="18px" width="62%" />
            </ion-card-content>
          </ion-card>
        } @else if (errorMessage()) {
          <apex-error-summary
            title="Cliente não disponível"
            [message]="errorMessage()"
            [traceId]="errorTraceId()"
          />
          <apex-empty-state
            icon="people-outline"
            title="Não foi possível exibir este cliente"
            description="Verifique se o registro existe na filial atual ou retorne à listagem."
          >
            <ion-button fill="outline" type="button" (click)="goBack()">
              Voltar para clientes
            </ion-button>
          </apex-empty-state>
        } @else {
          @if (client(); as item) {
            @if (item.anonimizado || item.dadosMascarados) {
              <div class="lgpd-callout" [class.is-locked]="item.anonimizado">
                <ion-icon name="shield-checkmark-outline" aria-hidden="true"></ion-icon>
                <div>
                  <strong>
                    {{ item.anonimizado ? 'Registro anonimizado conforme LGPD' : 'Exibição com proteção de PII' }}
                  </strong>
                  <p>
                    {{ item.anonimizado
                      ? 'Edição e alterações cadastrais estão bloqueadas para preservar a conformidade.'
                      : 'Campos sensíveis permanecem mascarados conforme as permissões do seu perfil.' }}
                  </p>
                </div>
              </div>
            }

            <section class="detail-grid">
              <ion-card class="data-card">
                <ion-card-content class="card-stack">
                  <div class="section-head">
                    <h2>Identificação e fiscal</h2>
                    @if (item.anonimizado) {
                      <apex-status-badge tone="warning">Anonimizado</apex-status-badge>
                    } @else {
                      <apex-status-badge [tone]="isClientActive(item) ? 'success' : 'neutral'">
                        {{ isClientActive(item) ? 'Ativo' : 'Inativo' }}
                      </apex-status-badge>
                    }
                  </div>

                  <dl class="spec-grid">
                    <div>
                      <dt>ID interno</dt>
                      <dd>#{{ item.idCliente }}</dd>
                    </div>
                    <div>
                      <dt>Tipo de pessoa</dt>
                      <dd>{{ item.tipoDocumento === 2 ? 'Pessoa Jurídica (CNPJ)' : 'Pessoa Física (CPF)' }}</dd>
                    </div>
                    <div>
                      <dt>CPF / CNPJ</dt>
                      <dd class="mono">{{ formatDoc(item.cpfCnpj) }}</dd>
                    </div>
                    <div>
                      <dt>RG / Inscrição Estadual</dt>
                      <dd>{{ item.rgIe || '-' }}</dd>
                    </div>
                    <div>
                      <dt>Situação fiscal</dt>
                      <dd>{{ item.situacaoFiscal || '-' }}</dd>
                    </div>
                    <div>
                      <dt>Cadastro em</dt>
                      <dd>{{ formatDate(item.dataCadastro) }}</dd>
                    </div>
                  </dl>
                </ion-card-content>
              </ion-card>

              <ion-card class="data-card">
                <ion-card-content class="card-stack">
                  <div class="section-head">
                    <h2>Contatos</h2>
                  </div>

                  <dl class="spec-grid">
                    <div>
                      <dt>Telefone principal</dt>
                      <dd>{{ item.telefone || '-' }}</dd>
                    </div>
                    <div>
                      <dt>Celular / WhatsApp</dt>
                      <dd>{{ item.celular || '-' }}</dd>
                    </div>
                    <div class="span-full">
                      <dt>E-mail</dt>
                      <dd>{{ item.email || '-' }}</dd>
                    </div>
                    @if (item.observacoes) {
                      <div class="span-full">
                        <dt>Observação legada do cadastro</dt>
                        <dd>{{ item.observacoes }}</dd>
                      </div>
                    }
                  </dl>
                  <p class="muted-text">
                    Orientações comerciais, de entrega e financeiras agora ficam registradas individualmente em cada venda.
                  </p>
                </ion-card-content>
              </ion-card>
            </section>

            <ion-card class="data-card">
              <ion-card-content class="card-stack">
                <div class="section-head">
                  <h2>Endereços vinculados ({{ item.enderecos?.length || 0 }})</h2>
                </div>

                @if (item.enderecos && item.enderecos.length > 0) {
                  <div class="address-cards">
                    @for (end of item.enderecos; track end.idEndereco ?? $index) {
                      <article class="address-card">
                        <strong>
                          {{ $index === 0 ? 'Endereço principal' : 'Endereço #' + ($index + 1) }}
                        </strong>
                        <p>
                          {{ end.logradouro || 'Logradouro não informado' }}
                          @if (end.numero) { , {{ end.numero }} }
                          @if (end.complemento) { — {{ end.complemento }} }
                        </p>
                        <small>
                          {{ end.bairro || 'Bairro -' }} · {{ end.cidade || 'Cidade -' }}
                          @if (end.uf || end.estado) { / {{ end.uf || end.estado }} }
                          · CEP {{ end.cep || '-' }}
                        </small>
                        @if (end.referencia || end.instrucoesAcesso || end.padraoEntrega) {
                          <small>
                            @if (end.padraoEntrega) { <strong>Padrão de entrega</strong> · }
                            @if (end.referencia) { Ref.: {{ end.referencia }} · }
                            @if (end.instrucoesAcesso) { Acesso: {{ end.instrucoesAcesso }} }
                          </small>
                        }
                      </article>
                    }
                  </div>
                } @else {
                  <p class="muted-text">Nenhum endereço cadastrado.</p>
                }
              </ion-card-content>
            </ion-card>

            <ion-card class="data-card">
              <ion-card-content class="card-stack">
                <div class="section-head">
                  <h2>Histórico de entregas ({{ deliveries().length }})</h2>
                </div>
                @if (deliveries().length > 0) {
                  <div class="address-cards">
                    @for (ag of deliveries(); track ag.id) {
                      <article class="address-card">
                        <strong>{{ ag.codigoAgendamento || ('Entrega #' + ag.id) }} · {{ ag.status }}</strong>
                        <p>{{ ag.dataAgendada ? formatDate(ag.dataAgendada) : '-' }} · {{ ag.modalidade }}</p>
                        <small>{{ ag.enderecoResumo || 'Retirada / Filial' }}{{ ag.janelaNome ? ' · ' + ag.janelaNome : '' }}</small>
                      </article>
                    }
                  </div>
                } @else {
                  <p class="muted-text">Nenhuma entrega ou agendamento logístico registrado para este cliente.</p>
                }
              </ion-card-content>
            </ion-card>
          }
        }
      </main>
    </ion-content>
  `,
  styles: [`
    .client-detail-page {
      display: grid;
      gap: 16px;
    }

    .skeleton-stack,
    .card-stack {
      display: grid;
      gap: 14px;
    }

    .lgpd-callout {
      align-items: flex-start;
      background: var(--apex-status-info-bg);
      border: 1px solid var(--apex-status-info-border);
      border-radius: var(--apex-radius-md);
      color: var(--apex-status-info);
      display: flex;
      gap: 12px;
      padding: 12px 16px;
    }

    .lgpd-callout.is-locked {
      background: var(--apex-status-warning-bg);
      border-color: var(--apex-status-warning-border);
      color: var(--apex-status-warning);
    }

    .lgpd-callout ion-icon {
      flex: 0 0 auto;
      font-size: 1.3rem;
      margin-top: 2px;
    }

    .lgpd-callout p {
      color: var(--apex-text-secondary);
      font-size: var(--apex-font-size-xs);
      margin: 2px 0 0;
    }

    .detail-grid {
      display: grid;
      gap: 16px;
      grid-template-columns: repeat(2, minmax(0, 1fr));
    }

    .section-head {
      align-items: center;
      border-bottom: 1px solid var(--apex-border-subtle);
      display: flex;
      gap: 12px;
      justify-content: space-between;
      padding-bottom: 10px;
    }

    .section-head h2 {
      color: var(--apex-text-primary);
      font-size: 1rem;
      font-weight: 750;
      margin: 0;
    }

    .spec-grid {
      display: grid;
      gap: 12px 16px;
      grid-template-columns: repeat(2, minmax(0, 1fr));
      margin: 0;
    }

    .spec-grid .span-full {
      grid-column: 1 / -1;
    }

    .spec-grid dt {
      color: var(--apex-text-muted);
      font-size: var(--apex-font-size-xs);
      font-weight: 600;
      margin-bottom: 2px;
    }

    .spec-grid dd {
      color: var(--apex-text-primary);
      font-size: var(--apex-font-size-sm);
      font-weight: 600;
      margin: 0;
      word-break: break-word;
    }

    .mono {
      font-family: var(--apex-font-mono);
    }

    .address-cards {
      display: grid;
      gap: 12px;
      grid-template-columns: repeat(2, minmax(0, 1fr));
    }

    .address-card {
      background: var(--apex-bg-surface-muted);
      border: 1px solid var(--apex-border-subtle);
      border-radius: var(--apex-radius-md);
      display: grid;
      gap: 4px;
      padding: 12px 14px;
    }

    .address-card p {
      color: var(--apex-text-primary);
      font-size: var(--apex-font-size-sm);
      margin: 0;
    }

    .address-card small,
    .muted-text {
      color: var(--apex-text-muted);
      font-size: var(--apex-font-size-xs);
    }

    @media (max-width: 900px) {
      .detail-grid,
      .address-cards {
        grid-template-columns: minmax(0, 1fr);
      }
    }
  `]
})
export class ClientDetailPage {
  private readonly api = inject(ApexApiService);
  private readonly auth = inject(AuthService);
  private readonly session = inject(SessionService);
  private readonly dialog = inject(DialogService);
  private readonly toast = inject(ToastService);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly destroyRef = inject(DestroyRef);

  readonly client = signal<Cliente | null>(null);
  readonly deliveries = signal<AgendamentoEntrega[]>([]);
  readonly loading = signal(false);
  readonly mutating = signal(false);
  readonly errorMessage = signal('');
  readonly errorTraceId = signal<string | undefined>(undefined);

  readonly canEdit = computed(() => this.session.hasAnyRole(CLIENT_WRITE_ROLES));
  readonly canDisable = computed(() => this.session.hasAnyRole(CLIENT_DISABLE_ROLES));

  readonly breadcrumbs = computed<ApexBreadcrumb[]>(() => [
    { label: 'Início', link: '/' },
    { label: 'Clientes', link: '/clients' },
    { label: this.client()?.nomeRazao || 'Detalhes' }
  ]);

  constructor() {
    const idParam = this.route.snapshot?.paramMap?.get('id');
    const id = idParam ? Number(idParam) : NaN;
    if (!Number.isFinite(id) || id <= 0) {
      this.errorMessage.set('Identificador de cliente inválido.');
      return;
    }
    this.loadClient(Math.trunc(id));
    this.api.listarAgendamentosPorCliente?.(Math.trunc(id))?.subscribe({
      next: (rows) => this.deliveries.set(rows),
      error: () => undefined
    });
  }

  isClientActive(client: Cliente): boolean {
    return client.status !== 0 && !client.anonimizado;
  }

  formatDoc(value?: string): string {
    return formatDocumentDisplay(value);
  }

  formatDate(value?: string): string {
    return date(value);
  }

  goBack(): void {
    const queryParams = readClientsReturnQueryParams(this.userScope());
    void this.router.navigate(['/clients'], { queryParams });
  }

  goToEdit(): void {
    const id = this.client()?.idCliente;
    if (!id || !this.canEdit() || this.client()?.anonimizado) {
      return;
    }
    void this.router.navigate(['/clients', id, 'edit']);
  }

  async toggleStatus(item: Cliente): Promise<void> {
    const id = item.idCliente;
    if (!id || item.anonimizado) {
      return;
    }
    const active = this.isClientActive(item);
    const confirmed = await this.dialog.confirm({
      title: active ? 'Desativar cliente?' : 'Reativar cliente?',
      message: active
        ? `Desativar "${item.nomeRazao}"? O histórico fiscal e vendas será preservado.`
        : `Reativar "${item.nomeRazao}" para operações comerciais?`,
      confirmLabel: active ? 'Desativar' : 'Reativar',
      cancelLabel: 'Cancelar',
      tone: active ? 'danger' : 'primary'
    });
    if (!confirmed) {
      return;
    }

    this.mutating.set(true);
    const request$ = active
      ? this.api.patch<Cliente>(`/api/clientes/${id}/desativar`)
      : this.api.reactivate<Cliente>(`/api/clientes/${id}/reativar`);

    request$
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.mutating.set(false))
      )
      .subscribe({
        next: (updated) => {
          this.client.set({ ...item, ...updated, status: updated?.status ?? (active ? 0 : 1) });
          this.toast.success(active ? 'Cliente desativado.' : 'Cliente reativado.');
        },
        error: (err: unknown) => {
          this.toast.danger(parseApiError(err, 'Não foi possível atualizar o status.').message);
        }
      });
  }

  private loadClient(id: number): void {
    this.loading.set(true);
    this.errorMessage.set('');
    this.errorTraceId.set(undefined);
    this.api
      .getById<Cliente>('/api/clientes', id)
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.loading.set(false))
      )
      .subscribe({
        next: (loaded) => this.client.set(loaded),
        error: (err: unknown) => {
          const parsed = parseApiError(err, 'Não foi possível carregar os dados do cliente.');
          this.errorMessage.set(parsed.message);
          this.errorTraceId.set(parsed.traceId);
        }
      });
  }

  private userScope(): string | number | undefined {
    return resolveClientUserScope(this.auth);
  }
}
