package com.apexgestor.fiscal;

import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.cert.X509Certificate;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Helper exclusivo de testes para gerar keystores PKCS#12 autoassinados em memoria
 * via ferramenta {@code keytool} do proprio JDK (sem gravar arquivos no repositorio).
 */
final class TestPkcs12Helper {

    private static final Pattern SAFE_CN_PATTERN = Pattern.compile("^[A-Za-z0-9 ._:/-]{1,80}$");
    private static final Pattern SAFE_PASS_PATTERN = Pattern.compile("^[A-Za-z0-9@#$%^&*()_+=!-]{4,64}$");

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
        Path tempDir = Files.createTempDirectory("apex-fiscal-test-p12-");
        Path p12File = tempDir.resolve("test-cert.p12").normalize();
        Files.deleteIfExists(p12File);
        try {
            Path javaHome = Path.of(System.getProperty("java.home")).toAbsolutePath().normalize();
            String osName = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
            String keytoolName = osName.contains("win") ? "keytool.exe" : "keytool";
            Path keytoolPath = javaHome.resolve("bin").resolve(keytoolName).normalize();
            if (!keytoolPath.startsWith(javaHome) || !Files.isRegularFile(keytoolPath)) {
                throw new IllegalStateException("Binario keytool nao localizado dentro de java.home.");
            }
            List<String> cmd = List.of(
                    keytoolPath.toString(),
                    "-genkeypair",
                    "-alias", "apex-a1-test",
                    "-keyalg", "RSA",
                    "-keysize", "2048",
                    "-sigalg", "SHA256withRSA",
                    "-dname", "CN=" + cnWithCnpj + ", O=Apex Gestor Teste, C=BR",
                    "-validity", String.valueOf(Math.max(1, Math.min(validityDays, 3650))),
                    "-storetype", "PKCS12",
                    "-keystore", p12File.toAbsolutePath().toString(),
                    "-storepass", password,
                    "-keypass", password);
            Process process = new ProcessBuilder(cmd).redirectErrorStream(true).start();
            String output = new String(process.getInputStream().readAllBytes());
            int exit = process.waitFor();
            if (exit != 0) {
                throw new IllegalStateException("keytool falhou (exit=" + exit + "): " + output);
            }
            byte[] bytes = Files.readAllBytes(p12File);
            KeyStore ks = KeyStore.getInstance("PKCS12");
            ks.load(new ByteArrayInputStream(bytes), password.toCharArray());
            PrivateKey priv = (PrivateKey) ks.getKey("apex-a1-test", password.toCharArray());
            X509Certificate cert = (X509Certificate) ks.getCertificate("apex-a1-test");
            return new GeneratedP12(bytes, priv, cert);
        } finally {
            Files.deleteIfExists(p12File);
            Files.deleteIfExists(tempDir);
        }
    }
}
