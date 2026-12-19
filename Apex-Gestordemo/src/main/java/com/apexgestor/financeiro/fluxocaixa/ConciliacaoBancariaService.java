package com.apexgestor.financeiro.fluxocaixa;

import DTO.ConciliacaoItemResponseDTO;
import DTO.ConciliacaoManualRequestDTO;
import DTO.ConciliacaoResumoResponseDTO;
import DTO.ImportacaoExtratoRequestDTO;
import Model.CaixaSessao;
import Model.ConciliacaoFinanceiraItem;
import Model.ContaFinanceira;
import Model.MovimentacaoFinanceira;
import Model.StatusConciliacaoFinanceira;
import Model.TipoMovimentacaoFinanceira;
import Repository.CaixaSessaoRepository;
import Repository.ConciliacaoFinanceiraItemRepository;
import Repository.ContaFinanceiraRepository;
import Repository.ContaPagarRepository;
import Repository.ContaReceberRepository;
import Repository.DespesaRepository;
import Repository.MovimentacaoFinanceiraRepository;
import Repository.VendaRepository;
import Service.PrivacyGuardService;
import jakarta.persistence.EntityNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/**
 * Importacao de extratos OFX/CSV, pareamento automatico e conciliacao manual
 * com validacao estrita de propriedade multi-tenant.
 */
@Component
public class ConciliacaoBancariaService {

    private static final Pattern OFX_TRN_PATTERN = Pattern.compile("<STMTTRN>(.*?)</STMTTRN>", Pattern.DOTALL | Pattern.CASE_INSENSITIVE);

    private final ContaFinanceiraRepository contaFinanceiraRepository;
    private final MovimentacaoFinanceiraRepository movimentacaoRepository;
    private final ConciliacaoFinanceiraItemRepository conciliacaoRepository;
    private final CaixaSessaoRepository caixaSessaoRepository;
    private final ContaReceberRepository contaReceberRepository;
    private final ContaPagarRepository contaPagarRepository;
    private final DespesaRepository despesaRepository;
    private final VendaRepository vendaRepository;
    private final PrivacyGuardService privacyGuardService;
    private final FluxoCaixaSupport support;

    public ConciliacaoBancariaService(
            ContaFinanceiraRepository contaFinanceiraRepository,
            MovimentacaoFinanceiraRepository movimentacaoRepository,
            ConciliacaoFinanceiraItemRepository conciliacaoRepository,
            CaixaSessaoRepository caixaSessaoRepository,
            ContaReceberRepository contaReceberRepository,
            ContaPagarRepository contaPagarRepository,
            DespesaRepository despesaRepository,
            VendaRepository vendaRepository,
            PrivacyGuardService privacyGuardService,
            FluxoCaixaSupport support) {
        this.contaFinanceiraRepository = contaFinanceiraRepository;
        this.movimentacaoRepository = movimentacaoRepository;
        this.conciliacaoRepository = conciliacaoRepository;
        this.caixaSessaoRepository = caixaSessaoRepository;
        this.contaReceberRepository = contaReceberRepository;
        this.contaPagarRepository = contaPagarRepository;
        this.despesaRepository = despesaRepository;
        this.vendaRepository = vendaRepository;
        this.privacyGuardService = privacyGuardService;
        this.support = support;
    }

    public ConciliacaoResumoResponseDTO importarExtratoConciliacao(
            ImportacaoExtratoRequestDTO body,
            Long empresaId,
            Long filialId,
            HttpServletRequest request) {
        support.requireTenant(empresaId, filialId);
        ContaFinanceira conta = contaFinanceiraRepository
                .findByIdContaFinanceiraAndEmpresaIdAndFilialId(body.contaFinanceiraId(), empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Conta financeira nao encontrada no tenant."));

        String tipoConc = support.normalizeRequired(body.tipoConciliacao(), "Tipo de conciliacao (BANCARIA, CAIXA, CARTAO) e obrigatorio.")
                .toUpperCase(Locale.ROOT);
        String formato = support.normalizeRequired(body.formatoOrigem(), "Formato de origem (OFX, CSV, MANUAL) e obrigatorio.")
                .toUpperCase(Locale.ROOT);

        List<ImportacaoExtratoRequestDTO.LinhaExtratoManualDTO> linhasExtraidas = new ArrayList<>();
        if (body.linhas() != null && !body.linhas().isEmpty()) {
            linhasExtraidas.addAll(body.linhas());
        }
        if (body.conteudoArquivo() != null && !body.conteudoArquivo().isBlank()) {
            if ("OFX".equals(formato)) {
                linhasExtraidas.addAll(parseOfx(body.conteudoArquivo()));
            } else if ("CSV".equals(formato)) {
                linhasExtraidas.addAll(parseCsvExtrato(body.conteudoArquivo()));
            }
        }
        if (linhasExtraidas.isEmpty()) {
            throw new IllegalArgumentException("Nenhuma linha de extrato valida foi encontrada para importacao.");
        }

        List<MovimentacaoFinanceira> movsCandidatas = movimentacaoRepository
                .findByEmpresaIdAndFilialIdAndContaFinanceiraIdAndConciliadoFalseAndEstornadoFalseOrderByDataMovimentacaoAsc(
                        empresaId, filialId, conta.getIdContaFinanceira());
        Set<Long> movsJaUsadasNesteLote = new HashSet<>();
        String usuario = privacyGuardService.currentUserLogin(request);

        for (ImportacaoExtratoRequestDTO.LinhaExtratoManualDTO linha : linhasExtraidas) {
            LocalDate dataExt = linha.dataExtrato() != null ? linha.dataExtrato() : LocalDate.now();
            BigDecimal valExt = support.scale2(support.nvl(linha.valorExtrato()).abs());
            if (valExt.compareTo(BigDecimal.ZERO) == 0) {
                continue;
            }
            String natExt = linha.naturezaExtrato() != null && !linha.naturezaExtrato().isBlank()
                    ? linha.naturezaExtrato().trim().toUpperCase(Locale.ROOT)
                    : (support.nvl(linha.valorExtrato()).signum() < 0 ? "DEBITO" : "CREDITO");
            String descExt = linha.descricaoExtrato() != null && !linha.descricaoExtrato().isBlank()
                    ? linha.descricaoExtrato().trim()
                    : "Lancamento extrato " + formato;

            List<ConciliacaoFinanceiraItem> similares = conciliacaoRepository
                    .findByEmpresaIdAndFilialIdAndContaFinanceiraIdAndDataExtratoAndValorExtratoAndNaturezaExtrato(
                            empresaId, filialId, conta.getIdContaFinanceira(), dataExt, valExt, natExt);

            ConciliacaoFinanceiraItem item = new ConciliacaoFinanceiraItem();
            item.setEmpresaId(empresaId);
            item.setFilialId(filialId);
            item.setContaFinanceiraId(conta.getIdContaFinanceira());
            item.setTipoConciliacao(tipoConc);
            item.setFormatoOrigem(formato);
            item.setIdentificadorExtrato(support.trimToNull(linha.identificadorExtrato()));
            item.setDataExtrato(dataExt);
            item.setDescricaoExtrato(descExt.length() > 200 ? descExt.substring(0, 200) : descExt);
            item.setValorExtrato(valExt);
            item.setNaturezaExtrato(natExt);
            item.setCriadoEm(LocalDateTime.now());

            if (!similares.isEmpty()) {
                item.setStatusConciliacao(StatusConciliacaoFinanceira.DUPLICIDADE_SUSPEITA);
                item.setDiferencaValor(valExt);
                item.setObservacao("Possivel duplicidade detectada: ja existe item identico (mesma data, natureza e valor) nesta conta.");
                conciliacaoRepository.save(item);
                continue;
            }

            MovimentacaoFinanceira matchExato = null;
            MovimentacaoFinanceira matchDataProximo = null;
            for (MovimentacaoFinanceira cand : movsCandidatas) {
                if (movsJaUsadasNesteLote.contains(cand.getIdMovimentacaoFinanceira())) {
                    continue;
                }
                boolean candCredito = cand.getTipoMovimentacao() == TipoMovimentacaoFinanceira.ENTRADA
                        || cand.getTipoMovimentacao() == TipoMovimentacaoFinanceira.TRANSFERENCIA_ENTRADA;
                boolean mesmaNatureza = ("CREDITO".equals(natExt) && candCredito)
                        || ("DEBITO".equals(natExt) && !candCredito);
                if (!mesmaNatureza) {
                    continue;
                }
                long diffDias = Math.abs(ChronoUnit.DAYS.between(dataExt, cand.getDataMovimentacao()));
                if (diffDias <= 3) {
                    if (support.scale2(cand.getValorLiquido()).compareTo(valExt) == 0) {
                        matchExato = cand;
                        break;
                    } else if (diffDias == 0 && matchDataProximo == null) {
                        matchDataProximo = cand;
                    }
                }
            }

            if (matchExato != null) {
                movsJaUsadasNesteLote.add(matchExato.getIdMovimentacaoFinanceira());
                item.setStatusConciliacao(StatusConciliacaoFinanceira.CONCILIADO_EXATO);
                item.setMovimentacaoVinculadaId(matchExato.getIdMovimentacaoFinanceira());
                item.setDocumentoOrigemTipo(matchExato.getOrigemTipo().name());
                item.setDocumentoOrigemId(matchExato.getOrigemId());
                item.setDiferencaValor(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
                item.setConciliadoPor(usuario);
                item.setConciliadoEm(LocalDateTime.now());
                item.setObservacao("Conciliado automaticamente por correspondencia exata de valor e data.");
                ConciliacaoFinanceiraItem salvo = conciliacaoRepository.save(item);

                matchExato.setConciliado(true);
                matchExato.setConciliacaoItemId(salvo.getIdConciliacaoItem());
                movimentacaoRepository.save(matchExato);
            } else if (matchDataProximo != null) {
                item.setStatusConciliacao(StatusConciliacaoFinanceira.DIVERGENTE);
                item.setMovimentacaoVinculadaId(matchDataProximo.getIdMovimentacaoFinanceira());
                item.setDocumentoOrigemTipo(matchDataProximo.getOrigemTipo().name());
                item.setDocumentoOrigemId(matchDataProximo.getOrigemId());
                item.setDiferencaValor(support.scale2(valExt.subtract(support.nvl(matchDataProximo.getValorLiquido()))));
                item.setObservacao("Divergencia de valor entre extrato (R$ " + valExt
                        + ") e sistema (R$ " + support.scale2(matchDataProximo.getValorLiquido()) + ").");
                conciliacaoRepository.save(item);
            } else {
                item.setStatusConciliacao(StatusConciliacaoFinanceira.PENDENTE);
                item.setDiferencaValor(valExt);
                item.setObservacao("Sem correspondencia automatica no sistema; aguarda conciliacao manual.");
                conciliacaoRepository.save(item);
            }
        }

        support.registrarAuditoria(
                "EXTRATO_CONCILIACAO_IMPORTADO",
                "ConciliacaoFinanceira",
                conta.getIdContaFinanceira(),
                "formato=" + formato + ";linhas=" + linhasExtraidas.size(),
                "Importacao e processamento automatico de extrato para conciliacao financeira.",
                empresaId,
                filialId,
                request);

        return consultarConciliacao(conta.getIdContaFinanceira(), null, null, null, empresaId, filialId);
    }

    public ConciliacaoItemResponseDTO conciliarManualmente(
            ConciliacaoManualRequestDTO body,
            Long empresaId,
            Long filialId,
            HttpServletRequest request) {
        support.requireTenant(empresaId, filialId);
        ConciliacaoFinanceiraItem item = conciliacaoRepository
                .findByIdConciliacaoItemAndEmpresaIdAndFilialId(body.conciliacaoItemId(), empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Item de conciliacao nao encontrado no tenant."));

        ContaFinanceira conta = contaFinanceiraRepository
                .findByIdContaFinanceiraAndEmpresaIdAndFilialId(item.getContaFinanceiraId(), empresaId, filialId)
                .orElse(null);

        if (body.movimentacaoVinculadaId() != null) {
            MovimentacaoFinanceira mov = movimentacaoRepository
                    .findByIdMovimentacaoFinanceiraAndEmpresaIdAndFilialId(body.movimentacaoVinculadaId(), empresaId, filialId)
                    .orElseThrow(() -> new EntityNotFoundException("Movimentacao financeira vinculada nao encontrada."));
            if (!Objects.equals(mov.getContaFinanceiraId(), item.getContaFinanceiraId())) {
                throw new IllegalArgumentException("A movimentacao vinculada pertence a outra conta financeira.");
            }
            if (mov.isEstornado()) {
                throw new IllegalArgumentException("Nao e permitido conciliar uma movimentacao estornada.");
            }
            if (mov.isConciliado() && !Objects.equals(mov.getConciliacaoItemId(), item.getIdConciliacaoItem())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "A movimentacao selecionada ja esta vinculada a outro item de conciliacao.");
            }
            item.setMovimentacaoVinculadaId(mov.getIdMovimentacaoFinanceira());
            item.setDocumentoOrigemTipo(mov.getOrigemTipo().name());
            item.setDocumentoOrigemId(mov.getOrigemId());
            item.setDiferencaValor(support.scale2(item.getValorExtrato().subtract(support.nvl(mov.getValorLiquido()))));
            mov.setConciliado(true);
            mov.setConciliacaoItemId(item.getIdConciliacaoItem());
            movimentacaoRepository.save(mov);
        } else {
            if (body.documentoOrigemId() != null) {
                validarDocumentoOrigemTenant(body.documentoOrigemTipo(), body.documentoOrigemId(), empresaId, filialId);
                item.setDocumentoOrigemId(body.documentoOrigemId());
            }
            if (body.documentoOrigemTipo() != null) {
                item.setDocumentoOrigemTipo(body.documentoOrigemTipo());
            }
            item.setDiferencaValor(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
        }

        item.setStatusConciliacao(body.novoStatus() != null
                ? body.novoStatus()
                : StatusConciliacaoFinanceira.CONCILIADO_MANUAL);
        if (body.observacao() != null && !body.observacao().isBlank()) {
            item.setObservacao(body.observacao().trim());
        }
        item.setConciliadoPor(privacyGuardService.currentUserLogin(request));
        item.setConciliadoEm(LocalDateTime.now());
        ConciliacaoFinanceiraItem salvo = conciliacaoRepository.save(item);

        support.registrarAuditoria(
                "CONCILIACAO_MANUAL_REGISTRADA",
                "ConciliacaoFinanceiraItem",
                salvo.getIdConciliacaoItem(),
                "status=" + salvo.getStatusConciliacao() + ";movId=" + salvo.getMovimentacaoVinculadaId(),
                "Conciliacao financeira manual registrada.",
                empresaId,
                filialId,
                request);

        return support.toConciliacaoItemResponse(salvo, conta != null ? Map.of(conta.getIdContaFinanceira(), conta) : Map.of());
    }

    /**
     * Valida posse multi-tenant e de filial do documento de origem informado manualmente
     * quando nao ha movimentacaoVinculadaId associada (fecha vetor IDOR P2).
     */
    private void validarDocumentoOrigemTenant(
            String tipoRaw,
            Long documentoOrigemId,
            Long empresaId,
            Long filialId) {
        if (tipoRaw == null || tipoRaw.isBlank()) {
            throw new IllegalArgumentException(
                    "documentoOrigemTipo e obrigatorio ao informar documentoOrigemId.");
        }
        String tipo = tipoRaw.trim().toUpperCase(Locale.ROOT);
        switch (tipo) {
            case "CONTA_RECEBER", "LIQUIDACAO_CARTAO", "ANTECIPACAO_RECEBIVEL" ->
                    contaReceberRepository.findByIdContaReceberAndEmpresaIdAndFilialId(documentoOrigemId, empresaId, filialId)
                            .orElseThrow(() -> new EntityNotFoundException("Conta a receber de origem nao encontrada no tenant."));
            case "CONTA_PAGAR" ->
                    contaPagarRepository.findByIdContaPagarAndEmpresaIdAndFilialId(documentoOrigemId, empresaId, filialId)
                            .orElseThrow(() -> new EntityNotFoundException("Conta a pagar de origem nao encontrada no tenant."));
            case "DESPESA" ->
                    despesaRepository.findByIdDespesaAndEmpresaIdAndFilialId(documentoOrigemId, empresaId, filialId)
                            .orElseThrow(() -> new EntityNotFoundException("Despesa de origem nao encontrada no tenant."));
            case "VENDA", "CAIXA_PDV" ->
                    vendaRepository.findByIdVendaAndEmpresaIdAndFilialId(documentoOrigemId, empresaId, filialId)
                            .orElseThrow(() -> new EntityNotFoundException("Venda de origem nao encontrada no tenant."));
            case "MOVIMENTACAO", "MOVIMENTACAO_FINANCEIRA", "TRANSFERENCIA_INTERNA" ->
                    movimentacaoRepository.findByIdMovimentacaoFinanceiraAndEmpresaIdAndFilialId(documentoOrigemId, empresaId, filialId)
                            .orElseThrow(() -> new EntityNotFoundException("Movimentacao de origem nao encontrada no tenant."));
            default -> throw new IllegalArgumentException("Tipo de documento de origem invalido para conciliacao: " + tipo);
        }
    }

    public ConciliacaoResumoResponseDTO consultarConciliacao(
            Long contaFinanceiraId,
            StatusConciliacaoFinanceira statusFiltro,
            LocalDate dataInicio,
            LocalDate dataFim,
            Long empresaId,
            Long filialId) {
        support.requireTenant(empresaId, filialId);
        return consultarConciliacaoEscopo(contaFinanceiraId, statusFiltro, dataInicio, dataFim, empresaId, List.of(filialId));
    }

    public ConciliacaoResumoResponseDTO consultarConciliacaoEscopo(
            Long contaFinanceiraId,
            StatusConciliacaoFinanceira statusFiltro,
            LocalDate dataInicio,
            LocalDate dataFim,
            Long empresaId,
            List<Long> filiaisEscopo) {
        Map<Long, ContaFinanceira> contasPorId = new HashMap<>();
        List<ConciliacaoFinanceiraItem> brutos = new ArrayList<>();
        int sessoesComDiff = 0;
        BigDecimal diffTotalCaixa = BigDecimal.ZERO;

        for (Long fId : filiaisEscopo) {
            for (ContaFinanceira c : contaFinanceiraRepository.findByEmpresaIdAndFilialIdOrderByPadraoDescNomeAsc(empresaId, fId)) {
                contasPorId.put(c.getIdContaFinanceira(), c);
            }
            List<ConciliacaoFinanceiraItem> itensFilial = contaFinanceiraId != null
                    ? conciliacaoRepository.findByEmpresaIdAndFilialIdAndContaFinanceiraIdOrderByDataExtratoDescIdConciliacaoItemDesc(
                            empresaId, fId, contaFinanceiraId)
                    : conciliacaoRepository.findByEmpresaIdAndFilialIdOrderByDataExtratoDescIdConciliacaoItemDesc(
                            empresaId, fId);
            brutos.addAll(itensFilial);

            for (CaixaSessao cs : caixaSessaoRepository.findTop20ByEmpresaIdAndFilialIdOrderByAbertoEmDesc(empresaId, fId)) {
                if (cs.getDiferencaFechamento() != null && cs.getDiferencaFechamento().compareTo(BigDecimal.ZERO) != 0) {
                    sessoesComDiff++;
                    diffTotalCaixa = diffTotalCaixa.add(cs.getDiferencaFechamento());
                }
            }
        }

        List<ConciliacaoItemResponseDTO> filtrados = new ArrayList<>();
        long exatos = 0L;
        long manuais = 0L;
        long pendentes = 0L;
        long divergentes = 0L;
        long duplicidades = 0L;
        BigDecimal valorDivergente = BigDecimal.ZERO;

        for (ConciliacaoFinanceiraItem it : brutos) {
            if (statusFiltro != null && it.getStatusConciliacao() != statusFiltro) {
                continue;
            }
            if (dataInicio != null && it.getDataExtrato().isBefore(dataInicio)) {
                continue;
            }
            if (dataFim != null && it.getDataExtrato().isAfter(dataFim)) {
                continue;
            }
            switch (it.getStatusConciliacao()) {
                case CONCILIADO_EXATO -> exatos++;
                case CONCILIADO_MANUAL -> manuais++;
                case PENDENTE -> {
                    pendentes++;
                    valorDivergente = valorDivergente.add(support.nvl(it.getDiferencaValor()).abs());
                }
                case DIVERGENTE -> {
                    divergentes++;
                    valorDivergente = valorDivergente.add(support.nvl(it.getDiferencaValor()).abs());
                }
                case DUPLICIDADE_SUSPEITA -> {
                    duplicidades++;
                    valorDivergente = valorDivergente.add(support.nvl(it.getValorExtrato()).abs());
                }
                default -> {
                }
            }
            filtrados.add(support.toConciliacaoItemResponse(it, contasPorId));
        }

        return new ConciliacaoResumoResponseDTO(
                filtrados.size(),
                exatos,
                manuais,
                pendentes,
                divergentes,
                duplicidades,
                support.scale2(valorDivergente),
                sessoesComDiff,
                support.scale2(diffTotalCaixa),
                filtrados);
    }

    private List<ImportacaoExtratoRequestDTO.LinhaExtratoManualDTO> parseOfx(String ofx) {
        List<ImportacaoExtratoRequestDTO.LinhaExtratoManualDTO> list = new ArrayList<>();
        Matcher matcher = OFX_TRN_PATTERN.matcher(ofx);
        while (matcher.find()) {
            String block = matcher.group(1);
            String trnAmt = extractOfxTag(block, "TRNAMT");
            String dtPosted = extractOfxTag(block, "DTPOSTED");
            String fitId = extractOfxTag(block, "FITID");
            String memo = extractOfxTag(block, "MEMO");
            if (memo == null || memo.isBlank()) {
                memo = extractOfxTag(block, "NAME");
            }
            if (trnAmt == null || trnAmt.isBlank()) {
                continue;
            }
            BigDecimal rawAmt = new BigDecimal(trnAmt.trim().replace(',', '.'));
            LocalDate date = LocalDate.now();
            if (dtPosted != null && dtPosted.trim().length() >= 8) {
                String ymd = dtPosted.trim().substring(0, 8);
                date = LocalDate.parse(ymd, DateTimeFormatter.BASIC_ISO_DATE);
            }
            String natureza = rawAmt.signum() < 0 ? "DEBITO" : "CREDITO";
            list.add(new ImportacaoExtratoRequestDTO.LinhaExtratoManualDTO(
                    fitId,
                    date,
                    memo != null ? memo : "Lancamento OFX",
                    rawAmt.abs(),
                    natureza));
        }
        return list;
    }

    private String extractOfxTag(String block, String tag) {
        Pattern p = Pattern.compile("<" + tag + ">([^<\\r\\n]+)", Pattern.CASE_INSENSITIVE);
        Matcher m = p.matcher(block);
        return m.find() ? m.group(1).trim() : null;
    }

    private List<ImportacaoExtratoRequestDTO.LinhaExtratoManualDTO> parseCsvExtrato(String csv) {
        List<ImportacaoExtratoRequestDTO.LinhaExtratoManualDTO> list = new ArrayList<>();
        String[] lines = csv.split("\\r?\\n");
        for (String line : lines) {
            String trimmed = line.trim();
            if (trimmed.isEmpty() || trimmed.startsWith("#") || trimmed.toLowerCase(Locale.ROOT).startsWith("data;")) {
                continue;
            }
            String[] parts = trimmed.split(";");
            if (parts.length < 3) {
                continue;
            }
            LocalDate data = LocalDate.parse(parts[0].trim());
            String desc = parts[1].trim();
            BigDecimal valor = new BigDecimal(parts[2].trim().replace(',', '.'));
            String natureza = parts.length >= 4 && !parts[3].isBlank()
                    ? parts[3].trim().toUpperCase(Locale.ROOT)
                    : (valor.signum() < 0 ? "DEBITO" : "CREDITO");
            String idExt = parts.length >= 5 ? parts[4].trim() : null;
            list.add(new ImportacaoExtratoRequestDTO.LinhaExtratoManualDTO(
                    idExt,
                    data,
                    desc,
                    valor.abs(),
                    natureza));
        }
        return list;
    }
}
