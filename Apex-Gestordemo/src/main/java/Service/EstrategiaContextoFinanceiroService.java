package Service;

import DTO.BalancoPatrimonialGerencialResponseDTO;
import DTO.CapitalGiroPainelDTO;
import DTO.CentroCustoResponseDTO;
import DTO.DreContaDetalheDTO;
import DTO.DreGerencialResponseDTO;
import DTO.DreIndicadoresResumoDTO;
import DTO.DreLinhaDTO;
import DTO.FluxoCaixaCenarioProjecaoDTO;
import DTO.FluxoCaixaPainelResponseDTO;
import DTO.OrcamentoFilialOpcaoDTO;
import DTO.OrcamentoResumoDTO;
import DTO.PainelInteligenciaAdministrativaResponseDTO;
import DTO.ParametroInteligenciaAdministrativaDTO;
import DTO.PlanoContasResponseDTO;
import DTO.PrazosCiclosPainelDTO;
import Model.BalancoPatrimonialGerencial;
import Model.CentroCusto;
import Model.ContaPagar;
import Model.ContaReceber;
import Model.Despesa;
import Model.Filial;
import Model.FinanceiroStatus;
import Model.GrupoDreGerencial;
import Model.ModalidadeRecebivel;
import Model.OrcamentoEmpresarial;
import Model.OrcamentoItem;
import Model.OrcamentoVersao;
import Model.PlanoContasGerencial;
import Model.StatusVersaoOrcamento;
import Model.Venda;
import Model.VendaStatus;
import Repository.BalancoPatrimonialGerencialRepository;
import Repository.CentroCustoRepository;
import Repository.ContaPagarRepository;
import Repository.ContaReceberRepository;
import Repository.DespesaRepository;
import Repository.FilialRepository;
import Repository.OrcamentoEmpresarialRepository;
import Repository.OrcamentoItemRepository;
import Repository.OrcamentoVersaoRepository;
import Repository.PlanoContasGerencialRepository;
import Repository.VendaRepository;
import Service.DreGerencialService.DefinicaoLinhaDre;
import Service.DreGerencialService.FiltroDreRequest;
import jakarta.persistence.EntityNotFoundException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Facade read-only compartilhada entre os sublotes do Lote 5 e os motores dos Lotes 1 a 4.
 * Centraliza acesso a Plano de Contas, Centros de Custo, DRE, Consolidacao, Fluxo de Caixa,
 * Orçamentos Aprovados e Indicadores de Capital de Giro.
 */
@Service
public class EstrategiaContextoFinanceiroService {

    private final PlanoContasGerencialRepository planoContasRepository;
    private final CentroCustoRepository centroCustoRepository;
    private final FilialRepository filialRepository;
    private final BalancoPatrimonialGerencialRepository balancoRepository;
    private final DreGerencialService dreGerencialService;
    private final ConsolidacaoCompetenciaService consolidacaoService;
    private final FluxoCaixaService fluxoCaixaService;
    private final IndicadoresAdministrativosService indicadoresService;
    private final OrcamentoEmpresarialRepository orcamentoRepository;
    private final OrcamentoVersaoRepository orcamentoVersaoRepository;
    private final OrcamentoItemRepository orcamentoItemRepository;
    private final ContaReceberRepository contaReceberRepository;
    private final ContaPagarRepository contaPagarRepository;
    private final DespesaRepository despesaRepository;
    private final VendaRepository vendaRepository;

    public EstrategiaContextoFinanceiroService(
            PlanoContasGerencialRepository planoContasRepository,
            CentroCustoRepository centroCustoRepository,
            FilialRepository filialRepository,
            BalancoPatrimonialGerencialRepository balancoRepository,
            DreGerencialService dreGerencialService,
            ConsolidacaoCompetenciaService consolidacaoService,
            FluxoCaixaService fluxoCaixaService,
            IndicadoresAdministrativosService indicadoresService,
            OrcamentoEmpresarialRepository orcamentoRepository,
            OrcamentoVersaoRepository orcamentoVersaoRepository,
            OrcamentoItemRepository orcamentoItemRepository,
            ContaReceberRepository contaReceberRepository,
            ContaPagarRepository contaPagarRepository,
            DespesaRepository despesaRepository,
            VendaRepository vendaRepository) {
        this.planoContasRepository = planoContasRepository;
        this.centroCustoRepository = centroCustoRepository;
        this.filialRepository = filialRepository;
        this.balancoRepository = balancoRepository;
        this.dreGerencialService = dreGerencialService;
        this.consolidacaoService = consolidacaoService;
        this.fluxoCaixaService = fluxoCaixaService;
        this.indicadoresService = indicadoresService;
        this.orcamentoRepository = orcamentoRepository;
        this.orcamentoVersaoRepository = orcamentoVersaoRepository;
        this.orcamentoItemRepository = orcamentoItemRepository;
        this.contaReceberRepository = contaReceberRepository;
        this.contaPagarRepository = contaPagarRepository;
        this.despesaRepository = despesaRepository;
        this.vendaRepository = vendaRepository;
    }

    @Transactional(readOnly = true)
    public List<OrcamentoFilialOpcaoDTO> listarFiliaisAtivas(Long empresaId, Long currentFilialId) {
        List<Filial> filiais = filialRepository.findByEmpresaIdEmpresaAndDeletedAtIsNullOrderByIdFilialAsc(empresaId);
        List<OrcamentoFilialOpcaoDTO> result = new ArrayList<>();
        boolean encontrouAtual = false;
        for (Filial filial : filiais) {
            if (filial.getStatus() == 0) {
                continue;
            }
            if (currentFilialId != null && currentFilialId.equals(filial.getIdFilial())) {
                encontrouAtual = true;
            }
            result.add(new OrcamentoFilialOpcaoDTO(
                    filial.getIdFilial(),
                    filial.getCodigo(),
                    filial.getNome()));
        }
        if (!encontrouAtual && currentFilialId != null) {
            result.add(new OrcamentoFilialOpcaoDTO(
                    currentFilialId,
                    "F" + currentFilialId,
                    "Filial #" + currentFilialId));
        }
        return result;
    }

    @Transactional(readOnly = true)
    public Map<Long, String> mapaNomesFiliais(Long empresaId, Long currentFilialId) {
        Map<Long, String> map = new LinkedHashMap<>();
        for (OrcamentoFilialOpcaoDTO f : listarFiliaisAtivas(empresaId, currentFilialId)) {
            map.put(f.idFilial(), f.nome());
        }
        if (currentFilialId != null) {
            map.putIfAbsent(currentFilialId, "Filial #" + currentFilialId);
        }
        return map;
    }

    @Transactional(readOnly = true)
    public Map<Long, PlanoContasGerencial> carregarContasPorId(Long empresaId, Collection<Long> filiaisIds) {
        Map<Long, PlanoContasGerencial> mapa = new LinkedHashMap<>();
        for (Long fId : filiaisIds) {
            if (fId == null) {
                continue;
            }
            for (PlanoContasGerencial conta : planoContasRepository
                    .findByEmpresaIdAndFilialIdOrderByOrdemExibicaoAscCodigoAsc(empresaId, fId)) {
                mapa.put(conta.getIdPlanoConta(), conta);
            }
        }
        return mapa;
    }

    @Transactional(readOnly = true)
    public List<PlanoContasGerencial> listarContasFilial(Long empresaId, Long filialId) {
        return planoContasRepository.findByEmpresaIdAndFilialIdOrderByOrdemExibicaoAscCodigoAsc(empresaId, filialId);
    }

    @Transactional(readOnly = true)
    public List<PlanoContasResponseDTO> listarArvorePlanoContas(Long empresaId, Long filialId) {
        List<PlanoContasGerencial> contas = listarContasFilial(empresaId, filialId);
        Map<Long, List<PlanoContasGerencial>> filhasPorPai = new LinkedHashMap<>();
        List<PlanoContasGerencial> raizes = new ArrayList<>();
        for (PlanoContasGerencial c : contas) {
            if (c.getContaPaiId() == null) {
                raizes.add(c);
            } else {
                filhasPorPai.computeIfAbsent(c.getContaPaiId(), ignored -> new ArrayList<>()).add(c);
            }
        }
        return raizes.stream().map(r -> toPlanoDto(r, filhasPorPai)).toList();
    }

    @Transactional(readOnly = true)
    public Map<Long, CentroCusto> carregarCentrosCustoPorId(Long empresaId, Collection<Long> filiaisIds) {
        Map<Long, CentroCusto> mapa = new LinkedHashMap<>();
        for (Long fId : filiaisIds) {
            if (fId == null) {
                continue;
            }
            for (CentroCusto cc : centroCustoRepository.findByEmpresaIdAndFilialIdOrderByNomeAsc(empresaId, fId)) {
                mapa.put(cc.getIdCentroCusto(), cc);
            }
        }
        return mapa;
    }

    @Transactional(readOnly = true)
    public List<CentroCustoResponseDTO> listarCentrosCustoFilial(Long empresaId, Long filialId) {
        return centroCustoRepository.findByEmpresaIdAndFilialIdOrderByNomeAsc(empresaId, filialId).stream()
                .map(cc -> new CentroCustoResponseDTO(
                        cc.getIdCentroCusto(),
                        cc.getCodigo(),
                        cc.getNome(),
                        cc.getDescricao(),
                        cc.getTipoOperacional(),
                        cc.getResponsavelUsuarioId(),
                        cc.isAtivo(),
                        cc.getCriadoEm(),
                        cc.getAtualizadoEm()))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<CentroCustoResponseDTO> listarCentrosCustoEmpresa(Long empresaId, Long currentFilialId) {
        Map<Long, CentroCustoResponseDTO> ordenados = new LinkedHashMap<>();
        for (OrcamentoFilialOpcaoDTO filial : listarFiliaisAtivas(empresaId, currentFilialId)) {
            for (CentroCustoResponseDTO cc : listarCentrosCustoFilial(empresaId, filial.idFilial())) {
                ordenados.putIfAbsent(cc.idCentroCusto(), cc);
            }
        }
        return new ArrayList<>(ordenados.values());
    }

    @Transactional(readOnly = true)
    public ParametroInteligenciaAdministrativaDTO consultarParametros(Long empresaId, Long filialId) {
        return indicadoresService.consultarParametros(empresaId, filialId);
    }

    @Transactional(readOnly = true)
    public DreGerencialResponseDTO apurarDrePeriodo(
            Long empresaId,
            Long currentFilialId,
            Long filialFiltroId,
            boolean consolidarFiliais,
            Long centroCustoId,
            LocalDate dataInicio,
            LocalDate dataFim) {
        EscopoCentroCustoResolvido escopo = resolverEscopoCentroCusto(
                empresaId, currentFilialId, filialFiltroId, consolidarFiliais, centroCustoId);
        if (escopo.foraDaFilialAlvo()) {
            return dreVazia(dataInicio, dataFim, empresaId, escopo.filialAlvo());
        }
        FiltroDreRequest filtro = new FiltroDreRequest(
                "PERSONALIZADO",
                null,
                null,
                null,
                null,
                dataInicio,
                dataFim,
                false,
                null,
                null,
                null,
                centroCustoId,
                consolidarFiliais ? null : filialFiltroId,
                consolidarFiliais);
        return dreGerencialService.apurarDre(filtro, empresaId, escopo.currentFilialEfetiva());
    }

    public DreGerencialResponseDTO dreVazia(
            LocalDate dataInicio,
            LocalDate dataFim,
            Long empresaId,
            Long filialId) {
        BigDecimal z = BigDecimal.ZERO;
        DreIndicadoresResumoDTO ind = new DreIndicadoresResumoDTO(
                z, z, z, z, z, z, z, z, z, z, z, z, z, z, z, z, z, z, z, z, z, z, z, z);
        return new DreGerencialResponseDTO(
                "PERSONALIZADO",
                dataInicio + " a " + dataFim,
                dataInicio,
                dataFim,
                false,
                null,
                null,
                null,
                empresaId,
                filialId,
                null,
                false,
                null,
                null,
                "RECEITA_LIQUIDA",
                0L,
                z,
                ind,
                null,
                List.of());
    }

    @Transactional(readOnly = true)
    public FluxoCaixaPainelResponseDTO consultarFluxoCaixaPeriodo(
            Long empresaId,
            Long currentFilialId,
            Long filialFiltroId,
            boolean consolidarFiliais,
            Long centroCustoId,
            LocalDate dataInicio,
            LocalDate dataFim) {
        EscopoCentroCustoResolvido escopo = resolverEscopoCentroCusto(
                empresaId, currentFilialId, filialFiltroId, consolidarFiliais, centroCustoId);
        if (escopo.foraDaFilialAlvo()) {
            return fluxoVazio(dataInicio, dataFim, empresaId, escopo.filialAlvo(), centroCustoId);
        }
        return fluxoCaixaService.consultarPainelFluxoCaixa(
                dataInicio,
                dataFim,
                null,
                centroCustoId,
                consolidarFiliais ? null : filialFiltroId,
                consolidarFiliais,
                empresaId,
                escopo.currentFilialEfetiva());
    }

    private EscopoCentroCustoResolvido resolverEscopoCentroCusto(
            Long empresaId,
            Long currentFilialId,
            Long filialFiltroId,
            boolean consolidarFiliais,
            Long centroCustoId) {
        Long filialAlvo = consolidarFiliais ? null : (filialFiltroId != null ? filialFiltroId : currentFilialId);
        if (centroCustoId == null) {
            return new EscopoCentroCustoResolvido(false, filialAlvo, currentFilialId);
        }
        CentroCusto cc = centroCustoRepository.findById(centroCustoId)
                .orElseThrow(() -> new EntityNotFoundException("Centro de custo nao encontrado."));
        if (!Objects.equals(cc.getEmpresaId(), empresaId)) {
            throw new AccessDeniedException("Centro de custo fora da empresa ativa.");
        }
        if (!consolidarFiliais && cc.getFilialId() != null && !Objects.equals(cc.getFilialId(), filialAlvo)) {
            return new EscopoCentroCustoResolvido(true, filialAlvo, currentFilialId);
        }
        Long currentFilialEfetiva = (consolidarFiliais && cc.getFilialId() != null)
                ? cc.getFilialId()
                : currentFilialId;
        return new EscopoCentroCustoResolvido(false, filialAlvo, currentFilialEfetiva);
    }

    private FluxoCaixaPainelResponseDTO fluxoVazio(
            LocalDate dataInicio,
            LocalDate dataFim,
            Long empresaId,
            Long filialId,
            Long centroCustoFiltroId) {
        BigDecimal z = BigDecimal.ZERO.setScale(2);
        return new FluxoCaixaPainelResponseDTO(
                dataInicio,
                dataFim,
                empresaId,
                filialId,
                filialId == null ? null : "Filial #" + filialId,
                false,
                null,
                centroCustoFiltroId,
                z, z, z, z, z, z, z, z,
                z, z, z, z, z,
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                null,
                null);
    }

    private record EscopoCentroCustoResolvido(
            boolean foraDaFilialAlvo,
            Long filialAlvo,
            Long currentFilialEfetiva) {
    }

    @Transactional(readOnly = true)
    public Map<Long, Set<String>> carregarCompetenciasConfirmadasPorFilial(
            Long empresaId,
            Collection<Long> filiaisIds) {
        Map<Long, Set<String>> cache = new LinkedHashMap<>();
        for (Long fId : filiaisIds) {
            if (fId == null || cache.containsKey(fId)) {
                continue;
            }
            Set<String> comps = new LinkedHashSet<>();
            for (BalancoPatrimonialGerencial b : balancoRepository
                    .findByEmpresaIdAndFilialIdOrderByCompetenciaAnoMesDesc(empresaId, fId)) {
                if (b.isConfirmadoGestor() && b.getCompetenciaAnoMes() != null) {
                    comps.add(b.getCompetenciaAnoMes());
                }
            }
            cache.put(fId, comps);
        }
        return cache;
    }

    public boolean isCompetenciaEncerradaComCache(
            Long filialId,
            YearMonth ym,
            Map<Long, Set<String>> confirmadasPorFilial) {
        if (ym == null) {
            return false;
        }
        if (ym.isBefore(YearMonth.now())) {
            return true;
        }
        if (filialId == null || confirmadasPorFilial == null) {
            return false;
        }
        return confirmadasPorFilial.getOrDefault(filialId, Set.of()).contains(ym.toString());
    }

    @Transactional(readOnly = true)
    public boolean isCompetenciaEncerrada(Long empresaId, Long filialId, YearMonth ym) {
        if (ym == null) {
            return false;
        }
        if (ym.isBefore(YearMonth.now())) {
            return true;
        }
        if (filialId != null) {
            Optional<BalancoPatrimonialGerencial> balanco = balancoRepository
                    .findByEmpresaIdAndFilialIdAndCompetenciaAnoMes(empresaId, filialId, ym.toString());
            if (balanco.isPresent() && balanco.get().isConfirmadoGestor()) {
                return true;
            }
        }
        return false;
    }

    @Transactional(readOnly = true)
    public List<String> listarCompetenciasEncerradas(Long empresaId, Long filialId, int ano) {
        Set<String> encerradas = new LinkedHashSet<>();
        YearMonth atual = YearMonth.now();
        for (int mes = 1; mes <= 12; mes++) {
            YearMonth ym = YearMonth.of(ano, mes);
            if (ym.isBefore(atual) || isCompetenciaEncerrada(empresaId, filialId, ym)) {
                encerradas.add(ym.toString());
            }
        }
        if (filialId != null) {
            for (BalancoPatrimonialGerencial b : balancoRepository
                    .findByEmpresaIdAndFilialIdOrderByCompetenciaAnoMesDesc(empresaId, filialId)) {
                if (b.isConfirmadoGestor() && b.getCompetenciaAnoMes() != null
                        && b.getCompetenciaAnoMes().startsWith(ano + "-")) {
                    encerradas.add(b.getCompetenciaAnoMes());
                }
            }
        }
        return List.copyOf(encerradas);
    }

    public YearMonth parseCompetencia(String competencia) {
        return consolidacaoService.parseCompetencia(competencia);
    }

    public List<DefinicaoLinhaDre> getEstruturaDre17Linhas() {
        return dreGerencialService.getEstrutura17Linhas();
    }

    public record ContextoDreMes(
            YearMonth competencia,
            boolean possuiHistoricoOperacional,
            boolean competenciaEncerrada,
            Map<Integer, BigDecimal> valoresPorLinha,
            Map<String, BigDecimal> valoresPorCodigoConta,
            Map<Long, BigDecimal> valoresPorPlanoContaId,
            long lancamentosSemClassificacao,
            List<String> avisos) {
    }

    public record ContextoOrcamentoAprovado(
            Long orcamentoId,
            Long versaoId,
            String codigoOrcamento,
            String nomeOrcamento,
            LocalDate dataInicio,
            LocalDate dataFim,
            Map<YearMonth, Map<Integer, BigDecimal>> porMesLinha,
            Map<YearMonth, Map<String, BigDecimal>> porMesCodigoConta,
            Map<YearMonth, Map<Long, BigDecimal>> porMesPlanoContaId) {
    }

    public record ContextoCapitalGiroECiclos(
            CapitalGiroPainelDTO capitalGiro,
            PrazosCiclosPainelDTO prazosCiclos,
            BalancoPatrimonialGerencialResponseDTO balanco,
            ParametroInteligenciaAdministrativaDTO parametros,
            boolean balancoConfirmado) {
    }

    public record ContextoFluxoCaixaEstendido(
            BigDecimal saldoInicialCaixa,
            List<FluxoCaixaCenarioProjecaoDTO> cenariosCurtoPrazo,
            Map<YearMonth, BigDecimal> recebiveisAbertosDiretosPorMes,
            Map<YearMonth, BigDecimal> recebiveisAbertosCartaoPorMes,
            BigDecimal recebiveisVencidosLiquidos,
            Map<YearMonth, BigDecimal> pagarAbertosPorMes,
            BigDecimal pagarVencidos,
            Map<YearMonth, BigDecimal> despesasAbertasPorMes,
            BigDecimal despesasVencidas,
            Map<YearMonth, BigDecimal> pagamentosRecorrentesPorMes,
            Map<YearMonth, BigDecimal> faturamentoJaEmitidoPorMes,
            Map<YearMonth, BigDecimal> comprasFornecedorJaEmitidasPorMes,
            Map<YearMonth, BigDecimal> despesasJaLancadasPorMes) {
    }

    @Transactional(readOnly = true)
    public Filial validarFilialDoTenant(Long empresaId, Long filialId) {
        if (filialId == null) {
            return null;
        }
        Filial filial = filialRepository.findByIdFilialAndEmpresaIdEmpresa(filialId, empresaId)
                .orElseThrow(() -> new EntityNotFoundException("Filial nao encontrada no tenant ativo."));
        if (filial.getDeletedAt() != null || filial.getStatus() == 0) {
            throw new IllegalArgumentException("Filial selecionada encontra-se inativa ou removida.");
        }
        return filial;
    }

    @Transactional(readOnly = true)
    public CentroCusto validarCentroCustoDoTenant(
            Long empresaId,
            Long currentFilialId,
            Long filialAlvoId,
            boolean escopoMultifilial,
            Long centroCustoId) {
        if (centroCustoId == null) {
            return null;
        }
        CentroCusto cc = centroCustoRepository.findById(centroCustoId)
                .orElseThrow(() -> new EntityNotFoundException("Centro de custo nao encontrado."));
        if (!Objects.equals(cc.getEmpresaId(), empresaId)) {
            throw new AccessDeniedException("Centro de custo fora da empresa ativa.");
        }
        Long filialCheck = escopoMultifilial ? null : (filialAlvoId != null ? filialAlvoId : currentFilialId);
        if (filialCheck != null && cc.getFilialId() != null && !Objects.equals(cc.getFilialId(), filialCheck)) {
            throw new AccessDeniedException("Centro de custo pertence a outra filial fora do escopo.");
        }
        return cc;
    }

    @Transactional(readOnly = true)
    public PlanoContasGerencial validarContaAnaliticaDoTenant(
            Long empresaId,
            Long currentFilialId,
            Long filialAlvoId,
            boolean escopoMultifilial,
            Long planoContaId) {
        if (planoContaId == null) {
            return null;
        }
        PlanoContasGerencial conta = planoContasRepository.findById(planoContaId)
                .orElseThrow(() -> new EntityNotFoundException("Conta gerencial nao encontrada."));
        if (!Objects.equals(conta.getEmpresaId(), empresaId)) {
            throw new AccessDeniedException("Conta gerencial fora da empresa ativa.");
        }
        Long filialCheck = escopoMultifilial ? null : (filialAlvoId != null ? filialAlvoId : currentFilialId);
        if (filialCheck != null && !Objects.equals(conta.getFilialId(), filialCheck)) {
            throw new AccessDeniedException("Conta gerencial pertence a outra filial fora do escopo.");
        }
        if (!conta.isAceitaLancamento()
                || planoContasRepository.existsByContaPaiIdAndEmpresaIdAndFilialId(
                        conta.getIdPlanoConta(), empresaId, conta.getFilialId())) {
            throw new IllegalArgumentException(
                    "Contas sinteticas nao podem receber regras diretas de forecast (prevencao de dupla contagem).");
        }
        return conta;
    }

    @Transactional(readOnly = true)
    public List<ContextoDreMes> apurarSerieHistoricaDreMensal(
            Long empresaId,
            Long currentFilialId,
            Long filialFiltroId,
            boolean consolidarFiliais,
            Long centroCustoId,
            YearMonth inicioYm,
            YearMonth fimYm) {
        if (inicioYm == null || fimYm == null || fimYm.isBefore(inicioYm)) {
            throw new IllegalArgumentException("Janela de competencias da DRE invalida.");
        }
        if (!consolidarFiliais && filialFiltroId != null) {
            validarFilialDoTenant(empresaId, filialFiltroId);
        }
        Long filialEfetiva = consolidarFiliais ? currentFilialId : (filialFiltroId != null ? filialFiltroId : currentFilialId);
        validarCentroCustoDoTenant(empresaId, currentFilialId, filialEfetiva, consolidarFiliais, centroCustoId);

        List<Long> filiaisEscopo = resolverListaFiliaisEscopo(empresaId, currentFilialId, filialFiltroId, consolidarFiliais);
        Map<Long, Set<String>> confirmadasPorFilial = carregarCompetenciasConfirmadasPorFilial(empresaId, filiaisEscopo);

        boolean operacaoPrevia = verificarOperacaoPreviaAntesDe(
                empresaId, currentFilialId, filialFiltroId, consolidarFiliais, centroCustoId,
                filiaisEscopo, confirmadasPorFilial, inicioYm);

        List<ContextoDreMes> serie = new ArrayList<>();
        YearMonth cursor = inicioYm;
        while (!cursor.isAfter(fimYm)) {
            DreGerencialResponseDTO dre = apurarDrePeriodo(
                    empresaId, currentFilialId, filialFiltroId, consolidarFiliais, centroCustoId,
                    cursor.atDay(1), cursor.atEndOfMonth());
            long totalLancamentos = dre.linhas() == null ? 0L : dre.linhas().stream()
                    .mapToLong(DreLinhaDTO::quantidadeLancamentos)
                    .sum();
            boolean temMovimentoMes = totalLancamentos > 0 || dre.lancamentosSemClassificacao() > 0;
            boolean encerrada = isCompetenciaEncerradaEscopo(filiaisEscopo, cursor, confirmadasPorFilial);
            if (temMovimentoMes || encerrada && isBalancoConfirmadoNoMes(filiaisEscopo, cursor, confirmadasPorFilial)) {
                operacaoPrevia = true;
            }
            boolean possuiHistoricoOperacional = operacaoPrevia || temMovimentoMes;

            Map<Integer, BigDecimal> porLinha = null;
            Map<String, BigDecimal> porCodigo = new LinkedHashMap<>();
            Map<Long, BigDecimal> porPlanoId = new LinkedHashMap<>();
            if (possuiHistoricoOperacional && dre.linhas() != null) {
                porLinha = new LinkedHashMap<>();
                for (DreLinhaDTO linha : dre.linhas()) {
                    porLinha.put(linha.numeroLinha(), scale2(linha.valor()));
                    coletarValoresContasAnaliticas(linha.contas(), porCodigo, porPlanoId);
                }
            }
            List<String> avisos = dre.diagnostico() != null && dre.diagnostico().avisosLimitacao() != null
                    ? dre.diagnostico().avisosLimitacao()
                    : List.of();
            serie.add(new ContextoDreMes(
                    cursor,
                    possuiHistoricoOperacional,
                    encerrada,
                    porLinha,
                    porCodigo,
                    porPlanoId,
                    dre.lancamentosSemClassificacao(),
                    avisos));
            cursor = cursor.plusMonths(1);
        }
        return serie;
    }

    @Transactional(readOnly = true)
    public List<OrcamentoResumoDTO> listarOrcamentosAprovados(Long empresaId, Long currentFilialId) {
        return listarOrcamentosAprovados(empresaId, currentFilialId, true);
    }

    @Transactional(readOnly = true)
    public List<OrcamentoResumoDTO> listarOrcamentosAprovados(
            Long empresaId, Long currentFilialId, boolean incluirMultifilial) {
        List<OrcamentoEmpresarial> candidatos = orcamentoRepository
                .findByEmpresaIdOrderByAnoReferenciaDescMesInicioDescIdOrcamentoDesc(empresaId);
        Map<Long, String> nomesFiliais = mapaNomesFiliais(empresaId, currentFilialId);
        List<OrcamentoResumoDTO> aprovados = new ArrayList<>();
        for (OrcamentoEmpresarial o : candidatos) {
            if (!o.isAtivo()) {
                continue;
            }
            if (o.isEscopoMultifilial() && !incluirMultifilial) {
                continue;
            }
            if (!o.isEscopoMultifilial() && !Objects.equals(o.getFilialId(), currentFilialId)) {
                continue;
            }
            Optional<OrcamentoVersao> versaoOpt = orcamentoVersaoRepository
                    .findTopByOrcamentoIdAndEmpresaIdAndStatusOrderByNumeroVersaoDesc(
                            o.getIdOrcamento(), empresaId, StatusVersaoOrcamento.APROVADO);
            if (versaoOpt.isPresent()) {
                OrcamentoVersao v = versaoOpt.get();
                LocalDate ini = LocalDate.of(o.getAnoReferencia(), o.getMesInicio(), 1);
                LocalDate fim = LocalDate.of(o.getAnoReferencia(), o.getMesFim(), 1);
                fim = fim.withDayOfMonth(fim.lengthOfMonth());
                String filialNome = o.isEscopoMultifilial()
                        ? "Consolidado Empresa"
                        : nomesFiliais.getOrDefault(o.getFilialId(), "Filial #" + o.getFilialId());
                aprovados.add(new OrcamentoResumoDTO(
                        o.getIdOrcamento(),
                        o.getEmpresaId(),
                        o.getFilialId(),
                        filialNome,
                        o.getCodigo(),
                        o.getNome(),
                        o.getDescricao(),
                        o.getPeriodicidade(),
                        o.getAnoReferencia(),
                        o.getMesInicio(),
                        o.getMesFim(),
                        ini,
                        fim,
                        o.isEscopoMultifilial(),
                        o.getCentroCustoPadraoId(),
                        null,
                        v.getIdOrcamentoVersao(),
                        v.getNumeroVersao(),
                        StatusVersaoOrcamento.APROVADO,
                        null,
                        v.getTotalReceitasOrcadas(),
                        v.getTotalDespesasOrcadas(),
                        v.getResultadoLiquidoOrcado(),
                        false,
                        o.isAtivo(),
                        o.getCriadoPor(),
                        o.getCriadoEm(),
                        o.getVersion()));
            }
        }
        return aprovados;
    }

    @Transactional(readOnly = true)
    public Optional<ContextoOrcamentoAprovado> buscarOrcamentoAprovadoExercicio(
            Long empresaId,
            Long currentFilialId,
            Long filialFiltroId,
            boolean consolidarFiliais,
            Long centroCustoId,
            Long orcamentoIdPreferencial,
            Long versaoOrcamentoRefId,
            Integer anoReferencia) {
        return buscarOrcamentoAprovadoExercicio(empresaId, currentFilialId, filialFiltroId, consolidarFiliais,
                centroCustoId, orcamentoIdPreferencial, versaoOrcamentoRefId, anoReferencia, consolidarFiliais);
    }

    @Transactional(readOnly = true)
    public Optional<ContextoOrcamentoAprovado> buscarOrcamentoAprovadoExercicio(
            Long empresaId,
            Long currentFilialId,
            Long filialFiltroId,
            boolean consolidarFiliais,
            Long centroCustoId,
            Long orcamentoIdPreferencial,
            Long versaoOrcamentoRefId,
            Integer anoReferencia,
            boolean permitirOrcamentoMultifilial) {
        Long filialAlvo = consolidarFiliais ? currentFilialId : (filialFiltroId != null ? filialFiltroId : currentFilialId);
        OrcamentoEmpresarial orcamento = null;
        OrcamentoVersao versaoAprovada = null;

        if (versaoOrcamentoRefId != null && orcamentoIdPreferencial == null) {
            throw new IllegalArgumentException(
                    "versaoOrcamentoRefId exige orcamentoReferenciaId correspondente.");
        }

        if (orcamentoIdPreferencial != null) {
            orcamento = orcamentoRepository.findByIdOrcamentoAndEmpresaId(orcamentoIdPreferencial, empresaId)
                    .orElseThrow(() -> new EntityNotFoundException("Orcamento de referencia nao encontrado."));
            if (orcamento.isEscopoMultifilial() && !permitirOrcamentoMultifilial) {
                throw new AccessDeniedException(
                        "Orcamento consolidado multi-filial exige perfil proprietario (DONO/SYSADMIN).");
            }
            if (!orcamento.isEscopoMultifilial() && !consolidarFiliais
                    && !Objects.equals(orcamento.getFilialId(), filialAlvo)) {
                throw new AccessDeniedException("Orcamento de referencia pertence a outra filial fora do escopo.");
            }
            if (versaoOrcamentoRefId != null) {
                versaoAprovada = orcamentoVersaoRepository
                        .findByIdOrcamentoVersaoAndOrcamentoIdAndEmpresaId(
                                versaoOrcamentoRefId, orcamento.getIdOrcamento(), empresaId)
                        .orElseThrow(() -> new EntityNotFoundException("Versao de orcamento nao encontrada."));
                if (versaoAprovada.getStatus() != StatusVersaoOrcamento.APROVADO) {
                    throw new IllegalArgumentException(
                            "Somente versoes de orcamento com status APROVADO podem alimentar o forecast.");
                }
            } else {
                versaoAprovada = orcamentoVersaoRepository
                        .findTopByOrcamentoIdAndEmpresaIdAndStatusOrderByNumeroVersaoDesc(
                                orcamento.getIdOrcamento(), empresaId, StatusVersaoOrcamento.APROVADO)
                        .orElse(null);
            }
        } else if (anoReferencia != null) {
            List<OrcamentoEmpresarial> candidatos = orcamentoRepository
                    .findByEmpresaIdOrderByAnoReferenciaDescMesInicioDescIdOrcamentoDesc(empresaId);
            for (OrcamentoEmpresarial o : candidatos) {
                if (!o.isAtivo() || !Objects.equals(o.getAnoReferencia(), anoReferencia)) {
                    continue;
                }
                if (o.isEscopoMultifilial() && !permitirOrcamentoMultifilial) {
                    continue;
                }
                if (!o.isEscopoMultifilial() && !consolidarFiliais && !Objects.equals(o.getFilialId(), filialAlvo)) {
                    continue;
                }
                Optional<OrcamentoVersao> vOpt = orcamentoVersaoRepository
                        .findTopByOrcamentoIdAndEmpresaIdAndStatusOrderByNumeroVersaoDesc(
                                o.getIdOrcamento(), empresaId, StatusVersaoOrcamento.APROVADO);
                if (vOpt.isPresent()) {
                    orcamento = o;
                    versaoAprovada = vOpt.get();
                    break;
                }
            }
        }

        if (orcamento == null || versaoAprovada == null) {
            return Optional.empty();
        }

        List<OrcamentoItem> itens = orcamentoItemRepository
                .findByOrcamentoVersaoIdAndEmpresaIdOrderByCompetenciaAnoMesAscPlanoContaIdAscIdOrcamentoItemAsc(
                        versaoAprovada.getIdOrcamentoVersao(), empresaId);

        List<Long> filiaisEscopo = resolverListaFiliaisEscopo(empresaId, currentFilialId, filialFiltroId, consolidarFiliais);
        Map<Long, PlanoContasGerencial> contasPorId = carregarContasPorId(empresaId, filiaisEscopo);
        Map<YearMonth, Map<Integer, BigDecimal>> porMesLinha = new LinkedHashMap<>();
        Map<YearMonth, Map<String, BigDecimal>> porMesCodigoConta = new LinkedHashMap<>();
        Map<YearMonth, Map<Long, BigDecimal>> porMesPlanoContaId = new LinkedHashMap<>();

        LocalDate inicioOrc = LocalDate.of(orcamento.getAnoReferencia(), orcamento.getMesInicio(), 1);
        LocalDate fimOrc = LocalDate.of(orcamento.getAnoReferencia(), orcamento.getMesFim(), 1);
        YearMonth cursor = YearMonth.from(inicioOrc);
        YearMonth fimYm = YearMonth.from(fimOrc);
        while (!cursor.isAfter(fimYm)) {
            Map<Integer, BigDecimal> mapaZeros = new LinkedHashMap<>();
            for (int l = 1; l <= 17; l++) {
                mapaZeros.put(l, BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
            }
            porMesLinha.put(cursor, mapaZeros);
            porMesCodigoConta.put(cursor, new LinkedHashMap<>());
            porMesPlanoContaId.put(cursor, new LinkedHashMap<>());
            cursor = cursor.plusMonths(1);
        }

        for (OrcamentoItem item : itens) {
            if (!consolidarFiliais) {
                if (item.getFilialAlocacaoId() != null && !Objects.equals(item.getFilialAlocacaoId(), filialAlvo)) {
                    continue;
                }
                if (item.getFilialAlocacaoId() == null && orcamento.isEscopoMultifilial()) {
                    continue;
                }
            }
            if (centroCustoId != null && !Objects.equals(item.getCentroCustoId(), centroCustoId)) {
                continue;
            }
            PlanoContasGerencial conta = contasPorId.get(item.getPlanoContaId());
            if (conta == null || conta.getGrupoDre() == null
                    || conta.getGrupoDre() == GrupoDreGerencial.NAO_APLICAVEL_DRE) {
                continue;
            }
            YearMonth ym = parseCompetencia(item.getCompetenciaAnoMes());
            if (!porMesLinha.containsKey(ym)) {
                continue;
            }
            DefinicaoLinhaDre def = resolverLinhaDrePorGrupo(conta.getGrupoDre());
            if (def == null) {
                continue;
            }
            BigDecimal val = normalizarValorOrcadoNaLinha(def.numero(), conta.getGrupoDre(), scale2(item.getValorOrcado()));
            Map<Integer, BigDecimal> linhasMes = porMesLinha.get(ym);
            linhasMes.put(def.numero(), scale2(linhasMes.get(def.numero()).add(val)));
            porMesCodigoConta.get(ym).merge(conta.getCodigo(), val, BigDecimal::add);
            porMesPlanoContaId.get(ym).merge(conta.getIdPlanoConta(), val, BigDecimal::add);
        }

        for (Map<Integer, BigDecimal> m : porMesLinha.values()) {
            BigDecimal l5 = scale2(m.get(1).subtract(m.get(2)).subtract(m.get(3)).subtract(m.get(4)));
            BigDecimal l7 = scale2(l5.subtract(m.get(6)));
            BigDecimal despOp = m.get(8).add(m.get(9)).add(m.get(10)).add(m.get(11));
            BigDecimal l13 = scale2(l7.subtract(despOp).add(m.get(12)));
            BigDecimal l15 = scale2(l13.add(m.get(14)));
            BigDecimal l17 = scale2(l15.subtract(m.get(16)));
            m.put(5, l5);
            m.put(7, l7);
            m.put(13, l13);
            m.put(15, l15);
            m.put(17, l17);
        }

        return Optional.of(new ContextoOrcamentoAprovado(
                orcamento.getIdOrcamento(),
                versaoAprovada.getIdOrcamentoVersao(),
                orcamento.getCodigo(),
                orcamento.getNome(),
                inicioOrc,
                fimOrc.withDayOfMonth(fimOrc.lengthOfMonth()),
                porMesLinha,
                porMesCodigoConta,
                porMesPlanoContaId));
    }

    @Transactional(readOnly = true)
    public ContextoCapitalGiroECiclos consultarCapitalGiroECiclos(
            Long empresaId,
            Long currentFilialId,
            Long filialFiltroId,
            boolean consolidarFiliais,
            String competencia) {
        if (!consolidarFiliais && filialFiltroId != null) {
            validarFilialDoTenant(empresaId, filialFiltroId);
        }
        PainelInteligenciaAdministrativaResponseDTO painel = indicadoresService.consultarPainelConsolidado(
                competencia,
                null,
                null,
                consolidarFiliais ? null : filialFiltroId,
                consolidarFiliais,
                empresaId,
                currentFilialId);
        boolean confirmado = painel.balancoPatrimonial() != null && painel.balancoPatrimonial().confirmadoGestor();
        return new ContextoCapitalGiroECiclos(
                painel.capitalGiro(),
                painel.prazosCiclos(),
                painel.balancoPatrimonial(),
                painel.parametrosVigentes(),
                confirmado);
    }

    @Transactional(readOnly = true)
    public ContextoFluxoCaixaEstendido consultarFluxoCaixaEstendido(
            Long empresaId,
            Long currentFilialId,
            Long filialFiltroId,
            boolean consolidarFiliais,
            Long centroCustoId,
            LocalDate dataInicio,
            LocalDate dataFimEstendida) {
        FluxoCaixaPainelResponseDTO painelCurto = consultarFluxoCaixaPeriodo(
                empresaId,
                currentFilialId,
                filialFiltroId,
                consolidarFiliais,
                centroCustoId,
                dataInicio,
                dataInicio.plusDays(90));
        BigDecimal saldoInicial = scale2(painelCurto.saldoFinalRealizado());
        List<FluxoCaixaCenarioProjecaoDTO> cenariosCurto = painelCurto.cenariosProjecao() == null
                ? List.of()
                : painelCurto.cenariosProjecao();

        List<Long> filiaisEscopo = resolverListaFiliaisEscopo(empresaId, currentFilialId, filialFiltroId, consolidarFiliais);
        LocalDate hoje = LocalDate.now();
        YearMonth ymIni = YearMonth.from(dataInicio);
        YearMonth ymFim = YearMonth.from(dataFimEstendida);

        Map<YearMonth, BigDecimal> recDiretoPorMes = new LinkedHashMap<>();
        Map<YearMonth, BigDecimal> recCartaoPorMes = new LinkedHashMap<>();
        BigDecimal recVencidos = BigDecimal.ZERO;
        Map<YearMonth, BigDecimal> pagarPorMes = new LinkedHashMap<>();
        BigDecimal pagarVencidos = BigDecimal.ZERO;
        Map<YearMonth, BigDecimal> despPorMes = new LinkedHashMap<>();
        BigDecimal despVencidas = BigDecimal.ZERO;
        Map<YearMonth, BigDecimal> recPagPorMes = new LinkedHashMap<>();
        Map<YearMonth, BigDecimal> fatJaEmitidoPorMes = new LinkedHashMap<>();
        Map<YearMonth, BigDecimal> comprasJaEmitidasPorMes = new LinkedHashMap<>();
        Map<YearMonth, BigDecimal> despesasJaLancadasPorMes = new LinkedHashMap<>();

        List<FinanceiroStatus> abertos = List.of(FinanceiroStatus.ABERTO, FinanceiroStatus.PARCIAL);
        for (Long fId : filiaisEscopo) {
            for (ContaReceber cr : contaReceberRepository.findByEmpresaIdAndFilialIdAndStatusOrderByVencimentoAsc(
                    empresaId, fId, FinanceiroStatus.ABERTO)) {
                acumularRecebivelEstendido(cr, centroCustoId, hoje, ymIni, ymFim,
                        recDiretoPorMes, recCartaoPorMes);
                recVencidos = recVencidos.add(acumularVencidoReceber(cr, centroCustoId, hoje));
                acumularCompetenciaEmitidaReceber(cr, centroCustoId, ymIni, ymFim, fatJaEmitidoPorMes);
            }
            for (ContaReceber cr : contaReceberRepository.findByEmpresaIdAndFilialIdAndStatusOrderByVencimentoAsc(
                    empresaId, fId, FinanceiroStatus.PARCIAL)) {
                acumularRecebivelEstendido(cr, centroCustoId, hoje, ymIni, ymFim,
                        recDiretoPorMes, recCartaoPorMes);
                recVencidos = recVencidos.add(acumularVencidoReceber(cr, centroCustoId, hoje));
                acumularCompetenciaEmitidaReceber(cr, centroCustoId, ymIni, ymFim, fatJaEmitidoPorMes);
            }
            for (ContaPagar cp : contaPagarRepository.findByEmpresaIdAndFilialIdAndVencimentoBetweenAndStatusIn(
                    empresaId, fId, LocalDate.of(2000, 1, 1), dataFimEstendida, abertos)) {
                if (centroCustoId != null && !Objects.equals(cp.getCentroCustoId(), centroCustoId)) {
                    continue;
                }
                BigDecimal saldoCp = scale2(cp.getSaldo());
                if (cp.getVencimento() != null) {
                    if (cp.getVencimento().isBefore(hoje)) {
                        pagarVencidos = pagarVencidos.add(saldoCp);
                    } else {
                        YearMonth ym = YearMonth.from(cp.getVencimento());
                        if (!ym.isBefore(ymIni) && !ym.isAfter(ymFim)) {
                            pagarPorMes.merge(ym, saldoCp, BigDecimal::add);
                        }
                    }
                    if (cp.isRecorrente()) {
                        LocalDate prox = avancarPeriodicidade(cp.getVencimento(), cp.getPeriodicidade());
                        int guard = 0;
                        while (prox != null && !prox.isAfter(dataFimEstendida) && guard++ < 24) {
                            if (!prox.isBefore(hoje)) {
                                YearMonth ymRec = YearMonth.from(prox);
                                if (!ymRec.isBefore(ymIni) && !ymRec.isAfter(ymFim)) {
                                    recPagPorMes.merge(ymRec, scale2(cp.getValor()), BigDecimal::add);
                                }
                            }
                            prox = avancarPeriodicidade(prox, cp.getPeriodicidade());
                        }
                    }
                }
                LocalDate compRef = cp.getDataCompetencia() != null ? cp.getDataCompetencia() : cp.getVencimento();
                if (compRef != null) {
                    YearMonth ymComp = YearMonth.from(compRef);
                    if (!ymComp.isBefore(ymIni) && !ymComp.isAfter(ymFim)) {
                        if (cp.getFornecedorId() != null) {
                            comprasJaEmitidasPorMes.merge(ymComp, scale2(cp.getValor()), BigDecimal::add);
                        } else {
                            despesasJaLancadasPorMes.merge(ymComp, scale2(cp.getValor()), BigDecimal::add);
                        }
                    }
                }
            }
            for (Despesa d : despesaRepository.findByEmpresaIdAndFilialIdOrderByDataVencimentoDesc(empresaId, fId)) {
                if (d.getStatus() == 0) {
                    continue;
                }
                if (centroCustoId != null && !Objects.equals(d.getCentroCustoId(), centroCustoId)) {
                    continue;
                }
                LocalDate compD = d.getDataCompetencia() != null ? d.getDataCompetencia() : d.getDataVencimento();
                if (compD != null) {
                    YearMonth ymCompD = YearMonth.from(compD);
                    if (!ymCompD.isBefore(ymIni) && !ymCompD.isAfter(ymFim)) {
                        despesasJaLancadasPorMes.merge(ymCompD, scale2(d.getValor()), BigDecimal::add);
                    }
                }
                if (d.getDataPagamento() != null) {
                    continue;
                }
                LocalDate vencD = d.getDataVencimento() != null ? d.getDataVencimento() : compD;
                if (vencD == null) {
                    continue;
                }
                if (vencD.isBefore(hoje)) {
                    despVencidas = despVencidas.add(scale2(d.getValor()));
                } else {
                    YearMonth ym = YearMonth.from(vencD);
                    if (!ym.isBefore(ymIni) && !ym.isAfter(ymFim)) {
                        despPorMes.merge(ym, scale2(d.getValor()), BigDecimal::add);
                    }
                }
            }
            for (Venda v : vendaRepository.findByEmpresaIdAndFilialIdAndDataCompetenciaBetweenAndStatus(
                    empresaId, fId, dataInicio, dataFimEstendida, 1)) {
                if (centroCustoId != null && !Objects.equals(v.getCentroCustoId(), centroCustoId)) {
                    continue;
                }
                if (v.getStatusOperacional() == VendaStatus.CANCELADA) {
                    continue;
                }
                LocalDate compV = v.getDataCompetencia() != null
                        ? v.getDataCompetencia()
                        : (v.getDataVenda() != null ? v.getDataVenda().toLocalDate() : null);
                if (compV != null) {
                    fatJaEmitidoPorMes.merge(YearMonth.from(compV), scale2(v.getValorTotal()), BigDecimal::add);
                }
            }
        }

        return new ContextoFluxoCaixaEstendido(
                saldoInicial,
                cenariosCurto,
                recDiretoPorMes,
                recCartaoPorMes,
                scale2(recVencidos),
                pagarPorMes,
                scale2(pagarVencidos),
                despPorMes,
                scale2(despVencidas),
                recPagPorMes,
                fatJaEmitidoPorMes,
                comprasJaEmitidasPorMes,
                despesasJaLancadasPorMes);
    }

    private void acumularRecebivelEstendido(
            ContaReceber cr,
            Long centroCustoId,
            LocalDate hoje,
            YearMonth ymIni,
            YearMonth ymFim,
            Map<YearMonth, BigDecimal> recDiretoPorMes,
            Map<YearMonth, BigDecimal> recCartaoPorMes) {
        if (centroCustoId != null && !Objects.equals(cr.getCentroCustoId(), centroCustoId)) {
            return;
        }
        LocalDate prev = cr.getDataPrevistaRepasse() != null ? cr.getDataPrevistaRepasse() : cr.getVencimento();
        if (prev == null || prev.isBefore(hoje)) {
            return;
        }
        YearMonth ym = YearMonth.from(prev);
        if (ym.isBefore(ymIni) || ym.isAfter(ymFim)) {
            return;
        }
        BigDecimal liq = saldoLiquidoReceber(cr);
        boolean isCartao = cr.getModalidadeRecebivel() == ModalidadeRecebivel.CARTAO_CREDITO
                || cr.getModalidadeRecebivel() == ModalidadeRecebivel.CARTAO_DEBITO;
        if (isCartao) {
            recCartaoPorMes.merge(ym, liq, BigDecimal::add);
        } else {
            recDiretoPorMes.merge(ym, liq, BigDecimal::add);
        }
    }

    private BigDecimal acumularVencidoReceber(ContaReceber cr, Long centroCustoId, LocalDate hoje) {
        if (centroCustoId != null && !Objects.equals(cr.getCentroCustoId(), centroCustoId)) {
            return BigDecimal.ZERO;
        }
        LocalDate prev = cr.getDataPrevistaRepasse() != null ? cr.getDataPrevistaRepasse() : cr.getVencimento();
        if (prev != null && prev.isBefore(hoje)) {
            return saldoLiquidoReceber(cr);
        }
        return BigDecimal.ZERO;
    }

    private void acumularCompetenciaEmitidaReceber(
            ContaReceber cr,
            Long centroCustoId,
            YearMonth ymIni,
            YearMonth ymFim,
            Map<YearMonth, BigDecimal> fatJaEmitidoPorMes) {
        if (centroCustoId != null && !Objects.equals(cr.getCentroCustoId(), centroCustoId)) {
            return;
        }
        if (cr.getVendaId() != null) {
            return;
        }
        LocalDate comp = cr.getDataCompetencia() != null ? cr.getDataCompetencia() : cr.getVencimento();
        if (comp != null) {
            YearMonth ym = YearMonth.from(comp);
            if (!ym.isBefore(ymIni) && !ym.isAfter(ymFim)) {
                fatJaEmitidoPorMes.merge(ym, scale2(cr.getValorLiquido()), BigDecimal::add);
            }
        }
    }

    private BigDecimal saldoLiquidoReceber(ContaReceber cr) {
        BigDecimal saldo = scale2(cr.getSaldo());
        BigDecimal taxa = cr.getValorTaxa() == null ? BigDecimal.ZERO : cr.getValorTaxa();
        return scale2(saldo.subtract(taxa).max(BigDecimal.ZERO));
    }

    private LocalDate avancarPeriodicidade(LocalDate base, String periodicidade) {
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

    private List<Long> resolverListaFiliaisEscopo(
            Long empresaId,
            Long currentFilialId,
            Long filialFiltroId,
            boolean consolidarFiliais) {
        if (consolidarFiliais) {
            return listarFiliaisAtivas(empresaId, currentFilialId).stream()
                    .map(OrcamentoFilialOpcaoDTO::idFilial)
                    .toList();
        }
        Long alvo = filialFiltroId != null ? filialFiltroId : currentFilialId;
        return alvo == null ? List.of() : List.of(alvo);
    }

    private boolean verificarOperacaoPreviaAntesDe(
            Long empresaId,
            Long currentFilialId,
            Long filialFiltroId,
            boolean consolidarFiliais,
            Long centroCustoId,
            List<Long> filiaisEscopo,
            Map<Long, Set<String>> confirmadasPorFilial,
            YearMonth inicioYm) {
        for (Long fId : filiaisEscopo) {
            for (String comp : confirmadasPorFilial.getOrDefault(fId, Set.of())) {
                try {
                    if (YearMonth.parse(comp).isBefore(inicioYm)) {
                        return true;
                    }
                } catch (RuntimeException ignored) {
                }
            }
        }
        LocalDate iniPre = inicioYm.minusMonths(12).atDay(1);
        LocalDate fimPre = inicioYm.minusMonths(1).atEndOfMonth();
        DreGerencialResponseDTO drePrevia = apurarDrePeriodo(
                empresaId, currentFilialId, filialFiltroId, consolidarFiliais, centroCustoId, iniPre, fimPre);
        long lanc = drePrevia.linhas() == null ? 0L : drePrevia.linhas().stream()
                .mapToLong(DreLinhaDTO::quantidadeLancamentos)
                .sum();
        return lanc > 0 || drePrevia.lancamentosSemClassificacao() > 0;
    }

    private boolean isCompetenciaEncerradaEscopo(
            List<Long> filiaisEscopo,
            YearMonth ym,
            Map<Long, Set<String>> confirmadasPorFilial) {
        if (ym.isBefore(YearMonth.now())) {
            return true;
        }
        return isBalancoConfirmadoNoMes(filiaisEscopo, ym, confirmadasPorFilial);
    }

    private boolean isBalancoConfirmadoNoMes(
            List<Long> filiaisEscopo,
            YearMonth ym,
            Map<Long, Set<String>> confirmadasPorFilial) {
        String ymStr = ym.toString();
        for (Long fId : filiaisEscopo) {
            if (confirmadasPorFilial.getOrDefault(fId, Set.of()).contains(ymStr)) {
                return true;
            }
        }
        return false;
    }

    private void coletarValoresContasAnaliticas(
            List<DreContaDetalheDTO> contas,
            Map<String, BigDecimal> porCodigo,
            Map<Long, BigDecimal> porPlanoId) {
        if (contas == null) {
            return;
        }
        for (DreContaDetalheDTO c : contas) {
            if (!c.sintetica() && c.idPlanoConta() != null && c.idPlanoConta() > 0) {
                BigDecimal val = scale2(c.valor());
                if (c.codigo() != null) {
                    porCodigo.merge(c.codigo(), val, BigDecimal::add);
                }
                porPlanoId.merge(c.idPlanoConta(), val, BigDecimal::add);
            }
            if (c.filhas() != null && !c.filhas().isEmpty()) {
                coletarValoresContasAnaliticas(c.filhas(), porCodigo, porPlanoId);
            }
        }
    }

    private DefinicaoLinhaDre resolverLinhaDrePorGrupo(GrupoDreGerencial grupo) {
        for (DefinicaoLinhaDre d : dreGerencialService.getEstrutura17Linhas()) {
            if (d.grupos() != null && d.grupos().contains(grupo)) {
                return d;
            }
        }
        return null;
    }

    private BigDecimal normalizarValorOrcadoNaLinha(int numeroLinha, GrupoDreGerencial grupo, BigDecimal valorPositivo) {
        if ((numeroLinha == 12 && grupo == GrupoDreGerencial.OUTRAS_DESPESAS)
                || (numeroLinha == 14 && grupo == GrupoDreGerencial.DESPESA_FINANCEIRA)) {
            return valorPositivo.negate();
        }
        return valorPositivo;
    }

    private BigDecimal scale2(BigDecimal v) {
        return v == null ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP) : v.setScale(2, RoundingMode.HALF_UP);
    }

    private PlanoContasResponseDTO toPlanoDto(
            PlanoContasGerencial c,
            Map<Long, List<PlanoContasGerencial>> filhasPorPai) {
        List<PlanoContasResponseDTO> filhas = filhasPorPai.getOrDefault(c.getIdPlanoConta(), List.of()).stream()
                .map(f -> toPlanoDto(f, filhasPorPai))
                .toList();
        return new PlanoContasResponseDTO(
                c.getIdPlanoConta(),
                c.getContaPaiId(),
                c.getCodigo(),
                c.getNome(),
                c.getDescricao(),
                c.getTipoConta(),
                c.getNatureza(),
                c.getClassificacaoCusto(),
                c.getGrupoDre(),
                c.getOrdemExibicao(),
                c.isAceitaLancamento(),
                c.isSistemaPadrao(),
                c.isAtivo(),
                c.getCriadoEm(),
                c.getAtualizadoEm(),
                filhas);
    }
}
