package com.apexgestor.fiscal;

import java.io.ByteArrayOutputStream;
import java.math.BigInteger;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.SecureRandom;
import java.security.cert.Certificate;
import java.security.cert.X509Certificate;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.regex.Pattern;

import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.cert.X509CertificateHolder;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.bouncycastle.operator.ContentSigner;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;

/**
 * Helper exclusivo de testes para gerar keystores PKCS#12 autoassinados totalmente em memoria
 * via Bouncy Castle (sem invocar subprocessos externos nem gravar arquivos em disco).
 */
final class TestPkcs12Helper {

    private static final String KEY_ALIAS = "apex-a1-test";
    private static final Pattern SAFE_CN_PATTERN = Pattern.compile("^[A-Za-z0-9 ._:/-]{1,80}$");
    private static final Pattern SAFE_PASS_PATTERN = Pattern.compile("^[A-Za-z0-9@#$%^&*()_+=!-]{4,64}$");
    private static final BouncyCastleProvider BC_PROVIDER = new BouncyCastleProvider();
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    record GeneratedP12(byte[] p12Bytes, PrivateKey privateKey, X509Certificate certificate) {
    }

    private TestPkcs12Helper() {
    }

    static GeneratedP12 generateSelfSignedP12(String cnWithCnpj, String password, int validityDays) throws Exception {
        if (cnWithCnpj == null || !SAFE_CN_PATTERN.matcher(cnWithCnpj).matches()) {
            throw new IllegalArgumentException("CN invalido para geracao de certificado de teste.");
        }
        if (password == null || !SAFE_PASS_PATTERN.matcher(password).matches()) {
            throw new IllegalArgumentException("Senha invalida para geracao de certificado de teste.");
        }

        int boundedDays = Math.max(1, Math.min(validityDays, 3650));
        KeyPairGenerator keyPairGenerator = KeyPairGenerator.getInstance("RSA");
        keyPairGenerator.initialize(2048, SECURE_RANDOM);
        KeyPair keyPair = keyPairGenerator.generateKeyPair();

        Instant now = Instant.now();
        Date notBefore = Date.from(now.minus(1, ChronoUnit.HOURS));
        Date notAfter = Date.from(now.plus(boundedDays, ChronoUnit.DAYS));
        BigInteger serial = new BigInteger(128, SECURE_RANDOM).abs().add(BigInteger.ONE);
        X500Name subject = new X500Name("CN=" + cnWithCnpj + ", O=Apex Gestor Teste, C=BR");

        JcaX509v3CertificateBuilder certBuilder = new JcaX509v3CertificateBuilder(
                subject,
                serial,
                notBefore,
                notAfter,
                subject,
                keyPair.getPublic());
        ContentSigner signer = new JcaContentSignerBuilder("SHA256withRSA")
                .setProvider(BC_PROVIDER)
                .build(keyPair.getPrivate());
        X509CertificateHolder holder = certBuilder.build(signer);
        X509Certificate cert = new JcaX509CertificateConverter()
                .setProvider(BC_PROVIDER)
                .getCertificate(holder);

        KeyStore ks = KeyStore.getInstance("PKCS12");
        char[] passChars = password.toCharArray();
        ks.load(null, passChars);
        ks.setKeyEntry(KEY_ALIAS, keyPair.getPrivate(), passChars, new Certificate[]{cert});

        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        ks.store(baos, passChars);
        return new GeneratedP12(baos.toByteArray(), keyPair.getPrivate(), cert);
    }
}
