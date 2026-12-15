package com.apexgestor.fiscal.service;

import Model.AuditLog;
import Model.Cliente;
import Model.Endereco;
import Model.Filial;
import Model.Produto;
import Model.ProdutoVenda;
import Model.Venda;
import Model.VendaPagamento;
import Repository.AuditLogRepository;
import Repository.ClienteRepository;
import Repository.FilialRepository;
import Repository.ProdutoRepository;
import Repository.VendaRepository;
import com.apexgestor.fiscal.danfe.DanfeRenderer;
import com.apexgestor.fiscal.domain.ChaveAcessoGenerator;
import com.apexgestor.fiscal.domain.ChaveAcessoGenerator.ChaveGerada;
import com.apexgestor.fiscal.domain.UfIbgeRegistry;
import com.apexgestor.fiscal.dto.FiscalDtos.DestinatarioRequest;
import com.apexgestor.fiscal.dto.FiscalDtos.EmitirNotaFiscalRequest;
import com.apexgestor.fiscal.dto.FiscalDtos.InutilizarNumeracaoRequest;
import com.apexgestor.fiscal.dto.FiscalDtos.ItemEmissaoRequest;
import com.apexgestor.fiscal.dto.FiscalDtos.NotaFiscalEventoResponse;
import com.apexgestor.fiscal.dto.FiscalDtos.NotaFiscalItemResponse;
import com.apexgestor.fiscal.dto.FiscalDtos.NotaFiscalResponse;
import com.apexgestor.fiscal.dto.FiscalDtos.PagamentoEmissaoRequest;
import com.apexgestor.fiscal.model.AmbienteFiscal;
import com.apexgestor.fiscal.model.ConfiguracaoFiscalFilial;
import com.apexgestor.fiscal.model.FinalidadeNfe;
import com.apexgestor.fiscal.model.ModeloDocumentoFiscal;
import com.apexgestor.fiscal.model.NotaFiscalEvento;
import com.apexgestor.fiscal.model.NotaFiscalInutilizacao;
import com.apexgestor.fiscal.model.NotaFiscalSaida;
import com.apexgestor.fiscal.model.NotaFiscalSaidaItem;
import com.apexgestor.fiscal.model.ProdutoFiscalPerfil;
import com.apexgestor.fiscal.model.ProvedorFiscalTipo;
import com.apexgestor.fiscal.model.StatusNotaFiscal;
import com.apexgestor.fiscal.model.TipoEmissaoFiscal;
import com.apexgestor.fiscal.model.TipoEventoFiscal;
import com.apexgestor.fiscal.provider.FiscalProviderPort;
import com.apexgestor.fiscal.provider.FiscalProviderPort.AutorizacaoRequest;
import com.apexgestor.fiscal.provider.FiscalProviderPort.AutorizacaoResponse;
import com.apexgestor.fiscal.provider.FiscalProviderPort.ConsultaRequest;
import com.apexgestor.fiscal.provider.FiscalProviderPort.EventoRequest;
import com.apexgestor.fiscal.provider.FiscalProviderPort.EventoResponse;
import com.apexgestor.fiscal.provider.FiscalProviderPort.InutilizacaoRequest;
import com.apexgestor.fiscal.provider.FiscalProviderPort.InutilizacaoResponse;
import com.apexgestor.fiscal.provider.FiscalProviderRouter;
import com.apexgestor.fiscal.repository.CertificadoDigitalFiscalRepository;
import com.apexgestor.fiscal.repository.ConfiguracaoFiscalFilialRepository;
import com.apexgestor.fiscal.repository.NotaFiscalEventoRepository;
import com.apexgestor.fiscal.repository.NotaFiscalInutilizacaoRepository;
import com.apexgestor.fiscal.repository.NotaFiscalSaidaRepository;
import com.apexgestor.fiscal.repository.ProdutoFiscalPerfilRepository;
import com.apexgestor.fiscal.tax.TributacaoCalculator;
import com.apexgestor.fiscal.tax.TributacaoCalculator.ItemFiscalInput;
import com.apexgestor.fiscal.tax.TributacaoCalculator.ItemTributadoResult;
import com.apexgestor.fiscal.vault.CertificadoDigitalService;
import com.apexgestor.fiscal.vault.CertificadoDigitalService.DecryptedA1Material;
import com.apexgestor.fiscal.vault.XmlSignerPort.SignatureAlgorithm;
import com.apexgestor.fiscal.vault.XmlSignerPort.SignedXmlResult;
import com.apexgestor.fiscal.xml.NfceQrCodeGenerator;
import com.apexgestor.fiscal.xml.NfceQrCodeGenerator.QrCodeResult;
import com.apexgestor.fiscal.xml.XmlDsigSigner;
import com.apexgestor.fiscal.xml.XmlNfe400Builder;
import com.apexgestor.fiscal.xml.XmlNfe400Builder.DestinatarioXmlData;
import com.apexgestor.fiscal.xml.XmlNfe400Builder.EmitenteXmlData;
import com.apexgestor.fiscal.xml.XmlNfe400Builder.PagamentoXmlData;
import com.apexgestor.fiscal.xml.XsdSchemaValidator;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Orquestrador transacional da emissao, assinatura XMLDSig, autorizacao,
 * contingencia, cancelamento, carta de correcao, inutilizacao e DANFE (NF-e 55 / NFC-e 65).
 */
@Service
public class EmissaoFiscalService {

    private static final DateTimeFormatter ISO_BR = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'-03:00'");

    private final ConfiguracaoFiscalFilialRepository configRepository;
    private final ConfiguracaoFiscalService configService;
    private final NotaFiscalSaidaRepository notaRepository;
    private final NotaFiscalEventoRepository eventoRepository;
    private final NotaFiscalInutilizacaoRepository inutilizacaoRepository;
    private final ProdutoFiscalPerfilRepository produtoFiscalRepository;
    private final CertificadoDigitalFiscalRepository certificadoRepository;
    private final CertificadoDigitalService certificadoService;
    private final FilialRepository filialRepository;
    private final ClienteRepository clienteRepository;
    private final ProdutoRepository produtoRepository;
    private final VendaRepository vendaRepository;
    private final TributacaoCalculator tributacaoCalculator;
    private final XmlNfe400Builder xmlBuilder;
    private final NfceQrCodeGenerator qrCodeGenerator;
    private final XmlDsigSigner xmlSigner;
    private final XsdSchemaValidator xsdValidator;
    private final FiscalProviderRouter providerRouter;
    private final ContingenciaFiscalService contingenciaService;
    private final DanfeRenderer danfeRenderer;
    private final AuditLogRepository auditLogRepository;

    public EmissaoFiscalService(
            ConfiguracaoFiscalFilialRepository configRepository,
            ConfiguracaoFiscalService configService,
            NotaFiscalSaidaRepository notaRepository,
            NotaFiscalEventoRepository eventoRepository,
            NotaFiscalInutilizacaoRepository inutilizacaoRepository,
            ProdutoFiscalPerfilRepository produtoFiscalRepository,
            CertificadoDigitalFiscalRepository certificadoRepository,
            CertificadoDigitalService certificadoService,
            FilialRepository filialRepository,
            ClienteRepository clienteRepository,
            ProdutoRepository produtoRepository,
            VendaRepository vendaRepository,
            TributacaoCalculator tributacaoCalculator,
            XmlNfe400Builder xmlBuilder,
            NfceQrCodeGenerator qrCodeGenerator,
            XmlDsigSigner xmlSigner,
            XsdSchemaValidator xsdValidator,
            FiscalProviderRouter providerRouter,
            ContingenciaFiscalService contingenciaService,
            DanfeRenderer danfeRenderer,
            AuditLogRepository auditLogRepository) {
        this.configRepository = configRepository;
        this.configService = configService;
        this.notaRepository = notaRepository;
        this.eventoRepository = eventoRepository;
        this.inutilizacaoRepository = inutilizacaoRepository;
        this.produtoFiscalRepository = produtoFiscalRepository;
        this.certificadoRepository = certificadoRepository;
        this.certificadoService = certificadoService;
        this.filialRepository = filialRepository;
        this.clienteRepository = clienteRepository;
        this.produtoRepository = produtoRepository;
        this.vendaRepository = vendaRepository;
        this.tributacaoCalculator = tributacaoCalculator;
        this.xmlBuilder = xmlBuilder;
        this.qrCodeGenerator = qrCodeGenerator;
        this.xmlSigner = xmlSigner;
        this.xsdValidator = xsdValidator;
        this.providerRouter = providerRouter;
        this.contingenciaService = contingenciaService;
        this.danfeRenderer = danfeRenderer;
        this.auditLogRepository = auditLogRepository;
    }

    @Transactional
    public NotaFiscalResponse emitirNotaFiscal(
            Long empresaId,
            Long filialId,
            EmitirNotaFiscalRequest req,
            String actorLogin) {
        ModeloDocumentoFiscal modelo = ModeloDocumentoFiscal.fromCodigo(req.modelo());
        FinalidadeNfe finalidade = req.finalidade() != null
                ? FinalidadeNfe.fromCodigo(req.finalidade())
                : FinalidadeNfe.NORMAL;

        String payloadHash = computeRequestHash(req);
        if (req.idempotencyKey() != null && !req.idempotencyKey().isBlank()) {
            Optional<NotaFiscalSaida> existing = notaRepository
                    .findByIdempotencyKeyAndEmpresaIdAndFilialId(req.idempotencyKey().trim(), empresaId, filialId);
            if (existing.isPresent()) {
                NotaFiscalSaida found = existing.get();
                if (found.getIdempotencyPayloadHash() != null && !found.getIdempotencyPayloadHash().equals(payloadHash)) {
                    throw new IllegalStateException("Conflito de idempotencia: mesma Idempotency-Key com payload divergente.");
                }
                return toResponse(found);
            }
        }

        Filial filial = filialRepository.findByIdFilialAndEmpresaIdEmpresa(filialId, empresaId)
                .orElseThrow(() -> new IllegalArgumentException("Filial nao encontrada para a empresa."));
        ConfiguracaoFiscalFilial cfg = configService.getOrInitLocked(empresaId, filialId);

        String cnpjEmitente = digitsOnly(filial.getCnpj());
        if (cnpjEmitente.length() != 14) {
            throw new IllegalArgumentException("CNPJ da filial (14 digitos) e obrigatorio para emitir NF-e/NFC-e.");
        }
        String ufEmitente = nonBlank(cfg.getUf(), "SP").toUpperCase();
        UfIbgeRegistry.resolve(ufEmitente);

        TipoEmissaoFiscal tipoEmissao = resolveTipoEmissao(req, cfg);
        contingenciaService.validarRegrasLegaisContingencia(ufEmitente, modelo, tipoEmissao);
        if (tipoEmissao != TipoEmissaoFiscal.NORMAL
                && (req.justificativaContingencia() == null || req.justificativaContingencia().isBlank())
                && (cfg.getContingenciaMotivo() == null || cfg.getContingenciaMotivo().isBlank())) {
            throw new IllegalArgumentException("Justificativa de contingencia e obrigatoria quando tpEmis != 1.");
        }

        ResolvedVendaOrItens origemDados = resolveItensEPagamentos(empresaId, filialId, req);
        if (origemDados.itens().isEmpty()) {
            throw new IllegalArgumentException("Ao menos um item fiscal e obrigatorio para emissao.");
        }

        AmbienteFiscal ambiente = cfg.getAmbienteFiscal() != null ? cfg.getAmbienteFiscal() : AmbienteFiscal.HOMOLOGACAO;
        int serie = modelo == ModeloDocumentoFiscal.NFCE ? cfg.getSerieNfce() : cfg.getSerieNfe();
        long numero = modelo == ModeloDocumentoFiscal.NFCE ? cfg.getProximoNumeroNfce() : cfg.getProximoNumeroNfe();
        if (modelo == ModeloDocumentoFiscal.NFCE) {
            cfg.setProximoNumeroNfce(numero + 1);
        } else {
            cfg.setProximoNumeroNfe(numero + 1);
        }
        configRepository.save(cfg);

        LocalDateTime agora = LocalDateTime.now();
        ChaveGerada chave = ChaveAcessoGenerator.gerar(
                ufEmitente, agora, cnpjEmitente, modelo, serie, numero, tipoEmissao);

        NotaFiscalSaida nota = new NotaFiscalSaida();
        nota.setEmpresaId(empresaId);
        nota.setFilialId(filialId);
        nota.setVendaId(req.vendaId());
        nota.setClienteId(origemDados.clienteId());
        nota.setModelo(modelo.getCodigo());
        nota.setSerie(serie);
        nota.setNumero(numero);
        nota.setChaveAcesso(chave.chave44());
        nota.setAmbiente(ambiente.getCodigoSefaz());
        nota.setTipoEmissao(tipoEmissao.getCodigo());
        nota.setFinalidade(finalidade.getCodigo());
        nota.setNaturezaOperacao(limit(nonBlank(req.naturezaOperacao(), "VENDA DE MERCADORIA"), 60));
        nota.setDataEmissao(agora);
        nota.setDataSaidaEntrada(agora);
        nota.setStatusSefaz(StatusNotaFiscal.RASCUNHO);
        nota.setProvedorFiscal(cfg.getProvedorFiscal().name());
        nota.setIdempotencyKey(trimOrNull(req.idempotencyKey()));
        nota.setIdempotencyPayloadHash(payloadHash);
        nota.setCriadoPor(limit(nonBlank(actorLogin, "sistema"), 80));

        String ufDest = origemDados.destinatario() != null && origemDados.destinatario().uf() != null
                ? origemDados.destinatario().uf() : ufEmitente;
        String tipoOperacao = ufDest.equalsIgnoreCase(ufEmitente) ? "VENDA_INTERNA" : "VENDA_INTERESTADUAL";
        if (finalidade == FinalidadeNfe.DEVOLUCAO) {
            tipoOperacao = "DEVOLUCAO";
        }

        calcularEPopularItens(nota, cfg, ufEmitente, ufDest, tipoOperacao, agora.toLocalDate(), origemDados.itens());

        EmitenteXmlData emitData = new EmitenteXmlData(
                cnpjEmitente,
                nonBlank(filial.getRazaoSocial(), filial.getNome()),
                filial.getNomeFantasia(),
                filial.getInscricaoEstadual(),
                cfg.getInscricaoMunicipal(),
                cfg.getCnae(),
                cfg.getCrt(),
                ufEmitente,
                cfg.getCodigoMunicipioIbge(),
                cfg.getCidade(),
                cfg.getLogradouro(),
                cfg.getNumero(),
                cfg.getComplemento(),
                cfg.getBairro(),
                cfg.getCep());

        String xmlBase = xmlBuilder.buildNfeXml(
                nota, cfg, emitData, origemDados.destinatario(), origemDados.pagamentos(),
                chave.cNf8(), chave.digitoVerificador(), req.informacoesComplementares(), origemDados.modFrete());

        boolean hasActiveCert = certificadoRepository
                .findFirstByEmpresaIdAndFilialIdAndAtivoTrueOrderByCriadoEmDesc(empresaId, filialId)
                .isPresent();
        if (cfg.getProvedorFiscal() != ProvedorFiscalTipo.HOMOLOGACAO_SIMULADA && !hasActiveCert) {
            throw new IllegalStateException(
                    "Certificado digital A1 ativo e obrigatorio para assinar e transmitir com provedor " + cfg.getProvedorFiscal() + ".");
        }

        String xmlFinalAssinado = assinarEAnexarQrCode(
                nota, cfg, modelo, ambiente, tipoEmissao, ufEmitente, origemDados.destinatario(), xmlBase, hasActiveCert);

        xsdValidator.validateOrThrow(xmlFinalAssinado);
        nota.setXmlEnvio(xmlFinalAssinado);
        nota.setXmlHashSha256(sha256Hex(xmlFinalAssinado));
        nota.setStatusSefaz(StatusNotaFiscal.ASSINADA);
        nota = notaRepository.save(nota);

        // Em contingencia off-line / FS-DA / EPEC nao transmite sincrono imediato: registra outbox legal
        if (tipoEmissao == TipoEmissaoFiscal.OFFLINE_NFCE
                || tipoEmissao == TipoEmissaoFiscal.FS_DA
                || tipoEmissao == TipoEmissaoFiscal.EPEC) {
            nota.setStatusSefaz(StatusNotaFiscal.CONTINGENCIA);
            nota.setCodigoStatusSefaz("CONT");
            nota.setMotivoSefaz("Emitida em " + tipoEmissao.getDescricao() + " - aguardando transmissao na fila de contingencia.");
            nota = notaRepository.save(nota);
            contingenciaService.enfileirarOutbox(nota, ufEmitente, tipoEmissao);
            registrarAuditoria(empresaId, filialId, actorLogin, "EMISSAO_CONTINGENCIA", nota.getIdNfSaida(),
                    "Chave=" + nota.getChaveAcesso() + " modo=" + tipoEmissao.name());
            return toResponse(nota);
        }

        nota.setStatusSefaz(StatusNotaFiscal.TRANSMITIDA);
        nota = notaRepository.save(nota);

        FiscalProviderPort provider = providerRouter.resolve(cfg.getProvedorFiscal(), ambiente);
        AutorizacaoResponse resp = provider.autorizar(new AutorizacaoRequest(
                empresaId,
                filialId,
                ufEmitente,
                ambiente,
                modelo,
                nota.getChaveAcesso(),
                nota.getTipoEmissao(),
                xmlFinalAssinado,
                cfg.getProvedorEndpoint(),
                configService.decryptProvedorToken(cfg)));

        aplicarRetornoAutorizacao(nota, resp);
        nota = notaRepository.save(nota);
        registrarAuditoria(empresaId, filialId, actorLogin, "EMISSAO_FISCAL", nota.getIdNfSaida(),
                "Status=" + nota.getStatusSefaz() + " chave=" + nota.getChaveAcesso());
        return toResponse(nota);
    }

    @Transactional(readOnly = true)
    public NotaFiscalResponse buscarPorId(Long idNfSaida, Long empresaId, Long filialId) {
        return toResponse(requireNota(idNfSaida, empresaId, filialId));
    }

    @Transactional(readOnly = true)
    public List<NotaFiscalResponse> listarNotas(Long empresaId, Long filialId) {
        return notaRepository.findByEmpresaIdAndFilialIdOrderByDataEmissaoDescIdNfSaidaDesc(empresaId, filialId)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<NotaFiscalEventoResponse> listarEventos(Long idNfSaida, Long empresaId, Long filialId) {
        requireNota(idNfSaida, empresaId, filialId);
        return eventoRepository
                .findByNotaFiscalSaidaIdNfSaidaAndEmpresaIdAndFilialIdOrderBySequenciaEventoAsc(idNfSaida, empresaId, filialId)
                .stream()
                .map(e -> new NotaFiscalEventoResponse(
                        e.getIdEventoNf(),
                        e.getTipoEvento(),
                        e.getSequenciaEvento(),
                        e.getJustificativaOuCorrecao(),
                        e.getStatusSefaz(),
                        e.getCodigoStatusSefaz(),
                        e.getMotivoSefaz(),
                        e.getNumeroProtocolo(),
                        e.getCriadoEm()))
                .toList();
    }

    @Transactional
    public NotaFiscalEventoResponse cancelarNota(
            Long idNfSaida,
            Long empresaId,
            Long filialId,
            String justificativa,
            String actorLogin) {
        if (justificativa == null || justificativa.trim().length() < 15) {
            throw new IllegalArgumentException("Justificativa de cancelamento deve ter ao menos 15 caracteres.");
        }
        NotaFiscalSaida nota = requireNota(idNfSaida, empresaId, filialId);
        if (nota.getStatusSefaz() != StatusNotaFiscal.AUTORIZADA) {
            throw new IllegalStateException("Somente notas AUTORIZADAS podem ser canceladas. Status atual: " + nota.getStatusSefaz());
        }
        ConfiguracaoFiscalFilial cfg = configService.getOrInitLocked(empresaId, filialId);
        Filial filial = filialRepository.findByIdFilialAndEmpresaIdEmpresa(filialId, empresaId)
                .orElseThrow(() -> new IllegalArgumentException("Filial nao encontrada."));

        int seq = eventoRepository
                .findFirstByNotaFiscalSaidaIdNfSaidaAndTipoEventoOrderBySequenciaEventoDesc(
                        idNfSaida, TipoEventoFiscal.CANCELAMENTO.getCodigo())
                .map(e -> e.getSequenciaEvento() + 1)
                .orElse(1);

        String cnpj = digitsOnly(filial.getCnpj());
        AmbienteFiscal ambiente = AmbienteFiscal.fromCodigo(nota.getAmbiente());
        String xmlEvento = buildEventoXml(nota.getChaveAcesso(), cnpj, cfg.getUf(), ambiente,
                TipoEventoFiscal.CANCELAMENTO, seq, justificativa.trim(), nota.getNumeroProtocolo());
        xmlEvento = assinarSePossivel(xmlEvento, "infEvento", empresaId, filialId, cfg);

        FiscalProviderPort provider = providerRouter.resolve(cfg.getProvedorFiscal(), ambiente);
        EventoResponse resp = provider.enviarEvento(new EventoRequest(
                empresaId,
                filialId,
                cfg.getUf(),
                ambiente,
                ModeloDocumentoFiscal.fromCodigo(nota.getModelo()),
                nota.getChaveAcesso(),
                cnpj,
                TipoEventoFiscal.CANCELAMENTO.getCodigo(),
                seq,
                justificativa.trim(),
                nota.getNumeroProtocolo(),
                xmlEvento,
                cfg.getProvedorEndpoint(),
                configService.decryptProvedorToken(cfg)));

        NotaFiscalEvento evento = new NotaFiscalEvento();
        evento.setNotaFiscalSaida(nota);
        evento.setEmpresaId(empresaId);
        evento.setFilialId(filialId);
        evento.setTipoEvento(TipoEventoFiscal.CANCELAMENTO.getCodigo());
        evento.setSequenciaEvento(seq);
        evento.setJustificativaOuCorrecao(justificativa.trim());
        evento.setStatusSefaz(resp.homologado() ? "HOMOLOGADO" : "REJEITADO");
        evento.setCodigoStatusSefaz(resp.codigoStatusSefaz());
        evento.setMotivoSefaz(resp.motivoSefaz());
        evento.setNumeroProtocolo(resp.numeroProtocolo());
        evento.setXmlEnvio(xmlEvento);
        evento.setXmlRetorno(resp.xmlRetorno());
        evento.setCriadoPor(limit(nonBlank(actorLogin, "sistema"), 80));
        evento = eventoRepository.save(evento);

        if (resp.homologado()) {
            nota.setStatusSefaz(StatusNotaFiscal.CANCELADA);
            nota.setMotivoSefaz("Cancelada: " + justificativa.trim());
            notaRepository.save(nota);
        }
        registrarAuditoria(empresaId, filialId, actorLogin, "CANCELAMENTO_FISCAL", nota.getIdNfSaida(),
                "Evento 110111 status=" + evento.getStatusSefaz());
        return toEventoResponse(evento);
    }

    @Transactional
    public NotaFiscalEventoResponse enviarCartaCorrecao(
            Long idNfSaida,
            Long empresaId,
            Long filialId,
            String correcao,
            String actorLogin) {
        if (correcao == null || correcao.trim().length() < 15) {
            throw new IllegalArgumentException("Texto da Carta de Correcao (xCorrecao) exige ao menos 15 caracteres.");
        }
        NotaFiscalSaida nota = requireNota(idNfSaida, empresaId, filialId);
        if (!ModeloDocumentoFiscal.NFE.getCodigo().equals(nota.getModelo())) {
            throw new IllegalArgumentException("Carta de Correcao (110110) e permitida apenas para NF-e modelo 55.");
        }
        if (nota.getStatusSefaz() != StatusNotaFiscal.AUTORIZADA) {
            throw new IllegalStateException("Somente NF-e AUTORIZADA aceita Carta de Correcao.");
        }
        int seq = eventoRepository
                .findFirstByNotaFiscalSaidaIdNfSaidaAndTipoEventoOrderBySequenciaEventoDesc(
                        idNfSaida, TipoEventoFiscal.CARTA_CORRECAO.getCodigo())
                .map(e -> e.getSequenciaEvento() + 1)
                .orElse(1);
        if (seq > 20) {
            throw new IllegalStateException("Limite maximo de 20 Cartas de Correcao por NF-e atingido (regra SEFAZ MOC).");
        }

        ConfiguracaoFiscalFilial cfg = configService.getOrInitLocked(empresaId, filialId);
        Filial filial = filialRepository.findByIdFilialAndEmpresaIdEmpresa(filialId, empresaId)
                .orElseThrow(() -> new IllegalArgumentException("Filial nao encontrada."));
        String cnpj = digitsOnly(filial.getCnpj());
        AmbienteFiscal ambiente = AmbienteFiscal.fromCodigo(nota.getAmbiente());
        String xmlEvento = buildEventoXml(nota.getChaveAcesso(), cnpj, cfg.getUf(), ambiente,
                TipoEventoFiscal.CARTA_CORRECAO, seq, correcao.trim(), null);
        xmlEvento = assinarSePossivel(xmlEvento, "infEvento", empresaId, filialId, cfg);

        FiscalProviderPort provider = providerRouter.resolve(cfg.getProvedorFiscal(), ambiente);
        EventoResponse resp = provider.enviarEvento(new EventoRequest(
                empresaId,
                filialId,
                cfg.getUf(),
                ambiente,
                ModeloDocumentoFiscal.NFE,
                nota.getChaveAcesso(),
                cnpj,
                TipoEventoFiscal.CARTA_CORRECAO.getCodigo(),
                seq,
                correcao.trim(),
                nota.getNumeroProtocolo(),
                xmlEvento,
                cfg.getProvedorEndpoint(),
                configService.decryptProvedorToken(cfg)));

        NotaFiscalEvento evento = new NotaFiscalEvento();
        evento.setNotaFiscalSaida(nota);
        evento.setEmpresaId(empresaId);
        evento.setFilialId(filialId);
        evento.setTipoEvento(TipoEventoFiscal.CARTA_CORRECAO.getCodigo());
        evento.setSequenciaEvento(seq);
        evento.setJustificativaOuCorrecao(correcao.trim());
        evento.setStatusSefaz(resp.homologado() ? "HOMOLOGADO" : "REJEITADO");
        evento.setCodigoStatusSefaz(resp.codigoStatusSefaz());
        evento.setMotivoSefaz(resp.motivoSefaz());
        evento.setNumeroProtocolo(resp.numeroProtocolo());
        evento.setXmlEnvio(xmlEvento);
        evento.setXmlRetorno(resp.xmlRetorno());
        evento.setCriadoPor(limit(nonBlank(actorLogin, "sistema"), 80));
        evento = eventoRepository.save(evento);

        registrarAuditoria(empresaId, filialId, actorLogin, "CARTA_CORRECAO_FISCAL", nota.getIdNfSaida(),
                "Evento 110110 seq=" + seq + " status=" + evento.getStatusSefaz());
        return toEventoResponse(evento);
    }

    @Transactional
    public NotaFiscalResponse consultarProtocolo(Long idNfSaida, Long empresaId, Long filialId) {
        NotaFiscalSaida nota = requireNota(idNfSaida, empresaId, filialId);
        ConfiguracaoFiscalFilial cfg = configService.getOrInitLocked(empresaId, filialId);
        AmbienteFiscal ambiente = AmbienteFiscal.fromCodigo(nota.getAmbiente());
        FiscalProviderPort provider = providerRouter.resolve(cfg.getProvedorFiscal(), ambiente);
        AutorizacaoResponse resp = provider.consultarProtocolo(new ConsultaRequest(
                empresaId,
                filialId,
                cfg.getUf(),
                ambiente,
                ModeloDocumentoFiscal.fromCodigo(nota.getModelo()),
                nota.getChaveAcesso(),
                cfg.getProvedorEndpoint(),
                configService.decryptProvedorToken(cfg)));
        aplicarRetornoAutorizacao(nota, resp);
        return toResponse(notaRepository.save(nota));
    }

    @Transactional
    public NotaFiscalInutilizacao inutilizarNumeracao(
            Long empresaId,
            Long filialId,
            InutilizarNumeracaoRequest req,
            String actorLogin) {
        if (req.numeroFinal() < req.numeroInicial()) {
            throw new IllegalArgumentException("Numero final da inutilizacao deve ser >= numero inicial.");
        }
        if (req.justificativa() == null || req.justificativa().trim().length() < 15) {
            throw new IllegalArgumentException("Justificativa de inutilizacao exige ao menos 15 caracteres.");
        }
        ModeloDocumentoFiscal modelo = ModeloDocumentoFiscal.fromCodigo(req.modelo());
        ConfiguracaoFiscalFilial cfg = configService.getOrInitLocked(empresaId, filialId);
        Filial filial = filialRepository.findByIdFilialAndEmpresaIdEmpresa(filialId, empresaId)
                .orElseThrow(() -> new IllegalArgumentException("Filial nao encontrada."));
        AmbienteFiscal ambiente = cfg.getAmbienteFiscal();

        for (long n = req.numeroInicial(); n <= req.numeroFinal(); n++) {
            Optional<NotaFiscalSaida> existing = notaRepository
                    .findByEmpresaIdAndFilialIdAndModeloAndSerieAndNumeroAndAmbiente(
                            empresaId, filialId, modelo.getCodigo(), req.serie(), n, ambiente.getCodigoSefaz());
            if (existing.isPresent() && existing.get().getStatusSefaz() == StatusNotaFiscal.AUTORIZADA) {
                throw new IllegalStateException(
                        "Nao e possivel inutilizar faixa contendo nota ja AUTORIZADA (numero=" + n + ").");
            }
        }

        int ano = LocalDate.now().getYear() % 100;
        String cnpj = digitsOnly(filial.getCnpj());
        String xmlInut = buildInutilizacaoXml(cfg.getUf(), ano, cnpj, modelo, req.serie(),
                req.numeroInicial(), req.numeroFinal(), req.justificativa().trim(), ambiente);
        xmlInut = assinarSePossivel(xmlInut, "infInut", empresaId, filialId, cfg);

        FiscalProviderPort provider = providerRouter.resolve(cfg.getProvedorFiscal(), ambiente);
        InutilizacaoResponse resp = provider.inutilizarNumeracao(new InutilizacaoRequest(
                empresaId,
                filialId,
                cfg.getUf(),
                ambiente,
                modelo,
                cnpj,
                req.serie(),
                ano,
                req.numeroInicial(),
                req.numeroFinal(),
                req.justificativa().trim(),
                xmlInut,
                cfg.getProvedorEndpoint(),
                configService.decryptProvedorToken(cfg)));

        NotaFiscalInutilizacao inut = new NotaFiscalInutilizacao();
        inut.setEmpresaId(empresaId);
        inut.setFilialId(filialId);
        inut.setModelo(modelo.getCodigo());
        inut.setSerie(req.serie());
        inut.setAno(2000 + ano);
        inut.setNumeroInicial(req.numeroInicial());
        inut.setNumeroFinal(req.numeroFinal());
        inut.setAmbiente(ambiente.getCodigoSefaz());
        inut.setJustificativa(req.justificativa().trim());
        inut.setStatusSefaz(resp.homologada() ? "HOMOLOGADA" : "REJEITADA");
        inut.setCodigoStatusSefaz(resp.codigoStatusSefaz());
        inut.setMotivoSefaz(resp.motivoSefaz());
        inut.setNumeroProtocolo(resp.numeroProtocolo());
        inut.setXmlEnvio(xmlInut);
        inut.setXmlRetorno(resp.xmlRetorno());
        inut.setCriadoPor(limit(nonBlank(actorLogin, "sistema"), 80));
        inut = inutilizacaoRepository.save(inut);

        registrarAuditoria(empresaId, filialId, actorLogin, "INUTILIZACAO_NUMERACAO", inut.getIdInutilizacao(),
                "Modelo=" + modelo.getCodigo() + " faixa=" + req.numeroInicial() + "-" + req.numeroFinal());
        return inut;
    }

    @Transactional(readOnly = true)
    public byte[] gerarDanfePdf(Long idNfSaida, Long empresaId, Long filialId, Integer larguraMm) {
        NotaFiscalSaida nota = requireNota(idNfSaida, empresaId, filialId);
        Filial filial = filialRepository.findByIdFilialAndEmpresaIdEmpresa(filialId, empresaId)
                .orElseThrow(() -> new IllegalArgumentException("Filial nao encontrada."));
        Cliente cliente = nota.getClienteId() != null
                ? clienteRepository.findByIdClienteAndEmpresaIdAndFilialId(nota.getClienteId(), empresaId, filialId).orElse(null)
                : null;
        return danfeRenderer.renderByModelo(
                nota,
                nonBlank(filial.getRazaoSocial(), filial.getNome()),
                filial.getCnpj(),
                filial.getInscricaoEstadual(),
                cliente != null ? cliente.getNomeRazao() : null,
                cliente != null ? cliente.getCpfCnpj() : null,
                larguraMm);
    }

    @Transactional(readOnly = true)
    public byte[] gerarDanfeEscPos(Long idNfSaida, Long empresaId, Long filialId) {
        NotaFiscalSaida nota = requireNota(idNfSaida, empresaId, filialId);
        Filial filial = filialRepository.findByIdFilialAndEmpresaIdEmpresa(filialId, empresaId)
                .orElseThrow(() -> new IllegalArgumentException("Filial nao encontrada."));
        Cliente cliente = nota.getClienteId() != null
                ? clienteRepository.findByIdClienteAndEmpresaIdAndFilialId(nota.getClienteId(), empresaId, filialId).orElse(null)
                : null;
        return danfeRenderer.renderEscPosPayload(
                nota,
                nonBlank(filial.getRazaoSocial(), filial.getNome()),
                filial.getCnpj(),
                cliente != null ? cliente.getCpfCnpj() : null);
    }

    @Transactional(readOnly = true)
    public String obterXml(Long idNfSaida, Long empresaId, Long filialId) {
        NotaFiscalSaida nota = requireNota(idNfSaida, empresaId, filialId);
        return nonBlank(nota.getXmlAutorizado(), nota.getXmlEnvio());
    }

    private String assinarEAnexarQrCode(
            NotaFiscalSaida nota,
            ConfiguracaoFiscalFilial cfg,
            ModeloDocumentoFiscal modelo,
            AmbienteFiscal ambiente,
            TipoEmissaoFiscal tipoEmissao,
            String ufEmitente,
            DestinatarioXmlData dest,
            String xmlBase,
            boolean hasActiveCert) {
        String xmlParaAssinar = xmlBase;
        boolean offline = tipoEmissao == TipoEmissaoFiscal.OFFLINE_NFCE;
        String qrVersao = nonBlank(cfg.getQrcodeVersao(), "3.00");

        if (modelo == ModeloDocumentoFiscal.NFCE && (!offline || !qrVersao.startsWith("2"))) {
            java.security.PrivateKey v3OfflineKey = null;
            if (offline && hasActiveCert) {
                try (DecryptedA1Material mat = certificadoService.loadActiveMaterial(nota.getEmpresaId(), nota.getFilialId())) {
                    v3OfflineKey = mat.privateKey();
                    QrCodeResult qr = gerarQrCode(nota, cfg, ambiente, offline, ufEmitente, dest, "", v3OfflineKey);
                    nota.setQrcodeUrl(qr.qrCodeUrl());
                    nota.setQrcodeVersao(qr.versao());
                    nota.setUrlConsultaChave(qr.urlChave());
                    xmlParaAssinar = xmlBuilder.appendInfNFeSupl(xmlParaAssinar, qr.qrCodeUrl(), qr.urlChave());
                }
            } else if (!offline) {
                QrCodeResult qr = gerarQrCode(nota, cfg, ambiente, false, ufEmitente, dest, "", null);
                nota.setQrcodeUrl(qr.qrCodeUrl());
                nota.setQrcodeVersao(qr.versao());
                nota.setUrlConsultaChave(qr.urlChave());
                xmlParaAssinar = xmlBuilder.appendInfNFeSupl(xmlParaAssinar, qr.qrCodeUrl(), qr.urlChave());
            } else {
                // Contingencia offline em HOMOLOGACAO_SIMULADA sem A1 real: gera QR v3.00 de simulacao sem chave de producao
                String urlQr = ambiente == AmbienteFiscal.PRODUCAO
                        ? UfIbgeRegistry.resolve(ufEmitente).urlConsultaQrCodeProducao()
                        : UfIbgeRegistry.resolve(ufEmitente).urlConsultaQrCodeHomologacao();
                String urlChave = UfIbgeRegistry.resolve(ufEmitente).urlConsultaChaveHomologacao();
                String simQr = urlQr + "?p=" + nota.getChaveAcesso() + "|3|" + ambiente.getCodigoSefaz() + "|SIMULADO_OFFLINE";
                nota.setQrcodeUrl(simQr);
                nota.setQrcodeVersao("3.00");
                nota.setUrlConsultaChave(urlChave);
                xmlParaAssinar = xmlBuilder.appendInfNFeSupl(xmlParaAssinar, simQr, urlChave);
            }
        }

        String signedXml = xmlParaAssinar;
        if (hasActiveCert) {
            SignedXmlResult signed = xmlSigner.signEnvelopedXml(
                    xmlParaAssinar, "infNFe", nota.getEmpresaId(), nota.getFilialId(), SignatureAlgorithm.RSA_SHA1);
            signedXml = signed.signedXml();
            nota.setDigestValue(signed.digestValueBase64());
        }

        if (modelo == ModeloDocumentoFiscal.NFCE && offline && qrVersao.startsWith("2")) {
            QrCodeResult qr = gerarQrCode(nota, cfg, ambiente, true, ufEmitente, dest, nota.getDigestValue(), null);
            nota.setQrcodeUrl(qr.qrCodeUrl());
            nota.setQrcodeVersao(qr.versao());
            nota.setUrlConsultaChave(qr.urlChave());
            signedXml = xmlBuilder.appendInfNFeSupl(signedXml, qr.qrCodeUrl(), qr.urlChave());
        }
        return signedXml;
    }

    private QrCodeResult gerarQrCode(
            NotaFiscalSaida nota,
            ConfiguracaoFiscalFilial cfg,
            AmbienteFiscal ambiente,
            boolean offline,
            String ufEmitente,
            DestinatarioXmlData dest,
            String digestValue,
            java.security.PrivateKey v3OfflineKey) {
        String docDest = dest != null ? digitsOnly(dest.documento()) : null;
        String tpIdDest = docDest == null || docDest.isBlank() ? null : (docDest.length() == 14 ? "1" : "2");
        String cscToken = configService.decryptCscToken(cfg);
        return qrCodeGenerator.gerar(
                ufEmitente,
                ambiente,
                nota.getChaveAcesso(),
                cfg.getQrcodeVersao(),
                offline,
                nota.getDataEmissao(),
                nota.getValorTotal(),
                digestValue,
                tpIdDest,
                docDest,
                cfg.getCscId(),
                cscToken,
                v3OfflineKey);
    }

    private void calcularEPopularItens(
            NotaFiscalSaida nota,
            ConfiguracaoFiscalFilial cfg,
            String ufOrigem,
            String ufDestino,
            String tipoOperacao,
            LocalDate dataEmissao,
            List<ItemFiscalInput> inputs) {
        BigDecimal totalProdutos = BigDecimal.ZERO;
        BigDecimal totalDesconto = BigDecimal.ZERO;
        BigDecimal totalFrete = BigDecimal.ZERO;
        BigDecimal totalSeguro = BigDecimal.ZERO;
        BigDecimal totalOutros = BigDecimal.ZERO;
        BigDecimal totalIcms = BigDecimal.ZERO;
        BigDecimal totalIcmsSt = BigDecimal.ZERO;
        BigDecimal totalFcp = BigDecimal.ZERO;
        BigDecimal totalIpi = BigDecimal.ZERO;
        BigDecimal totalPis = BigDecimal.ZERO;
        BigDecimal totalCofins = BigDecimal.ZERO;
        BigDecimal totalIbsUf = BigDecimal.ZERO;
        BigDecimal totalIbsMun = BigDecimal.ZERO;
        BigDecimal totalCbs = BigDecimal.ZERO;
        BigDecimal totalIs = BigDecimal.ZERO;
        BigDecimal totalIbpt = BigDecimal.ZERO;

        int numeroItem = 1;
        for (ItemFiscalInput input : inputs) {
            ItemTributadoResult res = tributacaoCalculator.calcularItem(
                    nota.getEmpresaId(),
                    nota.getFilialId(),
                    cfg.getCrt(),
                    ufOrigem,
                    ufDestino,
                    tipoOperacao,
                    dataEmissao,
                    cfg.isHabilitarReformaTributaria(),
                    input);

            NotaFiscalSaidaItem item = new NotaFiscalSaidaItem();
            item.setNotaFiscalSaida(nota);
            item.setProdutoId(input.produtoId());
            item.setNumeroItem(numeroItem++);
            item.setCodigoProduto(limit(nonBlank(input.codigoProduto(), "ITEM" + item.getNumeroItem()), 60));
            item.setGtin(input.gtin());
            item.setDescricao(limit(input.descricao(), 120));
            item.setNcm(digitsOnly(input.ncm()));
            item.setCest(nonBlank(input.cest(), input.perfilProduto() != null ? input.perfilProduto().getCest() : null));
            item.setCfop(res.cfop());
            item.setOrigemMercadoria(res.origemMercadoria());
            item.setUnidadeComercial(limit(nonBlank(input.unidadeComercial(), "UN"), 10));
            item.setQuantidadeComercial(input.quantidadeComercial());
            item.setValorUnitarioComercial(input.valorUnitarioComercial());
            item.setUnidadeTributavel(item.getUnidadeComercial());
            item.setQuantidadeTributavel(input.quantidadeComercial());
            item.setValorUnitarioTributavel(input.valorUnitarioComercial());
            item.setValorBruto(res.valorBruto());
            item.setValorDesconto(res.valorDesconto());
            item.setValorFrete(res.valorFrete());
            item.setValorSeguro(res.valorSeguro());
            item.setValorOutros(res.valorOutros());
            item.setCstIcms(res.cstIcms());
            item.setCsosn(res.csosn());
            item.setBaseIcms(res.baseIcms());
            item.setAliqIcms(res.aliqIcms());
            item.setValorIcms(res.valorIcms());
            item.setValorFcp(res.valorFcp());
            item.setBaseIcmsSt(res.baseIcmsSt());
            item.setValorIcmsSt(res.valorIcmsSt());
            item.setCstIpi(res.cstIpi());
            item.setValorIpi(res.valorIpi());
            item.setCstPis(res.cstPis());
            item.setValorPis(res.valorPis());
            item.setCstCofins(res.cstCofins());
            item.setValorCofins(res.valorCofins());
            item.setCBenef(res.cBenef());
            item.setCClassTrib(res.cClassTrib());
            item.setCstIbsCbs(res.cstIbsCbs());
            item.setBaseIbsCbs(res.baseIbsCbs());
            item.setAliqIbsUf(res.aliqIbsUf());
            item.setValorIbsUf(res.valorIbsUf());
            item.setAliqIbsMun(res.aliqIbsMun());
            item.setValorIbsMun(res.valorIbsMun());
            item.setAliqCbs(res.aliqCbs());
            item.setValorCbs(res.valorCbs());
            item.setAliqIs(res.aliqIs());
            item.setValorIs(res.valorIs());
            item.setValorTributosAproxIbpt(res.valorIbptAprox());
            nota.getItens().add(item);

            totalProdutos = totalProdutos.add(res.valorBruto());
            totalDesconto = totalDesconto.add(res.valorDesconto());
            totalFrete = totalFrete.add(res.valorFrete());
            totalSeguro = totalSeguro.add(res.valorSeguro());
            totalOutros = totalOutros.add(res.valorOutros());
            totalIcms = totalIcms.add(res.valorIcms());
            totalIcmsSt = totalIcmsSt.add(res.valorIcmsSt());
            totalFcp = totalFcp.add(res.valorFcp());
            totalIpi = totalIpi.add(res.valorIpi());
            totalPis = totalPis.add(res.valorPis());
            totalCofins = totalCofins.add(res.valorCofins());
            totalIbsUf = totalIbsUf.add(res.valorIbsUf());
            totalIbsMun = totalIbsMun.add(res.valorIbsMun());
            totalCbs = totalCbs.add(res.valorCbs());
            totalIs = totalIs.add(res.valorIs());
            totalIbpt = totalIbpt.add(res.valorIbptAprox());
        }

        BigDecimal valorTotal = totalProdutos.subtract(totalDesconto)
                .add(totalFrete).add(totalSeguro).add(totalOutros)
                .add(totalIpi).add(totalIcmsSt)
                .max(BigDecimal.ZERO)
                .setScale(2, RoundingMode.HALF_UP);

        nota.setValorProdutos(totalProdutos.setScale(2, RoundingMode.HALF_UP));
        nota.setValorDesconto(totalDesconto.setScale(2, RoundingMode.HALF_UP));
        nota.setValorFrete(totalFrete.setScale(2, RoundingMode.HALF_UP));
        nota.setValorSeguro(totalSeguro.setScale(2, RoundingMode.HALF_UP));
        nota.setValorOutros(totalOutros.setScale(2, RoundingMode.HALF_UP));
        nota.setValorIcms(totalIcms.setScale(2, RoundingMode.HALF_UP));
        nota.setValorIcmsSt(totalIcmsSt.setScale(2, RoundingMode.HALF_UP));
        nota.setValorFcp(totalFcp.setScale(2, RoundingMode.HALF_UP));
        nota.setValorIpi(totalIpi.setScale(2, RoundingMode.HALF_UP));
        nota.setValorPis(totalPis.setScale(2, RoundingMode.HALF_UP));
        nota.setValorCofins(totalCofins.setScale(2, RoundingMode.HALF_UP));
        nota.setValorIbsUf(totalIbsUf.setScale(2, RoundingMode.HALF_UP));
        nota.setValorIbsMun(totalIbsMun.setScale(2, RoundingMode.HALF_UP));
        nota.setValorCbs(totalCbs.setScale(2, RoundingMode.HALF_UP));
        nota.setValorIs(totalIs.setScale(2, RoundingMode.HALF_UP));
        nota.setValorTributosAproxIbpt(totalIbpt.setScale(2, RoundingMode.HALF_UP));
        nota.setValorTotal(valorTotal);
    }

    private record ResolvedVendaOrItens(
            Long clienteId,
            DestinatarioXmlData destinatario,
            List<ItemFiscalInput> itens,
            List<PagamentoXmlData> pagamentos,
            String modFrete) {
    }

    private ResolvedVendaOrItens resolveItensEPagamentos(Long empresaId, Long filialId, EmitirNotaFiscalRequest req) {
        Long clienteId = req.destinatario() != null ? req.destinatario().clienteId() : null;
        DestinatarioXmlData destXml = mapDestinatario(req.destinatario());
        List<ItemFiscalInput> itemInputs = new ArrayList<>();
        List<PagamentoXmlData> pagInputs = new ArrayList<>();
        String modFrete = null;
        BigDecimal freteVenda = BigDecimal.ZERO;

        if (req.vendaId() != null) {
            Venda venda = vendaRepository.findByIdVendaAndEmpresaIdAndFilialId(req.vendaId(), empresaId, filialId)
                    .orElseThrow(() -> new IllegalArgumentException("Venda nao encontrada para esta filial."));
            freteVenda = venda.getValorFrete() != null && venda.getValorFrete().compareTo(BigDecimal.ZERO) > 0
                    ? venda.getValorFrete().setScale(2, RoundingMode.HALF_UP)
                    : BigDecimal.ZERO;
            boolean entregaDomicilio = "ENTREGA_DOMICILIO".equalsIgnoreCase(venda.getTipoEntrega());
            modFrete = (freteVenda.compareTo(BigDecimal.ZERO) > 0 || entregaDomicilio) ? "0" : "9";

            if (destXml == null && venda.getCliente() != null) {
                Cliente c = venda.getCliente();
                clienteId = c.getIdCliente();
                Endereco end = c.getEnderecos() != null && !c.getEnderecos().isEmpty()
                        ? c.getEnderecos().iterator().next() : null;
                destXml = new DestinatarioXmlData(
                        c.getCpfCnpj(),
                        c.getNomeRazao(),
                        (c.getRgIe() != null && !c.getRgIe().isBlank() && c.getCpfCnpj().replaceAll("\\D", "").length() == 14) ? 1 : 9,
                        c.getRgIe(),
                        c.getEmail(),
                        end != null ? end.getUf() : null,
                        null,
                        end != null ? end.getCidade() : null,
                        end != null ? end.getLogradouro() : null,
                        end != null ? end.getNumero() : null,
                        end != null ? end.getBairro() : null,
                        end != null ? end.getCep() : null);
            }
            if (req.itens() == null || req.itens().isEmpty()) {
                List<ProdutoVenda> itensVenda = venda.getItens() != null ? venda.getItens() : List.of();
                List<BigDecimal> fretesRateados = ratearFreteProporcional(itensVenda, freteVenda);
                for (int idx = 0; idx < itensVenda.size(); idx++) {
                    ProdutoVenda pv = itensVenda.get(idx);
                    Produto prod = pv.getProduto();
                    ProdutoFiscalPerfil perfil = produtoFiscalRepository
                            .findByEmpresaIdAndFilialIdAndProdutoId(empresaId, filialId, prod.getIdProduto())
                            .orElse(null);
                    itemInputs.add(new ItemFiscalInput(
                            prod.getIdProduto(),
                            nonBlank(prod.getCodigoInterno(), String.valueOf(prod.getIdProduto())),
                            prod.getCodigoBarras(),
                            prod.getDescricao(),
                            nonBlank(prod.getNcm(), "00000000"),
                            perfil != null ? perfil.getCest() : null,
                            prod.getCfop(),
                            perfil != null ? perfil.getOrigemMercadoria() : 0,
                            nonBlank(prod.getUnidadeMedida(), "UN"),
                            pv.getQuantidade() != null ? pv.getQuantidade() : BigDecimal.ZERO,
                            pv.getPrecoUnitario(),
                            pv.getDescontoValor(),
                            fretesRateados.get(idx),
                            BigDecimal.ZERO,
                            BigDecimal.ZERO,
                            perfil,
                            prod.getIcms(),
                            prod.getIpi(),
                            prod.getPis(),
                            prod.getCofins()));
                }
            }
            if ((req.pagamentos() == null || req.pagamentos().isEmpty()) && venda.getPagamentos() != null) {
                for (VendaPagamento vp : venda.getPagamentos()) {
                    String meio = mapFormaPagamentoSefaz(vp.getFormaPagamento() != null ? vp.getFormaPagamento().getTipoPagamento() : 1);
                    pagInputs.add(new PagamentoXmlData(meio, vp.getValorPago(), vp.getValorTroco()));
                }
            }
        }

        if (req.itens() != null && !req.itens().isEmpty()) {
            boolean algumItemComFrete = req.itens().stream()
                    .anyMatch(i -> i.valorFrete() != null && i.valorFrete().compareTo(BigDecimal.ZERO) > 0);
            List<BigDecimal> fretesManuais = (!algumItemComFrete && freteVenda.compareTo(BigDecimal.ZERO) > 0)
                    ? ratearFreteManual(req.itens(), freteVenda)
                    : null;
            for (int idx = 0; idx < req.itens().size(); idx++) {
                ItemEmissaoRequest itemReq = req.itens().get(idx);
                Produto prod = itemReq.produtoId() != null
                        ? produtoRepository.findByIdProdutoAndEmpresaIdAndFilialId(itemReq.produtoId(), empresaId, filialId)
                                .orElseThrow(() -> new IllegalArgumentException("Produto nao encontrado: " + itemReq.produtoId()))
                        : null;
                ProdutoFiscalPerfil perfil = itemReq.produtoId() != null
                        ? produtoFiscalRepository.findByEmpresaIdAndFilialIdAndProdutoId(empresaId, filialId, itemReq.produtoId())
                                .orElse(null)
                        : null;
                BigDecimal freteItem = fretesManuais != null ? fretesManuais.get(idx) : itemReq.valorFrete();
                itemInputs.add(new ItemFiscalInput(
                        itemReq.produtoId(),
                        nonBlank(itemReq.codigoProduto(), prod != null ? prod.getCodigoInterno() : "PROD"),
                        nonBlank(itemReq.gtin(), prod != null ? prod.getCodigoBarras() : null),
                        itemReq.descricao(),
                        itemReq.ncm(),
                        itemReq.cest(),
                        itemReq.cfop(),
                        itemReq.origemMercadoria(),
                        itemReq.unidade(),
                        itemReq.quantidade(),
                        itemReq.valorUnitario(),
                        itemReq.valorDesconto(),
                        freteItem,
                        itemReq.valorSeguro(),
                        itemReq.valorOutros(),
                        perfil,
                        prod != null ? prod.getIcms() : BigDecimal.ZERO,
                        prod != null ? prod.getIpi() : BigDecimal.ZERO,
                        prod != null ? prod.getPis() : BigDecimal.ZERO,
                        prod != null ? prod.getCofins() : BigDecimal.ZERO));
            }
        }
        if (req.pagamentos() != null && !req.pagamentos().isEmpty()) {
            for (PagamentoEmissaoRequest p : req.pagamentos()) {
                pagInputs.add(new PagamentoXmlData(p.meioPagamentoSefaz(), p.valorPago(), p.valorTroco()));
            }
        }
        return new ResolvedVendaOrItens(clienteId, destXml, itemInputs, pagInputs, modFrete);
    }

    private List<BigDecimal> ratearFreteProporcional(List<ProdutoVenda> itens, BigDecimal freteTotal) {
        List<BigDecimal> result = new ArrayList<>(itens.size());
        if (itens.isEmpty()) {
            return result;
        }
        if (freteTotal == null || freteTotal.compareTo(BigDecimal.ZERO) <= 0) {
            for (int i = 0; i < itens.size(); i++) {
                result.add(BigDecimal.ZERO);
            }
            return result;
        }
        BigDecimal baseTotal = BigDecimal.ZERO;
        List<BigDecimal> bases = new ArrayList<>(itens.size());
        for (ProdutoVenda pv : itens) {
            BigDecimal q = pv.getQuantidade() != null ? pv.getQuantidade() : BigDecimal.ZERO;
            BigDecimal u = pv.getPrecoUnitario() != null ? pv.getPrecoUnitario() : BigDecimal.ZERO;
            BigDecimal b = q.multiply(u).max(BigDecimal.ZERO);
            bases.add(b);
            baseTotal = baseTotal.add(b);
        }
        BigDecimal acumulado = BigDecimal.ZERO;
        for (int i = 0; i < itens.size(); i++) {
            if (i == itens.size() - 1) {
                result.add(freteTotal.subtract(acumulado).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP));
            } else {
                BigDecimal parcela = baseTotal.compareTo(BigDecimal.ZERO) > 0
                        ? freteTotal.multiply(bases.get(i)).divide(baseTotal, 2, RoundingMode.HALF_UP)
                        : freteTotal.divide(BigDecimal.valueOf(itens.size()), 2, RoundingMode.HALF_UP);
                acumulado = acumulado.add(parcela);
                result.add(parcela);
            }
        }
        return result;
    }

    private List<BigDecimal> ratearFreteManual(List<ItemEmissaoRequest> itens, BigDecimal freteTotal) {
        List<BigDecimal> result = new ArrayList<>(itens.size());
        if (itens.isEmpty()) {
            return result;
        }
        BigDecimal baseTotal = BigDecimal.ZERO;
        List<BigDecimal> bases = new ArrayList<>(itens.size());
        for (ItemEmissaoRequest it : itens) {
            BigDecimal q = it.quantidade() != null ? it.quantidade() : BigDecimal.ZERO;
            BigDecimal u = it.valorUnitario() != null ? it.valorUnitario() : BigDecimal.ZERO;
            BigDecimal b = q.multiply(u).max(BigDecimal.ZERO);
            bases.add(b);
            baseTotal = baseTotal.add(b);
        }
        BigDecimal acumulado = BigDecimal.ZERO;
        for (int i = 0; i < itens.size(); i++) {
            if (i == itens.size() - 1) {
                result.add(freteTotal.subtract(acumulado).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP));
            } else {
                BigDecimal parcela = baseTotal.compareTo(BigDecimal.ZERO) > 0
                        ? freteTotal.multiply(bases.get(i)).divide(baseTotal, 2, RoundingMode.HALF_UP)
                        : freteTotal.divide(BigDecimal.valueOf(itens.size()), 2, RoundingMode.HALF_UP);
                acumulado = acumulado.add(parcela);
                result.add(parcela);
            }
        }
        return result;
    }

    private DestinatarioXmlData mapDestinatario(DestinatarioRequest d) {
        if (d == null) {
            return null;
        }
        return new DestinatarioXmlData(
                d.cpfCnpj(),
                d.nomeRazao(),
                d.indIeDest() != null ? d.indIeDest() : 9,
                d.inscricaoEstadual(),
                d.email(),
                d.uf(),
                d.codigoMunicipioIbge(),
                d.cidade(),
                d.logradouro(),
                d.numero(),
                d.bairro(),
                d.cep());
    }

    private TipoEmissaoFiscal resolveTipoEmissao(EmitirNotaFiscalRequest req, ConfiguracaoFiscalFilial cfg) {
        if (req.tipoEmissao() != null && !req.tipoEmissao().isBlank()) {
            return TipoEmissaoFiscal.fromStringOrCodigo(req.tipoEmissao());
        }
        if (cfg.isContingenciaAtiva() && cfg.getModoContingencia() != null && !cfg.getModoContingencia().isBlank()) {
            return TipoEmissaoFiscal.fromStringOrCodigo(cfg.getModoContingencia());
        }
        return TipoEmissaoFiscal.NORMAL;
    }

    private void aplicarRetornoAutorizacao(NotaFiscalSaida nota, AutorizacaoResponse resp) {
        nota.setCodigoStatusSefaz(resp.codigoStatusSefaz());
        nota.setMotivoSefaz(limit(resp.motivoSefaz(), 500));
        nota.setNumeroRecibo(resp.numeroRecibo());
        nota.setReferenciaExterna(resp.referenciaExterna());
        if (resp.autorizado()) {
            nota.setStatusSefaz(StatusNotaFiscal.AUTORIZADA);
            nota.setNumeroProtocolo(resp.numeroProtocolo());
            nota.setProtocoloAutorizadoEm(resp.autorizadoEm() != null ? resp.autorizadoEm() : LocalDateTime.now());
            if (resp.xmlProtocolado() != null && !resp.xmlProtocolado().isBlank()) {
                nota.setXmlAutorizado(resp.xmlProtocolado());
                nota.setXmlHashSha256(sha256Hex(resp.xmlProtocolado()));
            }
        } else if (resp.emProcessamento()) {
            nota.setStatusSefaz(StatusNotaFiscal.TRANSMITIDA);
        } else {
            nota.setStatusSefaz(StatusNotaFiscal.REJEITADA);
        }
    }

    private String assinarSePossivel(
            String xml, String targetTag, Long empresaId, Long filialId, ConfiguracaoFiscalFilial cfg) {
        boolean hasCert = certificadoRepository
                .findFirstByEmpresaIdAndFilialIdAndAtivoTrueOrderByCriadoEmDesc(empresaId, filialId)
                .isPresent();
        if (hasCert) {
            return xmlSigner.signEnvelopedXml(xml, targetTag, empresaId, filialId, SignatureAlgorithm.RSA_SHA1).signedXml();
        }
        if (cfg.getProvedorFiscal() != ProvedorFiscalTipo.HOMOLOGACAO_SIMULADA) {
            throw new IllegalStateException("Certificado digital A1 ativo obrigatorio para assinar evento/inutilizacao.");
        }
        return xml;
    }

    private String buildEventoXml(
            String chave44,
            String cnpj,
            String uf,
            AmbienteFiscal ambiente,
            TipoEventoFiscal tipo,
            int seq,
            String texto,
            String nProt) {
        String id = "ID" + tipo.getCodigo() + chave44 + String.format("%02d", seq);
        String cOrgao = UfIbgeRegistry.codigoUf(uf);
        String dhEvento = LocalDateTime.now().atOffset(ZoneOffset.ofHours(-3)).format(ISO_BR);
        String detEvento = switch (tipo) {
            case CANCELAMENTO -> "<detEvento versao=\"1.00\"><descEvento>Cancelamento</descEvento>"
                    + "<nProt>" + nonBlank(nProt, "000000000000000") + "</nProt>"
                    + "<xJust>" + escapeXml(texto) + "</xJust></detEvento>";
            case CARTA_CORRECAO -> "<detEvento versao=\"1.00\"><descEvento>Carta de Correcao</descEvento>"
                    + "<xCorrecao>" + escapeXml(texto) + "</xCorrecao>"
                    + "<xCondUso>A Carta de Correcao e disciplinada pelo paragrafo 1o-A do art. 7o do Convenio S/N, de 15 de dezembro de 1970...</xCondUso></detEvento>";
            case EPEC -> "<detEvento versao=\"1.00\"><descEvento>EPEC</descEvento><xJust>" + escapeXml(texto) + "</xJust></detEvento>";
        };
        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
                + "<evento xmlns=\"http://www.portalfiscal.inf.br/nfe\" versao=\"1.00\">"
                + "<infEvento Id=\"" + id + "\">"
                + "<cOrgao>" + cOrgao + "</cOrgao>"
                + "<tpAmb>" + ambiente.getCodigoSefaz() + "</tpAmb>"
                + "<CNPJ>" + cnpj + "</CNPJ>"
                + "<chNFe>" + chave44 + "</chNFe>"
                + "<dhEvento>" + dhEvento + "</dhEvento>"
                + "<tpEvento>" + tipo.getCodigo() + "</tpEvento>"
                + "<nSeqEvento>" + seq + "</nSeqEvento>"
                + "<verEvento>1.00</verEvento>"
                + detEvento
                + "</infEvento>"
                + "</evento>";
    }

    private String buildInutilizacaoXml(
            String uf, int ano2, String cnpj, ModeloDocumentoFiscal modelo,
            int serie, long ini, long fim, String justificativa, AmbienteFiscal ambiente) {
        String cUf = UfIbgeRegistry.codigoUf(uf);
        String id = "ID" + cUf + String.format("%02d", ano2) + cnpj + modelo.getCodigo()
                + String.format("%03d", serie) + String.format("%09d", ini) + String.format("%09d", fim);
        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
                + "<inutNFe xmlns=\"http://www.portalfiscal.inf.br/nfe\" versao=\"4.00\">"
                + "<infInut Id=\"" + id + "\">"
                + "<tpAmb>" + ambiente.getCodigoSefaz() + "</tpAmb>"
                + "<xServ>INUTILIZAR</xServ>"
                + "<cUF>" + cUf + "</cUF>"
                + "<ano>" + String.format("%02d", ano2) + "</ano>"
                + "<CNPJ>" + cnpj + "</CNPJ>"
                + "<mod>" + modelo.getCodigo() + "</mod>"
                + "<serie>" + serie + "</serie>"
                + "<nNFIni>" + ini + "</nNFIni>"
                + "<nNFFin>" + fim + "</nNFFin>"
                + "<xJust>" + escapeXml(justificativa) + "</xJust>"
                + "</infInut>"
                + "</inutNFe>";
    }

    private NotaFiscalSaida requireNota(Long idNfSaida, Long empresaId, Long filialId) {
        return notaRepository.findByIdNfSaidaAndEmpresaIdAndFilialId(idNfSaida, empresaId, filialId)
                .orElseThrow(() -> new IllegalArgumentException("Nota fiscal nao encontrada para esta filial."));
    }

    private NotaFiscalResponse toResponse(NotaFiscalSaida nf) {
        List<NotaFiscalItemResponse> itens = nf.getItens().stream()
                .map(i -> new NotaFiscalItemResponse(
                        i.getIdItemNfSaida(),
                        i.getNumeroItem(),
                        i.getProdutoId(),
                        i.getCodigoProduto(),
                        i.getDescricao(),
                        i.getNcm(),
                        i.getCfop(),
                        i.getUnidadeComercial(),
                        i.getQuantidadeComercial(),
                        i.getValorUnitarioComercial(),
                        i.getValorBruto(),
                        i.getValorDesconto(),
                        i.getCstIcms(),
                        i.getCsosn(),
                        i.getValorIcms(),
                        i.getValorIcmsSt(),
                        i.getValorIpi(),
                        i.getValorPis(),
                        i.getValorCofins(),
                        i.getCClassTrib(),
                        i.getCstIbsCbs(),
                        i.getValorIbsUf(),
                        i.getValorIbsMun(),
                        i.getValorCbs(),
                        i.getValorIs(),
                        i.getValorTributosAproxIbpt()))
                .toList();
        return new NotaFiscalResponse(
                nf.getIdNfSaida(),
                nf.getEmpresaId(),
                nf.getFilialId(),
                nf.getVendaId(),
                nf.getClienteId(),
                nf.getModelo(),
                nf.getSerie(),
                nf.getNumero(),
                nf.getChaveAcesso(),
                nf.getAmbiente(),
                nf.getTipoEmissao(),
                nf.getFinalidade(),
                nf.getNaturezaOperacao(),
                nf.getDataEmissao(),
                nf.getStatusSefaz(),
                nf.getCodigoStatusSefaz(),
                nf.getMotivoSefaz(),
                nf.getNumeroProtocolo(),
                nf.getProtocoloAutorizadoEm(),
                nf.getQrcodeUrl(),
                nf.getQrcodeVersao(),
                nf.getUrlConsultaChave(),
                nf.getValorProdutos(),
                nf.getValorDesconto(),
                nf.getValorIcms(),
                nf.getValorIcmsSt(),
                nf.getValorIpi(),
                nf.getValorPis(),
                nf.getValorCofins(),
                nf.getValorIbsUf(),
                nf.getValorIbsMun(),
                nf.getValorCbs(),
                nf.getValorIs(),
                nf.getValorTributosAproxIbpt(),
                nf.getValorTotal(),
                nf.getProvedorFiscal(),
                itens);
    }

    private NotaFiscalEventoResponse toEventoResponse(NotaFiscalEvento e) {
        return new NotaFiscalEventoResponse(
                e.getIdEventoNf(),
                e.getTipoEvento(),
                e.getSequenciaEvento(),
                e.getJustificativaOuCorrecao(),
                e.getStatusSefaz(),
                e.getCodigoStatusSefaz(),
                e.getMotivoSefaz(),
                e.getNumeroProtocolo(),
                e.getCriadoEm());
    }

    private void registrarAuditoria(Long empresaId, Long filialId, String actor, String acao, Long entidadeId, String detalhe) {
        AuditLog log = new AuditLog();
        log.setEmpresaId(empresaId);
        log.setFilialId(filialId);
        log.setUsuarioLogin(limit(nonBlank(actor, "sistema"), 80));
        log.setModulo("FISCAL");
        log.setAcao(acao);
        log.setEntidade("NOTA_FISCAL_SAIDA");
        log.setEntidadeId(entidadeId);
        log.setJustificativa(limit(detalhe, 255));
        log.setCriadoEm(LocalDateTime.now());
        auditLogRepository.save(log);
    }

    private static String mapFormaPagamentoSefaz(int tipoPagamento) {
        return switch (tipoPagamento) {
            case 1 -> "01"; // Dinheiro
            case 2 -> "03"; // Cartao Credito
            case 3 -> "04"; // Cartao Debito
            case 4 -> "17"; // PIX
            case 5 -> "15"; // Boleto
            default -> "99";
        };
    }

    private static String computeRequestHash(EmitirNotaFiscalRequest req) {
        String raw = Objects.toString(req.vendaId(), "") + "|" + req.modelo() + "|" + Objects.toString(req.finalidade(), "1")
                + "|" + Objects.toString(req.itens(), "[]") + "|" + Objects.toString(req.destinatario(), "");
        return sha256Hex(raw);
    }

    private static String sha256Hex(String data) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(data.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (Exception ex) {
            return "";
        }
    }

    private static String escapeXml(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }

    private static String digitsOnly(String v) {
        return v == null ? "" : v.replaceAll("\\D", "");
    }

    private static String nonBlank(String v, String fallback) {
        return v != null && !v.isBlank() ? v.trim() : fallback;
    }

    private static String trimOrNull(String v) {
        return v == null || v.isBlank() ? null : v.trim();
    }

    private static String limit(String v, int max) {
        if (v == null) {
            return null;
        }
        return v.length() <= max ? v : v.substring(0, max);
    }
}
