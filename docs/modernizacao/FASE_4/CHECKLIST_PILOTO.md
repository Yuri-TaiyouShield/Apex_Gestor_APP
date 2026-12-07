# Checklist Operacional de Piloto — Loja de Materiais de Construção

- **Branch de Referência:** `feat/modernizacao-integral-apex-gestor` (`14796312`)
- **Perfil Alvo:** Varejo de materiais de construção (itens unitários e fracionados `KG`/`M2`/`M3`/`BARRA`, orçamentos com validade/frete, pré-venda no balcão + recebimento no caixa, entrega programada, NF-e XML de entrada).

---

## 1. Pré-Requisitos de Código e Segurança Antes de Subir o Piloto

- [ ] **Reconciliação de Branch (`MERGE-01`):** Concluir resolução dos 15 conflitos de `main` -> `feat/modernizacao-integral-apex-gestor` mantendo todo o hardening e suítes da Fase 4.
- [ ] **Dependências Web (`SEC-F4-05`):** Resolver as 8 vulnerabilidades de produção em `@angular/* <=19.2.25` até `npm --prefix Apex_Gestor audit --omit=dev --audit-level=high` sair com `0`.
- [ ] **Isolamento `X-Filial-Id`:** Corrigir validação de `X-Filial-Id` em endpoints de leitura/mutação (corrigindo falha do teste 2 de `e2e/multifilial-isolation.spec.ts`).
- [ ] **Operações Comerciais Críticas (`ARC-05/07`):** Fechar estorno de PIX/Cartão no `CaixaSessao` durante cancelamento, movimentos `PERDA`/`AVARIA`, crédito destino em `TRANSFERENCIA` e acerto financeiro de devolução parcial/troca.
- [ ] **Se NFC-e/NF-e Ativa no Piloto (`DANFE-QR`):** Substituir `desenharMatrizQrVisual` em `DanfeRenderer.java` por QR Code ISO 18004 real (ZXing) e validar XML contra schemas SEFAZ da UF do cliente.
- [ ] **Validar Fluxo E2E Completo:** Reexecutar `nfe-xml-import.spec.ts`, `operational-flow.spec.ts`, `pdv-shortcuts-offline.spec.ts`, `returns-and-credit.spec.ts` e `finance-ux-scroll.spec.ts` com 100% PASS.

---

## 2. Pré-Requisitos de Ambiente, Credenciais e Banco de Dados

- [ ] **Segredos de Produção (`ProdSecurityConfigValidator`):** Configurar `SPRING_PROFILES_ACTIVE=prod`, `APEX_JWT_SECRET` (>=32 bytes aleatórios), `APEX_PRIVACY_HASH_PEPPER`, `APEX_FISCAL_MASTER_KEY`, `APEX_BACKUP_ENCRYPTION_KEY`, `DB_URL`/`DB_USERNAME`/`DB_PASSWORD` não-default e `APEX_SEED_HOMOLOGACAO=false` (nunca subir usuários `v5_*` em produção).
- [ ] **TLS & Proxy Reverso:** Ativar Caddy (`--profile tls`) ou LB externo com `APEX_TRUST_X_FORWARDED_PROTO=true` e `DB_SSL_MODE=VERIFY_IDENTITY` quando usando MySQL gerenciado com CA montada.
- [ ] **Migrações Flyway:** Confirmar schema MySQL `8.4` em `v29` com usuário de aplicação de menor privilégio.
- [ ] **Backup Criptografado + PITR Off-Site:** Agendar `scripts/backup-mysql.{sh,ps1}` (AES-256-GCM + SHA-256 + `.manifest.json`), envio off-site (S3/R2) e execução semanal automatizada de `scripts/verify-backup-restore.{sh,ps1}`.

---

## 3. Pré-Requisitos Físicos da Loja Piloto e Operação

- [ ] **Hardware de Balcão & Caixa:** Testar em bancada impressora térmica ESC/POS 80mm/58mm (cupom + QR `GS ( k` + gaveta), leitor de código de barras USB HID/Serial e balança (itens por peso/KG).
- [ ] **Rede LAN / Contingência Offline:** Se usar Electron em servidor local, iniciar com `--api-url=http://<ip-servidor>:8080` validando CSP dinâmica (`BUG-12`) e testar enfileiramento offline no PDV + ressincronização idempotente ao retornar a rede.
- [ ] **Certificado A1 & Credenciais Externas:** Se módulo fiscal/PIX/TEF habilitado, importar certificado A1 (.pfx) no cofre AES-256-GCM, configurar CSC NFC-e, segredo HMAC + proxy/mTLS do PSP PIX e parâmetros TEF.
- [ ] **Observabilidade & Alertas:** Configurar `APEX_PROMETHEUS_BEARER_TOKEN` (ou porta interna `8081`), validar coleta de `/actuator/prometheus` (métricas `apex_*`) e alertas de JVM/Hikari/Deadlock.
- [ ] **Treinamento & SoD:** Cadastrar perfis reais respeitando segregação Vendedor vs. Caixa, alçada de desconto (`DISCOUNT_APPROVE` >10%) e conferência manual obrigatória no fechamento do caixa.
