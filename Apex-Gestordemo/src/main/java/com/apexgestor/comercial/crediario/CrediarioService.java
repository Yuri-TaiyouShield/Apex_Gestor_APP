package com.apexgestor.comercial.crediario;

import Model.Cliente;
import Repository.ClienteRepository;
import Service.PrivacyGuardService;
import com.apexgestor.comercial.config.ComercialProperties;
import com.apexgestor.comercial.config.ComercialTenantSupport;
import com.apexgestor.comercial.crediario.CrediarioDtos.BaixarParcelaRequest;
import com.apexgestor.comercial.crediario.CrediarioDtos.BloquearCrediarioRequest;
import com.apexgestor.comercial.crediario.CrediarioDtos.ConsultarBureauRequest;
import com.apexgestor.comercial.crediario.CrediarioDtos.CrediarioContratoResponse;
import com.apexgestor.comercial.crediario.CrediarioDtos.CrediarioParcelaResponse;
import com.apexgestor.comercial.crediario.CrediarioDtos.CriarCrediarioContratoRequest;
import com.apexgestor.comercial.crediario.CrediarioDtos.DefinirLimiteRequest;
import com.apexgestor.comercial.crediario.CrediarioDtos.InadimplenciaRelatorioResponse;
import com.apexgestor.comercial.crediario.CrediarioDtos.LimiteClienteResponse;
import com.apexgestor.comercial.crediario.CrediarioDtos.ParcelaInadimplenteItem;
import com.apexgestor.comercial.crediario.CrediarioDtos.RenegociarCrediarioRequest;
import com.apexgestor.shared.pagination.PageResponse;
import jakarta.persistence.EntityNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CrediarioService {

    private static final List<CrediarioParcelaStatus> OPEN_STATUSES = List.of(
            CrediarioParcelaStatus.ABERTA,
            CrediarioParcelaStatus.PARCIAL,
            CrediarioParcelaStatus.ATRASADA);

    private final CrediarioLimiteClienteRepository limiteRepository;
    private final CrediarioBloqueioAuditoriaRepository bloqueioAuditoriaRepository;
    private final CrediarioContratoRepository contratoRepository;
    private final CrediarioParcelaRepository parcelaRepository;
    private final CreditBureauRegistry bureauRegistry;
    private final CrediarioCalculoEngine calculoEngine;
    private final CarnePdfGenerator carnePdfGenerator;
    private final ClienteRepository clienteRepository;
    private final PrivacyGuardService privacyGuardService;
    private final ComercialProperties properties;
    private final ComercialTenantSupport tenantSupport;

    public CrediarioService(
            CrediarioLimiteClienteRepository limiteRepository,
            CrediarioBloqueioAuditoriaRepository bloqueioAuditoriaRepository,
            CrediarioContratoRepository contratoRepository,
            CrediarioParcelaRepository parcelaRepository,
            CreditBureauRegistry bureauRegistry,
            CrediarioCalculoEngine calculoEngine,
            CarnePdfGenerator carnePdfGenerator,
            ClienteRepository clienteRepository,
            PrivacyGuardService privacyGuardService,
            ComercialProperties properties,
            ComercialTenantSupport tenantSupport) {
        this.limiteRepository = limiteRepository;
        this.bloqueioAuditoriaRepository = bloqueioAuditoriaRepository;
        this.contratoRepository = contratoRepository;
        this.parcelaRepository = parcelaRepository;
        this.bureauRegistry = bureauRegistry;
        this.calculoEngine = calculoEngine;
        this.carnePdfGenerator = carnePdfGenerator;
        this.clienteRepository = clienteRepository;
        this.privacyGuardService = privacyGuardService;
        this.properties = properties;
        this.tenantSupport = tenantSupport;
    }

    @Transactional
    public LimiteClienteResponse definirLimite(
            DefinirLimiteRequest request,
            Long empresaId,
            Long filialId,
            String userLogin,
            HttpServletRequest httpRequest) {
        CrediarioLimiteCliente limite = obterOuCriarLimite(request.clienteId(), empresaId, filialId, userLogin);
        BigDecimal anterior = limite.getLimiteCredito();
        limite.setLimiteCredito(request.limiteCredito().setScale(2, RoundingMode.HALF_UP));
        limite.setAtualizadoPor(userLogin);
        CrediarioLimiteCliente saved = limiteRepository.save(limite);

        tenantSupport.audit(
                "CREDIARIO_LIMITE_DEFINIDO",
                "CrediarioLimiteCliente",
                saved.getIdCrediarioLimite(),
                anterior.toPlainString(),
                saved.getLimiteCredito().toPlainString(),
                httpRequest,
                "Definicao de limite de crediario proprio.");
        return LimiteClienteResponse.from(saved);
    }

    @Transactional
    public LimiteClienteResponse consultarBureau(
            ConsultarBureauRequest request,
            Long empresaId,
            Long filialId,
            String userLogin,
            HttpServletRequest httpRequest) {
        CrediarioLimiteCliente limite = obterOuCriarLimite(request.clienteId(), empresaId, filialId, userLogin);
        String doc = resolveDocumentoCliente(request.clienteId(), empresaId, filialId, request.documentoCpfCnpj());
        String baseLegal = resolveBaseLegal(request.baseLegalLgpd());

        CreditBureauPort bureau = bureauRegistry.resolve(request.provedor());
        CreditBureauPort.ConsultaCreditoResult result = bureau.consultar(
                new CreditBureauPort.ConsultaCreditoCommand(
                        empresaId,
                        filialId,
                        request.clienteId(),
                        doc,
                        request.valorPretendido() != null ? request.valorPretendido() : BigDecimal.ZERO,
                        baseLegal));

        limite.setUltimaAnaliseScore(result.score());
        limite.setUltimaAnaliseStatus(result.status().name());
        limite.setUltimaAnaliseProvedor(result.providerCode().toUpperCase(Locale.ROOT));
        limite.setBaseLegalLgpd(result.baseLegalLgpd());
        limite.setUltimaAnaliseEm(LocalDateTime.now());
        limite.setAtualizadoPor(userLogin);
        CrediarioLimiteCliente saved = limiteRepository.save(limite);

        tenantSupport.audit(
                "CREDIARIO_BUREAU_CONSULTADO",
                "CrediarioLimiteCliente",
                saved.getIdCrediarioLimite(),
                null,
                "provedor=" + saved.getUltimaAnaliseProvedor() + ";status=" + saved.getUltimaAnaliseStatus()
                        + ";score=" + saved.getUltimaAnaliseScore() + ";baseLegal=" + saved.getBaseLegalLgpd(),
                httpRequest,
                "Consulta externa de analise de credito conforme LGPD.");
        return LimiteClienteResponse.from(saved);
    }

    @Transactional
    public LimiteClienteResponse bloquearOuDesbloquear(
            Long clienteId,
            BloquearCrediarioRequest request,
            Long empresaId,
            Long filialId,
            String userLogin,
            HttpServletRequest httpRequest) {
        CrediarioLimiteCliente limite = obterOuCriarLimite(clienteId, empresaId, filialId, userLogin);
        boolean anterior = limite.isBloqueado();
        boolean bloquear = Boolean.TRUE.equals(request.bloqueado());
        limite.setBloqueado(bloquear);
        limite.setMotivoBloqueio(request.motivo().trim());
        limite.setBloqueadoPor(userLogin);
        limite.setBloqueadoEm(LocalDateTime.now());
        limite.setAtualizadoPor(userLogin);
        CrediarioLimiteCliente saved = limiteRepository.save(limite);

        CrediarioBloqueioAuditoria auditRow = new CrediarioBloqueioAuditoria();
        auditRow.setEmpresaId(empresaId);
        auditRow.setFilialId(filialId);
        auditRow.setClienteId(clienteId);
        auditRow.setAcao(bloquear ? "BLOQUEIO" : "DESBLOQUEIO");
        auditRow.setMotivo(request.motivo().trim());
        auditRow.setUsuarioLogin(userLogin);
        bloqueioAuditoriaRepository.save(auditRow);

        tenantSupport.audit(
                bloquear ? "CREDIARIO_BLOQUEADO" : "CREDIARIO_DESBLOQUEADO",
                "CrediarioLimiteCliente",
                saved.getIdCrediarioLimite(),
                String.valueOf(anterior),
                String.valueOf(saved.isBloqueado()),
                httpRequest,
                request.motivo().trim());
        return LimiteClienteResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public LimiteClienteResponse consultarLimite(Long clienteId, Long empresaId, Long filialId) {
        CrediarioLimiteCliente limite = limiteRepository
                .findByEmpresaIdAndFilialIdAndClienteId(empresaId, filialId, clienteId)
                .orElseThrow(() -> new EntityNotFoundException("Limite de crediario nao configurado para este cliente."));
        return LimiteClienteResponse.from(limite);
    }

    @Transactional(readOnly = true)
    public List<CrediarioBloqueioAuditoria> listarAuditoriaBloqueios(
            Long clienteId, Long empresaId, Long filialId) {
        return bloqueioAuditoriaRepository.findByEmpresaIdAndFilialIdAndClienteIdOrderByRegistradoEmDesc(
                empresaId, filialId, clienteId);
    }

    @Transactional
    public CrediarioContratoResponse criarContrato(
            CriarCrediarioContratoRequest request,
            Long empresaId,
            Long filialId,
            String userLogin,
            HttpServletRequest httpRequest) {
        if (request.idempotencyKey() != null && !request.idempotencyKey().isBlank()) {
            Optional<CrediarioContrato> existing = contratoRepository.findByIdempotencyKeyAndEmpresaIdAndFilialId(
                    request.idempotencyKey().trim(), empresaId, filialId);
            if (existing.isPresent()) {
                return toResponse(existing.get());
            }
        }

        BigDecimal principal = request.valorPrincipal().setScale(2, RoundingMode.HALF_UP);
        BigDecimal entrada = request.valorEntrada() != null
                ? request.valorEntrada().setScale(2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        if (entrada.compareTo(principal) >= 0) {
            throw new IllegalArgumentException("Valor de entrada deve ser menor que o valor principal.");
        }
        BigDecimal financiado = principal.subtract(entrada).setScale(2, RoundingMode.HALF_UP);

        BigDecimal jurosMora = request.jurosMoraMensalPct() != null
                ? request.jurosMoraMensalPct()
                : new BigDecimal("1.0000");
        BigDecimal multaAtraso = request.multaAtrasoPct() != null
                ? request.multaAtrasoPct()
                : new BigDecimal("2.0000");
        calculoEngine.validarParametrosLegais(jurosMora, multaAtraso);

        CrediarioLimiteCliente limite = limiteRepository
                .findByEmpresaIdAndFilialIdAndClienteId(empresaId, filialId, request.clienteId())
                .orElseThrow(() -> new IllegalStateException(
                        "Cliente nao possui limite de crediario aprovado neste estabelecimento."));

        if (limite.isBloqueado()) {
            throw new IllegalStateException(
                    "Cliente bloqueado para crediario proprio: " + limite.getMotivoBloqueio());
        }

        BigDecimal novoUtilizado = limite.getSaldoDevedorUtilizado().add(financiado).setScale(2, RoundingMode.HALF_UP);
        if (novoUtilizado.compareTo(limite.getLimiteCredito()) > 0) {
            throw new IllegalStateException(
                    "Limite de credito excedido. Disponivel: "
                            + limite.getLimiteCredito().subtract(limite.getSaldoDevedorUtilizado())
                            + ", solicitado: " + financiado);
        }

        AnaliseCreditoStatus analiseStatus = AnaliseCreditoStatus.MANUAL;
        Integer score = limite.getUltimaAnaliseScore();
        String provedorConsulta = limite.getUltimaAnaliseProvedor();
        String baseLegal = resolveBaseLegal(request.baseLegalLgpd());

        if (Boolean.TRUE.equals(request.consultarBureau())) {
            String doc = resolveDocumentoCliente(request.clienteId(), empresaId, filialId, request.documentoCpfCnpj());
            CreditBureauPort bureau = bureauRegistry.resolve(request.provedorBureau());
            CreditBureauPort.ConsultaCreditoResult result = bureau.consultar(
                    new CreditBureauPort.ConsultaCreditoCommand(
                            empresaId, filialId, request.clienteId(), doc, financiado, baseLegal));
            analiseStatus = result.status();
            score = result.score();
            provedorConsulta = result.providerCode().toUpperCase(Locale.ROOT);
            baseLegal = result.baseLegalLgpd();
            limite.setUltimaAnaliseScore(score);
            limite.setUltimaAnaliseStatus(analiseStatus.name());
            limite.setUltimaAnaliseProvedor(provedorConsulta);
            limite.setBaseLegalLgpd(baseLegal);
            limite.setUltimaAnaliseEm(LocalDateTime.now());
            if (analiseStatus == AnaliseCreditoStatus.NEGADA) {
                throw new IllegalStateException("Analise de credito reprovada pelo bureau (" + result.resumoConsulta() + ").");
            }
        }

        BigDecimal taxaMensal = request.taxaJurosMensalPct() != null ? request.taxaJurosMensalPct() : BigDecimal.ZERO;
        LocalDate primeiroVenc = request.primeiroVencimento() != null
                ? request.primeiroVencimento()
                : LocalDate.now().plusMonths(1);

        List<CrediarioCalculoEngine.ParcelaGerada> cronograma = calculoEngine.gerarCronograma(
                financiado, request.quantidadeParcelas(), taxaMensal, primeiroVenc);
        BigDecimal valorTotalContrato = cronograma.stream()
                .map(CrediarioCalculoEngine.ParcelaGerada::valor)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);

        CrediarioContrato contrato = new CrediarioContrato();
        contrato.setEmpresaId(empresaId);
        contrato.setFilialId(filialId);
        contrato.setClienteId(request.clienteId());
        contrato.setVendaId(request.vendaId());
        contrato.setNumeroContrato(gerarNumeroContrato());
        contrato.setLimiteCredito(limite.getLimiteCredito());
        contrato.setAnaliseCredito(analiseStatus);
        contrato.setAnaliseScore(score);
        contrato.setProvedorConsulta(provedorConsulta);
        contrato.setBaseLegalLgpd(baseLegal);
        contrato.setValorPrincipal(principal);
        contrato.setValorEntrada(entrada);
        contrato.setValorFinanciado(financiado);
        contrato.setQuantidadeParcelas(request.quantidadeParcelas());
        contrato.setTaxaJurosMensalPct(taxaMensal.setScale(4, RoundingMode.HALF_UP));
        contrato.setJurosMora(jurosMora.setScale(4, RoundingMode.HALF_UP));
        contrato.setMultaAtraso(multaAtraso.setScale(4, RoundingMode.HALF_UP));
        contrato.setValorTotalContrato(valorTotalContrato);
        contrato.setStatus(CrediarioContratoStatus.ATIVO);
        contrato.setIdempotencyKey(trimOrNull(request.idempotencyKey()));
        contrato.setObservacao(trimOrNull(request.observacao()));
        contrato.setCriadoPor(userLogin);
        CrediarioContrato savedContrato = contratoRepository.save(contrato);

        for (CrediarioCalculoEngine.ParcelaGerada item : cronograma) {
            CrediarioParcela p = new CrediarioParcela();
            p.setContratoId(savedContrato.getIdCrediarioContrato());
            p.setEmpresaId(empresaId);
            p.setFilialId(filialId);
            p.setClienteId(request.clienteId());
            p.setNumeroParcela(item.numero());
            p.setTotalParcelas(request.quantidadeParcelas());
            p.setDataVencimento(item.vencimento());
            p.setValorOriginal(item.valor());
            p.setSaldoDevedor(item.valor());
            p.setStatus(CrediarioParcelaStatus.ABERTA);
            parcelaRepository.save(p);
        }

        limite.setSaldoDevedorUtilizado(novoUtilizado);
        limite.setAtualizadoPor(userLogin);
        limiteRepository.save(limite);

        tenantSupport.audit(
                "CREDIARIO_CONTRATO_CRIADO",
                "CrediarioContrato",
                savedContrato.getIdCrediarioContrato(),
                null,
                "contrato=" + savedContrato.getNumeroContrato() + ";financiado=" + financiado + ";parcelas=" + request.quantidadeParcelas(),
                httpRequest,
                "Emissao de contrato de crediario proprio.");

        return toResponse(savedContrato);
    }

    @Transactional
    public CrediarioParcelaResponse baixarParcela(
            Long parcelaId,
            BaixarParcelaRequest request,
            Long empresaId,
            Long filialId,
            String userLogin,
            HttpServletRequest httpRequest) {
        CrediarioParcela parcela = parcelaRepository
                .findByIdCrediarioParcelaAndEmpresaIdAndFilialId(parcelaId, empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Parcela de crediario nao encontrada."));

        if (!OPEN_STATUSES.contains(parcela.getStatus())) {
            throw new IllegalStateException("Parcela nao esta aberta para baixa. Status: " + parcela.getStatus());
        }

        CrediarioContrato contrato = contratoRepository
                .findByIdCrediarioContratoAndEmpresaIdAndFilialId(parcela.getContratoId(), empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Contrato de crediario nao encontrado."));

        LocalDate dataPgto = request.dataPagamento() != null ? request.dataPagamento() : LocalDate.now();
        CrediarioCalculoEngine.EncargosAtraso encargos = calculoEngine.calcularEncargos(parcela, contrato, dataPgto);

        BigDecimal desconto = request.valorDesconto() != null
                ? request.valorDesconto().setScale(2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        BigDecimal valorPago = request.valorPago().setScale(2, RoundingMode.HALF_UP);

        BigDecimal totalDevido = encargos.valorAtualizado().subtract(desconto).max(BigDecimal.ZERO);
        if (valorPago.compareTo(totalDevido) > 0) {
            throw new IllegalArgumentException(
                    "Valor pago (" + valorPago + ") excede o saldo atualizado com encargos (" + totalDevido + ").");
        }

        BigDecimal encargosTotais = encargos.valorMulta().add(encargos.valorJurosMora());
        BigDecimal abatimentoPrincipal = valorPago.add(desconto).subtract(encargosTotais).max(BigDecimal.ZERO);
        BigDecimal novoSaldo = parcela.getSaldoDevedor().subtract(abatimentoPrincipal).max(BigDecimal.ZERO)
                .setScale(2, RoundingMode.HALF_UP);

        parcela.setValorMultaCobrada(parcela.getValorMultaCobrada().add(encargos.valorMulta()));
        parcela.setValorJurosMoraCobrado(parcela.getValorJurosMoraCobrado().add(encargos.valorJurosMora()));
        parcela.setValorDesconto(parcela.getValorDesconto().add(desconto));
        parcela.setValorPago(parcela.getValorPago().add(valorPago));
        parcela.setSaldoDevedor(novoSaldo);
        parcela.setDataPagamento(dataPgto);
        parcela.setFormaPagamento(trimOrNull(request.formaPagamento()));
        parcela.setStatus(novoSaldo.signum() == 0 ? CrediarioParcelaStatus.PAGA : CrediarioParcelaStatus.PARCIAL);
        CrediarioParcela savedParcela = parcelaRepository.save(parcela);

        // Atualiza limite utilizado do cliente
        limiteRepository.findByEmpresaIdAndFilialIdAndClienteId(empresaId, filialId, contrato.getClienteId())
                .ifPresent(limite -> {
                    BigDecimal restante = limite.getSaldoDevedorUtilizado().subtract(abatimentoPrincipal).max(BigDecimal.ZERO);
                    limite.setSaldoDevedorUtilizado(restante.setScale(2, RoundingMode.HALF_UP));
                    limite.setAtualizadoPor(userLogin);
                    limiteRepository.save(limite);
                });

        // Verifica quitacao total do contrato
        List<CrediarioParcela> todasParcelas = parcelaRepository
                .findByContratoIdAndEmpresaIdAndFilialIdOrderByNumeroParcelaAsc(
                        contrato.getIdCrediarioContrato(), empresaId, filialId);
        boolean todasPagas = todasParcelas.stream().allMatch(p -> p.getStatus() == CrediarioParcelaStatus.PAGA);
        if (todasPagas) {
            contrato.setStatus(CrediarioContratoStatus.QUITADO);
            contratoRepository.save(contrato);
        }

        tenantSupport.audit(
                "CREDIARIO_PARCELA_BAIXADA",
                "CrediarioParcela",
                savedParcela.getIdCrediarioParcela(),
                null,
                "valorPago=" + valorPago + ";novoSaldo=" + novoSaldo + ";status=" + savedParcela.getStatus(),
                httpRequest,
                "Baixa de parcela de crediario proprio.");
        return CrediarioParcelaResponse.from(savedParcela);
    }

    @Transactional
    public CrediarioContratoResponse renegociar(
            Long contratoId,
            RenegociarCrediarioRequest request,
            Long empresaId,
            Long filialId,
            String userLogin,
            HttpServletRequest httpRequest) {
        if (request.idempotencyKey() != null && !request.idempotencyKey().isBlank()) {
            Optional<CrediarioContrato> existing = contratoRepository.findByIdempotencyKeyAndEmpresaIdAndFilialId(
                    request.idempotencyKey().trim(), empresaId, filialId);
            if (existing.isPresent()) {
                return toResponse(existing.get());
            }
        }

        CrediarioContrato antigo = contratoRepository
                .findByIdCrediarioContratoAndEmpresaIdAndFilialId(contratoId, empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Contrato de crediario nao encontrado."));

        if (antigo.getStatus() == CrediarioContratoStatus.QUITADO
                || antigo.getStatus() == CrediarioContratoStatus.RENEGOCIADO
                || antigo.getStatus() == CrediarioContratoStatus.CANCELADO) {
            throw new IllegalStateException("Contrato com status " + antigo.getStatus() + " nao pode ser renegociado.");
        }

        BigDecimal jurosMora = request.jurosMoraMensalPct() != null ? request.jurosMoraMensalPct() : antigo.getJurosMora();
        BigDecimal multaAtraso = request.multaAtrasoPct() != null ? request.multaAtrasoPct() : antigo.getMultaAtraso();
        calculoEngine.validarParametrosLegais(jurosMora, multaAtraso);

        List<CrediarioParcela> parcelasAntigas = parcelaRepository
                .findByContratoIdAndEmpresaIdAndFilialIdOrderByNumeroParcelaAsc(contratoId, empresaId, filialId);

        LocalDate hoje = LocalDate.now();
        BigDecimal saldoConsolidado = BigDecimal.ZERO;
        for (CrediarioParcela p : parcelasAntigas) {
            if (OPEN_STATUSES.contains(p.getStatus())) {
                CrediarioCalculoEngine.EncargosAtraso enc = calculoEngine.calcularEncargos(p, antigo, hoje);
                saldoConsolidado = saldoConsolidado.add(enc.valorAtualizado());
            }
        }
        if (saldoConsolidado.signum() <= 0) {
            throw new IllegalStateException("Nao ha saldo aberto para renegociar neste contrato.");
        }

        BigDecimal entrada = request.valorEntrada() != null
                ? request.valorEntrada().setScale(2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        if (entrada.compareTo(saldoConsolidado) >= 0) {
            throw new IllegalArgumentException("Entrada da renegociacao deve ser menor que o saldo consolidado.");
        }
        BigDecimal novoFinanciado = saldoConsolidado.subtract(entrada).setScale(2, RoundingMode.HALF_UP);
        BigDecimal taxaMensal = request.taxaJurosMensalPct() != null ? request.taxaJurosMensalPct() : BigDecimal.ZERO;
        LocalDate primeiroVenc = request.primeiroVencimento() != null
                ? request.primeiroVencimento()
                : hoje.plusMonths(1);

        List<CrediarioCalculoEngine.ParcelaGerada> novoCronograma = calculoEngine.gerarCronograma(
                novoFinanciado, request.novasParcelas(), taxaMensal, primeiroVenc);
        BigDecimal novoTotal = novoCronograma.stream()
                .map(CrediarioCalculoEngine.ParcelaGerada::valor)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);

        CrediarioContrato novoContrato = new CrediarioContrato();
        novoContrato.setEmpresaId(empresaId);
        novoContrato.setFilialId(filialId);
        novoContrato.setClienteId(antigo.getClienteId());
        novoContrato.setVendaId(antigo.getVendaId());
        novoContrato.setNumeroContrato(gerarNumeroContrato());
        novoContrato.setLimiteCredito(antigo.getLimiteCredito());
        novoContrato.setAnaliseCredito(AnaliseCreditoStatus.MANUAL);
        novoContrato.setAnaliseScore(antigo.getAnaliseScore());
        novoContrato.setProvedorConsulta(antigo.getProvedorConsulta());
        novoContrato.setBaseLegalLgpd(antigo.getBaseLegalLgpd());
        novoContrato.setValorPrincipal(saldoConsolidado.setScale(2, RoundingMode.HALF_UP));
        novoContrato.setValorEntrada(entrada);
        novoContrato.setValorFinanciado(novoFinanciado);
        novoContrato.setQuantidadeParcelas(request.novasParcelas());
        novoContrato.setTaxaJurosMensalPct(taxaMensal.setScale(4, RoundingMode.HALF_UP));
        novoContrato.setJurosMora(jurosMora.setScale(4, RoundingMode.HALF_UP));
        novoContrato.setMultaAtraso(multaAtraso.setScale(4, RoundingMode.HALF_UP));
        novoContrato.setValorTotalContrato(novoTotal);
        novoContrato.setStatus(CrediarioContratoStatus.ATIVO);
        novoContrato.setRenegociacaoRefId(antigo.getIdCrediarioContrato());
        novoContrato.setIdempotencyKey(trimOrNull(request.idempotencyKey()));
        novoContrato.setObservacao(trimOrNull(request.observacao()));
        novoContrato.setCriadoPor(userLogin);
        CrediarioContrato savedNovo = contratoRepository.save(novoContrato);

        // Fecha parcelas antigas e vincula ao novo contrato atomicamente
        BigDecimal saldoPrincipalAntigo = BigDecimal.ZERO;
        for (CrediarioParcela p : parcelasAntigas) {
            if (OPEN_STATUSES.contains(p.getStatus())) {
                saldoPrincipalAntigo = saldoPrincipalAntigo.add(p.getSaldoDevedor());
                p.setStatus(CrediarioParcelaStatus.RENEGOCIADA);
                p.setSaldoDevedor(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
                p.setRenegociacaoRefId(savedNovo.getIdCrediarioContrato());
                parcelaRepository.save(p);
            }
        }
        antigo.setStatus(CrediarioContratoStatus.RENEGOCIADO);
        antigo.setRenegociacaoRefId(savedNovo.getIdCrediarioContrato());
        contratoRepository.save(antigo);

        for (CrediarioCalculoEngine.ParcelaGerada item : novoCronograma) {
            CrediarioParcela p = new CrediarioParcela();
            p.setContratoId(savedNovo.getIdCrediarioContrato());
            p.setEmpresaId(empresaId);
            p.setFilialId(filialId);
            p.setClienteId(antigo.getClienteId());
            p.setNumeroParcela(item.numero());
            p.setTotalParcelas(request.novasParcelas());
            p.setDataVencimento(item.vencimento());
            p.setValorOriginal(item.valor());
            p.setSaldoDevedor(item.valor());
            p.setStatus(CrediarioParcelaStatus.ABERTA);
            p.setRenegociacaoRefId(antigo.getIdCrediarioContrato());
            parcelaRepository.save(p);
        }

        BigDecimal saldoPrincipalAntigoFinal = saldoPrincipalAntigo;
        limiteRepository.findByEmpresaIdAndFilialIdAndClienteId(empresaId, filialId, antigo.getClienteId())
                .ifPresent(limite -> {
                    BigDecimal ajustado = limite.getSaldoDevedorUtilizado()
                            .subtract(saldoPrincipalAntigoFinal)
                            .add(novoFinanciado)
                            .max(BigDecimal.ZERO)
                            .setScale(2, RoundingMode.HALF_UP);
                    limite.setSaldoDevedorUtilizado(ajustado);
                    limite.setAtualizadoPor(userLogin);
                    limiteRepository.save(limite);
                });

        tenantSupport.audit(
                "CREDIARIO_RENEGOCIADO",
                "CrediarioContrato",
                savedNovo.getIdCrediarioContrato(),
                antigo.getNumeroContrato(),
                "novoContrato=" + savedNovo.getNumeroContrato() + ";valorFinanciado=" + novoFinanciado,
                httpRequest,
                "Renegociacao atomica de crediario proprio.");

        return toResponse(savedNovo);
    }

    @Transactional(readOnly = true)
    public CrediarioContratoResponse consultarContrato(Long contratoId, Long empresaId, Long filialId) {
        CrediarioContrato contrato = contratoRepository
                .findByIdCrediarioContratoAndEmpresaIdAndFilialId(contratoId, empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Contrato de crediario nao encontrado."));
        return toResponse(contrato);
    }

    @Transactional(readOnly = true)
    public PageResponse<CrediarioContratoResponse> listarContratos(
            Long clienteId, CrediarioContratoStatus status, Long empresaId, Long filialId, Pageable pageable) {
        Page<CrediarioContrato> page;
        if (clienteId != null) {
            page = contratoRepository.findByEmpresaIdAndFilialIdAndClienteId(empresaId, filialId, clienteId, pageable);
        } else if (status != null) {
            page = contratoRepository.findByEmpresaIdAndFilialIdAndStatus(empresaId, filialId, status, pageable);
        } else {
            page = contratoRepository.findByEmpresaIdAndFilialId(empresaId, filialId, pageable);
        }
        return PageResponse.from(page, this::toResponse);
    }

    @Transactional(readOnly = true)
    public InadimplenciaRelatorioResponse relatorioInadimplencia(
            LocalDate dataReferencia, Long empresaId, Long filialId) {
        LocalDate ref = dataReferencia != null ? dataReferencia : LocalDate.now();
        List<CrediarioParcela> vencidas = parcelaRepository
                .findByEmpresaIdAndFilialIdAndStatusInAndDataVencimentoBeforeOrderByDataVencimentoAsc(
                        empresaId, filialId, OPEN_STATUSES, ref);

        Map<Long, CrediarioContrato> contratoCache = new HashMap<>();
        Set<Long> clientes = new HashSet<>();
        BigDecimal totalPrincipal = BigDecimal.ZERO;
        BigDecimal totalEncargos = BigDecimal.ZERO;
        BigDecimal totalAtualizado = BigDecimal.ZERO;

        List<ParcelaInadimplenteItem> itens = vencidas.stream().map(p -> {
            CrediarioContrato contrato = contratoCache.computeIfAbsent(
                    p.getContratoId(),
                    cid -> contratoRepository.findByIdCrediarioContratoAndEmpresaIdAndFilialId(cid, empresaId, filialId)
                            .orElse(null));
            CrediarioCalculoEngine.EncargosAtraso enc = contrato != null
                    ? calculoEngine.calcularEncargos(p, contrato, ref)
                    : new CrediarioCalculoEngine.EncargosAtraso(
                            0L, BigDecimal.ZERO, BigDecimal.ZERO, p.getSaldoDevedor());
            clientes.add(p.getClienteId());
            return new ParcelaInadimplenteItem(
                    p.getIdCrediarioParcela(),
                    p.getContratoId(),
                    p.getClienteId(),
                    p.getNumeroParcela(),
                    p.getDataVencimento(),
                    enc.diasAtraso(),
                    classificarAging(enc.diasAtraso()),
                    p.getSaldoDevedor(),
                    enc.valorMulta(),
                    enc.valorJurosMora(),
                    enc.valorAtualizado());
        }).toList();

        for (ParcelaInadimplenteItem item : itens) {
            totalPrincipal = totalPrincipal.add(item.saldoPrincipal());
            totalEncargos = totalEncargos.add(item.multaCalculada()).add(item.jurosMoraCalculado());
            totalAtualizado = totalAtualizado.add(item.valorAtualizado());
        }

        return new InadimplenciaRelatorioResponse(
                empresaId,
                filialId,
                ref,
                itens.size(),
                clientes.size(),
                totalPrincipal.setScale(2, RoundingMode.HALF_UP),
                totalEncargos.setScale(2, RoundingMode.HALF_UP),
                totalAtualizado.setScale(2, RoundingMode.HALF_UP),
                itens);
    }

    @Transactional(readOnly = true)
    public byte[] gerarCarnePdf(Long contratoId, Long empresaId, Long filialId) {
        CrediarioContrato contrato = contratoRepository
                .findByIdCrediarioContratoAndEmpresaIdAndFilialId(contratoId, empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Contrato de crediario nao encontrado."));
        List<CrediarioParcela> parcelas = parcelaRepository
                .findByContratoIdAndEmpresaIdAndFilialIdOrderByNumeroParcelaAsc(contratoId, empresaId, filialId);

        Optional<Cliente> clienteOpt = clienteRepository.findByIdClienteAndEmpresaIdAndFilialId(
                contrato.getClienteId(), empresaId, filialId);
        String nomeCliente = clienteOpt.map(Cliente::getNomeRazao).orElse("Cliente #" + contrato.getClienteId());
        String docMascarado = clienteOpt
                .map(c -> privacyGuardService.maskDocument(c.getCpfCnpj()))
                .orElse("***");

        return carnePdfGenerator.gerarCarne(contrato, parcelas, nomeCliente, docMascarado);
    }

    private CrediarioLimiteCliente obterOuCriarLimite(
            Long clienteId, Long empresaId, Long filialId, String userLogin) {
        return limiteRepository.findByEmpresaIdAndFilialIdAndClienteId(empresaId, filialId, clienteId)
                .orElseGet(() -> {
                    CrediarioLimiteCliente novo = new CrediarioLimiteCliente();
                    novo.setEmpresaId(empresaId);
                    novo.setFilialId(filialId);
                    novo.setClienteId(clienteId);
                    novo.setLimiteCredito(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
                    novo.setSaldoDevedorUtilizado(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
                    novo.setBloqueado(false);
                    novo.setAtualizadoPor(userLogin);
                    return novo;
                });
    }

    private CrediarioContratoResponse toResponse(CrediarioContrato contrato) {
        List<CrediarioParcela> parcelas = parcelaRepository
                .findByContratoIdAndEmpresaIdAndFilialIdOrderByNumeroParcelaAsc(
                        contrato.getIdCrediarioContrato(), contrato.getEmpresaId(), contrato.getFilialId());
        return CrediarioContratoResponse.from(contrato, parcelas);
    }

    private String resolveDocumentoCliente(Long clienteId, Long empresaId, Long filialId, String providedDoc) {
        if (providedDoc != null && !providedDoc.isBlank()) {
            return providedDoc.trim();
        }
        return clienteRepository.findByIdClienteAndEmpresaIdAndFilialId(clienteId, empresaId, filialId)
                .map(Cliente::getCpfCnpj)
                .orElse("");
    }

    private String resolveBaseLegal(String requested) {
        if (requested != null && !requested.isBlank()) {
            return requested.trim();
        }
        return properties.getCrediario().getLgpdLegalBasis();
    }

    private String classificarAging(long dias) {
        if (dias <= 30) {
            return "1_30_DIAS";
        }
        if (dias <= 60) {
            return "31_60_DIAS";
        }
        if (dias <= 90) {
            return "61_90_DIAS";
        }
        return "ACIMA_90_DIAS";
    }

    private String gerarNumeroContrato() {
        return "CRD-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase(Locale.ROOT);
    }

    private String trimOrNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
