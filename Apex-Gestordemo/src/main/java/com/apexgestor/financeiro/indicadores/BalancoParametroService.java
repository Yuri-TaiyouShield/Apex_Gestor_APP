package com.apexgestor.financeiro.indicadores;

import static com.apexgestor.financeiro.indicadores.IndicadoresMathSupport.*;

import DTO.BalancoPatrimonialGerencialRequestDTO;
import DTO.BalancoPatrimonialGerencialResponseDTO;
import DTO.ParametroInteligenciaAdministrativaDTO;
import Model.BalancoPatrimonialGerencial;
import Model.Filial;
import Model.ParametroInteligenciaAdministrativa;
import Repository.BalancoPatrimonialGerencialRepository;
import Repository.FilialRepository;
import Repository.ParametroInteligenciaAdministrativaRepository;
import Service.AuditTrailService;
import Service.ConsolidacaoCompetenciaService;
import Service.FinancialAuditTrailService;
import Service.PrivacyGuardService;
import com.apexgestor.shared.cache.CacheConfig;
import jakarta.persistence.EntityNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/**
 * Gerenciamento de parametros/benchmarks administrativos, Balanco Patrimonial Gerencial,
 * escopo de filiais e trilha de auditoria do dominio de Indicadores Administrativos.
 */
@Component
public class BalancoParametroService {

    private final ConsolidacaoCompetenciaService consolidacaoService;
    private final BalancoPatrimonialGerencialRepository balancoRepository;
    private final ParametroInteligenciaAdministrativaRepository parametroRepository;
    private final FilialRepository filialRepository;
    private final FinancialAuditTrailService financialAuditTrailService;
    private final AuditTrailService auditTrailService;
    private final PrivacyGuardService privacyGuardService;
    private final IndicadoresMathSupport support;

    public BalancoParametroService(
            ConsolidacaoCompetenciaService consolidacaoService,
            BalancoPatrimonialGerencialRepository balancoRepository,
            ParametroInteligenciaAdministrativaRepository parametroRepository,
            FilialRepository filialRepository,
            FinancialAuditTrailService financialAuditTrailService,
            AuditTrailService auditTrailService,
            PrivacyGuardService privacyGuardService,
            IndicadoresMathSupport support) {
        this.consolidacaoService = consolidacaoService;
        this.balancoRepository = balancoRepository;
        this.parametroRepository = parametroRepository;
        this.filialRepository = filialRepository;
        this.financialAuditTrailService = financialAuditTrailService;
        this.auditTrailService = auditTrailService;
        this.privacyGuardService = privacyGuardService;
        this.support = support;
    }

    @Cacheable(
            cacheNames = CacheConfig.CACHE_PARAMETROS_SISTEMA,
            key = "T(com.apexgestor.shared.cache.CacheConfig).tenantKey(#empresaId, #filialId, 'indicadoresParam')",
            condition = "#empresaId != null && #empresaId > 0")
    public ParametroInteligenciaAdministrativaDTO consultarParametros(Long empresaId, Long filialId) {
        requireTenant(empresaId, filialId);
        ParametroInteligenciaAdministrativa param = obterOuCriarParametrosEmMemoria(empresaId, filialId);
        return toParametroDto(param);
    }

    @org.springframework.cache.annotation.Caching(evict = {
            @CacheEvict(
                    cacheNames = CacheConfig.CACHE_PARAMETROS_SISTEMA,
                    key = "T(com.apexgestor.shared.cache.CacheConfig).tenantKey(#empresaId, #filialId, 'indicadoresParam')",
                    condition = "#empresaId != null && #empresaId > 0"),
            @CacheEvict(
                    cacheNames = CacheConfig.CACHE_INDICADORES_PAINEL,
                    allEntries = true)
    })
    public ParametroInteligenciaAdministrativaDTO salvarParametros(
            ParametroInteligenciaAdministrativaDTO body,
            Long empresaId,
            Long filialId,
            HttpServletRequest request) {
        requireTenant(empresaId, filialId);
        if (body == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Payload de parametros nao pode ser nulo.");
        }

        ParametroInteligenciaAdministrativa param = parametroRepository
                .findByEmpresaIdAndFilialId(empresaId, filialId)
                .orElseGet(() -> {
                    ParametroInteligenciaAdministrativa novo = new ParametroInteligenciaAdministrativa();
                    novo.setEmpresaId(empresaId);
                    novo.setFilialId(filialId);
                    return novo;
                });

        if (body.segmentoNegocio() != null && !body.segmentoNegocio().isBlank()) {
            param.setSegmentoNegocio(body.segmentoNegocio().trim().toUpperCase(Locale.ROOT));
        }
        if (body.retornoMinimoMensalPercentual() != null) {
            param.setRetornoMinimoMensalPercentual(scale4(nonNegative(body.retornoMinimoMensalPercentual(), "retornoMinimoMensalPercentual")));
        }
        if (body.capitalInvestidoReferencia() != null) {
            param.setCapitalInvestidoReferencia(scale2(nonNegative(body.capitalInvestidoReferencia(), "capitalInvestidoReferencia")));
        }
        if (body.taxaDescontoAnualPercentual() != null) {
            param.setTaxaDescontoAnualPercentual(scale4(nonNegative(body.taxaDescontoAnualPercentual(), "taxaDescontoAnualPercentual")));
        }
        if (body.margemContribuicaoMinimaPercentual() != null) {
            param.setMargemContribuicaoMinimaPercentual(scale4(nonNegative(body.margemContribuicaoMinimaPercentual(), "margemContribuicaoMinimaPercentual")));
        }
        if (body.margemLiquidaMinimaPercentual() != null) {
            param.setMargemLiquidaMinimaPercentual(scale4(nonNegative(body.margemLiquidaMinimaPercentual(), "margemLiquidaMinimaPercentual")));
        }
        if (body.markupMargemDesejadaPadrao() != null) {
            param.setMarkupMargemDesejadaPadrao(scale4(nonNegative(body.markupMargemDesejadaPadrao(), "markupMargemDesejadaPadrao")));
        }
        if (body.aliquotaTributosVendaPadrao() != null) {
            param.setAliquotaTributosVendaPadrao(scale4(nonNegative(body.aliquotaTributosVendaPadrao(), "aliquotaTributosVendaPadrao")));
        }
        if (body.taxaCartaoMediaPadrao() != null) {
            param.setTaxaCartaoMediaPadrao(scale4(nonNegative(body.taxaCartaoMediaPadrao(), "taxaCartaoMediaPadrao")));
        }
        if (body.comissaoVendaPadrao() != null) {
            param.setComissaoVendaPadrao(scale4(nonNegative(body.comissaoVendaPadrao(), "comissaoVendaPadrao")));
        }
        if (body.freteVariavelVendaPadrao() != null) {
            param.setFreteVariavelVendaPadrao(scale4(nonNegative(body.freteVariavelVendaPadrao(), "freteVariavelVendaPadrao")));
        }
        if (body.cicloFinanceiroMaximoDias() != null) {
            param.setCicloFinanceiroMaximoDias(scale2(nonNegative(body.cicloFinanceiroMaximoDias(), "cicloFinanceiroMaximoDias")));
        }
        if (body.pmeMaximoDias() != null) {
            param.setPmeMaximoDias(scale2(nonNegative(body.pmeMaximoDias(), "pmeMaximoDias")));
        }
        if (body.liquidezCorrenteMinima() != null) {
            param.setLiquidezCorrenteMinima(scale4(nonNegative(body.liquidezCorrenteMinima(), "liquidezCorrenteMinima")));
        }
        if (body.liquidezSecaMinima() != null) {
            param.setLiquidezSecaMinima(scale4(nonNegative(body.liquidezSecaMinima(), "liquidezSecaMinima")));
        }
        if (body.liquidezImediataMinima() != null) {
            param.setLiquidezImediataMinima(scale4(nonNegative(body.liquidezImediataMinima(), "liquidezImediataMinima")));
        }
        if (body.endividamentoGeralMaximoPercentual() != null) {
            param.setEndividamentoGeralMaximoPercentual(scale4(nonNegative(body.endividamentoGeralMaximoPercentual(), "endividamentoGeralMaximoPercentual")));
        }

        param.setAtualizadoPor(privacyGuardService.currentUserLogin(request));
        param.setAtualizadoEm(LocalDateTime.now());
        ParametroInteligenciaAdministrativa salvo = parametroRepository.save(param);

        registrarAuditoria(
                "PARAMETROS_INDICADORES_ATUALIZADOS",
                "ParametroInteligenciaAdministrativa",
                salvo.getIdParametroInteligencia(),
                "segmento=" + salvo.getSegmentoNegocio()
                        + ";retornoMin=" + salvo.getRetornoMinimoMensalPercentual()
                        + ";mcMin=" + salvo.getMargemContribuicaoMinimaPercentual(),
                "Atualizacao de benchmarks e parametros da inteligencia administrativa.",
                empresaId,
                filialId,
                request);

        return toParametroDto(salvo);
    }

    public BalancoPatrimonialGerencialResponseDTO consultarBalancoPatrimonial(
            String competencia,
            Long empresaId,
            Long filialId) {
        requireTenant(empresaId, filialId);
        YearMonth ym = resolverCompetencia(competencia);
        SaldosOperacionaisInstantaneos operacionais = support.apurarSaldosOperacionaisInstantaneosSql(empresaId, List.of(filialId));
        Optional<BalancoPatrimonialGerencial> existente = balancoRepository
                .findByEmpresaIdAndFilialIdAndCompetenciaAnoMes(empresaId, filialId, ym.toString());
        return existente
                .map(b -> toBalancoResponse(b))
                .orElseGet(() -> construirBalancoNaoConfirmadoPadrao(ym, empresaId, filialId, operacionais));
    }

    @CacheEvict(cacheNames = CacheConfig.CACHE_INDICADORES_PAINEL, allEntries = true)
    public BalancoPatrimonialGerencialResponseDTO salvarBalancoPatrimonial(
            BalancoPatrimonialGerencialRequestDTO body,
            Long empresaId,
            Long filialId,
            HttpServletRequest request) {
        requireTenant(empresaId, filialId);
        if (body == null || body.competenciaAnoMes() == null || body.competenciaAnoMes().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A competencia (YYYY-MM) do Balanco Patrimonial Gerencial e obrigatoria.");
        }
        YearMonth ym = consolidacaoService.parseCompetencia(body.competenciaAnoMes());
        SaldosOperacionaisInstantaneos operacionais = support.apurarSaldosOperacionaisInstantaneosSql(empresaId, List.of(filialId));
        boolean usarOperacionais = body.usarSaldosOperacionaisErp() == null || Boolean.TRUE.equals(body.usarSaldosOperacionaisErp());

        BalancoPatrimonialGerencial balanco = balancoRepository
                .findByEmpresaIdAndFilialIdAndCompetenciaAnoMes(empresaId, filialId, ym.toString())
                .orElseGet(() -> {
                    BalancoPatrimonialGerencial novo = new BalancoPatrimonialGerencial();
                    novo.setEmpresaId(empresaId);
                    novo.setFilialId(filialId);
                    novo.setCompetenciaAnoMes(ym.toString());
                    return novo;
                });

        balanco.setDataReferencia(body.dataReferencia() != null ? body.dataReferencia() : ym.atEndOfMonth());
        balanco.setDisponibilidadesCaixaBancos(scale2(usarOperacionais && body.disponibilidadesCaixaBancos() == null
                ? operacionais.disponibilidades()
                : nvl(body.disponibilidadesCaixaBancos())));
        balanco.setContasReceberOperacionais(scale2(usarOperacionais && body.contasReceberOperacionais() == null
                ? operacionais.contasReceberAbertas()
                : nvl(body.contasReceberOperacionais())));
        balanco.setEstoquesOperacionais(scale2(usarOperacionais && body.estoquesOperacionais() == null
                ? operacionais.estoqueAtualCusto()
                : nvl(body.estoquesOperacionais())));
        balanco.setAdiantamentosOperacionais(scale2(nvl(body.adiantamentosOperacionais())));
        balanco.setDespesasAntecipadas(scale2(nvl(body.despesasAntecipadas())));
        balanco.setOutrosAtivosCirculantes(scale2(nvl(body.outrosAtivosCirculantes())));
        balanco.setRealizavelLongoPrazo(scale2(nvl(body.realizavelLongoPrazo())));
        balanco.setInvestimentosLongoPrazo(scale2(nvl(body.investimentosLongoPrazo())));
        balanco.setImobilizadoBruto(scale2(nvl(body.imobilizadoBruto())));
        balanco.setDepreciacaoAcumulada(scale2(nvl(body.depreciacaoAcumulada())));
        if (balanco.getDepreciacaoAcumulada().compareTo(balanco.getImobilizadoBruto()) > 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "A depreciacao acumulada nao pode superar o imobilizado bruto.");
        }
        balanco.setIntangivel(scale2(nvl(body.intangivel())));

        balanco.setFornecedoresOperacionaisCp(scale2(usarOperacionais && body.fornecedoresOperacionaisCp() == null
                ? operacionais.contasPagarAbertas()
                : nvl(body.fornecedoresOperacionaisCp())));
        balanco.setObrigacoesTributariasTrabalhistasCp(scale2(nvl(body.obrigacoesTributariasTrabalhistasCp())));
        balanco.setOutrasObrigacoesOperacionaisCp(scale2(nvl(body.outrasObrigacoesOperacionaisCp())));
        balanco.setEmprestimosFinanciamentosCp(scale2(nvl(body.emprestimosFinanciamentosCp())));
        balanco.setEmprestimosFinanciamentosLp(scale2(nvl(body.emprestimosFinanciamentosLp())));
        balanco.setOutrasObrigacoesLp(scale2(nvl(body.outrasObrigacoesLp())));

        balanco.setCapitalSocial(scale2(nvl(body.capitalSocial())));
        balanco.setReservasCapitalLucros(scale2(nvl(body.reservasCapitalLucros())));
        balanco.setLucrosPrejuizosAcumulados(scale2(nvl(body.lucrosPrejuizosAcumulados())));
        balanco.setDepreciacaoAmortizacaoPeriodo(scale2(nvl(body.depreciacaoAmortizacaoPeriodo())));
        balanco.setAmortizacaoPrincipalDividaPeriodo(scale2(nvl(body.amortizacaoPrincipalDividaPeriodo())));
        balanco.setSincronizadoOperacional(usarOperacionais);
        balanco.setConfirmadoGestor(Boolean.TRUE.equals(body.confirmadoGestor()));
        balanco.setObservacoes(body.observacoes());
        balanco.setAtualizadoPor(privacyGuardService.currentUserLogin(request));
        balanco.setAtualizadoEm(LocalDateTime.now());

        BalancoPatrimonialGerencial salvo = balancoRepository.save(balanco);
        BalancoPatrimonialGerencialResponseDTO response = toBalancoResponse(salvo);

        registrarAuditoria(
                "BALANCO_PATRIMONIAL_GERENCIAL_SALVO",
                "BalancoPatrimonialGerencial",
                salvo.getIdBalancoPatrimonial(),
                "comp=" + ym + ";ativoTotal=" + response.ativoTotal()
                        + ";passivoExigivel=" + response.passivoExigivelTotal()
                        + ";pl=" + response.patrimonioLiquidoTotal()
                        + ";confirmado=" + response.confirmadoGestor(),
                "Registro/atualizacao do Balanco Patrimonial Gerencial para calculo de indicadores patrimoniais.",
                empresaId,
                filialId,
                request);

        return response;
    }

    public BalancoPatrimonialGerencialResponseDTO obterBalancoConsolidadoEscopo(
            YearMonth ym,
            Long empresaId,
            List<Long> filiaisEscopo,
            Long filialPadraoId,
            SaldosOperacionaisInstantaneos saldosOp,
            DadosOperacionaisEscopo dadosEscopo) {
        if (filiaisEscopo.size() == 1) {
            Long fId = filiaisEscopo.get(0);
            return balancoRepository.findByEmpresaIdAndFilialIdAndCompetenciaAnoMes(empresaId, fId, ym.toString())
                    .map(this::toBalancoResponse)
                    .orElseGet(() -> construirBalancoNaoConfirmadoPadrao(ym, empresaId, fId, saldosOp));
        }

        Map<Long, BalancoPatrimonialGerencial> salvosPorFilial = new LinkedHashMap<>();
        for (Long fId : filiaisEscopo) {
            balancoRepository.findByEmpresaIdAndFilialIdAndCompetenciaAnoMes(empresaId, fId, ym.toString())
                    .ifPresent(b -> salvosPorFilial.put(fId, b));
        }
        if (salvosPorFilial.isEmpty()) {
            return construirBalancoNaoConfirmadoPadrao(ym, empresaId, filialPadraoId, saldosOp);
        }

        BalancoPatrimonialGerencial agregado = new BalancoPatrimonialGerencial();
        agregado.setEmpresaId(empresaId);
        agregado.setFilialId(filialPadraoId);
        agregado.setCompetenciaAnoMes(ym.toString());
        agregado.setDataReferencia(ym.atEndOfMonth());
        boolean todosConfirmados = true;
        for (Long fId : filiaisEscopo) {
            BalancoPatrimonialGerencial b = salvosPorFilial.get(fId);
            if (b != null) {
                agregado.setDisponibilidadesCaixaBancos(agregado.getDisponibilidadesCaixaBancos().add(nvl(b.getDisponibilidadesCaixaBancos())));
                agregado.setContasReceberOperacionais(agregado.getContasReceberOperacionais().add(nvl(b.getContasReceberOperacionais())));
                agregado.setEstoquesOperacionais(agregado.getEstoquesOperacionais().add(nvl(b.getEstoquesOperacionais())));
                agregado.setAdiantamentosOperacionais(agregado.getAdiantamentosOperacionais().add(nvl(b.getAdiantamentosOperacionais())));
                agregado.setDespesasAntecipadas(agregado.getDespesasAntecipadas().add(nvl(b.getDespesasAntecipadas())));
                agregado.setOutrosAtivosCirculantes(agregado.getOutrosAtivosCirculantes().add(nvl(b.getOutrosAtivosCirculantes())));
                agregado.setRealizavelLongoPrazo(agregado.getRealizavelLongoPrazo().add(nvl(b.getRealizavelLongoPrazo())));
                agregado.setInvestimentosLongoPrazo(agregado.getInvestimentosLongoPrazo().add(nvl(b.getInvestimentosLongoPrazo())));
                agregado.setImobilizadoBruto(agregado.getImobilizadoBruto().add(nvl(b.getImobilizadoBruto())));
                agregado.setDepreciacaoAcumulada(agregado.getDepreciacaoAcumulada().add(nvl(b.getDepreciacaoAcumulada())));
                agregado.setIntangivel(agregado.getIntangivel().add(nvl(b.getIntangivel())));
                agregado.setFornecedoresOperacionaisCp(agregado.getFornecedoresOperacionaisCp().add(nvl(b.getFornecedoresOperacionaisCp())));
                agregado.setObrigacoesTributariasTrabalhistasCp(agregado.getObrigacoesTributariasTrabalhistasCp().add(nvl(b.getObrigacoesTributariasTrabalhistasCp())));
                agregado.setOutrasObrigacoesOperacionaisCp(agregado.getOutrasObrigacoesOperacionaisCp().add(nvl(b.getOutrasObrigacoesOperacionaisCp())));
                agregado.setEmprestimosFinanciamentosCp(agregado.getEmprestimosFinanciamentosCp().add(nvl(b.getEmprestimosFinanciamentosCp())));
                agregado.setEmprestimosFinanciamentosLp(agregado.getEmprestimosFinanciamentosLp().add(nvl(b.getEmprestimosFinanciamentosLp())));
                agregado.setOutrasObrigacoesLp(agregado.getOutrasObrigacoesLp().add(nvl(b.getOutrasObrigacoesLp())));
                agregado.setCapitalSocial(agregado.getCapitalSocial().add(nvl(b.getCapitalSocial())));
                agregado.setReservasCapitalLucros(agregado.getReservasCapitalLucros().add(nvl(b.getReservasCapitalLucros())));
                agregado.setLucrosPrejuizosAcumulados(agregado.getLucrosPrejuizosAcumulados().add(nvl(b.getLucrosPrejuizosAcumulados())));
                agregado.setDepreciacaoAmortizacaoPeriodo(agregado.getDepreciacaoAmortizacaoPeriodo().add(nvl(b.getDepreciacaoAmortizacaoPeriodo())));
                agregado.setAmortizacaoPrincipalDividaPeriodo(agregado.getAmortizacaoPrincipalDividaPeriodo().add(nvl(b.getAmortizacaoPrincipalDividaPeriodo())));
                todosConfirmados = todosConfirmados && b.isConfirmadoGestor();
            } else {
                SaldosOperacionaisInstantaneos opFilial = support.apurarSaldosOperacionaisFilial(dadosEscopo, fId);
                agregado.setDisponibilidadesCaixaBancos(agregado.getDisponibilidadesCaixaBancos().add(opFilial.disponibilidades()));
                agregado.setContasReceberOperacionais(agregado.getContasReceberOperacionais().add(opFilial.contasReceberAbertas()));
                agregado.setEstoquesOperacionais(agregado.getEstoquesOperacionais().add(opFilial.estoqueAtualCusto()));
                agregado.setFornecedoresOperacionaisCp(agregado.getFornecedoresOperacionaisCp().add(opFilial.contasPagarAbertas()));
                todosConfirmados = false;
            }
        }
        agregado.setConfirmadoGestor(todosConfirmados);
        return toBalancoResponse(agregado);
    }

    private BalancoPatrimonialGerencialResponseDTO construirBalancoNaoConfirmadoPadrao(
            YearMonth ym, Long empresaId, Long filialId, SaldosOperacionaisInstantaneos op) {
        BalancoPatrimonialGerencial b = new BalancoPatrimonialGerencial();
        b.setEmpresaId(empresaId);
        b.setFilialId(filialId);
        b.setCompetenciaAnoMes(ym.toString());
        b.setDataReferencia(ym.atEndOfMonth());
        b.setDisponibilidadesCaixaBancos(op.disponibilidades());
        b.setContasReceberOperacionais(op.contasReceberAbertas());
        b.setEstoquesOperacionais(op.estoqueAtualCusto());
        b.setFornecedoresOperacionaisCp(op.contasPagarAbertas());
        b.setSincronizadoOperacional(true);
        b.setConfirmadoGestor(false);
        return toBalancoResponse(b);
    }

    private BalancoPatrimonialGerencialResponseDTO toBalancoResponse(BalancoPatrimonialGerencial b) {
        BigDecimal disp = scale2(nvl(b.getDisponibilidadesCaixaBancos()));
        BigDecimal cr = scale2(nvl(b.getContasReceberOperacionais()));
        BigDecimal est = scale2(nvl(b.getEstoquesOperacionais()));
        BigDecimal adiant = scale2(nvl(b.getAdiantamentosOperacionais()));
        BigDecimal despAnt = scale2(nvl(b.getDespesasAntecipadas()));
        BigDecimal outrosAc = scale2(nvl(b.getOutrosAtivosCirculantes()));
        BigDecimal acTotal = scale2(disp.add(cr).add(est).add(adiant).add(despAnt).add(outrosAc));

        BigDecimal rlp = scale2(nvl(b.getRealizavelLongoPrazo()));
        BigDecimal invLp = scale2(nvl(b.getInvestimentosLongoPrazo()));
        BigDecimal imobBruto = scale2(nvl(b.getImobilizadoBruto()));
        BigDecimal depAcum = scale2(nvl(b.getDepreciacaoAcumulada()));
        BigDecimal imobLiq = scale2(imobBruto.subtract(depAcum).max(BigDecimal.ZERO));
        BigDecimal intang = scale2(nvl(b.getIntangivel()));
        BigDecimal ancTotal = scale2(rlp.add(invLp).add(imobLiq).add(intang));
        BigDecimal ativoTotal = scale2(acTotal.add(ancTotal));

        BigDecimal fornCp = scale2(nvl(b.getFornecedoresOperacionaisCp()));
        BigDecimal obrigCp = scale2(nvl(b.getObrigacoesTributariasTrabalhistasCp()));
        BigDecimal outrasCp = scale2(nvl(b.getOutrasObrigacoesOperacionaisCp()));
        BigDecimal empCp = scale2(nvl(b.getEmprestimosFinanciamentosCp()));
        BigDecimal pcTotal = scale2(fornCp.add(obrigCp).add(outrasCp).add(empCp));

        BigDecimal empLp = scale2(nvl(b.getEmprestimosFinanciamentosLp()));
        BigDecimal outrasLp = scale2(nvl(b.getOutrasObrigacoesLp()));
        BigDecimal pncTotal = scale2(empLp.add(outrasLp));
        BigDecimal passivoExigivel = scale2(pcTotal.add(pncTotal));

        BigDecimal capSocial = scale2(nvl(b.getCapitalSocial()));
        BigDecimal reservas = scale2(nvl(b.getReservasCapitalLucros()));
        BigDecimal lucrosAcum = scale2(nvl(b.getLucrosPrejuizosAcumulados()));
        BigDecimal plTotal = scale2(capSocial.add(reservas).add(lucrosAcum));

        BigDecimal passivoMaisPl = scale2(passivoExigivel.add(plTotal));
        BigDecimal difEquilibrio = scale2(ativoTotal.subtract(passivoMaisPl));
        boolean consistente = b.isConfirmadoGestor() && difEquilibrio.abs().compareTo(new BigDecimal("0.05")) <= 0;

        return new BalancoPatrimonialGerencialResponseDTO(
                b.getIdBalancoPatrimonial(),
                b.getEmpresaId(),
                b.getFilialId(),
                b.getCompetenciaAnoMes(),
                b.getDataReferencia(),
                disp, cr, est, adiant, despAnt, outrosAc, acTotal,
                rlp, invLp, imobBruto, depAcum, imobLiq, intang, ancTotal, ativoTotal,
                fornCp, obrigCp, outrasCp, empCp, pcTotal,
                empLp, outrasLp, pncTotal, passivoExigivel,
                capSocial, reservas, lucrosAcum, plTotal, passivoMaisPl,
                difEquilibrio,
                scale2(nvl(b.getDepreciacaoAmortizacaoPeriodo())),
                scale2(nvl(b.getAmortizacaoPrincipalDividaPeriodo())),
                b.isSincronizadoOperacional(),
                b.isConfirmadoGestor(),
                consistente,
                b.getObservacoes(),
                b.getAtualizadoPor(),
                b.getAtualizadoEm());
    }

    public ParametroInteligenciaAdministrativa obterOuCriarParametrosEmMemoria(Long empresaId, Long filialId) {
        return parametroRepository.findByEmpresaIdAndFilialId(empresaId, filialId)
                .orElseGet(() -> {
                    ParametroInteligenciaAdministrativa p = new ParametroInteligenciaAdministrativa();
                    p.setEmpresaId(empresaId);
                    p.setFilialId(filialId);
                    return p;
                });
    }

    public ParametroInteligenciaAdministrativaDTO toParametroDto(ParametroInteligenciaAdministrativa p) {
        return new ParametroInteligenciaAdministrativaDTO(
                p.getIdParametroInteligencia(),
                p.getEmpresaId(),
                p.getFilialId(),
                p.getSegmentoNegocio(),
                scale4(p.getRetornoMinimoMensalPercentual()),
                scale2(p.getCapitalInvestidoReferencia()),
                scale4(p.getTaxaDescontoAnualPercentual()),
                scale4(p.getMargemContribuicaoMinimaPercentual()),
                scale4(p.getMargemLiquidaMinimaPercentual()),
                scale4(p.getMarkupMargemDesejadaPadrao()),
                scale4(p.getAliquotaTributosVendaPadrao()),
                scale4(p.getTaxaCartaoMediaPadrao()),
                scale4(p.getComissaoVendaPadrao()),
                scale4(p.getFreteVariavelVendaPadrao()),
                scale2(p.getCicloFinanceiroMaximoDias()),
                scale2(p.getPmeMaximoDias()),
                scale4(p.getLiquidezCorrenteMinima()),
                scale4(p.getLiquidezSecaMinima()),
                scale4(p.getLiquidezImediataMinima()),
                scale4(p.getEndividamentoGeralMaximoPercentual()),
                p.getAtualizadoPor(),
                p.getAtualizadoEm());
    }

    public YearMonth resolverCompetencia(String competencia) {
        if (competencia == null || competencia.isBlank()) {
            return YearMonth.now();
        }
        return consolidacaoService.parseCompetencia(competencia);
    }

    public List<Long> resolverFiliaisEscopo(Long empresaId, Long currentFilialId, Long filialFiltroId, boolean consolidar) {
        if (consolidar) {
            List<Filial> filiais = filialRepository.findByEmpresaIdEmpresaAndDeletedAtIsNullOrderByIdFilialAsc(empresaId)
                    .stream()
                    .filter(f -> f.getStatus() != 0)
                    .toList();
            if (filiais.isEmpty()) {
                return List.of(currentFilialId);
            }
            return filiais.stream().map(Filial::getIdFilial).toList();
        }
        Long alvo = filialFiltroId != null ? filialFiltroId : currentFilialId;
        if (!Objects.equals(alvo, currentFilialId)) {
            filialRepository.findByIdFilialAndEmpresaIdEmpresa(alvo, empresaId)
                    .orElseThrow(() -> new EntityNotFoundException("Filial solicitada nao pertence a empresa autenticada."));
        }
        return List.of(alvo);
    }

    public String obterNomeFilial(Long empresaId, Long filialId) {
        return filialRepository.findByIdFilialAndEmpresaIdEmpresa(filialId, empresaId)
                .map(Filial::getNome)
                .orElse("Filial #" + filialId);
    }

    public void registrarAuditoria(
            String acao,
            String entidade,
            Long idEntidade,
            String resumoNovo,
            String justificativa,
            Long empresaId,
            Long filialId,
            HttpServletRequest request) {
        String login = privacyGuardService.currentUserLogin(request);
        Map<String, Object> meta = new LinkedHashMap<>();
        meta.put("entidade", entidade);
        meta.put("idEntidade", idEntidade);
        meta.put("resumo", resumoNovo);
        financialAuditTrailService.record(
                acao, entidade, idEntidade, login, null, resumoNovo, meta, empresaId, filialId);
        auditTrailService.registrarPrivacidade(
                acao, entidade, idEntidade, "Financeiro-Indicadores", null, resumoNovo, request, justificativa);
    }
}
