package com.apexgestor.pagamentos.tef;

import com.apexgestor.pagamentos.config.PagamentosTenantSupport;
import com.apexgestor.pagamentos.tef.TefDtos.CancelarTefRequest;
import com.apexgestor.pagamentos.tef.TefDtos.ConfirmarTefRequest;
import com.apexgestor.pagamentos.tef.TefDtos.IniciarTefRequest;
import com.apexgestor.pagamentos.tef.TefDtos.TefComprovantesResponse;
import com.apexgestor.pagamentos.tef.TefDtos.TefConciliacaoResponse;
import com.apexgestor.pagamentos.tef.TefDtos.TefTransacaoResponse;
import com.apexgestor.shared.pagination.PageResponse;
import jakarta.persistence.EntityNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TefTransacaoService {

    private final TefTransacaoRepository repository;
    private final TefProviderRegistry providerRegistry;
    private final PagamentosTenantSupport tenantSupport;

    public TefTransacaoService(
            TefTransacaoRepository repository,
            TefProviderRegistry providerRegistry,
            PagamentosTenantSupport tenantSupport) {
        this.repository = repository;
        this.providerRegistry = providerRegistry;
        this.tenantSupport = tenantSupport;
    }

    /**
     * Etapa 1 (strict separation): registra a tentativa PENDENTE antes do envio ao Pinpad.
     */
    @Transactional
    public TefTransacaoResponse iniciarTentativa(
            IniciarTefRequest request,
            Long empresaId,
            Long filialId,
            String userLogin,
            HttpServletRequest httpRequest) {
        String idemp = request.idempotencyKey().trim();
        Optional<TefTransacao> existing = repository.findByIdempotencyKeyAndEmpresaIdAndFilialId(idemp, empresaId, filialId);
        if (existing.isPresent()) {
            return TefTransacaoResponse.from(existing.get());
        }

        int parcelas = request.parcelas() != null ? request.parcelas() : 1;
        TefTipoParcelamento tipoParcelamento = request.tipoParcelamento() != null
                ? request.tipoParcelamento()
                : (parcelas > 1 ? TefTipoParcelamento.PARCELADO_LOJA : TefTipoParcelamento.A_VISTA);
        if (request.modalidade() == TefModalidade.DEBITO && parcelas > 1) {
            throw new IllegalArgumentException("Transacao TEF debito nao permite parcelamento.");
        }
        if (parcelas == 1 && tipoParcelamento != TefTipoParcelamento.A_VISTA) {
            throw new IllegalArgumentException("Parcelamento exige numero de parcelas maior que 1.");
        }

        TefProviderPort provider = providerRegistry.resolve(request.provedor());

        TefTransacao tx = new TefTransacao();
        tx.setEmpresaId(empresaId);
        tx.setFilialId(filialId);
        tx.setVendaId(request.vendaId());
        tx.setCaixaSessaoId(request.caixaSessaoId());
        tx.setTerminalCodigo(request.terminalCodigo());
        tx.setProvedor(provider.getProviderCode().toUpperCase(Locale.ROOT));
        tx.setIdempotencyKey(idemp);
        tx.setModalidade(request.modalidade());
        tx.setTipoParcelamento(tipoParcelamento);
        tx.setParcelas(parcelas);
        tx.setValor(request.valor().setScale(2, RoundingMode.HALF_UP));
        tx.setValorEstornado(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
        tx.setStatus(TefStatus.PENDENTE);
        tx.setIniciadoPor(userLogin);

        TefTransacao saved = repository.save(tx);
        tenantSupport.audit(
                "TEF_TENTATIVA_INICIADA",
                "TefTransacao",
                saved.getIdTefTransacao(),
                null,
                "status=PENDENTE;modalidade=" + saved.getModalidade() + ";valor=" + saved.getValor(),
                httpRequest,
                "Inicio de tentativa TEF antes da captura no Pinpad.");
        return TefTransacaoResponse.from(saved);
    }

    /**
     * Etapa 2: processa autorizacao/negacao/pendencia de comunicacao de uma tentativa PENDENTE.
     */
    @Transactional
    public TefTransacaoResponse autorizar(
            Long id,
            ConfirmarTefRequest request,
            Long empresaId,
            Long filialId,
            HttpServletRequest httpRequest) {
        TefTransacao tx = findScoped(id, empresaId, filialId);
        if (tx.getStatus() == TefStatus.AUTORIZADA) {
            return TefTransacaoResponse.from(tx);
        }
        if (tx.getStatus() != TefStatus.PENDENTE) {
            throw new IllegalStateException("Apenas tentativas TEF PENDENTE podem ser autorizadas. Status atual: " + tx.getStatus());
        }

        TefProviderPort provider = providerRegistry.resolve(tx.getProvedor());
        TefProviderPort.AutorizarResult result = provider.autorizar(new TefProviderPort.AutorizarCommand(
                tx,
                request != null ? request.nsuHost() : null,
                request != null ? request.nsuSitef() : null,
                request != null ? request.codigoAutorizacao() : null,
                request != null ? request.bandeira() : null,
                request != null ? request.redeAdquirente() : null,
                request != null ? request.ultimosDigitosCartao() : null,
                request != null && Boolean.TRUE.equals(request.simularNegacao()),
                request != null && Boolean.TRUE.equals(request.simularFalhaComunicacao()),
                request != null ? request.motivoNegacao() : null));

        aplicarResultadoAutorizacao(tx, result);
        TefTransacao saved = repository.save(tx);
        tenantSupport.audit(
                "TEF_AUTORIZACAO_PROCESSADA",
                "TefTransacao",
                saved.getIdTefTransacao(),
                TefStatus.PENDENTE.name(),
                "status=" + saved.getStatus() + ";nsuSitef=" + saved.getNsuSitef() + ";pendencia=" + saved.isPendenciaComunicacao(),
                httpRequest,
                "Processamento de autorizacao TEF.");
        return TefTransacaoResponse.from(saved);
    }

    @Transactional
    public TefTransacaoResponse recuperarPendencia(
            Long id, Long empresaId, Long filialId, HttpServletRequest httpRequest) {
        TefTransacao tx = findScoped(id, empresaId, filialId);
        if (tx.getStatus() != TefStatus.PENDENTE || !tx.isPendenciaComunicacao()) {
            throw new IllegalStateException("Transacao TEF nao possui pendencia de comunicacao para recuperar.");
        }
        TefProviderPort provider = providerRegistry.resolve(tx.getProvedor());
        TefProviderPort.AutorizarResult result = provider.consultarPendencia(tx);
        tx.setTentativasRecuperacao(tx.getTentativasRecuperacao() + 1);
        aplicarResultadoAutorizacao(tx, result);
        TefTransacao saved = repository.save(tx);
        tenantSupport.audit(
                "TEF_PENDENCIA_RECUPERADA",
                "TefTransacao",
                saved.getIdTefTransacao(),
                "PENDENTE_COM_FALHA",
                "status=" + saved.getStatus() + ";tentativas=" + saved.getTentativasRecuperacao(),
                httpRequest,
                "Recuperacao de comunicacao TEF interrompida.");
        return TefTransacaoResponse.from(saved);
    }

    @Transactional
    public TefTransacaoResponse cancelar(
            Long id,
            CancelarTefRequest request,
            Long empresaId,
            Long filialId,
            HttpServletRequest httpRequest) {
        TefTransacao tx = findScoped(id, empresaId, filialId);
        if (tx.getStatus() == TefStatus.CANCELADA) {
            return TefTransacaoResponse.from(tx);
        }
        if (tx.getStatus() != TefStatus.AUTORIZADA && tx.getStatus() != TefStatus.ESTORNADA) {
            throw new IllegalStateException("Somente transacoes TEF autorizadas podem ser canceladas/estornadas.");
        }

        BigDecimal saldoDisponivel = tx.getValor().subtract(tx.getValorEstornado());
        BigDecimal valorCancelar = (request != null && request.valorEstorno() != null)
                ? request.valorEstorno().setScale(2, RoundingMode.HALF_UP)
                : saldoDisponivel;
        if (valorCancelar.signum() <= 0 || valorCancelar.compareTo(saldoDisponivel) > 0) {
            throw new IllegalArgumentException(
                    "Valor de estorno TEF (" + valorCancelar + ") invalido para saldo disponivel (" + saldoDisponivel + ").");
        }

        TefProviderPort provider = providerRegistry.resolve(tx.getProvedor());
        TefProviderPort.CancelarResult result = provider.cancelar(
                new TefProviderPort.CancelarCommand(tx, valorCancelar, request != null ? request.motivo() : null));

        String previous = tx.getStatus().name();
        BigDecimal novoEstornado = tx.getValorEstornado().add(valorCancelar).setScale(2, RoundingMode.HALF_UP);
        tx.setValorEstornado(novoEstornado);
        tx.setStatus(novoEstornado.compareTo(tx.getValor()) >= 0 ? TefStatus.CANCELADA : result.statusResultante());
        tx.setCodigoRetorno(result.codigoRetorno());
        tx.setMensagemRetorno(result.mensagemRetorno());
        tx.setCanceladoEm(LocalDateTime.now());
        if (result.comprovanteCancelamento() != null) {
            String est = tx.getComprovanteEstabelecimento() == null ? "" : tx.getComprovanteEstabelecimento() + "\n---\n";
            tx.setComprovanteEstabelecimento(est + result.comprovanteCancelamento());
        }

        TefTransacao saved = repository.save(tx);
        tenantSupport.audit(
                "TEF_CANCELAMENTO",
                "TefTransacao",
                saved.getIdTefTransacao(),
                previous,
                "status=" + saved.getStatus() + ";valorEstornado=" + saved.getValorEstornado(),
                httpRequest,
                "Cancelamento/estorno TEF.");
        return TefTransacaoResponse.from(saved);
    }

    @Transactional
    public TefComprovantesResponse reimprimirComprovantes(
            Long id, Long empresaId, Long filialId, HttpServletRequest httpRequest) {
        TefTransacao tx = findScoped(id, empresaId, filialId);
        if (tx.getStatus() != TefStatus.AUTORIZADA
                && tx.getStatus() != TefStatus.CANCELADA
                && tx.getStatus() != TefStatus.ESTORNADA) {
            throw new IllegalStateException("Transacao TEF nao possui comprovante disponivel no status " + tx.getStatus());
        }
        tx.setReimpressoes(tx.getReimpressoes() + 1);
        TefTransacao saved = repository.save(tx);
        tenantSupport.audit(
                "TEF_COMPROVANTE_REIMPRESSO",
                "TefTransacao",
                saved.getIdTefTransacao(),
                null,
                "reimpressoes=" + saved.getReimpressoes(),
                httpRequest,
                "Reimpressao de comprovante TEF cliente/estabelecimento.");
        return new TefComprovantesResponse(
                saved.getIdTefTransacao(),
                saved.getStatus(),
                saved.getNsuSitef(),
                saved.getNsuHost(),
                saved.getCodigoAutorizacao(),
                saved.getBandeira(),
                saved.getReimpressoes(),
                saved.getComprovanteCliente(),
                saved.getComprovanteEstabelecimento());
    }

    @Transactional(readOnly = true)
    public TefTransacaoResponse consultar(Long id, Long empresaId, Long filialId) {
        return TefTransacaoResponse.from(findScoped(id, empresaId, filialId));
    }

    @Transactional(readOnly = true)
    public PageResponse<TefTransacaoResponse> listar(
            TefStatus status, Long empresaId, Long filialId, Pageable pageable) {
        Page<TefTransacao> page = status == null
                ? repository.findByEmpresaIdAndFilialId(empresaId, filialId, pageable)
                : repository.findByEmpresaIdAndFilialIdAndStatus(empresaId, filialId, status, pageable);
        return PageResponse.from(page, TefTransacaoResponse::from);
    }

    @Transactional(readOnly = true)
    public List<TefTransacaoResponse> listarPendenciasComunicacao(Long empresaId, Long filialId) {
        return repository.findByEmpresaIdAndFilialIdAndPendenciaComunicacaoTrue(empresaId, filialId)
                .stream()
                .map(TefTransacaoResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public TefConciliacaoResponse relatorioConciliacao(
            LocalDateTime inicio, LocalDateTime fim, Long empresaId, Long filialId) {
        LocalDateTime start = inicio != null ? inicio : LocalDateTime.now().minusDays(30);
        LocalDateTime end = fim != null ? fim : LocalDateTime.now().plusMinutes(1);
        List<TefTransacao> list = repository.findByEmpresaIdAndFilialIdAndIniciadoEmBetween(
                empresaId, filialId, start, end);

        long pendentes = 0;
        long autorizadas = 0;
        long negadas = 0;
        long canceladasEstornadas = 0;
        long pendenciasComunicacao = 0;
        BigDecimal brutoAutorizado = BigDecimal.ZERO;
        BigDecimal totalEstornado = BigDecimal.ZERO;
        Map<String, BigDecimal> porBandeira = new LinkedHashMap<>();

        for (TefTransacao tx : list) {
            if (tx.isPendenciaComunicacao()) {
                pendenciasComunicacao++;
            }
            switch (tx.getStatus()) {
                case PENDENTE -> pendentes++;
                case AUTORIZADA -> {
                    autorizadas++;
                    brutoAutorizado = brutoAutorizado.add(tx.getValor());
                    String b = tx.getBandeira() != null ? tx.getBandeira() : "OUTRAS";
                    porBandeira.merge(b, tx.getValor(), BigDecimal::add);
                }
                case NEGADA -> negadas++;
                case CANCELADA, ESTORNADA -> {
                    canceladasEstornadas++;
                    brutoAutorizado = brutoAutorizado.add(tx.getValor());
                    totalEstornado = totalEstornado.add(tx.getValorEstornado());
                }
            }
        }

        return new TefConciliacaoResponse(
                empresaId,
                filialId,
                start,
                end,
                list.size(),
                pendentes,
                autorizadas,
                negadas,
                canceladasEstornadas,
                pendenciasComunicacao,
                brutoAutorizado.setScale(2, RoundingMode.HALF_UP),
                totalEstornado.setScale(2, RoundingMode.HALF_UP),
                brutoAutorizado.subtract(totalEstornado).setScale(2, RoundingMode.HALF_UP),
                porBandeira);
    }

    private void aplicarResultadoAutorizacao(TefTransacao tx, TefProviderPort.AutorizarResult result) {
        tx.setStatus(result.status());
        tx.setPendenciaComunicacao(result.pendenciaComunicacao());
        tx.setNsuHost(result.nsuHost());
        tx.setNsuSitef(result.nsuSitef());
        tx.setBandeira(result.bandeira());
        tx.setCodigoAutorizacao(result.codigoAutorizacao());
        tx.setRedeAdquirente(result.redeAdquirente());
        tx.setUltimosDigitosCartao(result.ultimosDigitosCartao());
        tx.setCodigoRetorno(result.codigoRetorno());
        tx.setMensagemRetorno(result.mensagemRetorno());
        tx.setComprovanteCliente(result.comprovanteCliente());
        tx.setComprovanteEstabelecimento(result.comprovanteEstabelecimento());
        if (result.status() == TefStatus.AUTORIZADA) {
            if (tx.getNsuSitef() == null || tx.getCodigoAutorizacao() == null) {
                throw new IllegalStateException("Autorizacao TEF exige NSU e codigo de autorizacao validos.");
            }
            tx.setAutorizadoEm(LocalDateTime.now());
        }
    }

    private TefTransacao findScoped(Long id, Long empresaId, Long filialId) {
        return repository.findByIdTefTransacaoAndEmpresaIdAndFilialId(id, empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Transacao TEF nao encontrada."));
    }
}
