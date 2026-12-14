# MEMÓRIA PERSISTENTE — CONTEXTO DO PROJETO (APEX GESTOR)

**Origem:** Consolidação Base Oficial 4.0 (Antigravity IDE)  
**Data de Atualização:** 2026-12-14  
**Confiabilidade:** ALTA (Verificada diretamente no código-fonte e manifestos do repositório)  
**Política de Segurança:** Nenhuma credencial, token, senha ou PII é armazenada neste arquivo.

## 1. Visão Geral e Posicionamento

O **Apex Gestor** é uma plataforma ERP/PDV corporativa voltada ao varejo de materiais de construção no Brasil, estruturada em monorepo v4.0.0 (`F:\Apex_Gestor_APP`). Combina backend **Java 25 / Spring Boot 4.0.10**, persistência **MySQL 8.4** com Flyway (`V2..V30` pareadas com H2) e auditoria Hibernate Envers, e clientes multi-plataforma em **Angular 21.2.27 LTS**, **Ionic 8.8.21**, **Capacitor 8.6.3** (Android Staff e Cliente) e **Electron 42.0.1** (PDV Desktop).

## 2. Estado Operacional Atual

- **Backend & Persistência:** Base consolidada com cadastros unificados, estoque fracionado (`BigDecimal(15,4)`, `ARC-07` `V30`), importação NF-e XML (`V22`), núcleo fiscal NF-e/NFC-e 4.00 (`V26`, sandbox/prod fail-closed, DANFE QR ZXing), vendas (PDV -> Caixa hierárquico 3 níveis com Segregação de Funções / SoD), pagamentos (PIX, TEF, Boleto CNAB, Crediário), PDV offline-first Outbox (`V28`) e Inteligência Financeira determinística (`V14..V20`, `V29`: DRE 17 linhas, Fluxo de Caixa, Conciliação, Indicadores/AdmCalc, Orçamento Multi-Filial e Forecast 7 métodos).
- **Segurança & Conformidade:** JWT com denylist, cookies `HttpOnly`/`SameSite=Strict`, CSRF, RateLimit Bucket4j, RBAC granular (`ApexPermission` com 75 permissões na base v4.0), licenciamento por módulo (`ApexFeature` com 8 features na base v4.0), isolamento multi-tenant/multi-filial por CNPJ e controles LGPD transversais testados em H2 e MySQL 8.4/Testcontainers.
- **Frontend & PDV:** Interface unificada em Angular 21.2.27 LTS (`0` CVEs em dependências de produção) com Design System 2.0, toggle de sidebar, cadastros unificados e suíte E2E em Playwright.
- **Módulo em Desenvolvimento Paralelo:** A evolução completa de Logística e Expedição (`V31..V36`, `com.apexgestor.logistica`, `ADR-010`) está isolada na branch `wip/logistica-expedicao-v31-v36` para homologação futura e não integra a base v4.0 da `main`.
- **Relatórios Técnicos:** Todos os relatórios executivos e auditorias do Apex Gestor são entregues obrigatoriamente em `.docx` na pasta `F:\Relatórios Apex Gestor\`.
