# Acesso ao demo

## URL

Após a publicação, usar a URL registrada em `DEMO_FRONTEND_URL`. A API deve ser acessada pela interface Pages; não distribuir a URL direta do Render como se fosse a aplicação final.

## Contas fictícias

O `HomologacaoDataSeeder` cria, quando habilitado, estas contas no tenant fictício:

| Login | Perfil de teste |
|---|---|
| `v5_sysadmin` | administração do ambiente |
| `v5_dono` | dono/gerência |
| `v5_gerente` | gerência |
| `v5_caixa` | caixa |
| `v5_vendedor` | vendas |

As contas recebem a senha definida pelo responsável em `APEX_DEMO_SEED_PASSWORD`. A senha não é publicada neste arquivo, no GitHub, em issue, PR ou chat. O responsável deve distribuí-la por um canal seguro e pode rotacioná-la no provedor antes de liberar o link.

## Roteiro de demonstração

1. Entrar como `v5_dono` ou `v5_gerente` e confirmar o tenant `Apex Loja HML`.
2. Consultar produtos, clientes, fornecedores e formas de pagamento fictícios.
3. Entrar com `v5_caixa` para demonstrar o fluxo de PDV sem dados reais.
4. Entrar com `v5_vendedor` para verificar a separação de permissões.
5. Fazer logout ao terminar.

O acesso é somente para demonstração. Não inserir CPF, CNPJ, e-mail, cartão, estoque ou venda de pessoa/empresa real.

