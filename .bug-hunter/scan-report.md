# Relatório Estruturado de Auditoria Adversarial — Bug Hunter

- **Run ID:** `scan-apex-gestor-20261125-homolog`
- **Data/Hora (UTC):** `2026-11-25T19:30:00.000Z`
- **Modo de Execução:** `SCAN` (Somente Leitura Verificado por SHA-256: `SIM`)
- **Alvo Auditado:** `F:\Apex_Gestor_APP (Escopo crítico multi-camada — 14 arquivos)`
- **Arquivos Analisados:** `14` de `1677` arquivos auditáveis do projeto (`0.83%`)
- **Status de Cobertura:** **PARCIAL (ESCOPO FOCADO / SINGLE-PASS — NÃO DECLARADA COMO AUDITORIA COMPLETA DO REPOSITÓRIO)**

## 1. Resumo de Vereditos Adversariais (HUNTER -> SKEPTIC -> REFEREE)

| Métrica | Quantidade |
|---|---|
| Descobertas propostas pelo **HUNTER** | 12 |
| **Bugs Confirmados** (`REAL_BUG`) | 10 |
| **Hipóteses Não Verificadas / Revisão Humana** (`MANUAL_REVIEW` / `UNREVIEWED`) | 1 |
| **Falsos Positivos Eliminados** (`NOT_A_BUG`) | 1 |

## 2. Arquivos Efetivamente Analisados no Escopo

- `Apex-Gestordemo/src/main/java/Controller/AuthController.java`
- `Apex-Gestordemo/src/main/java/Service/AuthService.java`
- `Apex-Gestordemo/src/main/java/Service/AuthorizationService.java`
- `Apex-Gestordemo/src/main/java/Service/TenantScopeService.java`
- `Apex-Gestordemo/src/main/java/Controller/CaixaController.java`
- `Apex-Gestordemo/src/main/java/Service/CaixaService.java`
- `Apex-Gestordemo/src/main/java/Controller/VendaPagamentoController.java`
- `Apex-Gestordemo/src/main/java/Service/ForecastEstrategicoService.java`
- `Apex-Gestordemo/src/main/resources/db/migration-mysql/V19__planejamento_forecast.sql`
- `Apex-Gestordemo/src/main/resources/db/migration/V19__planejamento_forecast.sql`
- `Apex_Gestor/src/app/core/auth.service.ts`
- `Apex_Gestor/src/app/core/auth.interceptor.ts`
- `Apex_Gestor/src/app/core/session.service.ts`
- `Apex_Gestor/electron/main.cjs`

## 3. Bugs Confirmados (`REAL_BUG`) — Aguardando Autorização Humana para Correção

### BUG-2 — [HIGH] POST /api/auth/logout não revoga os refresh tokens ativos do usuário autenticado quando o campo refreshToken é omitido no corpo da requisição, mantendo tokens de 30 dias válidos após todos os logouts executados pelo cliente Angular/Electron/Mobile.

| Campo | Detalhamento Técnico |
|---|---|
| **Identificador** | `BUG-2` |
| **Descrição** | POST /api/auth/logout não revoga os refresh tokens ativos do usuário autenticado quando o campo refreshToken é omitido no corpo da requisição, mantendo tokens de 30 dias válidos após todos os logouts executados pelo cliente Angular/Electron/Mobile. |
| **Gravidade** | `HIGH` (Categoria: `security`, STRIDE: `Spoofing`, CWE: `CWE-613`) |
| **Arquivo** | `Apex-Gestordemo/src/main/java/Controller/AuthController.java` |
| **Linha** | `49-57` |
| **Evidência** | `Apex-Gestordemo/src/main/java/Controller/AuthController.java:52-54 só invoca authService.logout(...) quando request != null && request.refreshToken() != null && !request.refreshToken().isBlank(), ignorando o parâmetro Authentication authentication para revogar sessões ativas, enquanto Apex_Gestor/src/app/core/auth.service.ts:74-76 envia deliberadamente apenas { reason } sem refreshToken.` |
| **Condição de reprodução** | Autenticar em POST /api/auth/login, acionar logout no app (POST /api/auth/logout com Authorization: Bearer <accessToken> e body {"reason":"manual"}), e em seguida enviar POST /api/auth/refresh com o refreshToken emitido antes do logout: o backend responde 200 OK com novos tokens válidos. |
| **Impacto** | Sessões encerradas pelo usuário ou por inatividade mantêm seus refresh tokens válidos no banco por até 30 dias, permitindo renovação silenciosa da sessão caso o refresh token tenha sido capturado antes do logout. |
| **Causa provável** | Divergência de contrato entre o frontend (que omite deliberadamente segredos do body de /api/auth/logout, esperando identificação via JWT em Authentication) e AuthController.logout, que condiciona a revogação exclusivamente à presença de refreshToken no corpo JSON. |
| **Evidência contrária investigada (SKEPTIC)** | ACCEPT: Confirmado integralmente. SecurityConfig.java:127-128 mantém POST /api/auth/logout autenticado, injetando Authentication em AuthController.java:50-56, porém a linha 52 condiciona authService.logout() à presença de refreshToken no body JSON, enquanto Apex_Gestor/src/app/core/auth.service.ts:76 (validado por auth.service.spec.ts:239-251) envia apenas { reason } sem refreshToken. Os tokens de 30 dias permanecem ativos após o logout. |
| **Veredito (REFEREE)** | `REAL_BUG` (Confiança: 97% / `INDEPENDENTLY_VERIFIED`) |
| **Componentes dependentes** | `Apex-Gestordemo/src/main/java/Service/AuthService.java`, `Apex-Gestordemo/src/main/java/Repository/RefreshTokenRepository.java`, `Apex_Gestor/src/app/core/auth.service.ts`, `Apex_Gestor/src/app/core/session-timeout.service.ts` |
| **Riscos de correção** | Revogar todos os refresh tokens ativos do usuário autenticado via Authentication quando refreshToken não for informado encerra sessões em outros dispositivos/terminais do mesmo login; se multi-dispositivo simultâneo for desejado para o mesmo operador, deve-se avaliar o impacto operacional em múltiplos terminais PDV. |
| **Correção recomendada** | Em AuthController.logout e AuthService, quando request.refreshToken() estiver ausente mas Authentication representar um usuário autenticado válido, revogar os refresh tokens ativos desse usuário (ou o token vinculado à sessão/dispositivo). |

### BUG-3 — [HIGH] AuthService.refresh executa leitura sem lock pessimista/otimista sobre RefreshToken antes de definir revokedAt, permitindo que requisições concorrentes com o mesmo refreshToken emitam múltiplos pares de tokens válidos e contornem a revogação em cadeia de reuso (revokeActiveTokens).

| Campo | Detalhamento Técnico |
|---|---|
| **Identificador** | `BUG-3` |
| **Descrição** | AuthService.refresh executa leitura sem lock pessimista/otimista sobre RefreshToken antes de definir revokedAt, permitindo que requisições concorrentes com o mesmo refreshToken emitam múltiplos pares de tokens válidos e contornem a revogação em cadeia de reuso (revokeActiveTokens). |
| **Gravidade** | `HIGH` (Categoria: `security`, STRIDE: `Spoofing`, CWE: `CWE-362`) |
| **Arquivo** | `Apex-Gestordemo/src/main/java/Service/AuthService.java` |
| **Linha** | `81-107` |
| **Evidência** | `Apex-Gestordemo/src/main/java/Service/AuthService.java:84-90 lê RefreshToken current = refreshTokenRepository.findByTokenHash(hash) sem @Lock, valida current.getRevokedAt() != null em memória e só grava current.setRevokedAt(LocalDateTime.now()) nas linhas 103-105; RefreshTokenRepository.java:10 não declara @Lock e Model/RefreshToken.java:12-40 não possui @Version.` |
| **Condição de reprodução** | Disparar duas requisições POST /api/auth/refresh simultâneas com o mesmo refreshToken válido: ambas leem revokedAt == null antes do commit adversário, nenhuma aciona revokeActiveTokens (linha 88), e ambas retornam 200 OK com refreshTokens distintos ativos. |
| **Impacto** | Em condição de corrida (duas abas/requisições paralelas ou atacante concorrendo com o cliente legítimo), o mesmo refresh token gera múltiplos tokens ativos e deixa de acionar a revogação defensiva de comprometimento (revokeActiveTokens). |
| **Causa provável** | Ausência de @Lock(LockModeType.PESSIMISTIC_WRITE) em RefreshTokenRepository.findByTokenHash (ou UPDATE condicional atômico WHERE revoked_at IS NULL) combinada à ausência de @Version na entidade RefreshToken. |
| **Evidência contrária investigada (SKEPTIC)** | ACCEPT: Confirmado integralmente. AuthService.java:81-107 executa findByTokenHash(hash) sem lock pessimista (@Lock ausente em RefreshTokenRepository.java:10) e sem controle otimista (@Version ausente em RefreshToken.java:12-40). Requisições concorrentes leem revokedAt == null simultaneamente, emitem múltiplos pares de tokens válidos e não acionam revokeActiveTokens(). |
| **Veredito (REFEREE)** | `REAL_BUG` (Confiança: 93% / `INDEPENDENTLY_VERIFIED`) |
| **Componentes dependentes** | `Apex-Gestordemo/src/main/java/Repository/RefreshTokenRepository.java`, `Apex-Gestordemo/src/main/java/Model/RefreshToken.java`, `Apex-Gestordemo/src/main/java/Controller/AuthController.java` |
| **Riscos de correção** | Adicionar PESSIMISTIC_WRITE em findByTokenHash exige garantir que todas as chamadas ocorram dentro de transação não somente leitura (refresh já possui @Transactional) e verificar compatibilidade com mocks unitários em AuthServiceTests. |
| **Correção recomendada** | Aplicar @Lock(LockModeType.PESSIMISTIC_WRITE) em consulta dedicada RefreshTokenRepository.findForUpdateByTokenHash(String tokenHash) dentro de AuthService.refresh (ou executar UPDATE condicional atômico WHERE token_hash = :hash AND revoked_at IS NULL verificando linhas afetadas == 1). |

### BUG-4 — [MEDIUM] GET /api/pagamentosvenda e GET /api/pagamentosvenda/buscar exigem apenas SALE_HISTORY_VIEW sem filtrar a titularidade do vendedor (vendedorPuro), expondo valores pagos, formas de pagamento, parcelas e creditoId de vendas de outros vendedores da mesma filial.

| Campo | Detalhamento Técnico |
|---|---|
| **Identificador** | `BUG-4` |
| **Descrição** | GET /api/pagamentosvenda e GET /api/pagamentosvenda/buscar exigem apenas SALE_HISTORY_VIEW sem filtrar a titularidade do vendedor (vendedorPuro), expondo valores pagos, formas de pagamento, parcelas e creditoId de vendas de outros vendedores da mesma filial. |
| **Gravidade** | `MEDIUM` (Categoria: `security`, STRIDE: `InfoDisclosure`, CWE: `CWE-639`) |
| **Arquivo** | `Apex-Gestordemo/src/main/java/Controller/VendaPagamentoController.java` |
| **Linha** | `17-19` |
| **Evidência** | `Apex-Gestordemo/src/main/java/Controller/VendaPagamentoController.java:17-18 valida auth.require(r, ApexPermission.SALE_HISTORY_VIEW, ...) (concedida a Role.VENDEDOR em AuthorizationService.java:128) e retorna todos os pagamentos do tenant/filial sem aplicar o filtro de propriedade imposto em VendaController.java:270-277 e 296-304 ("Vendedor so pode acessar as proprias vendas.").` |
| **Condição de reprodução** | Autenticado como ROLE_VENDEDOR (usuário A), chamar GET /api/pagamentosvenda ou GET /api/pagamentosvenda/buscar?vendaId=<vendaDoVendedorB>&formaPagamentoId=1: o endpoint retorna 200 OK com os dados financeiros da venda de B cujo acesso direto em GET /api/vendas/{id} é bloqueado com 403. |
| **Impacto** | Vazamento horizontal de dados comerciais e financeiros intra-filial: vendedores conseguem consultar pagamentos, parcelamentos e créditos de clientes vinculados a vendas de outros vendedores. |
| **Causa provável** | Endpoint legado /api/pagamentosvenda recebeu verificação de permissão macro (SALE_HISTORY_VIEW) e escopo de tenant, mas não replicou a regra de isolamento por vendedor (requireOwnerIfSeller / filtrarEscopoVendedor) implementada em VendaController. |
| **Evidência contrária investigada (SKEPTIC)** | ACCEPT: Confirmado integralmente. SecurityConfig.java:176 libera GET /api/pagamentosvenda/** para qualquer usuário autenticado, AuthorizationService.java:128 concede SALE_HISTORY_VIEW a ROLE_VENDEDOR e VendaPagamentoController.java:17-18 retorna todos os pagamentos da filial sem replicar o isolamento de titularidade do vendedor presente em VendaController.java:270-304. |
| **Veredito (REFEREE)** | `REAL_BUG` (Confiança: 95% / `INDEPENDENTLY_VERIFIED`) |
| **Componentes dependentes** | `Apex-Gestordemo/src/main/java/Controller/VendaController.java`, `Apex-Gestordemo/src/main/java/Service/VendaPagamentoService.java`, `Apex_Gestor/src/app/core/apex-api.service.ts` |
| **Riscos de correção** | Baixo risco de regressão se aplicada exatamente a mesma condição vendedorPuro (!authorizationService.can(r, ApexPermission.SALE_CANCEL) com ROLE_VENDEDOR), preservando acesso integral para CAIXA, SUPERVISOR, GERENTE, FINANCEIRO, AUDITOR e CONTADOR. |
| **Correção recomendada** | Aplicar em VendaPagamentoController/VendaPagamentoService o mesmo filtro de titularidade vendedorPuro (restringindo a venda.usuario.login == currentUserLogin quando o solicitante for vendedor sem SALE_CANCEL/CASHIER_VIEW). |

### BUG-5 — [HIGH] CaixaService.saldoAtual soma integralmente totalVendas (incluindo PIX, cartões, boleto e Crédito/Vale) ao saldo físico esperado da gaveta, permitindo sangrias acima do numerário físico disponível e gerando quebra contábil negativa (diferencaFechamento) no fechamento de qualquer caixa com vendas não pagas em dinheiro.

| Campo | Detalhamento Técnico |
|---|---|
| **Identificador** | `BUG-5` |
| **Descrição** | CaixaService.saldoAtual soma integralmente totalVendas (incluindo PIX, cartões, boleto e Crédito/Vale) ao saldo físico esperado da gaveta, permitindo sangrias acima do numerário físico disponível e gerando quebra contábil negativa (diferencaFechamento) no fechamento de qualquer caixa com vendas não pagas em dinheiro. |
| **Gravidade** | `HIGH` (Categoria: `logic`, STRIDE: `N/A`, CWE: `N/A`) |
| **Arquivo** | `Apex-Gestordemo/src/main/java/Service/CaixaService.java` |
| **Linha** | `100-150` |
| **Evidência** | `Apex-Gestordemo/src/main/java/Service/CaixaService.java:229-234 calcula saldoAtual = saldoInicial.add(totalVendas).add(totalSuprimentos).subtract(totalSangrias), onde totalVendas recebe venda.getValorTotal() integral em registrarVenda (linha 119, chamado por VendaService.java:303); sangria (linha 103) valida saldoAtual(caixa).compareTo(amount) < 0 e fechar (linhas 138-141) define esperado = saldoAtual(caixa) e diferencaFechamento = saldoInformado.subtract(esperado).` |
| **Condição de reprodução** | Abrir caixa com R$ 100,00 (POST /api/caixa/abrir), receber venda de R$ 80,00 paga em PIX ou Credito/Vale (POST /api/caixa/vendas/{id}/receber), e executar POST /api/caixa/{id}/sangria com valor=150.00 (aceita sangria sem numerário físico) ou POST /api/caixa/{id}/fechar com valor=100.00 contado na gaveta (grava diferencaFechamento = -80.00). |
| **Impacto** | Distorção direta da conciliação financeira de caixa no PDV: todo recebimento via PIX, cartão, boleto ou vale-crédito infla o saldo físico esperado da gaveta, liberando sangrias sem lastro em espécie e gerando diferenças negativas falsas contra o operador no fechamento diário. |
| **Causa provável** | saldoAtual soma caixa.getTotalVendas() (faturamento total de todas as formas de pagamento) em vez de somar apenas a parcela líquida recebida em espécie (Dinheiro) nas vendas vinculadas à sessão de caixa. |
| **Evidência contrária investigada (SKEPTIC)** | ACCEPT: Confirmado integralmente. VendaService.java:303 registra venda.getValorTotal() integral em CaixaService.registrarVenda() independentemente da forma de pagamento (PIX, cartão, boleto, vale-crédito), e CaixaService.java:229-234 soma totalVendas integralmente a saldoAtual(), inflando o numerário esperado para sangrias (linha 103) e gerando diferencaFechamento negativa artificial no fechamento (linhas 138-141). |
| **Veredito (REFEREE)** | `REAL_BUG` (Confiança: 95% / `INDEPENDENTLY_VERIFIED`) |
| **Componentes dependentes** | `Apex-Gestordemo/src/main/java/Controller/CaixaController.java`, `Apex-Gestordemo/src/main/java/Service/VendaService.java`, `Apex-Gestordemo/src/main/java/Repository/VendaPagamentoRepository.java`, `Apex_Gestor/src/app/pages/cashier.page.ts` |
| **Riscos de correção** | Separar totalVendas (faturamento total da sessão exibido no card 'Vendas recebidas') do saldo físico em espécie (saldoInicial + vendasEmDinheiroLiquido + totalSuprimentos - totalSangrias) exige revisar telas e eventuais testes E2E que comparem saldoAtual com totalVendas em vendas mistas. |
| **Correção recomendada** | Separar o total faturado na sessão (totalVendas) do saldo físico em espécie da gaveta (somando em saldoAtual apenas o valor líquido efetivo pago em dinheiro registrado nos VendaPagamento da sessão, além de saldoInicial + totalSuprimentos - totalSangrias). |

### BUG-6 — [MEDIUM] compararExercicio recalcula a projeção em tempo real com LocalDate.now() mesmo para versões com status PUBLICADO e sem filtros ad-hoc, violando a imutabilidade do snapshot congelado e divergindo dos saldos de caixa, NCG e DRE retornados por detalhar().

| Campo | Detalhamento Técnico |
|---|---|
| **Identificador** | `BUG-6` |
| **Descrição** | compararExercicio recalcula a projeção em tempo real com LocalDate.now() mesmo para versões com status PUBLICADO e sem filtros ad-hoc, violando a imutabilidade do snapshot congelado e divergindo dos saldos de caixa, NCG e DRE retornados por detalhar(). |
| **Gravidade** | `MEDIUM` (Categoria: `data-integrity`, STRIDE: `N/A`, CWE: `N/A`) |
| **Arquivo** | `Apex-Gestordemo/src/main/java/Service/ForecastEstrategicoService.java` |
| **Linha** | `884-904` |
| **Evidência** | `Enquanto ForecastEstrategicoService.java:249-255 retorna desserializarSnapshot(selecionada.getSnapshotJson()) quando !filtroAdHoc && selecionada.getStatus() == StatusVersaoForecast.PUBLICADO, compararExercicio (linhas 887-889) chama incondicionalmente calcularProjecaoParaVersao(...), que consulta saldo bancário e títulos abertos na data corrente via consultarFluxoCaixaEstendido(..., LocalDate.now(), ...) (linha 1230).` |
| **Condição de reprodução** | Publicar uma versão de forecast (POST /api/financeiro/forecast/{id}/versoes/{versaoId}/publicar), lançar novas vendas/despesas ou movimentar saldo bancário no tenant e consultar GET /api/financeiro/forecast/{id}/comparativo-exercicio sem filtros: os valores projetados mudam e divergem do snapshot imutável retornado por GET /api/financeiro/forecast/{id}. |
| **Impacto** | Quebra de integridade e auditabilidade de versões PUBLICADO do Forecast Estratégico: o comparativo anual do exercício passa a exibir números mutáveis ao longo do tempo que contradizem o snapshot congelado e assinado por SHA-256. |
| **Causa provável** | compararExercicio não reutilizou a guarda de imutabilidade presente em detalhar() (!filtroAdHoc && versao.getStatus() == StatusVersaoForecast.PUBLICADO -> desserializarSnapshot), recalculando sempre a projeção com dados vivos e LocalDate.now(). |
| **Evidência contrária investigada (SKEPTIC)** | ACCEPT: Confirmado integralmente. Enquanto ForecastEstrategicoService.java:249-255 preserva a imutabilidade de versões PUBLICADO retornando snapshotJson quando não há filtro ad-hoc, compararExercicio() nas linhas 887-889 recalcula incondicionalmente a projeção com dados vivos e LocalDate.now() (linha 1230), divergindo do snapshot assinado. |
| **Veredito (REFEREE)** | `REAL_BUG` (Confiança: 92% / `INDEPENDENTLY_VERIFIED`) |
| **Componentes dependentes** | `Apex-Gestordemo/src/main/java/Controller/ForecastPlanejamentoController.java`, `Apex-Gestordemo/src/main/java/Service/ForecastCalculoEngine.java`, `Apex_Gestor/src/app/pages/finance-forecast.page.ts` |
| **Riscos de correção** | Ao usar snapshotJson para versões PUBLICADO sem filtros ad-hoc em compararExercicio (e avaliar o mesmo para compararCenarios), deve-se manter o fallback de recálculo quando houver filtros ad-hoc explícitos (filialFiltroId, consolidarFiliais ou centroCustoFiltroId) ou snapshots legados vazios. |
| **Correção recomendada** | Em compararExercicio, quando versao.getStatus() == StatusVersaoForecast.PUBLICADO, não houver filtro ad-hoc e snapshotJson estiver preenchido, extrair as séries mensais diretamente do snapshot congelado. |

### BUG-7 — [MEDIUM] ForecastEstrategicoService.criar passa anoReferencia=null para buscarOrcamentoAprovadoExercicio (deixando orcamentoReferenciaId e orcamentoVersaoRefId nulos embora o cálculo use o orçamento aprovado do ano) e validarRegrasInput rejeita ajustes manuais negativos em contas analíticas das linhas sinalizadas 12 e 14 quando numeroLinhaDre é omitido.

| Campo | Detalhamento Técnico |
|---|---|
| **Identificador** | `BUG-7` |
| **Descrição** | ForecastEstrategicoService.criar passa anoReferencia=null para buscarOrcamentoAprovadoExercicio (deixando orcamentoReferenciaId e orcamentoVersaoRefId nulos embora o cálculo use o orçamento aprovado do ano) e validarRegrasInput rejeita ajustes manuais negativos em contas analíticas das linhas sinalizadas 12 e 14 quando numeroLinhaDre é omitido. |
| **Gravidade** | `MEDIUM` (Categoria: `logic`, STRIDE: `N/A`, CWE: `N/A`) |
| **Arquivo** | `Apex-Gestordemo/src/main/java/Service/ForecastEstrategicoService.java` |
| **Linha** | `382-429` |
| **Evidência** | `Em ForecastEstrategicoService.java:382-390, criar() invoca buscarOrcamentoAprovadoExercicio(..., body.orcamentoReferenciaId(), body.versaoOrcamentoRefId(), null), gravando null em plan.setOrcamentoReferenciaId (linha 409) e versao.setOrcamentoVersaoRefId (linha 428) quando orcamentoReferenciaId não é enviado, mas calcularProjecaoParaVersao (linha 1225) passa plan.getAnoReferencia() e consome o orçamento aprovado sem fixar sua referência; além disso, validarRegrasInput (linhas 1571-1574) define sinalizada apenas por r.numeroLinhaDre() == 12 \|\| 14, ignorando conta.getGrupoDre() (DESPESA_FINANCEIRA / OUTRAS_DESPESAS) quando a regra é por planoContaId.` |
| **Condição de reprodução** | 1) Com orçamento aprovado existente no ano, criar forecast via POST /api/financeiro/forecast sem orcamentoReferenciaId: a projeção usa o orçamento aprovado, mas versaoSelecionada.orcamentoVersaoRefId fica null; ou 2) enviar regra em regrasLinhas com planoContaId de conta DESPESA_FINANCEIRA (linha 12) sem numeroLinhaDre e ajustesManuaisPorMes negativo: falha com HTTP 400 IllegalArgumentException. |
| **Impacto** | 1) Forecasts criados sem orcamentoReferenciaId explícito consomem o orçamento aprovado do exercício no cálculo, porém gravam orcamentoReferenciaId=null e orcamentoVersaoRefId=null, perdendo rastreabilidade e mudando silenciosamente de base se outro orçamento for aprovado. 2) Regras manuais por conta analítica financeira/não operacional (linhas 12 e 14) falham com erro 400 ao informar resultado líquido negativo por competência. |
| **Causa provável** | Passagem de null no parâmetro anoReferencia em criar() (linha 390) e verificação incompleta de linha sinalizada em validarRegrasInput (linha 1571), que checa apenas numeroLinhaDre sem inspecionar o GrupoDreGerencial da conta analítica. |
| **Evidência contrária investigada (SKEPTIC)** | ACCEPT: Confirmado em ambas as frentes. Em ForecastEstrategicoService.java:390, criar() passa anoReferencia=null para EstrategiaContextoFinanceiroService.buscarOrcamentoAprovadoExercicio() (que exige anoReferencia != null na linha 749 quando orcamentoReferenciaId é nulo), deixando orcamentoReferenciaId/orcamentoVersaoRefId nulos embora o cálculo na linha 1225 consuma o orçamento do ano; e validarRegrasInput() na linha 1571 ignora o GrupoDreGerencial de contas analíticas das linhas 12 e 14 quando numeroLinhaDre é omitido. |
| **Veredito (REFEREE)** | `REAL_BUG` (Confiança: 93% / `INDEPENDENTLY_VERIFIED`) |
| **Componentes dependentes** | `Apex-Gestordemo/src/main/java/Controller/ForecastPlanejamentoController.java`, `Apex-Gestordemo/src/main/java/Service/EstrategiaContextoFinanceiroService.java`, `Apex-Gestordemo/src/main/java/Service/ForecastCalculoEngine.java`, `Apex_Gestor/src/app/pages/finance-forecast.page.ts` |
| **Riscos de correção** | Ao passar body.anoReferencia() em criar(), um orçamento aprovado existente no exercício passará a preencher automaticamente orcamentoReferenciaId e orcamentoVersaoRefId; convém validar se todos os testes em ForecastPlanejamentoTests aceitam esse vínculo explícito. |
| **Correção recomendada** | Passar body.anoReferencia() na chamada de buscarOrcamentoAprovadoExercicio em criar() e inferir linha sinalizada também pelo GrupoDreGerencial da conta analítica carregada em validarRegrasInput. |

### BUG-8 — [LOW] As colunas totalizadoras de forecast_versao (receita_bruta_projetada, despesas_projetadas, lucro_liquido_projetado, saldo_caixa_final_projetado etc.) usam DECIMAL(15,2) — a mesma precisão de uma única célula mensal — causando overflow SQL (HTTP 409 DataIntegrityViolationException) ao persistir horizontes de 12 a 24 meses com valores válidos no DTO e aceitos em simular-previa.

| Campo | Detalhamento Técnico |
|---|---|
| **Identificador** | `BUG-8` |
| **Descrição** | As colunas totalizadoras de forecast_versao (receita_bruta_projetada, despesas_projetadas, lucro_liquido_projetado, saldo_caixa_final_projetado etc.) usam DECIMAL(15,2) — a mesma precisão de uma única célula mensal — causando overflow SQL (HTTP 409 DataIntegrityViolationException) ao persistir horizontes de 12 a 24 meses com valores válidos no DTO e aceitos em simular-previa. |
| **Gravidade** | `LOW` (Categoria: `data-integrity`, STRIDE: `N/A`, CWE: `N/A`) |
| **Arquivo** | `Apex-Gestordemo/src/main/resources/db/migration-mysql/V19__planejamento_forecast.sql` |
| **Linha** | `91-101` |
| **Evidência** | `db/migration-mysql/V19__planejamento_forecast.sql:91-101 (e db/migration/V19__planejamento_forecast.sql:93-103) declara os acumulados do horizonte como DECIMAL(15,2) (máximo 9.999.999.999.999,99), enquanto DTO/ForecastRegraLinhaInputDTO.java:23-24 e ForecastCalculoEngine.java:65,1827 permitem até 999.999.999.999,99 por mês/linha em horizontes de até 24 meses sem limitar os somatórios em ForecastCalculoEngine.java:407-430.` |
| **Condição de reprodução** | Enviar POST /api/financeiro/forecast/simular-previa com horizonteMeses=12, metodoPrincipal=AJUSTE_MANUAL e valorBaseManual=900000000000.00 na linha 1 (retorna 200 OK com receitaBrutaProjetada=10800000000000.00), e em seguida enviar o mesmo payload para POST /api/financeiro/forecast: o flush em ForecastEstrategicoService.java:1197 falha com estouro numérico em forecast_versao.receita_bruta_projetada. |
| **Impacto** | Falha em tempo de execução (HTTP 409 por estouro de coluna DECIMAL(15,2)) ao criar, atualizar premissas ou recalcular forecasts de 12 a 24 meses com valores elevados próximos ao limite aceito pela validação Jakarta e pelo endpoint de simulação prévia. |
| **Causa provável** | Dimensionamento idêntico DECIMAL(15,2) tanto para células mensais unitárias (forecast_linha_dre_mensal) quanto para os somatórios plurianuais de até 24 meses e múltiplas linhas em forecast_versao. |
| **Evidência contrária investigada (SKEPTIC)** | ACCEPT: Confirmado. V19__planejamento_forecast.sql:91-101 (MySQL) e :93-103 (H2) dimensionam os acumuladores plurianuais de forecast_versao como DECIMAL(15,2), idêntico ao limite unitário mensal permitido pelo DTO e aceito em simular-previa, causando DataIntegrityViolationException na persistência em horizontes de 12 a 24 meses próximos ao limite. |
| **Veredito (REFEREE)** | `REAL_BUG` (Confiança: 90% / `INDEPENDENTLY_VERIFIED`) |
| **Componentes dependentes** | `Apex-Gestordemo/src/main/resources/db/migration/V19__planejamento_forecast.sql`, `Apex-Gestordemo/src/main/java/Model/ForecastVersao.java`, `Apex-Gestordemo/src/main/java/Service/ForecastEstrategicoService.java`, `Apex-Gestordemo/src/main/java/Service/ForecastCalculoEngine.java` |
| **Riscos de correção** | Como V19 já faz parte do histórico Flyway validado por checksum (validate-on-migrate=true), nunca editar V19 in-place em bancos existentes sem avaliar migração incremental V20 (ALTER TABLE ... MODIFY COLUMN DECIMAL(19,2)) em paridade MySQL + H2 + @Column(precision = 19, scale = 2) em ForecastVersao e ForecastVersao_AUD. |
| **Correção recomendada** | Criar nova migração incremental V20 (MySQL e H2) ampliando as colunas totalizadoras de forecast_versao (e tabela de auditoria _AUD) para DECIMAL(19,2) e alinhar precision = 19 em ForecastVersao.java. |

### BUG-9 — [MEDIUM] Ao receber HTTP 401 com token expirado, authInterceptor não aciona auth.refresh() e chama auth.logout('expired'), que dispara POST /api/auth/logout ainda com o Bearer token expirado; o 401 resultante de /api/auth/logout (ou de chamadas paralelas) reentra no catchError e sobrescreve queryParams.redirect com '/login?reason=session-expired...', redirecionando o usuário de volta para /login após autenticar-se.

| Campo | Detalhamento Técnico |
|---|---|
| **Identificador** | `BUG-9` |
| **Descrição** | Ao receber HTTP 401 com token expirado, authInterceptor não aciona auth.refresh() e chama auth.logout('expired'), que dispara POST /api/auth/logout ainda com o Bearer token expirado; o 401 resultante de /api/auth/logout (ou de chamadas paralelas) reentra no catchError e sobrescreve queryParams.redirect com '/login?reason=session-expired...', redirecionando o usuário de volta para /login após autenticar-se. |
| **Gravidade** | `MEDIUM` (Categoria: `logic`, STRIDE: `N/A`, CWE: `N/A`) |
| **Arquivo** | `Apex_Gestor/src/app/core/auth.interceptor.ts` |
| **Linha** | `15-43` |
| **Evidência** | `Apex_Gestor/src/app/core/auth.interceptor.ts:15 captura const token = auth.accessToken() no início da chamada; nas linhas 38-41, auth.logout('expired') executa this.http.post(... '/api/auth/logout', { reason }) (auth.service.ts:76) antes de clearStoredSession() (linha 77), anexando o token expirado que JwtAuthenticationFilter.java:37 rejeita com 401; esse segundo 401 entra novamente nas linhas 38-41 quando router.url já é '/login?reason=session-expired&redirect=...', corrompendo o destino lido em LoginPage.redirectUrl() (login.page.ts:148-150).` |
| **Condição de reprodução** | Com sessão autenticada em /cashier ou /pos após expiração do JWT de 30 minutos, disparar qualquer ação na tela: o segundo 401 (de /api/auth/logout ou de requisição paralela da página) grava redirect=/login?reason=session-expired... e, ao fazer login novamente, LoginPage navega de volta para /login exibindo 'Sessão expirada. Faça login novamente.'. |
| **Impacto** | Expiração abrupta da sessão aos 30 minutos mesmo com refreshToken válido de 30 dias, seguida de chamada redundante 401 em /api/auth/logout e corrupção do parâmetro redirect que devolve o operador à tela de login com alerta de erro logo após autenticar-se. |
| **Causa provável** | Falta de fluxo de refresh automático no interceptor combinada à ordem de execução em AuthService.logout (que dispara HTTP POST /api/auth/logout antes de limpar accessToken) e ausência de exclusão de /api/auth/* e /login no tratamento de 401 de authInterceptor. |
| **Evidência contrária investigada (SKEPTIC)** | ACCEPT: Confirmado integralmente. JwtAuthenticationFilter.java:28-39 executa antes da autorização de rotas e retorna HTTP 401 sempre que qualquer requisição (incluindo /api/auth/logout) traz um header Authorization Bearer expirado. Em auth.interceptor.ts:38-41, auth.logout('expired') dispara POST /api/auth/logout antes de clearStoredSession() (auth.service.ts:76-77), gerando segundo 401 que sobrescreve queryParams.redirect com '/login?reason=session-expired...'. |
| **Veredito (REFEREE)** | `REAL_BUG` (Confiança: 95% / `INDEPENDENTLY_VERIFIED`) |
| **Componentes dependentes** | `Apex_Gestor/src/app/core/auth.service.ts`, `Apex_Gestor/src/app/pages/login.page.ts`, `Apex_Gestor/src/app/core/apex-api.service.ts`, `Apex_Gestor/src/app/core/auth.interceptor.spec.ts` |
| **Riscos de correção** | auth.service.ts (69 consumidores) e auth.interceptor.ts interceptam todas as chamadas da API. Qualquer ajuste (ignorar /api/auth/logout e /api/auth/refresh no 401, preservar o redirect original quando já estiver em /login, ou encadear refresh single-flight) deve manter compatibilidade com os testes existentes em auth.interceptor.spec.ts. |
| **Correção recomendada** | Limpar os sinais/tokens locais antes de disparar requisições pós-expiração (ou não reenviar Bearer expirado em logout('expired')), ignorar /api/auth/logout e /api/auth/refresh na captura recursiva de 401 no authInterceptor e preservar o parâmetro redirect existente quando router.url já iniciar por '/login'. |

### BUG-10 — [MEDIUM] AuthService.personaFromRoles omite ROLE_ESTOQUISTA e retorna 'cliente', ocultando todos os itens de menu operacionais de staff (incluindo 'Produtos / Estoque') em AppComponent e rotulando o operador como 'Cliente' em SessionService.

| Campo | Detalhamento Técnico |
|---|---|
| **Identificador** | `BUG-10` |
| **Descrição** | AuthService.personaFromRoles omite ROLE_ESTOQUISTA e retorna 'cliente', ocultando todos os itens de menu operacionais de staff (incluindo 'Produtos / Estoque') em AppComponent e rotulando o operador como 'Cliente' em SessionService. |
| **Gravidade** | `MEDIUM` (Categoria: `logic`, STRIDE: `N/A`, CWE: `N/A`) |
| **Arquivo** | `Apex_Gestor/src/app/core/auth.service.ts` |
| **Linha** | `87-117` |
| **Evidência** | `Apex_Gestor/src/app/core/auth.service.ts:87-117 mapeia perfis administrativos (linhas 89-94), gerenciais/operacionais (linhas 97-110) e ROLE_VENDEDOR (linha 113), caindo em return 'cliente' (linha 116) para ROLE_ESTOQUISTA; em seguida AppComponent.visibleNavItems (app.component.ts:108) exige (persona !== 'cliente' && item.audience === 'staff'), suprimindo 'Produtos / Estoque' apesar de ROLE_ESTOQUISTA constar em PRODUCT_MENU_ROLES (feature-menu.config.ts:55), e SessionService.roleLabel (session.service.ts:16-45) também omite ROLE_ESTOQUISTA e exibe 'Cliente'.` |
| **Condição de reprodução** | Autenticar no frontend com um usuário ativo cujo perfil é ESTOQUISTA (roles: ['ROLE_ESTOQUISTA']) e acessar /products: o cabeçalho exibe o papel 'Cliente' e a barra lateral oculta todos os módulos de staff. |
| **Impacto** | Operadores autenticados com o perfil ESTOQUISTA ficam sem navegação operacional na barra lateral (incluindo Produtos/Estoque), têm seu papel exibido incorretamente como 'Cliente' e sofrem bloqueio ao redirecionar para a rota raiz '/'. |
| **Causa provável** | Inclusão incompleta de ROLE_ESTOQUISTA: o perfil foi adicionado ao backend, models.ts e PRODUCT_MENU_ROLES, mas esquecido em AuthService.personaFromRoles, SessionService.roleLabel e STAFF_DASHBOARD_ROLES. |
| **Evidência contrária investigada (SKEPTIC)** | ACCEPT: Confirmado integralmente em auth.service.ts:87-117, session.service.ts:16-45 e app.routes.ts:18-36: ROLE_ESTOQUISTA foi omitido de personaFromRoles() (caindo em 'cliente'), de roleLabels (exibindo 'Cliente') e de STAFF_DASHBOARD_ROLES, ocultando os menus de staff em AppComponent. |
| **Veredito (REFEREE)** | `REAL_BUG` (Confiança: 97% / `INDEPENDENTLY_VERIFIED`) |
| **Componentes dependentes** | `Apex_Gestor/src/app/core/session.service.ts`, `Apex_Gestor/src/app/app.component.ts`, `Apex_Gestor/src/app/app.routes.ts`, `Apex_Gestor/src/app/core/feature-menu.config.ts` |
| **Riscos de correção** | auth.service.ts (69 consumidores) e session.service.ts (54 consumidores) são hubs críticos do frontend. Mapear ROLE_ESTOQUISTA para persona de staff ('gerente' ou operacional equivalente), adicionar o rótulo 'Estoquista' em SessionService e incluí-lo na rota inicial exige atualizar auth.service.spec.ts e app.routes.spec.ts. |
| **Correção recomendada** | Incluir 'ROLE_ESTOQUISTA' no mapeamento de staff em AuthService.personaFromRoles, adicionar ROLE_ESTOQUISTA: 'Estoquista' em SessionService.roleLabel e incluí-lo em STAFF_DASHBOARD_ROLES (ou redirecionar sua rota padrão para /products). |

### BUG-12 — [MEDIUM] configureSecurityHeaders injeta uma Content-Security-Policy estática cujo connect-src bloqueia origens HTTP fora de localhost/127.0.0.1, inutilizando a configuração oficial de servidor de loja em LAN via --api-url=http://<ip-lan>:8080 ou APEX_API_BASE_URL.

| Campo | Detalhamento Técnico |
|---|---|
| **Identificador** | `BUG-12` |
| **Descrição** | configureSecurityHeaders injeta uma Content-Security-Policy estática cujo connect-src bloqueia origens HTTP fora de localhost/127.0.0.1, inutilizando a configuração oficial de servidor de loja em LAN via --api-url=http://<ip-lan>:8080 ou APEX_API_BASE_URL. |
| **Gravidade** | `MEDIUM` (Categoria: `cross-file`, STRIDE: `N/A`, CWE: `N/A`) |
| **Arquivo** | `Apex_Gestor/electron/main.cjs` |
| **Linha** | `208-221` |
| **Evidência** | `Apex_Gestor/electron/main.cjs:49-59 lê --api-url e APEX_API_BASE_URL e os expõe em preload.cjs:3-13 para ApiConfigService (api-config.service.ts:41-44), mas configureSecurityHeaders (main.cjs:215 e 236) fixa connect-src como "'self' app: http://localhost:* http://127.0.0.1:* ws://localhost:* ws://127.0.0.1:* https:" sem incluir a origem de configuredApiBaseUrl().` |
| **Condição de reprodução** | Iniciar o PDV Desktop Electron apontando para o backend da loja na rede local (--api-url=http://192.168.1.50:8080 ou APEX_API_BASE_URL=http://192.168.1.50:8080 em .env.local) e tentar autenticar: o Chromium bloqueia todas as chamadas para /actuator/health e /api/auth/login por violação de CSP connect-src (status 0). |
| **Impacto** | Inoperância completa de rede do cliente Electron Desktop PDV em cenários reais de loja física onde o backend roda em servidor local na LAN via HTTP (--api-url=http://192.168.x.x:8080 ou APEX_API_BASE_URL). |
| **Causa provável** | configureSecurityHeaders constrói a diretiva connect-src com lista fixa (localhost/127.0.0.1/https:) sem interpolar dinamicamente a origem (protocol + host + port) retornada por configuredApiBaseUrl(). |
| **Evidência contrária investigada (SKEPTIC)** | ACCEPT: Confirmado integralmente. Embora SecurityConfig.java:91 permita a origem app://localhost no CORS do backend, configureSecurityHeaders() em Apex_Gestor/electron/main.cjs:215 fixa connect-src apenas para localhost, 127.0.0.1 e https:, bloqueando no Chromium todas as requisições HTTP destinadas ao servidor de loja configurado na LAN via --api-url ou APEX_API_BASE_URL (main.cjs:49-59). |
| **Veredito (REFEREE)** | `REAL_BUG` (Confiança: 96% / `INDEPENDENTLY_VERIFIED`) |
| **Componentes dependentes** | `Apex_Gestor/electron/main.cjs`, `Apex_Gestor/electron/preload.cjs`, `Apex_Gestor/src/app/core/api-config.service.ts`, `Apex_Gestor/src/app/core/api-readiness.service.ts` |
| **Riscos de correção** | Ao extrair new URL(configuredApiBaseUrl()).origin para incluí-lo em connect-src (e img-src para imagens de catálogo do backend), validar o formato da URL com try/catch para evitar que valores malformados em variáveis de ambiente injetem diretivas CSP inválidas ou impeçam a inicialização do Electron. |
| **Correção recomendada** | Extrair de forma segura new URL(configuredApiBaseUrl()).origin em configureSecurityHeaders() (restringindo a http:/https:) e incluí-lo dinamicamente na diretiva connect-src da Content-Security-Policy do Electron (além de documentar a inclusão de app://localhost em APEX_CORS_ALLOWED_ORIGINS no servidor LAN). |


## 4. Hipóteses Não Verificadas / Revisão Humana (`MANUAL_REVIEW`)

### BUG-1 — [MANUAL_REVIEW] validatePerfilAssignment e validateProtectedTargetUser permitem que ROLE_ADMIN_MASTER crie ou sobrescreva contas com perfis GERENTE, FINANCEIRO, CONTADOR e AUDITOR, escalando privilégios para leitura de PII sem máscara (PERSONAL_DATA_VIEW), movimentação financeira, aprovação de orçamentos/investimentos e assinatura de compliance.

| Campo | Detalhamento Técnico |
|---|---|
| **Identificador** | `BUG-1` |
| **Descrição** | validatePerfilAssignment e validateProtectedTargetUser permitem que ROLE_ADMIN_MASTER crie ou sobrescreva contas com perfis GERENTE, FINANCEIRO, CONTADOR e AUDITOR, escalando privilégios para leitura de PII sem máscara (PERSONAL_DATA_VIEW), movimentação financeira, aprovação de orçamentos/investimentos e assinatura de compliance. |
| **Gravidade** | `MANUAL_REVIEW` (Categoria: `security`, STRIDE: `ElevationOfPrivilege`, CWE: `CWE-269`) |
| **Arquivo** | `Apex-Gestordemo/src/main/java/Service/AuthorizationService.java` |
| **Linha** | `306-344` |
| **Evidência** | `Apex-Gestordemo/src/main/java/Service/AuthorizationService.java:85-106 concede ApexPermission.USER_MANAGE a Role.ADMIN_MASTER enquanto remove explicitamente PERSONAL_DATA_VIEW, CUSTOMER_*, FINANCE_MANAGE, BUDGET_APPROVE e INVESTMENT_APPROVE; porém AuthorizationService.java:312-337 bloqueia apenas target == Role.SYSADMIN e (target == Role.DONO \|\| target == Role.ADMIN_MASTER), permitindo atribuir ou editar usuários com Role.GERENTE, Role.FINANCEIRO, Role.CONTADOR ou Role.AUDITOR.` |
| **Condição de reprodução** | Autenticado como ROLE_ADMIN_MASTER, enviar POST /api/usuarios (ou PUT /api/usuarios/{idGerente}) com perfil apontando para GERENTE ou CONTADOR e senha controlada pelo atacante; em seguida autenticar em POST /api/auth/login com o usuário criado/alterado para obter acesso irrestrito a PII e operações financeiras. |
| **Impacto** | Escalação vertical e horizontal de privilégios por administrador técnico (ROLE_ADMIN_MASTER), permitindo contornar as restrições de LGPD (acesso a CPF/CNPJ, endereço e trilha de auditoria sem máscara) e assumir operações financeiras, aprovações de orçamento/investimento e assinatura de documentos. |
| **Causa provável** | validatePerfilAssignment valida apenas uma lista fixa de três perfis superiores (SYSADMIN, DONO, ADMIN_MASTER), sem verificar se o conjunto de permissões do perfil de destino é subconjunto das permissões do operador autenticado. |
| **Evidência contrária investigada (SKEPTIC)** | MANUAL_REVIEW: A cadeia técnica de atribuição/edição de GERENTE, FINANCEIRO, CONTADOR e AUDITOR por ROLE_ADMIN_MASTER procede em UsuarioController.java:58-96 e AuthorizationService.java:306-344, mas o teste de especificação Onda1LicenciamentoSegurancaRbacSodLgpdTests.java:639 exige explicitamente que ADMIN_MASTER gerencie usuário operacional comum (ex.: GERENTE). A decisão entre bloquear redefinição direta de senha de perfis com PERSONAL_DATA_VIEW/FINANCE_MANAGE ou exigir dupla custódia depende de definição humana de governança RBAC/LGPD. |
| **Veredito (REFEREE)** | `MANUAL_REVIEW` (Confiança: 68% / `INDEPENDENTLY_VERIFIED`) |
| **Componentes dependentes** | `Apex-Gestordemo/src/main/java/Controller/UsuarioController.java`, `Apex-Gestordemo/src/main/java/Service/PrivacyGuardService.java`, `Apex-Gestordemo/src/main/java/Service/SegregacaoFuncoesService.java`, `Apex-Gestordemo/src/main/java/com/Apex/Apex_Gestordemo/security/ApexPermission.java` |
| **Riscos de correção** | AuthorizationService possui alto acoplamento no backend (36 consumidores diretos). Exigir que todas as permissões do perfil alvo estejam contidas nas permissões do solicitante (exceto DONO/SYSADMIN) pode restringir fluxos legítimos caso algum teste assuma que ADMIN_MASTER cadastra funcionários operacionais; exige alinhar política de delegação de perfis e testes RBAC da Onda 1. |
| **Correção recomendada** | Submeter à decisão de arquitetura: manter criação de contas operacionais por ADMIN_MASTER conforme Onda1, mas bloquear redefinição direta de senha por ADMIN_MASTER em contas existentes com permissões superiores às suas (PERSONAL_DATA_VIEW, FINANCE_MANAGE, FINANCE_COMPLIANCE_SIGN) ou exigir fluxo de redefinição pessoal. |


## 5. Falsos Positivos Eliminados pelo SKEPTIC + REFEREE (`NOT_A_BUG`)

### BUG-11 — [LOW] setWindowOpenHandler e will-navigate repassam URLs arbitrárias diretamente para shell.openExternal(url) sem validar o protocolo (https:/http:), permitindo disparo de handlers de protocolo do sistema operacional ou caminhos SMB/file:// no host do PDV Desktop.

| Campo | Detalhamento Técnico |
|---|---|
| **Identificador** | `BUG-11` |
| **Descrição** | setWindowOpenHandler e will-navigate repassam URLs arbitrárias diretamente para shell.openExternal(url) sem validar o protocolo (https:/http:), permitindo disparo de handlers de protocolo do sistema operacional ou caminhos SMB/file:// no host do PDV Desktop. |
| **Gravidade** | `LOW` (Categoria: `security`, STRIDE: `Tampering`, CWE: `CWE-78`) |
| **Arquivo** | `Apex_Gestor/electron/main.cjs` |
| **Linha** | `275-286` |
| **Evidência** | `Apex_Gestor/electron/main.cjs:275-278 executa shell.openExternal(url) para qualquer URL recebida em setWindowOpenHandler, e as linhas 280-286 executam shell.openExternal(url) em qualquer evento will-navigate fora de app://localhost ou localhost:4200, sem validar new URL(url).protocol.` |
| **Condição de reprodução** | No aplicativo Electron Desktop PDV, clicar em um link ou acionar navegação/redirecionamento contendo esquema não-HTTP (ex.: file://192.168.1.99/share/payload.exe, ms-msdt:... ou URI customizada via query param redirect em /login): o processo principal repassa a URI diretamente ao shell do sistema operacional via shell.openExternal. |
| **Impacto** | Exposição da estação PDV Desktop (Windows/Linux/macOS) a execução de handlers de protocolo externos, abertura de compartilhamentos SMB remotos (vazamento de hash NTLM no Windows) ou aplicativos locais via links/redirecionamentos não-HTTP. |
| **Causa provável** | Uso direto de shell.openExternal(url) nos handlers setWindowOpenHandler e will-navigate sem validação estrita de URL (new URL(url)) restrita a protocolos seguros (https: e, quando aplicável, http: controlado). |
| **Evidência contrária investigada (SKEPTIC)** | DISPROVE: Apex_Gestor/src/app/pages/login.page.ts:115 executa this.router.navigateByUrl(this.redirectUrl()) no roteador interno Angular sem navegação externa, e Apex_Gestor/electron/main.cjs:210 restringe default-src/script-src a 'self' app: sem qualquer sink window.open ou a[href] externo nos templates. — O gatilho de runtime alegado pelo Hunter não é alcançável no código atual. LoginPage (login.page.ts:115) utiliza this.router.navigateByUrl(this.redirectUrl()), que processa rotas internas da SPA via Angular Router sem acionar navegação top-level nem window.open; além disso, a varredura integral de Apex_Gestor/src comprovou ausência total de chamadas window.open() e de âncoras dinâmicas [href], somada à CSP restritiva em main.cjs:210-220. A validação de protocolo em shell.openExternal permanece apenas como recomendação de defesa em profundidade, não bug explorável. |
| **Veredito (REFEREE)** | `NOT_A_BUG` (Confiança: 15% / `INDEPENDENTLY_VERIFIED`) |
| **Componentes dependentes** | `Apex_Gestor/electron/main.cjs`, `Apex_Gestor/src/app/pages/login.page.ts` |
| **Riscos de correção** | Restringir shell.openExternal apenas a URLs válidas com protocolo https: (e validar redirect interno em LoginPage para aceitar apenas caminhos relativos iniciados por '/' e não '//') tem baixo risco de regressão, devendo apenas preservar eventuais links externos de suporte/documentação em HTTPS. |
| **Correção recomendada** | Nenhuma alteração recomendada (falso positivo ou hipótese pendente de revisão manual). |


## 6. Testes e Verificações Executadas

- Suítes de núcleo runtime do Bug Hunter em Windows 11 / Node v24.16.0 (bug-hunter-state 5/5, fix-lock 6/6, triage 2/2, render-report 7/7, schema-runtime 3/3, run-bug-hunter 21/21 + 1 skip POSIX, world-class-protocol 16/16): 60 aprovados, 0 falhas, 1 ignorado
- Suítes de contrato, control-plane e governança Apex Gestor (freshness-contract 8/8, opt-c-control-plane 11/11, payload-guard 5/5, F:\ai-agent-engineering\tests\apex-governance.test.cjs 5/5): 29 aprovados, 0 falhas
- Validação de JSON Schema (findings, skeptic, referee, scan-report, verification-report): 100% válida (0 erros)
- Verificação híbrida (verification-report.json: readonly-sha256-guard, audit-spring-data-jpa, audit-no-secrets): 3/3 aprovados (0 mutações nos 14 arquivos auditados)

## 7. Limitações e Pendências de Escopo

### Limitações
- Execução realizada em modo padrão SCAN (single-pass focado em 14 arquivos críticos das camadas Backend Java/Spring, MySQL/Flyway V19, Angular/Ionic e Electron Desktop PDV, representando 14 de 1677 arquivos escaneáveis totais do workspace). Não declarada como auditoria completa do repositório.
- O diretório ignorado pelo Git tools/mysql-workbench-*/ contém arquivos utilitários terceiros contabilizados pelo classificador estático quando triage.cjs é executado na raiz; para FULL AUDIT do produto, recomenda-se apontar o escopo diretamente para Apex-Gestordemo/ e Apex_Gestor/.

### Pendências
- Aguardar deliberação e autorização humana explícita (Seção 6 — Política de Correção) antes de elaborar plano executável (FIX PLAN) ou aplicar correções (FIX APPROVED) para os 10 bugs confirmados (BUG-2 a BUG-10 e BUG-12).
- Avaliar em revisão humana de arquitetura/LGPD a hipótese BUG-1 (conflito entre requisito funcional Onda1 de gestão de GERENTE por ADMIN_MASTER e redefinição direta de senha).
