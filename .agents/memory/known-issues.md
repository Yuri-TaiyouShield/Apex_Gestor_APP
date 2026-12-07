# MEMÓRIA PERSISTENTE — PROBLEMAS CONHECIDOS E RESTRIÇÕES

**Origem:** Diagnóstico Técnico do Ambiente e Repositório  
**Data de Atualização:** 2026-12-06  
**Confiabilidade:** ALTA

## 1. Ambiente e Infraestrutura Local

1. **Alias `python.exe` da Microsoft Store no Windows 11:**
   - O comando `python` sem caminho completo aponta para o stub `C:\Users\ancan\AppData\Local\Microsoft\WindowsApps\python.exe`.
   - **Solução Implementada:** Utilizar sempre o binário real `C:\Users\ancan\AppData\Local\Programs\Python\Python314\python.exe` ou o virtualenv isolado `F:\ai-agent-engineering\.venvs\headroom\Scripts\python.exe`.
2. **Daemon do Docker Desktop Parado por Padrão:**
   - Os serviços containerizados (MySQL 8.4 na porta `2705`, Testcontainers, Redis na porta `6379` e LiteLLM/OmniRoute) requerem que o Docker Desktop seja iniciado antes da execução.
3. **Credenciais Externas Pendentes em Variáveis de Ambiente:**
   - `PERPLEXITY_API_KEY` e `GITHUB_MCP_PAT` não estão definidas nas variáveis de ambiente globais do sistema. Os respectivos servidores MCP permanecem documentados e configurados com referências `${ENV_VAR}` seguras (sem chaves hardcoded), aguardando injeção de credencial quando autorizado pelo usuário.

## 2. Produto Apex Gestor (Bloqueios para Go-Live Fiscal Nacional)

1. **Emissão e Consulta Fiscal SEFAZ por UF:** A importação de NF-e atual (`V22`) opera em modo **manual offline** por upload/colagem de arquivo XML (`sefazVerificada = false`). Consulta automática DF-e, emissão de NFC-e/NF-e/SAT e gestão de certificado digital A1 permanecem fora de escopo para fase fiscal posterior.
2. **Agendamento Completo de Entregas:** Vendas registram observações de entrega por transação (`observacao_entrega`), mas calendário, roteirização e agenda de entregadores ficam para etapa futura.
3. **Budget Inicial do Bundle Angular (`build:web`):** O build de produção completou com sucesso, emitindo aviso de orçamento inicial de `1.29 MB` frente ao limite de `1.25 MB` (+36.56 kB) em `angular.json`. Zero warnings de código Angular (`NG81*`).
4. **Observabilidade e Backup em Produção:** Runbooks de backup/restore automatizado e exportação OTLP de produção precisam ser validados no ambiente cloud alvo.

## 3. Pendencias Pos-Fase 4 (`14796312`, 2026-12-06)

1. **Bloqueios Mecanicos de Merge na `main` (`MERGE-01` & `SEC-F4-05`):**
   - `git merge-tree --write-tree main HEAD` aponta **15 conflitos** (`4` commits legados em `main` vs `82` em `HEAD`), exigindo reconciliacao `main -> HEAD` e decisao sobre o job `pages-web-client`.
   - `npm --prefix Apex_Gestor audit --omit=dev` retorna **`EXIT 1`** (**8 vulns: 4 high, 4 moderate** em `@angular/* <=19.2.25`), exigindo major upgrade (`20.x`/`22.x`) antes de passar no CI `web-client` / Trivy.
2. **Achados do Playwright E2E Live (`13/24` completo, `14/22` sem `finance-ux-scroll`):**
   - `multifilial-isolation.spec.ts` teste 2: `GET /api/produtos` aceitou `X-Filial-Id: 999999` com HTTP `200` (backend nao le/valida `X-Filial-Id`).
   - `nfe-xml-import.spec.ts`: `POST /api/nfs/xml/pre-analisar` retornou `400`; `operational-flow.spec.ts`: timeout 90s no seletor `Cimento HML 50kg`.
   - `ApiReadinessService.waitForApi()` (`3500ms`) sofre `net::ERR_ABORTED` em `/actuator/health` apos multiplos contextos no worker Playwright (`finance-ux-scroll` Tablet/Dark e apos timeout longo).
3. **Pendencias Operacionais Pre-Piloto (`ARC-05/07`, `DANFE-QR`, Hardware & Servicos Externos):**
   - `DanfeRenderer.desenharMatrizQrVisual` gera matriz visual SHA-256 em **PDF** (exige ZXing ISO 18004 antes de NFC-e em producao; ESC/POS `GS ( k` ja e nativo).
   - Residuais `ARC-05/07` (estorno PIX/Cartao no `CaixaSessao`, movimentos `PERDA`/`AVARIA`, transferencia destino, devolucao/troca parcial), `electron-updater` ausente em deps (`FE-11`), `k6` nao instalado localmente e transmissao SEFAZ/TEF/PIX dependente de certificados/credenciais reais.
