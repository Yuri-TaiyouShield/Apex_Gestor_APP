import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import {
  IonButton,
  IonCard,
  IonCardContent,
  IonContent,
  IonIcon
} from '@ionic/angular/standalone';
import { catchError, finalize, forkJoin, of } from 'rxjs';

import { parseApiError } from '../../core/api-error';
import { LogisticsApiService } from '../../core/api/logistics-api.service';
import {
  AjudanteLogistica,
  MotoristaLogistica,
  StatusVeiculo,
  TipoVeiculo,
  VeiculoLogistica
} from '../../core/models/logistics.models';
import { SessionService } from '../../core/session.service';
import { DialogService } from '../../core/ui/dialog.service';
import { ToastService } from '../../core/ui/toast.service';
import {
  ApexBreadcrumb,
  ApexEmptyStateComponent,
  ApexErrorSummaryComponent,
  ApexPageHeaderComponent,
  ApexSkeletonComponent,
  ApexStatusBadgeComponent
} from '../../shared/ui';
import { LOGISTICS_FLEET_ROLES } from './logistics.constants';

type FleetTab = 'veiculos' | 'motoristas' | 'ajudantes';

const VEHICLE_TYPES: readonly TipoVeiculo[] = [
  'MOTO',
  'UTILITARIO',
  'VAN',
  'CAMINHAO_TOCO',
  'CAMINHAO_TRUCK',
  'CARRETA',
  'TERCEIRO'
];

const VEHICLE_STATUSES: readonly StatusVeiculo[] = ['DISPONIVEL', 'EM_ROTA', 'MANUTENCAO', 'INATIVO'];

@Component({
  selector: 'app-logistics-fleet',
  standalone: true,
  imports: [
    CommonModule,
    FormsModule,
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
  styleUrl: './logistics-shared.css',
  template: `
    <ion-content>
      <main class="page log-page">
        <apex-page-header
          kicker="Logística e Entregas · Lote 1"
          title="Frota, Motoristas e Ajudantes"
          subtitle="Cadastre veículos com tara e capacidade de carga/cubagem, habilitação de motoristas e equipe de apoio da filial."
          [breadcrumbs]="breadcrumbs"
        >
          <ion-button fill="outline" type="button" (click)="loadAll(true)" [disabled]="loading()">
            <ion-icon slot="start" name="sync-outline" aria-hidden="true"></ion-icon>
            Atualizar
          </ion-button>
        </apex-page-header>

        <nav class="log-tabs" role="tablist" aria-label="Cadastros de frota">
          <button
            type="button"
            role="tab"
            class="log-tab-btn"
            [class.is-active]="tab() === 'veiculos'"
            [attr.aria-selected]="tab() === 'veiculos'"
            (click)="tab.set('veiculos')"
          >
            <ion-icon name="car-outline" aria-hidden="true"></ion-icon>
            Veículos ({{ veiculos().length }})
          </button>
          <button
            type="button"
            role="tab"
            class="log-tab-btn"
            [class.is-active]="tab() === 'motoristas'"
            [attr.aria-selected]="tab() === 'motoristas'"
            (click)="tab.set('motoristas')"
          >
            <ion-icon name="person-circle-outline" aria-hidden="true"></ion-icon>
            Motoristas ({{ motoristas().length }})
          </button>
          <button
            type="button"
            role="tab"
            class="log-tab-btn"
            [class.is-active]="tab() === 'ajudantes'"
            [attr.aria-selected]="tab() === 'ajudantes'"
            (click)="tab.set('ajudantes')"
          >
            <ion-icon name="people-outline" aria-hidden="true"></ion-icon>
            Ajudantes ({{ ajudantes().length }})
          </button>
        </nav>

        <apex-error-summary
          title="Não foi possível concluir a operação"
          [message]="errorMessage()"
          [traceId]="errorTraceId()"
        />

        @if (loading()) {
          <ion-card class="data-card">
            <ion-card-content class="apex-skeleton-card">
              <apex-skeleton height="24px" width="40%" />
              <apex-skeleton height="48px" width="100%" />
            </ion-card-content>
          </ion-card>
        } @else {
          @if (tab() === 'veiculos') {
            <section class="log-grid-2">
              <ion-card class="data-card">
                <ion-card-content class="apex-form-stack">
                  <div class="apex-section-head">
                    <h2>Veículos cadastrados</h2>
                    <input
                      type="search"
                      class="apex-filter-select"
                      placeholder="Filtrar placa ou modelo..."
                      aria-label="Filtrar veículos"
                      [(ngModel)]="search"
                    />
                  </div>
                  @if (filteredVeiculos().length === 0) {
                    <apex-empty-state
                      icon="car-outline"
                      title="Nenhum veículo encontrado"
                      description="Cadastre o primeiro veículo da filial ao lado."
                    />
                  } @else {
                    <div class="table-wrap">
                      <table>
                        <thead>
                          <tr>
                            <th>Placa / Modelo</th>
                            <th>Tipo</th>
                            <th>Capacidade</th>
                            <th>Status</th>
                            <th>Ações</th>
                          </tr>
                        </thead>
                        <tbody>
                          @for (v of filteredVeiculos(); track v.id ?? v.placa) {
                            <tr>
                              <td>
                                <div class="apex-cell-primary">
                                  <strong class="apex-mono">{{ v.placa }}</strong>
                                  <small>{{ v.modelo }}</small>
                                </div>
                              </td>
                              <td>{{ v.tipoVeiculo }}</td>
                              <td>
                                <div class="apex-cell-primary">
                                  <span>{{ v.capacidadePesoKg }} kg · {{ v.capacidadeVolumeM3 }} m³</span>
                                  <small>Tara {{ v.taraKg }} kg · {{ v.capacidadePaletes }} paletes</small>
                                </div>
                              </td>
                              <td>
                                <apex-status-badge [tone]="vehicleStatusTone(v.status)">
                                  {{ v.status }}
                                </apex-status-badge>
                              </td>
                              <td>
                                <div class="table-actions">
                                  @if (canManage()) {
                                    <ion-button size="small" fill="outline" (click)="editVeiculo(v)">Editar</ion-button>
                                    <ion-button size="small" fill="clear" color="danger" (click)="deleteVeiculo(v)">Desativar</ion-button>
                                  }
                                </div>
                              </td>
                            </tr>
                          }
                        </tbody>
                      </table>
                    </div>
                  }
                </ion-card-content>
              </ion-card>

              <ion-card class="data-card">
                <ion-card-content class="apex-form-stack">
                  <div class="apex-section-head">
                    <h2>{{ editingVeiculoId() ? 'Editar veículo' : 'Novo veículo' }}</h2>
                  </div>
                  <div class="log-form-grid">
                    <div class="apex-field-group">
                      <label class="apex-field-label" for="veh-placa">Placa <span class="apex-field-req">*</span></label>
                      <input id="veh-placa" type="text" class="apex-field-control apex-mono" maxlength="16" [(ngModel)]="vehForm.placa" placeholder="ABC1D23" />
                    </div>
                    <div class="apex-field-group">
                      <label class="apex-field-label" for="veh-tipo">Tipo</label>
                      <select id="veh-tipo" class="apex-field-control" [(ngModel)]="vehForm.tipoVeiculo">
                        @for (t of vehicleTypes; track t) {
                          <option [value]="t">{{ t }}</option>
                        }
                      </select>
                    </div>
                    <div class="apex-field-group span-full">
                      <label class="apex-field-label" for="veh-modelo">Modelo <span class="apex-field-req">*</span></label>
                      <input id="veh-modelo" type="text" maxlength="80" class="apex-field-control" [(ngModel)]="vehForm.modelo" placeholder="Ex.: Caminhão Baú 3/4" />
                    </div>
                    <div class="apex-field-group">
                      <label class="apex-field-label" for="veh-tara">Tara (kg)</label>
                      <input id="veh-tara" type="number" min="0" step="1" class="apex-field-control" [(ngModel)]="vehForm.taraKg" />
                    </div>
                    <div class="apex-field-group">
                      <label class="apex-field-label" for="veh-peso">Capacidade peso (kg) <span class="apex-field-req">*</span></label>
                      <input id="veh-peso" type="number" min="0.0001" step="1" class="apex-field-control" [(ngModel)]="vehForm.capacidadePesoKg" />
                    </div>
                    <div class="apex-field-group">
                      <label class="apex-field-label" for="veh-vol">Capacidade volume (m³) <span class="apex-field-req">*</span></label>
                      <input id="veh-vol" type="number" min="0.000001" step="0.1" class="apex-field-control" [(ngModel)]="vehForm.capacidadeVolumeM3" />
                    </div>
                    <div class="apex-field-group">
                      <label class="apex-field-label" for="veh-paletes">Capacidade paletes</label>
                      <input id="veh-paletes" type="number" min="0" step="1" class="apex-field-control" [(ngModel)]="vehForm.capacidadePaletes" />
                    </div>
                    <div class="apex-field-group">
                      <label class="apex-field-label" for="veh-status">Status</label>
                      <select id="veh-status" class="apex-field-control" [(ngModel)]="vehForm.status">
                        @for (s of vehicleStatuses; track s) {
                          <option [value]="s">{{ s }}</option>
                        }
                      </select>
                    </div>
                    <div class="apex-field-group span-full">
                      <label class="apex-field-label" for="veh-obs">Observações operacionais</label>
                      <input id="veh-obs" type="text" maxlength="255" class="apex-field-control" [(ngModel)]="vehForm.observacoes" placeholder="Ex.: Restrição VUC centro 07h-10h" />
                    </div>
                    <div class="apex-field-group span-full">
                      <label class="log-check-row">
                        <input type="checkbox" [(ngModel)]="vehForm.ativo" />
                        <span>Veículo ativo</span>
                      </label>
                    </div>
                  </div>
                  <div class="log-actions-row">
                    @if (editingVeiculoId()) {
                      <ion-button fill="outline" type="button" (click)="resetVeiculoForm()">Cancelar</ion-button>
                    }
                    <ion-button type="button" [disabled]="saving() || !canManage()" (click)="saveVeiculo()">
                      {{ saving() ? 'Salvando...' : (editingVeiculoId() ? 'Atualizar veículo' : 'Cadastrar veículo') }}
                    </ion-button>
                  </div>
                </ion-card-content>
              </ion-card>
            </section>
          }

          @if (tab() === 'motoristas') {
            <section class="log-grid-2">
              <ion-card class="data-card">
                <ion-card-content class="apex-form-stack">
                  <div class="apex-section-head">
                    <h2>Motoristas</h2>
                  </div>
                  @if (motoristas().length === 0) {
                    <apex-empty-state
                      icon="person-circle-outline"
                      title="Nenhum motorista cadastrado"
                      description="Adicione motoristas com CPF, CNH e validade para a frota da filial."
                    />
                  } @else {
                    <div class="table-wrap">
                      <table>
                        <thead>
                          <tr>
                            <th>Motorista</th>
                            <th>CNH / Validade</th>
                            <th>Telefone</th>
                            <th>Status</th>
                            <th>Ações</th>
                          </tr>
                        </thead>
                        <tbody>
                          @for (m of motoristas(); track m.id ?? m.cpf) {
                            <tr>
                              <td>
                                <div class="apex-cell-primary">
                                  <strong>{{ m.nome }}</strong>
                                  <small class="apex-mono">CPF: {{ m.cpf }}</small>
                                </div>
                              </td>
                              <td>
                                <div class="apex-cell-primary">
                                  <span class="apex-mono">{{ m.cnh }} (Cat. {{ m.categoriaCnh }})</span>
                                  <small>Validade: {{ m.validadeCnh }}</small>
                                </div>
                              </td>
                              <td>{{ m.telefone || '-' }}</td>
                              <td>
                                <apex-status-badge [tone]="m.status === 'ATIVO' ? 'success' : 'warning'">
                                  {{ m.status }}
                                </apex-status-badge>
                              </td>
                              <td>
                                <div class="table-actions">
                                  @if (canManage()) {
                                    <ion-button size="small" fill="outline" (click)="editMotorista(m)">Editar</ion-button>
                                    <ion-button size="small" fill="clear" color="danger" (click)="deleteMotorista(m)">Desativar</ion-button>
                                  }
                                </div>
                              </td>
                            </tr>
                          }
                        </tbody>
                      </table>
                    </div>
                  }
                </ion-card-content>
              </ion-card>

              <ion-card class="data-card">
                <ion-card-content class="apex-form-stack">
                  <div class="apex-section-head">
                    <h2>{{ editingMotoristaId() ? 'Editar motorista' : 'Novo motorista' }}</h2>
                  </div>
                  <div class="log-form-grid">
                    <div class="apex-field-group span-full">
                      <label class="apex-field-label" for="mot-nome">Nome completo <span class="apex-field-req">*</span></label>
                      <input id="mot-nome" type="text" maxlength="120" class="apex-field-control" [(ngModel)]="motForm.nome" />
                    </div>
                    <div class="apex-field-group">
                      <label class="apex-field-label" for="mot-cpf">CPF (11 dígitos) <span class="apex-field-req">*</span></label>
                      <input id="mot-cpf" type="text" maxlength="18" class="apex-field-control apex-mono" [(ngModel)]="motForm.cpf" placeholder="000.000.000-00" />
                    </div>
                    <div class="apex-field-group">
                      <label class="apex-field-label" for="mot-tel">Telefone</label>
                      <input id="mot-tel" type="text" maxlength="20" class="apex-field-control" [(ngModel)]="motForm.telefone" />
                    </div>
                    <div class="apex-field-group">
                      <label class="apex-field-label" for="mot-cnh">Nº CNH <span class="apex-field-req">*</span></label>
                      <input id="mot-cnh" type="text" maxlength="24" class="apex-field-control apex-mono" [(ngModel)]="motForm.cnh" />
                    </div>
                    <div class="apex-field-group">
                      <label class="apex-field-label" for="mot-cat">Categoria CNH <span class="apex-field-req">*</span></label>
                      <select id="mot-cat" class="apex-field-control" [(ngModel)]="motForm.categoriaCnh">
                        <option value="A">A</option>
                        <option value="B">B</option>
                        <option value="AB">AB</option>
                        <option value="C">C</option>
                        <option value="D">D</option>
                        <option value="E">E</option>
                      </select>
                    </div>
                    <div class="apex-field-group">
                      <label class="apex-field-label" for="mot-val">Validade CNH <span class="apex-field-req">*</span></label>
                      <input id="mot-val" type="date" class="apex-field-control" [(ngModel)]="motForm.validadeCnh" />
                    </div>
                    <div class="apex-field-group">
                      <label class="apex-field-label" for="mot-status">Status</label>
                      <select id="mot-status" class="apex-field-control" [(ngModel)]="motForm.status">
                        <option value="ATIVO">ATIVO</option>
                        <option value="FERIAS">FERIAS</option>
                        <option value="AFASTADO">AFASTADO</option>
                        <option value="INATIVO">INATIVO</option>
                      </select>
                    </div>
                    <div class="apex-field-group span-full">
                      <label class="log-check-row">
                        <input type="checkbox" [(ngModel)]="motForm.ativo" />
                        <span>Motorista ativo</span>
                      </label>
                    </div>
                  </div>
                  <div class="log-actions-row">
                    @if (editingMotoristaId()) {
                      <ion-button fill="outline" type="button" (click)="resetMotoristaForm()">Cancelar</ion-button>
                    }
                    <ion-button type="button" [disabled]="saving() || !canManage()" (click)="saveMotorista()">
                      {{ saving() ? 'Salvando...' : (editingMotoristaId() ? 'Atualizar motorista' : 'Cadastrar motorista') }}
                    </ion-button>
                  </div>
                </ion-card-content>
              </ion-card>
            </section>
          }

          @if (tab() === 'ajudantes') {
            <section class="log-grid-2">
              <ion-card class="data-card">
                <ion-card-content class="apex-form-stack">
                  <div class="apex-section-head">
                    <h2>Ajudantes de entrega</h2>
                  </div>
                  @if (ajudantes().length === 0) {
                    <apex-empty-state
                      icon="people-outline"
                      title="Nenhum ajudante cadastrado"
                      description="Cadastre ajudantes para compor as equipes de carga e descarga."
                    />
                  } @else {
                    <div class="table-wrap">
                      <table>
                        <thead>
                          <tr>
                            <th>Nome</th>
                            <th>Contato / Documento</th>
                            <th>Status</th>
                            <th>Ações</th>
                          </tr>
                        </thead>
                        <tbody>
                          @for (a of ajudantes(); track a.id ?? a.nome) {
                            <tr>
                              <td><strong>{{ a.nome }}</strong></td>
                              <td>{{ a.telefone || a.documento || '-' }}</td>
                              <td>
                                <apex-status-badge [tone]="a.status === 'ATIVO' ? 'success' : 'neutral'">
                                  {{ a.status }}
                                </apex-status-badge>
                              </td>
                              <td>
                                <div class="table-actions">
                                  @if (canManage()) {
                                    <ion-button size="small" fill="outline" (click)="editAjudante(a)">Editar</ion-button>
                                    <ion-button size="small" fill="clear" color="danger" (click)="deleteAjudante(a)">Desativar</ion-button>
                                  }
                                </div>
                              </td>
                            </tr>
                          }
                        </tbody>
                      </table>
                    </div>
                  }
                </ion-card-content>
              </ion-card>

              <ion-card class="data-card">
                <ion-card-content class="apex-form-stack">
                  <div class="apex-section-head">
                    <h2>{{ editingAjudanteId() ? 'Editar ajudante' : 'Novo ajudante' }}</h2>
                  </div>
                  <div class="log-form-grid">
                    <div class="apex-field-group span-full">
                      <label class="apex-field-label" for="aju-nome">Nome completo <span class="apex-field-req">*</span></label>
                      <input id="aju-nome" type="text" maxlength="120" class="apex-field-control" [(ngModel)]="ajuForm.nome" />
                    </div>
                    <div class="apex-field-group">
                      <label class="apex-field-label" for="aju-doc">Documento (CPF/RG)</label>
                      <input id="aju-doc" type="text" maxlength="20" class="apex-field-control" [(ngModel)]="ajuForm.documento" />
                    </div>
                    <div class="apex-field-group">
                      <label class="apex-field-label" for="aju-tel">Telefone</label>
                      <input id="aju-tel" type="text" maxlength="20" class="apex-field-control" [(ngModel)]="ajuForm.telefone" />
                    </div>
                    <div class="apex-field-group span-full">
                      <label class="apex-field-label" for="aju-status">Status</label>
                      <select id="aju-status" class="apex-field-control" [(ngModel)]="ajuForm.status">
                        <option value="ATIVO">ATIVO</option>
                        <option value="AFASTADO">AFASTADO</option>
                        <option value="INATIVO">INATIVO</option>
                      </select>
                    </div>
                    <div class="apex-field-group span-full">
                      <label class="log-check-row">
                        <input type="checkbox" [(ngModel)]="ajuForm.ativo" />
                        <span>Ajudante ativo</span>
                      </label>
                    </div>
                  </div>
                  <div class="log-actions-row">
                    @if (editingAjudanteId()) {
                      <ion-button fill="outline" type="button" (click)="resetAjudanteForm()">Cancelar</ion-button>
                    }
                    <ion-button type="button" [disabled]="saving() || !canManage()" (click)="saveAjudante()">
                      {{ saving() ? 'Salvando...' : (editingAjudanteId() ? 'Atualizar ajudante' : 'Cadastrar ajudante') }}
                    </ion-button>
                  </div>
                </ion-card-content>
              </ion-card>
            </section>
          }
        }
      </main>
    </ion-content>
  `
})
export class LogisticsFleetPage {
  private readonly api = inject(LogisticsApiService);
  private readonly session = inject(SessionService);
  private readonly dialog = inject(DialogService);
  private readonly toast = inject(ToastService);

  readonly breadcrumbs: readonly ApexBreadcrumb[] = [
    { label: 'Início', link: '/' },
    { label: 'Logística e Entregas', link: '/logistics/schedules' },
    { label: 'Frota e Equipes' }
  ];

  readonly vehicleTypes = VEHICLE_TYPES;
  readonly vehicleStatuses = VEHICLE_STATUSES;
  readonly canManage = computed(() => this.session.hasAnyRole(LOGISTICS_FLEET_ROLES));

  readonly tab = signal<FleetTab>('veiculos');
  readonly loading = signal(false);
  readonly saving = signal(false);
  readonly errorMessage = signal('');
  readonly errorTraceId = signal<string | undefined>(undefined);

  readonly veiculos = signal<VeiculoLogistica[]>([]);
  readonly motoristas = signal<MotoristaLogistica[]>([]);
  readonly ajudantes = signal<AjudanteLogistica[]>([]);

  readonly editingVeiculoId = signal<number | null>(null);
  readonly editingMotoristaId = signal<number | null>(null);
  readonly editingAjudanteId = signal<number | null>(null);

  search = '';
  vehForm: VeiculoLogistica = this.emptyVeiculo();
  motForm: MotoristaLogistica = this.emptyMotorista();
  ajuForm: AjudanteLogistica = this.emptyAjudante();

  readonly filteredVeiculos = computed(() => {
    const q = this.search.trim().toLowerCase();
    return this.veiculos().filter(
      (v) => !q || v.placa.toLowerCase().includes(q) || v.modelo.toLowerCase().includes(q)
    );
  });

  constructor() {
    this.loadAll(false);
  }

  loadAll(refresh: boolean): void {
    this.loading.set(true);
    this.errorMessage.set('');
    forkJoin({
      veiculos: this.api.listVeiculos(refresh).pipe(catchError(() => of([] as VeiculoLogistica[]))),
      motoristas: this.api.listMotoristas(refresh).pipe(catchError(() => of([] as MotoristaLogistica[]))),
      ajudantes: this.api.listAjudantes(refresh).pipe(catchError(() => of([] as AjudanteLogistica[])))
    })
      .pipe(finalize(() => this.loading.set(false)))
      .subscribe(({ veiculos, motoristas, ajudantes }) => {
        this.veiculos.set(veiculos);
        this.motoristas.set(motoristas);
        this.ajudantes.set(ajudantes);
      });
  }

  vehicleStatusTone(status: StatusVeiculo): 'success' | 'info' | 'warning' | 'neutral' {
    if (status === 'DISPONIVEL') return 'success';
    if (status === 'EM_ROTA') return 'info';
    if (status === 'MANUTENCAO') return 'warning';
    return 'neutral';
  }

  editVeiculo(v: VeiculoLogistica): void {
    this.editingVeiculoId.set(v.id ?? null);
    this.vehForm = { ...v };
  }

  resetVeiculoForm(): void {
    this.editingVeiculoId.set(null);
    this.vehForm = this.emptyVeiculo();
  }

  saveVeiculo(): void {
    if (!this.vehForm.placa.trim() || !this.vehForm.modelo.trim()) {
      this.toast.warning('Informe placa e modelo do veículo.');
      return;
    }
    const id = this.editingVeiculoId();
    const payload: Partial<VeiculoLogistica> = {
      placa: this.vehForm.placa.trim().toUpperCase(),
      modelo: this.vehForm.modelo.trim(),
      tipoVeiculo: this.vehForm.tipoVeiculo,
      taraKg: Number(this.vehForm.taraKg || 0),
      capacidadePesoKg: Number(this.vehForm.capacidadePesoKg || 0),
      capacidadeVolumeM3: Number(this.vehForm.capacidadeVolumeM3 || 0),
      capacidadePaletes: Math.max(0, Math.trunc(Number(this.vehForm.capacidadePaletes || 0))),
      status: this.vehForm.status,
      observacoes: this.vehForm.observacoes?.trim() || undefined,
      ativo: this.vehForm.ativo ?? true
    };
    this.saving.set(true);
    const req$ = id ? this.api.updateVeiculo(id, payload) : this.api.createVeiculo(payload);
    req$
      .pipe(
        catchError((err) => {
          const parsed = parseApiError(err, 'Falha ao salvar veículo.');
          this.errorMessage.set(parsed.message);
          this.errorTraceId.set(parsed.traceId);
          return of(null);
        }),
        finalize(() => this.saving.set(false))
      )
      .subscribe((saved) => {
        if (!saved) return;
        this.toast.success(id ? 'Veículo atualizado.' : 'Veículo cadastrado.');
        this.resetVeiculoForm();
        this.loadAll(true);
      });
  }

  async deleteVeiculo(v: VeiculoLogistica): Promise<void> {
    const id = v.id;
    if (!id) return;
    const ok = await this.dialog.confirm({
      title: `Desativar veículo ${v.placa}?`,
      message: 'O veículo será inativado para novas programações da filial.',
      confirmLabel: 'Desativar',
      cancelLabel: 'Cancelar',
      tone: 'danger'
    });
    if (!ok) return;
    this.api.deleteVeiculo(id).subscribe(() => {
      this.toast.success('Veículo desativado.');
      this.loadAll(true);
    });
  }

  editMotorista(m: MotoristaLogistica): void {
    this.editingMotoristaId.set(m.id ?? null);
    this.motForm = { ...m };
  }

  resetMotoristaForm(): void {
    this.editingMotoristaId.set(null);
    this.motForm = this.emptyMotorista();
  }

  saveMotorista(): void {
    const cpfDigits = (this.motForm.cpf ?? '').replace(/\D/g, '');
    if (
      !this.motForm.nome.trim() ||
      cpfDigits.length !== 11 ||
      !this.motForm.cnh.trim() ||
      !this.motForm.categoriaCnh.trim() ||
      !this.motForm.validadeCnh
    ) {
      this.toast.warning('Informe nome, CPF válido (11 dígitos), CNH, categoria e validade.');
      return;
    }
    const id = this.editingMotoristaId();
    const payload: Partial<MotoristaLogistica> = {
      usuarioId: this.motForm.usuarioId ?? null,
      nome: this.motForm.nome.trim(),
      cpf: cpfDigits,
      cnh: this.motForm.cnh.trim().toUpperCase(),
      categoriaCnh: this.motForm.categoriaCnh.trim().toUpperCase(),
      validadeCnh: this.motForm.validadeCnh,
      telefone: this.motForm.telefone?.trim() || undefined,
      status: this.motForm.status,
      ativo: this.motForm.ativo ?? true
    };
    this.saving.set(true);
    const req$ = id ? this.api.updateMotorista(id, payload) : this.api.createMotorista(payload);
    req$
      .pipe(
        catchError((err) => {
          const parsed = parseApiError(err, 'Falha ao salvar motorista.');
          this.errorMessage.set(parsed.message);
          this.errorTraceId.set(parsed.traceId);
          return of(null);
        }),
        finalize(() => this.saving.set(false))
      )
      .subscribe((saved) => {
        if (!saved) return;
        this.toast.success(id ? 'Motorista atualizado.' : 'Motorista cadastrado.');
        this.resetMotoristaForm();
        this.loadAll(true);
      });
  }

  async deleteMotorista(m: MotoristaLogistica): Promise<void> {
    const id = m.id;
    if (!id) return;
    const ok = await this.dialog.confirm({
      title: `Desativar motorista ${m.nome}?`,
      message: 'O motorista será inativado na filial.',
      confirmLabel: 'Desativar',
      cancelLabel: 'Cancelar',
      tone: 'danger'
    });
    if (!ok) return;
    this.api.deleteMotorista(id).subscribe(() => {
      this.toast.success('Motorista desativado.');
      this.loadAll(true);
    });
  }

  editAjudante(a: AjudanteLogistica): void {
    this.editingAjudanteId.set(a.id ?? null);
    this.ajuForm = { ...a };
  }

  resetAjudanteForm(): void {
    this.editingAjudanteId.set(null);
    this.ajuForm = this.emptyAjudante();
  }

  saveAjudante(): void {
    if (!this.ajuForm.nome.trim()) {
      this.toast.warning('Informe o nome do ajudante.');
      return;
    }
    const id = this.editingAjudanteId();
    const payload: Partial<AjudanteLogistica> = {
      usuarioId: this.ajuForm.usuarioId ?? null,
      nome: this.ajuForm.nome.trim(),
      documento: this.ajuForm.documento?.trim() || undefined,
      telefone: this.ajuForm.telefone?.trim() || undefined,
      status: this.ajuForm.status,
      ativo: this.ajuForm.ativo ?? true
    };
    this.saving.set(true);
    const req$ = id ? this.api.updateAjudante(id, payload) : this.api.createAjudante(payload);
    req$
      .pipe(
        catchError((err) => {
          const parsed = parseApiError(err, 'Falha ao salvar ajudante.');
          this.errorMessage.set(parsed.message);
          this.errorTraceId.set(parsed.traceId);
          return of(null);
        }),
        finalize(() => this.saving.set(false))
      )
      .subscribe((saved) => {
        if (!saved) return;
        this.toast.success(id ? 'Ajudante atualizado.' : 'Ajudante cadastrado.');
        this.resetAjudanteForm();
        this.loadAll(true);
      });
  }

  async deleteAjudante(a: AjudanteLogistica): Promise<void> {
    const id = a.id;
    if (!id) return;
    const ok = await this.dialog.confirm({
      title: `Desativar ajudante ${a.nome}?`,
      message: 'O ajudante será inativado na filial.',
      confirmLabel: 'Desativar',
      cancelLabel: 'Cancelar',
      tone: 'danger'
    });
    if (!ok) return;
    this.api.deleteAjudante(id).subscribe(() => {
      this.toast.success('Ajudante desativado.');
      this.loadAll(true);
    });
  }

  private emptyVeiculo(): VeiculoLogistica {
    return {
      placa: '',
      modelo: '',
      tipoVeiculo: 'UTILITARIO',
      taraKg: 1200,
      capacidadePesoKg: 1500,
      capacidadeVolumeM3: 8,
      capacidadePaletes: 4,
      observacoes: '',
      status: 'DISPONIVEL',
      ativo: true
    };
  }

  private emptyMotorista(): MotoristaLogistica {
    return {
      usuarioId: null,
      nome: '',
      cpf: '',
      cnh: '',
      categoriaCnh: 'C',
      validadeCnh: new Date(Date.now() + 365 * 86_400_000).toISOString().slice(0, 10),
      telefone: '',
      status: 'ATIVO',
      ativo: true
    };
  }

  private emptyAjudante(): AjudanteLogistica {
    return {
      usuarioId: null,
      nome: '',
      documento: '',
      telefone: '',
      status: 'ATIVO',
      ativo: true
    };
  }
}
