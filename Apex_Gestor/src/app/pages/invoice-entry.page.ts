import { CommonModule } from '@angular/common';
import { Component, DestroyRef, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import {
  IonButton,
  IonCard,
  IonCardContent,
  IonCardHeader,
  IonCardSubtitle,
  IonCardTitle,
  IonCheckbox,
  IonContent,
  IonIcon,
  IonInput,
  IonNote,
  IonSelect,
  IonSelectOption,
  IonTextarea
} from '@ionic/angular/standalone';
import { catchError, finalize, forkJoin, of } from 'rxjs';

import { ApexApiService } from '../core/apex-api.service';
import {
  NfeXmlEfetivacaoRequest,
  NfeXmlFornecedorPreview,
  NfeXmlItemEfetivacao,
  NfeXmlItemPreview,
  NfeXmlPreview,
  NotaFiscalEntrada,
  Produto
} from '../core/models';
import { SessionService } from '../core/session.service';
import { ToastService } from '../core/ui/toast.service';
import { currency, date } from '../core/view-utils';

export type ConferenceFilter = 'ALL' | 'DE_PARA' | 'EAN_GTIN' | 'NOVO_PRODUTO' | 'REVISAO';

export interface ConferenceItemDraft {
  source: NfeXmlItemPreview;
  acao: 'VINCULAR_EXISTENTE' | 'CRIAR_NOVO';
  produtoExistenteId: number | null;
  productSearch: string;
  descricaoComercial: string;
  unidadeEstoque: string;
  precoVenda: number;
  fatorConversao: number;
  confirmarAtualizacaoDePara: boolean;
}

@Component({
  standalone: true,
  imports: [
    CommonModule,
    FormsModule,
    IonContent,
    IonCard,
    IonCardHeader,
    IonCardTitle,
    IonCardSubtitle,
    IonCardContent,
    IonInput,
    IonTextarea,
    IonSelect,
    IonSelectOption,
    IonCheckbox,
    IonButton,
    IonNote,
    IonIcon
  ],
  template: `
    <ion-content>
      <main class="page nf-entry-page">
        <header class="page-header">
          <div>
            <span class="page-kicker">Entrada de Mercadorias · Conferência NF-e XML</span>
            <h1>Importação Manual de XML NF-e</h1>
            <p>Pré-análise segura com vínculo De-Para/GTIN, fator de conversão de embalagem e efetivação transacional.</p>
          </div>
          <div class="header-actions-bar">
            @if (session.activeFilialNome()) {
              <span class="branch-pill">
                <ion-icon name="business-outline" aria-hidden="true"></ion-icon>
                {{ session.activeFilialNome() }}
                @if (session.activeFilialCnpj()) {
                  · {{ session.activeFilialCnpj() }}
                }
              </span>
            }
            <ion-button fill="outline" (click)="loadReferences()" [disabled]="loading()">
              <ion-icon slot="start" name="sync-outline" aria-hidden="true"></ion-icon>
              Atualizar dados
            </ion-button>
          </div>
        </header>

        <div class="apex-banner is-warning" role="note">
          <ion-icon name="warning-outline" aria-hidden="true"></ion-icon>
          <span>
            <strong>Modo manual offline:</strong> esta importação lê exclusivamente o arquivo XML fornecido pelo usuário (sem consulta automática à SEFAZ/DF-e e sem certificado digital A1; <code>sefazVerificada = false</code>). Confira a chave, o emitente, o CNPJ destinatário e os itens antes de efetivar.
          </span>
        </div>

        @if (message()) {
          <div class="apex-banner" [class.is-warning]="error()" [class.is-info]="!error()" role="status">
            <ion-icon [name]="error() ? 'warning-outline' : 'checkmark-circle-outline'" aria-hidden="true"></ion-icon>
            <span>{{ message() }}</span>
          </div>
        }

        <section class="grid-two">
          <ion-card class="data-card">
            <ion-card-header>
              <ion-card-title>1. Selecionar XML da NF-e</ion-card-title>
              <ion-card-subtitle>Aceita arquivo padrão NF-e (modelo 55) ou colagem direta do XML.</ion-card-subtitle>
            </ion-card-header>
            <ion-card-content class="stack">
              <input
                type="file"
                accept=".xml,text/xml,application/xml"
                aria-label="Selecionar arquivo XML da NF-e"
                (change)="onFileSelected($event)"
              />
              <ion-textarea
                label="Ou cole o conteúdo XML da NF-e"
                label-placement="stacked"
                rows="3"
                [(ngModel)]="rawXmlInput"
                placeholder="<nfeProc>...</nfeProc>"
              ></ion-textarea>
              <ion-button fill="outline" (click)="preAnalyzeRawXml()" [disabled]="!rawXmlInput.trim() || analyzing()">
                {{ analyzing() ? 'Analisando XML...' : 'Pré-analisar XML colado' }}
              </ion-button>
            </ion-card-content>
          </ion-card>

          <ion-card class="data-card">
            <ion-card-header>
              <ion-card-title>2. Dados da Nota e Validação</ion-card-title>
              <ion-card-subtitle>Resumo fiscal extraído pelo parser seguro (sem entidade externa).</ion-card-subtitle>
            </ion-card-header>
            <ion-card-content class="stack">
              @if (preview(); as nf) {
                <div class="nf-badges">
                  <span class="badge" [class.ok]="nf.destinatarioCompativel" [class.danger]="!nf.destinatarioCompativel">
                    CNPJ destinatário: {{ nf.cnpjDestinatario || 'N/I' }}
                    {{ nf.destinatarioCompativel ? '(Compatível)' : '(DIVERGENTE DA FILIAL ' + (nf.filialAtivaCnpj || '') + ')' }}
                  </span>
                  @if (nf.notaDuplicada) {
                    <span class="badge danger">NF já importada · Efetivação bloqueada</span>
                  }
                  <span class="badge neutral">sefazVerificada = {{ nf.sefazVerificada ? 'true' : 'false' }}</span>
                </div>

                <dl class="kv-grid">
                  <div><dt>Número / Série</dt><dd>{{ nf.numero }} / {{ nf.serie }}</dd></div>
                  <div><dt>Emissão</dt><dd>{{ nf.dataEmissao ? asDate(nf.dataEmissao) : '-' }}</dd></div>
                  <div class="span-2"><dt>Chave de acesso</dt><dd class="mono">{{ nf.chaveAcesso }}</dd></div>
                  <div><dt>Produtos</dt><dd>{{ money(nf.valorProdutos) }}</dd></div>
                  <div><dt>Frete / Outras</dt><dd>{{ money(nf.valorFrete + nf.outrasDespesas) }}</dd></div>
                  <div><dt>IPI / ICMS-ST</dt><dd>{{ money(nf.valorIpi + nf.valorIcmsSt) }}</dd></div>
                  <div><dt>Total NF</dt><dd><strong>{{ money(nf.valorTotal) }}</strong></dd></div>
                </dl>

                @if (nf.impedimentos.length > 0 || nf.avisos.length > 0) {
                  <ul class="alert-list">
                    @for (imp of nf.impedimentos; track $index) {
                      <li><strong>Impedimento:</strong> {{ imp }}</li>
                    }
                    @for (av of nf.avisos; track $index) {
                      <li>{{ av }}</li>
                    }
                  </ul>
                }
              } @else {
                <ion-note>Carregue um arquivo XML de NF-e para iniciar a conferência.</ion-note>
              }
            </ion-card-content>
          </ion-card>
        </section>

        @if (preview(); as nf) {
          <ion-card class="data-card">
            <ion-card-header>
              <ion-card-title>3. Fornecedor Emitente</ion-card-title>
              <ion-card-subtitle>
                Situação: {{ nf.fornecedor.existente ? 'EXISTENTE' : 'NOVO_FORNECEDOR' }} · CNPJ {{ nf.fornecedor.cnpj }}
              </ion-card-subtitle>
            </ion-card-header>
            <ion-card-content class="stack">
              @if (supplierDraft; as sup) {
                <div class="supplier-grid">
                  <ion-input label="Razão Social" label-placement="stacked" [(ngModel)]="sup.razaoSocial"></ion-input>
                  <ion-input label="Nome Fantasia" label-placement="stacked" [(ngModel)]="sup.nomeFantasia"></ion-input>
                  <ion-input label="CNPJ" label-placement="stacked" [(ngModel)]="sup.cnpj" [readonly]="true"></ion-input>
                  <ion-input label="IE" label-placement="stacked" [(ngModel)]="sup.inscricaoEstadual"></ion-input>
                  <ion-input label="Telefone" label-placement="stacked" [(ngModel)]="sup.telefone"></ion-input>
                  <ion-input label="CEP / UF / Cidade" label-placement="stacked" [value]="(sup.cep || '') + ' · ' + (sup.uf || '') + ' · ' + (sup.cidade || '')" [readonly]="true"></ion-input>
                </div>
                @if (!sup.existente) {
                  <ion-checkbox [(ngModel)]="criarFornecedorAutomatico">
                    Cadastrar este novo fornecedor automaticamente junto com a entrada da nota
                  </ion-checkbox>
                } @else {
                  <ion-note color="primary">Fornecedor já cadastrado no tenant (ID #{{ sup.fornecedorId }}).</ion-note>
                }
              }
            </ion-card-content>
          </ion-card>

          <ion-card class="data-card">
            <ion-card-header>
              <ion-card-title>4. Conferência de Itens e Conversão de Embalagem ({{ nf.totalItens }})</ion-card-title>
              <ion-card-subtitle>
                Revise o vínculo de cada item (De-Para, EAN/GTIN ou Novo Produto) e ajuste o fator de conversão quando a unidade de compra diferir do estoque.
              </ion-card-subtitle>
            </ion-card-header>
            <ion-card-content class="stack">
              <div class="filter-pills">
                <ion-button size="small" [fill]="activeFilter === 'ALL' ? 'solid' : 'outline'" (click)="activeFilter = 'ALL'">Todos ({{ itemDrafts.length }})</ion-button>
                <ion-button size="small" [fill]="activeFilter === 'DE_PARA' ? 'solid' : 'outline'" (click)="activeFilter = 'DE_PARA'">De-Para ({{ nf.itensDePara }})</ion-button>
                <ion-button size="small" [fill]="activeFilter === 'EAN_GTIN' ? 'solid' : 'outline'" (click)="activeFilter = 'EAN_GTIN'">EAN/GTIN ({{ nf.itensEan }})</ion-button>
                <ion-button size="small" [fill]="activeFilter === 'NOVO_PRODUTO' ? 'solid' : 'outline'" (click)="activeFilter = 'NOVO_PRODUTO'">Novos ({{ nf.itensNovos }})</ion-button>
                <ion-button size="small" color="warning" [fill]="activeFilter === 'REVISAO' ? 'solid' : 'outline'" (click)="activeFilter = 'REVISAO'">Revisão ({{ nf.itensRevisao }})</ion-button>
              </div>

              <div class="items-stack">
                @for (draft of filteredItemDrafts(); track draft.source.numeroItem) {
                  <article class="item-conf-card" [class.needs-review]="needsReview(draft.source)">
                    <div class="item-conf-head">
                      <div>
                        <strong>Item #{{ draft.source.numeroItem }} · {{ draft.source.descricaoXml }}</strong>
                        <small>
                          cProd: {{ draft.source.codigoFornecedor }} ·
                          cEAN: {{ draft.source.eanXml || 'SEM GTIN' }} ·
                          NCM {{ draft.source.ncm || '-' }} ·
                          CFOP {{ draft.source.cfop || '-' }} ·
                          XML: {{ draft.source.quantidadeComercial }} {{ draft.source.unidadeComercial }} × {{ money(draft.source.valorUnitarioComercial) }}
                        </small>
                      </div>
                      <div class="item-badges">
                        <span class="badge neutral">{{ draft.source.nivelReconhecimento }}</span>
                        @if (needsReview(draft.source)) {
                          <span class="badge warn">{{ draft.source.mensagemReconhecimento || draft.source.statusConferencia }}</span>
                        }
                      </div>
                    </div>

                    <div class="item-conf-body">
                      <ion-select label="Ação no estoque" label-placement="stacked" [(ngModel)]="draft.acao">
                        <ion-select-option value="VINCULAR_EXISTENTE">Vincular a produto existente</ion-select-option>
                        <ion-select-option value="CRIAR_NOVO">Criar novo produto na efetivação</ion-select-option>
                      </ion-select>

                      @if (draft.acao === 'VINCULAR_EXISTENTE') {
                        <ion-input
                          label="Filtrar produto do catálogo"
                          label-placement="stacked"
                          placeholder="Descrição, EAN ou código interno..."
                          [(ngModel)]="draft.productSearch"
                        ></ion-input>
                        <ion-select label="Produto de destino" label-placement="stacked" [(ngModel)]="draft.produtoExistenteId">
                          @for (prod of filterProductsForItem(draft.productSearch); track prod.idProduto) {
                            <ion-select-option [value]="prod.idProduto">
                              {{ prod.descricao }} ({{ prod.unidadeMedida || 'UN' }} · Estoque: {{ prod.quantidadeEstoque }})
                            </ion-select-option>
                          }
                        </ion-select>
                      } @else {
                        <ion-input label="Descrição comercial do novo produto" label-placement="stacked" [(ngModel)]="draft.descricaoComercial"></ion-input>
                        <ion-input label="Unidade estoque" label-placement="stacked" [(ngModel)]="draft.unidadeEstoque"></ion-input>
                        <ion-input type="number" min="0.01" step="0.01" label="Preço venda (R$)" label-placement="stacked" [(ngModel)]="draft.precoVenda"></ion-input>
                      }

                      <ion-input
                        type="number"
                        min="0.0001"
                        step="0.01"
                        label="Fator conversão (un. estoque por un. compra)"
                        label-placement="stacked"
                        [(ngModel)]="draft.fatorConversao"
                      ></ion-input>
                    </div>

                    <div class="item-conf-foot">
                      <div class="calc-preview">
                        <span>Entrada calculada: <strong>{{ computedStockQty(draft) | number:'1.0-4' }}</strong></span>
                        <span>Custo unitário final (c/ rateio frete/impostos): <strong>{{ money(computedUnitCost(draft)) }}</strong></span>
                      </div>
                      <ion-checkbox [(ngModel)]="draft.confirmarAtualizacaoDePara">
                        Memorizar De-Para (código fornecedor + fator conversão)
                      </ion-checkbox>
                    </div>
                  </article>
                }
              </div>
            </ion-card-content>
          </ion-card>

          @if (nf.duplicatas.length > 0) {
            <ion-card class="data-card">
              <ion-card-header>
                <ion-card-title>5. Duplicatas / Contas a Pagar ({{ nf.duplicatas.length }})</ion-card-title>
                <ion-card-subtitle>Parcelas extraídas do grupo &lt;cobr&gt;&lt;dup&gt; do XML.</ion-card-subtitle>
              </ion-card-header>
              <ion-card-content class="stack">
                <ion-checkbox [(ngModel)]="gerarContasPagar">
                  Gerar títulos em Contas a Pagar na efetivação desta NF-e
                </ion-checkbox>
                <div class="table-wrap">
                  <table>
                    <thead><tr><th>Duplicata</th><th>Vencimento</th><th class="num">Valor</th></tr></thead>
                    <tbody>
                      @for (dup of nf.duplicatas; track dup.numero) {
                        <tr><td>{{ dup.numero }}</td><td>{{ dup.vencimento }}</td><td class="num">{{ money(dup.valor) }}</td></tr>
                      }
                    </tbody>
                  </table>
                </div>
              </ion-card-content>
            </ion-card>
          }

          <ion-card class="data-card">
            <ion-card-content class="stack">
              <ion-input
                label="Observações internas desta importação"
                label-placement="stacked"
                [(ngModel)]="observacoesImportacao"
                placeholder="Conferido por..."
              ></ion-input>
              <ion-button
                expand="block"
                color="primary"
                [disabled]="!canCommit() || committing()"
                (click)="efetivarEntrada()"
              >
                {{ committing() ? 'Efetivando entrada...' : 'EFETIVAR ENTRADA' }}
              </ion-button>
            </ion-card-content>
          </ion-card>
        }

        <ion-card class="data-card">
          <ion-card-header>
            <ion-card-title>Histórico de Notas de Entrada da Filial</ion-card-title>
            <ion-card-subtitle>Últimas entradas registradas no estoque e no financeiro.</ion-card-subtitle>
          </ion-card-header>
          <ion-card-content>
            <div class="table-wrap">
              <table>
                <thead>
                  <tr>
                    <th>NF / Série</th>
                    <th>Fornecedor</th>
                    <th>Chave / Origem</th>
                    <th>Itens</th>
                    <th class="num">Total</th>
                    <th>SEFAZ</th>
                  </tr>
                </thead>
                <tbody>
                  @for (hist of history(); track hist.idNfEntrada) {
                    <tr>
                      <td>#{{ hist.idNfEntrada }} · {{ hist.numero }}/{{ hist.serie }}</td>
                      <td>{{ hist.fornecedorNome || 'Fornecedor #' + hist.fornecedorId }}</td>
                      <td class="mono">{{ hist.chaveAcesso || hist.statusImportacao || 'MANUAL' }}</td>
                      <td>{{ hist.itens.length }}</td>
                      <td class="num">{{ money(hist.valorTotal) }}</td>
                      <td>{{ hist.sefazVerificada ? 'Verificada' : 'Manual (XML)' }}</td>
                    </tr>
                  } @empty {
                    <tr><td colspan="6">Nenhuma nota de entrada registrada nesta filial.</td></tr>
                  }
                </tbody>
              </table>
            </div>
          </ion-card-content>
        </ion-card>
      </main>
    </ion-content>
  `,
  styles: [`
    .nf-entry-page { max-width: 1580px; }
    .header-actions-bar { align-items: center; display: flex; flex-wrap: wrap; gap: 10px; }
    .branch-pill {
      align-items: center;
      background: var(--apex-bg-input);
      border: 1px solid var(--apex-border);
      border-radius: 999px;
      display: inline-flex;
      font-size: 0.8rem;
      font-weight: 600;
      gap: 6px;
      padding: 6px 12px;
    }
    input[type="file"] {
      background: var(--apex-bg-input);
      border: 1px dashed var(--apex-border);
      border-radius: 8px;
      color: var(--apex-text-primary);
      padding: 14px;
      width: 100%;
    }
    .stack { display: grid; gap: 12px; }
    .nf-badges, .filter-pills { display: flex; flex-wrap: wrap; gap: 8px; }
    .badge { border-radius: 999px; font-size: 0.76rem; font-weight: 700; padding: 4px 10px; border: 1px solid var(--apex-border); }
    .badge.ok { background: rgba(16, 185, 129, 0.14); color: #047857; }
    .badge.danger { background: rgba(239, 68, 68, 0.14); color: #b91c1c; }
    .badge.warn { background: rgba(245, 158, 11, 0.16); color: #b45309; }
    .badge.neutral { background: var(--apex-bg-input); }
    .kv-grid, .supplier-grid { display: grid; gap: 10px; grid-template-columns: repeat(2, minmax(0, 1fr)); }
    .kv-grid div { border-bottom: 1px solid var(--apex-border); padding: 6px 0; }
    .kv-grid .span-2 { grid-column: 1 / -1; }
    .kv-grid dt { color: var(--apex-text-muted); font-size: 0.76rem; }
    .kv-grid dd { font-weight: 600; margin: 2px 0 0; }
    .mono { font-family: monospace; font-size: 0.82rem; word-break: break-all; }
    .alert-list { color: #b45309; margin: 0; padding-left: 18px; }
    .items-stack { display: grid; gap: 12px; }
    .item-conf-card { border: 1px solid var(--apex-border); border-radius: 12px; display: grid; gap: 10px; padding: 12px; }
    .item-conf-card.needs-review { border-color: var(--apex-status-warning-border, #d97706); }
    .item-conf-head { align-items: flex-start; display: flex; justify-content: space-between; gap: 12px; }
    .item-conf-head small { color: var(--apex-text-muted); display: block; margin-top: 3px; }
    .item-badges { display: flex; flex-wrap: wrap; gap: 6px; }
    .item-conf-body { display: grid; gap: 10px; grid-template-columns: repeat(3, minmax(0, 1fr)); }
    .item-conf-foot { align-items: center; border-top: 1px solid var(--apex-border); display: flex; flex-wrap: wrap; justify-content: space-between; gap: 10px; padding-top: 8px; }
    .calc-preview { display: flex; flex-wrap: wrap; gap: 14px; font-size: 0.86rem; }
    .num { text-align: right; }
    @media (max-width: 960px) {
      .kv-grid, .supplier-grid, .item-conf-body { grid-template-columns: 1fr; }
    }
  `]
})
export class InvoiceEntryPage {
  private readonly api = inject(ApexApiService);
  private readonly toast = inject(ToastService);
  private readonly destroyRef = inject(DestroyRef);
  readonly session = inject(SessionService);
  readonly money = currency;
  readonly asDate = date;

  readonly loading = signal(false);
  readonly analyzing = signal(false);
  readonly committing = signal(false);
  readonly error = signal(false);
  readonly message = signal('');
  readonly preview = signal<NfeXmlPreview | null>(null);
  readonly products = signal<Produto[]>([]);
  readonly history = signal<NotaFiscalEntrada[]>([]);

  rawXmlInput = '';
  activeFilter: ConferenceFilter = 'ALL';
  supplierDraft: NfeXmlFornecedorPreview | null = null;
  criarFornecedorAutomatico = true;
  gerarContasPagar = true;
  observacoesImportacao = '';
  itemDrafts: ConferenceItemDraft[] = [];

  canCommit(): boolean {
    const nf = this.preview();
    if (!nf || nf.notaDuplicada || !nf.destinatarioCompativel) {
      return false;
    }
    const sup = this.supplierDraft ?? nf.fornecedor;
    if (!sup.existente && !this.criarFornecedorAutomatico) {
      return false;
    }
    if (this.itemDrafts.length === 0) {
      return false;
    }
    return this.itemDrafts.every((d) => {
      if (Number(d.fatorConversao) <= 0) return false;
      if (d.acao === 'VINCULAR_EXISTENTE') return Boolean(d.produtoExistenteId && d.produtoExistenteId > 0);
      return Boolean(d.descricaoComercial.trim()) && Number(d.precoVenda) >= 0.01;
    });
  }

  needsReview(item: NfeXmlItemPreview): boolean {
    return item.statusConferencia !== 'RECONHECIDO_DE_PARA'
      && item.statusConferencia !== 'IDENTIFICADO_EAN'
      && item.statusConferencia !== 'CONFERIDO';
  }

  constructor() {
    this.loadReferences();
    const onFilialChanged = () => {
      this.preview.set(null);
      this.itemDrafts = [];
      this.loadReferences();
    };
    window.addEventListener('apex-filial-changed', onFilialChanged);
    this.destroyRef.onDestroy(() => window.removeEventListener('apex-filial-changed', onFilialChanged));
  }

  loadReferences(): void {
    this.loading.set(true);
    forkJoin({
      products: this.api.list<Produto>('/api/produtos', { refresh: true }).pipe(catchError(() => of([] as Produto[]))),
      history: this.api.listarNfsEntrada(true).pipe(catchError(() => of([] as NotaFiscalEntrada[])))
    })
      .pipe(finalize(() => this.loading.set(false)))
      .subscribe(({ products, history }) => {
        this.products.set(products);
        this.history.set(history);
      });
  }

  onFileSelected(event: Event): void {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0];
    if (!file) return;
    this.analyzing.set(true);
    this.error.set(false);
    this.api.preAnalisarNfeXmlFile(file)
      .pipe(
        catchError((err) => {
          this.error.set(true);
          this.message.set(err?.error?.detail || 'Não foi possível analisar o arquivo XML informado.');
          return of(null);
        }),
        finalize(() => {
          this.analyzing.set(false);
          input.value = '';
        })
      )
      .subscribe((res) => {
        if (res) {
          this.applyPreview(res);
        }
      });
  }

  preAnalyzeRawXml(): void {
    if (!this.rawXmlInput.trim()) return;
    this.analyzing.set(true);
    this.error.set(false);
    this.api.preAnalisarNfeXmlTexto(this.rawXmlInput)
      .pipe(
        catchError((err) => {
          this.error.set(true);
          this.message.set(err?.error?.detail || 'XML inválido ou malformado.');
          return of(null);
        }),
        finalize(() => this.analyzing.set(false))
      )
      .subscribe((res) => {
        if (res) {
          this.applyPreview(res);
        }
      });
  }

  applyPreview(res: NfeXmlPreview): void {
    this.preview.set(res);
    this.supplierDraft = { ...res.fornecedor };
    this.criarFornecedorAutomatico = !res.fornecedor.existente;
    this.gerarContasPagar = res.duplicatas.length > 0;
    this.activeFilter = 'ALL';
    this.itemDrafts = res.itens.map((item) => ({
      source: item,
      acao: item.produtoSugeridoId ? 'VINCULAR_EXISTENTE' : 'CRIAR_NOVO',
      produtoExistenteId: item.produtoSugeridoId ?? null,
      productSearch: '',
      descricaoComercial: item.descricaoXml,
      unidadeEstoque: item.produtoSugeridoUnidadeEstoque || item.unidadeComercial || 'UN',
      precoVenda: item.precoVendaSugerido > 0 ? item.precoVendaSugerido : this.suggestSalePrice(item.custoUnitarioEfetivoCalculado),
      fatorConversao: item.fatorConversaoSugerido || 1,
      confirmarAtualizacaoDePara: false
    }));
    this.error.set(Boolean(res.notaDuplicada || !res.destinatarioCompativel));
    this.message.set(
      res.notaDuplicada
        ? `NF-e #${res.numero} já foi importada anteriormente.`
        : `Pré-análise da NF-e #${res.numero} concluída (${res.itens.length} item(ns)). Confira os dados e clique em EFETIVAR ENTRADA.`
    );
  }

  filteredItemDrafts(): ConferenceItemDraft[] {
    if (this.activeFilter === 'ALL') return this.itemDrafts;
    if (this.activeFilter === 'REVISAO') {
      return this.itemDrafts.filter((d) =>
        d.source.statusConferencia.startsWith('REVISAO') ||
        d.source.nivelReconhecimento === 'AMBIGUO' ||
        (Boolean(d.source.eanXml) && !d.source.eanValido)
      );
    }
    return this.itemDrafts.filter((d) => d.source.nivelReconhecimento === this.activeFilter);
  }

  filterProductsForItem(query: string): Produto[] {
    const q = query.trim().toLowerCase();
    if (!q) return this.products();
    return this.products().filter((p) =>
      p.descricao.toLowerCase().includes(q) ||
      (p.codigoBarras ?? '').toLowerCase().includes(q) ||
      (p.codigoInterno ?? '').toLowerCase().includes(q)
    );
  }

  computedStockQty(draft: ConferenceItemDraft): number {
    const qty = Number(draft.source.quantidadeComercial || 0);
    const factor = Number(draft.fatorConversao || 1);
    return qty * (factor > 0 ? factor : 1);
  }

  computedUnitCost(draft: ConferenceItemDraft): number {
    const s = draft.source;
    const stockQty = this.computedStockQty(draft);
    if (stockQty <= 0) return 0;
    const totalLanded =
      Number(s.valorProdutosItem || 0) -
      Number(s.valorDescontoItem || 0) +
      Number(s.valorFreteItem || 0) +
      Number(s.valorSeguroItem || 0) +
      Number(s.valorOutrosItem || 0) +
      Number(s.valorIpiItem || 0) +
      Number(s.valorIcmsStItem || 0);
    return Math.max(0, totalLanded / stockQty);
  }

  efetivarEntrada(): void {
    const nf = this.preview();
    if (!nf || !this.canCommit() || this.committing()) return;

    const itens: NfeXmlItemEfetivacao[] = this.itemDrafts.map((d) => ({
      numeroItem: d.source.numeroItem,
      codigoFornecedor: d.source.codigoFornecedor,
      descricaoXml: d.source.descricaoXml,
      eanXml: d.source.eanXml,
      ncm: d.source.ncm,
      cfop: d.source.cfop,
      unidadeComercial: d.source.unidadeComercial,
      quantidadeComercial: d.source.quantidadeComercial,
      valorUnitarioComercial: d.source.valorUnitarioComercial,
      unidadeTributavel: d.source.unidadeTributavel,
      quantidadeTributavel: d.source.quantidadeTributavel,
      valorProdutosItem: d.source.valorProdutosItem,
      valorDescontoItem: d.source.valorDescontoItem,
      valorFreteItem: d.source.valorFreteItem,
      valorSeguroItem: d.source.valorSeguroItem,
      valorOutrosItem: d.source.valorOutrosItem,
      valorIpiItem: d.source.valorIpiItem,
      valorIcmsStItem: d.source.valorIcmsStItem,
      acao: d.acao,
      produtoId: d.acao === 'VINCULAR_EXISTENTE' ? d.produtoExistenteId : undefined,
      fatorConversao: Number(d.fatorConversao || 1),
      unidadeEstoque: d.unidadeEstoque.trim() || 'UN',
      descricaoComercial: d.acao === 'CRIAR_NOVO' ? d.descricaoComercial.trim() : undefined,
      precoVenda: d.acao === 'CRIAR_NOVO' ? Math.max(0.01, Number(d.precoVenda || 0)) : undefined,
      nivelReconhecimento: d.source.nivelReconhecimento,
      confirmarAtualizacaoDePara: d.confirmarAtualizacaoDePara
    }));

    const sup = this.supplierDraft ?? nf.fornecedor;
    const payload: NfeXmlEfetivacaoRequest = {
      chaveAcesso: nf.chaveAcesso,
      xmlOriginal: nf.xmlOriginal,
      numero: nf.numero,
      serie: nf.serie,
      modelo: nf.modelo,
      naturezaOperacao: nf.naturezaOperacao,
      dataEmissao: nf.dataEmissao,
      cnpjEmitente: sup.cnpj,
      cnpjDestinatario: nf.cnpjDestinatario || nf.filialAtivaCnpj || '',
      fornecedorId: sup.existente ? sup.fornecedorId : undefined,
      fornecedorNovo: !sup.existente && this.criarFornecedorAutomatico
        ? {
            razaoSocial: sup.razaoSocial,
            nomeFantasia: sup.nomeFantasia,
            cnpj: sup.cnpj,
            inscricaoEstadual: sup.inscricaoEstadual,
            telefone: sup.telefone,
            cep: sup.cep,
            logradouro: sup.logradouro,
            numero: sup.numero,
            complemento: sup.complemento,
            bairro: sup.bairro,
            cidade: sup.cidade,
            uf: sup.uf
          }
        : undefined,
      valorProdutos: nf.valorProdutos,
      valorFrete: nf.valorFrete,
      valorSeguro: nf.valorSeguro,
      valorDesconto: nf.valorDesconto,
      outrasDespesas: nf.outrasDespesas,
      valorIpi: nf.valorIpi,
      valorIcmsSt: nf.valorIcmsSt,
      valorTotal: nf.valorTotal,
      gerarContasPagar: this.gerarContasPagar,
      observacoes: this.observacoesImportacao.trim() || undefined,
      duplicatas: nf.duplicatas,
      itens
    };

    this.committing.set(true);
    this.error.set(false);
    this.api.efetivarNfeXml(payload)
      .pipe(
        catchError((err) => {
          this.error.set(true);
          this.message.set(err?.error?.detail || 'Erro ao efetivar entrada da NF-e. Nenhuma alteração parcial foi gravada.');
          return of(null);
        }),
        finalize(() => this.committing.set(false))
      )
      .subscribe((saved) => {
        if (!saved) return;
        this.error.set(false);
        this.message.set(`NF-e #${saved.numero}/${saved.serie} efetivada com sucesso (${saved.itens.length} item(ns) no estoque).`);
        this.toast.success(`NF-e #${saved.numero} importada no estoque!`);
        this.preview.set(null);
        this.itemDrafts = [];
        this.rawXmlInput = '';
        this.observacoesImportacao = '';
        this.loadReferences();
      });
  }

  private suggestSalePrice(cost: number): number {
    const safe = Number(cost || 0);
    return safe > 0 ? Math.round(safe * 1.35 * 100) / 100 : 1;
  }
}
