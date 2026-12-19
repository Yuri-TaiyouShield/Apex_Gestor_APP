package com.apexgestor.financeiro.indicadores;

import static com.apexgestor.financeiro.indicadores.IndicadoresMathSupport.*;

import DTO.AdmCalcRequestDTO;
import DTO.AplicarPrecoProdutoRequestDTO;
import DTO.CategoriaResumoDTO;
import DTO.FornecedorResumoDTO;
import DTO.ProdutoResponseDTO;
import DTO.SimulacaoPrecificacaoRequestDTO;
import DTO.SimulacaoPrecificacaoResponseDTO;
import Model.ParametroInteligenciaAdministrativa;
import Model.Produto;
import Repository.ProdutoRepository;
import Service.AdmCalcEngine;
import jakarta.persistence.EntityNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/**
 * Motor de simulacao de precificacao/markup e aplicacao autorizada de preco de venda.
 */
@Component
public class PrecificacaoSimulacaoService {

    private final AdmCalcEngine admCalcEngine;
    private final ProdutoRepository produtoRepository;
    private final BalancoParametroService balancoParametroService;

    public PrecificacaoSimulacaoService(
            AdmCalcEngine admCalcEngine,
            ProdutoRepository produtoRepository,
            BalancoParametroService balancoParametroService) {
        this.admCalcEngine = admCalcEngine;
        this.produtoRepository = produtoRepository;
        this.balancoParametroService = balancoParametroService;
    }

    public SimulacaoPrecificacaoResponseDTO simularPrecificacao(
            SimulacaoPrecificacaoRequestDTO body,
            Long empresaId,
            Long filialId) {
        requireTenant(empresaId, filialId);
        if (body == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Payload de simulacao de precificacao nao pode ser nulo.");
        }
        ParametroInteligenciaAdministrativa param = balancoParametroService.obterOuCriarParametrosEmMemoria(empresaId, filialId);

        Produto produto = null;
        if (body.produtoId() != null) {
            produto = produtoRepository.findById(body.produtoId())
                    .filter(p -> Objects.equals(p.getEmpresaId(), empresaId) && Objects.equals(p.getFilialId(), filialId))
                    .orElseThrow(() -> new EntityNotFoundException("Produto nao encontrado no escopo da empresa/filial."));
        }
        return executarSimulacaoPrecificacao(body, param, produto);
    }

    public SimulacaoPrecificacaoResponseDTO calcularPrecificacaoPadrao(
            List<Long> filiaisEscopo,
            ParametroInteligenciaAdministrativa param,
            DadosOperacionaisEscopo dadosEscopo) {
        Produto prodRef = null;
        for (Long fId : filiaisEscopo) {
            List<Produto> prods = dadosEscopo.produtosPorFilial().getOrDefault(fId, List.of());
            prodRef = prods.stream()
                    .filter(p -> p.getStatus() == 1 && p.getCusto() != null && p.getCusto().compareTo(BigDecimal.ZERO) > 0)
                    .findFirst()
                    .orElse(null);
            if (prodRef != null) {
                break;
            }
        }

        SimulacaoPrecificacaoRequestDTO req = new SimulacaoPrecificacaoRequestDTO(
                prodRef != null ? prodRef.getIdProduto() : null,
                prodRef != null ? prodRef.getCusto() : new BigDecimal("50.00"),
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                param.getAliquotaTributosVendaPadrao(),
                param.getTaxaCartaoMediaPadrao(),
                param.getComissaoVendaPadrao(),
                param.getFreteVariavelVendaPadrao(),
                BigDecimal.ZERO,
                param.getMarkupMargemDesejadaPadrao(),
                prodRef != null ? prodRef.getValorVenda() : null,
                new BigDecimal("10.00"),
                new BigDecimal("5.00"));
        return executarSimulacaoPrecificacao(req, param, prodRef);
    }

    public ProdutoResponseDTO aplicarPrecoProdutoAutorizado(
            AplicarPrecoProdutoRequestDTO body,
            Long empresaId,
            Long filialId,
            HttpServletRequest request) {
        requireTenant(empresaId, filialId);
        if (body == null || body.produtoId() == null || body.novoValorVenda() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Produto e novoValorVenda sao obrigatorios.");
        }
        Produto produto = produtoRepository.findByIdProdutoAndEmpresaIdAndFilialId(body.produtoId(), empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Produto nao encontrado no escopo da empresa/filial."));

        BigDecimal precoAnterior = nvl(produto.getValorVenda());
        BigDecimal novoPreco = scale2(positive(body.novoValorVenda(), "novoValorVenda"));
        produto.setValorVenda(novoPreco);
        if (body.novaMargemPercentual() != null) {
            produto.setMargem(scale2(nonNegative(body.novaMargemPercentual(), "novaMargemPercentual")));
        } else if (produto.getCusto() != null && produto.getCusto().compareTo(BigDecimal.ZERO) > 0) {
            BigDecimal margemSobrePrecoVenda = novoPreco.subtract(produto.getCusto())
                    .divide(novoPreco, MC)
                    .multiply(CEM, MC);
            produto.setMargem(scale2(margemSobrePrecoVenda.max(BigDecimal.ZERO)));
        }

        Produto salvo = produtoRepository.save(produto);
        balancoParametroService.registrarAuditoria(
                "PRECO_PRODUTO_ATUALIZADO_MOTOR_PRECIFICACAO",
                "Produto",
                salvo.getIdProduto(),
                "precoAnterior=" + precoAnterior + ";novoPreco=" + novoPreco + ";justificativa=" + body.justificativa(),
                "Aplicacao autorizada de preco calculado no motor de precificacao inteligente.",
                empresaId,
                filialId,
                request);

        return new ProdutoResponseDTO(
                salvo.getIdProduto(),
                salvo.getDescricao(),
                salvo.getCusto(),
                salvo.getCodigoBarras(),
                salvo.getCodigoInterno(),
                salvo.getCodigoOriginal(),
                salvo.getMarca(),
                salvo.getGrupo(),
                salvo.getSubgrupo(),
                salvo.getUnidadeMedida(),
                salvo.getEmbalagem(),
                salvo.getDataAquisicao(),
                salvo.getQuantidadeEstoque(),
                salvo.getEstoqueMinimo(),
                salvo.getValorVenda(),
                salvo.getMargem(),
                salvo.getLocalizacao(),
                salvo.getSituacaoFiscal(),
                salvo.getNcm(),
                salvo.getCfop(),
                salvo.getIcms(),
                salvo.getIpi(),
                salvo.getPis(),
                salvo.getCofins(),
                salvo.getObservacoes(),
                salvo.getStatus(),
                salvo.getEmpresaId(),
                salvo.getFilialId(),
                salvo.getFornecedor() != null
                        ? new FornecedorResumoDTO(
                                salvo.getFornecedor().getIdFornecedor(),
                                salvo.getFornecedor().getRazaoSocial(),
                                salvo.getFornecedor().getNomeFantasia(),
                                salvo.getFornecedor().getCnpj(),
                                salvo.getFornecedor().getTelefone())
                        : null,
                salvo.getCategoria() != null
                        ? new CategoriaResumoDTO(
                                salvo.getCategoria().getIdCategoria(),
                                salvo.getCategoria().getDescricao(),
                                salvo.getCategoria().getStatus())
                        : null);
    }

    private SimulacaoPrecificacaoResponseDTO executarSimulacaoPrecificacao(
            SimulacaoPrecificacaoRequestDTO body,
            ParametroInteligenciaAdministrativa param,
            Produto produto) {

        BigDecimal custoBase = body.custoAquisicaoBase() != null
                ? nonNegative(body.custoAquisicaoBase(), "custoAquisicaoBase")
                : (produto != null ? nvl(produto.getCusto()) : new BigDecimal("50.00"));
        BigDecimal freteCompra = nvl(nonNegative(body.freteCompraValor(), "freteCompraValor"));
        BigDecimal seguroCompra = nvl(nonNegative(body.seguroCompraValor(), "seguroCompraValor"));
        BigDecimal impNaoRec = nvl(nonNegative(body.impostosNaoRecuperaveisValor(), "impostosNaoRecuperaveisValor"));
        BigDecimal despAcess = nvl(nonNegative(body.despesasAcessoriasValor(), "despesasAcessoriasValor"));

        BigDecimal custoEfetivo = scale2(custoBase.add(freteCompra).add(seguroCompra).add(impNaoRec).add(despAcess));
        if (custoEfetivo.compareTo(BigDecimal.ZERO) <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "O custo de aquisicao efetivo deve ser maior que zero.");
        }

        BigDecimal aliqTribVenda = body.aliquotaTributosVendaPercentual() != null
                ? nonNegative(body.aliquotaTributosVendaPercentual(), "aliquotaTributosVendaPercentual")
                : (produto != null && somarImpostosProduto(produto).compareTo(BigDecimal.ZERO) > 0
                        ? somarImpostosProduto(produto)
                        : nvl(param.getAliquotaTributosVendaPadrao()));
        BigDecimal taxaCartao = body.taxaCartaoPercentual() != null
                ? nonNegative(body.taxaCartaoPercentual(), "taxaCartaoPercentual")
                : nvl(param.getTaxaCartaoMediaPadrao());
        BigDecimal comissao = body.comissaoVendaPercentual() != null
                ? nonNegative(body.comissaoVendaPercentual(), "comissaoVendaPercentual")
                : nvl(param.getComissaoVendaPadrao());
        BigDecimal freteVenda = body.freteVendaVariavelPercentual() != null
                ? nonNegative(body.freteVendaVariavelPercentual(), "freteVendaVariavelPercentual")
                : nvl(param.getFreteVariavelVendaPadrao());
        BigDecimal outrasVar = nvl(nonNegative(body.outrasDespesasVariaveisPercentual(), "outrasDespesasVariaveisPercentual"));

        BigDecimal dvTotalPct = scale2(aliqTribVenda.add(taxaCartao).add(comissao).add(freteVenda).add(outrasVar));
        BigDecimal margemDesejadaPct = body.margemLucroDesejadaPercentual() != null
                ? nonNegative(body.margemLucroDesejadaPercentual(), "margemLucroDesejadaPercentual")
                : nvl(param.getMarkupMargemDesejadaPadrao());
        margemDesejadaPct = scale2(margemDesejadaPct);

        BigDecimal somaTaxasEMargemPct = dvTotalPct.add(margemDesejadaPct);
        if (dvTotalPct.compareTo(CEM) >= 0 || somaTaxasEMargemPct.compareTo(CEM) >= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "A soma das despesas variaveis de venda (" + dvTotalPct + "%) e da margem desejada ("
                            + margemDesejadaPct + "%) nao pode ser igual ou superior a 100%.");
        }

        Map<String, BigDecimal> calcMarkup = admCalcEngine.calculate(new AdmCalcRequestDTO(
                null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null,
                custoEfetivo,
                BigDecimal.ONE,
                somaTaxasEMargemPct,
                null, null, null, null, null, null, null,
                "PERCENTUAL"));

        BigDecimal markupDivisor = BigDecimal.ONE.subtract(somaTaxasEMargemPct.divide(CEM, MC)).setScale(4, RoundingMode.HALF_UP);
        BigDecimal markupMultiplicador = BigDecimal.ONE.divide(markupDivisor, MC).setScale(4, RoundingMode.HALF_UP);
        BigDecimal precoRecomendado = scale2(calcMarkup.getOrDefault("precoMarkup", custoEfetivo.divide(markupDivisor, MC)));

        BigDecimal divisorMinimo = BigDecimal.ONE.subtract(dvTotalPct.divide(CEM, MC));
        BigDecimal precoMinimo = scale2(custoEfetivo.divide(divisorMinimo, MC));

        BigDecimal precoAtual = body.precoPraticadoAtual() != null
                ? nonNegative(body.precoPraticadoAtual(), "precoPraticadoAtual")
                : (produto != null && produto.getValorVenda() != null ? produto.getValorVenda() : precoRecomendado);
        precoAtual = scale2(precoAtual);

        BigDecimal receitaLiquidaVarPrecoAtual = precoAtual.multiply(divisorMinimo, MC);
        BigDecimal margemRealAtualValor = scale2(receitaLiquidaVarPrecoAtual.subtract(custoEfetivo));
        BigDecimal margemRealAtualPct = precoAtual.compareTo(BigDecimal.ZERO) > 0
                ? scale2(margemRealAtualValor.divide(precoAtual, MC).multiply(CEM, MC))
                : ZERO;
        BigDecimal markupRealAtual = scale2(precoAtual.divide(custoEfetivo, MC));

        BigDecimal descPromoPct = scale2(nvl(nonNegative(body.descontoPromocionalSimuladoPercentual(), "descontoPromocionalSimuladoPercentual")));
        if (descPromoPct.compareTo(CEM) >= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "O desconto promocional simulado deve ser menor que 100%.");
        }
        BigDecimal precoPromo = scale2(precoAtual.multiply(BigDecimal.ONE.subtract(descPromoPct.divide(CEM, MC)), MC));
        BigDecimal margemPromoValor = scale2(precoPromo.multiply(divisorMinimo, MC).subtract(custoEfetivo));
        BigDecimal margemPromoPct = precoPromo.compareTo(BigDecimal.ZERO) > 0
                ? scale2(margemPromoValor.divide(precoPromo, MC).multiply(CEM, MC))
                : ZERO;

        BigDecimal aumentoVolumeNecessarioPct = null;
        if (descPromoPct.compareTo(BigDecimal.ZERO) > 0
                && margemRealAtualValor.compareTo(BigDecimal.ZERO) > 0
                && margemPromoValor.compareTo(BigDecimal.ZERO) > 0
                && margemRealAtualValor.compareTo(margemPromoValor) > 0) {
            aumentoVolumeNecessarioPct = scale2(
                    margemRealAtualValor.divide(margemPromoValor, MC).subtract(BigDecimal.ONE).multiply(CEM, MC));
        }

        BigDecimal varCustoPct = scale2(nvl(body.variacaoCustoSimuladaPercentual()));
        BigDecimal custoReajustado = scale2(custoEfetivo.multiply(BigDecimal.ONE.add(varCustoPct.divide(CEM, MC)), MC).max(new BigDecimal("0.01")));
        BigDecimal precoRecAposReajuste = scale2(custoReajustado.divide(markupDivisor, MC));
        BigDecimal margemMantendoPrecoAtualValor = precoAtual.multiply(divisorMinimo, MC).subtract(custoReajustado);
        BigDecimal margemMantendoPrecoAtualPct = precoAtual.compareTo(BigDecimal.ZERO) > 0
                ? scale2(margemMantendoPrecoAtualValor.divide(precoAtual, MC).multiply(CEM, MC))
                : ZERO;

        String situacaoPreco;
        if (precoAtual.compareTo(precoMinimo) < 0) {
            situacaoPreco = "ABAIXO_PRECO_MINIMO_PREJUIZO";
        } else if (precoAtual.compareTo(precoRecomendado) < 0) {
            situacaoPreco = "ABAIXO_MARGEM_DESEJADA";
        } else {
            situacaoPreco = "ADEQUADO_ACIMA_RECOMENDADO";
        }

        String explicacaoMarkupVsMargem = "Markup (" + markupMultiplicador + "x sobre o custo de R$ " + custoEfetivo
                + ") e o fator multiplicador aplicado ao custo para formar o preco de venda (R$ " + precoRecomendado
                + "). Margem sobre a venda (" + margemDesejadaPct + "%) e a fatia do preco final que sobra livre apos pagar o custo ("
                + custoEfetivo + ") e todas as despesas variaveis de venda (" + dvTotalPct + "%).";

        List<String> recs = new ArrayList<>();
        if ("ABAIXO_PRECO_MINIMO_PREJUIZO".equals(situacaoPreco)) {
            recs.add("Alerta Critico: o preco atual (R$ " + precoAtual + ") esta abaixo do Preco Minimo de Equilibrio (R$ "
                    + precoMinimo + "). Cada unidade vendida gera prejuizo direto de R$ " + margemRealAtualValor.abs() + ".");
        } else if ("ABAIXO_MARGEM_DESEJADA".equals(situacaoPreco)) {
            recs.add("Atencao: o preco atual (R$ " + precoAtual + ") cobre o custo e impostos/taxas, mas entrega margem real de "
                    + margemRealAtualPct + "%, inferior a meta de " + margemDesejadaPct + "% (Preco Recomendado: R$ " + precoRecomendado + ").");
        } else {
            recs.add("Preco saudavel: o preco praticado (R$ " + precoAtual + ") garante margem real de "
                    + margemRealAtualPct + "% (R$ " + margemRealAtualValor + " por unidade).");
        }
        if (aumentoVolumeNecessarioPct != null) {
            recs.add("Para conceder desconto promocional de " + descPromoPct + "% (preco R$ " + precoPromo
                    + "), sera necessario vender " + aumentoVolumeNecessarioPct + "% a mais em quantidade para gerar a mesma contribuicao em R$.");
        } else if (descPromoPct.compareTo(BigDecimal.ZERO) > 0 && margemPromoValor.compareTo(BigDecimal.ZERO) <= 0) {
            recs.add("Inviavel: um desconto de " + descPromoPct + "% reduz o preco para R$ " + precoPromo
                    + ", tornando a margem unitaria negativa (R$ " + margemPromoValor + ").");
        }

        return new SimulacaoPrecificacaoResponseDTO(
                produto != null ? produto.getIdProduto() : null,
                produto != null ? produto.getDescricao() : "Simulacao Livre de Formacao de Preco",
                scale2(custoBase), custoEfetivo, dvTotalPct, margemDesejadaPct,
                markupDivisor, markupMultiplicador, precoMinimo, precoRecomendado, precoAtual,
                margemRealAtualValor, margemRealAtualPct, markupRealAtual,
                precoPromo, margemPromoValor, margemPromoPct, aumentoVolumeNecessarioPct,
                custoReajustado, precoRecAposReajuste, margemMantendoPrecoAtualPct,
                situacaoPreco, explicacaoMarkupVsMargem, recs, true);
    }
}
