package com.apexgestor.fiscal.service;

import Model.Filial;
import Repository.FilialRepository;
import com.apexgestor.fiscal.domain.UfIbgeRegistry;
import com.apexgestor.fiscal.dto.FiscalDtos.ConfiguracaoFiscalRequest;
import com.apexgestor.fiscal.dto.FiscalDtos.ConfiguracaoFiscalResponse;
import com.apexgestor.fiscal.dto.FiscalDtos.ProdutoFiscalPerfilRequest;
import com.apexgestor.fiscal.dto.FiscalDtos.RegraTributariaRequest;
import com.apexgestor.fiscal.model.AmbienteFiscal;
import com.apexgestor.fiscal.model.ConfiguracaoFiscalFilial;
import com.apexgestor.fiscal.model.ProdutoFiscalPerfil;
import com.apexgestor.fiscal.model.ProvedorFiscalTipo;
import com.apexgestor.fiscal.model.RegraTributariaFiscal;
import com.apexgestor.fiscal.repository.ConfiguracaoFiscalFilialRepository;
import com.apexgestor.fiscal.repository.ProdutoFiscalPerfilRepository;
import com.apexgestor.fiscal.repository.RegraTributariaFiscalRepository;
import com.apexgestor.fiscal.vault.FiscalCryptoVaultService;
import com.apexgestor.fiscal.vault.FiscalCryptoVaultService.EncryptedBlob;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Gerenciamento de configuracoes fiscais por filial, perfis fiscais de produto
 * e matriz tributaria configuravel (incluindo Reforma Tributaria NT 2025.002-RTC).
 */
@Service
public class ConfiguracaoFiscalService {

    private final ConfiguracaoFiscalFilialRepository configRepository;
    private final ProdutoFiscalPerfilRepository produtoFiscalRepository;
    private final RegraTributariaFiscalRepository regraRepository;
    private final FilialRepository filialRepository;
    private final FiscalCryptoVaultService cryptoVault;

    public ConfiguracaoFiscalService(
            ConfiguracaoFiscalFilialRepository configRepository,
            ProdutoFiscalPerfilRepository produtoFiscalRepository,
            RegraTributariaFiscalRepository regraRepository,
            FilialRepository filialRepository,
            FiscalCryptoVaultService cryptoVault) {
        this.configRepository = configRepository;
        this.produtoFiscalRepository = produtoFiscalRepository;
        this.regraRepository = regraRepository;
        this.filialRepository = filialRepository;
        this.cryptoVault = cryptoVault;
    }

    @Transactional(readOnly = true)
    public ConfiguracaoFiscalResponse buscarConfiguracao(Long empresaId, Long filialId) {
        validarFilial(empresaId, filialId);
        ConfiguracaoFiscalFilial cfg = configRepository.findByEmpresaIdAndFilialId(empresaId, filialId)
                .orElseGet(() -> defaultConfig(empresaId, filialId));
        return toResponse(cfg);
    }

    @Transactional
    public ConfiguracaoFiscalResponse salvarConfiguracao(
            Long empresaId,
            Long filialId,
            ConfiguracaoFiscalRequest req,
            String actorLogin) {
        validarFilial(empresaId, filialId);
        ConfiguracaoFiscalFilial cfg = configRepository.findByEmpresaIdAndFilialId(empresaId, filialId)
                .orElseGet(() -> defaultConfig(empresaId, filialId));

        if (req.crt() != null) {
            cfg.setCrt(req.crt());
        }
        if (req.inscricaoMunicipal() != null) {
            cfg.setInscricaoMunicipal(trimOrNull(req.inscricaoMunicipal()));
        }
        if (req.cnae() != null) {
            cfg.setCnae(trimOrNull(req.cnae()));
        }
        if (req.uf() != null && !req.uf().isBlank()) {
            UfIbgeRegistry.resolve(req.uf());
            cfg.setUf(req.uf().trim().toUpperCase());
        }
        if (req.codigoMunicipioIbge() != null) {
            cfg.setCodigoMunicipioIbge(req.codigoMunicipioIbge().replaceAll("\\D", ""));
        }
        if (req.cep() != null) {
            cfg.setCep(trimOrNull(req.cep()));
        }
        if (req.logradouro() != null) {
            cfg.setLogradouro(trimOrNull(req.logradouro()));
        }
        if (req.numero() != null) {
            cfg.setNumero(trimOrNull(req.numero()));
        }
        if (req.complemento() != null) {
            cfg.setComplemento(trimOrNull(req.complemento()));
        }
        if (req.bairro() != null) {
            cfg.setBairro(trimOrNull(req.bairro()));
        }
        if (req.cidade() != null) {
            cfg.setCidade(trimOrNull(req.cidade()));
        }
        if (req.ambienteFiscal() != null) {
            cfg.setAmbienteFiscal(req.ambienteFiscal());
        }
        if (req.serieNfe() != null) {
            cfg.setSerieNfe(req.serieNfe());
        }
        if (req.proximoNumeroNfe() != null) {
            cfg.setProximoNumeroNfe(req.proximoNumeroNfe());
        }
        if (req.serieNfce() != null) {
            cfg.setSerieNfce(req.serieNfce());
        }
        if (req.proximoNumeroNfce() != null) {
            cfg.setProximoNumeroNfce(req.proximoNumeroNfce());
        }
        if (req.cscId() != null) {
            cfg.setCscId(trimOrNull(req.cscId()));
        }
        if (req.cscTokenPlaintext() != null && !req.cscTokenPlaintext().isBlank()) {
            EncryptedBlob enc = cryptoVault.encryptUtf8(req.cscTokenPlaintext().trim());
            cfg.setCscTokenEnc(java.util.Base64.getEncoder().encodeToString(enc.ciphertext()));
            cfg.setCscTokenIv(enc.iv());
        }
        if (req.qrcodeVersao() != null && !req.qrcodeVersao().isBlank()) {
            String ver = req.qrcodeVersao().trim();
            if (!"2.00".equals(ver) && !"3.00".equals(ver)) {
                throw new IllegalArgumentException("Versao QR Code NFC-e suportada: 2.00 ou 3.00.");
            }
            cfg.setQrcodeVersao(ver);
        }
        if (req.provedorFiscal() != null) {
            cfg.setProvedorFiscal(req.provedorFiscal());
        }
        if (req.provedorEndpoint() != null) {
            cfg.setProvedorEndpoint(trimOrNull(req.provedorEndpoint()));
        }
        if (req.provedorTokenPlaintext() != null && !req.provedorTokenPlaintext().isBlank()) {
            EncryptedBlob enc = cryptoVault.encryptUtf8(req.provedorTokenPlaintext().trim());
            cfg.setProvedorConfigEnc(java.util.Base64.getEncoder().encodeToString(enc.ciphertext()));
            cfg.setProvedorConfigIv(enc.iv());
        }
        if (req.habilitarReformaTributaria() != null) {
            cfg.setHabilitarReformaTributaria(req.habilitarReformaTributaria());
        }
        if (req.contadorNome() != null) {
            cfg.setContadorNome(trimOrNull(req.contadorNome()));
        }
        if (req.contadorCpf() != null) {
            cfg.setContadorCpf(req.contadorCpf().replaceAll("\\D", ""));
        }
        if (req.contadorCrc() != null) {
            cfg.setContadorCrc(trimOrNull(req.contadorCrc()));
        }
        if (req.contadorCnpj() != null) {
            cfg.setContadorCnpj(req.contadorCnpj().replaceAll("\\D", ""));
        }
        if (req.contadorEmail() != null) {
            cfg.setContadorEmail(trimOrNull(req.contadorEmail()));
        }
        cfg.setAtualizadoEm(LocalDateTime.now());
        cfg.setAtualizadoPor(trimOrNull(actorLogin));

        return toResponse(configRepository.save(cfg));
    }

    @Transactional
    public ConfiguracaoFiscalFilial getOrInitLocked(Long empresaId, Long filialId) {
        return configRepository.findWithLockByEmpresaIdAndFilialId(empresaId, filialId)
                .orElseGet(() -> configRepository.saveAndFlush(defaultConfig(empresaId, filialId)));
    }

    public String decryptCscToken(ConfiguracaoFiscalFilial cfg) {
        if (cfg.getCscTokenEnc() == null || cfg.getCscTokenIv() == null) {
            return null;
        }
        byte[] cipher = java.util.Base64.getDecoder().decode(cfg.getCscTokenEnc());
        byte[] plain = cryptoVault.decrypt(cipher, cfg.getCscTokenIv());
        try {
            return new String(plain, java.nio.charset.StandardCharsets.UTF_8);
        } finally {
            java.util.Arrays.fill(plain, (byte) 0);
        }
    }

    public String decryptProvedorToken(ConfiguracaoFiscalFilial cfg) {
        if (cfg.getProvedorConfigEnc() == null || cfg.getProvedorConfigIv() == null) {
            return null;
        }
        byte[] cipher = java.util.Base64.getDecoder().decode(cfg.getProvedorConfigEnc());
        byte[] plain = cryptoVault.decrypt(cipher, cfg.getProvedorConfigIv());
        try {
            return new String(plain, java.nio.charset.StandardCharsets.UTF_8);
        } finally {
            java.util.Arrays.fill(plain, (byte) 0);
        }
    }

    @Transactional
    public RegraTributariaFiscal salvarRegraTributaria(
            Long empresaId,
            Long filialId,
            Long idRegra,
            RegraTributariaRequest req) {
        validarFilial(empresaId, filialId);
        RegraTributariaFiscal regra = idRegra == null
                ? new RegraTributariaFiscal()
                : regraRepository.findByIdRegraTributariaAndEmpresaIdAndFilialId(idRegra, empresaId, filialId)
                        .orElseThrow(() -> new IllegalArgumentException("Regra tributaria nao encontrada."));
        regra.setEmpresaId(empresaId);
        regra.setFilialId(filialId);
        regra.setNome(req.nome().trim());
        regra.setRegimeTributario(req.regimeTributario());
        regra.setTipoOperacao(req.tipoOperacao().trim().toUpperCase());
        regra.setUfOrigem(upperOrNull(req.ufOrigem()));
        regra.setUfDestino(upperOrNull(req.ufDestino()));
        regra.setNcmPrefixo(digitsOrNull(req.ncmPrefixo()));
        regra.setCest(digitsOrNull(req.cest()));
        regra.setCfop(req.cfop().replaceAll("\\D", ""));
        regra.setCstIcms(trimOrNull(req.cstIcms()));
        regra.setCsosn(trimOrNull(req.csosn()));
        regra.setAliqIcms(zeroIfNull(req.aliqIcms()));
        regra.setReducaoBcIcms(zeroIfNull(req.reducaoBcIcms()));
        regra.setAliqFcp(zeroIfNull(req.aliqFcp()));
        regra.setMvaSt(zeroIfNull(req.mvaSt()));
        regra.setAliqIcmsSt(zeroIfNull(req.aliqIcmsSt()));
        regra.setCstIpi(trimOrNull(req.cstIpi()));
        regra.setAliqIpi(zeroIfNull(req.aliqIpi()));
        regra.setCstPis(trimOrNull(req.cstPis()));
        regra.setAliqPis(zeroIfNull(req.aliqPis()));
        regra.setCstCofins(trimOrNull(req.cstCofins()));
        regra.setAliqCofins(zeroIfNull(req.aliqCofins()));
        regra.setCBenef(trimOrNull(req.cBenef()));
        regra.setCClassTrib(trimOrNull(req.cClassTrib()));
        regra.setCstIbsCbs(trimOrNull(req.cstIbsCbs()));
        regra.setAliqIbsUf(zeroIfNull(req.aliqIbsUf()));
        regra.setAliqIbsMun(zeroIfNull(req.aliqIbsMun()));
        regra.setAliqCbs(zeroIfNull(req.aliqCbs()));
        regra.setAliqIs(zeroIfNull(req.aliqIs()));
        regra.setVigenciaInicio(req.vigenciaInicio());
        regra.setVigenciaFim(req.vigenciaFim());
        regra.setPrioridade(req.prioridade() != null ? req.prioridade() : 100);
        regra.setAtivo(req.ativo() == null || req.ativo());
        return regraRepository.save(regra);
    }

    @Transactional(readOnly = true)
    public List<RegraTributariaFiscal> listarRegras(Long empresaId, Long filialId) {
        return regraRepository.findByEmpresaIdAndFilialIdOrderByPrioridadeAscIdRegraTributariaAsc(empresaId, filialId);
    }

    @Transactional
    public ProdutoFiscalPerfil salvarPerfilProduto(Long empresaId, Long filialId, ProdutoFiscalPerfilRequest req) {
        validarFilial(empresaId, filialId);
        ProdutoFiscalPerfil perfil = produtoFiscalRepository
                .findByEmpresaIdAndFilialIdAndProdutoId(empresaId, filialId, req.produtoId())
                .orElseGet(ProdutoFiscalPerfil::new);
        perfil.setEmpresaId(empresaId);
        perfil.setFilialId(filialId);
        perfil.setProdutoId(req.produtoId());
        perfil.setCest(digitsOrNull(req.cest()));
        perfil.setOrigemMercadoria(req.origemMercadoria() != null ? req.origemMercadoria() : 0);
        perfil.setCstIcms(trimOrNull(req.cstIcms()));
        perfil.setCsosn(trimOrNull(req.csosn()));
        perfil.setCstIpi(trimOrNull(req.cstIpi()));
        perfil.setCstPis(trimOrNull(req.cstPis()));
        perfil.setCstCofins(trimOrNull(req.cstCofins()));
        perfil.setCBenef(trimOrNull(req.cBenef()));
        perfil.setExTipi(trimOrNull(req.exTipi()));
        perfil.setGtinTributavel(trimOrNull(req.gtinTributavel()));
        perfil.setUnidadeTributavel(trimOrNull(req.unidadeTributavel()));
        perfil.setFatorTributavel(req.fatorTributavel() != null ? req.fatorTributavel() : BigDecimal.ONE);
        perfil.setCClassTrib(trimOrNull(req.cClassTrib()));
        perfil.setCstIbsCbs(trimOrNull(req.cstIbsCbs()));
        perfil.setSujeitoImpostoSeletivo(Boolean.TRUE.equals(req.sujeitoImpostoSeletivo()));
        return produtoFiscalRepository.save(perfil);
    }

    private Filial validarFilial(Long empresaId, Long filialId) {
        return filialRepository.findByIdFilialAndEmpresaIdEmpresa(filialId, empresaId)
                .orElseThrow(() -> new IllegalArgumentException("Filial nao encontrada para o tenant informado."));
    }

    private ConfiguracaoFiscalFilial defaultConfig(Long empresaId, Long filialId) {
        ConfiguracaoFiscalFilial cfg = new ConfiguracaoFiscalFilial();
        cfg.setEmpresaId(empresaId);
        cfg.setFilialId(filialId);
        cfg.setCrt(1);
        cfg.setUf("SP");
        cfg.setCodigoMunicipioIbge("3550308");
        cfg.setAmbienteFiscal(AmbienteFiscal.HOMOLOGACAO);
        cfg.setSerieNfe(1);
        cfg.setProximoNumeroNfe(1L);
        cfg.setSerieNfce(1);
        cfg.setProximoNumeroNfce(1L);
        cfg.setQrcodeVersao("3.00");
        cfg.setProvedorFiscal(ProvedorFiscalTipo.SEFAZ_NATIVO);
        cfg.setAtualizadoEm(LocalDateTime.now());
        return cfg;
    }

    public ConfiguracaoFiscalResponse toResponse(ConfiguracaoFiscalFilial cfg) {
        return new ConfiguracaoFiscalResponse(
                cfg.getIdConfigFiscal(),
                cfg.getEmpresaId(),
                cfg.getFilialId(),
                cfg.getCrt(),
                cfg.getInscricaoMunicipal(),
                cfg.getCnae(),
                cfg.getUf(),
                cfg.getCodigoMunicipioIbge(),
                cfg.getCep(),
                cfg.getLogradouro(),
                cfg.getNumero(),
                cfg.getComplemento(),
                cfg.getBairro(),
                cfg.getCidade(),
                cfg.getAmbienteFiscal(),
                cfg.getSerieNfe(),
                cfg.getProximoNumeroNfe(),
                cfg.getSerieNfce(),
                cfg.getProximoNumeroNfce(),
                cfg.getCscId(),
                cfg.getCscTokenEnc() != null && !cfg.getCscTokenEnc().isBlank(),
                cfg.getQrcodeVersao(),
                cfg.getProvedorFiscal(),
                cfg.getProvedorEndpoint(),
                cfg.getProvedorConfigEnc() != null && !cfg.getProvedorConfigEnc().isBlank(),
                cfg.getModoContingencia(),
                cfg.isContingenciaAtiva(),
                cfg.getContingenciaMotivo(),
                cfg.getContingenciaInicio(),
                cfg.isHabilitarReformaTributaria(),
                cfg.getContadorNome(),
                cfg.getContadorCrc(),
                cfg.getContadorEmail());
    }

    private static BigDecimal zeroIfNull(BigDecimal value) {
        return value != null ? value : BigDecimal.ZERO;
    }

    private static String trimOrNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static String upperOrNull(String value) {
        return value == null || value.isBlank() ? null : value.trim().toUpperCase();
    }

    private static String digitsOrNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String digits = value.replaceAll("\\D", "");
        return digits.isEmpty() ? null : digits;
    }
}
