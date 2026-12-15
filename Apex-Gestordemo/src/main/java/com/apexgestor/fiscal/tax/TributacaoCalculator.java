package com.apexgestor.fiscal.tax;

import com.apexgestor.fiscal.model.IbptTabelaTributos;
import com.apexgestor.fiscal.model.ProdutoFiscalPerfil;
import com.apexgestor.fiscal.model.RegraTributariaFiscal;
import com.apexgestor.fiscal.repository.IbptTabelaTributosRepository;
import com.apexgestor.fiscal.repository.RegraTributariaFiscalRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Service;

/**
 * Motor de calculo tributario fiscal por item:
 * - CRT 1/2/4 (Simples Nacional / MEI via CSOSN) e CRT 3 (Regime Normal via CST)
 * - ICMS proprio, reducao de BC, FCP, ICMS-ST, IPI, PIS, COFINS
 * - Lei 12.741/2012 (IBPT tributos aproximados)
 * - Reforma Tributaria (LC 214/2025 / NT 2025.002-RTC: CBS, IBS-UF, IBS-Mun, IS)
 *   estritamente a partir de regras versionadas por data de vigencia (nunca inventa aliquotas).
 */
@Service
public class TributacaoCalculator {

    private static final BigDecimal CEM = new BigDecimal("100");
    private static final Set<Integer> ORIGENS_IMPORTADAS = Set.of(1, 2, 3, 6, 7, 8);

    private final RegraTributariaFiscalRepository regraRepository;
    private final IbptTabelaTributosRepository ibptRepository;

    public TributacaoCalculator(
            RegraTributariaFiscalRepository regraRepository,
            IbptTabelaTributosRepository ibptRepository) {
        this.regraRepository = regraRepository;
        this.ibptRepository = ibptRepository;
    }

    public record ItemFiscalInput(
            Long produtoId,
            String codigoProduto,
            String gtin,
            String descricao,
            String ncm,
            String cest,
            String cfopOverride,
            Integer origemMercadoria,
            String unidadeComercial,
            BigDecimal quantidadeComercial,
            BigDecimal valorUnitarioComercial,
            BigDecimal valorDesconto,
            BigDecimal valorFrete,
            BigDecimal valorSeguro,
            BigDecimal valorOutros,
            ProdutoFiscalPerfil perfilProduto,
            BigDecimal aliqIcmsFallback,
            BigDecimal aliqIpiFallback,
            BigDecimal aliqPisFallback,
            BigDecimal aliqCofinsFallback) {
    }

    public record ItemTributadoResult(
            String cfop,
            int origemMercadoria,
            String cstIcms,
            String csosn,
            BigDecimal valorBruto,
            BigDecimal valorDesconto,
            BigDecimal valorFrete,
            BigDecimal valorSeguro,
            BigDecimal valorOutros,
            BigDecimal baseIcms,
            BigDecimal aliqIcms,
            BigDecimal valorIcms,
            BigDecimal valorFcp,
            BigDecimal baseIcmsSt,
            BigDecimal valorIcmsSt,
            String cstIpi,
            BigDecimal valorIpi,
            String cstPis,
            BigDecimal valorPis,
            String cstCofins,
            BigDecimal valorCofins,
            String cBenef,
            String cClassTrib,
            String cstIbsCbs,
            BigDecimal baseIbsCbs,
            BigDecimal aliqIbsUf,
            BigDecimal valorIbsUf,
            BigDecimal aliqIbsMun,
            BigDecimal valorIbsMun,
            BigDecimal aliqCbs,
            BigDecimal valorCbs,
            BigDecimal aliqIs,
            BigDecimal valorIs,
            BigDecimal valorIbptAprox,
            boolean incluirReformaTributariaNoXml) {
    }

    public ItemTributadoResult calcularItem(
            Long empresaId,
            Long filialId,
            int crt,
            String ufOrigem,
            String ufDestino,
            String tipoOperacao,
            LocalDate dataEmissao,
            boolean habilitarReformaTributaria,
            ItemFiscalInput input) {
        LocalDate refDate = dataEmissao != null ? dataEmissao : LocalDate.now();
        String ncmLimpo = digitsOnly(input.ncm());
        String cestLimpo = digitsOnly(nonBlank(input.cest(),
                input.perfilProduto() != null ? input.perfilProduto().getCest() : null));
        int origem = input.origemMercadoria() != null
                ? input.origemMercadoria()
                : (input.perfilProduto() != null && input.perfilProduto().getOrigemMercadoria() != null
                        ? input.perfilProduto().getOrigemMercadoria()
                        : 0);

        BigDecimal qty = nonNull(input.quantidadeComercial(), BigDecimal.ONE);
        BigDecimal unitVal = nonNull(input.valorUnitarioComercial(), BigDecimal.ZERO);
        BigDecimal vBruto = qty.multiply(unitVal).setScale(2, RoundingMode.HALF_UP);
        BigDecimal vDesc = nonNull(input.valorDesconto(), BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
        BigDecimal vFrete = nonNull(input.valorFrete(), BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
        BigDecimal vSeguro = nonNull(input.valorSeguro(), BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
        BigDecimal vOutro = nonNull(input.valorOutros(), BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);

        BigDecimal baseLiquida = vBruto.subtract(vDesc).add(vFrete).add(vSeguro).add(vOutro).max(BigDecimal.ZERO);

        Optional<RegraTributariaFiscal> regraOpt = resolverRegra(
                empresaId, filialId, crt, tipoOperacao, ufOrigem, ufDestino, ncmLimpo, cestLimpo, refDate);

        String cfop = resolverCfop(input.cfopOverride(), regraOpt.orElse(null), ufOrigem, ufDestino);

        String cstIcms = null;
        String csosn = null;
        BigDecimal aliqIcms = BigDecimal.ZERO;
        BigDecimal reducaoBc = BigDecimal.ZERO;
        BigDecimal aliqFcp = BigDecimal.ZERO;
        BigDecimal mvaSt = BigDecimal.ZERO;
        BigDecimal aliqSt = BigDecimal.ZERO;

        String cstIpi = "99";
        BigDecimal aliqIpi = BigDecimal.ZERO;
        String cstPis = (crt == 1 || crt == 2 || crt == 4) ? "49" : "01";
        BigDecimal aliqPis = BigDecimal.ZERO;
        String cstCofins = (crt == 1 || crt == 2 || crt == 4) ? "49" : "01";
        BigDecimal aliqCofins = BigDecimal.ZERO;
        String cBenef = input.perfilProduto() != null ? input.perfilProduto().getCBenef() : null;

        String cClassTrib = input.perfilProduto() != null ? input.perfilProduto().getCClassTrib() : null;
        String cstIbsCbs = input.perfilProduto() != null ? input.perfilProduto().getCstIbsCbs() : null;
        BigDecimal aliqIbsUf = BigDecimal.ZERO;
        BigDecimal aliqIbsMun = BigDecimal.ZERO;
        BigDecimal aliqCbs = BigDecimal.ZERO;
        BigDecimal aliqIs = BigDecimal.ZERO;

        if (regraOpt.isPresent()) {
            RegraTributariaFiscal regra = regraOpt.get();
            cstIcms = regra.getCstIcms();
            csosn = regra.getCsosn();
            aliqIcms = nonNull(regra.getAliqIcms(), BigDecimal.ZERO);
            reducaoBc = nonNull(regra.getReducaoBcIcms(), BigDecimal.ZERO);
            aliqFcp = nonNull(regra.getAliqFcp(), BigDecimal.ZERO);
            mvaSt = nonNull(regra.getMvaSt(), BigDecimal.ZERO);
            aliqSt = nonNull(regra.getAliqIcmsSt(), BigDecimal.ZERO);

            cstIpi = nonBlank(regra.getCstIpi(), cstIpi);
            aliqIpi = nonNull(regra.getAliqIpi(), BigDecimal.ZERO);
            cstPis = nonBlank(regra.getCstPis(), cstPis);
            aliqPis = nonNull(regra.getAliqPis(), BigDecimal.ZERO);
            cstCofins = nonBlank(regra.getCstCofins(), cstCofins);
            aliqCofins = nonNull(regra.getAliqCofins(), BigDecimal.ZERO);
            cBenef = nonBlank(regra.getCBenef(), cBenef);

            cClassTrib = nonBlank(regra.getCClassTrib(), cClassTrib);
            cstIbsCbs = nonBlank(regra.getCstIbsCbs(), cstIbsCbs);
            aliqIbsUf = nonNull(regra.getAliqIbsUf(), BigDecimal.ZERO);
            aliqIbsMun = nonNull(regra.getAliqIbsMun(), BigDecimal.ZERO);
            aliqCbs = nonNull(regra.getAliqCbs(), BigDecimal.ZERO);
            aliqIs = nonNull(regra.getAliqIs(), BigDecimal.ZERO);
        } else {
            if (input.perfilProduto() != null) {
                cstIcms = input.perfilProduto().getCstIcms();
                csosn = input.perfilProduto().getCsosn();
                cstIpi = nonBlank(input.perfilProduto().getCstIpi(), cstIpi);
                cstPis = nonBlank(input.perfilProduto().getCstPis(), cstPis);
                cstCofins = nonBlank(input.perfilProduto().getCstCofins(), cstCofins);
            }
            if (crt == 1 || crt == 2 || crt == 4) {
                csosn = nonBlank(csosn, "102");
            } else {
                cstIcms = nonBlank(cstIcms, "00");
                aliqIcms = nonNull(input.aliqIcmsFallback(), BigDecimal.ZERO);
                aliqIpi = nonNull(input.aliqIpiFallback(), BigDecimal.ZERO);
                aliqPis = nonNull(input.aliqPisFallback(), BigDecimal.ZERO);
                aliqCofins = nonNull(input.aliqCofinsFallback(), BigDecimal.ZERO);
            }
        }

        // Normalizacao CRT vs CST/CSOSN
        if (crt == 1 || crt == 2 || crt == 4) {
            csosn = nonBlank(csosn, "102");
            cstIcms = null;
        } else {
            cstIcms = nonBlank(cstIcms, "00");
            csosn = null;
        }

        // Calculo ICMS proprio e FCP
        BigDecimal fatorReducao = CEM.subtract(reducaoBc).max(BigDecimal.ZERO).divide(CEM, 6, RoundingMode.HALF_UP);
        BigDecimal baseIcms = (aliqIcms.compareTo(BigDecimal.ZERO) > 0 || "00".equals(cstIcms) || "20".equals(cstIcms))
                ? baseLiquida.multiply(fatorReducao).setScale(2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        BigDecimal valorIcms = percentual(baseIcms, aliqIcms);
        BigDecimal valorFcp = percentual(baseIcms, aliqFcp);

        // Calculo ICMS-ST
        BigDecimal baseIcmsSt = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        BigDecimal valorIcmsSt = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        if (aliqSt.compareTo(BigDecimal.ZERO) > 0) {
            BigDecimal fatorMva = BigDecimal.ONE.add(mvaSt.divide(CEM, 6, RoundingMode.HALF_UP));
            baseIcmsSt = baseLiquida.multiply(fatorMva).setScale(2, RoundingMode.HALF_UP);
            BigDecimal stBruto = percentual(baseIcmsSt, aliqSt);
            valorIcmsSt = stBruto.subtract(valorIcms).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
        }

        BigDecimal valorIpi = percentual(baseLiquida, aliqIpi);
        BigDecimal valorPis = percentual(baseLiquida, aliqPis);
        BigDecimal valorCofins = percentual(baseLiquida, aliqCofins);

        // Reforma Tributaria (NT 2025.002-RTC): estritamente configurada na regra/perfil vigente
        boolean incluirRtc = habilitarReformaTributaria
                && (cstIbsCbs != null || cClassTrib != null
                        || aliqIbsUf.compareTo(BigDecimal.ZERO) > 0
                        || aliqIbsMun.compareTo(BigDecimal.ZERO) > 0
                        || aliqCbs.compareTo(BigDecimal.ZERO) > 0
                        || aliqIs.compareTo(BigDecimal.ZERO) > 0);
        BigDecimal baseIbsCbs = incluirRtc ? baseLiquida : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        BigDecimal valorIbsUf = incluirRtc ? percentual(baseIbsCbs, aliqIbsUf) : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        BigDecimal valorIbsMun = incluirRtc ? percentual(baseIbsCbs, aliqIbsMun) : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        BigDecimal valorCbs = incluirRtc ? percentual(baseIbsCbs, aliqCbs) : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        boolean sujeitoIs = input.perfilProduto() != null && input.perfilProduto().isSujeitoImpostoSeletivo();
        BigDecimal valorIs = (incluirRtc && (sujeitoIs || aliqIs.compareTo(BigDecimal.ZERO) > 0))
                ? percentual(baseLiquida, aliqIs)
                : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

        BigDecimal valorIbpt = calcularIbpt(ncmLimpo,
                input.perfilProduto() != null ? input.perfilProduto().getExTipi() : "",
                ufOrigem, refDate, baseLiquida, origem);

        return new ItemTributadoResult(
                cfop,
                origem,
                cstIcms,
                csosn,
                vBruto,
                vDesc,
                vFrete,
                vSeguro,
                vOutro,
                baseIcms,
                aliqIcms,
                valorIcms,
                valorFcp,
                baseIcmsSt,
                valorIcmsSt,
                cstIpi,
                valorIpi,
                cstPis,
                valorPis,
                cstCofins,
                valorCofins,
                cBenef,
                cClassTrib,
                cstIbsCbs,
                baseIbsCbs,
                aliqIbsUf,
                valorIbsUf,
                aliqIbsMun,
                valorIbsMun,
                aliqCbs,
                valorCbs,
                aliqIs,
                valorIs,
                valorIbpt,
                incluirRtc);
    }

    private Optional<RegraTributariaFiscal> resolverRegra(
            Long empresaId,
            Long filialId,
            int crt,
            String tipoOperacao,
            String ufOrigem,
            String ufDestino,
            String ncm,
            String cest,
            LocalDate refDate) {
        List<RegraTributariaFiscal> candidatas = regraRepository
                .findByEmpresaIdAndFilialIdAndAtivoTrueOrderByPrioridadeAscIdRegraTributariaAsc(empresaId, filialId);
        return candidatas.stream()
                .filter(r -> r.getRegimeTributario() != null && r.getRegimeTributario() == crt)
                .filter(r -> r.getTipoOperacao() != null && r.getTipoOperacao().equalsIgnoreCase(tipoOperacao))
                .filter(r -> !refDate.isBefore(r.getVigenciaInicio()))
                .filter(r -> r.getVigenciaFim() == null || !refDate.isAfter(r.getVigenciaFim()))
                .filter(r -> isBlank(r.getUfOrigem()) || r.getUfOrigem().equalsIgnoreCase(ufOrigem))
                .filter(r -> isBlank(r.getUfDestino()) || r.getUfDestino().equalsIgnoreCase(ufDestino))
                .filter(r -> isBlank(r.getNcmPrefixo()) || (!ncm.isEmpty() && ncm.startsWith(r.getNcmPrefixo().trim())))
                .filter(r -> isBlank(r.getCest()) || r.getCest().equals(cest))
                .min(Comparator
                        .comparingInt(RegraTributariaFiscal::getPrioridade)
                        .thenComparingInt(r -> isBlank(r.getNcmPrefixo()) ? 0 : -r.getNcmPrefixo().trim().length()));
    }

    private BigDecimal calcularIbpt(
            String ncm,
            String exTipi,
            String uf,
            LocalDate refDate,
            BigDecimal baseValor,
            int origem) {
        if (ncm == null || ncm.isBlank() || uf == null || uf.isBlank()) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        String ex = exTipi == null ? "" : exTipi.trim();
        Optional<IbptTabelaTributos> opt = ibptRepository
                .findFirstByNcmAndExTipiAndUfAndVigenciaInicioLessThanEqualAndVigenciaFimGreaterThanEqualOrderByVigenciaInicioDesc(
                        ncm, ex, uf.trim().toUpperCase(), refDate, refDate);
        if (opt.isEmpty() && !ex.isEmpty()) {
            opt = ibptRepository
                    .findFirstByNcmAndExTipiAndUfAndVigenciaInicioLessThanEqualAndVigenciaFimGreaterThanEqualOrderByVigenciaInicioDesc(
                            ncm, "", uf.trim().toUpperCase(), refDate, refDate);
        }
        if (opt.isEmpty()) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        IbptTabelaTributos ibpt = opt.get();
        BigDecimal federal = ORIGENS_IMPORTADAS.contains(origem)
                ? nonNull(ibpt.getAliqImportadosFederal(), BigDecimal.ZERO)
                : nonNull(ibpt.getAliqNacionalFederal(), BigDecimal.ZERO);
        BigDecimal totalAliq = federal
                .add(nonNull(ibpt.getAliqEstadual(), BigDecimal.ZERO))
                .add(nonNull(ibpt.getAliqMunicipal(), BigDecimal.ZERO));
        return percentual(baseValor, totalAliq);
    }

    private String resolverCfop(String cfopOverride, RegraTributariaFiscal regra, String ufOrigem, String ufDestino) {
        if (cfopOverride != null && cfopOverride.replaceAll("\\D", "").length() == 4) {
            return cfopOverride.replaceAll("\\D", "");
        }
        if (regra != null && regra.getCfop() != null && regra.getCfop().length() == 4) {
            return regra.getCfop();
        }
        boolean interestadual = ufOrigem != null && ufDestino != null
                && !ufOrigem.trim().equalsIgnoreCase(ufDestino.trim());
        return interestadual ? "6102" : "5102";
    }

    private static BigDecimal percentual(BigDecimal base, BigDecimal aliqPercent) {
        if (base == null || aliqPercent == null
                || base.compareTo(BigDecimal.ZERO) <= 0
                || aliqPercent.compareTo(BigDecimal.ZERO) <= 0) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        return base.multiply(aliqPercent).divide(CEM, 2, RoundingMode.HALF_UP);
    }

    private static BigDecimal nonNull(BigDecimal value, BigDecimal fallback) {
        return value != null ? value : fallback;
    }

    private static String nonBlank(String primary, String fallback) {
        return (primary != null && !primary.isBlank()) ? primary.trim() : fallback;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static String digitsOnly(String value) {
        return value == null ? "" : value.replaceAll("\\D", "");
    }
}
