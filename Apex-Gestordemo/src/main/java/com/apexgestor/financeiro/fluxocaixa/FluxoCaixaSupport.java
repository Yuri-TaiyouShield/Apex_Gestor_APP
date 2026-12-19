package com.apexgestor.financeiro.fluxocaixa;

import DTO.ConciliacaoItemResponseDTO;
import DTO.ContaFinanceiraResponseDTO;
import DTO.FluxoCaixaPrevistoItemDTO;
import DTO.MovimentacaoFinanceiraResponseDTO;
import Model.CentroCusto;
import Model.Cliente;
import Model.ConciliacaoFinanceiraItem;
import Model.ContaFinanceira;
import Model.ContaPagar;
import Model.ContaReceber;
import Model.Filial;
import Model.FinanceiroStatus;
import Model.Fornecedor;
import Model.ModalidadeRecebivel;
import Model.MovimentacaoFinanceira;
import Model.PlanoContasGerencial;
import Model.TipoMovimentacaoFinanceira;
import Repository.CentroCustoRepository;
import Repository.ClienteRepository;
import Repository.FilialRepository;
import Repository.FornecedorRepository;
import Repository.PlanoContasGerencialRepository;
import Service.AuditTrailService;
import Service.FinancialAuditTrailService;
import Service.PrivacyGuardService;
import jakarta.persistence.EntityNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * Validacoes de tenant, carregamento de escopo de filiais/cadastros, conversao de DTOs
 * e utilitarios monetarios compartilhados pelo modulo de Fluxo de Caixa.
 */
@Component
public class FluxoCaixaSupport {

    public static final BigDecimal CEM = new BigDecimal("100");
    public static final String TAG_TAXA_DEDUZIDA_ORIGEM = "[TAXA-DEDUZIDA-ORIGEM:CR-";

    private final PlanoContasGerencialRepository planoContasRepository;
    private final CentroCustoRepository centroCustoRepository;
    private final ClienteRepository clienteRepository;
    private final FornecedorRepository fornecedorRepository;
    private final FilialRepository filialRepository;
    private final FinancialAuditTrailService financialAuditTrailService;
    private final AuditTrailService auditTrailService;
    private final PrivacyGuardService privacyGuardService;

    public FluxoCaixaSupport(
            PlanoContasGerencialRepository planoContasRepository,
            CentroCustoRepository centroCustoRepository,
            ClienteRepository clienteRepository,
            FornecedorRepository fornecedorRepository,
            FilialRepository filialRepository,
            FinancialAuditTrailService financialAuditTrailService,
            AuditTrailService auditTrailService,
            PrivacyGuardService privacyGuardService) {
        this.planoContasRepository = planoContasRepository;
        this.centroCustoRepository = centroCustoRepository;
        this.clienteRepository = clienteRepository;
        this.fornecedorRepository = fornecedorRepository;
        this.filialRepository = filialRepository;
        this.financialAuditTrailService = financialAuditTrailService;
        this.auditTrailService = auditTrailService;
        this.privacyGuardService = privacyGuardService;
    }

    public BigDecimal calcularSaldoAbertoReceber(ContaReceber cr) {
        if (cr.getSaldo() != null && cr.getSaldo().compareTo(BigDecimal.ZERO) > 0) {
            return cr.getSaldo();
        }
        return nvl(cr.getValorLiquido()).subtract(nvl(cr.getValorPago())).max(BigDecimal.ZERO);
    }

    public BigDecimal calcularSaldoAbertoPagar(ContaPagar cp) {
        if (cp.getSaldo() != null && cp.getSaldo().compareTo(BigDecimal.ZERO) > 0) {
            return cp.getSaldo();
        }
        if (nvl(cp.getValorPago()).compareTo(BigDecimal.ZERO) > 0) {
            return nvl(cp.getValor()).subtract(nvl(cp.getValorPago())).max(BigDecimal.ZERO);
        }
        return cp.getStatus() == FinanceiroStatus.PAGO ? BigDecimal.ZERO : nvl(cp.getValor());
    }

    public BigDecimal geracaoLiquidaSemContaFinanceira(List<MovimentacaoFinanceiraResponseDTO> movs) {
        BigDecimal soma = BigDecimal.ZERO;
        for (MovimentacaoFinanceiraResponseDTO m : movs) {
            if (m.idMovimentacaoFinanceira() != null && m.idMovimentacaoFinanceira() < 0 && m.contaFinanceiraId() == null) {
                if (m.tipoMovimentacao() == TipoMovimentacaoFinanceira.ENTRADA) {
                    soma = soma.add(nvl(m.valorLiquido()));
                } else if (m.tipoMovimentacao() == TipoMovimentacaoFinanceira.SAIDA) {
                    soma = soma.subtract(nvl(m.valorLiquido()));
                }
            }
        }
        return soma;
    }

    public LocalDate avancarPeriodicidade(LocalDate base, String periodicidade) {
        if (base == null) {
            return null;
        }
        String p = periodicidade == null ? "MENSAL" : periodicidade.trim().toUpperCase(Locale.ROOT);
        return switch (p) {
            case "SEMANAL" -> base.plusWeeks(1);
            case "QUINZENAL" -> base.plusDays(15);
            case "BIMESTRAL" -> base.plusMonths(2);
            case "TRIMESTRAL" -> base.plusMonths(3);
            case "SEMESTRAL" -> base.plusMonths(6);
            case "ANUAL" -> base.plusYears(1);
            default -> base.plusMonths(1);
        };
    }

    public FluxoCaixaPrevistoItemDTO toPrevistoReceber(
            ContaReceber cr,
            LocalDate hoje,
            Map<Long, String> clientes,
            Map<Long, PlanoContasGerencial> planos,
            Map<Long, CentroCusto> centros) {
        LocalDate venc = cr.getVencimento() != null ? cr.getVencimento() : hoje;
        LocalDate liqPrev = cr.getDataPrevistaRepasse() != null ? cr.getDataPrevistaRepasse() : venc;
        String sit = liqPrev.isBefore(hoje) ? "VENCIDO" : (liqPrev.isEqual(hoje) ? "VENCE_HOJE" : "A_VENCER");
        long dias = ChronoUnit.DAYS.between(hoje, liqPrev);
        BigDecimal saldo = scale2(calcularSaldoAbertoReceber(cr));
        ModalidadeRecebivel mod = cr.getModalidadeRecebivel() != null ? cr.getModalidadeRecebivel() : ModalidadeRecebivel.DIRETO;

        return new FluxoCaixaPrevistoItemDTO(
                mod == ModalidadeRecebivel.CARTAO_CREDITO || mod == ModalidadeRecebivel.CARTAO_DEBITO
                        ? "REPASSE_CARTAO"
                        : "CONTA_RECEBER",
                cr.getIdContaReceber(),
                "ENTRADA",
                cr.getDescricao() != null ? cr.getDescricao() : "Conta a Receber #" + cr.getIdContaReceber(),
                cr.getClienteId() != null ? clientes.getOrDefault(cr.getClienteId(), "Cliente #" + cr.getClienteId()) : "Cliente / Operadora",
                cr.getDataCompetencia() != null ? cr.getDataCompetencia() : venc,
                venc,
                liqPrev,
                cr.getNumeroParcela() != null ? cr.getNumeroParcela() : 1,
                cr.getTotalParcelas() != null ? cr.getTotalParcelas() : 1,
                mod.name(),
                sit,
                dias,
                scale2(cr.getValorBruto()),
                scale2(cr.getValorPago()),
                scale2(cr.getValorTaxa()),
                saldo,
                false,
                cr.isAntecipado(),
                cr.getPlanoContaId(),
                cr.getPlanoContaId() != null && planos.containsKey(cr.getPlanoContaId())
                        ? planos.get(cr.getPlanoContaId()).getNome()
                        : null,
                cr.getCentroCustoId(),
                cr.getCentroCustoId() != null && centros.containsKey(cr.getCentroCustoId())
                        ? centros.get(cr.getCentroCustoId()).getNome()
                        : null,
                cr.getFilialId());
    }

    public FluxoCaixaPrevistoItemDTO toPrevistoPagar(
            ContaPagar cp,
            LocalDate hoje,
            Map<Long, String> fornecedores,
            Map<Long, PlanoContasGerencial> planos,
            Map<Long, CentroCusto> centros) {
        LocalDate venc = cp.getVencimento() != null ? cp.getVencimento() : hoje;
        String sit = venc.isBefore(hoje) ? "VENCIDO" : (venc.isEqual(hoje) ? "VENCE_HOJE" : "A_VENCER");
        long dias = ChronoUnit.DAYS.between(hoje, venc);
        BigDecimal saldo = scale2(calcularSaldoAbertoPagar(cp));

        return new FluxoCaixaPrevistoItemDTO(
                "CONTA_PAGAR",
                cp.getIdContaPagar(),
                "SAIDA",
                cp.getDescricao(),
                cp.getFornecedorId() != null ? fornecedores.getOrDefault(cp.getFornecedorId(), "Fornecedor #" + cp.getFornecedorId()) : "Obrigacao Operacional",
                cp.getDataCompetencia() != null ? cp.getDataCompetencia() : venc,
                venc,
                venc,
                cp.getNumeroParcela() != null ? cp.getNumeroParcela() : 1,
                cp.getTotalParcelas() != null ? cp.getTotalParcelas() : 1,
                cp.isRecorrente() ? "RECORRENTE" : "TITULO_PAGAR",
                sit,
                dias,
                scale2(cp.getValor()),
                scale2(cp.getValorPago()),
                BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                saldo,
                cp.isRecorrente(),
                false,
                cp.getPlanoContaId(),
                cp.getPlanoContaId() != null && planos.containsKey(cp.getPlanoContaId())
                        ? planos.get(cp.getPlanoContaId()).getNome()
                        : null,
                cp.getCentroCustoId(),
                cp.getCentroCustoId() != null && centros.containsKey(cp.getCentroCustoId())
                        ? centros.get(cp.getCentroCustoId()).getNome()
                        : null,
                cp.getFilialId());
    }

    public ContaFinanceiraResponseDTO toContaResponse(ContaFinanceira c, String filialNome) {
        return new ContaFinanceiraResponseDTO(
                c.getIdContaFinanceira(),
                c.getEmpresaId(),
                c.getFilialId(),
                filialNome,
                c.getCodigo(),
                c.getNome(),
                c.getTipoConta(),
                c.getBancoCodigo(),
                c.getBancoNome(),
                c.getAgencia(),
                c.getNumeroConta(),
                scale2(c.getSaldoInicial()),
                scale2(c.getSaldoAtual()),
                c.getDataSaldoInicial(),
                c.isPadrao(),
                c.isAtivo(),
                c.getCriadoEm(),
                c.getAtualizadoEm());
    }

    public MovimentacaoFinanceiraResponseDTO toMovimentacaoResponse(
            MovimentacaoFinanceira m,
            Map<Long, ContaFinanceira> contas,
            Map<Long, PlanoContasGerencial> planos,
            Map<Long, CentroCusto> centros) {
        ContaFinanceira c = m.getContaFinanceiraId() == null ? null : contas.get(m.getContaFinanceiraId());
        PlanoContasGerencial pc = m.getPlanoContaId() == null ? null : planos.get(m.getPlanoContaId());
        CentroCusto cc = m.getCentroCustoId() == null ? null : centros.get(m.getCentroCustoId());
        return new MovimentacaoFinanceiraResponseDTO(
                m.getIdMovimentacaoFinanceira(),
                m.getEmpresaId(),
                m.getFilialId(),
                m.getContaFinanceiraId(),
                c != null ? c.getNome() : "Conta #" + m.getContaFinanceiraId(),
                m.getTipoMovimentacao(),
                m.getOrigemTipo(),
                m.getOrigemId(),
                m.getDescricao(),
                m.getDocumentoReferencia(),
                m.getDataMovimentacao(),
                m.getDataHoraRegistro(),
                scale2(m.getValorBruto()),
                scale2(m.getValorTaxa()),
                scale2(m.getValorJurosDesconto()),
                scale2(m.getValorLiquido()),
                m.getPlanoContaId(),
                pc != null ? pc.getNome() : null,
                m.getCentroCustoId(),
                cc != null ? cc.getNome() : null,
                m.getTransferenciaParId(),
                m.getMovimentacaoEstornadaId(),
                m.isEstornado(),
                m.isConciliado(),
                m.getConciliacaoItemId(),
                m.getCriadoPor());
    }

    public ConciliacaoItemResponseDTO toConciliacaoItemResponse(
            ConciliacaoFinanceiraItem it,
            Map<Long, ContaFinanceira> contas) {
        ContaFinanceira c = contas.get(it.getContaFinanceiraId());
        return new ConciliacaoItemResponseDTO(
                it.getIdConciliacaoItem(),
                it.getContaFinanceiraId(),
                c != null ? c.getNome() : "Conta #" + it.getContaFinanceiraId(),
                it.getTipoConciliacao(),
                it.getFormatoOrigem(),
                it.getIdentificadorExtrato(),
                it.getDataExtrato(),
                it.getDescricaoExtrato(),
                scale2(it.getValorExtrato()),
                it.getNaturezaExtrato(),
                it.getStatusConciliacao(),
                it.getMovimentacaoVinculadaId(),
                it.getDocumentoOrigemTipo(),
                it.getDocumentoOrigemId(),
                scale2(it.getDiferencaValor()),
                it.getObservacao(),
                it.getConciliadoPor(),
                it.getConciliadoEm());
    }

    public List<Long> resolverFiliaisEscopo(
            Long filialSolicitadaId,
            Boolean consolidarFiliais,
            Long empresaId,
            Long currentFilialId) {
        List<Filial> filiais = filialRepository.findByEmpresaIdEmpresaAndDeletedAtIsNullOrderByIdFilialAsc(empresaId);
        Set<Long> validIds = new LinkedHashSet<>();
        for (Filial f : filiais) {
            if (f.getStatus() != 0) {
                validIds.add(f.getIdFilial());
            }
        }
        validIds.add(currentFilialId);
        if (Boolean.TRUE.equals(consolidarFiliais)) {
            return List.copyOf(validIds);
        }
        Long alvo = filialSolicitadaId != null ? filialSolicitadaId : currentFilialId;
        if (!validIds.contains(alvo)) {
            throw new EntityNotFoundException("Filial nao encontrada no escopo da empresa ativa.");
        }
        return List.of(alvo);
    }

    public Map<Long, String> mapaNomesFiliais(Long empresaId, Long currentFilialId) {
        Map<Long, String> mapa = new LinkedHashMap<>();
        for (Filial f : filialRepository.findByEmpresaIdEmpresaAndDeletedAtIsNullOrderByIdFilialAsc(empresaId)) {
            mapa.put(f.getIdFilial(), f.getNome());
        }
        mapa.putIfAbsent(currentFilialId, "Filial #" + currentFilialId);
        return mapa;
    }

    public Map<Long, PlanoContasGerencial> carregarPlanosPorId(Long empresaId, List<Long> filiaisIds) {
        Map<Long, PlanoContasGerencial> map = new HashMap<>();
        for (Long fId : filiaisIds) {
            for (PlanoContasGerencial p : planoContasRepository.findByEmpresaIdAndFilialIdOrderByOrdemExibicaoAscCodigoAsc(empresaId, fId)) {
                map.put(p.getIdPlanoConta(), p);
            }
        }
        return map;
    }

    public Map<Long, CentroCusto> carregarCentrosPorId(Long empresaId, List<Long> filiaisIds) {
        Map<Long, CentroCusto> map = new HashMap<>();
        for (Long fId : filiaisIds) {
            for (CentroCusto cc : centroCustoRepository.findByEmpresaIdAndFilialIdOrderByNomeAsc(empresaId, fId)) {
                map.put(cc.getIdCentroCusto(), cc);
            }
        }
        return map;
    }

    public Map<Long, String> carregarClientesPorId(Long empresaId, List<Long> filiaisIds) {
        Map<Long, String> map = new HashMap<>();
        for (Long fId : filiaisIds) {
            for (Cliente c : clienteRepository.findByEmpresaIdAndFilialIdOrderByNomeRazaoAsc(empresaId, fId)) {
                map.put(c.getIdCliente(), c.getNomeRazao());
            }
        }
        return map;
    }

    public Map<Long, String> carregarFornecedoresPorId(Long empresaId, List<Long> filiaisIds) {
        Map<Long, String> map = new HashMap<>();
        for (Long fId : filiaisIds) {
            for (Fornecedor f : fornecedorRepository.findByEmpresaIdAndFilialIdOrderByRazaoSocialAsc(empresaId, fId)) {
                map.put(f.getIdFornecedor(), f.getRazaoSocial());
            }
        }
        return map;
    }

    public void registrarAuditoria(
            String acao,
            String entidade,
            Long idEntidade,
            String resumo,
            String justificativa,
            Long empresaId,
            Long filialId,
            HttpServletRequest request) {
        financialAuditTrailService.record(
                acao,
                entidade,
                idEntidade,
                privacyGuardService.currentUserLogin(request),
                null,
                resumo,
                Map.of("resumo", resumo),
                empresaId,
                filialId);
        auditTrailService.registrarPrivacidade(
                acao,
                entidade,
                idEntidade,
                "Financeiro",
                null,
                resumo,
                request,
                justificativa);
    }

    public boolean within(LocalDate date, LocalDate inicio, LocalDate fim) {
        return date != null && !date.isBefore(inicio) && !date.isAfter(fim);
    }

    public String normalizeRequired(String value, String msg) {
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException(msg);
        }
        return value.trim();
    }

    public String trimToNull(String value) {
        if (value == null) return null;
        String t = value.trim();
        return t.isEmpty() ? null : t;
    }

    public BigDecimal positive(BigDecimal val, String msg) {
        if (val == null || val.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException(msg);
        }
        return val;
    }

    public BigDecimal scale2(BigDecimal val) {
        return nvl(val).setScale(2, RoundingMode.HALF_UP);
    }

    public BigDecimal nvl(BigDecimal val) {
        return val == null ? BigDecimal.ZERO : val;
    }

    public void requireTenant(Long empresaId, Long filialId) {
        if (empresaId == null || filialId == null) {
            throw new IllegalArgumentException("Empresa e filial ativas sao obrigatorias.");
        }
    }
}
