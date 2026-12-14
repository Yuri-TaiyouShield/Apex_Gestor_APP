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
  EnderecoEstoque,
  RegiaoEntrega,
  RotaBairro,
  RotaEntrega
} from '../../core/models/logistics.models';
import { SessionService } from '../../core/session.service';
import { DialogService } from '../../core/ui/dialog.service';
import { ToastService } from '../../core/ui/toast.service';
import { currency } from '../../core/view-utils';
import {
  ApexBreadcrumb,
  ApexEmptyStateComponent,
  ApexErrorSummaryComponent,
  ApexPageHeaderComponent,
  ApexSkeletonComponent,
  ApexStatusBadgeComponent
} from '../../shared/ui';
import { LOGISTICS_FLEET_ROLES, LOGISTICS_MANAGE_ROLES } from './logistics.constants';

type RoutesTab = 'regioes' | 'rotas' | 'enderecos';

const TIPO_AREA_OPTIONS = ['EXPEDICAO', 'AREA_VENDA', 'ESTOQUE_GERAL', 'PESADOS', 'FRAGEIS', 'DOCA'] as const;
const TURNO_OPTIONS = ['MANHA', 'TARDE', 'NOITE', 'INTEGRAL'] as const;

@Component({
  selector: 'app-logistics-routes',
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
          title="Regiões, Rotas e Endereçamento Físico"
          subtitle="Configure áreas de cobertura por CEP/cidade, roteiros com bairros estruturados e endereços de picking no depósito."
          [breadcrumbs]="breadcrumbs"
        >
          <ion-button fill="outline" type="button" (click)="loadAll(true)" [disabled]="loading()">
            <ion-icon slot="start" name="sync-outline" aria-hidden="true"></ion-icon>
            Atualizar
          </ion-button>
        </apex-page-header>

        <nav class="log-tabs" role="tablist" aria-label="Configuração territorial e depósito">
          <button
            type="button"
            role="tab"
            class="log-tab-btn"
            [class.is-active]="tab() === 'regioes'"
            [attr.aria-selected]="tab() === 'regioes'"
            (click)="tab.set('regioes')"
          >
            <ion-icon name="map-outline" aria-hidden="true"></ion-icon>
            Regiões ({{ regioes().length }})
          </button>
          <button
            type="button"
            role="tab"
            class="log-tab-btn"
            [class.is-active]="tab() === 'rotas'"
            [attr.aria-selected]="tab() === 'rotas'"
            (click)="tab.set('rotas')"
          >
            <ion-icon name="navigate-outline" aria-hidden="true"></ion-icon>
            Rotas ({{ rotas().length }})
          </button>
          <button
            type="button"
            role="tab"
            class="log-tab-btn"
            [class.is-active]="tab() === 'enderecos'"
            [attr.aria-selected]="tab() === 'enderecos'"
            (click)="tab.set('enderecos')"
          >
            <ion-icon name="location-outline" aria-hidden="true"></ion-icon>
            Endereçamento Físico ({{ enderecosEstoque().length }})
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
              <apex-skeleton height="24px" width="38%" />
              <apex-skeleton height="48px" width="100%" />
            </ion-card-content>
          </ion-card>
        } @else {
          @if (tab() === 'regioes') {
            <section class="log-grid-2">
              <ion-card class="data-card">
                <ion-card-content class="apex-form-stack">
                  <div class="apex-section-head"><h2>Regiões de entrega</h2></div>
                  @if (regioes().length === 0) {
                    <apex-empty-state icon="map-outline" title="Nenhuma região cadastrada" description="Crie regiões com código, faixa de CEP, frete base e capacidades." />
                  } @else {
                    <div class="table-wrap">
                      <table>
                        <thead>
                          <tr>
                            <th>Região</th>
                            <th>Cidade / CEP</th>
                            <th>Frete / Prazo / Cap.</th>
                            <th>Status</th>
                            <th>Ações</th>
                          </tr>
                        </thead>
                        <tbody>
                          @for (r of regioes(); track r.id ?? r.codigo) {
                            <tr>
                              <td>
                                <div class="apex-cell-primary">
                                  <strong>{{ r.nome }}</strong>
                                  <small class="apex-mono">{{ r.codigo }}</small>
                                </div>
                              </td>
                              <td>
                                <div class="apex-cell-primary">
                                  <span>{{ r.cidade || '-' }}{{ r.uf ? '/' + r.uf : '' }}</span>
                                  <small class="apex-mono">{{ r.cepInicio || '-' }} a {{ r.cepFim || '-' }}</small>
                                </div>
                              </td>
                              <td>
                                <div class="apex-cell-primary">
                                  <span>{{ money(r.valorFreteBase) }} · {{ r.prazoPadraoDias }}d</span>
                                  <small>{{ r.capacidadePadraoPedidos }} ped. · {{ r.capacidadePadraoPesoKg }} kg · {{ r.capacidadePadraoVolumeM3 }} m³</small>
                                </div>
                              </td>
                              <td>
                                <apex-status-badge [tone]="r.ativo ? 'success' : 'neutral'">
                                  {{ r.ativo ? 'Ativa' : 'Inativa' }}
                                </apex-status-badge>
                              </td>
                              <td>
                                <div class="table-actions">
                                  @if (canManageConfig()) {
                                    <ion-button size="small" fill="outline" (click)="editRegiao(r)">Editar</ion-button>
                                    @if (r.ativo) {
                                      <ion-button size="small" fill="clear" color="danger" (click)="deactivateRegiao(r)">Desativar</ion-button>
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
                  <div class="apex-section-head"><h2>{{ editingRegiaoId() ? 'Editar região' : 'Nova região' }}</h2></div>
                  <div class="log-form-grid">
                    <div class="apex-field-group">
                      <label class="apex-field-label" for="reg-cod">Código <span class="apex-field-req">*</span></label>
                      <input id="reg-cod" type="text" maxlength="40" class="apex-field-control apex-mono" [(ngModel)]="regForm.codigo" placeholder="ZS-01" />
                    </div>
                    <div class="apex-field-group">
                      <label class="apex-field-label" for="reg-nome">Nome <span class="apex-field-req">*</span></label>
                      <input id="reg-nome" type="text" maxlength="120" class="apex-field-control" [(ngModel)]="regForm.nome" placeholder="Zona Sul" />
                    </div>
                    <div class="apex-field-group">
                      <label class="apex-field-label" for="reg-cid">Cidade</label>
                      <input id="reg-cid" type="text" maxlength="80" class="apex-field-control" [(ngModel)]="regForm.cidade" placeholder="Brasília" />
                    </div>
                    <div class="apex-field-group">
                      <label class="apex-field-label" for="reg-uf">UF</label>
                      <input id="reg-uf" type="text" maxlength="2" class="apex-field-control apex-mono" [(ngModel)]="regForm.uf" placeholder="DF" />
                    </div>
                    <div class="apex-field-group">
                      <label class="apex-field-label" for="reg-cepi">CEP inicial</label>
                      <input id="reg-cepi" type="text" maxlength="10" class="apex-field-control apex-mono" [(ngModel)]="regForm.cepInicio" placeholder="70000-000" />
                    </div>
                    <div class="apex-field-group">
                      <label class="apex-field-label" for="reg-cepf">CEP final</label>
                      <input id="reg-cepf" type="text" maxlength="10" class="apex-field-control apex-mono" [(ngModel)]="regForm.cepFim" placeholder="70999-999" />
                    </div>
                    <div class="apex-field-group">
                      <label class="apex-field-label" for="reg-frete">Frete base (R$)</label>
                      <input id="reg-frete" type="number" min="0" step="0.01" class="apex-field-control" [(ngModel)]="regForm.valorFreteBase" />
                    </div>
                    <div class="apex-field-group">
                      <label class="apex-field-label" for="reg-prazo">Prazo padrão (dias)</label>
                      <input id="reg-prazo" type="number" min="0" step="1" class="apex-field-control" [(ngModel)]="regForm.prazoPadraoDias" />
                    </div>
                    <div class="apex-field-group">
                      <label class="apex-field-label" for="reg-cap-ped">Cap. padrão pedidos</label>
                      <input id="reg-cap-ped" type="number" min="1" step="1" class="apex-field-control" [(ngModel)]="regForm.capacidadePadraoPedidos" />
                    </div>
                    <div class="apex-field-group">
                      <label class="apex-field-label" for="reg-cap-peso">Cap. padrão peso (kg)</label>
                      <input id="reg-cap-peso" type="number" min="0.0001" step="10" class="apex-field-control" [(ngModel)]="regForm.capacidadePadraoPesoKg" />
                    </div>
                    <div class="apex-field-group">
                      <label class="apex-field-label" for="reg-cap-vol">Cap. padrão volume (m³)</label>
                      <input id="reg-cap-vol" type="number" min="0.000001" step="0.5" class="apex-field-control" [(ngModel)]="regForm.capacidadePadraoVolumeM3" />
                    </div>
                    <div class="apex-field-group span-full">
                      <label class="log-check-row">
                        <input type="checkbox" [(ngModel)]="regForm.ativo" />
                        <span>Região ativa para agendamento</span>
                      </label>
                    </div>
                  </div>
                  <div class="log-actions-row">
                    @if (editingRegiaoId()) {
                      <ion-button fill="outline" type="button" (click)="resetRegiaoForm()">Cancelar</ion-button>
                    }
                    <ion-button type="button" [disabled]="saving() || !canManageConfig()" (click)="saveRegiao()">
                      {{ saving() ? 'Salvando...' : (editingRegiaoId() ? 'Atualizar região' : 'Cadastrar região') }}
                    </ion-button>
                  </div>
                </ion-card-content>
              </ion-card>
            </section>
          }

          @if (tab() === 'rotas') {
            <section class="log-grid-2">
              <ion-card class="data-card">
                <ion-card-content class="apex-form-stack">
                  <div class="apex-section-head"><h2>Rotas de entrega</h2></div>
                  @if (rotas().length === 0) {
                    <apex-empty-state icon="navigate-outline" title="Nenhuma rota cadastrada" description="Configure rotas por código, turno, dias de operação e bairros atendidos." />
                  } @else {
                    <div class="table-wrap">
                      <table>
                        <thead>
                          <tr>
                            <th>Rota / Região</th>
                            <th>Bairros atendidos</th>
                            <th>Operação</th>
                            <th>Status</th>
                            <th>Ações</th>
                          </tr>
                        </thead>
                        <tbody>
                          @for (rt of rotas(); track rt.id ?? rt.codigo) {
                            <tr>
                              <td>
                                <div class="apex-cell-primary">
                                  <strong>{{ rt.nome }}</strong>
                                  <small class="apex-mono">{{ rt.codigo }}{{ regionNameById(rt.regiaoId) ? ' · ' + regionNameById(rt.regiaoId) : '' }}</small>
                                </div>
                              </td>
                              <td>{{ formatBairrosLabel(rt.bairros) }}</td>
                              <td>
                                <div class="apex-cell-primary">
                                  <span>{{ rt.turnoPadrao || 'MANHA' }} · {{ rt.diasSemana || '-' }}</span>
                                  <small>{{ rt.distanciaEstimadaKm ?? 0 }} km · {{ rt.tempoEstimadoMin ?? 0 }} min</small>
                                </div>
                              </td>
                              <td>
                                <apex-status-badge [tone]="rt.ativo ? 'success' : 'neutral'">
                                  {{ rt.ativo ? 'Ativa' : 'Inativa' }}
                                </apex-status-badge>
                              </td>
                              <td>
                                <div class="table-actions">
                                  @if (canManageRotas()) {
                                    <ion-button size="small" fill="outline" (click)="editRota(rt)">Editar</ion-button>
                                    @if (rt.ativo) {
                                      <ion-button size="small" fill="clear" color="danger" (click)="deactivateRota(rt)">Desativar</ion-button>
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
                  <div class="apex-section-head"><h2>{{ editingRotaId() ? 'Editar rota' : 'Nova rota' }}</h2></div>
                  <div class="log-form-grid">
                    <div class="apex-field-group">
                      <label class="apex-field-label" for="rota-cod">Código <span class="apex-field-req">*</span></label>
                      <input id="rota-cod" type="text" maxlength="40" class="apex-field-control apex-mono" [(ngModel)]="rotaForm.codigo" placeholder="RT-NORTE" />
                    </div>
                    <div class="apex-field-group">
                      <label class="apex-field-label" for="rota-nome">Nome da rota <span class="apex-field-req">*</span></label>
                      <input id="rota-nome" type="text" maxlength="120" class="apex-field-control" [(ngModel)]="rotaForm.nome" placeholder="Rota Eixo Norte" />
                    </div>
                    <div class="apex-field-group">
                      <label class="apex-field-label" for="rota-regiao">Região</label>
                      <select id="rota-regiao" class="apex-field-control" [(ngModel)]="rotaForm.regiaoId">
                        <option [ngValue]="null">Sem região específica</option>
                        @for (r of regioes(); track r.id ?? r.codigo) {
                          <option [ngValue]="r.id">{{ r.nome }}</option>
                        }
                      </select>
                    </div>
                    <div class="apex-field-group">
                      <label class="apex-field-label" for="rota-turno">Turno padrão</label>
                      <select id="rota-turno" class="apex-field-control" [(ngModel)]="rotaForm.turnoPadrao">
                        @for (t of turnoOptions; track t) {
                          <option [value]="t">{{ t }}</option>
                        }
                      </select>
                    </div>
                    <div class="apex-field-group">
                      <label class="apex-field-label" for="rota-dias">Dias da semana</label>
                      <input id="rota-dias" type="text" maxlength="40" class="apex-field-control apex-mono" [(ngModel)]="rotaForm.diasSemana" placeholder="SEG,TER,QUA,QUI,SEX,SAB" />
                    </div>
                    <div class="apex-field-group">
                      <label class="apex-field-label" for="rota-dist">Distância estimada (km)</label>
                      <input id="rota-dist" type="number" min="0" step="0.5" class="apex-field-control" [(ngModel)]="rotaForm.distanciaEstimadaKm" />
                    </div>
                    <div class="apex-field-group">
                      <label class="apex-field-label" for="rota-tempo">Tempo estimado (min)</label>
                      <input id="rota-tempo" type="number" min="0" step="5" class="apex-field-control" [(ngModel)]="rotaForm.tempoEstimadoMin" />
                    </div>

                    <div class="apex-field-group span-full">
                      <div class="apex-section-head">
                        <span class="apex-field-label">Bairros atendidos ({{ rotaForm.bairros.length }})</span>
                        <ion-button size="small" fill="outline" type="button" (click)="addRotaBairro()">+ Adicionar bairro</ion-button>
                      </div>
                      @for (b of rotaForm.bairros; track $index; let idx = $index) {
                        <div class="log-form-grid">
                          <input type="text" maxlength="100" class="apex-field-control" placeholder="Bairro *" [(ngModel)]="b.bairro" [attr.aria-label]="'Bairro ' + (idx + 1)" />
                          <input type="text" maxlength="80" class="apex-field-control" placeholder="Cidade *" [(ngModel)]="b.cidade" [attr.aria-label]="'Cidade ' + (idx + 1)" />
                          <input type="text" maxlength="2" class="apex-field-control apex-mono" placeholder="UF *" [(ngModel)]="b.uf" [attr.aria-label]="'UF ' + (idx + 1)" />
                          <input type="text" maxlength="10" class="apex-field-control apex-mono" placeholder="Prefixo CEP" [(ngModel)]="b.cepPrefixo" [attr.aria-label]="'Prefixo CEP ' + (idx + 1)" />
                          <input type="number" min="1" step="1" class="apex-field-control" placeholder="Ordem" [(ngModel)]="b.ordemAtendimento" [attr.aria-label]="'Ordem ' + (idx + 1)" />
                          <ion-button size="small" fill="clear" color="danger" type="button" (click)="removeRotaBairro(idx)">Remover</ion-button>
                        </div>
                      }
                    </div>

                    <div class="apex-field-group span-full">
                      <label class="log-check-row">
                        <input type="checkbox" [(ngModel)]="rotaForm.ativo" />
                        <span>Rota ativa</span>
                      </label>
                    </div>
                  </div>
                  <div class="log-actions-row">
                    @if (editingRotaId()) {
                      <ion-button fill="outline" type="button" (click)="resetRotaForm()">Cancelar</ion-button>
                    }
                    <ion-button type="button" [disabled]="saving() || !canManageRotas()" (click)="saveRota()">
                      {{ saving() ? 'Salvando...' : (editingRotaId() ? 'Atualizar rota' : 'Cadastrar rota') }}
                    </ion-button>
                  </div>
                </ion-card-content>
              </ion-card>
            </section>
          }

          @if (tab() === 'enderecos') {
            <section class="log-grid-2">
              <ion-card class="data-card">
                <ion-card-content class="apex-form-stack">
                  <div class="apex-section-head"><h2>Endereçamento físico do depósito</h2></div>
                  @if (enderecosEstoque().length === 0) {
                    <apex-empty-state icon="location-outline" title="Nenhum endereço de depósito cadastrado" description="Mapeie depósito, rua, prédio, nível, apartamento, tipo de área e ordem de picking." />
                  } @else {
                    <div class="table-wrap">
                      <table>
                        <thead>
                          <tr>
                            <th>Código</th>
                            <th>Posição (Dep/Rua/Préd/Nív/Apt)</th>
                            <th>Área / Picking</th>
                            <th>Status</th>
                            <th>Ações</th>
                          </tr>
                        </thead>
                        <tbody>
                          @for (e of enderecosEstoque(); track e.id ?? e.codigo) {
                            <tr>
                              <td class="apex-mono"><strong>{{ e.codigo }}</strong></td>
                              <td>
                                {{ e.deposito }} / {{ e.rua }}{{ e.predio ? ' / ' + e.predio : '' }}{{ e.nivel ? ' / ' + e.nivel : '' }}{{ e.apartamento ? ' / ' + e.apartamento : '' }}
                              </td>
                              <td>
                                <div class="apex-cell-primary">
                                  <span>{{ e.tipoArea }}</span>
                                  <small class="apex-mono">Ordem #{{ e.ordemPicking }}</small>
                                </div>
                              </td>
                              <td>
                                <apex-status-badge [tone]="e.ativo ? 'success' : 'neutral'">
                                  {{ e.ativo ? 'Ativo' : 'Inativo' }}
                                </apex-status-badge>
                              </td>
                              <td>
                                <div class="table-actions">
                                  @if (canManageConfig()) {
                                    <ion-button size="small" fill="outline" (click)="editEndereco(e)">Editar</ion-button>
                                    @if (e.ativo) {
                                      <ion-button size="small" fill="clear" color="danger" (click)="deactivateEndereco(e)">Desativar</ion-button>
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
                  <div class="apex-section-head"><h2>{{ editingEnderecoId() ? 'Editar endereço físico' : 'Novo endereço físico' }}</h2></div>
                  <div class="log-form-grid">
                    <div class="apex-field-group">
                      <label class="apex-field-label" for="end-cod">Código <span class="apex-field-req">*</span></label>
                      <input id="end-cod" type="text" maxlength="40" class="apex-field-control apex-mono" [(ngModel)]="endForm.codigo" placeholder="DEP1-R01-P02-N1" />
                    </div>
                    <div class="apex-field-group">
                      <label class="apex-field-label" for="end-dep">Depósito</label>
                      <input id="end-dep" type="text" maxlength="60" class="apex-field-control" [(ngModel)]="endForm.deposito" placeholder="PRINCIPAL" />
                    </div>
                    <div class="apex-field-group">
                      <label class="apex-field-label" for="end-rua">Rua <span class="apex-field-req">*</span></label>
                      <input id="end-rua" type="text" maxlength="30" class="apex-field-control" [(ngModel)]="endForm.rua" placeholder="R01" />
                    </div>
                    <div class="apex-field-group">
                      <label class="apex-field-label" for="end-predio">Prédio</label>
                      <input id="end-predio" type="text" maxlength="30" class="apex-field-control" [(ngModel)]="endForm.predio" placeholder="P01" />
                    </div>
                    <div class="apex-field-group">
                      <label class="apex-field-label" for="end-nivel">Nível</label>
                      <input id="end-nivel" type="text" maxlength="30" class="apex-field-control" [(ngModel)]="endForm.nivel" placeholder="N01" />
                    </div>
                    <div class="apex-field-group">
                      <label class="apex-field-label" for="end-apt">Apartamento</label>
                      <input id="end-apt" type="text" maxlength="30" class="apex-field-control" [(ngModel)]="endForm.apartamento" placeholder="A01" />
                    </div>
                    <div class="apex-field-group">
                      <label class="apex-field-label" for="end-area">Tipo de área</label>
                      <select id="end-area" class="apex-field-control" [(ngModel)]="endForm.tipoArea">
                        @for (a of tipoAreaOptions; track a) {
                          <option [value]="a">{{ a }}</option>
                        }
                      </select>
                    </div>
                    <div class="apex-field-group">
                      <label class="apex-field-label" for="end-ordem">Ordem picking</label>
                      <input id="end-ordem" type="number" min="1" step="1" class="apex-field-control" [(ngModel)]="endForm.ordemPicking" />
                    </div>
                    <div class="apex-field-group">
                      <label class="apex-field-label" for="end-cap-peso">Cap. peso (kg)</label>
                      <input id="end-cap-peso" type="number" min="0" step="1" class="apex-field-control" [(ngModel)]="endForm.capacidadePesoKg" />
                    </div>
                    <div class="apex-field-group">
                      <label class="apex-field-label" for="end-cap-vol">Cap. volume (m³)</label>
                      <input id="end-cap-vol" type="number" min="0" step="0.1" class="apex-field-control" [(ngModel)]="endForm.capacidadeVolumeM3" />
                    </div>
                    <div class="apex-field-group span-full">
                      <label class="log-check-row">
                        <input type="checkbox" [(ngModel)]="endForm.ativo" />
                        <span>Endereço ativo para picking</span>
                      </label>
                    </div>
                  </div>
                  <div class="log-actions-row">
                    @if (editingEnderecoId()) {
                      <ion-button fill="outline" type="button" (click)="resetEnderecoForm()">Cancelar</ion-button>
                    }
                    <ion-button type="button" [disabled]="saving() || !canManageConfig()" (click)="saveEndereco()">
                      {{ saving() ? 'Salvando...' : (editingEnderecoId() ? 'Atualizar endereço' : 'Cadastrar endereço') }}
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
export class LogisticsRoutesPage {
  private readonly api = inject(LogisticsApiService);
  private readonly session = inject(SessionService);
  private readonly dialog = inject(DialogService);
  private readonly toast = inject(ToastService);

  readonly money = currency;
  readonly tipoAreaOptions = TIPO_AREA_OPTIONS;
  readonly turnoOptions = TURNO_OPTIONS;
  readonly breadcrumbs: readonly ApexBreadcrumb[] = [
    { label: 'Início', link: '/' },
    { label: 'Logística e Entregas', link: '/logistics/schedules' },
    { label: 'Regiões e Depósito' }
  ];
  readonly canManageConfig = computed(() => this.session.hasAnyRole(LOGISTICS_MANAGE_ROLES));
  readonly canManageRotas = computed(() => this.session.hasAnyRole(LOGISTICS_FLEET_ROLES));

  readonly tab = signal<RoutesTab>('regioes');
  readonly loading = signal(false);
  readonly saving = signal(false);
  readonly errorMessage = signal('');
  readonly errorTraceId = signal<string | undefined>(undefined);

  readonly regioes = signal<RegiaoEntrega[]>([]);
  readonly rotas = signal<RotaEntrega[]>([]);
  readonly enderecosEstoque = signal<EnderecoEstoque[]>([]);

  readonly editingRegiaoId = signal<number | null>(null);
  readonly editingRotaId = signal<number | null>(null);
  readonly editingEnderecoId = signal<number | null>(null);

  regForm: RegiaoEntrega = this.emptyRegiao();
  rotaForm: RotaEntrega = this.emptyRota();
  endForm: EnderecoEstoque = this.emptyEndereco();

  constructor() {
    this.loadAll(false);
  }

  loadAll(refresh: boolean): void {
    this.loading.set(true);
    this.errorMessage.set('');
    forkJoin({
      regioes: this.api.listRegioes(refresh).pipe(catchError(() => of([] as RegiaoEntrega[]))),
      rotas: this.api.listRotas(refresh).pipe(catchError(() => of([] as RotaEntrega[]))),
      enderecos: this.api.listEnderecosEstoque(refresh).pipe(catchError(() => of([] as EnderecoEstoque[])))
    })
      .pipe(finalize(() => this.loading.set(false)))
      .subscribe(({ regioes, rotas, enderecos }) => {
        this.regioes.set(regioes);
        this.rotas.set(rotas);
        this.enderecosEstoque.set(enderecos);
      });
  }

  regionNameById(regiaoId?: number | null): string {
    if (!regiaoId) return '';
    return this.regioes().find((r) => r.id === regiaoId)?.nome ?? '';
  }

  formatBairrosLabel(bairros?: RotaBairro[]): string {
    if (!bairros?.length) return '-';
    return bairros.map((b) => `${b.bairro} (${b.cidade}/${b.uf})`).join(', ');
  }

  addRotaBairro(): void {
    const reg = this.regioes().find((r) => r.id === this.rotaForm.regiaoId);
    this.rotaForm.bairros = [
      ...this.rotaForm.bairros,
      {
        bairro: '',
        cidade: reg?.cidade ?? '',
        uf: reg?.uf ?? '',
        cepPrefixo: '',
        ordemAtendimento: this.rotaForm.bairros.length + 1
      }
    ];
  }

  removeRotaBairro(index: number): void {
    this.rotaForm.bairros = this.rotaForm.bairros.filter((_, idx) => idx !== index);
  }

  editRegiao(r: RegiaoEntrega): void {
    this.editingRegiaoId.set(r.id ?? null);
    this.regForm = { ...r };
  }

  resetRegiaoForm(): void {
    this.editingRegiaoId.set(null);
    this.regForm = this.emptyRegiao();
  }

  saveRegiao(): void {
    if (!this.regForm.codigo.trim() || !this.regForm.nome.trim()) {
      this.toast.warning('Informe código e nome da região.');
      return;
    }
    const id = this.editingRegiaoId();
    const payload: Partial<RegiaoEntrega> = {
      codigo: this.regForm.codigo.trim().toUpperCase(),
      nome: this.regForm.nome.trim(),
      cidade: this.regForm.cidade?.trim() || undefined,
      uf: this.regForm.uf?.trim().toUpperCase() || undefined,
      cepInicio: this.regForm.cepInicio?.trim() || undefined,
      cepFim: this.regForm.cepFim?.trim() || undefined,
      valorFreteBase: Number(this.regForm.valorFreteBase || 0),
      prazoPadraoDias: Math.max(0, Math.trunc(Number(this.regForm.prazoPadraoDias || 0))),
      capacidadePadraoPedidos: Math.max(1, Math.trunc(Number(this.regForm.capacidadePadraoPedidos || 20))),
      capacidadePadraoPesoKg: Number(this.regForm.capacidadePadraoPesoKg || 5000),
      capacidadePadraoVolumeM3: Number(this.regForm.capacidadePadraoVolumeM3 || 30),
      ativo: this.regForm.ativo
    };
    this.saving.set(true);
    const req$ = id ? this.api.updateRegiao(id, payload) : this.api.createRegiao(payload);
    req$
      .pipe(
        catchError((err) => {
          const parsed = parseApiError(err, 'Falha ao salvar região.');
          this.errorMessage.set(parsed.message);
          this.errorTraceId.set(parsed.traceId);
          return of(null);
        }),
        finalize(() => this.saving.set(false))
      )
      .subscribe((saved) => {
        if (!saved) return;
        this.toast.success(id ? 'Região atualizada.' : 'Região cadastrada.');
        this.resetRegiaoForm();
        this.loadAll(true);
      });
  }

  async deactivateRegiao(r: RegiaoEntrega): Promise<void> {
    if (!r.id) return;
    const ok = await this.dialog.confirm({
      title: `Desativar região ${r.nome}?`,
      message: 'A região ficará indisponível para novos agendamentos.',
      confirmLabel: 'Desativar',
      cancelLabel: 'Cancelar',
      tone: 'danger'
    });
    if (!ok) return;
    this.api.deleteRegiao(r.id).subscribe(() => {
      this.toast.success('Região desativada.');
      this.loadAll(true);
    });
  }

  editRota(rt: RotaEntrega): void {
    this.editingRotaId.set(rt.id ?? null);
    this.rotaForm = {
      ...rt,
      bairros: (rt.bairros ?? []).map((b) => ({ ...b }))
    };
  }

  resetRotaForm(): void {
    this.editingRotaId.set(null);
    this.rotaForm = this.emptyRota();
  }

  saveRota(): void {
    if (!this.rotaForm.codigo.trim() || !this.rotaForm.nome.trim()) {
      this.toast.warning('Informe código e nome da rota.');
      return;
    }
    const bairros: RotaBairro[] = [];
    for (let i = 0; i < this.rotaForm.bairros.length; i++) {
      const b = this.rotaForm.bairros[i];
      if (!b.bairro.trim() || !b.cidade.trim() || b.uf.trim().length !== 2) {
        this.toast.warning(`Preencha bairro, cidade e UF (2 letras) no item #${i + 1}.`);
        return;
      }
      bairros.push({
        bairro: b.bairro.trim(),
        cidade: b.cidade.trim(),
        uf: b.uf.trim().toUpperCase(),
        cepPrefixo: b.cepPrefixo?.trim() || undefined,
        ordemAtendimento: Math.max(1, Math.trunc(Number(b.ordemAtendimento ?? i + 1)))
      });
    }

    const id = this.editingRotaId();
    const payload: Partial<RotaEntrega> = {
      regiaoId: this.rotaForm.regiaoId ?? null,
      codigo: this.rotaForm.codigo.trim().toUpperCase(),
      nome: this.rotaForm.nome.trim(),
      diasSemana: this.rotaForm.diasSemana?.trim().toUpperCase() || undefined,
      turnoPadrao: this.rotaForm.turnoPadrao?.trim().toUpperCase() || undefined,
      distanciaEstimadaKm:
        this.rotaForm.distanciaEstimadaKm != null ? Number(this.rotaForm.distanciaEstimadaKm) : undefined,
      tempoEstimadoMin:
        this.rotaForm.tempoEstimadoMin != null ? Math.trunc(Number(this.rotaForm.tempoEstimadoMin)) : undefined,
      ativo: this.rotaForm.ativo,
      bairros
    };
    this.saving.set(true);
    const req$ = id ? this.api.updateRota(id, payload) : this.api.createRota(payload);
    req$
      .pipe(
        catchError((err) => {
          const parsed = parseApiError(err, 'Falha ao salvar rota.');
          this.errorMessage.set(parsed.message);
          this.errorTraceId.set(parsed.traceId);
          return of(null);
        }),
        finalize(() => this.saving.set(false))
      )
      .subscribe((saved) => {
        if (!saved) return;
        this.toast.success(id ? 'Rota atualizada.' : 'Rota cadastrada.');
        this.resetRotaForm();
        this.loadAll(true);
      });
  }

  async deactivateRota(rt: RotaEntrega): Promise<void> {
    if (!rt.id) return;
    const ok = await this.dialog.confirm({
      title: `Desativar rota ${rt.nome}?`,
      message: 'A rota será desativada para novas programações.',
      confirmLabel: 'Desativar',
      cancelLabel: 'Cancelar',
      tone: 'danger'
    });
    if (!ok) return;
    this.api.deleteRota(rt.id).subscribe(() => {
      this.toast.success('Rota desativada.');
      this.loadAll(true);
    });
  }

  editEndereco(e: EnderecoEstoque): void {
    this.editingEnderecoId.set(e.id ?? null);
    this.endForm = { ...e };
  }

  resetEnderecoForm(): void {
    this.editingEnderecoId.set(null);
    this.endForm = this.emptyEndereco();
  }

  saveEndereco(): void {
    if (!this.endForm.codigo.trim() || !this.endForm.rua.trim()) {
      this.toast.warning('Informe código e rua do endereço físico.');
      return;
    }
    const id = this.editingEnderecoId();
    const payload: Partial<EnderecoEstoque> = {
      codigo: this.endForm.codigo.trim().toUpperCase(),
      deposito: this.endForm.deposito?.trim().toUpperCase() || 'PRINCIPAL',
      rua: this.endForm.rua.trim().toUpperCase(),
      predio: this.endForm.predio?.trim() || undefined,
      nivel: this.endForm.nivel?.trim() || undefined,
      apartamento: this.endForm.apartamento?.trim() || undefined,
      tipoArea: this.endForm.tipoArea?.trim().toUpperCase() || 'EXPEDICAO',
      capacidadePesoKg:
        this.endForm.capacidadePesoKg != null ? Number(this.endForm.capacidadePesoKg) : undefined,
      capacidadeVolumeM3:
        this.endForm.capacidadeVolumeM3 != null ? Number(this.endForm.capacidadeVolumeM3) : undefined,
      ordemPicking: Math.max(1, Math.trunc(Number(this.endForm.ordemPicking || 100))),
      ativo: this.endForm.ativo
    };
    this.saving.set(true);
    const req$ = id
      ? this.api.updateEnderecoEstoque(id, payload)
      : this.api.createEnderecoEstoque(payload);
    req$
      .pipe(
        catchError((err) => {
          const parsed = parseApiError(err, 'Falha ao salvar endereço físico.');
          this.errorMessage.set(parsed.message);
          this.errorTraceId.set(parsed.traceId);
          return of(null);
        }),
        finalize(() => this.saving.set(false))
      )
      .subscribe((saved) => {
        if (!saved) return;
        this.toast.success(id ? 'Endereço físico atualizado.' : 'Endereço físico cadastrado.');
        this.resetEnderecoForm();
        this.loadAll(true);
      });
  }

  async deactivateEndereco(e: EnderecoEstoque): Promise<void> {
    if (!e.id) return;
    const ok = await this.dialog.confirm({
      title: `Desativar endereço ${e.codigo}?`,
      message: 'O endereço será desativado para novas operações de picking.',
      confirmLabel: 'Desativar',
      cancelLabel: 'Cancelar',
      tone: 'danger'
    });
    if (!ok) return;
    this.api.deleteEnderecoEstoque(e.id).subscribe(() => {
      this.toast.success('Endereço físico desativado.');
      this.loadAll(true);
    });
  }

  private emptyRegiao(): RegiaoEntrega {
    return {
      codigo: '',
      nome: '',
      cidade: '',
      uf: '',
      cepInicio: '',
      cepFim: '',
      valorFreteBase: 0,
      prazoPadraoDias: 1,
      capacidadePadraoPedidos: 20,
      capacidadePadraoPesoKg: 5000,
      capacidadePadraoVolumeM3: 30,
      ativo: true
    };
  }

  private emptyRota(): RotaEntrega {
    return {
      codigo: '',
      nome: '',
      regiaoId: null,
      diasSemana: 'SEG,TER,QUA,QUI,SEX,SAB',
      turnoPadrao: 'MANHA',
      distanciaEstimadaKm: 0,
      tempoEstimadoMin: 60,
      bairros: [],
      ativo: true
    };
  }

  private emptyEndereco(): EnderecoEstoque {
    return {
      codigo: '',
      deposito: 'PRINCIPAL',
      rua: 'R01',
      predio: 'P01',
      nivel: 'N01',
      apartamento: '',
      tipoArea: 'EXPEDICAO',
      capacidadePesoKg: null,
      capacidadeVolumeM3: null,
      ordemPicking: 100,
      ativo: true
    };
  }
}
