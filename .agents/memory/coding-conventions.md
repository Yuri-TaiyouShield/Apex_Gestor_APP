# MEMÓRIA PERSISTENTE — CONVENÇÕES DE CÓDIGO E ENGENHARIA

**Origem:** `AGENTS.md` (`ai-engineering-core`) + `CONTRIBUTING.md` (`Apex_Gestor_APP`)  
**Data de Atualização:** 2026-11-22  
**Confiabilidade:** ALTA (Obrigatória)

## 1. Padrões de Código (Clean Code & Anti-Clichê)

- **Java / Spring Boot 4:** Nomenclatura semântica expressando o domínio do varejo de construção. Proibido usar comentários óbvios que repitam a sintaxe; documentar apenas regras fiscais/regulatórias e decisões arquiteturais. Tratamento específico de exceções com `ProblemDetail`.
- **Hibernate / JPA:** Proibido introduzir consultas N+1. Toda query em repositório é auditada por `node scripts/audit-spring-data-jpa.cjs`. Migrações versionadas em Flyway (`V2` a `V5+`).
- **Angular 19 / TypeScript / Ionic 8:** Tipagem estrita, componentes alinhados ao Design System 2.0, conformidade WCAG 2.2 AA e testes unitários/E2E cobrindo fluxos críticos.

## 2. Governança Git e Quality Gates

- **Branches:** Letras minúsculas em kebab-case com prefixos semânticos (`feat/`, `fix/`, `refactor/`, `test/`, `docs/`, `chore/`, `perf/`, `build/`, `ci/`, `hotfix/`, `release/`).
- **Commits:** Atômicos seguindo **Conventional Commits** (`<tipo>(<escopo>): <descrição objetiva>`), sem atribuição automática de IA a menos que solicitado.
- **Verificação Antes da Conclusão:** Executar `npm run quality` e obter parecer `APPROVED` do subagente independente `code-reviewer` com evidências reais.
- **Relatórios Executivos:** Salvar exclusivamente em formato `.docx` em `F:\Relatórios Apex Gestor\`.
- **Sincronização Obrigatória do Modelo EER (`ApexBD_v4.mwb`):** Toda alteração no código que crie ou modifique tabelas, colunas, índices ou chaves estrangeiras (migrações Flyway / entidades JPA) deve atualizar o arquivo `F:\Apex_Gestor_APP\ApexBD_v4.mwb` mantendo o mesmo nome, todas as ligações (`ForeignKey` + `Connection`) e a organização visual por módulos sem sobreposição de tabelas.
- **Validação Anti-`bad cast` no `.mwb`:** Ao gerar ou editar `document.mwb.xml` dentro de `ApexBD_v4.mwb`, garantir que nenhum campo `type="int"` ou `type="real"` fique vazio (preservar explicitamente o valor `0` com checagem de string `"$v" -ne ''`) e validar ao final que a contagem de `int`/`real` inválidos e `link`s vazios seja `0` antes de concluir.
