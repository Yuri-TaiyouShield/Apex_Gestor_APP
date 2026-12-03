import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import {
  IonButton,
  IonContent,
  IonIcon,
  IonLabel,
  IonSegment,
  IonSegmentButton
} from '@ionic/angular/standalone';
import { catchError, finalize, forkJoin, of } from 'rxjs';

import { flattenApiErrorMessages, parseApiError } from '../core/api-error';
import { ApexApiService } from '../core/apex-api.service';
import {
  Categoria,
  CentroCustoBootstrapResponse,
  CentroCustoRequest,
  CentroCustoResponse,
  ClassificacaoCusto,
  ConsolidacaoCompetenciaResponse,
  FormaPagamento,
  Fornecedor,
  GrupoDreGerencial,
  ItemPendenteClassificacao,
  NaturezaContaGerencial,
  OrigemClassificacaoFinanceira,
  PendenciaClassificacaoResponse,
  PlanoContasRequest,
  PlanoContasResponse,
  RegraClassificacaoRequest,
  RegraClassificacaoResponse,
  ResultadoClassificacaoLote,
  TipoCentroCusto,
  TipoContaGerencial,
  TipoDespesa
} from '../core/models';
import { SessionService } from '../core/session.service';
import { ApexErrorSummaryComponent } from '../shared/ui/error-summary/apex-error-summary.component';
import { ApexBreadcrumb, ApexPageHeaderComponent } from '../shared/ui/page-header/apex-page-header.component';
import { ApexStatusBadgeComponent } from '../shared/ui/status-badge/apex-status-badge.component';
import { FoundationCentrosTabComponent } from './finance/foundation/foundation-centros-tab.component';
import { FoundationClassificacaoTabComponent } from './finance/foundation/foundation-classificacao-tab.component';
import { FoundationConsolidacaoTabComponent } from './finance/foundation/foundation-consolidacao-tab.component';
import { FoundationPlanoTabComponent } from './finance/foundation/foundation-plano-tab.component';
import {
  CLASSIFICACAO_CUSTO_OPTIONS,
  FOUNDATION_MUTATION_ROLES,
  FlattenedAccountNode,
  FoundationTab,
  GRUPO_DRE_OPTIONS,
  NATUREZA_OPTIONS,
  ORIGEM_CLASSIFICACAO_OPTIONS,
  PendingDraft,
  PlanoGroupBlock,
  PlanoViewMode,
  TIPO_CENTRO_CUSTO_OPTIONS,
  TIPO_CONTA_OPTIONS,
  currentYearMonth,
  grupoDreLabel,
  origemLabel
} from './finance/foundation/foundation.constants';

export type { FoundationTab } from './finance/foundation/foundation.constants';
export {
  CLASSIFICACAO_CUSTO_OPTIONS,
  GRUPO_DRE_OPTIONS,
  NATUREZA_OPTIONS,
  ORIGEM_CLASSIFICACAO_OPTIONS,
  TIPO_CENTRO_CUSTO_OPTIONS,
  TIPO_CONTA_OPTIONS
} from './finance/foundation/foundation.constants';

@Component({
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    CommonModule,
    ReactiveFormsModule,
    IonContent,
    IonButton,
    IonIcon,
    IonSegment,
    IonSegmentButton,
    IonLabel,
    ApexPageHeaderComponent,
    ApexErrorSummaryComponent,
    ApexStatusBadgeComponent,
    FoundationPlanoTabComponent,
    FoundationCentrosTabComponent,
    FoundationClassificacaoTabComponent,
    FoundationConsolidacaoTabComponent
  ],
  templateUrl: './finance-foundation.page.html',
  styleUrl: './finance-foundation.page.css'
})
export class FinanceFoundationPage {
  private readonly api = inject(ApexApiService);
  private readonly fb = inject(FormBuilder);
  private readonly session = inject(SessionService);

  readonly tipoContaOptions = TIPO_CONTA_OPTIONS;
  readonly naturezaOptions = NATUREZA_OPTIONS;
  readonly classificacaoCustoOptions = CLASSIFICACAO_CUSTO_OPTIONS;
  readonly grupoDreOptions = GRUPO_DRE_OPTIONS;
  readonly tipoCentroCustoOptions = TIPO_CENTRO_CUSTO_OPTIONS;
  readonly origemOptions = ORIGEM_CLASSIFICACAO_OPTIONS;

  readonly breadcrumbs: readonly ApexBreadcrumb[] = [
    { label: 'Início', link: '/' },
    { label: 'Fundação Financeira & Competência' }
  ];

  readonly tab = signal<FoundationTab>('plano-contas');
  readonly loading = signal(false);
  readonly saving = signal(false);
  readonly feedbackMessage = signal<string | null>(null);
  readonly feedbackTone = signal<'info' | 'success' | 'warning' | 'danger'>('info');
  readonly feedbackDetails = signal<string[]>([]);
  readonly feedbackTraceId = signal<string | undefined>(undefined);

  readonly canMutate = computed(() => this.session.hasAnyRole(FOUNDATION_MUTATION_ROLES));
  readonly isAuditorReadOnly = computed(() => this.session.hasAnyRole(['ROLE_AUDITOR']) && !this.canMutate());

  // Tab 1: Plano de Contas
  readonly planoContas = signal<PlanoContasResponse[]>([]);
  readonly planoContasTree = signal<PlanoContasResponse[]>([]);
  readonly planoViewMode = signal<PlanoViewMode>('grouped');
  readonly planoSomenteAtivos = signal(false);
  readonly planoSearch = signal('');
  readonly editingPlanoId = signal<number | null>(null);

  // Tab 2: Centros de Custo
  readonly centrosCusto = signal<CentroCustoResponse[]>([]);
  readonly centroSomenteAtivos = signal(false);
  readonly centroSearch = signal('');
  readonly editingCentroId = signal<number | null>(null);

  // Tab 3: Classificação & Pendências
  readonly pendencias = signal<PendenciaClassificacaoResponse | null>(null);
  readonly regras = signal<RegraClassificacaoResponse[]>([]);
  readonly selectedOrigem = signal<'' | OrigemClassificacaoFinanceira>('');
  readonly ultimoLoteResultado = signal<ResultadoClassificacaoLote | null>(null);
  readonly editingRegraId = signal<number | null>(null);
  readonly pendingDrafts = signal<Record<string, PendingDraft>>({});

  readonly tiposDespesa = signal<TipoDespesa[]>([]);
  readonly categorias = signal<Categoria[]>([]);
  readonly formasPagamento = signal<FormaPagamento[]>([]);
  readonly fornecedores = signal<Fornecedor[]>([]);

  // Tab 4: Competência vs Caixa
  readonly competencia = signal(currentYearMonth());
  readonly consolidacao = signal<ConsolidacaoCompetenciaResponse | null>(null);

  readonly planoForm = this.fb.nonNullable.group({
    codigo: ['', Validators.required],
    nome: ['', Validators.required],
    descricao: [''],
    contaPaiId: this.fb.control<number | null>(null),
    tipoConta: ['DESPESA' as TipoContaGerencial, Validators.required],
    natureza: ['DEBITO' as NaturezaContaGerencial, Validators.required],
    classificacaoCusto: ['FIXO' as ClassificacaoCusto, Validators.required],
    grupoDre: ['DESPESA_OPERACIONAL' as GrupoDreGerencial, Validators.required],
    ordemExibicao: [0],
    aceitaLancamento: [true]
  });

  readonly centroForm = this.fb.nonNullable.group({
    codigo: ['', Validators.required],
    nome: ['', Validators.required],
    descricao: [''],
    tipoOperacional: ['LOJA' as TipoCentroCusto, Validators.required],
    responsavelUsuarioId: this.fb.control<number | null>(null)
  });

  readonly regraForm = this.fb.nonNullable.group({
    nome: ['', Validators.required],
    origemTipo: ['DESPESA' as OrigemClassificacaoFinanceira, Validators.required],
    palavraChave: [''],
    tipoDespesaId: this.fb.control<number | null>(null),
    categoriaId: this.fb.control<number | null>(null),
    formaPagamentoId: this.fb.control<number | null>(null),
    fornecedorId: this.fb.control<number | null>(null),
    planoContaId: this.fb.control<number | null>(null, Validators.required),
    centroCustoId: this.fb.control<number | null>(null),
    prioridade: [100]
  });

  readonly filteredPlanoList = computed(() => {
    const term = this.planoSearch().trim().toLowerCase();
    const onlyActive = this.planoSomenteAtivos();
    return this.planoContas().filter((conta) => {
      if (onlyActive && !conta.ativo) {
        return false;
      }
      if (!term) {
        return true;
      }
      return (
        conta.codigo.toLowerCase().includes(term) ||
        conta.nome.toLowerCase().includes(term) ||
        this.grupoDreLabel(conta.grupoDre).toLowerCase().includes(term)
      );
    });
  });

  readonly filteredTreeNodes = computed<FlattenedAccountNode[]>(() => {
    const term = this.planoSearch().trim().toLowerCase();
    const onlyActive = this.planoSomenteAtivos();
    const sourceTree = this.planoContasTree().length > 0 ? this.planoContasTree() : this.planoContas();
    const flattened: FlattenedAccountNode[] = [];

    const visit = (nodes: PlanoContasResponse[], depth: number): void => {
      for (const node of nodes) {
        const matches =
          (!onlyActive || node.ativo) &&
          (!term ||
            node.codigo.toLowerCase().includes(term) ||
            node.nome.toLowerCase().includes(term) ||
            this.grupoDreLabel(node.grupoDre).toLowerCase().includes(term));
        if (matches) {
          flattened.push({ account: node, depth });
        }
        if (node.filhas?.length) {
          visit(node.filhas, depth + 1);
        }
      }
    };
    visit(sourceTree, 0);
    return flattened;
  });

  readonly filteredPlanoCount = computed(() =>
    this.planoViewMode() === 'tree' ? this.filteredTreeNodes().length : this.filteredPlanoList().length
  );

  readonly groupedPlanoContas = computed<PlanoGroupBlock[]>(() => {
    const byGroup = new Map<string, PlanoContasResponse[]>();
    for (const conta of this.filteredPlanoList()) {
      const current = byGroup.get(conta.grupoDre) ?? [];
      current.push(conta);
      byGroup.set(conta.grupoDre, current);
    }
    const orderedGroups: PlanoGroupBlock[] = [];
    for (const opt of GRUPO_DRE_OPTIONS) {
      const accounts = byGroup.get(opt.value);
      if (accounts?.length) {
        orderedGroups.push({ grupo: opt.value, label: opt.label, accounts });
        byGroup.delete(opt.value);
      }
    }
    for (const [grupo, accounts] of byGroup.entries()) {
      orderedGroups.push({ grupo, label: this.grupoDreLabel(grupo), accounts });
    }
    return orderedGroups;
  });

  readonly launchableAccounts = computed(() => {
    const active = this.planoContas().filter((conta) => conta.ativo);
    const analytical = active.filter((conta) => conta.aceitaLancamento);
    return analytical.length > 0 ? analytical : active;
  });

  readonly filteredCentros = computed(() => {
    const term = this.centroSearch().trim().toLowerCase();
    const onlyActive = this.centroSomenteAtivos();
    return this.centrosCusto().filter((cc) => {
      if (onlyActive && !cc.ativo) {
        return false;
      }
      if (!term) {
        return true;
      }
      return (
        cc.codigo.toLowerCase().includes(term) ||
        cc.nome.toLowerCase().includes(term) ||
        cc.tipoOperacional.toLowerCase().includes(term)
      );
    });
  });

  readonly activeCentrosCusto = computed(() => this.centrosCusto().filter((cc) => cc.ativo));

  readonly visiblePendingItems = computed(() => {
    const items = this.pendencias()?.itens ?? [];
    const origin = this.selectedOrigem();
    return origin ? items.filter((item) => item.origemTipo === origin) : items;
  });

  constructor() {
    this.loadInitialData();
  }

  setTab(value: unknown): void {
    if (value === 'plano-contas' || value === 'centros-custo' || value === 'classificacao' || value === 'competencia') {
      this.tab.set(value);
      this.feedbackMessage.set(null);
    }
  }

  setPlanoViewMode(value: unknown): void {
    if (value === 'grouped' || value === 'tree') {
      this.planoViewMode.set(value);
    }
  }

  togglePlanoActiveFilter(checked: boolean): void {
    this.planoSomenteAtivos.set(checked);
    this.loadPlanoContas();
  }

  toggleCentroActiveFilter(checked: boolean): void {
    this.centroSomenteAtivos.set(checked);
    this.loadCentrosCusto();
  }

  refreshCurrentTab(): void {
    const current = this.tab();
    if (current === 'plano-contas') {
      this.loadPlanoContas();
      return;
    }
    if (current === 'centros-custo') {
      this.loadCentrosCusto();
      return;
    }
    if (current === 'classificacao') {
      this.loadClassificacao();
      return;
    }
    this.loadConsolidacao();
  }

  bootstrapPlanoContas(): void {
    if (!this.canMutate()) {
      return;
    }
    this.saving.set(true);
    this.feedbackMessage.set(null);
    this.api
      .bootstrapPlanoContasPadrao()
      .pipe(
        catchError((error: unknown) => {
          this.setErrorFeedback(error, 'Não foi possível inicializar o plano de contas padrão.');
          return of(null);
        }),
        finalize(() => this.saving.set(false))
      )
      .subscribe((res) => {
        if (!res) {
          return;
        }
        this.setSuccessFeedback(
          `Plano padrão processado: ${res.contasCriadas} criada(s), ${res.contasJaExistentes} já existente(s) (total: ${res.totalContas}).`
        );
        this.loadPlanoContas();
      });
  }

  savePlanoConta(): void {
    if (!this.canMutate()) {
      return;
    }
    if (this.planoForm.invalid) {
      this.setWarningFeedback('Informe ao menos código, nome, tipo, natureza, custo e grupo DRE da conta.');
      return;
    }
    const raw = this.planoForm.getRawValue();
    const payload: PlanoContasRequest = {
      codigo: raw.codigo.trim(),
      nome: raw.nome.trim(),
      descricao: raw.descricao.trim() || undefined,
      contaPaiId: raw.contaPaiId ?? undefined,
      tipoConta: raw.tipoConta,
      natureza: raw.natureza,
      classificacaoCusto: raw.classificacaoCusto,
      grupoDre: raw.grupoDre,
      ordemExibicao: Number(raw.ordemExibicao ?? 0),
      aceitaLancamento: raw.aceitaLancamento
    };
    const editingId = this.editingPlanoId();
    this.saving.set(true);
    this.feedbackMessage.set(null);

    const request$ = editingId
      ? this.api.updatePlanoConta(editingId, payload)
      : this.api.createPlanoConta(payload);

    request$
      .pipe(
        catchError((error: unknown) => {
          this.setErrorFeedback(error, 'Não foi possível salvar a conta gerencial.');
          return of(null);
        }),
        finalize(() => this.saving.set(false))
      )
      .subscribe((saved) => {
        if (!saved) {
          return;
        }
        this.setSuccessFeedback(editingId ? 'Conta gerencial atualizada com sucesso.' : 'Conta gerencial criada com sucesso.');
        this.resetPlanoForm();
        this.loadPlanoContas();
      });
  }

  editPlanoConta(conta: PlanoContasResponse): void {
    this.editingPlanoId.set(conta.idPlanoConta);
    this.planoForm.patchValue({
      codigo: conta.codigo,
      nome: conta.nome,
      descricao: conta.descricao ?? '',
      contaPaiId: conta.contaPaiId ?? null,
      tipoConta: conta.tipoConta,
      natureza: conta.natureza,
      classificacaoCusto: conta.classificacaoCusto,
      grupoDre: conta.grupoDre,
      ordemExibicao: conta.ordemExibicao ?? 0,
      aceitaLancamento: conta.aceitaLancamento
    });
  }

  resetPlanoForm(): void {
    this.editingPlanoId.set(null);
    this.planoForm.reset({
      codigo: '',
      nome: '',
      descricao: '',
      contaPaiId: null,
      tipoConta: 'DESPESA',
      natureza: 'DEBITO',
      classificacaoCusto: 'FIXO',
      grupoDre: 'DESPESA_OPERACIONAL',
      ordemExibicao: 0,
      aceitaLancamento: true
    });
  }

  togglePlanoStatus(conta: PlanoContasResponse): void {
    if (!this.canMutate()) {
      return;
    }
    this.saving.set(true);
    this.api
      .togglePlanoContaStatus(conta.idPlanoConta, !conta.ativo)
      .pipe(
        catchError((error: unknown) => {
          this.setErrorFeedback(error, 'Não foi possível alterar o status da conta gerencial.');
          return of(null);
        }),
        finalize(() => this.saving.set(false))
      )
      .subscribe((updated) => {
        if (!updated) {
          return;
        }
        this.setSuccessFeedback(`Conta ${updated.codigo} ${updated.ativo ? 'ativada' : 'inativada'}.`);
        this.loadPlanoContas();
      });
  }

  bootstrapCentrosCusto(): void {
    if (!this.canMutate()) {
      return;
    }
    this.saving.set(true);
    this.feedbackMessage.set(null);
    this.api
      .bootstrapCentrosCustoPadrao()
      .pipe(
        catchError((error: unknown) => {
          this.setErrorFeedback(error, 'Não foi possível inicializar os centros de custo padrão.');
          return of(null);
        }),
        finalize(() => this.saving.set(false))
      )
      .subscribe((res) => {
        if (!res) {
          return;
        }
        if (Array.isArray(res)) {
          this.setSuccessFeedback(`${res.length} centro(s) de custo padrão sincronizado(s).`);
        } else {
          const info = res as CentroCustoBootstrapResponse;
          this.setSuccessFeedback(
            `Centros padrão inicializados: ${info.centrosCriados ?? 0} criado(s), ${info.centrosJaExistentes ?? 0} já existente(s).`
          );
        }
        this.loadCentrosCusto();
      });
  }

  saveCentroCusto(): void {
    if (!this.canMutate()) {
      return;
    }
    if (this.centroForm.invalid) {
      this.setWarningFeedback('Informe código, nome e tipo operacional do centro de custo.');
      return;
    }
    const raw = this.centroForm.getRawValue();
    const payload: CentroCustoRequest = {
      codigo: raw.codigo.trim(),
      nome: raw.nome.trim(),
      descricao: raw.descricao.trim() || undefined,
      tipoOperacional: raw.tipoOperacional,
      responsavelUsuarioId: raw.responsavelUsuarioId ? Number(raw.responsavelUsuarioId) : undefined
    };
    const editingId = this.editingCentroId();
    this.saving.set(true);
    this.feedbackMessage.set(null);

    const request$ = editingId
      ? this.api.updateCentroCusto(editingId, payload)
      : this.api.createCentroCusto(payload);

    request$
      .pipe(
        catchError((error: unknown) => {
          this.setErrorFeedback(error, 'Não foi possível salvar o centro de custo.');
          return of(null);
        }),
        finalize(() => this.saving.set(false))
      )
      .subscribe((saved) => {
        if (!saved) {
          return;
        }
        this.setSuccessFeedback(editingId ? 'Centro de custo atualizado.' : 'Centro de custo criado.');
        this.resetCentroForm();
        this.loadCentrosCusto();
      });
  }

  editCentroCusto(cc: CentroCustoResponse): void {
    this.editingCentroId.set(cc.idCentroCusto);
    this.centroForm.patchValue({
      codigo: cc.codigo,
      nome: cc.nome,
      descricao: cc.descricao ?? '',
      tipoOperacional: cc.tipoOperacional,
      responsavelUsuarioId: cc.responsavelUsuarioId ?? null
    });
  }

  resetCentroForm(): void {
    this.editingCentroId.set(null);
    this.centroForm.reset({
      codigo: '',
      nome: '',
      descricao: '',
      tipoOperacional: 'LOJA',
      responsavelUsuarioId: null
    });
  }

  toggleCentroStatus(cc: CentroCustoResponse): void {
    if (!this.canMutate()) {
      return;
    }
    this.saving.set(true);
    this.api
      .toggleCentroCustoStatus(cc.idCentroCusto, !cc.ativo)
      .pipe(
        catchError((error: unknown) => {
          this.setErrorFeedback(error, 'Não foi possível atualizar o status do centro de custo.');
          return of(null);
        }),
        finalize(() => this.saving.set(false))
      )
      .subscribe((updated) => {
        if (!updated) {
          return;
        }
        this.setSuccessFeedback(`Centro ${updated.codigo} ${updated.ativo ? 'ativado' : 'inativado'}.`);
        this.loadCentrosCusto();
      });
  }

  onOrigemChange(value: '' | OrigemClassificacaoFinanceira): void {
    const origem = value || '';
    this.selectedOrigem.set(origem);
    this.loadPendencias(origem || undefined);
    this.loadRegras();
  }

  aplicarClassificacaoAutomatica(): void {
    if (!this.canMutate()) {
      return;
    }
    this.saving.set(true);
    this.feedbackMessage.set(null);
    this.api
      .aplicarClassificacaoAutomatica(this.selectedOrigem() || undefined)
      .pipe(
        catchError((error: unknown) => {
          this.setErrorFeedback(error, 'Não foi possível aplicar a classificação automática.');
          return of(null);
        }),
        finalize(() => this.saving.set(false))
      )
      .subscribe((res) => {
        if (!res) {
          return;
        }
        this.ultimoLoteResultado.set(res);
        this.setSuccessFeedback(`Classificação em lote: ${res.classificados} de ${res.processados} lançamento(s) classificados.`);
        this.loadClassificacao();
        this.loadConsolidacao();
      });
  }

  pendingKey(item: ItemPendenteClassificacao): string {
    return `${item.origemTipo}:${item.registroId}`;
  }

  pendingDraft(item: ItemPendenteClassificacao): PendingDraft {
    const key = this.pendingKey(item);
    return (
      this.pendingDrafts()[key] ?? {
        planoContaId: item.sugestaoPlanoContaId ?? null,
        centroCustoId: item.sugestaoCentroCustoId ?? null,
        motivo: ''
      }
    );
  }

  updatePendingDraft(item: ItemPendenteClassificacao, patch: Partial<PendingDraft>): void {
    const key = this.pendingKey(item);
    const current = this.pendingDraft(item);
    this.pendingDrafts.update((state) => ({
      ...state,
      [key]: { ...current, ...patch }
    }));
  }

  reclassificarItem(item: ItemPendenteClassificacao): void {
    if (!this.canMutate()) {
      return;
    }
    const draft = this.pendingDraft(item);
    if (!draft.planoContaId) {
      this.setWarningFeedback('Selecione uma conta gerencial antes de classificar o lançamento.');
      return;
    }
    this.saving.set(true);
    this.feedbackMessage.set(null);
    this.api
      .reclassificarManualmente({
        origemTipo: item.origemTipo,
        registroId: item.registroId,
        planoContaId: draft.planoContaId,
        centroCustoId: draft.centroCustoId ?? undefined,
        motivo: draft.motivo.trim() || undefined
      })
      .pipe(
        catchError((error: unknown) => {
          this.setErrorFeedback(error, 'Não foi possível reclassificar o lançamento.');
          return of(null);
        }),
        finalize(() => this.saving.set(false))
      )
      .subscribe((res) => {
        if (res === null) {
          return;
        }
        this.setSuccessFeedback(`Lançamento #${item.registroId} (${this.origemLabel(item.origemTipo)}) classificado.`);
        this.loadClassificacao();
        this.loadConsolidacao();
      });
  }

  saveRegra(): void {
    if (!this.canMutate()) {
      return;
    }
    if (this.regraForm.invalid) {
      this.setWarningFeedback('Informe nome, origem e conta gerencial destino para a regra.');
      return;
    }
    const raw = this.regraForm.getRawValue();
    if (!raw.planoContaId) {
      this.setWarningFeedback('Selecione a conta gerencial destino.');
      return;
    }
    const payload: RegraClassificacaoRequest = {
      nome: raw.nome.trim(),
      origemTipo: raw.origemTipo,
      palavraChave: raw.palavraChave.trim() || undefined,
      tipoDespesaId: raw.tipoDespesaId ?? undefined,
      categoriaId: raw.categoriaId ?? undefined,
      formaPagamentoId: raw.formaPagamentoId ?? undefined,
      fornecedorId: raw.fornecedorId ?? undefined,
      planoContaId: raw.planoContaId,
      centroCustoId: raw.centroCustoId ?? undefined,
      prioridade: Number(raw.prioridade ?? 100)
    };
    const editingId = this.editingRegraId();
    this.saving.set(true);
    this.feedbackMessage.set(null);

    const request$ = editingId
      ? this.api.updateRegraClassificacao(editingId, payload)
      : this.api.createRegraClassificacao(payload);

    request$
      .pipe(
        catchError((error: unknown) => {
          this.setErrorFeedback(error, 'Não foi possível salvar a regra de classificação.');
          return of(null);
        }),
        finalize(() => this.saving.set(false))
      )
      .subscribe((saved) => {
        if (!saved) {
          return;
        }
        this.setSuccessFeedback(editingId ? 'Regra de classificação atualizada.' : 'Regra de classificação criada.');
        this.resetRegraForm();
        this.loadRegras();
      });
  }

  editRegra(regra: RegraClassificacaoResponse): void {
    this.editingRegraId.set(regra.idRegraClassificacao);
    this.regraForm.patchValue({
      nome: regra.nome,
      origemTipo: regra.origemTipo,
      palavraChave: regra.palavraChave ?? '',
      tipoDespesaId: regra.tipoDespesaId ?? null,
      categoriaId: regra.categoriaId ?? null,
      formaPagamentoId: regra.formaPagamentoId ?? null,
      fornecedorId: regra.fornecedorId ?? null,
      planoContaId: regra.planoContaId,
      centroCustoId: regra.centroCustoId ?? null,
      prioridade: regra.prioridade ?? 100
    });
  }

  resetRegraForm(): void {
    this.editingRegraId.set(null);
    this.regraForm.reset({
      nome: '',
      origemTipo: 'DESPESA',
      palavraChave: '',
      tipoDespesaId: null,
      categoriaId: null,
      formaPagamentoId: null,
      fornecedorId: null,
      planoContaId: null,
      centroCustoId: null,
      prioridade: 100
    });
  }

  toggleRegraStatus(regra: RegraClassificacaoResponse): void {
    if (!this.canMutate()) {
      return;
    }
    this.saving.set(true);
    this.api
      .toggleRegraClassificacaoStatus(regra.idRegraClassificacao, !regra.ativo)
      .pipe(
        catchError((error: unknown) => {
          this.setErrorFeedback(error, 'Não foi possível alterar o status da regra.');
          return of(null);
        }),
        finalize(() => this.saving.set(false))
      )
      .subscribe((updated) => {
        if (!updated) {
          return;
        }
        this.setSuccessFeedback(`Regra "${updated.nome}" ${updated.ativo ? 'ativada' : 'inativada'}.`);
        this.loadRegras();
      });
  }

  loadConsolidacao(): void {
    this.loading.set(true);
    this.api
      .getConsolidacaoCompetencia(this.competencia() || undefined)
      .pipe(
        catchError((error: unknown) => {
          this.setErrorFeedback(error, 'Não foi possível carregar a consolidação por competência.');
          return of(null);
        }),
        finalize(() => this.loading.set(false))
      )
      .subscribe((res) => {
        if (res) {
          this.consolidacao.set(res);
        }
      });
  }

  recalcularCompetencia(): void {
    if (!this.canMutate()) {
      return;
    }
    this.saving.set(true);
    this.feedbackMessage.set(null);
    this.api
      .recalcularConsolidacaoCompetencia(this.competencia() || undefined)
      .pipe(
        catchError((error: unknown) => {
          this.setErrorFeedback(error, 'Não foi possível recalcular a competência selecionada.');
          return of(null);
        }),
        finalize(() => this.saving.set(false))
      )
      .subscribe((res) => {
        if (!res) {
          return;
        }
        this.consolidacao.set(res);
        this.setSuccessFeedback(`Competência ${res.competenciaAnoMes} recalculada com sucesso.`);
      });
  }

  grupoDreLabel(grupo: string): string {
    return grupoDreLabel(grupo);
  }

  origemLabel(origem: string): string {
    return origemLabel(origem);
  }

  private loadInitialData(): void {
    this.loading.set(true);
    let failedCore = false;

    forkJoin({
      contas: this.api.listPlanoContas().pipe(
        catchError(() => {
          failedCore = true;
          return of([] as PlanoContasResponse[]);
        })
      ),
      arvore: this.api.getPlanoContasTree().pipe(catchError(() => of([] as PlanoContasResponse[]))),
      centros: this.api.listCentrosCusto().pipe(
        catchError(() => {
          failedCore = true;
          return of([] as CentroCustoResponse[]);
        })
      ),
      regras: this.api.listRegrasClassificacao().pipe(catchError(() => of([] as RegraClassificacaoResponse[]))),
      pendencias: this.api.getPendenciasClassificacao().pipe(catchError(() => of(null))),
      consolidacao: this.api.getConsolidacaoCompetencia(this.competencia()).pipe(catchError(() => of(null))),
      tiposDespesa: this.api.listTiposDespesa().pipe(catchError(() => of([] as TipoDespesa[]))),
      categorias: this.api.list<Categoria>('/api/categorias').pipe(catchError(() => of([] as Categoria[]))),
      formasPagamento: this.api.paymentMethods().pipe(catchError(() => of([] as FormaPagamento[]))),
      fornecedores: this.api.list<Fornecedor>('/api/fornecedores').pipe(catchError(() => of([] as Fornecedor[])))
    })
      .pipe(finalize(() => this.loading.set(false)))
      .subscribe((data) => {
        this.planoContas.set(Array.isArray(data.contas) ? data.contas : []);
        this.planoContasTree.set(Array.isArray(data.arvore) ? data.arvore : []);
        this.centrosCusto.set(Array.isArray(data.centros) ? data.centros : []);
        this.regras.set(Array.isArray(data.regras) ? data.regras : []);
        this.applyPendencias(data.pendencias);
        if (data.consolidacao) {
          this.consolidacao.set(data.consolidacao);
        }
        this.tiposDespesa.set(Array.isArray(data.tiposDespesa) ? data.tiposDespesa : []);
        this.categorias.set(Array.isArray(data.categorias) ? data.categorias : []);
        this.formasPagamento.set(Array.isArray(data.formasPagamento) ? data.formasPagamento : []);
        this.fornecedores.set(Array.isArray(data.fornecedores) ? data.fornecedores : []);

        if (failedCore) {
          this.setWarningFeedback('Alguns módulos financeiros não puderam ser carregados no momento.');
        }
      });
  }

  private loadPlanoContas(): void {
    this.loading.set(true);
    const activeFilter = this.planoSomenteAtivos() ? true : undefined;
    forkJoin({
      contas: this.api.listPlanoContas(activeFilter).pipe(catchError(() => of(null))),
      arvore: this.api.getPlanoContasTree(activeFilter).pipe(catchError(() => of([] as PlanoContasResponse[])))
    })
      .pipe(finalize(() => this.loading.set(false)))
      .subscribe(({ contas, arvore }) => {
        if (contas === null) {
          this.setWarningFeedback('Não foi possível carregar o plano de contas.');
          return;
        }
        this.planoContas.set(Array.isArray(contas) ? contas : []);
        this.planoContasTree.set(Array.isArray(arvore) ? arvore : []);
      });
  }

  private loadCentrosCusto(): void {
    this.loading.set(true);
    const activeFilter = this.centroSomenteAtivos() ? true : undefined;
    this.api
      .listCentrosCusto(activeFilter)
      .pipe(
        catchError((error: unknown) => {
          this.setErrorFeedback(error, 'Não foi possível carregar os centros de custo.');
          return of(null);
        }),
        finalize(() => this.loading.set(false))
      )
      .subscribe((centros) => {
        if (centros) {
          this.centrosCusto.set(Array.isArray(centros) ? centros : []);
        }
      });
  }

  private loadClassificacao(): void {
    this.loading.set(true);
    const origem = this.selectedOrigem() || undefined;
    forkJoin({
      pendencias: this.api.getPendenciasClassificacao(origem).pipe(catchError(() => of(null))),
      regras: this.api.listRegrasClassificacao(origem).pipe(catchError(() => of(null)))
    })
      .pipe(finalize(() => this.loading.set(false)))
      .subscribe(({ pendencias, regras }) => {
        if (pendencias) {
          this.applyPendencias(pendencias);
        }
        if (regras) {
          this.regras.set(Array.isArray(regras) ? regras : []);
        }
      });
  }

  private loadPendencias(
    origem: OrigemClassificacaoFinanceira | string | undefined = this.selectedOrigem() || undefined
  ): void {
    this.api
      .getPendenciasClassificacao(origem)
      .pipe(
        catchError((error: unknown) => {
          this.setErrorFeedback(error, 'Não foi possível carregar as pendências de classificação.');
          return of(null);
        })
      )
      .subscribe((pendencias) => {
        if (pendencias) {
          this.applyPendencias(pendencias);
        }
      });
  }

  private loadRegras(): void {
    this.api
      .listRegrasClassificacao(this.selectedOrigem() || undefined)
      .pipe(catchError(() => of([] as RegraClassificacaoResponse[])))
      .subscribe((regras) => {
        this.regras.set(Array.isArray(regras) ? regras : []);
      });
  }

  private applyPendencias(response: PendenciaClassificacaoResponse | null): void {
    this.pendencias.set(response);
    if (!response?.itens) {
      return;
    }
    const nextDrafts: Record<string, PendingDraft> = {};
    const previous = this.pendingDrafts();
    for (const item of response.itens) {
      const key = this.pendingKey(item);
      nextDrafts[key] = previous[key] ?? {
        planoContaId: item.sugestaoPlanoContaId ?? null,
        centroCustoId: item.sugestaoCentroCustoId ?? null,
        motivo: ''
      };
    }
    this.pendingDrafts.set(nextDrafts);
  }

  private setSuccessFeedback(message: string): void {
    this.feedbackTone.set('success');
    this.feedbackDetails.set([]);
    this.feedbackTraceId.set(undefined);
    this.feedbackMessage.set(message);
  }

  private setWarningFeedback(message: string): void {
    this.feedbackTone.set('warning');
    this.feedbackDetails.set([]);
    this.feedbackTraceId.set(undefined);
    this.feedbackMessage.set(message);
  }

  private setErrorFeedback(error: unknown, fallback: string): void {
    this.feedbackTone.set('danger');
    const parsed = parseApiError(error, fallback);
    if (parsed.status === 401 || parsed.status === 403) {
      this.feedbackDetails.set([]);
      this.feedbackTraceId.set(parsed.traceId);
      this.feedbackMessage.set('Seu perfil não possui permissão para alterar dados da Fundação Financeira.');
      return;
    }
    this.feedbackDetails.set(flattenApiErrorMessages(parsed).filter((item) => item !== parsed.message));
    this.feedbackTraceId.set(parsed.traceId);
    this.feedbackMessage.set(parsed.message);
  }
}
