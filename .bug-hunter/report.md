# Bug Hunter Report

- Findings reviewed: 12
- Confirmed: 10
- Dismissed: 1
- Manual review: 1
- Unreviewed: 0

## Confirmed Bugs
- BUG-2 | High | Apex-Gestordemo/src/main/java/Controller/AuthController.java | POST /api/auth/logout não revoga os refresh tokens ativos do usuário autenticado quando o campo refreshToken é omitido no corpo da requisição, mantendo tokens de 30 dias válidos após todos os logouts executados pelo cliente Angular/Electron/Mobile.
  Confidence: 97 (high) | INDEPENDENTLY_VERIFIED
  Analysis: High: falha comprovada de revogação de sessão no logout. AuthController.java:52 só revoga refreshToken quando enviado no body, enquanto Apex_Gestor/src/app/core/auth.service.ts:76 envia apenas { reason } (contrato fixado em auth.service.spec.ts:239-251). Como resultado, 100% dos logouts nos clientes oficiais mantêm os refresh tokens de 30 dias válidos no banco.
- BUG-3 | High | Apex-Gestordemo/src/main/java/Service/AuthService.java | AuthService.refresh executa leitura sem lock pessimista/otimista sobre RefreshToken antes de definir revokedAt, permitindo que requisições concorrentes com o mesmo refreshToken emitam múltiplos pares de tokens válidos e contornem a revogação em cadeia de reuso (revokeActiveTokens).
  Confidence: 93 (high) | INDEPENDENTLY_VERIFIED
  Analysis: High: condição de corrida (TOCTOU) verificada na rotação de refresh token em AuthService.java:84-106. A leitura via findByTokenHash sem lock pessimista/otimista permite que duas chamadas simultâneas com o mesmo refreshToken leiam revokedAt == null, emitam múltiplos pares de tokens válidos e contornem a detecção de reuso em revokeActiveTokens().
- BUG-4 | Medium | Apex-Gestordemo/src/main/java/Controller/VendaPagamentoController.java | GET /api/pagamentosvenda e GET /api/pagamentosvenda/buscar exigem apenas SALE_HISTORY_VIEW sem filtrar a titularidade do vendedor (vendedorPuro), expondo valores pagos, formas de pagamento, parcelas e creditoId de vendas de outros vendedores da mesma filial.
  Confidence: 95 (high) | INDEPENDENTLY_VERIFIED
  Analysis: Medium: quebra de isolamento horizontal por vendedor intra-filial verificada em VendaPagamentoController.java:17-18. O papel ROLE_VENDEDOR possui SALE_HISTORY_VIEW e obtém via /api/pagamentosvenda os dados de pagamento, parcelas e créditos de vendas de outros vendedores cujo acesso em /api/vendas/{id} é negado com HTTP 403.
- BUG-5 | High | Apex-Gestordemo/src/main/java/Service/CaixaService.java | CaixaService.saldoAtual soma integralmente totalVendas (incluindo PIX, cartões, boleto e Crédito/Vale) ao saldo físico esperado da gaveta, permitindo sangrias acima do numerário físico disponível e gerando quebra contábil negativa (diferencaFechamento) no fechamento de qualquer caixa com vendas não pagas em dinheiro.
  Confidence: 95 (high) | INDEPENDENTLY_VERIFIED
  Analysis: High: corrupção da conciliação física de caixa no fluxo padrão de vendas não pagas em espécie. VendaService.java:303 acumula o valor total de vendas (incluindo PIX, cartão, boleto e vale) em CaixaSessao.totalVendas, e CaixaService.java:229-234 usa totalVendas para calcular saldoAtual(), liberando sangrias acima do dinheiro físico na gaveta e gerando diferencaFechamento negativa incorreta no fechamento.
- BUG-6 | Medium | Apex-Gestordemo/src/main/java/Service/ForecastEstrategicoService.java | compararExercicio recalcula a projeção em tempo real com LocalDate.now() mesmo para versões com status PUBLICADO e sem filtros ad-hoc, violando a imutabilidade do snapshot congelado e divergindo dos saldos de caixa, NCG e DRE retornados por detalhar().
  Confidence: 92 (high) | INDEPENDENTLY_VERIFIED
  Analysis: Medium: violação da imutabilidade de versões PUBLICADO em ForecastEstrategicoService.compararExercicio (linhas 887-889), que recalcula a projeção sobre saldos vivos e LocalDate.now() em vez de utilizar snapshotJson quando não há filtros ad-hoc, divergindo de detalhar() (linhas 249-255).
- BUG-7 | Medium | Apex-Gestordemo/src/main/java/Service/ForecastEstrategicoService.java | ForecastEstrategicoService.criar passa anoReferencia=null para buscarOrcamentoAprovadoExercicio (deixando orcamentoReferenciaId e orcamentoVersaoRefId nulos embora o cálculo use o orçamento aprovado do ano) e validarRegrasInput rejeita ajustes manuais negativos em contas analíticas das linhas sinalizadas 12 e 14 quando numeroLinhaDre é omitido.
  Confidence: 93 (high) | INDEPENDENTLY_VERIFIED
  Analysis: Medium: dois defeitos lógicos confirmados em ForecastEstrategicoService.java: (1) criar() na linha 390 passa anoReferencia=null para buscarOrcamentoAprovadoExercicio, deixando orcamentoReferenciaId/orcamentoVersaoRefId nulos apesar de o motor usar o orçamento aprovado do exercício; (2) validarRegrasInput na linha 1571 bloqueia ajustes manuais negativos por planoContaId em contas analíticas de grupos sinalizados (linhas 12 e 14) quando numeroLinhaDre não é informado.
- BUG-8 | Low | Apex-Gestordemo/src/main/resources/db/migration-mysql/V19__planejamento_forecast.sql | As colunas totalizadoras de forecast_versao (receita_bruta_projetada, despesas_projetadas, lucro_liquido_projetado, saldo_caixa_final_projetado etc.) usam DECIMAL(15,2) — a mesma precisão de uma única célula mensal — causando overflow SQL (HTTP 409 DataIntegrityViolationException) ao persistir horizontes de 12 a 24 meses com valores válidos no DTO e aceitos em simular-previa.
  Confidence: 90 (high) | INDEPENDENTLY_VERIFIED
  Analysis: Low: subdimensionamento numérico verificado em V19__planejamento_forecast.sql:91-101 e ForecastVersao.java:119-150. As colunas totalizadoras do horizonte (até 24 meses) usam DECIMAL(15,2), mesma escala de uma única célula mensal aceita no DTO e em simular-previa, causando overflow SQL em valores próximos ao teto permitido.
- BUG-9 | Medium | Apex_Gestor/src/app/core/auth.interceptor.ts | Ao receber HTTP 401 com token expirado, authInterceptor não aciona auth.refresh() e chama auth.logout('expired'), que dispara POST /api/auth/logout ainda com o Bearer token expirado; o 401 resultante de /api/auth/logout (ou de chamadas paralelas) reentra no catchError e sobrescreve queryParams.redirect com '/login?reason=session-expired...', redirecionando o usuário de volta para /login após autenticar-se.
  Confidence: 95 (high) | INDEPENDENTLY_VERIFIED
  Analysis: Medium: reentrância em HTTP 401 verificada entre auth.interceptor.ts:37-42, auth.service.ts:73-78 e JwtAuthenticationFilter.java:28-39. Ao expirar o JWT, auth.logout('expired') envia POST /api/auth/logout ainda com o Bearer expirado, provocando segundo 401 que sobrescreve queryParams.redirect com '/login?reason=session-expired...' e devolve o usuário para /login após autenticar-se.
- BUG-10 | Medium | Apex_Gestor/src/app/core/auth.service.ts | AuthService.personaFromRoles omite ROLE_ESTOQUISTA e retorna 'cliente', ocultando todos os itens de menu operacionais de staff (incluindo 'Produtos / Estoque') em AppComponent e rotulando o operador como 'Cliente' em SessionService.
  Confidence: 97 (high) | INDEPENDENTLY_VERIFIED
  Analysis: Medium: omissão funcional de ROLE_ESTOQUISTA verificada em auth.service.ts:87-117, session.service.ts:16-45 e app.routes.ts:18-36. O usuário ESTOQUISTA recebe persona 'cliente', rótulo 'Cliente' e tem todos os menus de staff ocultados em AppComponent.
- BUG-12 | Medium | Apex_Gestor/electron/main.cjs | configureSecurityHeaders injeta uma Content-Security-Policy estática cujo connect-src bloqueia origens HTTP fora de localhost/127.0.0.1, inutilizando a configuração oficial de servidor de loja em LAN via --api-url=http://<ip-lan>:8080 ou APEX_API_BASE_URL.
  Confidence: 96 (high) | INDEPENDENTLY_VERIFIED
  Analysis: Medium: incompatibilidade entre CSP estática e configuração de rede LAN no Electron PDV verificada em Apex_Gestor/electron/main.cjs:49-59,215. Quando --api-url ou APEX_API_BASE_URL aponta para um servidor HTTP na rede local da loja (ex.: http://192.168.1.50:8080), connect-src bloqueia todas as chamadas à API.

## Manual Review
- BUG-1 | Apex-Gestordemo/src/main/java/Service/AuthorizationService.java | validatePerfilAssignment e validateProtectedTargetUser permitem que ROLE_ADMIN_MASTER crie ou sobrescreva contas com perfis GERENTE, FINANCEIRO, CONTADOR e AUDITOR, escalando privilégios para leitura de PII sem máscara (PERSONAL_DATA_VIEW), movimentação financeira, aprovação de orçamentos/investimentos e assinatura de compliance.
  Confidence: 68 (low)
  Analysis: Conflito verificado entre invariante de privacidade e requisito funcional testado: AuthorizationService.java:85 remove PERSONAL_DATA_VIEW e FINANCE_MANAGE de ROLE_ADMIN_MASTER, mas Onda1LicenciamentoSegurancaRbacSodLgpdTests.java:639 exige que ADMIN_MASTER cadastre/gerencie GERENTE, e UsuarioController.java:135 permite definir senha diretamente. Exige decisão humana de arquitetura (ex.: separar cadastro inicial com troca obrigatória de senha/convite ou restringir redefinição de senha de perfis detentores de PERSONAL_DATA_VIEW/FINANCE_MANAGE).

## Dismissed Findings
- BUG-11 | Apex_Gestor/electron/main.cjs | setWindowOpenHandler e will-navigate repassam URLs arbitrárias diretamente para shell.openExternal(url) sem validar o protocolo (https:/http:), permitindo disparo de handlers de protocolo do sistema operacional ou caminhos SMB/file:// no host do PDV Desktop.
  Analysis: Falso positivo comportamental descartado: o gatilho proposto pelo Hunter via query param redirect em /login passa por Angular Router.navigateByUrl (login.page.ts:115), que opera exclusivamente no roteamento interno da SPA sem acionar navegação externa do BrowserWindow, e não existe nenhuma chamada window.open ou link externo dinâmico em Apex_Gestor/src. Recomenda-se validação de protocolo https:/http: em shell.openExternal apenas como hardening preventivo futuro.

## Unreviewed Findings
- None
