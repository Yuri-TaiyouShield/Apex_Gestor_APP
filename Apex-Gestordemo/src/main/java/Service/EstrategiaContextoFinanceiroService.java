package Service;

import DTO.CentroCustoResponseDTO;
import DTO.DreGerencialResponseDTO;
import DTO.DreIndicadoresResumoDTO;
import DTO.FluxoCaixaPainelResponseDTO;
import DTO.OrcamentoFilialOpcaoDTO;
import DTO.ParametroInteligenciaAdministrativaDTO;
import DTO.PlanoContasResponseDTO;
import Model.BalancoPatrimonialGerencial;
import Model.CentroCusto;
import Model.Filial;
import Model.PlanoContasGerencial;
import Repository.BalancoPatrimonialGerencialRepository;
import Repository.CentroCustoRepository;
import Repository.FilialRepository;
import Repository.PlanoContasGerencialRepository;
import Service.DreGerencialService.FiltroDreRequest;
import jakarta.persistence.EntityNotFoundException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Facade read-only compartilhada entre os sublotes do Lote 5 e os motores dos Lotes 1 a 4.
 * Centraliza acesso a Plano de Contas, Centros de Custo, DRE, Consolidacao, Fluxo de Caixa e Parametros.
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

    public EstrategiaContextoFinanceiroService(
            PlanoContasGerencialRepository planoContasRepository,
            CentroCustoRepository centroCustoRepository,
            FilialRepository filialRepository,
            BalancoPatrimonialGerencialRepository balancoRepository,
            DreGerencialService dreGerencialService,
            ConsolidacaoCompetenciaService consolidacaoService,
            FluxoCaixaService fluxoCaixaService,
            IndicadoresAdministrativosService indicadoresService) {
        this.planoContasRepository = planoContasRepository;
        this.centroCustoRepository = centroCustoRepository;
        this.filialRepository = filialRepository;
        this.balancoRepository = balancoRepository;
        this.dreGerencialService = dreGerencialService;
        this.consolidacaoService = consolidacaoService;
        this.fluxoCaixaService = fluxoCaixaService;
        this.indicadoresService = indicadoresService;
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
