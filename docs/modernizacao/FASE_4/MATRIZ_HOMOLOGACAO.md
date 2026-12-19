# Matriz de Homologação e Maturidade Real — Fase 4

- **Branch:** `feat/modernizacao-integral-apex-gestor` (`14796312`)
- **Objetivo:** Distinguir com rigor técnico o que está **Implementado**, **Testado Automaticamente**, **Validado ao Vivo / Playwright**, **Dependente de Serviço Externo**, **Dependente de Equipamento Real** e **Homologado em Produção** (zero falsas declarações).

---

## 1. Matriz por Funcionalidade e Critério Operacional

| Domínio / Funcionalidade | Implementado | Testado Automaticamente (Unit/IT) | Validado Ao Vivo (Local / MySQL / E2E) | Depende de Serviço Externo | Depende de Equipamento Real | Homologado Produção | Observações Verificadas |
|---|---|---|---|---|---|---|---|
| **Autenticação, JWT, Refresh Lock (`BUG-3`), Logout (`BUG-2`), RBAC `/api/v1`** | Sim | Sim (`Onda1Fase4SecurityRegressionTests`, `SecurityConfigTests`, `auth*.spec.ts`) | Sim (login/logout/refresh em Playwright e `curl`) | Não | Não | Pendente go-live | `12/12` `.bug-hunter/` fechados; `SYSADMIN` isolado |
| **LGPD (Consentimento no Login, Revogação, Mascaramento, `LgpdRetentionJob`)** | Sim | Sim (`Onda1Fase4SecurityRegressionTests`, índice V29) | Parcial (login consentido ok em E2E; job agendado via IT) | Não | Não | Pendente go-live | `findByStatusAndRevogadoEmBefore` usa índice V29 |
| **Isolamento Multi-Filial (JWT + `X-Filial-Id`)** | Parcial | Sim (unit/IT JWT `trocar-filial`) | **Parcial (1/2 E2E PASS)** | Não | Não | **Não** | `GET /api/produtos` aceitou `X-Filial-Id: 999999` com `200` (`multifilial-isolation` teste 2) |
| **Orçamentos Comerciais 17 Passos (`/quotes`, `PUT`, `converter-venda`, frete)** | Sim | Sim (`OrcamentoFluxoCompletoIntegrationTests`, `quotes/*.spec.ts`) | Não em E2E dedicado | Não | Não | Pendente piloto | `ORC-FRETE` corrigido e testado (`100+35=135`) |
| **PDV, Caixa, Estoque Fracionado (`15,4`) & Offline Outbox** | Sim | Sim (`220/220` BE, `425/425` FE, `5/5` MySQL ITs concorrência) | **Parcial** (`operational-flow` falhou no seletor `Cimento HML 50kg`) | Não | Opcional (leitor/balança) | **Não** | Residuais `ARC-05/07` (estorno PIX/Cartão no caixa, `PERDA`/`AVARIA`, transferência destino, devolução/troca parcial) |
| **Impressão Web `@media print` & OpenPDF (Orçamento, Carnê, Comprovante A4/80/58mm)** | Sim | Sim (`CommercialDocumentPrintService`, PDF generators) | Visualizado em modal/specs | Não | Impressora física p/ 80mm/A4 | Pendente piloto | Sem valor fiscal explicitado; 2ª via auditável |
| **NF-e XML Import (`V22`, parser anti-XXE, De-Para, Custo Médio)** | Sim | Sim (`NfeImportacaoService` unit/IT) | **Falha no E2E** (`POST /api/nfs/xml/pre-analisar` -> `400`) | Não (modo offline XML) | Não | **Não** | Corrigir payload/condição de borda do spec E2E antes do piloto |
| **Emissão Fiscal NF-e / NFC-e (`V26`), Cofre A1 & DANFE** | Sim (core + `FiscalApiService` 1:1) | Sim (unit/IT + `fiscal-api.service.spec.ts`) | Não (sem cert real) | **Sim (SEFAZ UF, A1 e CSC)** | Impressora térmica p/ DANFE NFC-e | **Não** | **`DANFE-QR`**: PDF desenha matriz SHA-256 visual (não ISO 18004 ZXing); ESC/POS `GS ( k` ok |
| **Pagamentos PIX (Webhook HMAC/mTLS), TEF, Boleto CNAB, Crediário, Comissões, Entregas** | Sim (backend) / Sem UI própria (exceto PDV/Orçamentos) | Sim (backend + `EntregaIntegracaoListener`) | Não | **Sim (PSP PIX, Sitef/TEF, Banco CNAB)** | **Sim (Pinpad TEF)** | **Não** | Webhook PIX blindado; sem telas dedicadas para Entregas/Crediário/Comissões |
| **Desktop Electron (SQLite WAL, IPC, Hardware Bridge, CSP LAN)** | Sim | Sim (`11/11` `test:electron`) | Não em hardware físico | Opcional (feed update) | **Sim (ESC/POS USB/Serial, Gaveta, Balança COM)** | **Não** | Faltam `electron-updater` em deps (`FE-11`), certificado Authenticode e testes físicos em loja |
| **Mobile Android (Capacitor 8 `registerPlugin`, Keystore, ProGuard)** | Parcial (Alfa) | Sim (`secure-storage.service.spec.ts`) | Não em dispositivo físico | Play Console (AAB) | **Sim (Android + BT/Câmera)** | **Não** | CI publica APK debug; falta pipeline AAB assinado + hardware físico |
| **Backup/Restore Criptografado + PITR + Compose TLS** | Sim | Sim (`17/17` `apex-infra`) | **Sim (Drill MySQL `8.4.9` PASS)** | Storage off-site (S3/R2) | Não | Pendente deploy | `PS1`/`SH` validados ao vivo em `8.4.9`; k6 não executado localmente |
| **iOS Nativo / E-commerce B2C Público / PWA & Deep Links** | **Não / Protótipo** | N/A | N/A | Apple Store / Gateway B2C | iPhone/Mac | **Adiado** | Explicitamente adiados para pós-go-live Web/Desktop |
