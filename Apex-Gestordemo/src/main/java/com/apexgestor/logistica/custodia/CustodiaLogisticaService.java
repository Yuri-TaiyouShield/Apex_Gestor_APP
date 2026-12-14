package com.apexgestor.logistica.custodia;

import Model.ModalidadeEntrega;
import Model.Produto;
import Model.ProdutoVenda;
import Model.Venda;
import Repository.ProdutoRepository;
import com.apexgestor.logistica.agendamento.LogisticaAgendamento;
import com.apexgestor.logistica.agendamento.LogisticaAgendamentoItem;
import com.apexgestor.logistica.agendamento.LogisticaAgendamentoItemRepository;
import com.apexgestor.logistica.agendamento.LogisticaAgendamentoRepository;
import com.apexgestor.logistica.cadastro.LogisticaCapacidadeDiaRepository;
import com.apexgestor.logistica.config.LogisticaParametroFilial;
import com.apexgestor.logistica.config.LogisticaParametroFilialRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CustodiaLogisticaService {

    private final LogisticaCustodiaMovimentoRepository custodiaRepository;
    private final ProdutoRepository produtoRepository;
    private final LogisticaAgendamentoRepository agendamentoRepository;
    private final LogisticaAgendamentoItemRepository agendamentoItemRepository;
    private final LogisticaCapacidadeDiaRepository capacidadeDiaRepository;
    private final LogisticaParametroFilialRepository parametroFilialRepository;

    public CustodiaLogisticaService(
            LogisticaCustodiaMovimentoRepository custodiaRepository,
            ProdutoRepository produtoRepository,
            LogisticaAgendamentoRepository agendamentoRepository,
            LogisticaAgendamentoItemRepository agendamentoItemRepository,
            LogisticaCapacidadeDiaRepository capacidadeDiaRepository) {
        this(custodiaRepository, produtoRepository, agendamentoRepository, agendamentoItemRepository,
                capacidadeDiaRepository, null);
    }

    @Autowired
    public CustodiaLogisticaService(
            LogisticaCustodiaMovimentoRepository custodiaRepository,
            ProdutoRepository produtoRepository,
            LogisticaAgendamentoRepository agendamentoRepository,
            LogisticaAgendamentoItemRepository agendamentoItemRepository,
            LogisticaCapacidadeDiaRepository capacidadeDiaRepository,
            ObjectProvider<LogisticaParametroFilialRepository> parametroFilialProvider) {
        this.custodiaRepository = custodiaRepository;
        this.produtoRepository = produtoRepository;
        this.agendamentoRepository = agendamentoRepository;
        this.agendamentoItemRepository = agendamentoItemRepository;
        this.capacidadeDiaRepository = capacidadeDiaRepository;
        this.parametroFilialRepository = parametroFilialProvider == null ? null : parametroFilialProvider.getIfAvailable();
    }

    @Transactional
    public void reservarPreCaixaVenda(Venda venda, String userLogin) {
        if (venda == null || venda.getIdVenda() == null || venda.getItens() == null || venda.getItens().isEmpty()) {
            return;
        }
        Map<Long, BigDecimal> desejadoPorProduto = new TreeMap<>();
        Map<Long, ModalidadeEntrega> modalidadePorProduto = new LinkedHashMap<>();
        for (ProdutoVenda item : venda.getItens()) {
            if (item.getProduto() == null || item.getProduto().getIdProduto() == null) {
                continue;
            }
            Long pid = item.getProduto().getIdProduto();
            BigDecimal qtdEstoque = item.getQuantidadeEstoqueBaixada() != null && item.getQuantidadeEstoqueBaixada().signum() > 0
                    ? item.getQuantidadeEstoqueBaixada()
                    : item.getQuantidade();
            desejadoPorProduto.merge(pid, nvl(qtdEstoque).setScale(4, RoundingMode.HALF_UP), BigDecimal::add);
            modalidadePorProduto.putIfAbsent(pid, resolverModalidadeDominanteItem(item, venda));
        }
        reservarDeltaPreCaixa(venda.getEmpresaId(), venda.getFilialId(), venda.getIdVenda(), null,
                desejadoPorProduto, modalidadePorProduto, userLogin);
    }

    @Transactional
    public void reservarPreCaixaParaAgendamento(
            Long empresaId,
            Long filialId,
            Long vendaId,
            Long agendamentoId,
            Map<Long, BigDecimal> qtdEstoquePorProduto,
            Map<Long, ModalidadeEntrega> modalidadePorProduto,
            String userLogin) {
        if (qtdEstoquePorProduto == null || qtdEstoquePorProduto.isEmpty()) {
            return;
        }
        Map<Long, BigDecimal> ordenado = new TreeMap<>(qtdEstoquePorProduto);
        reservarDeltaPreCaixa(empresaId, filialId, vendaId, agendamentoId,
                ordenado, modalidadePorProduto, userLogin);
    }

    private void reservarDeltaPreCaixa(
            Long empresaId,
            Long filialId,
            Long vendaId,
            Long agendamentoId,
            Map<Long, BigDecimal> desejadoPorProduto,
            Map<Long, ModalidadeEntrega> modalidadePorProduto,
            String userLogin) {
        if (!isReservarPreCaixaHabilitado(empresaId, filialId)) {
            return;
        }
        Map<Long, BigDecimal> jaReservado = calcularReservasAtivasPorProduto(vendaId, empresaId, filialId);
        for (Map.Entry<Long, BigDecimal> entry : desejadoPorProduto.entrySet()) {
            Long produtoId = entry.getKey();
            BigDecimal alvo = nvl(entry.getValue()).setScale(4, RoundingMode.HALF_UP);
            BigDecimal atualVenda = nvl(jaReservado.get(produtoId)).setScale(4, RoundingMode.HALF_UP);
            BigDecimal delta = alvo.subtract(atualVenda).setScale(4, RoundingMode.HALF_UP);
            if (delta.signum() <= 0) {
                continue;
            }
            Produto produto = produtoRepository.findLockedByIdProdutoAndEmpresaIdAndFilialId(
                    produtoId, empresaId, filialId)
                    .orElseThrow(() -> new IllegalArgumentException(
                            "Produto #" + produtoId + " nao encontrado no escopo da empresa/filial."));
            BigDecimal saldoVendavel = nvl(produto.getQuantidadeEstoque())
                    .subtract(nvl(produto.getQuantidadeReservada()))
                    .max(BigDecimal.ZERO)
                    .setScale(4, RoundingMode.HALF_UP);
            if (saldoVendavel.compareTo(delta) < 0) {
                throw new IllegalArgumentException(
                        "Saldo vendavel insuficiente para reservar o produto " + produto.getDescricao() + ".");
            }
            produto.setQuantidadeReservada(nvl(produto.getQuantidadeReservada()).add(delta).setScale(4, RoundingMode.HALF_UP));
            produtoRepository.save(produto);

            ModalidadeEntrega mod = modalidadePorProduto != null && modalidadePorProduto.containsKey(produtoId)
                    ? modalidadePorProduto.get(produtoId)
                    : ModalidadeEntrega.ENTREGA_DOMICILIO;
            registrarMovimento(
                    empresaId, filialId, vendaId, agendamentoId, produtoId, mod,
                    TipoMovimentoCustodia.RESERVA_PRE_CAIXA, CustodiaStatus.RESERVADO,
                    delta, null, "Reserva pre-caixa sob lock ordenado",
                    "RES-" + vendaId + "-" + produtoId + "-" + UUID.randomUUID().toString().substring(0, 8),
                    userLogin);
        }
    }

    @Transactional
    public void liberarReservaPreCaixaNaLiquidacao(Venda venda, String userLogin) {
        if (venda == null || venda.getIdVenda() == null) {
            return;
        }
        Map<Long, BigDecimal> ativas = calcularReservasAtivasPorProduto(
                venda.getIdVenda(), venda.getEmpresaId(), venda.getFilialId());
        if (ativas.isEmpty()) {
            return;
        }
        for (Map.Entry<Long, BigDecimal> entry : ativas.entrySet()) {
            Long produtoId = entry.getKey();
            BigDecimal qtd = entry.getValue();
            if (qtd.signum() <= 0) {
                continue;
            }
            String idempKey = "LIB-CX-" + venda.getIdVenda() + "-" + produtoId;
            if (custodiaRepository.findByEmpresaIdAndIdempotencyKey(venda.getEmpresaId(), idempKey).isPresent()) {
                continue;
            }
            Produto produto = produtoRepository.findLockedByIdProdutoAndEmpresaIdAndFilialId(
                    produtoId, venda.getEmpresaId(), venda.getFilialId())
                    .orElseThrow(() -> new IllegalArgumentException(
                            "Produto #" + produtoId + " nao encontrado ao liberar reserva pre-caixa."));
            BigDecimal novaReserva = nvl(produto.getQuantidadeReservada()).subtract(qtd)
                    .max(BigDecimal.ZERO).setScale(4, RoundingMode.HALF_UP);
            produto.setQuantidadeReservada(novaReserva);
            produtoRepository.save(produto);

            registrarMovimento(
                    venda.getEmpresaId(), venda.getFilialId(), venda.getIdVenda(), null, produtoId,
                    ModalidadeEntrega.ENTREGA_DOMICILIO,
                    TipoMovimentoCustodia.LIBERACAO_RESERVA_PRE_CAIXA, CustodiaStatus.ESTORNADO,
                    qtd, null, "Liberacao atomica de reserva pre-caixa na liquidacao",
                    idempKey, userLogin);
        }
    }

    @Transactional
    public void registrarCustodiaPosCaixa(Venda venda, String userLogin) {
        if (venda == null || venda.getIdVenda() == null || venda.getItens() == null || venda.getItens().isEmpty()) {
            return;
        }
        List<ProdutoVenda> itensOrdenados = new ArrayList<>(venda.getItens());
        itensOrdenados.sort(java.util.Comparator.comparing(
                i -> i.getProduto() == null ? 0L : nvlLong(i.getProduto().getIdProduto())));

        List<ProdutoVenda> itensExpedicao = new ArrayList<>();
        String codigoRetiradaExp = null;
        Long agendamentoExpId = null;

        List<LogisticaAgendamento> agendamentosExistentes = agendamentoRepository
                .findByVendaIdAndEmpresaIdAndFilialIdAndStatusNotOrderByCriadoEmAsc(
                        venda.getIdVenda(), venda.getEmpresaId(), venda.getFilialId(), AgendamentoStatus.CANCELADO);

        LogisticaAgendamento agendamentoExpExistente = agendamentosExistentes.stream()
                .filter(a -> a.getModalidade() == ModalidadeEntrega.RETIRADA_EXPEDICAO)
                .findFirst().orElse(null);

        for (ProdutoVenda pv : itensOrdenados) {
            if (pv.getProduto() == null || pv.getProduto().getIdProduto() == null) {
                continue;
            }
            Long pid = pv.getProduto().getIdProduto();
            ModalidadeSplit split = resolverSplitItem(pv, venda);

            if (split.imediata.signum() > 0) {
                String key = "CUST-IM-" + venda.getIdVenda() + "-" + pid;
                if (custodiaRepository.findByEmpresaIdAndIdempotencyKey(venda.getEmpresaId(), key).isEmpty()) {
                    registrarMovimento(
                            venda.getEmpresaId(), venda.getFilialId(), venda.getIdVenda(), null, pid,
                            ModalidadeEntrega.RETIRADA_IMEDIATA,
                            TipoMovimentoCustodia.ENTREGUE_NO_ATO, CustodiaStatus.ENTREGUE,
                            split.imediata, null, "Retirada imediata no caixa (entregue no ato)",
                            key, userLogin);
                }
            }
            if (split.expedicao.signum() > 0) {
                itensExpedicao.add(pv);
                if (codigoRetiradaExp == null) {
                    if (agendamentoExpExistente != null && agendamentoExpExistente.getCodigoRetirada() != null) {
                        codigoRetiradaExp = agendamentoExpExistente.getCodigoRetirada();
                    } else {
                        codigoRetiradaExp = gerarCodigoRetirada();
                    }
                }
            }
            if (split.domicilio.signum() > 0) {
                String key = "CUST-DOM-" + venda.getIdVenda() + "-" + pid;
                if (custodiaRepository.findByEmpresaIdAndIdempotencyKey(venda.getEmpresaId(), key).isEmpty()) {
                    registrarMovimento(
                            venda.getEmpresaId(), venda.getFilialId(), venda.getIdVenda(), null, pid,
                            ModalidadeEntrega.ENTREGA_DOMICILIO,
                            TipoMovimentoCustodia.ENTRADA_CUSTODIA_CAIXA, CustodiaStatus.EM_CUSTODIA,
                            split.domicilio, null, "Entrada em custodia logistica pos-caixa (sem dupla baixa)",
                            key, userLogin);
                }
            }
        }

        if (!itensExpedicao.isEmpty()) {
            if (agendamentoExpExistente == null) {
                agendamentoExpExistente = criarEntradaExpressaExpedicao(venda, itensExpedicao, codigoRetiradaExp, userLogin);
            } else {
                if (agendamentoExpExistente.getCodigoRetirada() == null) {
                    agendamentoExpExistente.setCodigoRetirada(codigoRetiradaExp);
                } else {
                    codigoRetiradaExp = agendamentoExpExistente.getCodigoRetirada();
                }
                if (agendamentoExpExistente.getStatus() == AgendamentoStatus.AGENDADO
                        || agendamentoExpExistente.getStatus() == AgendamentoStatus.REAGENDADO) {
                    agendamentoExpExistente.setStatus(AgendamentoStatus.PRONTO_RETIRADA);
                }
                agendamentoExpExistente = agendamentoRepository.save(agendamentoExpExistente);
            }
            agendamentoExpId = agendamentoExpExistente.getIdLogisticaAgendamento();
            for (ProdutoVenda pv : itensExpedicao) {
                Long pid = pv.getProduto().getIdProduto();
                ModalidadeSplit split = resolverSplitItem(pv, venda);
                String key = "CUST-EXP-" + venda.getIdVenda() + "-" + pid;
                if (custodiaRepository.findByEmpresaIdAndIdempotencyKey(venda.getEmpresaId(), key).isEmpty()) {
                    registrarMovimento(
                            venda.getEmpresaId(), venda.getFilialId(), venda.getIdVenda(), agendamentoExpId, pid,
                            ModalidadeEntrega.RETIRADA_EXPEDICAO,
                            TipoMovimentoCustodia.PRONTO_RETIRADA_EXPEDICAO, CustodiaStatus.PRONTO_RETIRADA,
                            split.expedicao, codigoRetiradaExp,
                            "Entrada expressa na expedicao com codigo de retirada " + codigoRetiradaExp,
                            key, userLogin);
                }
            }
        }
    }

    @Transactional
    public void liberarReservaECustodiaRetornoPreCaixa(
            Venda venda,
            Long retornoId,
            Long retornoItemId,
            Long agendamentoId,
            Long produtoId,
            BigDecimal quantidadeRetornada,
            BigDecimal fatorConversao,
            String userLogin) {
        if (venda == null || venda.getIdVenda() == null || venda.isEstoqueMovimentado()
                || produtoId == null || quantidadeRetornada == null || quantidadeRetornada.signum() <= 0) {
            return;
        }
        Long empresaId = venda.getEmpresaId();
        Long filialId = venda.getFilialId();
        BigDecimal fator = fatorConversao != null && fatorConversao.signum() > 0 ? fatorConversao : BigDecimal.ONE;
        BigDecimal qtdBase = quantidadeRetornada.multiply(fator).setScale(4, RoundingMode.HALF_UP);

        Map<Long, BigDecimal> ativas = calcularReservasAtivasPorProduto(venda.getIdVenda(), empresaId, filialId);
        BigDecimal ativa = nvl(ativas.get(produtoId)).setScale(4, RoundingMode.HALF_UP);
        BigDecimal liberar = ativa.min(qtdBase).max(BigDecimal.ZERO).setScale(4, RoundingMode.HALF_UP);
        if (liberar.signum() > 0) {
            String libKey = "RET-LIB-RES-" + retornoId + "-I-" + retornoItemId;
            if (custodiaRepository.findByEmpresaIdAndIdempotencyKey(empresaId, libKey).isEmpty()) {
                Produto produto = produtoRepository.findLockedByIdProdutoAndEmpresaIdAndFilialId(
                        produtoId, empresaId, filialId).orElse(null);
                if (produto != null) {
                    produto.setQuantidadeReservada(
                            nvl(produto.getQuantidadeReservada()).subtract(liberar).max(BigDecimal.ZERO)
                                    .setScale(4, RoundingMode.HALF_UP));
                    produtoRepository.save(produto);
                }
                registrarMovimento(
                        empresaId, filialId, venda.getIdVenda(), agendamentoId, produtoId,
                        ModalidadeEntrega.ENTREGA_DOMICILIO,
                        TipoMovimentoCustodia.LIBERACAO_RESERVA_PRE_CAIXA, CustodiaStatus.ESTORNADO,
                        liberar, null,
                        "Liberacao de reserva pre-caixa na conferencia de retorno #" + retornoId,
                        libKey, userLogin);
            }
        }

        String custKey = "RET-EST-CUST-" + retornoId + "-I-" + retornoItemId;
        if (custodiaRepository.findByEmpresaIdAndIdempotencyKey(empresaId, custKey).isEmpty()) {
            registrarMovimento(
                    empresaId, filialId, venda.getIdVenda(), agendamentoId, produtoId,
                    ModalidadeEntrega.ENTREGA_DOMICILIO,
                    TipoMovimentoCustodia.ESTORNO_CANCELAMENTO, CustodiaStatus.ESTORNADO,
                    quantidadeRetornada.setScale(4, RoundingMode.HALF_UP), null,
                    "Estorno de custodia em retorno #" + retornoId + " (venda pre-caixa sem movimentacao fisica)",
                    custKey, userLogin);
        }
    }

    @Transactional
    public void estornarPorCancelamentoVenda(Venda venda, String userLogin) {
        if (venda == null || venda.getIdVenda() == null) {
            return;
        }
        // 1. Liberar eventual reserva pre-caixa pendente
        Map<Long, BigDecimal> ativas = calcularReservasAtivasPorProduto(
                venda.getIdVenda(), venda.getEmpresaId(), venda.getFilialId());
        for (Map.Entry<Long, BigDecimal> entry : ativas.entrySet()) {
            Long pid = entry.getKey();
            BigDecimal qtd = entry.getValue();
            if (qtd.signum() <= 0) {
                continue;
            }
            String key = "EST-RES-" + venda.getIdVenda() + "-" + pid;
            if (custodiaRepository.findByEmpresaIdAndIdempotencyKey(venda.getEmpresaId(), key).isPresent()) {
                continue;
            }
            Produto produto = produtoRepository.findLockedByIdProdutoAndEmpresaIdAndFilialId(
                    pid, venda.getEmpresaId(), venda.getFilialId()).orElse(null);
            if (produto != null) {
                produto.setQuantidadeReservada(
                        nvl(produto.getQuantidadeReservada()).subtract(qtd).max(BigDecimal.ZERO).setScale(4, RoundingMode.HALF_UP));
                produtoRepository.save(produto);
            }
            registrarMovimento(
                    venda.getEmpresaId(), venda.getFilialId(), venda.getIdVenda(), null, pid,
                    ModalidadeEntrega.ENTREGA_DOMICILIO,
                    TipoMovimentoCustodia.LIBERACAO_RESERVA_PRE_CAIXA, CustodiaStatus.ESTORNADO,
                    qtd, null, "Liberacao de reserva por cancelamento da venda",
                    key, userLogin);
        }

        // 2. Registrar estorno logistico de custodia ativa (sem dupla movimentacao fisica)
        List<LogisticaCustodiaMovimento> movimentos = custodiaRepository
                .findByVendaIdAndEmpresaIdAndFilialIdOrderByCriadoEmAsc(
                        venda.getIdVenda(), venda.getEmpresaId(), venda.getFilialId());
        Map<Long, BigDecimal> emCustodia = new TreeMap<>();
        for (LogisticaCustodiaMovimento mov : movimentos) {
            if (mov.getStatusCustodia() == CustodiaStatus.EM_CUSTODIA
                    || mov.getStatusCustodia() == CustodiaStatus.PRONTO_RETIRADA
                    || mov.getStatusCustodia() == CustodiaStatus.EM_ROTA
                    || mov.getStatusCustodia() == CustodiaStatus.EM_TRANSITO) {
                emCustodia.merge(mov.getProdutoId(), nvl(mov.getQuantidade()), BigDecimal::add);
            } else if (mov.getTipoMovimento() == TipoMovimentoCustodia.ESTORNO_CANCELAMENTO) {
                emCustodia.merge(mov.getProdutoId(), nvl(mov.getQuantidade()).negate(), BigDecimal::add);
            }
        }
        for (Map.Entry<Long, BigDecimal> entry : emCustodia.entrySet()) {
            if (entry.getValue().signum() <= 0) {
                continue;
            }
            String key = "EST-CUST-" + venda.getIdVenda() + "-" + entry.getKey();
            if (custodiaRepository.findByEmpresaIdAndIdempotencyKey(venda.getEmpresaId(), key).isEmpty()) {
                registrarMovimento(
                        venda.getEmpresaId(), venda.getFilialId(), venda.getIdVenda(), null, entry.getKey(),
                        ModalidadeEntrega.ENTREGA_DOMICILIO,
                        TipoMovimentoCustodia.ESTORNO_CANCELAMENTO, CustodiaStatus.ESTORNADO,
                        entry.getValue().setScale(4, RoundingMode.HALF_UP), null,
                        "Estorno de custodia logistica por cancelamento da venda", key, userLogin);
            }
        }

        // 3. Cancelar agendamentos pendentes da venda e liberar slots de capacidade
        List<LogisticaAgendamento> agendamentos = agendamentoRepository
                .findByVendaIdAndEmpresaIdAndFilialIdAndStatusNotOrderByCriadoEmAsc(
                        venda.getIdVenda(), venda.getEmpresaId(), venda.getFilialId(), AgendamentoStatus.CANCELADO);
        for (LogisticaAgendamento ag : agendamentos) {
            if (ag.getStatus() == AgendamentoStatus.CONCLUIDO) {
                continue;
            }
            liberarSlotCapacidade(ag);
            ag.setStatus(AgendamentoStatus.CANCELADO);
            ag.setMotivoCancelamento("Venda cancelada");
            ag.setCanceladoEm(LocalDateTime.now());
            agendamentoRepository.save(ag);
        }
    }

    @Transactional
    public void recalcularOuLiberarReservaPreCaixaAoCancelarAgendamento(
            Venda venda,
            LogisticaAgendamento agendamentoCancelado,
            List<LogisticaAgendamentoItem> itensCancelados,
            String userLogin) {
        recalcularOuLiberarReservaPreCaixaAoCancelarAgendamento(
                venda, venda != null ? venda.getItens() : null, agendamentoCancelado, itensCancelados, userLogin);
    }

    @Transactional
    public void recalcularOuLiberarReservaPreCaixaAoCancelarAgendamento(
            Venda venda,
            List<ProdutoVenda> itensVenda,
            LogisticaAgendamento agendamentoCancelado,
            List<LogisticaAgendamentoItem> itensCancelados,
            String userLogin) {
        if (venda == null || venda.getIdVenda() == null || venda.isEstoqueMovimentado()) {
            return;
        }
        Long empresaId = venda.getEmpresaId();
        Long filialId = venda.getFilialId();
        Map<Long, BigDecimal> ativas = calcularReservasAtivasPorProduto(venda.getIdVenda(), empresaId, filialId);
        if (ativas.isEmpty()) {
            return;
        }
        boolean habilitarReserva = isReservarPreCaixaHabilitado(empresaId, filialId);
        Map<Long, BigDecimal> fatorPorProduto = new LinkedHashMap<>();
        if (itensVenda != null) {
            for (ProdutoVenda pv : itensVenda) {
                if (pv.getProduto() != null && pv.getProduto().getIdProduto() != null) {
                    BigDecimal fator = pv.getFatorConversaoVenda() != null && pv.getFatorConversaoVenda().signum() > 0
                            ? pv.getFatorConversaoVenda() : BigDecimal.ONE;
                    fatorPorProduto.put(pv.getProduto().getIdProduto(), fator);
                }
            }
        }
        Map<Long, BigDecimal> canceladoBase = new TreeMap<>();
        if (itensCancelados != null) {
            for (LogisticaAgendamentoItem item : itensCancelados) {
                BigDecimal fator = fatorPorProduto.getOrDefault(item.getProdutoId(), BigDecimal.ONE);
                BigDecimal qBase = nvl(item.getQuantidadeSolicitada()).multiply(fator).setScale(4, RoundingMode.HALF_UP);
                canceladoBase.merge(item.getProdutoId(), qBase, BigDecimal::add);
            }
        }
        Map<Long, BigDecimal> minimoAtivosRestantes = new TreeMap<>();
        if (habilitarReserva) {
            List<LogisticaAgendamento> ativosRestantes = agendamentoRepository
                    .findByVendaIdAndEmpresaIdAndFilialIdAndStatusNotOrderByCriadoEmAsc(
                            venda.getIdVenda(), empresaId, filialId, AgendamentoStatus.CANCELADO)
                    .stream()
                    .filter(a -> agendamentoCancelado == null
                            || !java.util.Objects.equals(a.getIdLogisticaAgendamento(), agendamentoCancelado.getIdLogisticaAgendamento()))
                    .toList();
            if (!ativosRestantes.isEmpty()) {
                List<Long> ativoIds = ativosRestantes.stream().map(LogisticaAgendamento::getIdLogisticaAgendamento).toList();
                List<LogisticaAgendamentoItem> itensAtivos = agendamentoItemRepository
                        .findByAgendamentoIdInAndEmpresaIdAndFilialIdOrderByIdLogisticaAgendamentoItemAsc(
                                ativoIds, empresaId, filialId);
                for (LogisticaAgendamentoItem ai : itensAtivos) {
                    BigDecimal fator = fatorPorProduto.getOrDefault(ai.getProdutoId(), BigDecimal.ONE);
                    BigDecimal qBase = nvl(ai.getQuantidadeSolicitada()).multiply(fator).setScale(4, RoundingMode.HALF_UP);
                    minimoAtivosRestantes.merge(ai.getProdutoId(), qBase, BigDecimal::add);
                }
            }
        }

        for (Map.Entry<Long, BigDecimal> entry : ativas.entrySet()) {
            Long pid = entry.getKey();
            BigDecimal atualAtiva = nvl(entry.getValue()).setScale(4, RoundingMode.HALF_UP);
            if (atualAtiva.signum() <= 0) {
                continue;
            }
            BigDecimal liberar;
            if (!habilitarReserva) {
                liberar = atualAtiva;
            } else {
                BigDecimal qCancelada = nvl(canceladoBase.get(pid)).setScale(4, RoundingMode.HALF_UP);
                if (qCancelada.signum() <= 0) {
                    continue;
                }
                BigDecimal minNecessario = nvl(minimoAtivosRestantes.get(pid)).setScale(4, RoundingMode.HALF_UP);
                BigDecimal novoSaldo = atualAtiva.subtract(qCancelada).max(minNecessario).min(atualAtiva);
                liberar = atualAtiva.subtract(novoSaldo).max(BigDecimal.ZERO).setScale(4, RoundingMode.HALF_UP);
            }
            if (liberar.signum() <= 0) {
                continue;
            }
            Long agId = agendamentoCancelado != null ? agendamentoCancelado.getIdLogisticaAgendamento() : null;
            String idempKey = "LIB-AG-" + (agId != null ? agId : "0") + "-" + venda.getIdVenda() + "-" + pid;
            if (custodiaRepository.findByEmpresaIdAndIdempotencyKey(empresaId, idempKey).isPresent()) {
                continue;
            }
            Produto produto = produtoRepository.findLockedByIdProdutoAndEmpresaIdAndFilialId(pid, empresaId, filialId)
                    .orElse(null);
            if (produto != null) {
                produto.setQuantidadeReservada(
                        nvl(produto.getQuantidadeReservada()).subtract(liberar).max(BigDecimal.ZERO).setScale(4, RoundingMode.HALF_UP));
                produtoRepository.save(produto);
            }
            registrarMovimento(
                    empresaId, filialId, venda.getIdVenda(), agId, pid,
                    agendamentoCancelado != null ? agendamentoCancelado.getModalidade() : ModalidadeEntrega.ENTREGA_DOMICILIO,
                    TipoMovimentoCustodia.LIBERACAO_RESERVA_PRE_CAIXA, CustodiaStatus.ESTORNADO,
                    liberar, null, "Liberacao de reserva pre-caixa ao cancelar agendamento",
                    idempKey, userLogin);
        }
    }

    private boolean isReservarPreCaixaHabilitado(Long empresaId, Long filialId) {
        if (parametroFilialRepository == null || empresaId == null || filialId == null) {
            return true;
        }
        return parametroFilialRepository.findByEmpresaIdAndFilialId(empresaId, filialId)
                .map(LogisticaParametroFilial::isReservarPreCaixa)
                .orElse(true);
    }

    @Transactional
    public void registrarBaixaRetiradaExpedicao(
            LogisticaAgendamento agendamento,
            Map<Long, BigDecimal> quantidadesEntreguesPorProduto,
            String codigoRetirada,
            String recebedorNome,
            String userLogin) {
        if (agendamento == null || agendamento.getIdLogisticaAgendamento() == null
                || quantidadesEntreguesPorProduto == null || quantidadesEntreguesPorProduto.isEmpty()) {
            return;
        }
        Long empresaId = agendamento.getEmpresaId();
        Long filialId = agendamento.getFilialId();
        Map<Long, BigDecimal> ordenado = new TreeMap<>(quantidadesEntreguesPorProduto);
        for (Map.Entry<Long, BigDecimal> entry : ordenado.entrySet()) {
            Long produtoId = entry.getKey();
            BigDecimal qtd = nvl(entry.getValue()).setScale(4, RoundingMode.HALF_UP);
            if (qtd.signum() <= 0) {
                continue;
            }
            String key = "BX-EXP-" + agendamento.getIdLogisticaAgendamento() + "-" + produtoId;
            if (custodiaRepository.findByEmpresaIdAndIdempotencyKey(empresaId, key).isEmpty()) {
                registrarMovimento(
                        empresaId, filialId, agendamento.getVendaId(),
                        agendamento.getIdLogisticaAgendamento(), produtoId,
                        ModalidadeEntrega.RETIRADA_EXPEDICAO,
                        TipoMovimentoCustodia.BAIXA_RETIRADA_EXPEDICAO, CustodiaStatus.ENTREGUE,
                        qtd, codigoRetirada,
                        "Baixa de retirada na expedicao para " + (recebedorNome != null ? recebedorNome : "cliente"),
                        key, userLogin);
            }
        }
    }

    @Transactional
    public void registrarDespachoTransito(
            Long empresaId,
            Long filialId,
            Long cargaId,
            Long ordemEntregaId,
            Long vendaId,
            Long agendamentoId,
            Long produtoId,
            BigDecimal quantidade,
            String numeroRomaneio,
            String userLogin) {
        if (vendaId == null || produtoId == null || quantidade == null || quantidade.signum() <= 0) {
            return;
        }
        String key = "DSP-CARGA-" + cargaId + "-OE-" + ordemEntregaId + "-V-" + vendaId + "-P-" + produtoId;
        if (custodiaRepository.findByEmpresaIdAndIdempotencyKey(empresaId, key).isPresent()) {
            return;
        }
        registrarMovimento(
                empresaId,
                filialId,
                vendaId,
                agendamentoId,
                produtoId,
                ModalidadeEntrega.ENTREGA_DOMICILIO,
                TipoMovimentoCustodia.DESPACHO_ROTA,
                CustodiaStatus.EM_TRANSITO,
                quantidade.setScale(4, RoundingMode.HALF_UP),
                null,
                "Saida em transito da carga " + (numeroRomaneio != null ? numeroRomaneio : "#" + cargaId)
                        + " (OE #" + ordemEntregaId + ")",
                key,
                userLogin);
    }

    @Transactional
    public void liberarSlotCapacidade(LogisticaAgendamento ag) {
        if (ag == null || ag.getCapacidadeDiaId() == null) {
            return;
        }
        capacidadeDiaRepository.findLockedByIdLogisticaCapacidadeDiaAndEmpresaIdAndFilialId(
                ag.getCapacidadeDiaId(), ag.getEmpresaId(), ag.getFilialId())
                .ifPresent(cap -> {
                    cap.setPedidosAlocados(Math.max(0, cap.getPedidosAlocados() - 1));
                    cap.setPesoAlocadoKg(nvl(cap.getPesoAlocadoKg()).subtract(nvl(ag.getPesoTotalKg()))
                            .max(BigDecimal.ZERO).setScale(4, RoundingMode.HALF_UP));
                    cap.setVolumeAlocadoM3(nvl(cap.getVolumeAlocadoM3()).subtract(nvl(ag.getVolumeTotalM3()))
                            .max(BigDecimal.ZERO).setScale(6, RoundingMode.HALF_UP));
                    capacidadeDiaRepository.save(cap);
                });
    }

    public Map<Long, BigDecimal> calcularReservasAtivasPorProduto(Long vendaId, Long empresaId, Long filialId) {
        List<LogisticaCustodiaMovimento> movs = custodiaRepository
                .findByVendaIdAndEmpresaIdAndFilialIdOrderByCriadoEmAsc(vendaId, empresaId, filialId);
        Map<Long, BigDecimal> reservas = new TreeMap<>();
        for (LogisticaCustodiaMovimento mov : movs) {
            if (mov.getTipoMovimento() == TipoMovimentoCustodia.RESERVA_PRE_CAIXA) {
                reservas.merge(mov.getProdutoId(), nvl(mov.getQuantidade()), BigDecimal::add);
            } else if (mov.getTipoMovimento() == TipoMovimentoCustodia.LIBERACAO_RESERVA_PRE_CAIXA) {
                reservas.merge(mov.getProdutoId(), nvl(mov.getQuantidade()).negate(), BigDecimal::add);
            }
        }
        reservas.entrySet().removeIf(e -> e.getValue().signum() <= 0);
        return reservas;
    }

    private LogisticaAgendamento criarEntradaExpressaExpedicao(
            Venda venda, List<ProdutoVenda> itensExpedicao, String codigoRetirada, String userLogin) {
        LogisticaAgendamento ag = new LogisticaAgendamento();
        ag.setEmpresaId(venda.getEmpresaId());
        ag.setFilialId(venda.getFilialId());
        ag.setVendaId(venda.getIdVenda());
        ag.setClienteId(venda.getCliente() != null && venda.getCliente().getIdCliente() != null
                ? venda.getCliente().getIdCliente() : 0L);
        ag.setCodigoAgendamento("EXP-" + venda.getIdVenda() + "-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase(Locale.ROOT));
        ag.setModalidade(ModalidadeEntrega.RETIRADA_EXPEDICAO);
        ag.setStatus(AgendamentoStatus.PRONTO_RETIRADA);
        ag.setDataAgendada(LocalDate.now());
        ag.setCodigoRetirada(codigoRetirada);
        ag.setDestinatarioNome(venda.getCliente() != null ? venda.getCliente().getNomeRazao() : null);
        ag.setDestinatarioTelefone(venda.getCliente() != null ? venda.getCliente().getTelefone() : null);
        ag.setCriadoPor(userLogin);

        BigDecimal pesoTotal = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        BigDecimal volTotal = BigDecimal.ZERO.setScale(6, RoundingMode.HALF_UP);
        List<LogisticaAgendamentoItem> agItens = new ArrayList<>(itensExpedicao.size());
        for (ProdutoVenda pv : itensExpedicao) {
            ModalidadeSplit split = resolverSplitItem(pv, venda);
            Produto prod = pv.getProduto();
            BigDecimal pesoItem = nvl(prod.getPesoBrutoKg()).multiply(split.expedicao).setScale(4, RoundingMode.HALF_UP);
            BigDecimal volItem = nvl(prod.getVolumeM3()).multiply(split.expedicao).setScale(6, RoundingMode.HALF_UP);
            pesoTotal = pesoTotal.add(pesoItem);
            volTotal = volTotal.add(volItem);

            LogisticaAgendamentoItem item = new LogisticaAgendamentoItem();
            item.setEmpresaId(venda.getEmpresaId());
            item.setFilialId(venda.getFilialId());
            item.setVendaId(venda.getIdVenda());
            item.setProdutoId(prod.getIdProduto());
            item.setDescricaoProduto(prod.getDescricao() != null ? prod.getDescricao() : "Produto #" + prod.getIdProduto());
            item.setUnidadeMedida(pv.getUnidadeVenda() != null ? pv.getUnidadeVenda() : "UN");
            item.setModalidade(ModalidadeEntrega.RETIRADA_EXPEDICAO);
            item.setQuantidadeSolicitada(split.expedicao);
            item.setQuantidadeAtendida(BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP));
            item.setPesoTotalKg(pesoItem);
            item.setVolumeTotalM3(volItem);
            agItens.add(item);
        }
        ag.setPesoTotalKg(pesoTotal);
        ag.setVolumeTotalM3(volTotal);
        LogisticaAgendamento saved = agendamentoRepository.save(ag);
        for (LogisticaAgendamentoItem item : agItens) {
            item.setAgendamentoId(saved.getIdLogisticaAgendamento());
        }
        agendamentoItemRepository.saveAll(agItens);
        return saved;
    }

    private void registrarMovimento(
            Long empresaId,
            Long filialId,
            Long vendaId,
            Long agendamentoId,
            Long produtoId,
            ModalidadeEntrega modalidade,
            TipoMovimentoCustodia tipo,
            CustodiaStatus status,
            BigDecimal quantidade,
            String codigoRetirada,
            String observacao,
            String idempotencyKey,
            String userLogin) {
        LogisticaCustodiaMovimento mov = new LogisticaCustodiaMovimento();
        mov.setEmpresaId(empresaId);
        mov.setFilialId(filialId);
        mov.setVendaId(vendaId);
        mov.setAgendamentoId(agendamentoId);
        mov.setProdutoId(produtoId);
        mov.setModalidade(modalidade);
        mov.setTipoMovimento(tipo);
        mov.setStatusCustodia(status);
        mov.setQuantidade(quantidade.setScale(4, RoundingMode.HALF_UP));
        mov.setCodigoRetirada(codigoRetirada);
        mov.setObservacao(observacao);
        mov.setIdempotencyKey(idempotencyKey);
        mov.setCriadoPor(userLogin);
        custodiaRepository.save(mov);
    }

    private ModalidadeSplit resolverSplitItem(ProdutoVenda pv, Venda venda) {
        BigDecimal qtdTotal = nvl(pv.getQuantidade()).setScale(4, RoundingMode.HALF_UP);
        BigDecimal im = nvl(pv.getQtdRetiradaImediata()).setScale(4, RoundingMode.HALF_UP);
        BigDecimal exp = nvl(pv.getQtdRetiradaExpedicao()).setScale(4, RoundingMode.HALF_UP);
        BigDecimal dom = nvl(pv.getQtdEntregaDomicilio()).setScale(4, RoundingMode.HALF_UP);
        if (im.add(exp).add(dom).signum() > 0) {
            return new ModalidadeSplit(im, exp, dom);
        }
        ModalidadeEntrega mod = resolverModalidadeDominanteItem(pv, venda);
        return switch (mod) {
            case RETIRADA_EXPEDICAO -> new ModalidadeSplit(BigDecimal.ZERO, qtdTotal, BigDecimal.ZERO);
            case ENTREGA_DOMICILIO -> new ModalidadeSplit(BigDecimal.ZERO, BigDecimal.ZERO, qtdTotal);
            case RETIRADA_IMEDIATA -> new ModalidadeSplit(qtdTotal, BigDecimal.ZERO, BigDecimal.ZERO);
        };
    }

    private ModalidadeEntrega resolverModalidadeDominanteItem(ProdutoVenda pv, Venda venda) {
        String raw = pv.getModalidadeEntrega() != null && !pv.getModalidadeEntrega().isBlank()
                ? pv.getModalidadeEntrega()
                : venda.getTipoEntrega();
        if (raw != null && !raw.isBlank()) {
            String upper = raw.trim().toUpperCase(Locale.ROOT);
            if ("RETIRADA_EXPEDICAO".equals(upper)) return ModalidadeEntrega.RETIRADA_EXPEDICAO;
            if ("ENTREGA_DOMICILIO".equals(upper)) return ModalidadeEntrega.ENTREGA_DOMICILIO;
        }
        return ModalidadeEntrega.RETIRADA_IMEDIATA;
    }

    private String gerarCodigoRetirada() {
        return "RET-" + UUID.randomUUID().toString().replace("-", "").substring(0, 6).toUpperCase(Locale.ROOT);
    }

    private BigDecimal nvl(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v;
    }

    private long nvlLong(Long v) {
        return v == null ? 0L : v;
    }

    private record ModalidadeSplit(BigDecimal imediata, BigDecimal expedicao, BigDecimal domicilio) {
    }
}
