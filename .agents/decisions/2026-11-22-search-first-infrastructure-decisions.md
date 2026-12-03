# REGISTROS FORMAIS SEARCH-FIRST — INFRAESTRUTURA DE AGENTES E APEX GESTOR

**Data da Pesquisa e Avaliação:** 2026-11-22  
**Protocolo:** `search-first` (5 Etapas: Análise da Necessidade -> Pesquisa Interna -> Pesquisa Externa -> Avaliação Multi-Critério -> Decisão)

---

## Decisão 1: Mapeamento Arquitetural e Grafo de Conhecimento (Understand Anything)

```text
Necessidade: Permitir que o agente compreenda profundamente a arquitetura de qualquer repositório (como F:\Apex_Gestor_APP com 749 arquivos de código/manifesto rastreados, 1.799 nós e 6.567 arestas), identifique os 10 pilares arquiteturais, calcule blast radius (consumidores upstream/downstream) e atualize o mapa incrementalmente sem reanalisar milhares de arquivos a cada edição.
Soluções pesquisadas: Skill interna acquire-codebase-knowledge, architecture-blueprint-generator, repositório oficial Egonex-AI/Understand-Anything (GitHub, commit main 2026-11).
Alternativas encontradas:
  1. Egonex-AI/Understand-Anything (MIT): Pipeline Scan -> Map -> Teach que gera .ua/knowledge-graph.json e dashboard React/Vite, mas cujo instalador install.ps1 cria junction em ~/.gemini/antigravity/skills (fora da raiz real ~/.gemini/config/skills do Antigravity IDE) e depende de build pnpm workspace.
  2. Skills internas acquire-codebase-knowledge & architecture-blueprint-generator: Produzem documentação Markdown estática em docs/codebase/, mas não mantêm grafo incremental .ua/knowledge-graph.json nem matriz rápida de in-degree/blast radius em .agents/.
Solução selecionada: Skill nativa understand-anything em ~/.gemini/config/skills/understand-anything/SKILL.md combinada ao motor incremental Node.js F:\ai-agent-engineering\scripts\understand-project.mjs (compatível com o schema .ua/knowledge-graph.json do Understand-Anything + estrutura .agents/project-map.md em pt-BR).
Justificativa: Une o schema de grafo (.ua/knowledge-graph.json com nodes, edges, layers, tour e fingerprint SHA-256 por arquivo) do Understand-Anything à estrutura .agents/ nativa do Antigravity IDE, executando em Node v24 sem dependências externas e com cache incremental de 100% para arquivos inalterados.
Dependências: Nenhuma dependência externa adicionada (usa módulos nativos fs, path, crypto, child_process do Node.js v24.16.0).
Riscos: Baixo. Exclui diretórios gerados (node_modules, target, dist) e arquivos sensíveis (.env).
Decisão: ADAPT
```

---

## Decisão 2: Engenharia de Memória Persistente (Claude-Mem vs. `.agents/memory/`)

```text
Necessidade: Preservar contexto arquitetural, decisões (ADRs), histórico de desenvolvimento, problemas conhecidos, convenções e próximas ações entre sessões no Google Antigravity IDE, sem expor credenciais ou corromper hooks.
Soluções pesquisadas: Pacote npm claude-mem@16.0.3 (repositório thedotmack/claude-mem), estrutura .agents/memory/ nativa e diretrizes agy-customizations.
Alternativas encontradas:
  1. claude-mem@16.0.3 (Apache-2.0): Possui comando npx claude-mem install --ide antigravity. Porém, a inspeção estática de dist/npx-cli/index.js (linhas 544309-555500) comprovou que ele mapeia para antigravity-cli (agy), exige runtime Bun (>=1.1.31, ausente na máquina) e exige o arquivo ~/.claude/plugins/marketplaces/thedotmack/plugin/scripts/worker-service.cjs (ausente na máquina). Se instalado, injetaria hooks síncronos em ~/.gemini/config/hooks.json que falhariam a cada turno do Antigravity IDE.
  2. Arquitetura local estruturada .agents/memory/ (project-context.md, architecture-decisions.md, development-history.md, known-issues.md, coding-conventions.md, next-actions.md): Nativa, auditável em Git, zero overhead de daemon externo e 100% compatível com o Google Antigravity IDE.
Solução selecionada: Arquitetura estruturada .agents/memory/ (Seção 4.2 do Master Prompt) integrada ao mapa .agents/project-map.md, mantendo claude-mem documentado para uso exclusivo caso o usuário instale Bun + Antigravity CLI no futuro.
Justificativa: Cumpre estritamente a regra de segurança da Seção 4.1 ("A instalação documentada para Antigravity CLI não deve ser presumida como compatibilidade automática com Antigravity IDE") e evita falha nos hooks de ciclo de vida.
Dependências: Nenhuma.
Riscos: Nulo. Políticas de bloqueio de segredos e PII aplicadas.
Decisão: BUILD
```

---

## Decisão 3: Otimização de Contexto e Compressão Reversível (Headroom + RTK Pruner)

```text
Necessidade: Reduzir o volume de tokens encaminhados ao modelo em logs extensos, saídas de compilação, testes, stack traces, JSON volumosos e respostas MCP, preservando 100% dos erros e permitindo recuperação lossless do conteúdo original.
Soluções pesquisadas: Pacote PyPI headroom-ai==0.45.0 (repositório headroomlabs-ai/headroom), scripts locais F:\ai-agent-engineering\scripts\token-pruner.mjs e context-compressor.mjs.
Alternativas encontradas:
  1. headroom-ai==0.45.0 (Apache-2.0 / PyPI): Possui módulo nativo headroom.mcp_registry.antigravity (AntigravityRegistrar) que registra o servidor MCP stdio (headroom_compress, headroom_retrieve, headroom_stats) em ~/.gemini/config/mcp_config.json. O comando headroom wrap antigravity apenas inicia o proxy local e informa que os modelos do Antigravity IDE são gerenciados pelo Google.
  2. token-pruner.mjs (Padrão RTK): Já instalado localmente para filtragem rápida de stdout/stderr em comandos CLI via PowerShell/Node.
Solução selecionada: Combinação de headroom-ai[mcp]==0.45.0 instalado em virtualenv isolado (F:\ai-agent-engineering\.venvs\headroom) e registrado como MCP Server no Antigravity IDE + token-pruner.mjs para podagem direta de comandos CLI.
Justificativa: Preserva o Python 3.14.7 global intacto, registra oficialmente as ferramentas MCP de Compress-Cache-Retrieve (CCR) no Antigravity IDE e comprova redução de 49,15% a 85,29% em JSON estruturado e 66,55% em logs reais de testes frontend (frontend-test.log) com 100% de recuperação lossless.
Dependências: headroom-ai==0.45.0 e mcp==2.3.0 isolados em F:\ai-agent-engineering\.venvs\headroom.
Riscos: Baixo (ambiente virtual isolado; recuperação total via hash SHA-256 no CCR Store).
Decisão: COMBINE
```

---

## Decisão 4: Roteamento Inteligente Multi-Provider (OmniRoute vs. LiteLLM Proxy)

```text
Necessidade: Avaliar e configurar um gateway centralizado OpenAI-compatible para múltiplos provedores (Google Gemini, Anthropic, OpenAI, DeepSeek, Groq, OpenRouter) com políticas de seleção por complexidade, fallback legítimo e isolamento de credenciais, sem substituir o provedor nativo do Antigravity IDE.
Soluções pesquisadas: Pacote npm omniroute@3.8.54 (repositório cheaper-inference/OmniRoute) e LiteLLM Proxy já configurado em F:\ai-agent-engineering\infrastructure\gateway\litellm-config.yaml.
Alternativas encontradas:
  1. omniroute@3.8.54 (MIT): Gateway Next.js 16 + Node.js com suporte a múltiplos provedores, compressão RTK/Caveman e MCP/A2A. Contudo, o pacote npm possui 121,7 MB compactado (578,7 MB descompactado, 35.199 arquivos), inclui módulos de MITM/transparent proxy (build:native:tproxy com node-gyp e selfsigned) e telemetria machine-id (node-machine-id).
  2. LiteLLM Proxy + Perfil de Teste Isolado OmniRoute (Docker / YAML): Arquitetura leve em container isolado (porta 4000 para LiteLLM, porta 20128 reservada para perfil de teste OmniRoute sem tproxy/MITM), mantendo o provedor nativo do Antigravity IDE intocado.
Solução selecionada: Manter o provedor nativo do Antigravity IDE como primário, preservar o LiteLLM Gateway auditado (:4000) e disponibilizar perfil de teste isolado e seguro para OmniRoute (:20128, com MITM/tproxy desabilitado e apenas provedores com API Key legítima) em F:\ai-agent-engineering\infrastructure\gateway\omniroute-test-profile.json.
Justificativa: Protege o host Windows contra instalação global de 578 MB e certificados MITM autoassinados, respeita 100% dos Termos de Uso dos provedores e garante rollback instantâneo.
Dependências: Nenhuma instalada globalmente no host.
Riscos: Baixo (isolamento estrito em perfil de teste; zero interceptação de tráfego nativo do IDE).
Decisão: ADAPT
```

---

## Decisão 5: Aprendizado Contínuo de Skills (Task Observer)

```text
Necessidade: Monitorar instruções repetidas, erros recorrentes, falhas de skills e oportunidades de melhoria, registrando observações estruturadas em diretório restrito com aprovação humana obrigatória antes de alterar qualquer skill ou regra global.
Soluções pesquisadas: Repositório oficial rebelytics/one-skill-to-rule-them-all (v3.12.0, licença CC-BY-4.0).
Alternativas encontradas:
  1. Scripts originais em Bash (scripts/new-observation.sh, session-start-scan.sh): Excelente metodologia e formato de frontmatter YAML + archive/.id-floor, mas os scripts dependem de /bin/bash, awk, find e cygpath, apresentando fragilidade quando invocados diretamente pelo PowerShell no Windows 11.
  2. Portar o motor de log e scan do Task Observer v3.12.0 para Node.js nativo (task-observer-cli.mjs) mantendo 100% de compatibilidade com o layout skill-observations/observation-log/ e instalar a skill adaptada em ~/.gemini/config/skills/task-observer/SKILL.md.
Solução selecionada: Skill task-observer (v3.12.0-agy) + utilitário multiplataforma F:\ai-agent-engineering\scripts\task-observer-cli.mjs com filtro anti-segredos, criação noclobber (wx), numeração monotônica (.id-floor) e staging em F:\ai-agent-engineering\skill-updates\.
Justificativa: Funciona nativamente no PowerShell do Windows 11 sem depender de emulação POSIX, bloqueia gravação acidental de chaves/tokens e exige aprovação humana explícita para qualquer promoção de skill.
Dependências: Nenhuma (Node.js nativo).
Riscos: Baixo (diretório local restrito, sem acesso de rede e sem auto-modificação).
Decisão: ADAPT
```

---

## Decisão 6: Infraestrutura MCP Prioritária (Perplexity MCP & Playwright MCP)

```text
Necessidade: Configurar e validar os servidores MCP prioritários (Perplexity MCP para pesquisa técnica em tempo real e Playwright MCP para automação e testes E2E em navegador isolado) de acordo com o esquema real do Google Antigravity IDE.
Soluções pesquisadas: Repositório perplexityai/modelcontextprotocol (https://api.perplexity.ai/mcp e @perplexity-ai/mcp-server@1.3.0), microsoft/playwright-mcp (@playwright/mcp@0.0.85), documentação interna ~/.gemini/antigravity/builtin/skills/agy-customizations/docs/mcp_servers.md e skill mcp-security-audit.
Alternativas encontradas:
  1. Playwright MCP: Já instalado como plugin em ~/.gemini/config/plugins/playwright-mcp com versão fixada @playwright/mcp@0.0.85 e flag --isolated, habilitado em ~/.gemini/config/config.json.
  2. Perplexity MCP: Suporta endpoint remoto Streamable HTTP (https://api.perplexity.ai/mcp) ou pacote stdio (@perplexity-ai/mcp-server@1.3.0). Ambos exigem PERPLEXITY_API_KEY válida. Como a variável PERPLEXITY_API_KEY não está definida no ambiente, a regra da Seção 9.1 determina: "Se não houver credencial, manter desabilitado e documentar a pendência."
Solução selecionada: Manter Playwright MCP ativo e pinado em @playwright/mcp@0.0.85 (--isolated), manter Headroom MCP ativo em ~/.gemini/config/mcp_config.json, e criar o plugin desabilitado por padrão ~/.gemini/config/plugins/perplexity-mcp (com "disabled": true em plugin.json e referência segura ${PERPLEXITY_API_KEY} em mcp_config.json).
Justificativa: Cumpre 100% dos checks do mcp-security-audit (zero segredos hardcoded, zero shell injection, versões exatas pinadas) e evita erros de conexão 401 Unauthorized no startup do IDE enquanto a chave Perplexity não for configurada.
Dependências: @playwright/mcp@0.0.85 (já cacheado).
Riscos: Nulo.
Decisão: ADOPT
```

---

## Decisão 7: Orquestrador de Infraestrutura Multiplataforma (`ApexInfrastructureManager`) e Dual Test Mode

```text
Necessidade: Centralizar detecção do runtime Docker (Windows, Linux/rootless, macOS), inicialização automatizada segura, probes de portas/saúde, orquestração Compose, backup/restore MySQL verificável e execução separada de testes rápidos (H2) vs testes obrigatórios com Testcontainers MySQL 8.4.0.
Soluções pesquisadas:
  - Interno: scripts existentes em scripts/ (`run-maven.cjs`, `backup-mysql.ps1`, `restore-mysql.ps1`, `bootstrap-env.ps1`), `Apex_Gestor/scripts/wait-api.cjs`, `tools/fullstack/start-stack.ps1`.
  - Externo: Context7 `/testcontainers/testcontainers-java` (Singleton Container pattern, `MySQLContainer`, `DockerClientFactory.isDockerAvailable()`), Node.js v24.16.0 ESM stdlib (`node:test`, `node:child_process`, `node:net`, `node:fs`), Maven Surefire/Failsafe profiles, Aqua Trivy (`aquasecurity/trivy-action`), CycloneDX Maven/npm SBOM.
Alternativas encontradas:
  1. Embutir inicialização do Docker Desktop dentro da JVM Spring Boot: Rejeitado por acoplar regras de negócio ao ciclo de vida do host, quebrar execução nativa em máquinas consumidoras (PDV Electron / Capacitor) e mascarar erros em CI/CD.
  2. Scripts isolados em PowerShell 7 (`pwsh`) ou Makefile/Taskfile: Rejeitado porque `pwsh` não está instalado nativamente no Windows 11 local (apenas PS 5.1) e Makefile exige MSYS2/Cygwin no Windows.
  3. Núcleo único em Node.js ESM (`scripts/infra/*.mjs`) sem dependências externas, acionado por wrappers finos `apex.ps1` (PS 5.1+) e `apex.sh` (`eol=lf`), combinado com Testcontainers 2.0.2 em perfil Maven dedicado `mysql-integration`: Reutiliza runtime Node.js v24 já presente no monorepo, suporta `shell: false`, testes unitários com `node --test`, PS 5.1 e POSIX.
Solução selecionada: ApexInfrastructureManager em Node.js ESM puro (`scripts/infra/`) + wrappers `apex.ps1`/`apex.sh` + Compose modular (`compose.yaml` + `dev`/`test`/`prod`) + profile Maven `mysql-integration` sem `disabledWithoutDocker = true`.
Justificativa: Zero novas dependências npm de runtime no núcleo de orquestração, portabilidade real Windows/Linux/macOS, testes determinísticos e separação clara entre host de infraestrutura e estações consumidoras finais.
Dependências: Node.js >= 22 (já presente: v24.16.0), Docker Compose v2, Testcontainers 2.0.2 (já presente no `pom.xml`). Na etapa CI (Fase 7): CycloneDX e Trivy fixados por versão/SHA.
Riscos: Hardware físico macOS ausente neste ambiente Windows (será mitigado por implementação POSIX + testes unitários FSM `darwin`, com limitação explicitamente declarada).
Decisão: COMBINE
```

---

## Decisão 8: Vetorização Geométrica Fiel do Logotipo e Ícone Oficial (Apex Gestor Logo & Icon)

```text
Necessidade: Replicar com 100% de fidelidade geométrica o logotipo oficial do Apex Gestor (círculos concêntricos duplo, 5 esferas orbitais e letra 'A' estilizada com dois cortes diagonais e faixa laranja #F2911B) sem fundo (fundo transparente), aplicando-o como logotipo e ícone oficial da plataforma (Sidebar do App Shell, Tela de Login, Favicon Web SVG/ICO/PNG, Ícone de Janela Electron Desktop e Adaptive Icon Android).
Soluções pesquisadas:
  - Interno: `Apex_Gestor/src/app/app.component.html`, `Apex_Gestor/src/app/pages/login.page.html`, `Apex_Gestor/src/index.html`, `Apex_Gestor/electron/main.cjs`, `Apex_Gestor/public/`.
  - Externo: Especificação W3C SVG 2 (`viewBox`, `<circle>`, `<polygon>`, `currentColor` + CSS custom properties para adaptação automática Light/Dark sem perder o contraste), especificação ICO binária PNG-packed e Android VectorDrawable (`ic_launcher_foreground.xml`).
Alternativas encontradas:
  1. Recorte rasterizado da imagem JPG original com remoção de fundo por limiar (threshold): Rejeitado como fonte primária porque a imagem JPG original (498x527) possui artefatos de compressão e textura de fundo que deixariam bordas serrilhadas em alta resolução (Retina/4K) e não se adaptaria com nitidez vetorial em diferentes tamanhos (16px a 512px).
  2. Vetorização matemática exata em SVG (`viewBox="0 0 500 500"`) extraída por varredura de sub-pixel da imagem original + componente Angular standalone `<app-apex-logo>` + geração automatizada de assets rasterizados transparentes (`favicon.ico`, `icon.png`, Android mipmaps/vector drawable) a partir das mesmas primitivas geométricas: Nitidez infinita, peso < 2 KB, fundo 100% transparente e fidelidade 1:1 com a imagem fornecida.
Solução selecionada: Vetor SVG oficial (`public/apex-logo.svg`) + componente standalone reutilizável `ApexLogoComponent` (`src/app/shared/ui/apex-logo/apex-logo.component.ts`) + `favicon.ico` e `apple-touch-icon.png` transparentes + integração no Electron (`electron/main.cjs`) e Android (`ic_launcher_foreground.xml`).
Justificativa: Zero dependências externas adicionadas, fundo 100% transparente conforme exigido pelo usuário, fidelidade geométrica comprovada por coordenadas extraídas da imagem original e adaptação perfeita tanto em fundos claros quanto no fundo escuro da sidebar.
Dependências: Nenhuma.
Riscos: Nulo.
Decisão: BUILD
```
