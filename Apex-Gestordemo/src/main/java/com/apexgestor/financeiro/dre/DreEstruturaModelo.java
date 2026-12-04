package com.apexgestor.financeiro.dre;

import DTO.DreLancamentoOrigemDTO;
import Model.GrupoDreGerencial;
import Model.PlanoContasGerencial;
import Service.DreGerencialService.DefinicaoLinhaDre;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Definicao canonica da estrutura DRE de 17 linhas (CPC 26 / Lei 6.404) e tipos compartilhados.
 */
public final class DreEstruturaModelo {

    public static final BigDecimal CEM = new BigDecimal("100");
    public static final int MAX_DIAS_PERIODO = 731;
    public static final int MAX_MESES_EVOLUCAO = 24;

    public static final List<DefinicaoLinhaDre> ESTRUTURA_17_LINHAS = List.of(
            new DefinicaoLinhaDre(1, "RECEITA_BRUTA_VENDAS", "1. Receita Bruta de Vendas",
                    "RECEITA", "+", List.of(GrupoDreGerencial.RECEITA_BRUTA),
                    "Total faturado com vendas finalizadas e receitas operacionais pelo regime de competencia, antes de devolucoes, descontos e impostos."),
            new DefinicaoLinhaDre(2, "DEVOLUCOES_CANCELAMENTOS", "2. (-) Devolucoes e Cancelamentos",
                    "DEDUCAO", "-", List.of(GrupoDreGerencial.DEVOLUCOES_CANCELAMENTOS),
                    "Vendas devolvidas pelos clientes no periodo que reduzem o faturamento bruto."),
            new DefinicaoLinhaDre(3, "DESCONTOS_CONCEDIDOS", "3. (-) Descontos Concedidos",
                    "DEDUCAO", "-", List.of(GrupoDreGerencial.DESCONTOS_CONCEDIDOS),
                    "Descontos comerciais concedidos nas vendas finalizadas do periodo."),
            new DefinicaoLinhaDre(4, "TRIBUTOS_SOBRE_VENDAS", "4. (-) Deducoes e Tributos sobre Vendas",
                    "DEDUCAO", "-", List.of(GrupoDreGerencial.TRIBUTOS_SOBRE_VENDAS),
                    "Impostos incidentes diretamente sobre o faturamento (Simples Nacional, ICMS, PIS, COFINS, ISS)."),
            new DefinicaoLinhaDre(5, "RECEITA_LIQUIDA", "5. (=) Receita Liquida Operacional",
                    "RESULTADO_PARCIAL", "=", List.of(),
                    "Quanto efetivamente fica na empresa apos abater devolucoes, descontos e impostos sobre vendas. Base 100% da Analise Vertical."),
            new DefinicaoLinhaDre(6, "CMV", "6. (-) CMV - Custo das Mercadorias Vendidas",
                    "CUSTO", "-", List.of(GrupoDreGerencial.CMV),
                    "Custo de aquisicao dos produtos que foram efetivamente vendidos no periodo (abatendo itens devolvidos ao estoque)."),
            new DefinicaoLinhaDre(7, "LUCRO_BRUTO", "7. (=) Lucro Bruto",
                    "RESULTADO_PARCIAL", "=", List.of(),
                    "Ganho direto das vendas apos pagar o custo das mercadorias vendidas, disponivel para cobrir as despesas da loja."),
            new DefinicaoLinhaDre(8, "DESPESAS_COMERCIAIS", "8. (-) Despesas Comerciais",
                    "DESPESA", "-", List.of(GrupoDreGerencial.DESPESA_COMERCIAL),
                    "Gastos para vender e atrair clientes: comissoes, propaganda, embalagens e acoes promocionais."),
            new DefinicaoLinhaDre(9, "DESPESAS_ADMINISTRATIVAS", "9. (-) Despesas Administrativas",
                    "DESPESA", "-", List.of(GrupoDreGerencial.DESPESA_ADMINISTRATIVA),
                    "Gastos de gestao e suporte: contabilidade, sistemas, material de escritorio e servicos terceirizados."),
            new DefinicaoLinhaDre(10, "DESPESAS_OPERACIONAIS", "10. (-) Despesas Operacionais e Infraestrutura",
                    "DESPESA", "-", List.of(GrupoDreGerencial.DESPESA_OPERACIONAL, GrupoDreGerencial.DESPESA_INFRAESTRUTURA),
                    "Gastos de funcionamento e ocupacao da loja: aluguel, energia, agua, internet, manutencao e limpeza."),
            new DefinicaoLinhaDre(11, "DESPESAS_PESSOAL", "11. (-) Despesas com Pessoal",
                    "DESPESA", "-", List.of(GrupoDreGerencial.DESPESA_PESSOAL),
                    "Salarios, pro-labore, ferias, 13o, FGTS, INSS e beneficios da equipe."),
            new DefinicaoLinhaDre(12, "OUTRAS_RECEITAS_DESPESAS_OPERACIONAIS", "12. (+/-) Outras Receitas e Despesas Operacionais",
                    "OUTRAS", "+/-", List.of(
                            GrupoDreGerencial.OUTRAS_RECEITAS,
                            GrupoDreGerencial.OUTRAS_DESPESAS),
                    "Saldo liquido entre outras receitas operacionais eventuais e outras despesas operacionais nao classificadas nos grupos anteriores."),
            new DefinicaoLinhaDre(13, "RESULTADO_OPERACIONAL", "13. (=) Resultado Operacional (Antes do Resultado Financeiro)",
                    "RESULTADO_PARCIAL", "=", List.of(),
                    "Resultado gerado exclusivamente pela operacao principal da loja, antes do impacto de juros, tarifas e rendimentos financeiros (CPC 26)."),
            new DefinicaoLinhaDre(14, "RESULTADO_FINANCEIRO_LIQUIDO", "14. (+/-) Resultado Financeiro Liquido",
                    "FINANCEIRO", "+/-", List.of(
                            GrupoDreGerencial.RECEITA_FINANCEIRA,
                            GrupoDreGerencial.DESPESA_FINANCEIRA),
                    "Diferenca entre receitas financeiras (rendimentos, descontos obtidos) e despesas financeiras (juros pagos, tarifas bancarias e taxas de antecipacao/maquininha)."),
            new DefinicaoLinhaDre(15, "RESULTADO_ANTES_TRIBUTOS", "15. (=) Resultado Antes dos Tributos sobre o Lucro (LAIR)",
                    "RESULTADO_PARCIAL", "=", List.of(),
                    "Resultado economico operacional somado ao resultado financeiro liquido, antes da deducao de IRPJ e CSLL."),
            new DefinicaoLinhaDre(16, "TRIBUTOS_SOBRE_LUCRO", "16. (-) Tributos sobre o Lucro",
                    "DEDUCAO", "-", List.of(GrupoDreGerencial.TRIBUTOS_SOBRE_LUCRO),
                    "IRPJ e CSLL quando aplicaveis ao regime tributario e devidamente parametrizados/lancados."),
            new DefinicaoLinhaDre(17, "RESULTADO_LIQUIDO_GERENCIAL", "17. (=) Resultado Liquido Gerencial do Exercicio",
                    "RESULTADO_FINAL", "=", List.of(),
                    "Lucro ou prejuizo economico final do periodo pelo regime de competencia. Indica se a empresa gerou ou consumiu riqueza.")
    );

    private DreEstruturaModelo() {
    }

    public record JanelaPeriodo(
            String tipoPeriodo,
            String rotulo,
            LocalDate inicio,
            LocalDate fim,
            String rotuloComparacao,
            LocalDate comparacaoInicio,
            LocalDate comparacaoFim) {
    }

    public record FilialInfo(Long idFilial, String codigo, String nome) {
    }

    public record EscopoFiliais(
            List<Long> filiaisIds,
            Long filialReferenciaPlano,
            Long filialUnicaId,
            String rotuloFilial,
            boolean consolidadoEmpresa) {
    }

    public static final class AcumuladorConta {
        private final PlanoContasGerencial conta;
        private BigDecimal valor = BigDecimal.ZERO;
        private long quantidade = 0L;

        public AcumuladorConta(PlanoContasGerencial conta) {
            this.conta = conta;
        }

        public PlanoContasGerencial getConta() {
            return conta;
        }

        public BigDecimal getValor() {
            return valor;
        }

        public long getQuantidade() {
            return quantidade;
        }

        public void acumular(BigDecimal delta, long qtd) {
            this.valor = this.valor.add(nvl(delta));
            this.quantidade += qtd;
            if (this.quantidade == 0 && this.valor.signum() != 0) {
                this.quantidade = 1L;
            }
        }
    }

    public static final class RollupContaCodigo {
        private final PlanoContasGerencial conta;
        private BigDecimal valor = BigDecimal.ZERO;
        private long quantidade = 0L;

        public RollupContaCodigo(PlanoContasGerencial conta) {
            this.conta = conta;
        }

        public PlanoContasGerencial getConta() {
            return conta;
        }

        public BigDecimal getValor() {
            return valor;
        }

        public long getQuantidade() {
            return quantidade;
        }

        public void somar(BigDecimal delta, long qtd) {
            this.valor = this.valor.add(nvl(delta));
            this.quantidade += qtd;
        }
    }

    public record ApuracaoBruta(
            Map<Long, PlanoContasGerencial> contasPorId,
            Map<String, PlanoContasGerencial> contasPorCodigo,
            Map<Long, AcumuladorConta> acumuladorPorConta,
            Map<GrupoDreGerencial, BigDecimal> valoresSemContaPorGrupo,
            Map<GrupoDreGerencial, Long> qtdSemContaPorGrupo,
            List<DreLancamentoOrigemDTO> lancamentos,
            long lancamentosSemClassificacao,
            BigDecimal valorSemClassificacao,
            BigDecimal entradasRealizadasCaixa,
            BigDecimal saidasRealizadasCaixa,
            List<String> avisos) {
    }

    public record Totais17Linhas(
            BigDecimal receitaBruta,
            BigDecimal deducoesTotais,
            BigDecimal receitaLiquida,
            BigDecimal cmv,
            BigDecimal lucroBruto,
            BigDecimal despesasOperacionaisTotais,
            BigDecimal resultadoOperacional,
            BigDecimal resultadoFinanceiroLiquido,
            BigDecimal resultadoAntesTributos,
            BigDecimal tributosSobreLucro,
            BigDecimal resultadoLiquidoGerencial,
            Map<Integer, BigDecimal> porLinha) {
    }

    public static BigDecimal somaGrupo(
            Map<Long, AcumuladorConta> acumuladorPorConta,
            Map<GrupoDreGerencial, BigDecimal> valoresSemConta,
            GrupoDreGerencial grupo) {
        BigDecimal total = nvl(valoresSemConta.get(grupo));
        for (AcumuladorConta acc : acumuladorPorConta.values()) {
            if (acc.getConta().getGrupoDre() == grupo) {
                total = total.add(acc.getValor());
            }
        }
        return total;
    }

    public static long qtdGrupo(
            Map<Long, AcumuladorConta> acumuladorPorConta,
            Map<GrupoDreGerencial, Long> qtdSemConta,
            GrupoDreGerencial grupo) {
        long total = qtdSemConta.getOrDefault(grupo, 0L);
        for (AcumuladorConta acc : acumuladorPorConta.values()) {
            if (acc.getConta().getGrupoDre() == grupo) {
                total += acc.getQuantidade();
            }
        }
        return total;
    }

    public static DefinicaoLinhaDre resolverDefinicaoLinha(Integer numeroLinha, String codigoLinha) {
        if (numeroLinha != null) {
            return ESTRUTURA_17_LINHAS.stream()
                    .filter(d -> d.numero() == numeroLinha)
                    .findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("numeroLinha da DRE deve estar entre 1 e 17."));
        }
        if (codigoLinha != null && !codigoLinha.isBlank()) {
            String norm = codigoLinha.trim().toUpperCase(Locale.ROOT);
            return ESTRUTURA_17_LINHAS.stream()
                    .filter(d -> d.codigo().equals(norm))
                    .findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("codigoLinha da DRE desconhecido: " + codigoLinha));
        }
        return null;
    }

    public static DefinicaoLinhaDre resolverLinhaPorGrupo(GrupoDreGerencial grupo, int fallbackNumero) {
        if (grupo != null) {
            for (DefinicaoLinhaDre d : ESTRUTURA_17_LINHAS) {
                if (d.grupos().contains(grupo)) {
                    return d;
                }
            }
        }
        return ESTRUTURA_17_LINHAS.get(Math.max(0, Math.min(ESTRUTURA_17_LINHAS.size() - 1, fallbackNumero - 1)));
    }

    public static String classificarStatusVariacao(String tipoLinha, BigDecimal atual, BigDecimal anterior) {
        if (anterior == null || anterior.compareTo(BigDecimal.ZERO) == 0) {
            return "SEM_BASE";
        }
        int cmp = atual.compareTo(anterior);
        if (cmp == 0) {
            return "ESTAVEL";
        }
        boolean aumentoBom = "RECEITA".equals(tipoLinha)
                || "RESULTADO_PARCIAL".equals(tipoLinha)
                || "RESULTADO_FINAL".equals(tipoLinha)
                || "OUTRAS".equals(tipoLinha)
                || "FINANCEIRO".equals(tipoLinha);
        if (aumentoBom) {
            return cmp > 0 ? "FAVORAVEL" : "DESFAVORAVEL";
        }
        return cmp < 0 ? "FAVORAVEL" : "DESFAVORAVEL";
    }

    public static BigDecimal calcPercent(BigDecimal parte, BigDecimal base) {
        if (parte == null || base == null || base.compareTo(BigDecimal.ZERO) == 0) {
            return null;
        }
        return parte.multiply(CEM).divide(base.abs(), 2, RoundingMode.HALF_UP);
    }

    public static BigDecimal calcHorizontalPercent(BigDecimal atual, BigDecimal anterior) {
        if (atual == null || anterior == null || anterior.compareTo(BigDecimal.ZERO) == 0) {
            return null;
        }
        return atual.subtract(anterior)
                .multiply(CEM)
                .divide(anterior.abs(), 2, RoundingMode.HALF_UP);
    }

    public static BigDecimal defaultedPercent(BigDecimal val) {
        return val == null ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP) : val;
    }

    public static BigDecimal scale2(BigDecimal val) {
        return nvl(val).setScale(2, RoundingMode.HALF_UP);
    }

    public static BigDecimal nvl(BigDecimal val) {
        return val == null ? BigDecimal.ZERO : val;
    }
}
