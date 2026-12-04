# MEMÓRIA PERSISTENTE — PROBLEMAS CONHECIDOS E RESTRIÇÕES

**Origem:** Diagnóstico Técnico do Ambiente e Repositório  
**Data de Atualização:** 2026-11-26  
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

## 3. Pendencias Pos-Modernizacao (2026-12-04)

1. **Thresholds `karma.conf.js` vs. Modulos PDV Offline/Hardware:** `378/378` specs executam com sucesso, mas a cobertura agregada (`80.7%` stmts, `66.51%` branches, `77.01%` funcs, `81.83%` lines) fica abaixo dos thresholds `{82, 69, 78, 84}` definidos antes da entrada de `core/offline` e `core/hardware`.
2. **Validacao Live Dependente de Docker / `k6` / Credenciais Externas:** Daemon Docker Desktop Linux offline e binario `k6` ausente nesta estacao impediram execucao live de `compose.test.yaml --profile e2e`, `verify-backup-restore` e carga `k6`; transmissao SEFAZ/PIX/TEF/SPC/WhatsApp em producao requer certificados A1, CSC e chaves reais do cliente.
3. **Templates ECC em `.agents/` Nao-Rastreados:** `node scripts/audit-no-secrets.cjs` sinaliza exemplos sinteticos em `.agents/agents/opensource-forker.md` e `.agents/workflows/update-docs.md` (nao rastreados no Git); todos os `1.452` arquivos rastreados passam com `0` achados.
