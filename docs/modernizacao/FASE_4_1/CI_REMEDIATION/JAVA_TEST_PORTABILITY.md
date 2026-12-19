# Portabilidade de Testes Java — Eliminação de Dependências de `System.nanoTime()`

- **Commit:** `708e59de` (`fix(test): make PDF and suite test identifiers platform independent`)
- **Falha original:** `CommercialDocumentsPdfTests.java:302` (`StringIndexOutOfBoundsException: Range [8, 13) out of bounds for length 12`)

## 1. Diagnóstico Técnico

Em Java, `System.nanoTime()` retorna um valor relativo a uma origem arbitrária do relógio monotônico do sistema operacional:
- Em runners Linux efêmeros do GitHub Actions (uptime de poucos segundos/minutos), `String.valueOf(System.nanoTime())` tem frequentemente 11 ou 12 dígitos (quebrando `.substring(8, 13)`).
- Além disso, a especificação da JVM permite valores **negativos** de `System.nanoTime()`, o que faz expressões como `System.nanoTime() % 100000` produzirem códigos com hífen duplo (`T--12345`) ou `String.format("%011d", ...)` falhar em formatos estritamente numéricos (CPF/EAN).

## 2. Varredura Preventiva na Suíte Completa

Uma busca sistemática em `Apex-Gestordemo/src/test/**` localizou **7 arquivos** com padrões frágeis semelhantes:

1. `com/apexgestor/comercial/documentos/CommercialDocumentsPdfTests.java` (`L302`: `unitCode` com `.substring(8, 13)` — teto `@Size(max = 10)`; `L377`: `codigoBarras` com `.substring(0, 10)`).
2. `com/apexgestor/comercial/orcamento/OrcamentoEntregaIntegrationTests.java` (`L367`: `codigoBarras` com `.substring(0, 10)`).
3. `com/apexgestor/comercial/orcamento/OrcamentoFluxoCompletoIntegrationTests.java` (`L330`: `codigoBarras` com `.substring(0, 10)`).
4. `com/Apex/Apex_Gestordemo/IndicadoresAdministrativosLote4IntegrationTests.java` (`L1024`: `cpfCnpj` com `System.nanoTime() % 100000000000L`).
5. `com/Apex/Apex_Gestordemo/CaixaHierarchyAndNoAutoCloseTests.java` (`L82`: `codigo` terminal com `System.nanoTime() % 100000`).
6. `com/Apex/Apex_Gestordemo/MultiFilialCnpjIsolationTests.java` (`L42`: `codigo` filial com `System.nanoTime() % 100000`).
7. `com/apexgestor/pdvsync/PdvOfflineSyncTests.java` (`L299`: `codigo` filial com `System.nanoTime() % 100000`).

## 3. Solução Implementada

- Criado `src/test/java/com/apexgestor/testing/TestIdGenerator.java`:
  - Baseado em `AtomicLong SEQUENCE` + semente positiva gerada por `SecureRandom` (`Math.floorMod`) e `Locale.ROOT`.
  - Métodos: `shortCode(prefix, maxLength)` (base36 `[A-Z0-9]` de comprimento exato `maxLength`), `ean13()` (`789` + 10 dígitos positivos), `cpf11()` (11 dígitos positivos), `numericSuffix(digits)` e `uniqueTag(prefix)`.
  - Zero dependência de `System.nanoTime()`, uptime, sistema operacional ou locale padrão da JVM; colisão matematicamente nula dentro do ciclo de execução mesmo sob múltiplas threads.
- Criada suíte de regressão `src/test/java/com/apexgestor/testing/TestIdGeneratorTests.java`:
  - Valida formato, comprimento exato, rejeição de prefixo excedente e estresse concorrente com **16 threads × 250 iterações** (`4.000` códigos curtos e `4.000` tags, `0` colisões).

## 4. Evidência de Validação

- Varredura pós-correção (`git grep` para `nanoTime() %`, `String.valueOf(System.nanoTime()).substring`, `currentTimeMillis().*substring`): **`0` ocorrências**.
- Execução direcionada (`7` suítes + `TestIdGeneratorTests`): **`15/15 PASS`, `0` falhas, `0` erros, `0` skips**.
- Execução completa (`mvn clean verify` sobre Spring Boot `4.0.10`): **`234/234 PASS`**.
