# Correção de Teste de Autenticação e Revogação de Sessão MySQL

- **Commit:** `04edfd0e` (`test(mysql): validate revoked and active manager sessions`)
- **Arquivo principal:** `Apex-Gestordemo/src/test/java/com/Apex/Apex_Gestordemo/MySqlOperationalFlowTests.java`
- **Regressão ampliada:** `Apex-Gestordemo/src/test/java/com/apexgestor/security/AuthAndRbacSecurityTests.java`

## 1. Causa-Raiz

Na linha `209` de `MySqlOperationalFlowTests.java`, o teste realiza `POST /api/auth/logout` com o token `manager` (`v5_gerente`). Com o hardening de revogação imediata de sessão/JTI em vigor, o backend revoga o access token imediatamente e passa a responder `401 Unauthorized` (`Token invalido ou expirado.`).

Entretanto, a linha `225` reutilizava o mesmo token `manager` já revogado para chamar `GET /api/usuarios` esperando `200 OK` — apesar de o próprio teste já fazer um novo login (`String managerActive = login("v5_gerente")`) na linha `231`.

## 2. Correção Aplicada (Sem Enfraquecer a Segurança)

1. Preservada integralmente a revogação imediata de JWT e a denylist de sessões no backend.
2. Reestruturado `MySqlOperationalFlowTests.java` (linhas `222–235`) para:
   - Tentar acessar `GET /api/usuarios` com o token `manager` revogado e exigir **`401 Unauthorized`**.
   - Executar novo login (`String managerActive = login("v5_gerente")`) e confirmar `managerActive != manager`.
   - Acessar `GET /api/usuarios` com `managerActive`, exigir **`200 OK`** e validar ausência de vazamento de campos sensíveis (`senha`, `hash`, `refreshToken`, `accessToken`).
   - Reutilizar `managerActive` na sequência de smoke HTTP financeira.
3. Auditados os testes de ciclo de vida de autenticação (`AuthServiceTests`, `AuthLoginAndRbacFlowTests`, `AuthAndRbacSecurityTests`) e adicionado o teste `sessaoRevogadaTokenExpiradoEReautenticacaoSobConcorrenciaMantemSeguranca` em `AuthAndRbacSecurityTests.java`, validando:
   - Rejeição (`401`) de JWT expirado (`Duration.ofSeconds(-5)`).
   - Múltiplas sessões em sequência com logout das anteriores: tokens antigos sempre retornam `401`, refresh tokens revogados sempre retornam `401`, e a sessão ativa permanece funcional (`200`).
   - Cobertura já existente confirmada para troca de filial revogando refresh anterior, desativação de usuário revogando JWT ativo e rotação/reutilização de refresh token com cookies HttpOnly + CSRF.

## 3. Evidência de Validação

- `AuthAndRbacSecurityTests`: **`7/7 PASS`** (`0` falhas, `0` skips).
- `mvn clean verify` completo: **`234/234 PASS`**.
- Execução real do `MySqlOperationalFlowTests` via Testcontainers MySQL `8.4` validada na rodada atualizada do GitHub Actions (registrada em `CI_CD_PIPELINE_VALIDATION.md`).
