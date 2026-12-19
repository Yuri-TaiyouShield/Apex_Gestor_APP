package Service;

import DTO.DreComparativoFiliaisResponseDTO;
import DTO.DreDrillDownResponseDTO;
import DTO.DreEvolucaoResponseDTO;
import DTO.DreGerencialResponseDTO;
import DTO.DreLancamentoOrigemDTO;
import Model.CentroCusto;
import Model.GrupoDreGerencial;
import Model.PlanoContasGerencial;
import com.apexgestor.financeiro.dre.DreAnaliseDiagnosticoEngine;
import com.apexgestor.financeiro.dre.DreApuracaoCollector;
import com.apexgestor.financeiro.dre.DreEstruturaModelo;
import com.apexgestor.financeiro.dre.DreEstruturaModelo.ApuracaoBruta;
import com.apexgestor.financeiro.dre.DreEstruturaModelo.EscopoFiliais;
import com.apexgestor.financeiro.dre.DreEstruturaModelo.JanelaPeriodo;
import com.apexgestor.financeiro.dre.DreExportacaoService;
import jakarta.servlet.http.HttpServletRequest;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import com.apexgestor.shared.cache.CacheConfig;
import java.util.Objects;
import java.util.Set;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Facade transacional da DRE Gerencial de 17 linhas (CPC 26 / Lei 6.404) com regime de competencia.
 */
@Service
public class DreGerencialService {

    public record DefinicaoLinhaDre(
            int numero,
            String codigo,
            String titulo,
            String tipoLinha,
            String sinal,
            List<GrupoDreGerencial> grupos,
            String explicacao) {
    }

    public record FiltroDreRequest(
            String tipoPeriodo,
            String competencia,
            Integer ano,
            Integer trimestre,
            Integer semestre,
            LocalDate dataInicio,
            LocalDate dataFim,
            Boolean compararPeriodoAnterior,
            String competenciaComparacao,
            LocalDate comparacaoInicio,
            LocalDate comparacaoFim,
            Long centroCustoId,
            Long filialId,
            Boolean consolidarFiliais) {
    }

    private final DreApuracaoCollector collector;
    private final DreAnaliseDiagnosticoEngine analiseDiagnosticoEngine;
    private final DreExportacaoService exportacaoService;

    public DreGerencialService(
            DreApuracaoCollector collector,
            DreAnaliseDiagnosticoEngine analiseDiagnosticoEngine,
            DreExportacaoService exportacaoService) {
        this.collector = collector;
        this.analiseDiagnosticoEngine = analiseDiagnosticoEngine;
        this.exportacaoService = exportacaoService;
    }

    public List<DefinicaoLinhaDre> getEstrutura17Linhas() {
        return DreEstruturaModelo.ESTRUTURA_17_LINHAS;
    }

    @Cacheable(
            cacheNames = CacheConfig.CACHE_DRE_APURACAO,
            key = "T(com.apexgestor.shared.cache.CacheConfig).tenantKey(#empresaId, #currentFilialId, 'dre', #filtro)",
            sync = true)
    @Transactional(readOnly = true)
    public DreGerencialResponseDTO apurarDre(
            FiltroDreRequest filtro,
            Long empresaId,
            Long currentFilialId) {
        collector.requireTenant(empresaId, currentFilialId);
        JanelaPeriodo janela = collector.resolverPeriodo(filtro);
        EscopoFiliais escopo = collector.resolverEscopoFiliais(
                filtro.filialId(), filtro.consolidarFiliais(), empresaId, currentFilialId);
        CentroCusto centroFiltro = collector.validarCentroCustoFiltro(
                filtro.centroCustoId(), empresaId, escopo.filialReferenciaPlano());

        ApuracaoBruta principal = collector.apurarIntervalo(
                empresaId,
                escopo.filiaisIds(),
                escopo.filialReferenciaPlano(),
                centroFiltro == null ? null : centroFiltro.getIdCentroCusto(),
                janela.inicio(),
                janela.fim());

        boolean comparar = filtro.compararPeriodoAnterior() == null || Boolean.TRUE.equals(filtro.compararPeriodoAnterior())
                || filtro.competenciaComparacao() != null
                || (filtro.comparacaoInicio() != null && filtro.comparacaoFim() != null);

        ApuracaoBruta comparacao = comparar
                ? collector.apurarIntervalo(
                        empresaId,
                        escopo.filiaisIds(),
                        escopo.filialReferenciaPlano(),
                        centroFiltro == null ? null : centroFiltro.getIdCentroCusto(),
                        janela.comparacaoInicio(),
                        janela.comparacaoFim())
                : null;

        return analiseDiagnosticoEngine.montarDreResponse(
                janela,
                comparar,
                empresaId,
                escopo,
                centroFiltro,
                principal,
                comparacao);
    }

    @Transactional(readOnly = true)
    public DreDrillDownResponseDTO detalharLancamentos(
            FiltroDreRequest filtro,
            Integer numeroLinha,
            String codigoLinha,
            Long planoContaId,
            GrupoDreGerencial grupoDre,
            Long empresaId,
            Long currentFilialId) {
        collector.requireTenant(empresaId, currentFilialId);
        JanelaPeriodo janela = collector.resolverPeriodo(filtro);
        EscopoFiliais escopo = collector.resolverEscopoFiliais(
                filtro.filialId(), filtro.consolidarFiliais(), empresaId, currentFilialId);
        CentroCusto centroFiltro = collector.validarCentroCustoFiltro(
                filtro.centroCustoId(), empresaId, escopo.filialReferenciaPlano());

        ApuracaoBruta apuracao = collector.apurarIntervalo(
                empresaId,
                escopo.filiaisIds(),
                escopo.filialReferenciaPlano(),
                centroFiltro == null ? null : centroFiltro.getIdCentroCusto(),
                janela.inicio(),
                janela.fim(),
                true);

        DefinicaoLinhaDre defLinha = DreEstruturaModelo.resolverDefinicaoLinha(numeroLinha, codigoLinha);
        Set<Long> contasFiltroIds = collector.resolverContasComDescendentes(planoContaId, apuracao.contasPorId());

        List<DreLancamentoOrigemDTO> filtrados = apuracao.lancamentos().stream()
                .filter(l -> defLinha == null || l.numeroLinhaDre() == defLinha.numero())
                .filter(l -> contasFiltroIds.isEmpty()
                        || (l.planoContaId() != null && contasFiltroIds.contains(l.planoContaId()))
                        || (planoContaId != null && planoContaId == -1L && l.planoContaId() == null))
                .filter(l -> grupoDre == null || l.grupoDre() == grupoDre)
                .sorted(Comparator.comparing(DreLancamentoOrigemDTO::dataCompetencia,
                                Comparator.nullsLast(Comparator.reverseOrder()))
                        .thenComparing(DreLancamentoOrigemDTO::registroId, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();

        BigDecimal soma = filtrados.stream()
                .map(DreLancamentoOrigemDTO::valorCompetencia)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        PlanoContasGerencial contaRef = planoContaId != null && planoContaId > 0
                ? apuracao.contasPorId().get(planoContaId)
                : null;

        return new DreDrillDownResponseDTO(
                janela.rotulo(),
                janela.inicio(),
                janela.fim(),
                defLinha == null ? numeroLinha : Integer.valueOf(defLinha.numero()),
                defLinha == null ? codigoLinha : defLinha.codigo(),
                defLinha == null ? null : defLinha.titulo(),
                planoContaId,
                contaRef == null ? (planoContaId != null && planoContaId == -1L ? "Sem Classificacao" : null) : contaRef.getNome(),
                grupoDre,
                centroFiltro == null ? null : centroFiltro.getIdCentroCusto(),
                escopo.consolidadoEmpresa() ? null : escopo.filialUnicaId(),
                escopo.consolidadoEmpresa(),
                filtrados.size(),
                DreEstruturaModelo.scale2(soma),
                filtrados);
    }

    @Transactional(readOnly = true)
    public DreEvolucaoResponseDTO evoluirDre(
            String competenciaInicio,
            String competenciaFim,
            Integer meses,
            Long centroCustoId,
            Long filialId,
            Boolean consolidarFiliais,
            Long empresaId,
            Long currentFilialId) {
        return analiseDiagnosticoEngine.evoluirDre(
                competenciaInicio, competenciaFim, meses, centroCustoId,
                filialId, consolidarFiliais, empresaId, currentFilialId);
    }

    @Transactional(readOnly = true)
    public DreComparativoFiliaisResponseDTO compararFiliais(
            FiltroDreRequest filtro,
            Long empresaId,
            Long currentFilialId) {
        return analiseDiagnosticoEngine.compararFiliais(filtro, empresaId, currentFilialId);
    }

    @Transactional
    public String exportarCsv(
            FiltroDreRequest filtro,
            Long empresaId,
            Long currentFilialId,
            HttpServletRequest request) {
        DreGerencialResponseDTO dre = apurarDre(filtro, empresaId, currentFilialId);
        return exportacaoService.renderCsvAndAudit(dre, empresaId, currentFilialId, request);
    }

    @Transactional
    public DreGerencialResponseDTO exportarJsonAuditado(
            FiltroDreRequest filtro,
            Long empresaId,
            Long currentFilialId,
            HttpServletRequest request) {
        DreGerencialResponseDTO dre = apurarDre(filtro, empresaId, currentFilialId);
        return exportacaoService.auditJson(dre, empresaId, currentFilialId, request);
    }
}
