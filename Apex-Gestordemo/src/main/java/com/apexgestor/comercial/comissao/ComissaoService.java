package com.apexgestor.comercial.comissao;

import com.apexgestor.comercial.comissao.ComissaoDtos.AprovarComissaoRequest;
import com.apexgestor.comercial.comissao.ComissaoDtos.ApurarComissaoRequest;
import com.apexgestor.comercial.comissao.ComissaoDtos.ComissaoApuracaoResponse;
import com.apexgestor.comercial.comissao.ComissaoDtos.ComissaoAuditoriaRelatorioResponse;
import com.apexgestor.comercial.comissao.ComissaoDtos.ComissaoRegraResponse;
import com.apexgestor.comercial.comissao.ComissaoDtos.CriarComissaoRegraRequest;
import com.apexgestor.comercial.comissao.ComissaoDtos.EstornarComissaoRequest;
import com.apexgestor.comercial.config.ComercialTenantSupport;
import com.apexgestor.shared.pagination.PageResponse;
import jakarta.persistence.EntityNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ComissaoService {

    private static final BigDecimal CEM = new BigDecimal("100");
    private static final DateTimeFormatter COMP_FMT = DateTimeFormatter.ofPattern("yyyy-MM");

    private final ComissaoRegraRepository regraRepository;
    private final ComissaoApuracaoRepository apuracaoRepository;
    private final ComercialTenantSupport tenantSupport;

    public ComissaoService(
            ComissaoRegraRepository regraRepository,
            ComissaoApuracaoRepository apuracaoRepository,
            ComercialTenantSupport tenantSupport) {
        this.regraRepository = regraRepository;
        this.apuracaoRepository = apuracaoRepository;
        this.tenantSupport = tenantSupport;
    }

    @Transactional
    public ComissaoRegraResponse criarRegra(
            CriarComissaoRegraRequest request,
            Long empresaId,
            Long filialId,
            String userLogin,
            HttpServletRequest httpRequest) {
        String codigo = request.codigo().trim();
        regraRepository.findByCodigoAndEmpresaIdAndFilialId(codigo, empresaId, filialId)
                .ifPresent(dup -> {
                    throw new IllegalStateException("Ja existe regra de comissao com codigo " + codigo);
                });

        if (request.vigenciaFim() != null && request.vigenciaFim().isBefore(request.vigenciaInicio())) {
            throw new IllegalArgumentException("Vigencia final nao pode ser anterior a vigencia inicial.");
        }

        ComissaoRegra regra = new ComissaoRegra();
        regra.setEmpresaId(empresaId);
        regra.setFilialId(filialId);
        regra.setCodigo(codigo);
        regra.setNome(request.nome().trim());
        regra.setEscopo(request.escopo());
        regra.setPrioridade(request.prioridade() != null ? request.prioridade() : 100);
        regra.setCampanhaCodigo(trimOrNull(request.campanhaCodigo()));
        regra.setVendedorUsuarioId(request.vendedorUsuarioId());
        regra.setProdutoId(request.produtoId());
        regra.setCategoriaId(request.categoriaId());
        regra.setPercentualComissao(request.percentualComissao().setScale(4, RoundingMode.HALF_UP));
        regra.setValorFixoUnidade(request.valorFixoUnidade() != null
                ? request.valorFixoUnidade().setScale(2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
        regra.setMetaValorMinimo(request.metaValorMinimo() != null
                ? request.metaValorMinimo().setScale(2, RoundingMode.HALF_UP)
                : null);
        regra.setBonusMetaPercentual(request.bonusMetaPercentual() != null
                ? request.bonusMetaPercentual().setScale(4, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP));
        regra.setVigenciaInicio(request.vigenciaInicio());
        regra.setVigenciaFim(request.vigenciaFim());
        regra.setAtivo(request.ativo() == null || request.ativo());
        regra.setCriadoPor(userLogin);

        ComissaoRegra saved = regraRepository.save(regra);
        tenantSupport.audit(
                "COMISSAO_REGRA_CRIADA",
                "ComissaoRegra",
                saved.getIdComissaoRegra(),
                null,
                "codigo=" + saved.getCodigo() + ";escopo=" + saved.getEscopo() + ";pct=" + saved.getPercentualComissao(),
                httpRequest,
                "Cadastro de regra de comissao.");
        return ComissaoRegraResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public PageResponse<ComissaoRegraResponse> listarRegras(Long empresaId, Long filialId, Pageable pageable) {
        Page<ComissaoRegra> page = regraRepository.findByEmpresaIdAndFilialId(empresaId, filialId, pageable);
        return PageResponse.from(page, ComissaoRegraResponse::from);
    }

    /**
     * Apura comissao de venda resolvendo precedencia (CAMPANHA > PRODUTO > CATEGORIA > VENDEDOR)
     * e aplicando bonus de faixa de meta mensal quando atingida.
     */
    @Transactional
    public ComissaoApuracaoResponse apurarVenda(
            ApurarComissaoRequest request,
            Long empresaId,
            Long filialId,
            HttpServletRequest httpRequest) {
        if (request.idempotencyKey() != null && !request.idempotencyKey().isBlank()) {
            Optional<ComissaoApuracao> existing = apuracaoRepository.findByIdempotencyKeyAndEmpresaIdAndFilialId(
                    request.idempotencyKey().trim(), empresaId, filialId);
            if (existing.isPresent()) {
                return ComissaoApuracaoResponse.from(existing.get());
            }
        }

        LocalDate dataVenda = request.dataVenda() != null ? request.dataVenda() : LocalDate.now();
        String competencia = YearMonth.from(dataVenda).format(COMP_FMT);
        BigDecimal baseCalculo = request.baseCalculo().setScale(2, RoundingMode.HALF_UP);
        BigDecimal qtd = request.quantidade() != null ? request.quantidade() : BigDecimal.ONE;

        List<ComissaoRegra> regrasAtivas = regraRepository.findByEmpresaIdAndFilialIdAndAtivoTrue(empresaId, filialId)
                .stream()
                .filter(r -> isVigente(r, dataVenda))
                .toList();

        ComissaoRegra regraEscolhida = resolverRegraPrecedencia(regrasAtivas, request)
                .orElseThrow(() -> new IllegalStateException(
                        "Nenhuma regra de comissao vigente encontrada para a venda informada."));

        BigDecimal valorBase = baseCalculo.multiply(regraEscolhida.getPercentualComissao())
                .divide(CEM, 2, RoundingMode.HALF_UP)
                .add(regraEscolhida.getValorFixoUnidade().multiply(qtd).setScale(2, RoundingMode.HALF_UP))
                .setScale(2, RoundingMode.HALF_UP);

        // Calcula acumulado do vendedor no mes + venda atual para verificar meta
        BigDecimal acumuladoMes = apuracaoRepository
                .findByEmpresaIdAndFilialIdAndVendedorUsuarioIdAndCompetenciaAnoMes(
                        empresaId, filialId, request.vendedorUsuarioId(), competencia)
                .stream()
                .filter(a -> a.getStatus() != ComissaoStatus.REJEITADA && a.getStatus() != ComissaoStatus.ESTORNADA)
                .map(ComissaoApuracao::getBaseCalculo)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .add(baseCalculo);

        BigDecimal bonusMetaPct = regrasAtivas.stream()
                .filter(r -> r.getEscopo() == ComissaoEscopo.META)
                .filter(r -> r.getVendedorUsuarioId() == null || r.getVendedorUsuarioId().equals(request.vendedorUsuarioId()))
                .filter(r -> r.getMetaValorMinimo() != null && acumuladoMes.compareTo(r.getMetaValorMinimo()) >= 0)
                .map(ComissaoRegra::getBonusMetaPercentual)
                .max(BigDecimal::compareTo)
                .orElse(BigDecimal.ZERO)
                .setScale(4, RoundingMode.HALF_UP);

        BigDecimal valorBonusMeta = bonusMetaPct.signum() > 0
                ? baseCalculo.multiply(bonusMetaPct).divide(CEM, 2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

        BigDecimal valorTotal = valorBase.add(valorBonusMeta).setScale(2, RoundingMode.HALF_UP);

        ComissaoApuracao apuracao = new ComissaoApuracao();
        apuracao.setEmpresaId(empresaId);
        apuracao.setFilialId(filialId);
        apuracao.setVendaId(request.vendaId());
        apuracao.setVendaItemId(request.vendaItemId());
        apuracao.setVendedorUsuarioId(request.vendedorUsuarioId());
        apuracao.setRegraId(regraEscolhida.getIdComissaoRegra());
        apuracao.setRegraCodigo(regraEscolhida.getCodigo());
        apuracao.setEscopoAplicado(regraEscolhida.getEscopo());
        apuracao.setProdutoId(request.produtoId());
        apuracao.setCategoriaId(request.categoriaId());
        apuracao.setCampanhaCodigo(trimOrNull(request.campanhaCodigo()));
        apuracao.setCompetenciaAnoMes(competencia);
        apuracao.setBaseCalculo(baseCalculo);
        apuracao.setPercentualAplicado(regraEscolhida.getPercentualComissao());
        apuracao.setValorComissaoBase(valorBase);
        apuracao.setPercentualBonusMeta(bonusMetaPct);
        apuracao.setValorBonusMeta(valorBonusMeta);
        apuracao.setValorTotalComissao(valorTotal);
        apuracao.setValorEstornado(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
        apuracao.setStatus(ComissaoStatus.PENDENTE_APROVACAO);
        apuracao.setIdempotencyKey(trimOrNull(request.idempotencyKey()));

        ComissaoApuracao saved = apuracaoRepository.save(apuracao);
        tenantSupport.audit(
                "COMISSAO_APURADA",
                "ComissaoApuracao",
                saved.getIdComissaoApuracao(),
                null,
                "venda=" + saved.getVendaId() + ";regra=" + saved.getRegraCodigo() + ";escopo=" + saved.getEscopoAplicado()
                        + ";total=" + saved.getValorTotalComissao(),
                httpRequest,
                "Apuracao de comissao de venda.");
        return ComissaoApuracaoResponse.from(saved);
    }

    @Transactional
    public List<ComissaoApuracaoResponse> estornarPorDevolucao(
            EstornarComissaoRequest request,
            Long empresaId,
            Long filialId,
            String userLogin,
            HttpServletRequest httpRequest) {
        List<ComissaoApuracao> apuracoes = apuracaoRepository.findByEmpresaIdAndFilialIdAndVendaId(
                empresaId, filialId, request.vendaId());
        if (apuracoes.isEmpty()) {
            throw new EntityNotFoundException("Nenhuma comissao apurada encontrada para a venda " + request.vendaId());
        }

        if (request.referenciaDevolucaoId() != null) {
            boolean alreadyProcessed = apuracoes.stream()
                    .anyMatch(a -> request.referenciaDevolucaoId().equals(a.getReferenciaDevolucaoId()));
            if (alreadyProcessed) {
                return apuracoes.stream().map(ComissaoApuracaoResponse::from).toList();
            }
        }

        for (ComissaoApuracao a : apuracoes) {
            if (a.getStatus() == ComissaoStatus.REJEITADA || a.getStatus() == ComissaoStatus.ESTORNADA) {
                continue;
            }
            BigDecimal saldoComissao = a.getValorTotalComissao().subtract(a.getValorEstornado());
            if (saldoComissao.signum() <= 0) {
                continue;
            }

            BigDecimal valorEstornar;
            if (request.valorDevolvido() == null || request.valorDevolvido().compareTo(a.getBaseCalculo()) >= 0) {
                valorEstornar = saldoComissao;
            } else {
                BigDecimal proporcao = request.valorDevolvido()
                        .divide(a.getBaseCalculo(), 6, RoundingMode.HALF_UP);
                valorEstornar = a.getValorTotalComissao()
                        .multiply(proporcao)
                        .setScale(2, RoundingMode.HALF_UP)
                        .min(saldoComissao);
            }

            String anterior = a.getStatus().name();
            BigDecimal novoEstornado = a.getValorEstornado().add(valorEstornar).setScale(2, RoundingMode.HALF_UP);
            a.setValorEstornado(novoEstornado);
            a.setStatus(novoEstornado.compareTo(a.getValorTotalComissao()) >= 0
                    ? ComissaoStatus.ESTORNADA
                    : ComissaoStatus.ESTORNADA_PARCIAL);
            a.setReferenciaDevolucaoId(request.referenciaDevolucaoId());
            a.setMotivoEstorno(request.motivo().trim());
            a.setEstornadoPor(userLogin);
            a.setEstornadoEm(LocalDateTime.now());
            apuracaoRepository.save(a);

            tenantSupport.audit(
                    "COMISSAO_ESTORNADA",
                    "ComissaoApuracao",
                    a.getIdComissaoApuracao(),
                    anterior,
                    "status=" + a.getStatus() + ";valorEstornado=" + novoEstornado,
                    httpRequest,
                    request.motivo().trim());
        }

        return apuracoes.stream().map(ComissaoApuracaoResponse::from).toList();
    }

    @Transactional
    public ComissaoApuracaoResponse aprovarOuRejeitar(
            Long apuracaoId,
            AprovarComissaoRequest request,
            Long empresaId,
            Long filialId,
            String userLogin,
            HttpServletRequest httpRequest) {
        ComissaoApuracao apuracao = apuracaoRepository
                .findByIdComissaoApuracaoAndEmpresaIdAndFilialId(apuracaoId, empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Apuracao de comissao nao encontrada."));

        if (apuracao.getStatus() != ComissaoStatus.PENDENTE_APROVACAO) {
            throw new IllegalStateException("Apenas apuracoes PENDENTE_APROVACAO podem ser avaliadas.");
        }
        String anterior = apuracao.getStatus().name();
        boolean aprovado = Boolean.TRUE.equals(request.aprovar());
        apuracao.setStatus(aprovado ? ComissaoStatus.APROVADA : ComissaoStatus.REJEITADA);
        apuracao.setAprovadoPor(userLogin);
        apuracao.setAprovadoEm(LocalDateTime.now());
        ComissaoApuracao saved = apuracaoRepository.save(apuracao);

        tenantSupport.audit(
                aprovado ? "COMISSAO_APROVADA" : "COMISSAO_REJEITADA",
                "ComissaoApuracao",
                saved.getIdComissaoApuracao(),
                anterior,
                saved.getStatus().name(),
                httpRequest,
                trimOrNull(request.observacao()));
        return ComissaoApuracaoResponse.from(saved);
    }

    @Transactional
    public ComissaoApuracaoResponse marcarPaga(
            Long apuracaoId, Long empresaId, Long filialId, HttpServletRequest httpRequest) {
        ComissaoApuracao apuracao = apuracaoRepository
                .findByIdComissaoApuracaoAndEmpresaIdAndFilialId(apuracaoId, empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Apuracao de comissao nao encontrada."));
        if (apuracao.getStatus() != ComissaoStatus.APROVADA
                && apuracao.getStatus() != ComissaoStatus.ESTORNADA_PARCIAL) {
            throw new IllegalStateException("Somente comissoes aprovadas podem ser marcadas como pagas.");
        }
        String anterior = apuracao.getStatus().name();
        apuracao.setStatus(ComissaoStatus.PAGA);
        ComissaoApuracao saved = apuracaoRepository.save(apuracao);
        tenantSupport.audit(
                "COMISSAO_PAGA",
                "ComissaoApuracao",
                saved.getIdComissaoApuracao(),
                anterior,
                ComissaoStatus.PAGA.name(),
                httpRequest,
                "Liquidacao de comissao.");
        return ComissaoApuracaoResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public PageResponse<ComissaoApuracaoResponse> listarApuracoes(
            String competenciaAnoMes, Long empresaId, Long filialId, Pageable pageable) {
        Page<ComissaoApuracao> page = (competenciaAnoMes == null || competenciaAnoMes.isBlank())
                ? apuracaoRepository.findByEmpresaIdAndFilialId(empresaId, filialId, pageable)
                : apuracaoRepository.findByEmpresaIdAndFilialIdAndCompetenciaAnoMes(
                        empresaId, filialId, competenciaAnoMes.trim(), pageable);
        return PageResponse.from(page, ComissaoApuracaoResponse::from);
    }

    @Transactional(readOnly = true)
    public ComissaoAuditoriaRelatorioResponse relatorioAuditoria(
            String competenciaAnoMes, Long vendedorUsuarioId, Long empresaId, Long filialId) {
        String comp = (competenciaAnoMes != null && !competenciaAnoMes.isBlank())
                ? competenciaAnoMes.trim()
                : YearMonth.now().format(COMP_FMT);
        List<ComissaoApuracao> list = vendedorUsuarioId != null
                ? apuracaoRepository.findByEmpresaIdAndFilialIdAndVendedorUsuarioIdAndCompetenciaAnoMes(
                        empresaId, filialId, vendedorUsuarioId, comp)
                : apuracaoRepository.findByEmpresaIdAndFilialIdAndCompetenciaAnoMes(empresaId, filialId, comp);

        BigDecimal totalBase = BigDecimal.ZERO;
        BigDecimal totalBruto = BigDecimal.ZERO;
        BigDecimal totalBonus = BigDecimal.ZERO;
        BigDecimal totalEstornado = BigDecimal.ZERO;
        BigDecimal totalLiquido = BigDecimal.ZERO;

        for (ComissaoApuracao a : list) {
            totalBase = totalBase.add(a.getBaseCalculo());
            totalBruto = totalBruto.add(a.getValorComissaoBase());
            totalBonus = totalBonus.add(a.getValorBonusMeta());
            totalEstornado = totalEstornado.add(a.getValorEstornado());
            if (a.getStatus() != ComissaoStatus.REJEITADA) {
                totalLiquido = totalLiquido.add(a.getValorTotalComissao().subtract(a.getValorEstornado()).max(BigDecimal.ZERO));
            }
        }

        return new ComissaoAuditoriaRelatorioResponse(
                empresaId,
                filialId,
                comp,
                vendedorUsuarioId,
                list.size(),
                totalBase.setScale(2, RoundingMode.HALF_UP),
                totalBruto.setScale(2, RoundingMode.HALF_UP),
                totalBonus.setScale(2, RoundingMode.HALF_UP),
                totalEstornado.setScale(2, RoundingMode.HALF_UP),
                totalLiquido.setScale(2, RoundingMode.HALF_UP),
                list.stream().map(ComissaoApuracaoResponse::from).toList());
    }

    private Optional<ComissaoRegra> resolverRegraPrecedencia(
            List<ComissaoRegra> regras, ApurarComissaoRequest request) {
        Comparator<ComissaoRegra> bySpecificityAndPriority = Comparator
                .comparingInt((ComissaoRegra r) -> escopoPrecedencia(r.getEscopo()))
                .thenComparing(r -> r.getVendedorUsuarioId() == null ? 1 : 0)
                .thenComparingInt(ComissaoRegra::getPrioridade)
                .thenComparing(ComissaoRegra::getIdComissaoRegra);

        return regras.stream()
                .filter(r -> r.getEscopo() != ComissaoEscopo.META)
                .filter(r -> matchesRule(r, request))
                .min(bySpecificityAndPriority);
    }

    private int escopoPrecedencia(ComissaoEscopo escopo) {
        return switch (escopo) {
            case CAMPANHA -> 1;
            case PRODUTO -> 2;
            case CATEGORIA -> 3;
            case VENDEDOR -> 4;
            case META -> 5;
        };
    }

    private boolean matchesRule(ComissaoRegra r, ApurarComissaoRequest req) {
        if (r.getVendedorUsuarioId() != null && !r.getVendedorUsuarioId().equals(req.vendedorUsuarioId())) {
            return false;
        }
        return switch (r.getEscopo()) {
            case CAMPANHA -> req.campanhaCodigo() != null
                    && r.getCampanhaCodigo() != null
                    && req.campanhaCodigo().trim().equalsIgnoreCase(r.getCampanhaCodigo().trim());
            case PRODUTO -> req.produtoId() != null && req.produtoId().equals(r.getProdutoId());
            case CATEGORIA -> req.categoriaId() != null && req.categoriaId().equals(r.getCategoriaId());
            case VENDEDOR -> true;
            case META -> false;
        };
    }

    private boolean isVigente(ComissaoRegra r, LocalDate data) {
        if (r.getVigenciaInicio() != null && data.isBefore(r.getVigenciaInicio())) {
            return false;
        }
        return r.getVigenciaFim() == null || !data.isAfter(r.getVigenciaFim());
    }

    private String trimOrNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
