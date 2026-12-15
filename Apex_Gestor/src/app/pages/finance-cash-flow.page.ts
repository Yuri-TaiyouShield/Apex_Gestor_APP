import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, OnInit, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { IonContent } from '@ionic/angular/standalone';
import { forkJoin } from 'rxjs';

import { flattenApiErrorMessages, parseApiError } from '../core/api-error';
import { ApexApiService } from '../core/apex-api.service';
import { AuthService } from '../core/auth.service';
import { formatCurrencyBrl } from '../core/formatters';
import {
  BaixaTituloFinanceiroRequest,
  CentroCustoResponse,
  ConciliacaoItemResponse,
  ConciliacaoManualRequest,
  ConciliacaoResumoResponse,
  ContaFinanceiraRequest,
  FluxoCaixaCenarioProjecao,
  FluxoCaixaPainelResponse,
  FluxoCaixaPrevistoItem,
  FluxoCaixaQueryParams,
  FluxoCaixaSimulacaoRequest,
  GerarParcelasRequest,
  ImportacaoExtratoRequest,
  MovimentacaoFinanceiraResponse,
  PlanoContasResponse,
  StatusConciliacaoFinanceira,
  TransferenciaInternaRequest
} from '../core/models';
import { DialogService } from '../core/ui/dialog.service';
import { ApexErrorSummaryComponent } from '../shared/ui/error-summary/apex-error-summary.component';
import { ApexBreadcrumb, ApexPageHeaderComponent } from '../shared/ui/page-header/apex-page-header.component';
import { ApexStatusBadgeComponent } from '../shared/ui/status-badge/apex-status-badge.component';
import { CashFlowCalendarioTabComponent } from './finance/cash-flow/cash-flow-calendario-tab.component';
import { CashFlowConciliacaoTabComponent } from './finance/cash-flow/cash-flow-conciliacao-tab.component';
import { CashFlowPrevistoTabComponent } from './finance/cash-flow/cash-flow-previsto-tab.component';
import { CashFlowProjetadoTabComponent } from './finance/cash-flow/cash-flow-projetado-tab.component';
import { CashFlowRealizadoTabComponent } from './finance/cash-flow/cash-flow-realizado-tab.component';
import {
  CASH_FLOW_EDIT_ROLES,
  CashFlowTab,
  monthEndIsoDate,
  monthStartIsoDate,
  todayIsoDate
} from './finance/cash-flow/cash-flow.constants';

@Component({
  selector: 'app-finance-cash-flow-page',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    CommonModule,
    FormsModule,
    RouterLink,
    IonContent,
    ApexPageHeaderComponent,
    ApexStatusBadgeComponent,
    ApexErrorSummaryComponent,
    CashFlowRealizadoTabComponent,
    CashFlowPrevistoTabComponent,
    CashFlowProjetadoTabComponent,
    CashFlowCalendarioTabComponent,
    CashFlowConciliacaoTabComponent
  ],
  templateUrl: './finance-cash-flow.page.html',
  styleUrl: './finance-cash-flow.page.css'
})
export class FinanceCashFlowPage implements OnInit {
  private readonly api = inject(ApexApiService);
  private readonly auth = inject(AuthService);
  private readonly dialog = inject(DialogService);

  readonly breadcrumbs: readonly ApexBreadcrumb[] = [
    { label: 'Início', link: '/' },
    { label: 'Fluxo de Caixa & Tesouraria' }
  ];

  readonly carregando = signal(false);
  readonly erro = signal<string | null>(null);
  readonly erroDetails = signal<string[]>([]);
  readonly erroTraceId = signal<string | undefined>(undefined);
  readonly mensagemSucesso = signal<string | null>(null);

  readonly abaAtiva = signal<CashFlowTab>('realizado');
  readonly painel = signal<FluxoCaixaPainelResponse | null>(null);
  readonly conciliacao = signal<ConciliacaoResumoResponse | null>(null);
  readonly centrosCusto = signal<CentroCustoResponse[]>([]);
  readonly planoContas = signal<PlanoContasResponse[]>([]);
  readonly simulacaoAtiva = signal(false);

  filtroDataInicio = monthStartIsoDate();
  filtroDataFim = monthEndIsoDate();
  filtroContaFinanceiraId: number | null = null;
  filtroCentroCustoId: number | null = null;
  filtroConsolidarFiliais = false;

  readonly filtroNaturezaPrevisto = signal<'TODOS' | 'ENTRADA' | 'SAIDA'>('TODOS');
  readonly filtroPrazoPrevisto = signal<'TODOS' | 'A_VENCER' | 'VENCIDO'>('TODOS');
  readonly filtroCenarioProjecao = signal<'TODOS' | 'OTIMISTA' | 'REALISTA' | 'PESSIMISTA'>('TODOS');

  readonly itemSelecionadoBaixa = signal<FluxoCaixaPrevistoItem | null>(null);

  novaContaForm: ContaFinanceiraRequest = {
    codigo: '',
    nome: '',
    tipoConta: 'CONTA_CORRENTE',
    saldoInicial: 0,
    padrao: false,
    ativo: true
  };

  transferenciaForm: TransferenciaInternaRequest = {
    contaOrigemId: 0,
    contaDestinoId: 0,
    valor: 0,
    dataTransferencia: todayIsoDate(),
    descricao: '',
    documentoReferencia: ''
  };

  parcelasForm: GerarParcelasRequest = {
    natureza: 'RECEBER',
    descricao: '',
    valorTotal: 0,
    quantidadeParcelas: 2,
    intervaloDias: 30,
    primeiroVencimento: todayIsoDate(),
    modalidadeRecebivel: 'BOLETO',
    taxaPercentualCartao: 0,
    contaFinanceiraId: null,
    recorrente: false
  };

  baixaForm: BaixaTituloFinanceiroRequest = {
    valorLiquidado: 0,
    dataLiquidacao: todayIsoDate(),
    contaFinanceiraId: null,
    valorTaxa: 0,
    taxaAntecipacao: 0,
    valorJurosDesconto: 0,
    antecipacaoRecebivel: false,
    observacao: ''
  };

  simulacaoForm: FluxoCaixaSimulacaoRequest = {
    horizonteDias: 90,
    saidaSimuladaAdicional: 0,
    investimentoPlanejado: 0,
    entradaSimuladaAdicional: 0,
    dataSimulacao: todayIsoDate(),
    simularAntecipacaoCartao: false,
    taxaAntecipacaoSimuladaPercentual: 2.5
  };

  importacaoForm: ImportacaoExtratoRequest = {
    contaFinanceiraId: 0,
    tipoConciliacao: 'BANCARIA',
    formatoOrigem: 'CSV',
    conteudoArquivo: ''
  };

  readonly podeEditar = computed(() => {
    const roles = this.auth.user()?.roles ?? [];
    return roles.some((r) => CASH_FLOW_EDIT_ROLES.includes(r));
  });

  readonly itensPrevistosFiltrados = computed(() => {
    const lista = this.painel()?.itensPrevistos ?? [];
    const nat = this.filtroNaturezaPrevisto();
    const prazo = this.filtroPrazoPrevisto();
    return lista.filter((item) => {
      if (nat !== 'TODOS' && item.natureza !== nat) {
        return false;
      }
      if (prazo === 'VENCIDO' && item.situacaoVencimento !== 'VENCIDO') {
        return false;
      }
      if (prazo === 'A_VENCER' && item.situacaoVencimento === 'VENCIDO') {
        return false;
      }
      return true;
    });
  });

  readonly cenariosFiltrados = computed<FluxoCaixaCenarioProjecao[]>(() => {
    const lista = this.painel()?.cenariosProjecao ?? [];
    const cenario = this.filtroCenarioProjecao();
    if (cenario === 'TODOS') {
      return lista;
    }
    return lista.filter((c) => c.codigoCenario === cenario);
  });

  ngOnInit(): void {
    this.recarregarTudo();
  }

  recarregarTudo(): void {
    this.carregando.set(true);
    this.clearError();

    forkJoin({
      painel: this.api.getFluxoCaixaPainel(this.buildQueryParams()),
      centros: this.api.listCentrosCusto(true),
      contas: this.api.listPlanoContas(true),
      conciliacao: this.api.getConciliacaoFinanceira(this.filtroContaFinanceiraId)
    }).subscribe({
      next: ({ painel, centros, contas, conciliacao }) => {
        this.painel.set(painel);
        this.simulacaoAtiva.set(false);
        this.centrosCusto.set(centros);
        this.planoContas.set(contas);
        this.conciliacao.set(conciliacao);
        if (!this.importacaoForm.contaFinanceiraId && painel.contasFinanceiras.length > 0) {
          this.importacaoForm.contaFinanceiraId = painel.contasFinanceiras[0].idContaFinanceira;
        }
        this.carregando.set(false);
      },
      error: (err: unknown) => {
        this.setApiError(err, 'Não foi possível carregar o painel de Fluxo de Caixa.');
        this.carregando.set(false);
      }
    });
  }

  aplicarFiltros(): void {
    this.carregando.set(true);
    this.clearError();
    this.api.getFluxoCaixaPainel(this.buildQueryParams()).subscribe({
      next: (res) => {
        this.painel.set(res);
        if (res.resumoConciliacao) {
          this.conciliacao.set(res.resumoConciliacao);
        }
        this.simulacaoAtiva.set(false);
        if (!this.importacaoForm.contaFinanceiraId && res.contasFinanceiras.length > 0) {
          this.importacaoForm.contaFinanceiraId = res.contasFinanceiras[0].idContaFinanceira;
        }
        this.carregando.set(false);
      },
      error: (err: unknown) => {
        this.setApiError(err, 'Falha ao atualizar os filtros do Fluxo de Caixa.');
        this.carregando.set(false);
      }
    });
  }

  selecionarAbaConciliacao(): void {
    this.abaAtiva.set('conciliacao');
    this.carregarConciliacao();
  }

  carregarConciliacao(): void {
    this.clearError();
    this.api.getConciliacaoFinanceira(this.filtroContaFinanceiraId).subscribe({
      next: (res) => this.conciliacao.set(res),
      error: (err: unknown) => this.setApiError(err, 'Falha ao consultar itens de conciliação financeira.')
    });
  }

  executarBootstrapContas(): void {
    this.clearError();
    this.api.bootstrapContasFinanceiras().subscribe({
      next: () => {
        this.mensagemSucesso.set('Contas financeiras padrão inicializadas com sucesso.');
        this.aplicarFiltros();
      },
      error: (err: unknown) => this.setApiError(err, 'Não foi possível inicializar as contas financeiras padrão.')
    });
  }

  criarNovaContaFinanceira(): void {
    this.clearError();
    if (!this.novaContaForm.codigo.trim() || !this.novaContaForm.nome.trim()) {
      this.setValidationError('Informe o código e o nome da conta financeira.');
      return;
    }
    this.api.createContaFinanceira(this.novaContaForm).subscribe({
      next: () => {
        this.mensagemSucesso.set('Conta financeira cadastrada com sucesso.');
        this.novaContaForm = {
          codigo: '',
          nome: '',
          tipoConta: 'CONTA_CORRENTE',
          saldoInicial: 0,
          padrao: false,
          ativo: true
        };
        this.aplicarFiltros();
      },
      error: (err: unknown) => this.setApiError(err, 'Erro ao criar conta financeira.')
    });
  }

  realizarTransferencia(): void {
    this.clearError();
    if (
      !this.transferenciaForm.contaOrigemId ||
      !this.transferenciaForm.contaDestinoId ||
      this.transferenciaForm.contaOrigemId === this.transferenciaForm.contaDestinoId ||
      this.transferenciaForm.valor <= 0
    ) {
      this.setValidationError('Selecione contas de origem e destino distintas e um valor positivo.');
      return;
    }
    this.api.transferirEntreContas(this.transferenciaForm).subscribe({
      next: () => {
        this.mensagemSucesso.set('Transferência entre contas próprias registrada sem impactar a DRE.');
        this.transferenciaForm.valor = 0;
        this.aplicarFiltros();
      },
      error: (err: unknown) => this.setApiError(err, 'Não foi possível registrar a transferência interna.')
    });
  }

  async estornarMovimentacao(mov: MovimentacaoFinanceiraResponse): Promise<void> {
    this.clearError();
    const confirmed = await this.dialog.confirm({
      title: 'Estornar movimentação financeira',
      message: `Confirmar o estorno de "${mov.descricao}" (${this.formatCurrency(mov.valorLiquido)})? A trilha de auditoria será preservada.`,
      confirmLabel: 'Confirmar estorno',
      cancelLabel: 'Cancelar',
      tone: 'warning'
    });
    if (!confirmed) {
      return;
    }
    this.api
      .estornarMovimentacaoFinanceira(mov.idMovimentacaoFinanceira, {
        motivo: `Estorno solicitado no painel para ${mov.descricao}`,
        dataEstorno: todayIsoDate()
      })
      .subscribe({
        next: () => {
          this.mensagemSucesso.set('Movimentação estornada com trilha de auditoria preservada.');
          this.aplicarFiltros();
        },
        error: (err: unknown) => this.setApiError(err, 'Não foi possível estornar a movimentação selecionada.')
      });
  }

  gerarParcelas(): void {
    this.clearError();
    if (!this.parcelasForm.descricao.trim() || this.parcelasForm.valorTotal <= 0) {
      this.setValidationError('Preencha a descrição e um valor total maior que zero para gerar as parcelas.');
      return;
    }
    const payload: GerarParcelasRequest = {
      ...this.parcelasForm,
      intervaloDias: this.parcelasForm.intervaloDias && this.parcelasForm.intervaloDias >= 1 ? this.parcelasForm.intervaloDias : 30
    };
    this.api.gerarParcelasFluxoCaixa(payload).subscribe({
      next: (geradas) => {
        this.mensagemSucesso.set(`${geradas.length} parcela(s) gerada(s) no fluxo de caixa previsto.`);
        this.aplicarFiltros();
      },
      error: (err: unknown) => this.setApiError(err, 'Erro ao gerar parcelas no fluxo de caixa.')
    });
  }

  prepararBaixaTitulo(item: FluxoCaixaPrevistoItem): void {
    this.itemSelecionadoBaixa.set(item);
    const defaultContaId = this.painel()?.contasFinanceiras?.[0]?.idContaFinanceira ?? null;
    const saldoBrutoRestante = Math.max(0, Number(item.valorBruto ?? 0) - Number(item.valorPagoAcumulado ?? 0));
    this.baixaForm = {
      valorLiquidado: saldoBrutoRestante > 0 ? saldoBrutoRestante : item.saldoAbertoLiquido,
      dataLiquidacao: todayIsoDate(),
      contaFinanceiraId: defaultContaId,
      valorTaxa: item.valorTaxaPrevista ?? 0,
      taxaAntecipacao: 0,
      valorJurosDesconto: 0,
      antecipacaoRecebivel: false,
      observacao: `Baixa do título #${item.registroId}`
    };
  }

  confirmarBaixaTitulo(): void {
    this.clearError();
    const sel = this.itemSelecionadoBaixa();
    if (!sel || this.baixaForm.valorLiquidado <= 0) {
      return;
    }
    const isReceber = sel.origemTipo === 'CONTA_RECEBER' || sel.origemTipo === 'REPASSE_CARTAO';
    const obs = isReceber
      ? this.api.baixarContaReceber(sel.registroId, this.baixaForm)
      : this.api.baixarContaPagar(sel.registroId, this.baixaForm);

    obs.subscribe({
      next: () => {
        this.mensagemSucesso.set(`Liquidação registrada com sucesso para #${sel.registroId}.`);
        this.itemSelecionadoBaixa.set(null);
        this.aplicarFiltros();
      },
      error: (err: unknown) => this.setApiError(err, 'Falha ao registrar a baixa do título financeiro.')
    });
  }

  executarSimulacao(): void {
    this.clearError();
    this.carregando.set(true);
    this.api.simularFluxoCaixa(this.simulacaoForm, this.buildQueryParams()).subscribe({
      next: (cenariosSimulados) => {
        const atual = this.painel();
        if (atual) {
          this.painel.set({
            ...atual,
            cenariosProjecao: cenariosSimulados
          });
        }
        this.simulacaoAtiva.set(true);
        this.carregando.set(false);
        this.mensagemSucesso.set('Simulação de liquidez aplicada (nenhum dado real foi alterado).');
      },
      error: (err: unknown) => {
        this.setApiError(err, 'Não foi possível executar a simulação de fluxo de caixa.');
        this.carregando.set(false);
      }
    });
  }

  limparSimulacao(): void {
    this.aplicarFiltros();
  }

  importarExtrato(): void {
    this.clearError();
    const contaId =
      this.importacaoForm.contaFinanceiraId ||
      this.painel()?.contasFinanceiras?.[0]?.idContaFinanceira ||
      0;
    if (!contaId || !this.importacaoForm.conteudoArquivo?.trim()) {
      this.setValidationError('Selecione uma conta financeira e cole o conteúdo do extrato CSV ou OFX.');
      return;
    }
    const payload: ImportacaoExtratoRequest = {
      ...this.importacaoForm,
      contaFinanceiraId: contaId
    };
    this.api.importarExtratoConciliacao(payload).subscribe({
      next: (res) => {
        this.conciliacao.set(res);
        this.mensagemSucesso.set('Extrato processado e conciliado com sucesso.');
        this.importacaoForm.conteudoArquivo = '';
        this.aplicarFiltros();
      },
      error: (err: unknown) => this.setApiError(err, 'Falha ao importar o extrato para conciliação.')
    });
  }

  resolverConciliacaoManual(
    item: ConciliacaoItemResponse,
    novoStatus: StatusConciliacaoFinanceira
  ): void {
    this.clearError();
    const req: ConciliacaoManualRequest = {
      conciliacaoItemId: item.idConciliacaoItem,
      novoStatus,
      observacao: `Resolução manual (${novoStatus}) pelo painel de conciliação`
    };
    this.api.conciliarManualmente(req).subscribe({
      next: () => {
        this.mensagemSucesso.set(`Item de conciliação atualizado (${novoStatus}).`);
        this.carregarConciliacao();
      },
      error: (err: unknown) => this.setApiError(err, 'Erro ao atualizar o item de conciliação.')
    });
  }

  formatCurrency(value: number | null | undefined): string {
    return formatCurrencyBrl(value);
  }

  private buildQueryParams(): FluxoCaixaQueryParams {
    return {
      dataInicio: this.filtroDataInicio,
      dataFim: this.filtroDataFim,
      contaFinanceiraId: this.filtroContaFinanceiraId,
      centroCustoId: this.filtroCentroCustoId,
      consolidarFiliais: this.filtroConsolidarFiliais
    };
  }

  private clearError(): void {
    this.erro.set(null);
    this.erroDetails.set([]);
    this.erroTraceId.set(undefined);
  }

  private setValidationError(message: string): void {
    this.erro.set(message);
    this.erroDetails.set([]);
    this.erroTraceId.set(undefined);
  }

  private setApiError(error: unknown, fallback: string): void {
    const parsed = parseApiError(error, fallback);
    this.erro.set(parsed.message);
    this.erroDetails.set(flattenApiErrorMessages(parsed).filter((item) => item !== parsed.message));
    this.erroTraceId.set(parsed.traceId);
  }
}
