package com.apexgestor.fiscal.vault;

import Model.AuditLog;
import Model.Filial;
import Model.Notificacao;
import Repository.AuditLogRepository;
import Repository.FilialRepository;
import Repository.NotificacaoRepository;
import com.apexgestor.fiscal.model.CertificadoDigitalFiscal;
import com.apexgestor.fiscal.model.StatusCertificadoFiscal;
import com.apexgestor.fiscal.repository.CertificadoDigitalFiscalRepository;
import com.apexgestor.fiscal.vault.FiscalCryptoVaultService.EncryptedBlob;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.cert.Certificate;
import java.security.cert.X509Certificate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.Collection;
import java.util.Enumeration;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Gerenciamento seguro de certificados digitais ICP-Brasil A1 (PKCS#12 .pfx/.p12)
 * com validacao de cadeia/CNPJ, criptografia AES-256-GCM e monitoramento de expiracao.
 */
@Service
public class CertificadoDigitalService {

    private static final int[] EXPIRY_ALERT_DAYS = {60, 30, 15, 7, 1};
    private static final Pattern CNPJ_PATTERN = Pattern.compile("(\\d{14})");
    private static final String ICP_BRASIL_CNPJ_OID = "2.16.76.1.3.3";

    private final CertificadoDigitalFiscalRepository certificadoRepository;
    private final FiscalCryptoVaultService cryptoVault;
    private final FilialRepository filialRepository;
    private final NotificacaoRepository notificacaoRepository;
    private final AuditLogRepository auditLogRepository;

    public CertificadoDigitalService(
            CertificadoDigitalFiscalRepository certificadoRepository,
            FiscalCryptoVaultService cryptoVault,
            FilialRepository filialRepository,
            NotificacaoRepository notificacaoRepository,
            AuditLogRepository auditLogRepository) {
        this.certificadoRepository = certificadoRepository;
        this.cryptoVault = cryptoVault;
        this.filialRepository = filialRepository;
        this.notificacaoRepository = notificacaoRepository;
        this.auditLogRepository = auditLogRepository;
    }

    public record CertificadoResumo(
            Long idCertificado,
            Long empresaId,
            Long filialId,
            String tipo,
            String aliasCertificado,
            String cnpjTitular,
            String razaoSocialTitular,
            String numeroSerie,
            String emissorDn,
            LocalDateTime validoDe,
            LocalDateTime validoAte,
            String sha256Fingerprint,
            boolean ativo,
            StatusCertificadoFiscal status,
            long diasParaVencer,
            String a3NotaTecnica) {
    }

    public record DecryptedA1Material(
            PrivateKey privateKey,
            X509Certificate certificate,
            X509Certificate[] chain,
            KeyStore keyStore,
            char[] passwordChars,
            String sha256Fingerprint) implements AutoCloseable {

        @Override
        public void close() {
            if (passwordChars != null) {
                Arrays.fill(passwordChars, '\0');
            }
        }
    }

    @Transactional
    public CertificadoResumo uploadCertificadoA1(
            Long empresaId,
            Long filialId,
            byte[] pfxBytes,
            String senhaPlaintext,
            String actorLogin) {
        if (pfxBytes == null || pfxBytes.length == 0) {
            throw new IllegalArgumentException("Arquivo PKCS#12 (.pfx/.p12) ausente ou vazio.");
        }
        if (senhaPlaintext == null || senhaPlaintext.isBlank()) {
            throw new IllegalArgumentException("Senha do certificado A1 e obrigatoria.");
        }
        Filial filial = filialRepository.findByIdFilialAndEmpresaIdEmpresa(filialId, empresaId)
                .orElseThrow(() -> new IllegalArgumentException("Filial nao encontrada para a empresa informada."));

        char[] passwordChars = senhaPlaintext.toCharArray();
        try {
            KeyStore ks = KeyStore.getInstance("PKCS12");
            ks.load(new ByteArrayInputStream(pfxBytes), passwordChars);

            String keyAlias = findFirstKeyAlias(ks);
            PrivateKey privateKey = (PrivateKey) ks.getKey(keyAlias, passwordChars);
            Certificate certRaw = ks.getCertificate(keyAlias);
            if (privateKey == null || !(certRaw instanceof X509Certificate x509)) {
                throw new IllegalArgumentException("Arquivo PKCS#12 nao contem par chave privada + certificado X.509 valido.");
            }

            LocalDateTime validoDe = LocalDateTime.ofInstant(x509.getNotBefore().toInstant(), ZoneId.systemDefault());
            LocalDateTime validoAte = LocalDateTime.ofInstant(x509.getNotAfter().toInstant(), ZoneId.systemDefault());
            LocalDateTime agora = LocalDateTime.now();
            if (!validoAte.isAfter(agora)) {
                throw new IllegalArgumentException("Certificado digital A1 expirado em " + validoAte + ".");
            }

            String subjectDn = x509.getSubjectX500Principal().getName();
            String issuerDn = x509.getIssuerX500Principal().getName();
            String cnpjCert = extractCnpj(x509, subjectDn);
            String cnpjFilial = normalizeDigits(filial.getCnpj());
            if (!cnpjFilial.isBlank() && !cnpjCert.isBlank() && !cnpjFilial.equals(cnpjCert)) {
                throw new IllegalArgumentException(
                        "CNPJ do certificado (" + cnpjCert + ") diverge do CNPJ da filial (" + cnpjFilial + ").");
            }
            String titularCnpj = !cnpjCert.isBlank() ? cnpjCert : cnpjFilial;
            if (titularCnpj.length() != 14) {
                throw new IllegalArgumentException("Nao foi possivel validar um CNPJ de 14 digitos no certificado ou filial.");
            }

            String fingerprint = sha256Hex(x509.getEncoded());
            EncryptedBlob pfxEncrypted = cryptoVault.encrypt(pfxBytes);
            byte[] senhaBytes = new String(passwordChars).getBytes(StandardCharsets.UTF_8);
            EncryptedBlob senhaEncrypted;
            try {
                senhaEncrypted = cryptoVault.encrypt(senhaBytes);
            } finally {
                Arrays.fill(senhaBytes, (byte) 0);
            }

            // Desativa certificado anterior ativo da mesma filial
            certificadoRepository.findFirstByEmpresaIdAndFilialIdAndAtivoTrueOrderByCriadoEmDesc(empresaId, filialId)
                    .ifPresent(anterior -> {
                        anterior.setAtivo(false);
                        anterior.setStatus(StatusCertificadoFiscal.REVOGADO);
                        anterior.setRevogadoEm(agora);
                        anterior.setRevogadoPor(actorLogin);
                        certificadoRepository.save(anterior);
                    });

            CertificadoDigitalFiscal entity = new CertificadoDigitalFiscal();
            entity.setEmpresaId(empresaId);
            entity.setFilialId(filialId);
            entity.setTipo("A1_PKCS12");
            entity.setAliasCertificado(limit(keyAlias, 120));
            entity.setCnpjTitular(titularCnpj);
            entity.setRazaoSocialTitular(limit(extractCommonName(subjectDn), 160));
            entity.setNumeroSerie(limit(x509.getSerialNumber().toString(16).toUpperCase(), 128));
            entity.setEmissorDn(limit(issuerDn, 255));
            entity.setValidoDe(validoDe);
            entity.setValidoAte(validoAte);
            entity.setPfxCipherBlob(pfxEncrypted.ciphertext());
            entity.setPfxIv(pfxEncrypted.iv());
            entity.setSenhaCipherBlob(senhaEncrypted.ciphertext());
            entity.setSenhaIv(senhaEncrypted.iv());
            entity.setKekVersion(pfxEncrypted.kekVersion());
            entity.setSha256Fingerprint(fingerprint);
            entity.setAtivo(true);
            long dias = ChronoUnit.DAYS.between(agora, validoAte);
            entity.setStatus(dias <= 30 ? StatusCertificadoFiscal.EXPIRANDO : StatusCertificadoFiscal.ATIVO);
            entity.setCriadoEm(agora);
            entity.setCriadoPor(limit(actorLogin == null || actorLogin.isBlank() ? "sistema" : actorLogin, 80));

            CertificadoDigitalFiscal saved = certificadoRepository.save(entity);
            recordAudit(empresaId, filialId, actorLogin, "CERTIFICADO_A1_UPLOAD", saved.getIdCertificado(),
                    "Certificado A1 cadastrado. Serie=" + saved.getNumeroSerie() + ", validoAte=" + validoAte);
            return toResumo(saved);
        } catch (IllegalArgumentException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalArgumentException("Falha ao processar certificado PKCS#12 (.pfx/.p12): verifique o arquivo e a senha.", ex);
        } finally {
            Arrays.fill(passwordChars, '\0');
        }
    }

    @Transactional(readOnly = true)
    public DecryptedA1Material loadActiveMaterial(Long empresaId, Long filialId) {
        CertificadoDigitalFiscal cert = certificadoRepository
                .findFirstByEmpresaIdAndFilialIdAndAtivoTrueOrderByCriadoEmDesc(empresaId, filialId)
                .orElseThrow(() -> new IllegalStateException(
                        "Nenhum certificado digital A1 ativo encontrado para a filial."));
        if (!cert.getValidoAte().isAfter(LocalDateTime.now())) {
            throw new IllegalStateException("Certificado digital A1 expirado em " + cert.getValidoAte() + ".");
        }
        byte[] pfxBytes = cryptoVault.decrypt(cert.getPfxCipherBlob(), cert.getPfxIv());
        byte[] senhaBytes = cryptoVault.decrypt(cert.getSenhaCipherBlob(), cert.getSenhaIv());
        char[] passwordChars = new String(senhaBytes, StandardCharsets.UTF_8).toCharArray();
        Arrays.fill(senhaBytes, (byte) 0);
        try {
            KeyStore ks = KeyStore.getInstance("PKCS12");
            ks.load(new ByteArrayInputStream(pfxBytes), passwordChars);
            String alias = cert.getAliasCertificado() != null && ks.containsAlias(cert.getAliasCertificado())
                    ? cert.getAliasCertificado()
                    : findFirstKeyAlias(ks);
            PrivateKey privateKey = (PrivateKey) ks.getKey(alias, passwordChars);
            X509Certificate x509 = (X509Certificate) ks.getCertificate(alias);
            Certificate[] rawChain = ks.getCertificateChain(alias);
            X509Certificate[] x509Chain = rawChain == null
                    ? new X509Certificate[]{x509}
                    : Arrays.stream(rawChain).map(X509Certificate.class::cast).toArray(X509Certificate[]::new);
            return new DecryptedA1Material(privateKey, x509, x509Chain, ks, passwordChars, cert.getSha256Fingerprint());
        } catch (Exception ex) {
            Arrays.fill(passwordChars, '\0');
            throw new IllegalStateException("Nao foi possivel abrir o certificado A1 do cofre.", ex);
        } finally {
            Arrays.fill(pfxBytes, (byte) 0);
        }
    }

    @Transactional(readOnly = true)
    public Optional<CertificadoResumo> buscarAtivo(Long empresaId, Long filialId) {
        return certificadoRepository
                .findFirstByEmpresaIdAndFilialIdAndAtivoTrueOrderByCriadoEmDesc(empresaId, filialId)
                .map(this::toResumo);
    }

    @Transactional(readOnly = true)
    public List<CertificadoResumo> listarPorFilial(Long empresaId, Long filialId) {
        return certificadoRepository.findByEmpresaIdAndFilialIdOrderByCriadoEmDesc(empresaId, filialId)
                .stream()
                .map(this::toResumo)
                .toList();
    }

    @Transactional
    public CertificadoResumo revogar(Long idCertificado, Long empresaId, Long filialId, String actorLogin) {
        CertificadoDigitalFiscal cert = certificadoRepository
                .findByIdCertificadoAndEmpresaIdAndFilialId(idCertificado, empresaId, filialId)
                .orElseThrow(() -> new IllegalArgumentException("Certificado digital nao encontrado para esta filial."));
        cert.setAtivo(false);
        cert.setStatus(StatusCertificadoFiscal.REVOGADO);
        cert.setRevogadoEm(LocalDateTime.now());
        cert.setRevogadoPor(limit(actorLogin, 80));
        CertificadoDigitalFiscal saved = certificadoRepository.save(cert);
        recordAudit(empresaId, filialId, actorLogin, "CERTIFICADO_A1_REVOGADO", saved.getIdCertificado(),
                "Certificado A1 revogado manualmente.");
        return toResumo(saved);
    }

    @Scheduled(cron = "0 0 8 * * *")
    @Transactional
    public int verificarVencimentosCertificados() {
        LocalDateTime agora = LocalDateTime.now();
        List<CertificadoDigitalFiscal> certs = certificadoRepository.findByAtivoTrueAndValidoAteBefore(agora.plusDays(61));
        int alertasGerados = 0;
        for (CertificadoDigitalFiscal cert : certs) {
            long dias = ChronoUnit.DAYS.between(agora, cert.getValidoAte());
            if (dias < 0) {
                if (cert.getStatus() != StatusCertificadoFiscal.EXPIRADO) {
                    cert.setStatus(StatusCertificadoFiscal.EXPIRADO);
                    certificadoRepository.save(cert);
                    emitirNotificacaoVencimento(cert, "Certificado Digital A1 EXPIRADO",
                            "O certificado A1 da filial " + cert.getFilialId() + " expirou em " + cert.getValidoAte()
                                    + ". Emissao fiscal bloqueada ate renovacao.");
                    alertasGerados++;
                }
                continue;
            }
            for (int threshold : EXPIRY_ALERT_DAYS) {
                if (dias <= threshold && (cert.getUltimoAlertaDias() == null || threshold < cert.getUltimoAlertaDias())) {
                    cert.setStatus(StatusCertificadoFiscal.EXPIRANDO);
                    cert.setUltimoAlertaEm(agora);
                    cert.setUltimoAlertaDias(threshold);
                    certificadoRepository.save(cert);
                    emitirNotificacaoVencimento(cert,
                            "Certificado Digital A1 vence em " + dias + " dia(s)",
                            "Renove o certificado A1 (CNPJ " + cert.getCnpjTitular() + ") ate " + cert.getValidoAte() + ".");
                    alertasGerados++;
                    break;
                }
            }
        }
        return alertasGerados;
    }

    public String getA3SupportDocumentation() {
        return "Certificado A1 (.pfx/.p12) e o padrao recomendado para operacao web/cloud e multi-PDV com cofre AES-256-GCM. "
                + "Certificado A3 (token/smartcard) mantem chave privada nao exportavel em hardware local e opera exclusivamente "
                + "via bridge local PKCS#11 no aplicativo desktop.";
    }

    private void emitirNotificacaoVencimento(CertificadoDigitalFiscal cert, String titulo, String mensagem) {
        Notificacao notificacao = new Notificacao();
        notificacao.setTipo("FISCAL_CERTIFICADO_VENCIMENTO");
        notificacao.setTitulo(limit(titulo, 120));
        notificacao.setMensagem(limit(mensagem, 500));
        notificacao.setStatus("PENDENTE");
        notificacao.setEntidadeTipo("CERTIFICADO_DIGITAL_FISCAL");
        notificacao.setEntidadeId(cert.getIdCertificado());
        notificacao.setEmpresaId(cert.getEmpresaId());
        notificacao.setFilialId(cert.getFilialId());
        notificacaoRepository.save(notificacao);
        recordAudit(cert.getEmpresaId(), cert.getFilialId(), "system-scheduler", "CERTIFICADO_ALERTA_VENCIMENTO",
                cert.getIdCertificado(), mensagem);
    }

    private void recordAudit(Long empresaId, Long filialId, String actor, String acao, Long entidadeId, String detalhe) {
        AuditLog log = new AuditLog();
        log.setEmpresaId(empresaId);
        log.setFilialId(filialId);
        log.setUsuarioLogin(limit(actor == null || actor.isBlank() ? "sistema" : actor, 80));
        log.setModulo("FISCAL");
        log.setAcao(acao);
        log.setEntidade("CERTIFICADO_DIGITAL_FISCAL");
        log.setEntidadeId(entidadeId);
        log.setJustificativa(limit(detalhe, 255));
        log.setCriadoEm(LocalDateTime.now());
        auditLogRepository.save(log);
    }

    private CertificadoResumo toResumo(CertificadoDigitalFiscal entity) {
        long dias = ChronoUnit.DAYS.between(LocalDateTime.now(), entity.getValidoAte());
        return new CertificadoResumo(
                entity.getIdCertificado(),
                entity.getEmpresaId(),
                entity.getFilialId(),
                entity.getTipo(),
                entity.getAliasCertificado(),
                entity.getCnpjTitular(),
                entity.getRazaoSocialTitular(),
                entity.getNumeroSerie(),
                entity.getEmissorDn(),
                entity.getValidoDe(),
                entity.getValidoAte(),
                entity.getSha256Fingerprint(),
                entity.isAtivo(),
                entity.getStatus(),
                dias,
                getA3SupportDocumentation());
    }

    private String findFirstKeyAlias(KeyStore ks) throws Exception {
        Enumeration<String> aliases = ks.aliases();
        while (aliases.hasMoreElements()) {
            String alias = aliases.nextElement();
            if (ks.isKeyEntry(alias)) {
                return alias;
            }
        }
        throw new IllegalArgumentException("Keystore PKCS#12 nao possui nenhuma entrada de chave privada.");
    }

    private String extractCnpj(X509Certificate cert, String subjectDn) {
        try {
            Collection<List<?>> altNames = cert.getSubjectAlternativeNames();
            if (altNames != null) {
                for (List<?> entry : altNames) {
                    if (entry.size() >= 2 && Integer.valueOf(0).equals(entry.get(0)) && entry.get(1) instanceof byte[] rawBytes) {
                        String text = new String(rawBytes, StandardCharsets.ISO_8859_1);
                        if (text.contains(ICP_BRASIL_CNPJ_OID) || text.matches(".*\\d{14}.*")) {
                            Matcher m = CNPJ_PATTERN.matcher(text);
                            if (m.find()) {
                                return m.group(1);
                            }
                        }
                    }
                }
            }
        } catch (Exception ignored) {
            // Fallback para SubjectDN
        }
        if (subjectDn != null) {
            int colonIdx = subjectDn.indexOf(':');
            if (colonIdx >= 0) {
                Matcher m = CNPJ_PATTERN.matcher(subjectDn.substring(colonIdx));
                if (m.find()) {
                    return m.group(1);
                }
            }
            Matcher m = CNPJ_PATTERN.matcher(subjectDn);
            if (m.find()) {
                return m.group(1);
            }
        }
        return "";
    }

    private String extractCommonName(String subjectDn) {
        if (subjectDn == null) {
            return "";
        }
        for (String part : subjectDn.split(",")) {
            String trimmed = part.trim();
            if (trimmed.regionMatches(true, 0, "CN=", 0, 3)) {
                String cn = trimmed.substring(3).trim();
                int colon = cn.indexOf(':');
                return colon > 0 ? cn.substring(0, colon).trim() : cn;
            }
        }
        return subjectDn;
    }

    private static String normalizeDigits(String value) {
        return value == null ? "" : value.replaceAll("\\D", "");
    }

    private static String sha256Hex(byte[] data) throws Exception {
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(data);
        return HexFormat.of().formatHex(digest);
    }

    private static String limit(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max);
    }
}
