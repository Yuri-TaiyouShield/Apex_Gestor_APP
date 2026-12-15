package Service;

import Model.EstoqueMovimentacao;
import Model.Produto;
import Model.TipoMovimentacaoEstoque;
import Repository.EstoqueMovimentacaoRepository;
import Repository.FilialRepository;
import Repository.ProdutoRepository;
import com.apexgestor.estoque.UnidadeMedidaConversaoService;
import jakarta.persistence.EntityNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class EstoqueMovimentacaoService {

    private static final int MOTIVO_MIN_LENGTH = 5;

    private final EstoqueMovimentacaoRepository estoqueMovimentacaoRepository;
    private final ProdutoRepository produtoRepository;
    private final AuditTrailService auditTrailService;
    private final UnidadeMedidaConversaoService unidadeMedidaConversaoService;
    private final FilialRepository filialRepository;
    private final FilialAccessGuardService filialAccessGuardService;

    public EstoqueMovimentacaoService(
            EstoqueMovimentacaoRepository estoqueMovimentacaoRepository,
            ProdutoRepository produtoRepository,
            AuditTrailService auditTrailService,
            ObjectProvider<UnidadeMedidaConversaoService> unidadeMedidaConversaoProvider) {
        this(estoqueMovimentacaoRepository, produtoRepository, auditTrailService,
                unidadeMedidaConversaoProvider, null, null);
    }

    @Autowired
    public EstoqueMovimentacaoService(
            EstoqueMovimentacaoRepository estoqueMovimentacaoRepository,
            ProdutoRepository produtoRepository,
            AuditTrailService auditTrailService,
            ObjectProvider<UnidadeMedidaConversaoService> unidadeMedidaConversaoProvider,
            ObjectProvider<FilialRepository> filialRepositoryProvider,
            ObjectProvider<FilialAccessGuardService> filialAccessGuardProvider) {
        this.estoqueMovimentacaoRepository = estoqueMovimentacaoRepository;
        this.produtoRepository = produtoRepository;
        this.auditTrailService = auditTrailService;
        this.unidadeMedidaConversaoService = unidadeMedidaConversaoProvider == null
                ? null : unidadeMedidaConversaoProvider.getIfAvailable();
        this.filialRepository = filialRepositoryProvider == null
                ? null : filialRepositoryProvider.getIfAvailable();
        this.filialAccessGuardService = filialAccessGuardProvider == null
                ? null : filialAccessGuardProvider.getIfAvailable();
    }

    public List<EstoqueMovimentacao> listarPorProduto(Long produtoId) {
        return estoqueMovimentacaoRepository.findByProdutoIdProdutoOrderByCriadoEmDesc(produtoId);
    }

    public List<EstoqueMovimentacao> listarPorProduto(Long produtoId, Long empresaId, Long filialId) {
        return estoqueMovimentacaoRepository.findByProdutoIdProdutoAndEmpresaIdAndFilialIdOrderByCriadoEmDesc(
                produtoId,
                empresaId,
                filialId);
    }

    @Transactional
    public EstoqueMovimentacao aplicar(
            Long produtoId,
            TipoMovimentacaoEstoque tipo,
            BigDecimal quantidade,
            BigDecimal saldoContado,
            String referenciaTipo,
            Long referenciaId,
            String motivo,
            Long empresaId,
            Long filialId,
            Long usuarioId) {
        return aplicar(produtoId, tipo, quantidade, saldoContado, null, null,
                referenciaTipo, referenciaId, motivo, empresaId, filialId, usuarioId);
    }

    @Transactional
    public EstoqueMovimentacao aplicar(
            Long produtoId,
            TipoMovimentacaoEstoque tipo,
            BigDecimal quantidade,
            BigDecimal saldoContado,
            String unidadeMovimentacao,
            BigDecimal fatorConversaoExplicito,
            String referenciaTipo,
            Long referenciaId,
            String motivo,
            Long empresaId,
            Long filialId,
            Long usuarioId) {
        return aplicar(produtoId, tipo, quantidade, saldoContado, unidadeMovimentacao, fatorConversaoExplicito,
                referenciaTipo, referenciaId, motivo, empresaId, filialId, usuarioId, null, null, null);
    }

    @Transactional
    public EstoqueMovimentacao aplicar(
            Long produtoId,
            TipoMovimentacaoEstoque tipo,
            BigDecimal quantidade,
            BigDecimal saldoContado,
            String unidadeMovimentacao,
            BigDecimal fatorConversaoExplicito,
            String referenciaTipo,
            Long referenciaId,
            String motivo,
            Long empresaId,
            Long filialId,
            Long usuarioId,
            Long filialDestinoId,
            Long produtoDestinoId,
            HttpServletRequest request) {
        if (tipo == null) {
            throw new IllegalArgumentException("Tipo de movimentacao e obrigatorio.");
        }
        if (tipo == TipoMovimentacaoEstoque.TRANSFERENCIA_ENTRADA
                || tipo == TipoMovimentacaoEstoque.ESTORNO_MOVIMENTACAO) {
            throw new IllegalArgumentException("Tipo de movimentacao reservado para operacao automatica do sistema.");
        }
        String motivoNormalizado = motivo;
        if (tipo == TipoMovimentacaoEstoque.PERDA || tipo == TipoMovimentacaoEstoque.AVARIA) {
            motivoNormalizado = validarMotivoObrigatorio(
                    motivo, "Motivo e obrigatorio (minimo 5 caracteres) para movimentacoes de perda ou avaria.");
        }
        if (tipo == TipoMovimentacaoEstoque.TRANSFERENCIA) {
            return aplicarTransferencia(
                    produtoId, quantidade, unidadeMovimentacao, fatorConversaoExplicito,
                    referenciaTipo, referenciaId, motivoNormalizado,
                    empresaId, filialId, filialDestinoId, produtoDestinoId, usuarioId, request);
        }

        Produto produto = lockProdutoNoEscopo(produtoId, empresaId, filialId);
        ConversaoAplicada conv = resolverQuantidadeBase(
                tipo, quantidade, saldoContado, unidadeMovimentacao, fatorConversaoExplicito, empresaId, filialId, produto);

        BigDecimal saldoAnterior = nvl4(produto.getQuantidadeEstoque());
        BigDecimal saldoPosterior = calcularSaldoPosterior(tipo, conv.qtdBase(), saldoContado, saldoAnterior)
                .setScale(4, RoundingMode.HALF_UP);

        if (saldoPosterior.signum() < 0) {
            throw new IllegalArgumentException("Movimentacao deixaria o estoque negativo");
        }

        produto.setQuantidadeEstoque(saldoPosterior);
        produtoRepository.save(produto);

        BigDecimal qtdMov = saldoPosterior.subtract(saldoAnterior).abs().setScale(4, RoundingMode.HALF_UP);
        EstoqueMovimentacao salva = persistirMovimentacaoComCustoAtual(
                produto, tipo, qtdMov, saldoAnterior, saldoPosterior,
                referenciaTipo, referenciaId, motivoNormalizado, usuarioId,
                empresaId, filialId, conv.unidadeEfetiva(), conv.fatorAplicado(),
                null, null, null);

        auditTrailService.registrarSistema(
                "ESTOQUE_" + tipo.name(),
                "Produto",
                produto.getIdProduto(),
                "saldo=" + saldoAnterior,
                "saldo=" + saldoPosterior + ";movimentacao=" + salva.getIdMovimentacao(),
                empresaId,
                filialId);
        return salva;
    }

    @Transactional
    public EstoqueMovimentacao estornar(
            Long idMovimentacao,
            String motivo,
            Long empresaId,
            Long filialId,
            Long usuarioId) {
        return estornar(idMovimentacao, motivo, empresaId, filialId, usuarioId, null);
    }

    @Transactional
    public EstoqueMovimentacao estornar(
            Long idMovimentacao,
            String motivo,
            Long empresaId,
            Long filialId,
            Long usuarioId,
            HttpServletRequest request) {
        String motivoNormalizado = validarMotivoObrigatorio(
                motivo, "Motivo do estorno e obrigatorio (minimo 5 caracteres).");

        EstoqueMovimentacaoRepository.EstoqueMovimentacaoLinkProjection preview = estoqueMovimentacaoRepository
                .findProjectedByIdMovimentacaoAndEmpresaIdAndFilialId(idMovimentacao, empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Movimentacao de estoque nao encontrada no escopo da empresa/filial."));

        if (preview.getMovimentacaoRelacionadaId() != null
                && (preview.getTipo() == TipoMovimentacaoEstoque.TRANSFERENCIA
                        || preview.getTipo() == TipoMovimentacaoEstoque.TRANSFERENCIA_ENTRADA)) {
            return estornarTransferencia(
                    preview.getIdMovimentacao(),
                    preview.getMovimentacaoRelacionadaId(),
                    motivoNormalizado,
                    empresaId,
                    filialId,
                    usuarioId,
                    request);
        }

        EstoqueMovimentacao orig = estoqueMovimentacaoRepository
                .findWithLockByIdMovimentacaoAndEmpresaIdAndFilialId(idMovimentacao, empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Movimentacao de estoque nao encontrada no escopo da empresa/filial."));

        validarElegibilidadeEstorno(orig);

        Produto produto = lockProdutoNoEscopo(orig.getProduto().getIdProduto(), empresaId, filialId);
        BigDecimal qtd = nvl4(orig.getQuantidade());
        BigDecimal saldoAnterior = nvl4(produto.getQuantidadeEstoque());
        boolean eraCredito = isMovimentacaoCredito(orig);
        BigDecimal saldoPosterior = (eraCredito ? saldoAnterior.subtract(qtd) : saldoAnterior.add(qtd))
                .setScale(4, RoundingMode.HALF_UP);

        if (saldoPosterior.signum() < 0) {
            throw new IllegalArgumentException("Saldo insuficiente para estornar a movimentacao de estoque.");
        }

        produto.setQuantidadeEstoque(saldoPosterior);
        produtoRepository.save(produto);

        LocalDateTime agora = LocalDateTime.now();
        orig.setEstornada(true);
        orig.setEstornadaEm(agora);
        orig.setEstornadaPorUsuarioId(usuarioId);
        estoqueMovimentacaoRepository.save(orig);

        EstoqueMovimentacao estorno = persistirMovimentacaoComCustoAtual(
                produto,
                TipoMovimentacaoEstoque.ESTORNO_MOVIMENTACAO,
                qtd,
                saldoAnterior,
                saldoPosterior,
                "EstornoMovimentacao",
                orig.getIdMovimentacao(),
                motivoNormalizado,
                usuarioId,
                empresaId,
                filialId,
                orig.getUnidadeMovimentacao() != null ? orig.getUnidadeMovimentacao() : produto.getUnidadeMedida(),
                orig.getFatorConversao(),
                orig.getFilialDestinoId(),
                orig.getProdutoDestinoId(),
                orig.getIdMovimentacao());

        auditTrailService.registrarSistema(
                "ESTOQUE_ESTORNO",
                "Produto",
                produto.getIdProduto(),
                "saldo=" + saldoAnterior + ";origemMov=" + orig.getIdMovimentacao(),
                "saldo=" + saldoPosterior + ";estornoMov=" + estorno.getIdMovimentacao(),
                empresaId,
                filialId);
        return estorno;
    }

    private EstoqueMovimentacao aplicarTransferencia(
            Long produtoId,
            BigDecimal quantidade,
            String unidadeMovimentacao,
            BigDecimal fatorConversaoExplicito,
            String referenciaTipo,
            Long referenciaId,
            String motivo,
            Long empresaId,
            Long filialOrigemId,
            Long filialDestinoId,
            Long produtoDestinoId,
            Long usuarioId,
            HttpServletRequest request) {
        if (filialDestinoId == null) {
            throw new IllegalArgumentException("Filial de destino e obrigatoria para transferencia.");
        }
        if (Objects.equals(filialOrigemId, filialDestinoId)) {
            throw new IllegalArgumentException("Filial de destino deve ser diferente da filial de origem.");
        }
        validarFilialDestino(empresaId, filialOrigemId, filialDestinoId, request);

        Long destId = resolverProdutoDestinoId(produtoId, empresaId, filialOrigemId, filialDestinoId, produtoDestinoId);
        if (Objects.equals(produtoId, destId)) {
            throw new IllegalArgumentException("Produto de destino deve ser diferente do produto de origem.");
        }

        // Adquire PESSIMISTIC_WRITE em ordem estritamente crescente de idProduto para eliminar deadlock AB-BA.
        ParProdutosLocked par = lockParProdutosOrdenado(produtoId, filialOrigemId, destId, filialDestinoId, empresaId);
        Produto origem = par.origem();
        Produto destino = par.destino();

        ConversaoAplicada conv = resolverQuantidadeBase(
                TipoMovimentacaoEstoque.TRANSFERENCIA,
                quantidade,
                null,
                unidadeMovimentacao,
                fatorConversaoExplicito,
                empresaId,
                filialOrigemId,
                origem);
        if (unidadeMedidaConversaoService != null) {
            unidadeMedidaConversaoService.validarQuantidadeParaProduto(
                    empresaId, filialDestinoId, destino, destino.getUnidadeMedida(), conv.qtdBase());
        }

        BigDecimal qtdBase = conv.qtdBase();
        BigDecimal saldoAntOrig = nvl4(origem.getQuantidadeEstoque());
        BigDecimal saldoPostOrig = saldoAntOrig.subtract(qtdBase).setScale(4, RoundingMode.HALF_UP);
        if (saldoPostOrig.signum() < 0) {
            throw new IllegalArgumentException("Movimentacao deixaria o estoque negativo");
        }

        BigDecimal saldoAntDest = nvl4(destino.getQuantidadeEstoque());
        BigDecimal saldoPostDest = saldoAntDest.add(qtdBase).setScale(4, RoundingMode.HALF_UP);

        BigDecimal custoOrig = origem.getCusto() == null
                ? BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP)
                : origem.getCusto().setScale(4, RoundingMode.HALF_UP);
        BigDecimal custoDestAnt = destino.getCusto() == null
                ? BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP)
                : destino.getCusto().setScale(4, RoundingMode.HALF_UP);
        BigDecimal custoDestPost = calcularCustoMedioPosTransferencia(saldoAntDest, saldoPostDest, custoDestAnt, custoOrig);

        origem.setQuantidadeEstoque(saldoPostOrig);
        destino.setQuantidadeEstoque(saldoPostDest);
        destino.setCusto(custoDestPost);
        produtoRepository.save(origem);
        produtoRepository.save(destino);

        BigDecimal valorTotalCusto = custoOrig.multiply(qtdBase).setScale(2, RoundingMode.HALF_UP);
        EstoqueMovimentacao legSaida = registrar(
                origem,
                TipoMovimentacaoEstoque.TRANSFERENCIA,
                qtdBase,
                saldoAntOrig,
                saldoPostOrig,
                referenciaTipo,
                referenciaId,
                motivo,
                usuarioId,
                custoOrig,
                custoOrig,
                custoOrig,
                valorTotalCusto,
                conv.unidadeEfetiva(),
                conv.fatorAplicado());
        legSaida.setEmpresaId(empresaId);
        legSaida.setFilialId(filialOrigemId);
        legSaida.setFilialDestinoId(filialDestinoId);
        legSaida.setProdutoDestinoId(destino.getIdProduto());
        legSaida = estoqueMovimentacaoRepository.save(legSaida);

        EstoqueMovimentacao legEntrada = registrar(
                destino,
                TipoMovimentacaoEstoque.TRANSFERENCIA_ENTRADA,
                qtdBase,
                saldoAntDest,
                saldoPostDest,
                "TransferenciaEstoque",
                legSaida.getIdMovimentacao(),
                motivo,
                usuarioId,
                custoOrig,
                custoDestAnt,
                custoDestPost,
                valorTotalCusto,
                destino.getUnidadeMedida() != null ? destino.getUnidadeMedida() : conv.unidadeEfetiva(),
                BigDecimal.ONE.setScale(6, RoundingMode.HALF_UP));
        legEntrada.setEmpresaId(empresaId);
        legEntrada.setFilialId(filialDestinoId);
        legEntrada.setFilialDestinoId(filialOrigemId);
        legEntrada.setProdutoDestinoId(origem.getIdProduto());
        legEntrada.setMovimentacaoRelacionadaId(legSaida.getIdMovimentacao());
        legEntrada = estoqueMovimentacaoRepository.save(legEntrada);

        legSaida.setMovimentacaoRelacionadaId(legEntrada.getIdMovimentacao());
        legSaida = estoqueMovimentacaoRepository.save(legSaida);

        auditTrailService.registrarSistema(
                "ESTOQUE_TRANSFERENCIA",
                "Produto",
                origem.getIdProduto(),
                "saldo=" + saldoAntOrig,
                "saldo=" + saldoPostOrig + ";movimentacao=" + legSaida.getIdMovimentacao() + ";filialDestino=" + filialDestinoId,
                empresaId,
                filialOrigemId);
        auditTrailService.registrarSistema(
                "ESTOQUE_TRANSFERENCIA_ENTRADA",
                "Produto",
                destino.getIdProduto(),
                "saldo=" + saldoAntDest + ";custo=" + custoDestAnt,
                "saldo=" + saldoPostDest + ";custo=" + custoDestPost + ";movimentacao=" + legEntrada.getIdMovimentacao(),
                empresaId,
                filialDestinoId);
        return legSaida;
    }

    private EstoqueMovimentacao estornarTransferencia(
            Long id1,
            Long id2,
            String motivoNormalizado,
            Long empresaId,
            Long filialSolicitanteId,
            Long usuarioId,
            HttpServletRequest request) {
        long minMovId = Math.min(id1, id2);
        long maxMovId = Math.max(id1, id2);

        EstoqueMovimentacao firstLocked = estoqueMovimentacaoRepository
                .findWithLockByIdMovimentacaoAndEmpresaId(minMovId, empresaId)
                .orElseThrow(() -> new EntityNotFoundException("Movimentacao de transferencia nao encontrada."));
        EstoqueMovimentacao secondLocked = estoqueMovimentacaoRepository
                .findWithLockByIdMovimentacaoAndEmpresaId(maxMovId, empresaId)
                .orElseThrow(() -> new EntityNotFoundException("Movimentacao pareada de transferencia nao encontrada."));

        EstoqueMovimentacao orig = Objects.equals(firstLocked.getIdMovimentacao(), id1) ? firstLocked : secondLocked;
        EstoqueMovimentacao paired = Objects.equals(firstLocked.getIdMovimentacao(), id2) ? firstLocked : secondLocked;

        validarElegibilidadeEstorno(orig);
        if (paired.isEstornada()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Movimentacao pareada da transferencia ja foi estornada.");
        }
        if (!Objects.equals(orig.getFilialId(), filialSolicitanteId)) {
            throw new EntityNotFoundException("Movimentacao nao pertence a filial ativa.");
        }
        if (filialAccessGuardService != null && request != null) {
            filialAccessGuardService.validarAcessoFilial(request, empresaId, filialSolicitanteId, paired.getFilialId());
        }

        EstoqueMovimentacao legSaida = orig.getTipo() == TipoMovimentacaoEstoque.TRANSFERENCIA ? orig : paired;
        EstoqueMovimentacao legEntrada = orig.getTipo() == TipoMovimentacaoEstoque.TRANSFERENCIA_ENTRADA ? orig : paired;
        if (legSaida.getTipo() != TipoMovimentacaoEstoque.TRANSFERENCIA
                || legEntrada.getTipo() != TipoMovimentacaoEstoque.TRANSFERENCIA_ENTRADA) {
            throw new IllegalStateException("Vinculo de transferencia inconsistente para estorno.");
        }

        ParProdutosLocked par = lockParProdutosOrdenado(
                legSaida.getProduto().getIdProduto(),
                legSaida.getFilialId(),
                legEntrada.getProduto().getIdProduto(),
                legEntrada.getFilialId(),
                empresaId);
        Produto prodOrigem = par.origem();
        Produto prodDestino = par.destino();

        BigDecimal qtd = nvl4(legSaida.getQuantidade());
        BigDecimal saldoAntOrig = nvl4(prodOrigem.getQuantidadeEstoque());
        BigDecimal saldoPostOrig = saldoAntOrig.add(qtd).setScale(4, RoundingMode.HALF_UP);
        BigDecimal saldoAntDest = nvl4(prodDestino.getQuantidadeEstoque());
        BigDecimal saldoPostDest = saldoAntDest.subtract(qtd).setScale(4, RoundingMode.HALF_UP);

        if (saldoPostDest.signum() < 0) {
            throw new IllegalArgumentException("Saldo insuficiente na filial de destino para estornar a transferencia.");
        }

        prodOrigem.setQuantidadeEstoque(saldoPostOrig);
        prodDestino.setQuantidadeEstoque(saldoPostDest);
        produtoRepository.save(prodOrigem);
        produtoRepository.save(prodDestino);

        LocalDateTime agora = LocalDateTime.now();
        legSaida.setEstornada(true);
        legSaida.setEstornadaEm(agora);
        legSaida.setEstornadaPorUsuarioId(usuarioId);
        legEntrada.setEstornada(true);
        legEntrada.setEstornadaEm(agora);
        legEntrada.setEstornadaPorUsuarioId(usuarioId);
        estoqueMovimentacaoRepository.save(legSaida);
        estoqueMovimentacaoRepository.save(legEntrada);

        EstoqueMovimentacao estornoSaida = persistirMovimentacaoComCustoAtual(
                prodOrigem,
                TipoMovimentacaoEstoque.ESTORNO_MOVIMENTACAO,
                qtd,
                saldoAntOrig,
                saldoPostOrig,
                "EstornoMovimentacao",
                legSaida.getIdMovimentacao(),
                motivoNormalizado,
                usuarioId,
                empresaId,
                legSaida.getFilialId(),
                legSaida.getUnidadeMovimentacao() != null ? legSaida.getUnidadeMovimentacao() : prodOrigem.getUnidadeMedida(),
                legSaida.getFatorConversao(),
                legSaida.getFilialDestinoId(),
                legSaida.getProdutoDestinoId(),
                legSaida.getIdMovimentacao());

        EstoqueMovimentacao estornoEntrada = persistirMovimentacaoComCustoAtual(
                prodDestino,
                TipoMovimentacaoEstoque.ESTORNO_MOVIMENTACAO,
                qtd,
                saldoAntDest,
                saldoPostDest,
                "EstornoMovimentacao",
                legEntrada.getIdMovimentacao(),
                motivoNormalizado,
                usuarioId,
                empresaId,
                legEntrada.getFilialId(),
                legEntrada.getUnidadeMovimentacao() != null ? legEntrada.getUnidadeMovimentacao() : prodDestino.getUnidadeMedida(),
                legEntrada.getFatorConversao(),
                legEntrada.getFilialDestinoId(),
                legEntrada.getProdutoDestinoId(),
                legEntrada.getIdMovimentacao());

        auditTrailService.registrarSistema(
                "ESTOQUE_ESTORNO",
                "Produto",
                prodOrigem.getIdProduto(),
                "saldo=" + saldoAntOrig + ";origemMov=" + legSaida.getIdMovimentacao(),
                "saldo=" + saldoPostOrig + ";estornoMov=" + estornoSaida.getIdMovimentacao(),
                empresaId,
                legSaida.getFilialId());
        auditTrailService.registrarSistema(
                "ESTOQUE_ESTORNO",
                "Produto",
                prodDestino.getIdProduto(),
                "saldo=" + saldoAntDest + ";origemMov=" + legEntrada.getIdMovimentacao(),
                "saldo=" + saldoPostDest + ";estornoMov=" + estornoEntrada.getIdMovimentacao(),
                empresaId,
                legEntrada.getFilialId());

        return Objects.equals(orig.getIdMovimentacao(), legSaida.getIdMovimentacao())
                ? estornoSaida
                : estornoEntrada;
    }

    private void validarFilialDestino(Long empresaId, Long filialOrigemId, Long filialDestinoId, HttpServletRequest request) {
        if (filialAccessGuardService != null && request != null) {
            filialAccessGuardService.validarAcessoFilial(request, empresaId, filialOrigemId, filialDestinoId);
            return;
        }
        if (filialRepository != null) {
            filialRepository.findByIdFilialAndEmpresaIdEmpresa(filialDestinoId, empresaId)
                    .filter(f -> f.getDeletedAt() == null && f.getStatus() != 0)
                    .orElseThrow(() -> new EntityNotFoundException("Filial de destino nao encontrada no escopo da empresa ativa."));
        }
    }

    private Long resolverProdutoDestinoId(
            Long produtoOrigemId,
            Long empresaId,
            Long filialOrigemId,
            Long filialDestinoId,
            Long produtoDestinoId) {
        if (produtoDestinoId != null) {
            return produtoRepository
                    .findProjectedByIdProdutoAndEmpresaIdAndFilialId(produtoDestinoId, empresaId, filialDestinoId)
                    .map(ProdutoRepository.ProdutoSkuProjection::getIdProduto)
                    .orElseThrow(() -> new EntityNotFoundException("Produto de destino nao encontrado na filial de destino."));
        }
        ProdutoRepository.ProdutoSkuProjection origem = produtoRepository
                .findProjectedByIdProdutoAndEmpresaIdAndFilialId(produtoOrigemId, empresaId, filialOrigemId)
                .orElseThrow(() -> new EntityNotFoundException("Produto de origem nao encontrado no escopo da empresa/filial."));
        if (origem.getCodigoInterno() != null && !origem.getCodigoInterno().isBlank()) {
            var porCodigoInterno = produtoRepository.findProjectedByCodigoInternoAndEmpresaIdAndFilialId(
                    origem.getCodigoInterno(), empresaId, filialDestinoId);
            if (porCodigoInterno.isPresent()) {
                return porCodigoInterno.get().getIdProduto();
            }
        }
        if (origem.getCodigoBarras() != null && !origem.getCodigoBarras().isBlank()) {
            List<ProdutoRepository.ProdutoSkuProjection> porBarras = produtoRepository
                    .findAllProjectedByCodigoBarrasAndEmpresaIdAndFilialId(
                            origem.getCodigoBarras(), empresaId, filialDestinoId);
            if (porBarras.size() > 1) {
                throw new IllegalArgumentException("Multiplos produtos na filial de destino possuem o mesmo codigo de barras; informe produtoDestinoId.");
            }
            if (porBarras.size() == 1) {
                return porBarras.get(0).getIdProduto();
            }
        }
        throw new EntityNotFoundException("Produto equivalente nao encontrado na filial de destino.");
    }

    private ParProdutosLocked lockParProdutosOrdenado(
            Long origemId,
            Long filialOrigemId,
            Long destinoId,
            Long filialDestinoId,
            Long empresaId) {
        if (origemId < destinoId) {
            Produto origem = lockProdutoNoEscopo(origemId, empresaId, filialOrigemId);
            Produto destino = lockProdutoNoEscopo(destinoId, empresaId, filialDestinoId);
            return new ParProdutosLocked(origem, destino);
        }
        Produto destino = lockProdutoNoEscopo(destinoId, empresaId, filialDestinoId);
        Produto origem = lockProdutoNoEscopo(origemId, empresaId, filialOrigemId);
        return new ParProdutosLocked(origem, destino);
    }

    private Produto lockProdutoNoEscopo(Long produtoId, Long empresaId, Long filialId) {
        return produtoRepository.findByIdProdutoAndEmpresaIdAndFilialId(produtoId, empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Produto nao encontrado no escopo da empresa/filial"));
    }

    private ConversaoAplicada resolverQuantidadeBase(
            TipoMovimentacaoEstoque tipo,
            BigDecimal quantidade,
            BigDecimal saldoContado,
            String unidadeMovimentacao,
            BigDecimal fatorConversaoExplicito,
            Long empresaId,
            Long filialId,
            Produto produto) {
        BigDecimal qtdBase = quantidade == null ? BigDecimal.ZERO : quantidade;
        BigDecimal fatorAplicado = fatorConversaoExplicito != null && fatorConversaoExplicito.signum() > 0
                ? fatorConversaoExplicito.setScale(6, RoundingMode.HALF_UP)
                : BigDecimal.ONE.setScale(6, RoundingMode.HALF_UP);
        String unidadeEfetiva = unidadeMovimentacao != null && !unidadeMovimentacao.isBlank()
                ? unidadeMovimentacao.trim().toUpperCase()
                : produto.getUnidadeMedida();

        if (tipo != TipoMovimentacaoEstoque.AJUSTE && tipo != TipoMovimentacaoEstoque.INVENTARIO) {
            if (qtdBase.signum() <= 0) {
                throw new IllegalArgumentException("Quantidade da movimentacao deve ser maior que zero.");
            }
            if (unidadeMedidaConversaoService != null) {
                if (fatorConversaoExplicito == null && unidadeMovimentacao != null && !unidadeMovimentacao.isBlank()) {
                    var conv = unidadeMedidaConversaoService.converterParaEstoqueBase(
                            empresaId, filialId, produto, unidadeMovimentacao, "ARMAZENAMENTO", qtdBase);
                    qtdBase = conv.quantidadeBase();
                    fatorAplicado = conv.fatorConversao();
                } else {
                    unidadeMedidaConversaoService.validarQuantidadeParaProduto(
                            empresaId, filialId, produto, unidadeEfetiva, qtdBase);
                    qtdBase = qtdBase.multiply(fatorAplicado).setScale(4, RoundingMode.HALF_UP);
                    unidadeMedidaConversaoService.validarQuantidadeParaProduto(
                            empresaId, filialId, produto, produto.getUnidadeMedida(), qtdBase);
                }
            } else {
                qtdBase = qtdBase.multiply(fatorAplicado).setScale(4, RoundingMode.HALF_UP);
            }
        } else if (saldoContado != null) {
            if (saldoContado.signum() < 0) {
                throw new IllegalArgumentException("Saldo contado nao pode ser negativo.");
            }
            if (unidadeMedidaConversaoService != null && saldoContado.signum() > 0) {
                unidadeMedidaConversaoService.validarQuantidadeParaProduto(
                        empresaId, filialId, produto, produto.getUnidadeMedida(), saldoContado);
            }
        }
        return new ConversaoAplicada(qtdBase, fatorAplicado, unidadeEfetiva);
    }

    private BigDecimal calcularCustoMedioPosTransferencia(
            BigDecimal saldoAntDest,
            BigDecimal saldoPostDest,
            BigDecimal custoDestAnt,
            BigDecimal custoOrig) {
        if (custoOrig.signum() <= 0 || saldoPostDest.signum() <= 0) {
            return custoDestAnt;
        }
        if (saldoAntDest.signum() <= 0) {
            return custoOrig;
        }
        BigDecimal valorExistente = saldoAntDest.multiply(custoDestAnt);
        BigDecimal valorRecebido = saldoPostDest.subtract(saldoAntDest).multiply(custoOrig);
        return valorExistente.add(valorRecebido).divide(saldoPostDest, 4, RoundingMode.HALF_UP);
    }

    private EstoqueMovimentacao persistirMovimentacaoComCustoAtual(
            Produto produto,
            TipoMovimentacaoEstoque tipo,
            BigDecimal quantidade,
            BigDecimal saldoAnterior,
            BigDecimal saldoPosterior,
            String referenciaTipo,
            Long referenciaId,
            String motivo,
            Long usuarioId,
            Long empresaId,
            Long filialId,
            String unidadeEfetiva,
            BigDecimal fatorAplicado,
            Long filialDestinoId,
            Long produtoDestinoId,
            Long movimentacaoRelacionadaId) {
        BigDecimal custo = produto.getCusto();
        BigDecimal valorTotal = custo == null ? null : custo.multiply(quantidade).setScale(2, RoundingMode.HALF_UP);
        EstoqueMovimentacao mov = registrar(
                produto,
                tipo,
                quantidade,
                saldoAnterior,
                saldoPosterior,
                referenciaTipo,
                referenciaId,
                motivo,
                usuarioId,
                custo,
                custo,
                custo,
                valorTotal,
                unidadeEfetiva,
                fatorAplicado);
        mov.setEmpresaId(empresaId);
        mov.setFilialId(filialId);
        mov.setUsuarioId(usuarioId);
        mov.setFilialDestinoId(filialDestinoId);
        mov.setProdutoDestinoId(produtoDestinoId);
        mov.setMovimentacaoRelacionadaId(movimentacaoRelacionadaId);
        return estoqueMovimentacaoRepository.save(mov);
    }

    private void validarElegibilidadeEstorno(EstoqueMovimentacao orig) {
        if (orig.isEstornada() || orig.getTipo() == TipoMovimentacaoEstoque.ESTORNO_MOVIMENTACAO) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Movimentacao ja estornada ou registro de estorno nao pode ser estornado novamente.");
        }
        if ("Venda".equalsIgnoreCase(orig.getReferenciaTipo())
                || "NotaFiscalEntrada".equalsIgnoreCase(orig.getReferenciaTipo())) {
            throw new IllegalStateException(
                    "Movimentacao vinculada a " + orig.getReferenciaTipo() + " deve ser revertida pelo cancelamento do documento.");
        }
    }

    private boolean isMovimentacaoCredito(EstoqueMovimentacao mov) {
        TipoMovimentacaoEstoque tipo = mov.getTipo();
        if (tipo == TipoMovimentacaoEstoque.ENTRADA
                || tipo == TipoMovimentacaoEstoque.CANCELAMENTO_VENDA
                || tipo == TipoMovimentacaoEstoque.DEVOLUCAO
                || tipo == TipoMovimentacaoEstoque.TRANSFERENCIA_ENTRADA) {
            return true;
        }
        if (tipo == TipoMovimentacaoEstoque.SAIDA
                || tipo == TipoMovimentacaoEstoque.TROCA_SAIDA
                || tipo == TipoMovimentacaoEstoque.PERDA
                || tipo == TipoMovimentacaoEstoque.AVARIA
                || tipo == TipoMovimentacaoEstoque.TRANSFERENCIA) {
            return false;
        }
        return nvl4(mov.getSaldoPosterior()).compareTo(nvl4(mov.getSaldoAnterior())) >= 0;
    }

    private String validarMotivoObrigatorio(String motivo, String message) {
        if (motivo == null || motivo.trim().length() < MOTIVO_MIN_LENGTH) {
            throw new IllegalArgumentException(message);
        }
        return motivo.trim();
    }

    public EstoqueMovimentacao registrar(
            Produto produto,
            TipoMovimentacaoEstoque tipo,
            BigDecimal quantidade,
            BigDecimal saldoAnterior,
            BigDecimal saldoPosterior,
            String referenciaTipo,
            Long referenciaId,
            String motivo) {
        BigDecimal custoAtual = produto.getCusto();
        BigDecimal qtdNorm = nvl4(quantidade);
        BigDecimal valorTotalCusto = custoAtual == null
                ? null
                : custoAtual.multiply(qtdNorm).setScale(2, RoundingMode.HALF_UP);
        return registrar(produto, tipo, qtdNorm, saldoAnterior, saldoPosterior,
                referenciaTipo, referenciaId, motivo, custoAtual, custoAtual, custoAtual, valorTotalCusto);
    }

    public EstoqueMovimentacao registrar(
            Produto produto,
            TipoMovimentacaoEstoque tipo,
            BigDecimal quantidade,
            BigDecimal saldoAnterior,
            BigDecimal saldoPosterior,
            String referenciaTipo,
            Long referenciaId,
            String motivo,
            BigDecimal custoUnitario,
            BigDecimal custoMedioAnterior,
            BigDecimal custoMedioPosterior,
            BigDecimal valorTotalCusto) {
        return registrar(produto, tipo, quantidade, saldoAnterior, saldoPosterior, referenciaTipo, referenciaId,
                motivo, null, custoUnitario, custoMedioAnterior, custoMedioPosterior, valorTotalCusto);
    }

    public EstoqueMovimentacao registrar(
            Produto produto,
            TipoMovimentacaoEstoque tipo,
            BigDecimal quantidade,
            BigDecimal saldoAnterior,
            BigDecimal saldoPosterior,
            String referenciaTipo,
            Long referenciaId,
            String motivo,
            Long usuarioId,
            BigDecimal custoUnitario,
            BigDecimal custoMedioAnterior,
            BigDecimal custoMedioPosterior,
            BigDecimal valorTotalCusto) {
        return registrar(produto, tipo, quantidade, saldoAnterior, saldoPosterior, referenciaTipo, referenciaId,
                motivo, usuarioId, custoUnitario, custoMedioAnterior, custoMedioPosterior, valorTotalCusto,
                produto.getUnidadeMedida(), BigDecimal.ONE);
    }

    public EstoqueMovimentacao registrar(
            Produto produto,
            TipoMovimentacaoEstoque tipo,
            BigDecimal quantidade,
            BigDecimal saldoAnterior,
            BigDecimal saldoPosterior,
            String referenciaTipo,
            Long referenciaId,
            String motivo,
            Long usuarioId,
            BigDecimal custoUnitario,
            BigDecimal custoMedioAnterior,
            BigDecimal custoMedioPosterior,
            BigDecimal valorTotalCusto,
            String unidadeMovimentacao,
            BigDecimal fatorConversao) {
        EstoqueMovimentacao movimentacao = new EstoqueMovimentacao();
        movimentacao.setProduto(produto);
        movimentacao.setTipo(tipo);
        movimentacao.setQuantidade(nvl4(quantidade));
        movimentacao.setSaldoAnterior(nvl4(saldoAnterior));
        movimentacao.setSaldoPosterior(nvl4(saldoPosterior));
        movimentacao.setUnidadeMovimentacao(unidadeMovimentacao);
        movimentacao.setFatorConversao(fatorConversao == null || fatorConversao.signum() <= 0
                ? BigDecimal.ONE.setScale(6, RoundingMode.HALF_UP)
                : fatorConversao.setScale(6, RoundingMode.HALF_UP));
        movimentacao.setReferenciaTipo(referenciaTipo);
        movimentacao.setReferenciaId(referenciaId);
        movimentacao.setMotivo(motivo);
        movimentacao.setUsuarioId(usuarioId);
        movimentacao.setEmpresaId(produto.getEmpresaId());
        movimentacao.setFilialId(produto.getFilialId());
        movimentacao.setCustoUnitario(custoUnitario);
        movimentacao.setCustoMedioAnterior(custoMedioAnterior);
        movimentacao.setCustoMedioPosterior(custoMedioPosterior);
        movimentacao.setValorTotalCusto(valorTotalCusto);
        return estoqueMovimentacaoRepository.save(movimentacao);
    }

    private BigDecimal calcularSaldoPosterior(
            TipoMovimentacaoEstoque tipo,
            BigDecimal quantidade,
            BigDecimal saldoContado,
            BigDecimal saldoAnterior) {
        BigDecimal qtd = nvl4(quantidade);
        if (tipo == TipoMovimentacaoEstoque.ENTRADA
                || tipo == TipoMovimentacaoEstoque.CANCELAMENTO_VENDA
                || tipo == TipoMovimentacaoEstoque.DEVOLUCAO
                || tipo == TipoMovimentacaoEstoque.TRANSFERENCIA_ENTRADA) {
            return saldoAnterior.add(qtd);
        }
        if (tipo == TipoMovimentacaoEstoque.SAIDA
                || tipo == TipoMovimentacaoEstoque.TROCA_SAIDA
                || tipo == TipoMovimentacaoEstoque.PERDA
                || tipo == TipoMovimentacaoEstoque.AVARIA
                || tipo == TipoMovimentacaoEstoque.TRANSFERENCIA) {
            return saldoAnterior.subtract(qtd);
        }
        if (tipo == TipoMovimentacaoEstoque.AJUSTE || tipo == TipoMovimentacaoEstoque.INVENTARIO) {
            if (saldoContado == null) {
                throw new IllegalArgumentException("Saldo contado e obrigatorio para ajuste ou inventario");
            }
            return saldoContado.setScale(4, RoundingMode.HALF_UP);
        }
        return saldoAnterior;
    }

    private BigDecimal nvl4(BigDecimal value) {
        return value == null ? BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP)
                : value.setScale(4, RoundingMode.HALF_UP);
    }

    private record ConversaoAplicada(BigDecimal qtdBase, BigDecimal fatorAplicado, String unidadeEfetiva) {
    }

    private record ParProdutosLocked(Produto origem, Produto destino) {
    }
}
