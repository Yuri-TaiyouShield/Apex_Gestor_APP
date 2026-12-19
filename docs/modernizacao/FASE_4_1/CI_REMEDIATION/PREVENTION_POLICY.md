# Política de Prevenção de Recorrência — CI/CD, Portabilidade, Segurança e Testes

## 1. Portabilidade de Testes (Linux / Windows / Paralelismo)

1. **Proibição de IDs baseados em `System.nanoTime()` ou `currentTimeMillis()`:** todo novo teste Java que precise de código curto, EAN-13, CPF ou identificador único deve utilizar `com.apexgestor.testing.TestIdGenerator` (`shortCode`, `ean13`, `cpf11`, `numericSuffix`, `uniqueTag`).
2. **Locale e paths explícitos:** utilizar `Locale.ROOT` para normalizações técnicas e `Path.of(...)` em vez de separadores literais de Windows (`\`).
3. **CI Linux como fonte de verdade:** nenhuma PR deve ser considerada pronta com validação apenas em Windows local; a suíte completa precisa passar no runner Linux (`ubuntu-latest`) e Windows (`windows-latest`, para Electron).

## 2. Ciclo de Vida de Autenticação e Testes de Segurança

1. **Nunca reutilizar token após logout:** qualquer teste que invoque `/api/auth/logout` deve obrigatoriamente validar `401 Unauthorized` para o token revogado e autenticar nova sessão antes de prosseguir.
2. **Cobertura contínua de revogação e Actuator:** `AuthAndRbacSecurityTests` e `ActuatorHardeningSecurityTests` garantem regressão automática para revogação imediata de JWT, rotação de refresh token, desativação de usuário, bloqueio de `/cloudfoundryapplication*`, bloqueio de caminhos alternativos de Health Groups e exposição mínima de `/actuator/health`.

## 3. Gestão Contínua de Dependências e Supply Chain

1. **Dependabot ativo (`.github/dependabot.yml`):** configurado em cadência semanal com limites controlados de PRs abertas (sem auto-merge) para:
   - `github-actions` (`/`, limite 5)
   - `maven` (`/Apex-Gestordemo`, limite 10)
   - `npm` (`/Apex_Gestor` limite 10 e `/` limite 5)
   - `docker` (`/Apex-Gestordemo` e `/Apex_Gestor`, limite 5 cada)
   - `docker-compose` (`/`, limite 5)
2. **Política de patches de segurança:** vulnerabilidades `CRITICAL`/`HIGH` com patch disponível na mesma linha minor (como Spring Boot `4.0.x` ou Angular `21.2.x`) devem ser atualizadas via BOM/parent sem exclusões artificiais de scanner nem overrides sem análise.

## 4. Quality Gates e Proteção Recomendada para `main`

Recomenda-se exigir como checks obrigatórios na proteção da branch `main` (após aprovação humana do merge):
- `SecDevOps Static Gates`
- `SBOM, Licenses & Trivy Vulnerability Gate`
- `Backend Spring Boot` e `Audit and Fast Backend Tests`
- `MySQL 8.4 Testcontainers Integration`
- `Docker Compose Stack & Playwright E2E`
- `Web Cliente Angular`
- `Desktop Electron Windows`
- `Android Apps Ionic (Signed Release / CI Debug Verification)`
- `IaC Misconfiguration & Secret Audit`
- `Analyze (javascript-typescript)`, `Analyze (java-kotlin)` e `Analyze (actions)` (GitHub CodeQL Default Setup)
- Revisão humana obrigatória antes de qualquer merge na `main`.
