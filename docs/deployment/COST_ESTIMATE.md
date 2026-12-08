# Estimativa de custo e limites

Referência consultada em 2026-12-08. Valores e quotas podem mudar; confirmar no painel antes de ativar qualquer cobrança.

| Camada | Plano escolhido | Custo nominal | Limites relevantes | Risco de custo |
|---|---|---:|---|---|
| Cloudflare Pages | Free/Direct Upload | US$ 0 dentro da quota | 500 builds/mês; assets estáticos não são cobrados; Pages Functions contam para a quota de Workers | Functions têm quota de requests/CPU; excedentes dependem do plano/conta |
| Render | Web Service Free | US$ 0 dentro da quota | 512 MB, CPU compartilhada, 750 horas/mês por workspace; hiberna após 15 min sem tráfego | serviço pode suspender ao atingir limites; adicionar cartão pode permitir cobranças por excedente |
| TiDB Cloud | Starter MySQL-compatible | US$ 0 dentro da quota gratuita | 5 GiB row-based + 5 GiB columnar e 50 milhões de RUs/mês por instância elegível | ao exceder quota novas conexões podem ser negadas; aumentar quota pode habilitar cobrança |
| Domínio | nenhum | US$ 0 | usa subdomínios dos provedores | não há domínio próprio, branding ou SLA |

## Política de custo

- Não adicionar cartão, domínio pago, serviço de ping ou monitoramento pago para este demo.
- Se o provedor exigir método de pagamento para alguma ação, parar e pedir decisão; não contornar o requisito.
- Configurar o limite de gasto mais restritivo disponível.
- Tratar o total como estimativa, não como garantia: US$ 0 só é válido enquanto quotas, políticas e configurações de cobrança permitirem.
- O plano gratuito não é produção: não oferece capacidade, disponibilidade, backup/restore ou performance P95/P99 validados para uso comercial.

## Fontes atuais

- [Cloudflare Pages Functions pricing](https://developers.cloudflare.com/pages/functions/pricing/)
- [Cloudflare Pages limits](https://developers.cloudflare.com/pages/platform/limits/)
- [Render Free web services](https://render.com/docs/free)
- [Render pricing](https://render.com/pricing)
- [TiDB Cloud Starter limitations](https://docs.pingcap.com/tidbcloud/serverless-limitations/)
- [TiDB Cloud plan selection](https://docs.pingcap.com/tidbcloud/select-cluster-tier/)

