# Roadmap Multiplataforma — Fases A a E (Apex Gestor)

- **Branch de Referência:** `feat/modernizacao-integral-apex-gestor` (`14796312`)
- **Princípio de Governança:** Evolução por fronteiras explícitas, sem misturar escopo B2C público ou mobile iOS ao caminho crítico de estabilização do ERP/PDV Web e Desktop para piloto em loja física.

---

## Visão Executiva das Fases (A -> E)

```text
[Fase A: Web / ERP (~88%)] ──> [Fase B: Desktop / Electron (~65%)] ──> [Fase C: Mobile Android (~40%) / iOS (0%)]
                                                                               │
                               [Fase D: E-commerce B2C (~15% isolado)] <────────┤
                                                                               ▼
                               [Fase E: PWA / App Links / Universal Links (0%)]
```

---

## Fase A — Web / ERP & PDV Browser (Foco Atual — ~88% Beta Pré-Piloto)

- **Entregue na Fase 4:** Orçamentos 17 passos (`/quotes` + PDV), impressão unificada A4/80mm/58mm (`@media print` + OpenPDF), PDV offline com cache de clientes/condições/formas, contrato 1:1 `FiscalApiService` e `CatalogApiService` (`/paginado`), LGPD no login + retenção agendada, `425/425` specs acima dos thresholds (`87.03/73.99/83.8/88.3`) e `build:web` `1.25 MB` com 0 warnings.
- **Para fechar Fase A (Pré-Piloto Web):**
  1. Resolver `MERGE-01` (15 conflitos contra `main`) e `SEC-F4-05` (`@angular/*` em `package.json`).
  2. Validar `X-Filial-Id` no backend (`multifilial-isolation` teste 2), corrigir E2E de `nfe-xml-import`, `operational-flow` e estabilidade do `ApiReadinessService`/Playwright multi-contexto.
  3. Fechar residuais `ARC-05/07` (estorno PIX/Cartão no caixa, `PERDA`/`AVARIA`, transferência destino, devolução/troca parcial) e `DANFE-QR` com ZXing antes de NFC-e produção.
  4. Criar telas administrativas para Entregas/Romaneio, Crediário, Comissões, Movimentações de Estoque e CRUD de Unidades/Conversões.

---

## Fase B — Desktop / Electron (PDV Loja Física — ~65% Beta Avançado)

- **Entregue na Fase 4:** Hardening de shell (`11/11` `test:electron`), CSP dinâmica permitindo `--api-url` LAN HTTP/HTTPS (`BUG-12`), bridge ESC/POS com QR `GS ( k` e unidades fracionadas, SQLite WAL isolado por `empresaId + filialId`.
- **Próximos Passos Fase B:**
  1. Adicionar `electron-updater` às dependências/empacotamento (`FE-11`) e configurar servidor de releases HTTPS com SHA-512.
  2. Provisionar certificado **Authenticode** (Windows) / notarization (macOS) no pipeline de release (`electron-package.cjs`).
  3. Homologar em loja física: impressoras térmicas USB/Serial/Spooler Win32, gaveta de dinheiro, leitor de código de barras e balança serial COM.

---

## Fase C — Mobile / Capacitor (Android ~40% Alfa / iOS 0% Adiado)

- **Estado Android Atual:** Flavors `staff` e `client`, `targetSdk 36`, ProGuard/R8 ativo, `allowBackup=false`, `usesCleartextTraffic=false`, `ApexSecureStoragePlugin` em Keystore atualizado para Capacitor 8 `registerPlugin` (`FE-12`).
- **Pendências Android & Regras de Loja (Google Play):**
  - Configurar assinatura release (`keystore` em CI secret) gerando **AAB** (em vez de APK debug), integrar scanner nativo por câmera e impressão Bluetooth ESC/POS, e cumprir **Data Safety**, política de privacidade pública e fluxo in-app + web de exclusão de conta caso o flavor `client` tenha cadastro público.
- **Estado iOS (Explicitamente Adiado — `0%`):**
  - Ausência de diretório `ios/` e `@capacitor/ios`. Requer macOS/Xcode, `ApexSecureStoragePlugin` em Swift usando **Keychain**, `PrivacyInfo.xcprivacy` (Apple Required Reason APIs), conta Apple Developer, fluxo obrigatório de exclusão de conta no app (App Store Review Guideline 5.1.1(v)) e build TestFlight.

---

## Fase D — E-commerce B2C Isolado (~15% Protótipo Interno — Adiado)

- **Diagnóstico Atual (`FE-13`):** Páginas `storefront`, `cart` e `checkout` acopladas ao domínio interno do ERP (chamam `api.clients()` e fixam `usuarioId: 1`). **Proibido expor ao público.**
- **Fronteira Arquitetural Obrigatória:**
  1. Aplicação/rotas B2C segregadas ou BFF/SSR próprio com catálogo público filtrado por `slug`/tenant (zero listagem de clientes ERP).
  2. Autenticação de consumidor final isolada (`ROLE_CLIENTE_B2C`), cálculo de frete/CEP e gateway de pagamento público (checkout transparente cartão/PIX com webhook validado).

---

## Fase E — PWA, App Links (Android) e Universal Links (iOS) (`0%` — Adiado)

- **Pré-requisitos:** Domínio HTTPS definitivo e hardening de cache.
- **Escopo Futuro:** `manifest.webmanifest`, `@angular/pwa` (`ngsw-config.json`) com estratégia estrita **sem cache de `/api/*` e `/actuator/*`** (apenas shell estático), e publicação de `/.well-known/assetlinks.json` (Android App Links) e `/.well-known/apple-app-site-association` (iOS Universal Links).
