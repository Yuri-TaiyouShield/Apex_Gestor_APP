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
  BloqueioCalendario,
  JanelaAtendimento,
  LogisticsParametrosFilial,
  MotivoOcorrencia,
  RegiaoEntrega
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
import { LOGISTICS_MANAGE_ROLES, modalidadeLabel } from './logistics.constants';

type SettingsTab = 'parametros' | 'janelas' | 'bloqueios' | 'motivos';

@Component({
  selector: 'app-logistics-settings',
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
          title="Parâmetros Logísticos, Janelas e Calendário"
          subtitle="Defina limites da inteligência de 3 modalidades (No Ato / Retira Expedição / Entrega), janelas de atendimento, bloqueios e motivos de ocorrência."
          [breadcrumbs]="breadcrumbs"
        >
          <ion-button fill="outline" type="button" (click)="loadAll(true)" [disabled]="loading()">
            <ion-icon slot="start" name="sync-outline" aria-hidden="true"></ion-icon>
            Atualizar
          </ion-button>
        </apex-page-header>

        <nav class="log-tabs" role="tablist" aria-label="Parâmetros e calendário logístico">
          <button
            type="button"
            role="tab"
            class="log-tab-btn"
            [class.is-active]="tab() === 'parametros'"
            [attr.aria-selected]="tab() === 'parametros'"
            (click)="tab.set('parametros')"
          >
            <ion-icon name="construct-outline" aria-hidden="true"></ion-icon>
            Parâmetros da Filial
          </button>
          <button
            type="button"
            role="tab"
            class="log-tab-btn"
            [class.is-active]="tab() === 'janelas'"
            [attr.aria-selected]="tab() === 'janelas'"
            (click)="tab.set('janelas')"
          >
            <ion-icon name="time-outline" aria-hidden="true"></ion-icon>
            Janelas ({{ janelas().length }})
          </button>
          <button
            type="button"
            role="tab"
            class="log-tab-btn"
            [class.is-active]="tab() === 'bloqueios'"
            [attr.aria-selected]="tab() === 'bloqueios'"
            (click)="tab.set('bloqueios')"
          >
            <ion-icon name="lock-closed-outline" aria-hidden="true"></ion-icon>
            Bloqueios / Feriados ({{ bloqueios().length }})
          </button>
          <button
            type="button"
            role="tab"
            class="log-tab-btn"
            [class.is-active]="tab() === 'motivos'"
            [attr.aria-selected]="tab() === 'motivos'"
            (click)="tab.set('motivos')"
          >
            <ion-icon name="warning-outline" aria-hidden="true"></ion-icon>
            Motivos de Ocorrência ({{ motivos().length }})
          </button>
        </nav>

        <apex-error-summary
          title="Não foi possível salvar ou carregar os parâmetros"
          [message]="errorMessage()"
          [traceId]="errorTraceId()"
        />

        @if (loading()) {
          <ion-card class="data-card">
            <ion-card-content class="apex-skeleton-card">
              <apex-skeleton height="24px" width="42%" />
              <apex-skeleton height="48px" width="100%" />
            </ion-card-content>
          </ion-card>
        } @else {
          @if (tab() === 'parametros') {
            <ion-card class="data-card">
              <ion-card-content class="apex-form-stack">
                <div class="apex-section-head">
                  <h2>Regras da Inteligência de 3 Modalidades e Operação</h2>
                </div>
                <div class="log-form-grid">
                  <div class="apex-field-group">
                    <label class="apex-field-label" for="par-politica">Política de estoque</label>
                    <select id="par-politica" class="apex-field-control" [(ngModel)]="paramForm.politicaEstoque">
                      <option value="BAIXA_CAIXA_COM_CUSTODIA">Baixa no Caixa com Custódia</option>
                      <option value="BAIXA_NA_EXPEDICAO">Baixa na Expedição</option>
                    </select>
                  </div>
                  <div class="apex-field-group">
                    <label class="apex-field-label" for="par-peso-balcao">Peso limite Retirada Imediata (kg)</label>
                    <input id="par-peso-balcao" type="number" min="0" step="0.5" class="apex-field-control" [(ngModel)]="paramForm.pesoLimiteRetiradaImediataKg" />
                  </div>
                  <div class="apex-field-group">
                    <label class="apex-field-label" for="par-vol-balcao">Volume limite Retirada Imediata (m³)</label>
                    <input id="par-vol-balcao" type="number" min="0" step="0.01" class="apex-field-control" [(ngModel)]="paramForm.volumeLimiteRetiradaImediataM3" />
                  </div>
                  <div class="apex-field-group">
                    <label class="apex-field-label" for="par-tol">Tolerância de sobrecarga (%)</label>
                    <input id="par-tol" type="number" min="0" max="50" step="0.5" class="apex-field-control" [(ngModel)]="paramForm.toleranciaSobrecargaPct" />
                  </div>
                  <div class="apex-field-group">
                    <label class="apex-field-label" for="par-prazo-h">Antecedência mínima p/ agendamento (h)</label>
                    <input id="par-prazo-h" type="number" min="0" step="1" class="apex-field-control" [(ngModel)]="paramForm.prazoMinimoHorasAgendamento" />
                  </div>
                  <div class="apex-field-group">
                    <label class="apex-field-label" for="par-val-ret">Validade do código de retirada (dias)</label>
                    <input id="par-val-ret" type="number" min="1" step="1" class="apex-field-control" [(ngModel)]="paramForm.prazoValidadeRetiradaDias" />
                  </div>
                  <div class="apex-field-group">
                    <label class="apex-field-label" for="par-sla-sep">SLA separação (min)</label>
                    <input id="par-sla-sep" type="number" min="5" step="5" class="apex-field-control" [(ngModel)]="paramForm.slaSeparacaoMinutos" />
                  </div>
                  <div class="apex-field-group">
                    <label class="apex-field-label" for="par-sla-exp">SLA expedição (min)</label>
                    <input id="par-sla-exp" type="number" min="5" step="5" class="apex-field-control" [(ngModel)]="paramForm.slaExpedicaoMinutos" />
                  </div>
                  <div class="apex-field-group span-full">
                    <div class="log-chip-list">
                      <label class="log-check-row">
                        <input type="checkbox" [(ngModel)]="paramForm.reservarPreCaixa" />
                        <span>Reservar estoque na pré-venda (antes do recebimento no Caixa)</span>
                      </label>
                      <label class="log-check-row">
                        <input type="checkbox" [(ngModel)]="paramForm.exigirConferenciaCega" />
                        <span>Exigir conferência cega antes do embarque</span>
                      </label>
                      <label class="log-check-row">
                        <input type="checkbox" [(ngModel)]="paramForm.bloquearSobrecargaVeiculo" />
                        <span>Bloquear sobrecarga de peso/cubagem em veículo</span>
                      </label>
                      <label class="log-check-row">
                        <input type="checkbox" [(ngModel)]="paramForm.permitirAgendamentoParcial" />
                        <span>Permitir agendamento parcial / split de entregas</span>
                      </label>
                    </div>
                  </div>
                </div>
                <div class="log-actions-row">
                  <ion-button type="button" [disabled]="saving() || !canManage()" (click)="saveParametros()">
                    {{ saving() ? 'Salvando...' : 'Salvar parâmetros da filial' }}
                  </ion-button>
                </div>
              </ion-card-content>
            </ion-card>
          }

          @if (tab() === 'janelas') {
            <section class="log-grid-2">
              <ion-card class="data-card">
                <ion-card-content class="apex-form-stack">
                  <div class="apex-section-head"><h2>Janelas de atendimento</h2></div>
                  @if (janelas().length === 0) {
                    <apex-empty-state icon="time-outline" title="Nenhuma janela cadastrada" description="Configure turnos de entrega (Manhã, Tarde, Especial) e capacidades." />
                  } @else {
                    <div class="table-wrap">
                      <table>
                        <thead>
                          <tr>
                            <th>Janela</th>
                            <th>Horário / Modalidade</th>
                            <th>Capacidade</th>
                            <th>Status</th>
                            <th>Ações</th>
                          </tr>
                        </thead>
                        <tbody>
                          @for (j of janelas(); track j.id ?? j.codigo) {
                            <tr>
                              <td>
                                <div class="apex-cell-primary">
                                  <strong>{{ j.nome }}</strong>
                                  <small class="apex-mono">{{ j.codigo }}</small>
                                </div>
                              </td>
                              <td>
                                <div class="apex-cell-primary">
                                  <span class="apex-mono">{{ j.horaInicio }} - {{ j.horaFim }}</span>
                                  <small>{{ modalLabel(j.modalidade) }}</small>
                                </div>
                              </td>
                              <td>{{ j.capacidadePedidos }} ped. · {{ j.capacidadePesoKg }} kg · {{ j.capacidadeVolumeM3 }} m³</td>
                              <td>
                                <apex-status-badge [tone]="j.ativo ? 'success' : 'neutral'">
                                  {{ j.ativo ? 'Ativa' : 'Inativa' }}
                                </apex-status-badge>
                              </td>
                              <td>
                                <div class="table-actions">
                                  @if (canManage()) {
                                    <ion-button size="small" fill="outline" (click)="editJanela(j)">Editar</ion-button>
                                    @if (j.ativo) {
                                      <ion-button size="small" fill="clear" color="danger" (click)="deactivateJanela(j)">Desativar</ion-button>
                                    }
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
                  <div class="apex-section-head"><h2>{{ editingJanelaId() ? 'Editar janela' : 'Nova janela' }}</h2></div>
                  <div class="log-form-grid">
                    <div class="apex-field-group">
                      <label class="apex-field-label" for="jan-cod">Código <span class="apex-field-req">*</span></label>
                      <input id="jan-cod" type="text" maxlength="40" class="apex-field-control apex-mono" [(ngModel)]="janForm.codigo" placeholder="MANHA-01" />
                    </div>
                    <div class="apex-field-group">
                      <label class="apex-field-label" for="jan-nome">Nome <span class="apex-field-req">*</span></label>
                      <input id="jan-nome" type="text" maxlength="80" class="apex-field-control" [(ngModel)]="janForm.nome" placeholder="Manhã (08h-12h)" />
                    </div>
                    <div class="apex-field-group">
                      <label class="apex-field-label" for="jan-ini">Hora início <span class="apex-field-req">*</span></label>
                      <input id="jan-ini" type="time" class="apex-field-control" [(ngModel)]="janForm.horaInicio" />
                    </div>
                    <div class="apex-field-group">
                      <label class="apex-field-label" for="jan-fim">Hora fim <span class="apex-field-req">*</span></label>
                      <input id="jan-fim" type="time" class="apex-field-control" [(ngModel)]="janForm.horaFim" />
                    </div>
                    <div class="apex-field-group">
                      <label class="apex-field-label" for="jan-mod">Modalidade</label>
                      <select id="jan-mod" class="apex-field-control" [(ngModel)]="janForm.modalidade">
                        <option value="ENTREGA_DOMICILIO">Entrega Domicílio</option>
                        <option value="RETIRADA_EXPEDICAO">Retira Expedição</option>
                        <option value="RETIRADA_IMEDIATA">Retirada no Ato</option>
                      </select>
                    </div>
                    <div class="apex-field-group">
                      <label class="apex-field-label" for="jan-cap-ped">Máx. pedidos <span class="apex-field-req">*</span></label>
                      <input id="jan-cap-ped" type="number" min="1" step="1" class="apex-field-control" [(ngModel)]="janForm.capacidadePedidos" />
                    </div>
                    <div class="apex-field-group">
                      <label class="apex-field-label" for="jan-cap-peso">Máx. peso (kg) <span class="apex-field-req">*</span></label>
                      <input id="jan-cap-peso" type="number" min="0.0001" step="10" class="apex-field-control" [(ngModel)]="janForm.capacidadePesoKg" />
                    </div>
                    <div class="apex-field-group">
                      <label class="apex-field-label" for="jan-cap-vol">Máx. volume (m³) <span class="apex-field-req">*</span></label>
                      <input id="jan-cap-vol" type="number" min="0.000001" step="0.5" class="apex-field-control" [(ngModel)]="janForm.capacidadeVolumeM3" />
                    </div>
                    <div class="apex-field-group span-full">
                      <label class="log-check-row">
                        <input type="checkbox" [(ngModel)]="janForm.ativo" />
                        <span>Janela ativa</span>
                      </label>
                    </div>
                  </div>
                  <div class="log-actions-row">
                    @if (editingJanelaId()) {
                      <ion-button fill="outline" type="button" (click)="resetJanelaForm()">Cancelar</ion-button>
                    }
                    <ion-button type="button" [disabled]="saving() || !canManage()" (click)="saveJanela()">
                      {{ saving() ? 'Salvando...' : (editingJanelaId() ? 'Atualizar janela' : 'Cadastrar janela') }}
                    </ion-button>
                  </div>
                </ion-card-content>
              </ion-card>
            </section>
          }

          @if (tab() === 'bloqueios') {
            <section class="log-grid-2">
              <ion-card class="data-card">
                <ion-card-content class="apex-form-stack">
                  <div class="apex-section-head"><h2>Bloqueios e feriados</h2></div>
                  @if (bloqueios().length === 0) {
                    <apex-empty-state icon="lock-closed-outline" title="Nenhum bloqueio cadastrado" description="Bloqueie datas sem atendimento por feriado, inventário ou manutenção." />
                  } @else {
                    <div class="table-wrap">
                      <table>
                        <thead>
                          <tr>
                            <th>Data</th>
                            <th>Tipo</th>
                            <th>Motivo</th>
                            <th>Status</th>
                            <th>Ações</th>
                          </tr>
                        </thead>
                        <tbody>
                          @for (b of bloqueios(); track b.id ?? b.dataBloqueio) {
                            <tr>
                              <td class="apex-mono">{{ b.dataBloqueio }}</td>
                              <td>{{ b.tipoBloqueio }}</td>
                              <td>{{ b.motivo }}</td>
                              <td>
                                <apex-status-badge [tone]="b.ativo !== false ? 'warning' : 'neutral'">
                                  {{ b.ativo !== false ? 'Ativo' : 'Inativo' }}
                                </apex-status-badge>
                              </td>
                              <td>
                                <div class="table-actions">
                                  @if (canManage()) {
                                    <ion-button size="small" fill="outline" (click)="editBloqueio(b)">Editar</ion-button>
                                    <ion-button size="small" fill="clear" color="danger" (click)="removeBloqueio(b)">Remover</ion-button>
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
                  <div class="apex-section-head"><h2>{{ editingBloqueioId() ? 'Editar bloqueio' : 'Novo bloqueio' }}</h2></div>
                  <div class="log-form-grid">
                    <div class="apex-field-group">
                      <label class="apex-field-label" for="blq-data">Data do bloqueio <span class="apex-field-req">*</span></label>
                      <input id="blq-data" type="date" class="apex-field-control" [(ngModel)]="blqForm.dataBloqueio" />
                    </div>
                    <div class="apex-field-group">
                      <label class="apex-field-label" for="blq-tipo">Tipo</label>
                      <select id="blq-tipo" class="apex-field-control" [(ngModel)]="blqForm.tipoBloqueio">
                        <option value="FERIADO">FERIADO</option>
                        <option value="INVENTARIO">INVENTARIO</option>
                        <option value="MANUTENCAO">MANUTENCAO</option>
                        <option value="OUTRO">OUTRO</option>
                      </select>
                    </div>
                    <div class="apex-field-group">
                      <label class="apex-field-label" for="blq-reg">Região (opcional)</label>
                      <select id="blq-reg" class="apex-field-control" [(ngModel)]="blqForm.regiaoId">
                        <option [ngValue]="null">Toda a filial</option>
                        @for (r of regioes(); track r.id ?? r.codigo) {
                          <option [ngValue]="r.id">{{ r.nome }}</option>
                        }
                      </select>
                    </div>
                    <div class="apex-field-group">
                      <label class="apex-field-label" for="blq-jan">Janela (opcional)</label>
                      <select id="blq-jan" class="apex-field-control" [(ngModel)]="blqForm.janelaId">
                        <option [ngValue]="null">Dia inteiro</option>
                        @for (j of janelas(); track j.id ?? j.codigo) {
                          <option [ngValue]="j.id">{{ j.nome }}</option>
                        }
                      </select>
                    </div>
                    <div class="apex-field-group span-full">
                      <label class="apex-field-label" for="blq-mot">Motivo <span class="apex-field-req">*</span></label>
                      <input id="blq-mot" type="text" maxlength="200" class="apex-field-control" [(ngModel)]="blqForm.motivo" placeholder="Ex.: Feriado nacional" />
                    </div>
                  </div>
                  <div class="log-actions-row">
                    @if (editingBloqueioId()) {
                      <ion-button fill="outline" type="button" (click)="resetBloqueioForm()">Cancelar</ion-button>
                    }
                    <ion-button type="button" [disabled]="saving() || !canManage()" (click)="saveBloqueio()">
                      {{ saving() ? 'Salvando...' : (editingBloqueioId() ? 'Atualizar bloqueio' : 'Cadastrar bloqueio') }}
                    </ion-button>
                  </div>
                </ion-card-content>
              </ion-card>
            </section>
          }

          @if (tab() === 'motivos') {
            <section class="log-grid-2">
              <ion-card class="data-card">
                <ion-card-content class="apex-form-stack">
                  <div class="apex-section-head"><h2>Motivos de ocorrência</h2></div>
                  @if (motivos().length === 0) {
                    <apex-empty-state icon="warning-outline" title="Nenhum motivo cadastrado" description="Padronize os códigos de retorno, ausência e avaria." />
                  } @else {
                    <div class="table-wrap">
                      <table>
                        <thead>
                          <tr>
                            <th>Código / Descrição</th>
                            <th>Categoria</th>
                            <th>Regras</th>
                            <th>Status</th>
                            <th>Ações</th>
                          </tr>
                        </thead>
                        <tbody>
                          @for (mo of motivos(); track mo.id ?? mo.codigo) {
                            <tr>
                              <td>
                                <div class="apex-cell-primary">
                                  <strong class="apex-mono">{{ mo.codigo }}</strong>
                                  <small>{{ mo.descricao }}</small>
                                </div>
                              </td>
                              <td>{{ mo.categoria }}</td>
                              <td>
                                {{ mo.exigeFoto ? 'Foto ' : '' }}{{ mo.permiteReagendamento ? 'Reagenda ' : '' }}{{ mo.geraEstornoEstoque ? 'Estorno estoque' : '' }}
                              </td>
                              <td>
                                <apex-status-badge [tone]="mo.ativo ? 'success' : 'neutral'">
                                  {{ mo.ativo ? 'Ativo' : 'Inativo' }}
                                </apex-status-badge>
                              </td>
                              <td>
                                <div class="table-actions">
                                  @if (canManage()) {
                                    <ion-button size="small" fill="outline" (click)="editMotivo(mo)">Editar</ion-button>
                                    @if (mo.ativo) {
                                      <ion-button size="small" fill="clear" color="danger" (click)="deactivateMotivo(mo)">Desativar</ion-button>
                                    }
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
                  <div class="apex-section-head"><h2>{{ editingMotivoId() ? 'Editar motivo' : 'Novo motivo' }}</h2></div>
                  <div class="log-form-grid">
                    <div class="apex-field-group">
                      <label class="apex-field-label" for="motv-cod">Código <span class="apex-field-req">*</span></label>
                      <input id="motv-cod" type="text" maxlength="40" class="apex-field-control apex-mono" [(ngModel)]="motvForm.codigo" placeholder="AUSENTE" />
                    </div>
                    <div class="apex-field-group">
                      <label class="apex-field-label" for="motv-cat">Categoria</label>
                      <select id="motv-cat" class="apex-field-control" [(ngModel)]="motvForm.categoria">
                        <option value="ENTREGA">ENTREGA</option>
                        <option value="CLIENTE_AUSENTE">CLIENTE_AUSENTE</option>
                        <option value="ENDERECO_INCORRETO">ENDERECO_INCORRETO</option>
                        <option value="RECUSA">RECUSA</option>
                        <option value="AVARIA">AVARIA</option>
                        <option value="ATRASO">ATRASO</option>
                        <option value="OUTRO">OUTRO</option>
                      </select>
                    </div>
                    <div class="apex-field-group span-full">
                      <label class="apex-field-label" for="motv-desc">Descrição <span class="apex-field-req">*</span></label>
                      <input id="motv-desc" type="text" maxlength="160" class="apex-field-control" [(ngModel)]="motvForm.descricao" placeholder="Destinatário ausente no local" />
                    </div>
                    <div class="apex-field-group span-full">
                      <div class="log-chip-list">
                        <label class="log-check-row">
                          <input type="checkbox" [(ngModel)]="motvForm.exigeFoto" />
                          <span>Exige foto</span>
                        </label>
                        <label class="log-check-row">
                          <input type="checkbox" [(ngModel)]="motvForm.permiteReagendamento" />
                          <span>Permite reagendamento</span>
                        </label>
                        <label class="log-check-row">
                          <input type="checkbox" [(ngModel)]="motvForm.geraEstornoEstoque" />
                          <span>Gera estorno de estoque</span>
                        </label>
                        <label class="log-check-row">
                          <input type="checkbox" [(ngModel)]="motvForm.ativo" />
                          <span>Ativo</span>
                        </label>
                      </div>
                    </div>
                  </div>
                  <div class="log-actions-row">
                    @if (editingMotivoId()) {
                      <ion-button fill="outline" type="button" (click)="resetMotivoForm()">Cancelar</ion-button>
                    }
                    <ion-button type="button" [disabled]="saving() || !canManage()" (click)="saveMotivo()">
                      {{ saving() ? 'Salvando...' : (editingMotivoId() ? 'Atualizar motivo' : 'Cadastrar motivo') }}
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
export class LogisticsSettingsPage {
  private readonly api = inject(LogisticsApiService);
  private readonly session = inject(SessionService);
  private readonly dialog = inject(DialogService);
  private readonly toast = inject(ToastService);

  readonly modalLabel = modalidadeLabel;
  readonly breadcrumbs: readonly ApexBreadcrumb[] = [
    { label: 'Início', link: '/' },
    { label: 'Logística e Entregas', link: '/logistics/schedules' },
    { label: 'Parâmetros Logísticos' }
  ];
  readonly canManage = computed(() => this.session.hasAnyRole(LOGISTICS_MANAGE_ROLES));

  readonly tab = signal<SettingsTab>('parametros');
  readonly loading = signal(false);
  readonly saving = signal(false);
  readonly errorMessage = signal('');
  readonly errorTraceId = signal<string | undefined>(undefined);

  readonly janelas = signal<JanelaAtendimento[]>([]);
  readonly bloqueios = signal<BloqueioCalendario[]>([]);
  readonly motivos = signal<MotivoOcorrencia[]>([]);
  readonly regioes = signal<RegiaoEntrega[]>([]);

  readonly editingJanelaId = signal<number | null>(null);
  readonly editingBloqueioId = signal<number | null>(null);
  readonly editingMotivoId = signal<number | null>(null);

  paramForm: LogisticsParametrosFilial = this.defaultParametros();
  janForm: JanelaAtendimento = this.emptyJanela();
  blqForm: BloqueioCalendario = this.emptyBloqueio();
  motvForm: MotivoOcorrencia = this.emptyMotivo();

  constructor() {
    this.loadAll(false);
  }

  loadAll(refresh: boolean): void {
    this.loading.set(true);
    this.errorMessage.set('');
    forkJoin({
      parametros: this.api.getParametros().pipe(catchError(() => of(this.defaultParametros()))),
      janelas: this.api.listJanelas(refresh).pipe(catchError(() => of([] as JanelaAtendimento[]))),
      bloqueios: this.api.listBloqueios(refresh).pipe(catchError(() => of([] as BloqueioCalendario[]))),
      motivos: this.api.listMotivosOcorrencia(refresh).pipe(catchError(() => of([] as MotivoOcorrencia[]))),
      regioes: this.api.listRegioes(refresh).pipe(catchError(() => of([] as RegiaoEntrega[])))
    })
      .pipe(finalize(() => this.loading.set(false)))
      .subscribe(({ parametros, janelas, bloqueios, motivos, regioes }) => {
        this.paramForm = { ...this.defaultParametros(), ...parametros };
        this.janelas.set(janelas);
        this.bloqueios.set(bloqueios);
        this.motivos.set(motivos);
        this.regioes.set(regioes);
      });
  }

  saveParametros(): void {
    this.saving.set(true);
    this.errorMessage.set('');
    const payload: Partial<LogisticsParametrosFilial> = {
      politicaEstoque: this.paramForm.politicaEstoque,
      reservarPreCaixa: this.paramForm.reservarPreCaixa,
      exigirConferenciaCega: this.paramForm.exigirConferenciaCega,
      bloquearSobrecargaVeiculo: this.paramForm.bloquearSobrecargaVeiculo,
      toleranciaSobrecargaPct: Number(this.paramForm.toleranciaSobrecargaPct || 0),
      permitirAgendamentoParcial: this.paramForm.permitirAgendamentoParcial,
      prazoMinimoHorasAgendamento: Math.max(0, Math.trunc(Number(this.paramForm.prazoMinimoHorasAgendamento || 0))),
      prazoValidadeRetiradaDias: Math.max(1, Math.trunc(Number(this.paramForm.prazoValidadeRetiradaDias || 1))),
      slaSeparacaoMinutos: Math.max(5, Math.trunc(Number(this.paramForm.slaSeparacaoMinutos || 5))),
      slaExpedicaoMinutos: Math.max(5, Math.trunc(Number(this.paramForm.slaExpedicaoMinutos || 5))),
      pesoLimiteRetiradaImediataKg: Number(this.paramForm.pesoLimiteRetiradaImediataKg || 0),
      volumeLimiteRetiradaImediataM3: Number(this.paramForm.volumeLimiteRetiradaImediataM3 || 0)
    };
    this.api
      .saveParametros(payload)
      .pipe(
        catchError((err) => {
          const parsed = parseApiError(err, 'Não foi possível salvar os parâmetros logísticos.');
          this.errorMessage.set(parsed.message);
          this.errorTraceId.set(parsed.traceId);
          return of(null);
        }),
        finalize(() => this.saving.set(false))
      )
      .subscribe((saved) => {
        if (!saved) return;
        this.paramForm = { ...this.defaultParametros(), ...saved };
        this.toast.success('Parâmetros logísticos da filial salvos.');
      });
  }

  editJanela(j: JanelaAtendimento): void {
    this.editingJanelaId.set(j.id ?? null);
    this.janForm = { ...j };
  }

  resetJanelaForm(): void {
    this.editingJanelaId.set(null);
    this.janForm = this.emptyJanela();
  }

  saveJanela(): void {
    if (!this.janForm.codigo.trim() || !this.janForm.nome.trim() || !this.janForm.horaInicio || !this.janForm.horaFim) {
      this.toast.warning('Informe código, nome e horários da janela.');
      return;
    }
    const id = this.editingJanelaId();
    const payload: Partial<JanelaAtendimento> = {
      codigo: this.janForm.codigo.trim().toUpperCase(),
      nome: this.janForm.nome.trim(),
      horaInicio: this.janForm.horaInicio,
      horaFim: this.janForm.horaFim,
      modalidade: this.janForm.modalidade ?? 'ENTREGA_DOMICILIO',
      capacidadePedidos: Math.max(1, Math.trunc(Number(this.janForm.capacidadePedidos || 1))),
      capacidadePesoKg: Number(this.janForm.capacidadePesoKg || 0),
      capacidadeVolumeM3: Number(this.janForm.capacidadeVolumeM3 || 0),
      ativo: this.janForm.ativo
    };
    this.saving.set(true);
    const req$ = id ? this.api.updateJanela(id, payload) : this.api.createJanela(payload);
    req$
      .pipe(
        catchError((err) => {
          const parsed = parseApiError(err, 'Falha ao salvar janela.');
          this.errorMessage.set(parsed.message);
          this.errorTraceId.set(parsed.traceId);
          return of(null);
        }),
        finalize(() => this.saving.set(false))
      )
      .subscribe((saved) => {
        if (!saved) return;
        this.toast.success(id ? 'Janela atualizada.' : 'Janela cadastrada.');
        this.resetJanelaForm();
        this.loadAll(true);
      });
  }

  async deactivateJanela(j: JanelaAtendimento): Promise<void> {
    if (!j.id) return;
    const ok = await this.dialog.confirm({
      title: `Desativar janela ${j.nome}?`,
      message: 'A janela ficará inativa para novos agendamentos.',
      confirmLabel: 'Desativar',
      cancelLabel: 'Cancelar',
      tone: 'danger'
    });
    if (!ok) return;
    this.api.deleteJanela(j.id).subscribe(() => {
      this.toast.success('Janela desativada.');
      this.loadAll(true);
    });
  }

  editBloqueio(b: BloqueioCalendario): void {
    this.editingBloqueioId.set(b.id ?? null);
    this.blqForm = { ...b };
  }

  resetBloqueioForm(): void {
    this.editingBloqueioId.set(null);
    this.blqForm = this.emptyBloqueio();
  }

  saveBloqueio(): void {
    if (!this.blqForm.dataBloqueio || !this.blqForm.motivo.trim()) {
      this.toast.warning('Informe a data e o motivo do bloqueio.');
      return;
    }
    const id = this.editingBloqueioId();
    const payload: Partial<BloqueioCalendario> = {
      dataBloqueio: this.blqForm.dataBloqueio,
      janelaId: this.blqForm.janelaId ?? null,
      regiaoId: this.blqForm.regiaoId ?? null,
      motivo: this.blqForm.motivo.trim(),
      tipoBloqueio: this.blqForm.tipoBloqueio
    };
    this.saving.set(true);
    const req$ = id ? this.api.updateBloqueio(id, payload) : this.api.createBloqueio(payload);
    req$
      .pipe(
        catchError((err) => {
          const parsed = parseApiError(err, 'Falha ao salvar bloqueio.');
          this.errorMessage.set(parsed.message);
          this.errorTraceId.set(parsed.traceId);
          return of(null);
        }),
        finalize(() => this.saving.set(false))
      )
      .subscribe((saved) => {
        if (!saved) return;
        this.toast.success(id ? 'Bloqueio atualizado.' : 'Bloqueio cadastrado.');
        this.resetBloqueioForm();
        this.loadAll(true);
      });
  }

  async removeBloqueio(b: BloqueioCalendario): Promise<void> {
    if (!b.id) return;
    const ok = await this.dialog.confirm({
      title: `Remover bloqueio de ${b.dataBloqueio}?`,
      message: 'A data voltará a ficar disponível no calendário logístico.',
      confirmLabel: 'Remover',
      cancelLabel: 'Cancelar',
      tone: 'danger'
    });
    if (!ok) return;
    this.api.deleteBloqueio(b.id).subscribe(() => {
      this.toast.success('Bloqueio removido.');
      this.loadAll(true);
    });
  }

  editMotivo(m: MotivoOcorrencia): void {
    this.editingMotivoId.set(m.id ?? null);
    this.motvForm = { ...m };
  }

  resetMotivoForm(): void {
    this.editingMotivoId.set(null);
    this.motvForm = this.emptyMotivo();
  }

  saveMotivo(): void {
    if (!this.motvForm.codigo.trim() || !this.motvForm.descricao.trim()) {
      this.toast.warning('Informe código e descrição do motivo.');
      return;
    }
    const id = this.editingMotivoId();
    const payload: Partial<MotivoOcorrencia> = {
      codigo: this.motvForm.codigo.trim().toUpperCase(),
      descricao: this.motvForm.descricao.trim(),
      categoria: this.motvForm.categoria,
      exigeFoto: this.motvForm.exigeFoto,
      permiteReagendamento: this.motvForm.permiteReagendamento,
      geraEstornoEstoque: this.motvForm.geraEstornoEstoque,
      ativo: this.motvForm.ativo
    };
    this.saving.set(true);
    const req$ = id
      ? this.api.updateMotivoOcorrencia(id, payload)
      : this.api.createMotivoOcorrencia(payload);
    req$
      .pipe(
        catchError((err) => {
          const parsed = parseApiError(err, 'Falha ao salvar motivo de ocorrência.');
          this.errorMessage.set(parsed.message);
          this.errorTraceId.set(parsed.traceId);
          return of(null);
        }),
        finalize(() => this.saving.set(false))
      )
      .subscribe((saved) => {
        if (!saved) return;
        this.toast.success(id ? 'Motivo atualizado.' : 'Motivo cadastrado.');
        this.resetMotivoForm();
        this.loadAll(true);
      });
  }

  async deactivateMotivo(m: MotivoOcorrencia): Promise<void> {
    if (!m.id) return;
    const ok = await this.dialog.confirm({
      title: `Desativar motivo ${m.codigo}?`,
      message: 'O motivo deixará de aparecer para novas ocorrências.',
      confirmLabel: 'Desativar',
      cancelLabel: 'Cancelar',
      tone: 'danger'
    });
    if (!ok) return;
    this.api.deleteMotivoOcorrencia(m.id).subscribe(() => {
      this.toast.success('Motivo desativado.');
      this.loadAll(true);
    });
  }

  private defaultParametros(): LogisticsParametrosFilial {
    return {
      politicaEstoque: 'BAIXA_CAIXA_COM_CUSTODIA',
      reservarPreCaixa: true,
      exigirConferenciaCega: false,
      bloquearSobrecargaVeiculo: true,
      toleranciaSobrecargaPct: 0,
      permitirAgendamentoParcial: true,
      prazoMinimoHorasAgendamento: 2,
      prazoValidadeRetiradaDias: 7,
      slaSeparacaoMinutos: 120,
      slaExpedicaoMinutos: 60,
      pesoLimiteRetiradaImediataKg: 30,
      volumeLimiteRetiradaImediataM3: 0.15
    };
  }

  private emptyJanela(): JanelaAtendimento {
    return {
      codigo: '',
      nome: '',
      horaInicio: '08:00',
      horaFim: '12:00',
      modalidade: 'ENTREGA_DOMICILIO',
      capacidadePedidos: 15,
      capacidadePesoKg: 3000,
      capacidadeVolumeM3: 20,
      ativo: true
    };
  }

  private emptyBloqueio(): BloqueioCalendario {
    return {
      dataBloqueio: new Date().toISOString().slice(0, 10),
      janelaId: null,
      regiaoId: null,
      motivo: '',
      tipoBloqueio: 'FERIADO',
      ativo: true
    };
  }

  private emptyMotivo(): MotivoOcorrencia {
    return {
      codigo: '',
      descricao: '',
      categoria: 'CLIENTE_AUSENTE',
      exigeFoto: true,
      permiteReagendamento: true,
      geraEstornoEstoque: false,
      ativo: true
    };
  }
}
