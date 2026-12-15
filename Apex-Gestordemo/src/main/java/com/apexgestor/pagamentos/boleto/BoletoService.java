package com.apexgestor.pagamentos.boleto;

import com.apexgestor.pagamentos.boleto.BoletoDtos.BoletoTituloResponse;
import com.apexgestor.pagamentos.boleto.BoletoDtos.CnabArquivoLoteResponse;
import com.apexgestor.pagamentos.boleto.BoletoDtos.EmitirBoletoRequest;
import com.apexgestor.pagamentos.boleto.BoletoDtos.GerarCnabRemessaRequest;
import com.apexgestor.pagamentos.boleto.BoletoDtos.ProcessarCnabRetornoRequest;
import com.apexgestor.pagamentos.config.PagamentosTenantSupport;
import com.apexgestor.shared.pagination.PageResponse;
import jakarta.persistence.EntityNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BoletoService {

    private final BoletoTituloRepository boletoRepository;
    private final CnabArquivoLoteRepository cnabLoteRepository;
    private final FebrabanCodigoBarrasCalculator codigoBarrasCalculator;
    private final BoletoBancoAdapters bancoAdapters;
    private final Cnab240Processor cnab240Processor;
    private final Cnab400Processor cnab400Processor;
    private final PagamentosTenantSupport tenantSupport;

    public BoletoService(
            BoletoTituloRepository boletoRepository,
            CnabArquivoLoteRepository cnabLoteRepository,
            FebrabanCodigoBarrasCalculator codigoBarrasCalculator,
            BoletoBancoAdapters bancoAdapters,
            Cnab240Processor cnab240Processor,
            Cnab400Processor cnab400Processor,
            PagamentosTenantSupport tenantSupport) {
        this.boletoRepository = boletoRepository;
        this.cnabLoteRepository = cnabLoteRepository;
        this.codigoBarrasCalculator = codigoBarrasCalculator;
        this.bancoAdapters = bancoAdapters;
        this.cnab240Processor = cnab240Processor;
        this.cnab400Processor = cnab400Processor;
        this.tenantSupport = tenantSupport;
    }

    @Transactional
    public BoletoTituloResponse emitirBoleto(
            EmitirBoletoRequest request,
            Long empresaId,
            Long filialId,
            String userLogin,
            HttpServletRequest httpRequest) {
        if (request.idempotencyKey() != null && !request.idempotencyKey().isBlank()) {
            Optional<BoletoTitulo> existing = boletoRepository.findByIdempotencyKeyAndEmpresaIdAndFilialId(
                    request.idempotencyKey().trim(), empresaId, filialId);
            if (existing.isPresent()) {
                return BoletoTituloResponse.from(existing.get());
            }
        }

        String codigoBanco = FebrabanCodigoBarrasCalculator.padLeftDigits(request.codigoBanco(), 3);
        String nossoNumero = request.nossoNumero().trim();

        boletoRepository.findByEmpresaIdAndFilialIdAndCodigoBancoAndNossoNumero(
                empresaId, filialId, codigoBanco, nossoNumero)
                .ifPresent(dup -> {
                    throw new IllegalStateException(
                            "Ja existe boleto emitido com nossoNumero " + nossoNumero + " para o banco " + codigoBanco);
                });

        BoletoBancoAdapter adapter = bancoAdapters.resolve(codigoBanco);
        String campoLivre = adapter.montarCampoLivre(
                request.agencia(),
                request.contaCorrente(),
                request.carteira(),
                request.convenio(),
                nossoNumero);

        var calc = codigoBarrasCalculator.calcular(
                codigoBanco,
                request.dataVencimento(),
                request.valorNominal(),
                campoLivre);

        BoletoTitulo titulo = new BoletoTitulo();
        titulo.setEmpresaId(empresaId);
        titulo.setFilialId(filialId);
        titulo.setVendaId(request.vendaId());
        titulo.setClienteId(request.clienteId());
        titulo.setContaReceberId(request.contaReceberId());
        titulo.setCodigoBanco(codigoBanco);
        titulo.setAgencia(request.agencia().trim());
        titulo.setContaCorrente(request.contaCorrente().trim());
        titulo.setCarteira(request.carteira().trim());
        titulo.setConvenio(trimOrNull(request.convenio()));
        titulo.setNossoNumero(nossoNumero);
        titulo.setNumeroDocumento(request.numeroDocumento().trim());
        titulo.setCodigoBarras(calc.codigoBarras44());
        titulo.setLinhaDigitavel(calc.linhaDigitavelFormatada());
        titulo.setCnabFormato(request.cnabFormato() != null ? request.cnabFormato() : CnabFormato.CNAB240);
        titulo.setStatus(BoletoStatus.EMITIDO);
        titulo.setEspecieTitulo(trimOrDefault(request.especieTitulo(), "DM"));
        titulo.setValorNominal(request.valorNominal().setScale(2, RoundingMode.HALF_UP));
        titulo.setValorJurosMoraDia(
                request.valorJurosMoraDia() != null
                        ? request.valorJurosMoraDia().setScale(2, RoundingMode.HALF_UP)
                        : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
        titulo.setValorMulta(
                request.valorMulta() != null
                        ? request.valorMulta().setScale(2, RoundingMode.HALF_UP)
                        : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
        titulo.setDataEmissao(request.dataEmissao() != null ? request.dataEmissao() : LocalDate.now());
        titulo.setDataVencimento(request.dataVencimento());
        titulo.setPagadorNome(request.pagadorNome().trim());
        titulo.setPagadorDocumento(FebrabanCodigoBarrasCalculator.onlyDigits(request.pagadorDocumento()));
        titulo.setBeneficiarioNome(request.beneficiarioNome().trim());
        titulo.setBeneficiarioDocumento(FebrabanCodigoBarrasCalculator.onlyDigits(request.beneficiarioDocumento()));
        titulo.setInstrucoes(trimOrNull(request.instrucoes()));
        titulo.setIdempotencyKey(trimOrNull(request.idempotencyKey()));
        titulo.setCriadoPor(userLogin);

        BoletoTitulo saved = boletoRepository.save(titulo);
        tenantSupport.audit(
                "BOLETO_EMITIDO",
                "BoletoTitulo",
                saved.getIdBoletoTitulo(),
                null,
                "banco=" + saved.getCodigoBanco() + ";nossoNumero=" + saved.getNossoNumero() + ";valor=" + saved.getValorNominal(),
                httpRequest,
                "Emissao de boleto registrado FEBRABAN.");
        return BoletoTituloResponse.from(saved);
    }

    @Transactional
    public CnabArquivoLoteResponse gerarRemessa(
            GerarCnabRemessaRequest request,
            Long empresaId,
            Long filialId,
            String userLogin,
            HttpServletRequest httpRequest) {
        String banco = FebrabanCodigoBarrasCalculator.padLeftDigits(request.codigoBanco(), 3);
        CnabFormato formato = request.formato() != null ? request.formato() : CnabFormato.CNAB240;

        List<BoletoTitulo> titulos = (request.boletoIds() != null && !request.boletoIds().isEmpty())
                ? boletoRepository.findByEmpresaIdAndFilialIdAndIdBoletoTituloIn(empresaId, filialId, request.boletoIds())
                : boletoRepository.findByEmpresaIdAndFilialIdAndCodigoBancoAndStatus(
                        empresaId, filialId, banco, BoletoStatus.EMITIDO);

        List<BoletoTitulo> elegiveis = titulos.stream()
                .filter(b -> banco.equals(b.getCodigoBanco())
                        && (b.getStatus() == BoletoStatus.EMITIDO || b.getStatus() == BoletoStatus.REGISTRADO))
                .toList();

        if (elegiveis.isEmpty()) {
            throw new IllegalStateException("Nenhum boleto elegivel encontrado para geracao de remessa " + formato + ".");
        }

        BoletoTitulo primeiro = elegiveis.get(0);
        BoletoBancoAdapter adapter = bancoAdapters.resolve(banco);
        long sequencial = cnabLoteRepository.countByEmpresaIdAndFilialIdAndCodigoBancoAndTipoArquivo(
                empresaId, filialId, banco, CnabTipoArquivo.REMESSA) + 1;

        String conteudo = (formato == CnabFormato.CNAB240)
                ? cnab240Processor.gerarRemessa(
                        banco,
                        adapter.getNomeBanco(),
                        primeiro.getBeneficiarioNome(),
                        primeiro.getBeneficiarioDocumento(),
                        primeiro.getAgencia(),
                        primeiro.getContaCorrente(),
                        primeiro.getConvenio(),
                        sequencial,
                        elegiveis)
                : cnab400Processor.gerarRemessa(
                        banco,
                        adapter.getNomeBanco(),
                        primeiro.getBeneficiarioNome(),
                        primeiro.getBeneficiarioDocumento(),
                        primeiro.getAgencia(),
                        primeiro.getContaCorrente(),
                        sequencial,
                        elegiveis);

        BigDecimal valorTotal = elegiveis.stream()
                .map(BoletoTitulo::getValorNominal)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);

        CnabArquivoLote lote = new CnabArquivoLote();
        lote.setEmpresaId(empresaId);
        lote.setFilialId(filialId);
        lote.setCodigoBanco(banco);
        lote.setTipoArquivo(CnabTipoArquivo.REMESSA);
        lote.setFormato(formato);
        lote.setSequencialArquivo(sequencial);
        lote.setNomeArquivo("CB_" + banco + "_" + formato.name() + "_REM_" + sequencial + ".rem");
        lote.setHashSha256(sha256(conteudo));
        lote.setQuantidadeRegistros(elegiveis.size());
        lote.setValorTotal(valorTotal);
        lote.setConteudoArquivo(conteudo);
        lote.setStatus(CnabLoteStatus.GERADO);
        lote.setProcessadoPor(userLogin);
        lote.setProcessadoEm(LocalDateTime.now());
        CnabArquivoLote savedLote = cnabLoteRepository.save(lote);

        for (BoletoTitulo b : elegiveis) {
            if (b.getStatus() == BoletoStatus.EMITIDO) {
                b.setStatus(BoletoStatus.REGISTRADO);
            }
            b.setRemessaLoteId(savedLote.getIdCnabLote());
            b.setCnabFormato(formato);
        }
        boletoRepository.saveAll(elegiveis);

        tenantSupport.audit(
                "BOLETO_CNAB_REMESSA_GERADA",
                "CnabArquivoLote",
                savedLote.getIdCnabLote(),
                null,
                "formato=" + formato + ";titulos=" + elegiveis.size() + ";valorTotal=" + valorTotal,
                httpRequest,
                "Geracao de arquivo remessa CNAB.");
        return CnabArquivoLoteResponse.from(savedLote, false);
    }

    @Transactional
    public CnabArquivoLoteResponse processarRetorno(
            ProcessarCnabRetornoRequest request,
            Long empresaId,
            Long filialId,
            String userLogin,
            HttpServletRequest httpRequest) {
        String banco = FebrabanCodigoBarrasCalculator.padLeftDigits(request.codigoBanco(), 3);
        String hash = sha256(request.conteudoArquivo());

        Optional<CnabArquivoLote> duplicate = cnabLoteRepository.findByEmpresaIdAndFilialIdAndTipoArquivoAndHashSha256(
                empresaId, filialId, CnabTipoArquivo.RETORNO, hash);
        if (duplicate.isPresent()) {
            return CnabArquivoLoteResponse.from(duplicate.get(), true);
        }

        List<Cnab240Processor.RetornoRegistro> registros = (request.formato() == CnabFormato.CNAB240)
                ? cnab240Processor.parseRetorno(request.conteudoArquivo())
                : cnab400Processor.parseRetorno(request.conteudoArquivo());

        long sequencial = cnabLoteRepository.countByEmpresaIdAndFilialIdAndCodigoBancoAndTipoArquivo(
                empresaId, filialId, banco, CnabTipoArquivo.RETORNO) + 1;

        CnabArquivoLote lote = new CnabArquivoLote();
        lote.setEmpresaId(empresaId);
        lote.setFilialId(filialId);
        lote.setCodigoBanco(banco);
        lote.setTipoArquivo(CnabTipoArquivo.RETORNO);
        lote.setFormato(request.formato());
        lote.setSequencialArquivo(sequencial);
        lote.setNomeArquivo(trimOrDefault(
                request.nomeArquivo(),
                "CB_" + banco + "_" + request.formato().name() + "_RET_" + sequencial + ".ret"));
        lote.setHashSha256(hash);
        lote.setQuantidadeRegistros(registros.size());
        lote.setConteudoArquivo(request.conteudoArquivo());
        lote.setStatus(CnabLoteStatus.PROCESSADO);
        lote.setProcessadoPor(userLogin);
        lote.setProcessadoEm(LocalDateTime.now());
        CnabArquivoLote savedLote = cnabLoteRepository.save(lote);

        int liquidados = 0;
        int baixados = 0;
        int rejeitados = 0;
        BigDecimal totalValor = BigDecimal.ZERO;

        for (Cnab240Processor.RetornoRegistro reg : registros) {
            Optional<BoletoTitulo> match = findBoletoForRetorno(empresaId, filialId, banco, reg.nossoNumero());
            if (match.isEmpty()) {
                continue;
            }
            BoletoTitulo titulo = match.get();
            titulo.setRetornoLoteId(savedLote.getIdCnabLote());

            String occ = reg.codigoOcorrencia();
            if ("06".equals(occ) || "15".equals(occ) || "17".equals(occ)) {
                if (titulo.getStatus() != BoletoStatus.LIQUIDADO) {
                    titulo.setStatus(BoletoStatus.LIQUIDADO);
                    titulo.setValorPago(reg.valorPago().signum() > 0 ? reg.valorPago() : titulo.getValorNominal());
                    titulo.setDataLiquidacao(reg.dataOcorrencia());
                    liquidados++;
                    totalValor = totalValor.add(titulo.getValorPago());
                }
            } else if ("09".equals(occ) || "10".equals(occ)) {
                if (titulo.getStatus() != BoletoStatus.LIQUIDADO && titulo.getStatus() != BoletoStatus.BAIXADO) {
                    titulo.setStatus(BoletoStatus.BAIXADO);
                    baixados++;
                }
            } else if ("03".equals(occ)) {
                if (titulo.getStatus() != BoletoStatus.LIQUIDADO) {
                    titulo.setStatus(BoletoStatus.REJEITADO);
                    titulo.setMotivoRejeicao(
                            reg.motivoRejeicao() != null && !reg.motivoRejeicao().isBlank()
                                    ? "Codigo CNAB " + reg.motivoRejeicao()
                                    : "Titulo rejeitado no retorno bancario");
                    rejeitados++;
                }
            } else if ("02".equals(occ) && titulo.getStatus() == BoletoStatus.EMITIDO) {
                titulo.setStatus(BoletoStatus.REGISTRADO);
            }
            boletoRepository.save(titulo);
        }

        savedLote.setQuantidadeLiquidados(liquidados);
        savedLote.setQuantidadeBaixados(baixados);
        savedLote.setQuantidadeRejeitados(rejeitados);
        savedLote.setValorTotal(totalValor.setScale(2, RoundingMode.HALF_UP));
        if (rejeitados > 0) {
            savedLote.setStatus(CnabLoteStatus.PROCESSADO_COM_REJEICOES);
        }
        savedLote = cnabLoteRepository.save(savedLote);

        tenantSupport.audit(
                "BOLETO_CNAB_RETORNO_PROCESSADO",
                "CnabArquivoLote",
                savedLote.getIdCnabLote(),
                null,
                "formato=" + request.formato() + ";liquidados=" + liquidados + ";baixados=" + baixados + ";rejeitados=" + rejeitados,
                httpRequest,
                "Processamento idempotente de retorno CNAB.");
        return CnabArquivoLoteResponse.from(savedLote, false);
    }

    @Transactional
    public BoletoTituloResponse baixarManual(Long id, Long empresaId, Long filialId, HttpServletRequest httpRequest) {
        BoletoTitulo titulo = boletoRepository.findByIdBoletoTituloAndEmpresaIdAndFilialId(id, empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Boleto nao encontrado."));
        if (titulo.getStatus() == BoletoStatus.LIQUIDADO) {
            throw new IllegalStateException("Boleto ja liquidado nao pode ser baixado.");
        }
        String anterior = titulo.getStatus().name();
        titulo.setStatus(BoletoStatus.BAIXADO);
        BoletoTitulo saved = boletoRepository.save(titulo);
        tenantSupport.audit(
                "BOLETO_BAIXADO",
                "BoletoTitulo",
                saved.getIdBoletoTitulo(),
                anterior,
                BoletoStatus.BAIXADO.name(),
                httpRequest,
                "Baixa manual de boleto.");
        return BoletoTituloResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public BoletoTituloResponse consultar(Long id, Long empresaId, Long filialId) {
        return BoletoTituloResponse.from(
                boletoRepository.findByIdBoletoTituloAndEmpresaIdAndFilialId(id, empresaId, filialId)
                        .orElseThrow(() -> new EntityNotFoundException("Boleto nao encontrado.")));
    }

    @Transactional(readOnly = true)
    public PageResponse<BoletoTituloResponse> listar(
            BoletoStatus status, Long empresaId, Long filialId, Pageable pageable) {
        Page<BoletoTitulo> page = status == null
                ? boletoRepository.findByEmpresaIdAndFilialId(empresaId, filialId, pageable)
                : boletoRepository.findByEmpresaIdAndFilialIdAndStatus(empresaId, filialId, status, pageable);
        return PageResponse.from(page, BoletoTituloResponse::from);
    }

    @Transactional(readOnly = true)
    public PageResponse<CnabArquivoLoteResponse> listarLotes(Long empresaId, Long filialId, Pageable pageable) {
        Page<CnabArquivoLote> page = cnabLoteRepository.findByEmpresaIdAndFilialId(empresaId, filialId, pageable);
        return PageResponse.from(page, lote -> CnabArquivoLoteResponse.from(lote, false));
    }

    private Optional<BoletoTitulo> findBoletoForRetorno(
            Long empresaId, Long filialId, String banco, String nossoNumero) {
        if (nossoNumero == null || nossoNumero.isBlank()) {
            return Optional.empty();
        }
        Optional<BoletoTitulo> exact = boletoRepository.findByEmpresaIdAndFilialIdAndCodigoBancoAndNossoNumero(
                empresaId, filialId, banco, nossoNumero.trim());
        if (exact.isPresent()) {
            return exact;
        }
        String trimmedZeros = nossoNumero.trim().replaceFirst("^0+(?!$)", "");
        return boletoRepository.findByEmpresaIdAndFilialIdAndCodigoBancoAndNossoNumero(
                empresaId, filialId, banco, trimmedZeros);
    }

    private String sha256(String content) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(content.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 indisponivel no runtime.", ex);
        }
    }

    private String trimOrNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private String trimOrDefault(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }
}
