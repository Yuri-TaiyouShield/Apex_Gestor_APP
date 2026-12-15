# MEMÓRIA PERSISTENTE — CONTEXTO DO PROJETO (APEX GESTOR)

**Origem:** Auditoria e Mapeamento Arquitetural Automático (Antigravity IDE)  
**Data de Atualização:** 2026-11-22  
**Confiabilidade:** ALTA (Verificada diretamente no código-fonte e manifestos do repositório)  
**Política de Segurança:** Nenhuma credencial, token, senha ou PII é armazenada neste arquivo.

## 1. Visão Geral e Posicionamento

O **Apex Gestor** é uma plataforma ERP/PDV corporativa voltada ao varejo de materiais de construção no Brasil, estruturada em monorepo v4.0.0 (`F:\Apex_Gestor_APP`). Combina backend Java 25 / Spring Boot 4.0.0, persistência MySQL 8.4 com Flyway e auditoria Hibernate Envers, e clientes multi-plataforma em Angular 19.2, Ionic 8.8, Capacitor 8.3 (Android Staff e Cliente) e Electron 42.0 (PDV Desktop).

## 2. Estado Operacional Atual

- **Backend & Persistência:** Homologado localmente com módulos de cadastros unificados, estoque, nota fiscal de entrada (custo médio), vendas (fluxo Vendedor -> Caixa com Segregação de Funções / SoD), despesas e relatórios financeiros.
- **Segurança & Conformidade:** JWT, RBAC granular (`ApexPermission` com 41 pontos de consumo), controle de licenciamento por módulo (`ApexFeature` com 17 pontos de consumo), multi-tenant scope e controles LGPD transversais testados em H2 e MySQL/Testcontainers.
- **Frontend & PDV:** Interface unificada com Design System 2.0, toggle de sidebar, cadastros unificados e suíte E2E em Playwright.
- **Relatórios Técnicos:** Todos os relatórios executivos e auditorias do Apex Gestor são entregues obrigatoriamente em `.docx` na pasta `F:\Relatórios Apex Gestor\`.
