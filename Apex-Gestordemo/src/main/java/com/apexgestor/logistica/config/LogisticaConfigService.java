package com.apexgestor.logistica.config;

import Model.ModalidadeEntrega;
import Model.Produto;
import Repository.ProdutoRepository;
import com.apexgestor.comercial.config.ComercialTenantSupport;
import com.apexgestor.logistica.config.LogisticaConfigDtos.ClassificarItemRequest;
import com.apexgestor.logistica.config.LogisticaConfigDtos.ClassificarItemResponse;
import com.apexgestor.logistica.config.LogisticaConfigDtos.ClassificarModalidadeRequest;
import com.apexgestor.logistica.config.LogisticaConfigDtos.ClassificarModalidadeResponse;
import com.apexgestor.logistica.config.LogisticaConfigDtos.ParametroFilialRequest;
import com.apexgestor.logistica.config.LogisticaConfigDtos.ParametroFilialResponse;
import jakarta.servlet.http.HttpServletRequest;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LogisticaConfigService {

    private final LogisticaParametroFilialRepository parametroRepository;
    private final ProdutoRepository produtoRepository;
    private final ComercialTenantSupport tenantSupport;

    public LogisticaConfigService(
            LogisticaParametroFilialRepository parametroRepository,
            ProdutoRepository produtoRepository,
            ComercialTenantSupport tenantSupport) {
        this.parametroRepository = parametroRepository;
        this.produtoRepository = produtoRepository;
        this.tenantSupport = tenantSupport;
    }

    @Transactional
    public ParametroFilialResponse obterOuInicializar(Long empresaId, Long filialId, String userLogin) {
        LogisticaParametroFilial param = parametroRepository.findByEmpresaIdAndFilialId(empresaId, filialId)
                .orElseGet(() -> {
                    LogisticaParametroFilial novo = new LogisticaParametroFilial();
                    novo.setEmpresaId(empresaId);
                    novo.setFilialId(filialId);
                    novo.setCriadoPor(userLogin);
                    return parametroRepository.save(novo);
                });
        return ParametroFilialResponse.from(param);
    }

    @Transactional
    public ParametroFilialResponse atualizar(
            ParametroFilialRequest request,
            Long empresaId,
            Long filialId,
            String userLogin,
            HttpServletRequest httpRequest) {
        LogisticaParametroFilial param = parametroRepository.findByEmpresaIdAndFilialId(empresaId, filialId)
                .orElseGet(() -> {
                    LogisticaParametroFilial novo = new LogisticaParametroFilial();
                    novo.setEmpresaId(empresaId);
                    novo.setFilialId(filialId);
                    novo.setCriadoPor(userLogin);
                    return novo;
                });

        if (request.politicaEstoque() != null && !request.politicaEstoque().isBlank()) {
            param.setPoliticaEstoque(request.politicaEstoque().trim().toUpperCase(java.util.Locale.ROOT));
        }
        if (request.reservarPreCaixa() != null) {
            param.setReservarPreCaixa(request.reservarPreCaixa());
        }
        if (request.exigirConferenciaCega() != null) {
            param.setExigirConferenciaCega(request.exigirConferenciaCega());
        }
        if (request.exigirSodSeparacaoConferencia() != null) {
            param.setExigirSodSeparacaoConferencia(request.exigirSodSeparacaoConferencia());
        }
        if (request.bloquearSobrecargaVeiculo() != null) {
            param.setBloquearSobrecargaVeiculo(request.bloquearSobrecargaVeiculo());
        }
        if (request.toleranciaSobrecargaPct() != null) {
            param.setToleranciaSobrecargaPct(request.toleranciaSobrecargaPct().setScale(2, RoundingMode.HALF_UP));
        }
        if (request.permitirAgendamentoParcial() != null) {
            param.setPermitirAgendamentoParcial(request.permitirAgendamentoParcial());
        }
        if (request.prazoMinimoHorasAgendamento() != null) {
            param.setPrazoMinimoHorasAgendamento(request.prazoMinimoHorasAgendamento());
        }
        if (request.prazoValidadeRetiradaDias() != null) {
            param.setPrazoValidadeRetiradaDias(request.prazoValidadeRetiradaDias());
        }
        if (request.slaSeparacaoMinutos() != null) {
            param.setSlaSeparacaoMinutos(request.slaSeparacaoMinutos());
        }
        if (request.slaExpedicaoMinutos() != null) {
            param.setSlaExpedicaoMinutos(request.slaExpedicaoMinutos());
        }
        if (request.pesoLimiteRetiradaImediataKg() != null) {
            param.setPesoLimiteRetiradaImediataKg(request.pesoLimiteRetiradaImediataKg().setScale(4, RoundingMode.HALF_UP));
        }
        if (request.volumeLimiteRetiradaImediataM3() != null) {
            param.setVolumeLimiteRetiradaImediataM3(request.volumeLimiteRetiradaImediataM3().setScale(6, RoundingMode.HALF_UP));
        }

        LogisticaParametroFilial saved = parametroRepository.save(param);
        tenantSupport.audit(
                "LOGISTICA_PARAMETRO_ATUALIZADO",
                "LogisticaParametroFilial",
                saved.getIdLogisticaParametroFilial(),
                null,
                "politica=" + saved.getPoliticaEstoque()
                        + ";reservarPreCaixa=" + saved.isReservarPreCaixa()
                        + ";conferenciaCega=" + saved.isExigirConferenciaCega(),
                httpRequest,
                "Atualizacao de parametros logisticos da filial.");
        return ParametroFilialResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public ClassificarModalidadeResponse classificarModalidade(
            ClassificarModalidadeRequest request,
            Long empresaId,
            Long filialId) {
        LogisticaParametroFilial param = parametroRepository.findByEmpresaIdAndFilialId(empresaId, filialId)
                .orElseGet(LogisticaParametroFilial::new);

        boolean solicitaEntrega = Boolean.TRUE.equals(request.clienteSolicitaEntrega());
        Set<Long> produtoIds = request.itens().stream()
                .map(ClassificarItemRequest::produtoId)
                .collect(Collectors.toSet());
        Map<Long, Produto> produtosPorId = produtoIds.isEmpty()
                ? Map.of()
                : produtoRepository.findByIdProdutoInAndEmpresaIdAndFilialId(produtoIds, empresaId, filialId)
                        .stream()
                        .collect(Collectors.toMap(Produto::getIdProduto, p -> p, (a, b) -> a, LinkedHashMap::new));

        List<ClassificarItemResponse> resultados = new ArrayList<>(request.itens().size());
        Set<ModalidadeEntrega> distintas = EnumSet.noneOf(ModalidadeEntrega.class);
        BigDecimal pesoPedido = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        BigDecimal volumePedido = BigDecimal.ZERO.setScale(6, RoundingMode.HALF_UP);

        for (ClassificarItemRequest itemReq : request.itens()) {
            Produto produto = produtosPorId.get(itemReq.produtoId());
            if (produto == null) {
                throw new IllegalArgumentException(
                        "Produto #" + itemReq.produtoId() + " nao encontrado no escopo da empresa/filial.");
            }

            BigDecimal qtd = itemReq.quantidade().setScale(4, RoundingMode.HALF_UP);
            BigDecimal pesoUnit = nvl(produto.getPesoBrutoKg());
            BigDecimal volUnit = resolverVolumeUnitario(produto);
            BigDecimal pesoTotal = pesoUnit.multiply(qtd).setScale(4, RoundingMode.HALF_UP);
            BigDecimal volTotal = volUnit.multiply(qtd).setScale(6, RoundingMode.HALF_UP);
            pesoPedido = pesoPedido.add(pesoTotal);
            volumePedido = volumePedido.add(volTotal);

            BigDecimal saldoVendavel = nvl(produto.getQuantidadeEstoque())
                    .subtract(nvl(produto.getQuantidadeReservada()))
                    .max(BigDecimal.ZERO)
                    .setScale(4, RoundingMode.HALF_UP);

            boolean permiteImediata = !produto.isExigeExpedicao()
                    && produto.isDisponivelAreaVenda()
                    && pesoTotal.compareTo(nvl(param.getPesoLimiteRetiradaImediataKg())) <= 0
                    && volTotal.compareTo(nvl(param.getVolumeLimiteRetiradaImediataM3())) <= 0;

            List<ModalidadeEntrega> permitidas = new ArrayList<>();
            if (permiteImediata) {
                permitidas.add(ModalidadeEntrega.RETIRADA_IMEDIATA);
            }
            permitidas.add(ModalidadeEntrega.RETIRADA_EXPEDICAO);
            permitidas.add(ModalidadeEntrega.ENTREGA_DOMICILIO);

            ModalidadeEntrega sugerida;
            String motivo;
            if (itemReq.modalidadeSolicitada() != null) {
                if (itemReq.modalidadeSolicitada() == ModalidadeEntrega.RETIRADA_IMEDIATA && !permiteImediata) {
                    sugerida = ModalidadeEntrega.RETIRADA_EXPEDICAO;
                    motivo = "Produto exige expedicao ou excede limite de peso/volume para retirada imediata no caixa.";
                } else {
                    sugerida = itemReq.modalidadeSolicitada();
                    motivo = "Modalidade selecionada pelo operador dentro das regras da filial.";
                }
            } else if (solicitaEntrega) {
                sugerida = ModalidadeEntrega.ENTREGA_DOMICILIO;
                motivo = "Pedido marcado para entrega em domicilio.";
            } else if (permiteImediata) {
                sugerida = ModalidadeEntrega.RETIRADA_IMEDIATA;
                motivo = "Item disponivel em area de venda e dentro do limite para retirada imediata.";
            } else {
                sugerida = ModalidadeEntrega.RETIRADA_EXPEDICAO;
                motivo = "Item pesado, volumoso ou restrito ao deposito; direcionado para retirada na expedicao.";
            }

            distintas.add(sugerida);
            resultados.add(new ClassificarItemResponse(
                    produto.getIdProduto(),
                    produto.getDescricao(),
                    qtd,
                    sugerida,
                    permitidas,
                    motivo,
                    pesoTotal,
                    volTotal,
                    saldoVendavel,
                    produto.isExigeExpedicao(),
                    produto.isDisponivelAreaVenda()));
        }

        ModalidadeEntrega dominante = resolverDominante(distintas);
        return new ClassificarModalidadeResponse(
                dominante,
                distintas.size() > 1,
                pesoPedido,
                volumePedido,
                resultados);
    }

    private ModalidadeEntrega resolverDominante(Set<ModalidadeEntrega> distintas) {
        if (distintas.contains(ModalidadeEntrega.ENTREGA_DOMICILIO)) {
            return ModalidadeEntrega.ENTREGA_DOMICILIO;
        }
        if (distintas.contains(ModalidadeEntrega.RETIRADA_EXPEDICAO)) {
            return ModalidadeEntrega.RETIRADA_EXPEDICAO;
        }
        return ModalidadeEntrega.RETIRADA_IMEDIATA;
    }

    private BigDecimal resolverVolumeUnitario(Produto p) {
        if (p.getVolumeM3() != null && p.getVolumeM3().signum() > 0) {
            return p.getVolumeM3();
        }
        if (p.getAlturaCm() != null && p.getLarguraCm() != null && p.getComprimentoCm() != null
                && p.getAlturaCm().signum() > 0 && p.getLarguraCm().signum() > 0 && p.getComprimentoCm().signum() > 0) {
            return p.getAlturaCm()
                    .multiply(p.getLarguraCm())
                    .multiply(p.getComprimentoCm())
                    .divide(new BigDecimal("1000000"), 6, RoundingMode.HALF_UP);
        }
        return BigDecimal.ZERO.setScale(6, RoundingMode.HALF_UP);
    }

    private BigDecimal nvl(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}
